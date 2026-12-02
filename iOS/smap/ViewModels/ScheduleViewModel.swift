//
// ScheduleViewModel.swift
// smap
//
// Extracted from RootCoordinatorView.swift
//

import Foundation
import Combine

@MainActor
class ScheduleViewModel: ObservableObject {
    @Published var schedules: [Schedule] = []
    @Published var groupMembers: [SmapGroupMember] = []
    @Published var groups: [SmapGroup] = []
    @Published var selectedGroup: SmapGroup?
    @Published var selectedDate: Date = Date()
    @Published var currentMonth: Date = Date()
    @Published var selectedMemberIds: Set<Int> = []
    @Published var isLoading: Bool = true
    @Published var errorMessage: String?
    @Published var userPermissions: UserPermissions?

    private let scheduleService = ScheduleService.shared
    /// 선택 날짜·달을 맞춰 둔 기준일 — 날짜가 바뀌면 `onScreenActive()` 가 오늘로 옮긴다.
    private var anchorDay = Calendar.current.startOfDay(for: Date())
    /// 일정을 마지막으로 받은 시각. nil 이면 아직 못 받음 — 첫 로딩은 init 흐름에 맡긴다.
    private var lastLoadedAt: Date?
    /// 이 시간이 지난 일정은 탭에 다시 들어올 때 조용히 새로 받는다 (활동 로그와 같은 값)
    private static let staleInterval: TimeInterval = 120
    private let groupService = GroupService.shared
    private var cancellables = Set<AnyCancellable>()

    func canManageSchedule(_ schedule: Schedule) -> Bool {
        guard let currentUserMtIdxStr = UserDefaults.standard.string(forKey: "mt_idx"),
              let currentUserMtIdx = Int(currentUserMtIdxStr) else { return false }

        // 1. Own schedule
        if schedule.mt_idx == currentUserMtIdx {
            return true
        }

        // Find current user's role in the group members list
        guard let currentMember = groupMembers.first(where: { $0.mt_idx == currentUserMtIdx }) else {
            // Fallback to userPermissions if member list search fails
            if let perms = userPermissions {
                if perms.isOwner { return true }
            }
            return false
        }

        // 2. Owner can manage everything
        if currentMember.sgdt_owner_chk == "Y" {
            return true
        }

        // 3. Leader can manage everything except Owner's data
        if currentMember.sgdt_leader_chk == "Y" {
            let targetMember = groupMembers.first(where: { $0.mt_idx == schedule.mt_idx })
            if targetMember?.sgdt_owner_chk == "Y" {
                return false
            }
            return true
        }

        return false
    }

    var filteredSchedules: [Schedule] {
        let schedulesForDate = schedules.filter { schedule in
            guard let startDate = schedule.startDateOnly else { return false }
            return Calendar.current.isDate(startDate, inSameDayAs: selectedDate)
        }
        if selectedMemberIds.isEmpty {
            return schedulesForDate
        } else {
            return schedulesForDate.filter { schedule in
                if let mtIdx = schedule.mt_idx { return selectedMemberIds.contains(mtIdx) }
                return false
            }
        }
    }

    var datesWithEvents: Set<Date> {
        let dates = schedules.compactMap { $0.startDateOnly }
        return Set(dates)
    }

