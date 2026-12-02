package com.dmonster.smap.ui.activitylog

import android.util.Log
import com.dmonster.smap.BuildConfig
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmonster.smap.data.model.LocationLog
import com.dmonster.smap.data.model.StayTime
import com.dmonster.smap.data.model.DailyCount
import com.dmonster.smap.data.model.LocationSummary
import com.dmonster.smap.data.model.SmapGroup
import com.dmonster.smap.data.model.SmapGroupMember
import com.dmonster.smap.data.model.SubscriptionErrorCodes
import com.dmonster.smap.data.model.SubscriptionStatusResponse
import com.dmonster.smap.data.api.ApiResult
import com.dmonster.smap.data.api.safeApiCall
import com.dmonster.smap.data.model.SmapSchedule
import com.dmonster.smap.data.service.ScheduleService
import com.dmonster.smap.data.service.ActivityLogService
import com.dmonster.smap.data.service.AuthService
import com.dmonster.smap.data.service.GroupService
import com.dmonster.smap.data.service.SubscriptionPolicy
import com.dmonster.smap.data.service.SubscriptionService
import com.dmonster.smap.data.GlobalEvent
import com.dmonster.smap.data.GlobalEventBus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 활동로그 페이지 ViewModel
 */
@HiltViewModel
class ActivityLogViewModel @Inject constructor(
    private val activityLogService: ActivityLogService,
    private val groupService: GroupService,
    private val authService: AuthService,
    private val subscriptionService: SubscriptionService,
    private val scheduleService: ScheduleService
) : ViewModel() {

    companion object {
        private const val TAG = "ActivityLogViewModel"
        /** 이 시간이 지난 오늘 기록은 탭에 들어올 때 새로 받는다 (iOS ActivityLogViewModel 과 같은 값) */
        private const val STALE_AFTER_MS = 120_000L
    }
    
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** 이동 경로를 마지막으로 받은 시각(elapsedRealtime) — 탭에 다시 들어올 때 조용히 새로 받을지 판단한다. 0 이면 아직 못 받음 */
    private var lastLoadedAtMs = 0L

    // Date
    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    /** 날짜 줄·잠금·"최근 2주" 계산의 기준일. 화면이 다시 보일 때 [onScreenActive] 가 실제 오늘로 맞춘다. */
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    // Groups
    private val _groups = MutableStateFlow<List<SmapGroup>>(emptyList())
    val groups: StateFlow<List<SmapGroup>> = _groups.asStateFlow()

    private val _selectedGroup = MutableStateFlow<SmapGroup?>(null)
    val selectedGroup: StateFlow<SmapGroup?> = _selectedGroup.asStateFlow()

    // Members
    private val _members = MutableStateFlow<List<SmapGroupMember>>(emptyList())
    val members: StateFlow<List<SmapGroupMember>> = _members.asStateFlow()

    private val _selectedMember = MutableStateFlow<SmapGroupMember?>(null)
    val selectedMember: StateFlow<SmapGroupMember?> = _selectedMember.asStateFlow()

    // Location Data
    private val _locationLogs = MutableStateFlow<List<LocationLog>>(emptyList())
    val locationLogs: StateFlow<List<LocationLog>> = _locationLogs.asStateFlow()

    private val _locationSummary = MutableStateFlow<LocationSummary?>(null)
    val locationSummary: StateFlow<LocationSummary?> = _locationSummary.asStateFlow()

    /** 고른 멤버의 그날 일정(시작 시각 순) — 지도 마커와 시트 "이날의 일정"에 쓴다. */
    private val _daySchedules = MutableStateFlow<List<SmapSchedule>>(emptyList())
    val daySchedules: StateFlow<List<SmapSchedule>> = _daySchedules.asStateFlow()

    private val _stayTimes = MutableStateFlow<List<StayTime>>(emptyList())
    val stayTimes: StateFlow<List<StayTime>> = _stayTimes.asStateFlow()

    // Member Activity Stats (MemberID -> DailyCounts)
    private val _memberActivityStats = MutableStateFlow<Map<Int, List<DailyCount>>>(emptyMap())
    val memberActivityStats: StateFlow<Map<Int, List<DailyCount>>> = _memberActivityStats.asStateFlow()

    // Loading States
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isLoadingLogs = MutableStateFlow(false)
    val isLoadingLogs: StateFlow<Boolean> = _isLoadingLogs.asStateFlow()

    /** 새로고침 버튼으로 받는 중 — 버튼 아이콘을 돌린다. */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    // Slider State (초기값 0.0 = 시작점)
    private val _sliderValue = MutableStateFlow(0.0)
    val sliderValue: StateFlow<Double> = _sliderValue.asStateFlow()

    private val _isSliderDragging = MutableStateFlow(false)
    val isSliderDragging: StateFlow<Boolean> = _isSliderDragging.asStateFlow()

    // Messages
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // 조회 실패 상태. errorMessage(스낵바용, 표시 후 소거)와 달리 재시도 성공 전까지 유지해
    // "기록 없음"과 "불러오기 실패"를 화면에서 구분한다.
    private val _loadFailed = MutableStateFlow(false)
    val loadFailed: StateFlow<Boolean> = _loadFailed.asStateFlow()

    val subscriptionStatus: StateFlow<SubscriptionStatusResponse?> = subscriptionService.subscriptionStatus

    private val _retentionExceededMessage = MutableStateFlow<String?>(null)
    val retentionExceededMessage: StateFlow<String?> = _retentionExceededMessage.asStateFlow()

    fun clearRetentionExceeded() {
        _retentionExceededMessage.value = null
    }

    fun onLockedDateClicked(date: LocalDate) {
        val status = subscriptionStatus.value
        val days = status?.limits?.logRetentionDays ?: 2
        _retentionExceededMessage.value = "무료 회원은 최근 ${days}일의 활동 기록만 볼 수 있어요."
    }

    // Dialog States
    private val _showGroupSelector = MutableStateFlow(false)
    val showGroupSelector: StateFlow<Boolean> = _showGroupSelector.asStateFlow()

    private val _showMemberSidebar = MutableStateFlow(false)
    val showMemberSidebar: StateFlow<Boolean> = _showMemberSidebar.asStateFlow()

    private var isLoadingGroups = false
    private var activityJob: Job? = null

    init {
        loadGroups()

        // Global Event Observation
        viewModelScope.launch {
            GlobalEventBus.events.collect { event ->
                when (event) {
                    is GlobalEvent.GroupsChanged -> {
                        if (BuildConfig.DEBUG) Log.d(TAG, "[Event] Groups changed event received, refreshing data")
                        loadGroups()
                    }
                    else -> {}
                }
            }
        }
    }

    // MARK: - Data Loading

    /** 오류 화면의 "다시 시도" — 그룹이 없으면 그룹부터, 있으면 활동 데이터만 다시 조회한다. */
    fun retryLoad() {
        if (_selectedGroup.value == null) loadGroups() else loadActivityData()
    }

    private fun loadGroups() {
        if (isLoadingGroups) return
        isLoadingGroups = true
        viewModelScope.launch {
            _isLoading.value = true
            _loadFailed.value = false
            try {
                when (val result = safeApiCall { groupService.getGroups() }) {
                    is ApiResult.Success -> {
                        _groups.value = result.data
                        if (result.data.none { it.sgtIdx == _selectedGroup.value?.sgtIdx }) {
                            activityJob?.cancel()
                            _selectedGroup.value = null
                            _selectedMember.value = null
                            _members.value = emptyList()
                            _locationLogs.value = emptyList()
                            _locationSummary.value = null
                            _stayTimes.value = emptyList()
                            _memberActivityStats.value = emptyMap()
                            result.data.firstOrNull()?.let { selectGroup(it) }
                        }
                    }
                    is ApiResult.Error -> {
                        if (BuildConfig.DEBUG) Log.e(TAG, "그룹 로드 실패 (${result.code})")
                        _errorMessage.value = "그룹을 불러오지 못했습니다 (${result.code})"
                        _loadFailed.value = true
                    }
                    is ApiResult.NetworkError -> {
                        if (BuildConfig.DEBUG) Log.e(TAG, "그룹 로드 실패 - 네트워크", result.exception)
                        _errorMessage.value = "네트워크 연결을 확인해주세요"
                        _loadFailed.value = true
                    }
                }
            } finally {
                _isLoading.value = false
                isLoadingGroups = false
            }
        }
    }

    private fun loadMembers(groupId: Int) {
        viewModelScope.launch {
            when (val result = safeApiCall { groupService.getGroupMembers(groupId) }) {
                is ApiResult.Success -> {
                    if (_selectedGroup.value?.sgtIdx != groupId) return@launch
                    _members.value = result.data

                    // 현재 사용자를 기본 선택 (없으면 첫 번째 멤버)
                    if (result.data.isNotEmpty() && _selectedMember.value == null) {
                        val currentUserIdx = authService.getUserData()?.mtIdx
                        val selfMember = result.data.find { it.mtIdx == currentUserIdx }
                        selectMember(selfMember ?: result.data.first())
                    }

                    // Load activity stats for all members (for sidebar heatmap) - iOS와 동일한 그룹 API 사용
                    loadMemberStats(groupId)
                }
                is ApiResult.Error -> { if (BuildConfig.DEBUG) Log.e(TAG, "멤버 로드 실패 (${result.code})") }
                is ApiResult.NetworkError -> { if (BuildConfig.DEBUG) Log.e(TAG, "멤버 로드 실패 - 네트워크", result.exception) }
            }
        }
    }

    /**
     * 멤버별 최근 14일 기록 수(날짜 점·"최근 2주 중 n일").
     * [silent] 면 조용한 새로고침 — 실패해도 지금 보이는 점을 지우지 않고 로그만 남긴다.
     */
    private fun loadMemberStats(groupId: Int, silent: Boolean = false) {
        viewModelScope.launch {
            val result = safeApiCall { activityLogService.getDailyCountsForGroup(groupId, 14) }
            if (_selectedGroup.value?.sgtIdx != groupId) return@launch
            if (silent && result !is ApiResult.Success) {
                Log.w(TAG, "조용한 새로고침 실패(날짜별 기록 수): $result")
                return@launch
            }
            when (result) {
                is ApiResult.Success -> {
                    val response = result.data
                    if (response != null && !response.memberDailyCounts.isNullOrEmpty()) {
                        // Transform MemberDailyCount[] to Map<Int, List<DailyCount>>
                        val statsMap = response.memberDailyCounts.associate { memberCount ->
                            memberCount.memberId to (memberCount.dailyCounts ?: emptyList())
                        }
                        if (BuildConfig.DEBUG) Log.d("ActivityLogVM", "Group stats loaded: ${statsMap.size} members, Dates: ${response.startDate} ~ ${response.endDate}")
                        _memberActivityStats.value = statsMap
                    } else {
                        if (BuildConfig.DEBUG) Log.w("ActivityLogVM", "No member stats returned for group $groupId")
                        _memberActivityStats.value = emptyMap()
                    }
                }
                is ApiResult.Error -> {
                    if (BuildConfig.DEBUG) Log.e(TAG, "Failed to load group member stats (${result.code})")
                    _memberActivityStats.value = emptyMap()
                }
                is ApiResult.NetworkError -> {
                    if (BuildConfig.DEBUG) Log.e(TAG, "Failed to load group member stats - network", result.exception)
                    _memberActivityStats.value = emptyMap()
                }
            }
        }
    }

    fun loadActivityData() {
        val member = _selectedMember.value ?: return
        val dateStr = _selectedDate.value.format(dateFormatter)

        activityJob?.cancel()
        activityJob = viewModelScope.launch {
            // 화면 전체를 덮는 지도 로딩 화면은 아직 아무것도 그리지 못한 첫 로딩에만 띄운다.
            // 날짜·멤버를 바꿀 때마다 띄우면 기록을 그리는 동안 한두 프레임 남색 화면이 비쳐 전체가 깜빡였다(2026-11-20).
            // 그 뒤로는 보던 지도를 두고 시트의 "기록을 불러오는 중…"으로만 알린다.
            _isLoading.value = lastLoadedAtMs == 0L
            _isLoadingLogs.value = true
            _loadFailed.value = false
            _daySchedules.value = emptyList()
            val groupId = _selectedGroup.value?.sgtIdx
            try {
                val logsDeferred = async { safeApiCall { activityLogService.getLocationLogs(member.mtIdx, dateStr) } }
                val summaryDeferred = async { safeApiCall { activityLogService.getLocationSummary(member.mtIdx, dateStr) } }
                val stayTimesDeferred = async { safeApiCall { activityLogService.getStayTimes(member.mtIdx, dateStr) } }
                val schedulesDeferred = async { loadDaySchedules(groupId, member.mtIdx, dateStr) }

                when (val result = logsDeferred.await()) {
                    is ApiResult.Success -> {
                        _locationLogs.value = result.data.filter { it.hasValidCoordinates }
                        _sliderValue.value = 0.0
                        lastLoadedAtMs = android.os.SystemClock.elapsedRealtime()
                    }
                    is ApiResult.Error -> {
                        if (result.code == 403 && result.detailCode == SubscriptionErrorCodes.LOG_RETENTION_EXCEEDED) {
                            _locationLogs.value = emptyList()
                            _retentionExceededMessage.value = result.detailMessage ?: "무료 회원은 최근 2일의 활동 기록만 볼 수 있어요."
                            _loadFailed.value = false
                        } else {
                            _errorMessage.value = result.detailMessage ?: "활동 데이터를 불러오지 못했습니다 (${result.code})"
                            _loadFailed.value = true
                        }
                    }
                    is ApiResult.NetworkError -> {
                        _errorMessage.value = "네트워크 연결을 확인해주세요"
                        _loadFailed.value = true
                    }
                }
                when (val result = summaryDeferred.await()) {
                    is ApiResult.Success -> _locationSummary.value = result.data
                    else -> { /* error already handled above */ }
                }
                when (val result = stayTimesDeferred.await()) {
                    is ApiResult.Success -> _stayTimes.value = result.data
                    else -> { /* error already handled above */ }
                }
                when (val result = schedulesDeferred.await()) {
                    is ApiResult.Success -> _daySchedules.value = result.data
                    else -> {
                        Log.e(TAG, "그날 일정 조회 실패: $result")
                        // 이동 기록 쪽 오류 안내가 먼저 있으면 덮지 않는다
                        if (_errorMessage.value == null) _errorMessage.value = "일정을 불러오지 못했습니다"
                    }
                }
            } finally {
                if (currentCoroutineContext().isActive) {
                    _isLoading.value = false
                    _isLoadingLogs.value = false
                }
            }
        }
    }

    /**
     * 화면이 보이게 될 때·앱이 다시 앞으로 나올 때·자정을 넘길 때(ScreenActiveEffect).
     * 날짜가 바뀌었으면 오늘로 옮겨 다시 받는다 — 이전에는 어제 연 화면이 어제 날짜·어제까지의 점에 머물러
     * 오늘 기록이 없는 것처럼 보였다(2026-12-02). 같은 날이면 오래된 오늘 기록만 조용히 새로 받는다.
     */
    fun onScreenActive() {
        val now = LocalDate.now()
        if (now == _today.value) {
            refreshIfStale()
            return
        }
        _today.value = now
        // 지난 날을 골라 두었어도 오늘로 돌린다 — 날짜 줄(최근 14일)도 하루 밀려 고른 날이 빠질 수 있다.
        _selectedDate.value = now
        _selectedGroup.value?.let { loadMemberStats(it.sgtIdx, silent = true) }
        loadActivityData()
    }

    /**
     * 같은 날 다시 볼 때 — 오늘을 보고 있고 마지막으로 받은 지 2분이 넘었으면 화면을 가리지 않고 새로 받는다.
     * 로딩 표시·슬라이더 초기화·오류 안내 없이 값만 바꾼다. 실패하면 지금 보이는 기록을 그대로 두고 로그만 남긴다.
     * 첫 로딩이 아직이거나 실패한 상태(lastLoadedAtMs == 0)는 기존 로딩·다시 시도 흐름에 맡긴다.
     */
    private fun refreshIfStale() {
        if (_selectedDate.value != _today.value) return
        // 경로 막대를 끄는 중에 점이 늘면 손가락 아래 위치가 튄다 — 다음 확인 때 받는다.
        if (_isSliderDragging.value) return
        val member = _selectedMember.value ?: return
        if (activityJob?.isActive == true || lastLoadedAtMs == 0L) return
        if (android.os.SystemClock.elapsedRealtime() - lastLoadedAtMs < STALE_AFTER_MS) return
        reloadInPlace(member, userInitiated = false)
    }

    /**
     * 우상단 새로고침 버튼 — 오래됐는지와 상관없이 보고 있는 날짜(지난 날이어도)를 지금 다시 받는다.
     * 자동 갱신은 2분 조건·1분 단위 업로드 때문에 방금 이동이 늦게 보일 수 있어, 바로 확인하고 싶을 때 쓴다.
     * 날짜가 바뀌었거나 아직 한 번도 못 받은 상태면 원래의 로딩 흐름(로딩 표시·오류 화면)으로 받는다.
     */
    fun refreshNow() {
        if (_isRefreshing.value || activityJob?.isActive == true) return
        if (LocalDate.now() != _today.value) {
            onScreenActive()
            return
        }
        val group = _selectedGroup.value ?: return loadGroups()
        val member = _selectedMember.value ?: return loadMembers(group.sgtIdx)
        if (lastLoadedAtMs == 0L) return loadActivityData()
        reloadInPlace(member, userInitiated = true)
    }

    /**
     * 보던 화면을 지우지 않고 그 자리에서 다시 받는다(로딩 화면·슬라이더 초기화 없음). 날짜·멤버를 바꾸면
     * loadActivityData 가 이 작업을 취소한다. [userInitiated] 면 버튼이 돌아가고, 이동 경로를 못 받았을 때 안내한다.
     * 자동 갱신(false)은 실패해도 지금 보이는 기록을 그대로 두고 로그만 남긴다.
     */
    private fun reloadInPlace(member: SmapGroupMember, userInitiated: Boolean) {
        val dateStr = _selectedDate.value.format(dateFormatter)
        val groupId = _selectedGroup.value?.sgtIdx
        // 날짜 점(기록한 날 표시)도 그사이 생겼을 수 있어 함께 새로 받는다.
        groupId?.let { loadMemberStats(it, silent = true) }
        if (userInitiated) _isRefreshing.value = true
        activityJob = viewModelScope.launch {
            try {
                reloadInPlaceSuspend(member, groupId, dateStr, userInitiated)
            } finally {
                if (userInitiated) _isRefreshing.value = false
            }
        }
    }

    private suspend fun reloadInPlaceSuspend(member: SmapGroupMember, groupId: Int?, dateStr: String, userInitiated: Boolean) {
        coroutineScope {
            val logsDeferred = async { safeApiCall { activityLogService.getLocationLogs(member.mtIdx, dateStr) } }
            val summaryDeferred = async { safeApiCall { activityLogService.getLocationSummary(member.mtIdx, dateStr) } }
            val stayTimesDeferred = async { safeApiCall { activityLogService.getStayTimes(member.mtIdx, dateStr) } }
            val schedulesDeferred = async { loadDaySchedules(groupId, member.mtIdx, dateStr) }

            when (val result = logsDeferred.await()) {
                is ApiResult.Success -> {
                    _locationLogs.value = result.data.filter { it.hasValidCoordinates }
                    lastLoadedAtMs = android.os.SystemClock.elapsedRealtime()
                }
                else -> {
                    Log.w(TAG, "제자리 새로고침 실패(이동 경로): $result")
                    if (userInitiated) {
                        _errorMessage.value = if (result is ApiResult.NetworkError) "네트워크 연결을 확인해주세요" else "기록을 새로 받지 못했어요"
                    }
                    return@coroutineScope
                }
            }
            when (val result = summaryDeferred.await()) {
                is ApiResult.Success -> _locationSummary.value = result.data
                else -> Log.w(TAG, "제자리 새로고침 실패(활동 요약): $result")
            }
            when (val result = stayTimesDeferred.await()) {
                is ApiResult.Success -> _stayTimes.value = result.data
                else -> Log.w(TAG, "제자리 새로고침 실패(체류 기록): $result")
            }
            when (val result = schedulesDeferred.await()) {
                is ApiResult.Success -> _daySchedules.value = result.data
                else -> Log.w(TAG, "제자리 새로고침 실패(일정): $result")
            }
        }
    }

    /** 그룹을 아직 못 정했으면 일정도 없다(그룹 단위 조회라). */
    private suspend fun loadDaySchedules(groupId: Int?, memberId: Int, date: String): ApiResult<List<SmapSchedule>> =
        if (groupId == null) ApiResult.Success(emptyList())
        else safeApiCall { scheduleService.getMemberDaySchedules(groupId, memberId, date) }

    // MARK: - Date Navigation

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        if (SubscriptionPolicy.isActivityDateLocked(date, today, subscriptionStatus.value)) {
            onLockedDateClicked(date)
            return
        }
        if (!date.isAfter(today)) {
            _selectedDate.value = date
            loadActivityData()
        }
    }

    // MARK: - Selection

    fun selectGroup(group: SmapGroup) {
        activityJob?.cancel()
        _isLoading.value = false
        _isLoadingLogs.value = false
        _selectedGroup.value = group
        _showGroupSelector.value = false
        _selectedMember.value = null
        _locationLogs.value = emptyList()
        _locationSummary.value = null
        loadMembers(group.sgtIdx)
    }

    fun selectMember(member: SmapGroupMember) {
        _selectedMember.value = member
        _showMemberSidebar.value = false
        loadActivityData()
    }

    /**
     * iOS 스타일 - 멤버 + 날짜를 동시에 선택 (히트맵 셀 탭 시)
     */
    fun selectMemberAndDate(member: SmapGroupMember, date: LocalDate) {
        if (SubscriptionPolicy.isActivityDateLocked(date, LocalDate.now(), subscriptionStatus.value)) {
            onLockedDateClicked(date)
            return
        }
        _selectedMember.value = member
        _selectedDate.value = date
        _showMemberSidebar.value = false
        loadActivityData()
    }

    // MARK: - Dialog Controls

    fun toggleGroupSelector() {
        _showGroupSelector.value = !_showGroupSelector.value
    }

    fun hideGroupSelector() {
        _showGroupSelector.value = false
    }

    fun toggleMemberSidebar() {
        _showMemberSidebar.value = !_showMemberSidebar.value
    }

    fun hideMemberSidebar() {
        _showMemberSidebar.value = false
    }

    // Slider Controls
    fun setSliderValue(value: Double) {
        _sliderValue.value = value
    }

    fun setSliderDragging(dragging: Boolean) {
        _isSliderDragging.value = dragging
    }

    // MARK: - Helpers

    fun getFormattedDate(): String {
        val date = _selectedDate.value
        val formatter = DateTimeFormatter.ofPattern("M월 d일 (E)", java.util.Locale.KOREAN)
        return date.format(formatter)
    }

    fun clearError() {
        _errorMessage.value = null
    }
    
    fun getCurrentUserIdx(): Int? = authService.getUserData()?.mtIdx
}
