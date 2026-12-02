package com.dmonster.smap.ui.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmonster.smap.data.api.ApiResult
import com.dmonster.smap.data.api.safeApiCall
import com.dmonster.smap.data.model.SmapGroup
import com.dmonster.smap.data.model.SmapGroupMember
import com.dmonster.smap.data.model.SmapSchedule
import com.dmonster.smap.data.service.HomeService
import com.dmonster.smap.data.GlobalEvent
import com.dmonster.smap.data.GlobalEventBus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MemberStats(
    val completed: Int,
    val ongoing: Int,
    val upcoming: Int
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val homeService: HomeService
) : ViewModel() {

    companion object {
        private const val TAG = "HomeViewModel"
    }

    // Loading State
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Error State
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // 그룹·멤버 조회 실패 상태. errorMessage(스낵바용, 표시 후 소거)와 달리 재시도 성공 전까지 유지해
    // 빈 지도와 "불러오기 실패"를 화면에서 구분한다.
    private val _loadFailed = MutableStateFlow(false)
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    // Sidebar State
    private val _isSidebarOpen = MutableStateFlow(false)
    val isSidebarOpen: StateFlow<Boolean> = _isSidebarOpen.asStateFlow()

    // Data States
    private val _groups = MutableStateFlow<List<SmapGroup>>(emptyList())
    val groups: StateFlow<List<SmapGroup>> = _groups.asStateFlow()

    private val _selectedGroup = MutableStateFlow<SmapGroup?>(null)
    val selectedGroup: StateFlow<SmapGroup?> = _selectedGroup.asStateFlow()

    private val _members = MutableStateFlow<List<SmapGroupMember>>(emptyList())
    val members: StateFlow<List<SmapGroupMember>> = _members.asStateFlow()

    private val _selectedMemberId = MutableStateFlow<Int?>(null)
    val selectedMemberId: StateFlow<Int?> = _selectedMemberId.asStateFlow()

    // All schedules for the selected group
    private val _allSchedules = MutableStateFlow<List<SmapSchedule>>(emptyList())
    
    // Filtered schedules (by date and group)
    private val _filteredSchedules = MutableStateFlow<List<SmapSchedule>>(emptyList())
    val filteredSchedules: StateFlow<List<SmapSchedule>> = _filteredSchedules.asStateFlow()

    // Date Selection
    private val _selectedDate = MutableStateFlow<String>("")
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    // Calendar Days Generator (14 days forward from today, matching iOS)
    private val _daysForCalendar = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val daysForCalendar: StateFlow<List<Pair<String, String>>> = _daysForCalendar.asStateFlow()

    // Cached member stats to avoid recomputation during composition
    private val _memberStatsCache = MutableStateFlow<Map<Int, MemberStats>>(emptyMap())
    val memberStatsCache: StateFlow<Map<Int, MemberStats>> = _memberStatsCache.asStateFlow()

    /** 날짜 줄(오늘부터 14일)과 선택 날짜를 맞춰 둔 기준일 — 날짜가 바뀌면 [rollOverDayIfNeeded] 가 오늘로 다시 맞춘다. */
    private var anchorDay = ""

    init {
        rollOverDayIfNeeded()
        
        // Load data from API
        loadDataFromAPI()
        
        viewModelScope.launch {
            combine(_allSchedules, _selectedDate, _selectedGroup, _selectedMemberId) { schedules, date, group, memberId ->
                filterSchedules(schedules, date, group, memberId)
            }.collect {
                _filteredSchedules.value = it
            }
        }

        // Precompute member stats whenever schedules, date, or members change
        viewModelScope.launch {
            combine(_allSchedules, _selectedDate, _members) { schedules, date, members ->
                val currentTime = System.currentTimeMillis()
                members.associate { member ->
                    member.mtIdx to computeMemberStats(member.mtIdx, schedules, date, currentTime)
                }
            }.collect {
                _memberStatsCache.value = it
            }
        }

        // Global Event Observation
        viewModelScope.launch {
            GlobalEventBus.events.collect { event ->
                when (event) {
                    is GlobalEvent.GroupsChanged -> {
                        Log.d(TAG, "🔄 [Event] Groups changed event received, refreshing data")
                        refreshData()
                    }
                    else -> {}
                }
            }
        }
    }

    /**
     * 날짜가 바뀌었으면 선택 날짜를 오늘로, 날짜 줄을 오늘부터로 다시 맞춘다.
     * 이전에는 앱을 켠 날에 고정돼, 다음 날 다시 열면 어제가 선택된 채 날짜 줄도 어제부터 시작했다(2026-12-02).
     */
    private fun rollOverDayIfNeeded() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        if (today == anchorDay) return
        anchorDay = today
        _selectedDate.value = today
        generateCalendarDays()
    }

    /**
     * Generate 14 days forward from today (matching iOS implementation)
     */
    private fun generateCalendarDays() {
        val calendar = Calendar.getInstance()
        
        val days = mutableListOf<Pair<String, String>>()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val displayFormat = SimpleDateFormat("d", Locale.getDefault())
        
        for (i in 0..13) { // 14 days from today
            val dateStr = dateFormat.format(calendar.time)
            val displayStr = displayFormat.format(calendar.time)
            days.add(dateStr to displayStr)
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        _daysForCalendar.value = days
    }

    private fun filterSchedules(
        schedules: List<SmapSchedule>, 
        date: String, 
        group: SmapGroup?,
        memberId: Int?
    ): List<SmapSchedule> {
        if (group == null) return emptyList()
        
        Log.d(TAG, "🔍 [filterSchedules] Total: ${schedules.size}, Target Date: $date, Target Member: $memberId")
        
        val filtered = schedules.filter { schedule ->
            // 1. Filter by date
            val dateStr = schedule.date
            val scheduleDate = try {
                if (!dateStr.isNullOrEmpty() && dateStr.length >= 10) dateStr.substring(0, 10) else ""
            } catch (e: Exception) {
                ""
            }
            if (scheduleDate != date) return@filter false

            // 2. Filter by member (if one is selected)
            // Backend returns mt_idx or mt_schedule_idx
            val sMemberId = schedule.mtIdx ?: schedule.mtScheduleIdx
            
            val isMemberMatch = memberId == null || sMemberId == null || sMemberId == memberId
            if (!isMemberMatch) return@filter false

            // 3. Filter by visibility (sst_show)
            // If sstShow is null, we assume visible for safety (or check if it's 'Y')
            schedule.sstShow != "N"
        }
        
        Log.d(TAG, "📌 [filterSchedules] Filtered: ${filtered.size} schedules match criteria")
        return filtered
    }

    // Group Creation Modal State
    private val _showGroupCreationModal = MutableStateFlow(false)
    val showGroupCreationModal: StateFlow<Boolean> = _showGroupCreationModal.asStateFlow()
    
    private val _isCreatingGroup = MutableStateFlow(false)
    val isCreatingGroup: StateFlow<Boolean> = _isCreatingGroup.asStateFlow()
    
    /**
     * API에서 데이터 로드 (그룹, 멤버, 일정)
     */
    private fun loadDataFromAPI() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _loadFailed.value = false

            Log.d(TAG, "🚀 [API] 그룹 목록 로드 시작")
            when (val result = safeApiCall { homeService.getGroups() }) {
                is ApiResult.Success -> {
                    val groups = result.data
                    _groups.value = groups

                    if (groups.isEmpty()) {
                        Log.w(TAG, "⚠️ [API] 그룹이 없습니다 - 그룹 생성 모달 표시")
                        _showGroupCreationModal.value = true
                        _isLoading.value = false
                        return@launch
                    }

                    Log.d(TAG, "✅ [API] ${groups.size}개 그룹 로드 완료")

                    // 첫 번째 그룹 자동 선택
                    if (_selectedGroup.value == null) {
                        selectGroup(groups.first())
                    }
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "❌ [API] 데이터 로드 실패 (${result.code})")
                    _errorMessage.value = "데이터를 불러오지 못했습니다"
                    _loadFailed.value = true
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "❌ [API] 데이터 로드 실패 - 네트워크", result.exception)
                    _errorMessage.value = "네트워크 연결을 확인해주세요"
                    _loadFailed.value = true
                }
            }
            _isLoading.value = false
        }
    }
    
    /**
     * 그룹 생성
     */
    fun createGroup(name: String, description: String) {
        viewModelScope.launch {
            _isCreatingGroup.value = true

            Log.d(TAG, "🚀 [API] 그룹 생성 시작: $name")
            when (val result = safeApiCall { homeService.createGroup(name, description) }) {
                is ApiResult.Success -> {
                    val newGroup = result.data
                    if (newGroup != null) {
                        Log.d(TAG, "✅ [API] 그룹 생성 성공: ${newGroup.sgtIdx}")
                        _showGroupCreationModal.value = false
                        loadDataFromAPI()
                        GlobalEventBus.emit(GlobalEvent.GroupsChanged)
                    } else {
                        _errorMessage.value = "그룹 생성에 실패했습니다. 다시 시도해주세요."
                    }
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "❌ [API] 그룹 생성 실패 (${result.code})")
                    _errorMessage.value = "그룹 생성에 실패했습니다 (${result.code})"
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "❌ [API] 그룹 생성 실패 - 네트워크", result.exception)
                    _errorMessage.value = "네트워크 연결을 확인해주세요"
                }
            }
            _isCreatingGroup.value = false
        }
    }
    
    /**
     * 초대코드로 그룹 가입
     */
    fun joinGroup(inviteCode: String) {
        viewModelScope.launch {
            _isCreatingGroup.value = true
            _errorMessage.value = null

            Log.d(TAG, "🚀 [API] 초대코드로 그룹 가입 시작")
            when (val result = safeApiCall { homeService.joinGroup(inviteCode) }) {
                is ApiResult.Success -> {
                    if (result.data) {
                        Log.d(TAG, "✅ [API] 그룹 가입 성공")
                        _showGroupCreationModal.value = false
                        loadDataFromAPI()
                        GlobalEventBus.emit(GlobalEvent.GroupsChanged)
                    } else {
                        _errorMessage.value = "그룹 가입에 실패했습니다. 초대 코드를 확인해주세요."
                    }
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "❌ [API] 그룹 가입 실패 (${result.code})")
                    _errorMessage.value = if (result.code == 403 || result.code == 404) "초대 링크가 유효하지 않거나 만료됐어요" else "그룹 가입에 실패했습니다 (${result.code})"
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "❌ [API] 그룹 가입 실패 - 네트워크", result.exception)
                    _errorMessage.value = "네트워크 연결을 확인해주세요"
                }
            }
            _isCreatingGroup.value = false
        }
    }
    
    fun hideGroupCreationModal() {
        _showGroupCreationModal.value = false
    }

    /** 그룹 선택 시트의 "새 그룹 만들기"에서 연다(이전에는 그룹이 하나도 없을 때만 자동으로 열렸다). */
    fun openGroupCreationModal() {
        _showGroupCreationModal.value = true
    }

    /**
     * 선택된 그룹의 멤버 및 일정 로드
     */
    private fun loadGroupData(groupId: Int) {
        viewModelScope.launch {
            Log.d(TAG, "🚀 [API] 그룹($groupId) 멤버 및 일정 로드 시작")
            _loadFailed.value = false

            val result = safeApiCall { homeService.getGroupMembers(groupId) }
            if (_selectedGroup.value?.sgtIdx != groupId) return@launch
            when (result) {
                is ApiResult.Success -> {
                    val members = result.data

                    val currentSelectedId = _selectedMemberId.value?.takeIf { id -> members.any { it.mtIdx == id } }
                    _selectedMemberId.value = currentSelectedId
                    val membersWithSelection = members.map { member ->
                        member.copy(isSelected = member.mtIdx == currentSelectedId)
                    }
                    _members.value = membersWithSelection
                    Log.d(TAG, "✅ [API] ${members.size}명 멤버 로드 완료")

                    // 일정 목록 조회 (14일)
                    val schedResult = safeApiCall { homeService.getGroupSchedules(groupId, 14) }
                    if (_selectedGroup.value?.sgtIdx != groupId) return@launch
                    when (schedResult) {
                        is ApiResult.Success -> {
                            _allSchedules.value = schedResult.data
                            Log.d(TAG, "✅ [API] ${schedResult.data.size}개 일정 로드 완료")
                        }
                        is ApiResult.Error -> {
                            Log.e(TAG, "❌ [API] 일정 로드 실패 (${schedResult.code})")
                            _errorMessage.value = "일정을 불러오지 못했습니다 (${schedResult.code})"
                        }
                        is ApiResult.NetworkError -> {
                            Log.e(TAG, "❌ [API] 일정 로드 실패 - 네트워크", schedResult.exception)
                            _errorMessage.value = "네트워크 연결을 확인해주세요"
                        }
                    }
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "❌ [API] 그룹 데이터 로드 실패 (${result.code})")
                    _errorMessage.value = "그룹 데이터를 불러오지 못했습니다 (${result.code})"
                    _loadFailed.value = true
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "❌ [API] 그룹 데이터 로드 실패 - 네트워크", result.exception)
                    _errorMessage.value = "네트워크 연결을 확인해주세요"
                    _loadFailed.value = true
                }
            }
        }
    }

    /**
     * 데이터 새로고침 (그룹 목록 + 현재 선택된 그룹의 멤버/일정)
     */
    fun refreshData() {
        // 앱 복귀·탭 진입·30초 주기로 불리므로 여기서 날짜 넘김도 확인한다.
        rollOverDayIfNeeded()
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _loadFailed.value = false

            Log.d(TAG, "🔄 [REFRESH] 전체 데이터 새로고침 시작")
            when (val result = safeApiCall { homeService.getGroups() }) {
                is ApiResult.Success -> {
                    val groups = result.data
                    _groups.value = groups
                    Log.d(TAG, "🔄 [REFRESH] ${groups.size}개 그룹 로드 완료")

                    val currentGroup = _selectedGroup.value
                    if (currentGroup != null && groups.any { it.sgtIdx == currentGroup.sgtIdx }) {
                        Log.d(TAG, "🔄 [REFRESH] 그룹(${currentGroup.sgtIdx}) 멤버/일정 새로고침")
                        loadGroupData(currentGroup.sgtIdx)
                    } else if (groups.isNotEmpty()) {
                        selectGroup(groups.first())
                    } else {
                        _selectedGroup.value = null
                        _selectedMemberId.value = null
                        _members.value = emptyList()
                        _allSchedules.value = emptyList()
                    }

                    Log.d(TAG, "✅ [REFRESH] 전체 데이터 새로고침 완료")
                }
                is ApiResult.Error -> {
                    Log.e(TAG, "❌ [REFRESH] 데이터 새로고침 실패 (${result.code})")
                    _errorMessage.value = "데이터를 새로고침하지 못했습니다 (${result.code})"
                    _loadFailed.value = true
                }
                is ApiResult.NetworkError -> {
                    Log.e(TAG, "❌ [REFRESH] 데이터 새로고침 실패 - 네트워크", result.exception)
                    _errorMessage.value = "네트워크 연결을 확인해주세요"
                    _loadFailed.value = true
                }
            }
            _isLoading.value = false
        }
    }

    /** 오류 화면의 "다시 시도" — 선택된 그룹이 없으면 전체를, 있으면 그 그룹의 멤버/일정을 다시 조회한다. */
    fun retryLoad() {
        val group = _selectedGroup.value
        if (group == null) loadDataFromAPI() else loadGroupData(group.sgtIdx)
    }

    fun toggleSidebar() {
        _isSidebarOpen.value = !_isSidebarOpen.value
    }
    
    fun setSidebarOpen(isOpen: Boolean) {
        _isSidebarOpen.value = isOpen
    }

    fun selectDate(date: String) {
        _selectedDate.value = date
    }

    fun selectGroup(group: SmapGroup) {
        if (_selectedGroup.value?.sgtIdx != group.sgtIdx) {
            _selectedMemberId.value = null
            _members.value = emptyList()
            _allSchedules.value = emptyList()
        }
        _selectedGroup.value = group
        // 그룹 변경 시 해당 그룹의 멤버/일정 로드
        loadGroupData(group.sgtIdx)
    }

    fun selectMember(memberId: Int) {
        _selectedMemberId.value = memberId
        val currentList = _members.value.map {
            it.copy(isSelected = (it.mtIdx == memberId))
        }
        _members.value = currentList
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun deselectAllMembers() {
        _selectedMemberId.value = null
        val currentList = _members.value.map {
            it.copy(isSelected = false)
        }
        _members.value = currentList
    }

    /**
     * Get member schedule stats for today (completed, ongoing, upcoming).
     * Returns cached result from memberStatsCache to avoid recomputation during composition.
     */
    fun getMemberTodayStats(mtIdx: Int): MemberStats {
        return _memberStatsCache.value[mtIdx] ?: MemberStats(0, 0, 0)
    }

    /**
     * Compute stats for a single member - used by the cache collector.
     */
    private fun computeMemberStats(
        mtIdx: Int,
        schedules: List<SmapSchedule>,
        selectedDateStr: String,
        currentTime: Long
    ): MemberStats {
        val memberSchedules = schedules.filter { schedule ->
            val sMemberId = schedule.mtIdx ?: schedule.mtScheduleIdx
            val isMemberMatch = sMemberId == null || sMemberId == mtIdx

            val scheduleDate = try {
                val date = schedule.date
                if (!date.isNullOrEmpty() && date.length >= 10) date.substring(0, 10) else ""
            } catch (e: Exception) {
                ""
            }
            val isDateMatch = scheduleDate == selectedDateStr
            if (!isDateMatch) return@filter false

            val isVisible = schedule.sstShow != "N"
            if (!isVisible) return@filter false

            isMemberMatch
        }

        var completed = 0
        var ongoing = 0
        var upcoming = 0

        for (schedule in memberSchedules) {
            val status = getScheduleStatus(schedule, currentTime)
            when (status) {
                "completed" -> completed++
                "ongoing" -> ongoing++
                "upcoming" -> upcoming++
            }
        }

        return MemberStats(completed, ongoing, upcoming)
    }
    
    private fun getScheduleStatus(schedule: SmapSchedule, currentTime: Long): String {
        val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
        
        try {
            val startTime = schedule.date?.let { dateTimeFormat.parse(it)?.time } ?: return "upcoming"
            val endTime = schedule.sstEdate?.let { dateTimeFormat.parse(it)?.time } ?: startTime
            
            return when {
                currentTime >= endTime -> "completed"
                currentTime >= startTime -> "ongoing"
                else -> "upcoming"
            }
        } catch (e: Exception) {
            return "upcoming"
        }
    }

    fun getCurrentUserIdx(): Int? = homeService.getCurrentUserIdx()
}