    init() {
        Task { @MainActor in
            fetchGroups()
        }

        // Listen for group changes from GroupScreen
        NotificationCenter.default.addObserver(forName: NSNotification.Name("groupsDidChange"), object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in
                self?.fetchGroups()
            }
        }
    }

    func fetchGroups() {
        if selectedGroup == nil { isLoading = true }
        Task {
            do {
                let fetchedGroups = try await groupService.getCurrentUserGroups()
                self.groups = fetchedGroups
                if let currentGroup = fetchedGroups.first(where: { $0.sgt_idx == self.selectedGroup?.sgt_idx }) {
                    self.selectedGroup = currentGroup
                    return
                }
                if let firstGroup = fetchedGroups.first {
                    self.selectGroup(firstGroup)
                    return
                }
                self.selectedGroup = nil
                self.schedules = []
                self.groupMembers = []
                self.selectedMemberIds.removeAll()
                self.userPermissions = nil
                self.isLoading = false
            } catch {
                self.errorMessage = error.localizedDescription
                if self.selectedGroup == nil { self.isLoading = false }
            }
        }
    }

    func fetchSchedules() {
        guard let group = selectedGroup else { return }
        let calendar = Calendar.current
        let startOfMonth = calendar.date(from: calendar.dateComponents([.year, .month], from: currentMonth))!
        let endOfMonth = calendar.date(byAdding: DateComponents(month: 1, day: -1), to: startOfMonth)!
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd HH:mm:ss"
        let startDateStr = formatter.string(from: calendar.startOfDay(for: startOfMonth))
        let endDateStr = formatter.string(from: calendar.date(bySettingHour: 23, minute: 59, second: 59, of: endOfMonth)!)
        isLoading = true
        Task {
            do {
                let data = try await scheduleService.getGroupSchedules(groupId: group.sgt_idx, startDate: startDateStr, endDate: endDateStr)
                self.schedules = data.schedules
                self.groupMembers = data.groupMembers
                self.userPermissions = data.userPermission
                self.lastLoadedAt = Date()
                self.isLoading = false
            } catch {
                self.errorMessage = error.localizedDescription
                self.isLoading = false
            }
        }
    }

    func selectGroup(_ group: SmapGroup) {
        if selectedGroup?.sgt_idx != group.sgt_idx {
            schedules = []
            groupMembers = []
            userPermissions = nil
        }
        selectedGroup = group
        selectedMemberIds.removeAll()
        fetchSchedules()
    }

    func changeMonth(by value: Int) {
        if let newMonth = Calendar.current.date(byAdding: .month, value: value, to: currentMonth) {
            currentMonth = newMonth
            fetchSchedules()
        }
    }

    func goToToday() {
        let now = Date()
        selectedDate = now
        currentMonth = now
        fetchSchedules()
    }

    /// 탭에 들어올 때·앱이 다시 앞으로 나올 때·자정을 넘길 때(onScreenActive).
    /// 날짜가 바뀌었으면 오늘로 옮긴다 — 이전에는 처음 연 날에 머물러, 다음 날에도 어제가 선택돼 있었다(2026-12-02).
    /// 같은 날이면 다른 멤버가 그사이 넣은 일정이 보이도록 2분이 지난 목록만 새로 받는다
    /// (목록이 비어 있을 때만 로딩 표시가 뜨므로 보던 화면을 가리지 않는다).
    func onScreenActive() {
        let today = Calendar.current.startOfDay(for: Date())
        if today != anchorDay {
            anchorDay = today
            goToToday()
            return
        }
        guard !isLoading, let last = lastLoadedAt, Date().timeIntervalSince(last) >= Self.staleInterval else { return }
        fetchSchedules()
    }

    func selectDate(_ date: Date) { selectedDate = date }
    func toggleMemberSelection(_ memberId: Int) {
        if selectedMemberIds.contains(memberId) { selectedMemberIds.remove(memberId) }
        else { selectedMemberIds.insert(memberId) }
    }

    func deleteSchedule(_ schedule: Schedule, option: String? = nil) {
        guard let groupId = selectedGroup?.sgt_idx else { return }
        isLoading = true

        let editorId = UserDefaults.standard.string(forKey: "mt_idx")
        let editorName = UserDefaults.standard.string(forKey: "mt_name")

        let request = DeleteScheduleRequest(
            sst_idx: schedule.sst_idx,
            groupId: groupId,
            sst_pidx: schedule.sst_pidx,
            deleteOption: option,
            editorId: editorId,
            editorName: editorName
        )

        Task {
            do {
                let success = try await scheduleService.deleteSchedule(request: request)
                if success {
                    // 홈 화면 일정 데이터 새로고침을 위한 알림 발송
                    NotificationCenter.default.post(name: NSNotification.Name("scheduleDataChanged"), object: nil)
                    print("📢 [ScheduleViewModel] Posted scheduleDataChanged notification after delete")

                    fetchSchedules()
                }
                else {
                    self.errorMessage = "일정 삭제에 실패했습니다."
                    self.isLoading = false
                }
            } catch {
                self.errorMessage = error.localizedDescription
                self.isLoading = false
            }
        }
    }
}
