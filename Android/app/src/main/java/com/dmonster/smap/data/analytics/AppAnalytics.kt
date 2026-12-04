package com.dmonster.smap.data.analytics

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import com.dmonster.smap.BuildConfig
import com.dmonster.smap.ui.myplace.PlaceKind
import com.google.firebase.analytics.FirebaseAnalytics

// 이용 통계(Firebase Analytics) — 이벤트 이름·파라미터를 이 파일 한곳에서 정한다. 화면·서비스 코드는 Firebase 를 직접 부르지 않는다.
// iOS Core/Analytics/AppAnalytics.swift 와 이름·파라미터를 똑같이 맞춘다(GA 속성 하나에 두 앱 스트림이 모인다).
//
// - 위치 공유 앱: 좌표·주소·장소명·그룹명·일정 제목·닉네임·전화번호·이메일·회원/그룹 id·사용자 입력 문자열은 보내지 않는다.
//   파라미터는 아래 열거형의 정해진 문자열과 0/1 숫자만 쓴다. setUserId 도 부르지 않는다.
// - 광고 ID·SSAID 수집, 광고 개인화 신호·광고 저장, 화면 자동 수집은 AndroidManifest meta-data 에서 끈다(AD_ID·ADSERVICES 권한도 제거).
// - 수집 기본값은 꺼짐(meta-data firebase_analytics_collection_enabled=false). 켜는 곳은 COLLECTION_ENABLED 한 곳뿐이고,
//   켠 뒤에는 이용자가 설정 › 이용 통계 보내기(기본 켬)로 끌 수 있다.

/** 화면 이름 — screen_view 의 screen_name (하단 탭 5개, iOS AnalyticsScreen) */
enum class AnalyticsScreen(val value: String) {
    HOME("home"), GROUP("group"), SCHEDULE("schedule"), MY_PLACE("my_place"), ACTIVITY_LOG("activity_log");

    companion object {
        /** MainTabScreen 탭 번호 — 0 홈, 1 그룹, 2 일정, 3 내장소, 4 활동 로그 */
        fun ofTab(index: Int): AnalyticsScreen? = entries.getOrNull(index)
    }
}

/** 로그인·가입 방식 — login 은 password·kakao·google·apple, sign_up 은 email·kakao·google·apple */
enum class AnalyticsAuthMethod(val value: String) {
    /** 아이디(전화번호·이메일) + 비밀번호 로그인 */
    PASSWORD("password"),
    /** 이메일 인증 가입 */
    EMAIL("email"),
    KAKAO("kakao"),
    GOOGLE("google"),
    APPLE("apple"),
}

/** 그룹에 들어간 경로 */
enum class AnalyticsGroupJoinVia(val value: String) {
    /** 초대 코드 입력 */
    CODE("code"),
    /** 초대 링크(딥링크) */
    LINK("link"),
}

/** 구독 결제 결과 — iOS StoreKitManager.PurchaseOutcome 과 같은 값 */
enum class AnalyticsPurchaseResult(val value: String) {
    SUCCESS("success"),
    CANCELLED("cancelled"),
    /** 결제 대기(PENDING) */
    PENDING("pending"),
    /** 결제는 끝났지만 서버 확인이 지연됨 */
    DELAYED("delayed"),
    FAILED("failed"),
}

sealed interface AnalyticsEvent {
    data class Screen(val screen: AnalyticsScreen) : AnalyticsEvent
    data class Login(val method: AnalyticsAuthMethod) : AnalyticsEvent
    data class SignUp(val method: AnalyticsAuthMethod) : AnalyticsEvent
    data object GroupCreate : AnalyticsEvent
    data class GroupJoin(val via: AnalyticsGroupJoinVia) : AnalyticsEvent
    data class ScheduleCreate(val hasPlace: Boolean) : AnalyticsEvent
    data class PlaceAdd(val kind: PlaceKind) : AnalyticsEvent
    data object PaywallView : AnalyticsEvent
    data class PurchaseResult(val result: AnalyticsPurchaseResult) : AnalyticsEvent

    /** GA 이벤트 이름 (40자 이하, 영문 소문자·밑줄). login·sign_up·screen_view 는 GA 권장 이벤트 이름을 그대로 쓴다 */
    val name: String
        get() = when (this) {
            is Screen -> FirebaseAnalytics.Event.SCREEN_VIEW
            is Login -> FirebaseAnalytics.Event.LOGIN
            is SignUp -> FirebaseAnalytics.Event.SIGN_UP
            GroupCreate -> "group_create"
            is GroupJoin -> "group_join"
            is ScheduleCreate -> "schedule_create"
            is PlaceAdd -> "place_add"
            PaywallView -> "paywall_view"
            is PurchaseResult -> "purchase_result"
        }

    /** GA 파라미터 — 열거값 문자열과 0/1 숫자만. 참·거짓은 0/1 (iOS 와 같은 값) */
    val params: Map<String, Any>
        get() = when (this) {
            is Screen -> mapOf(
                FirebaseAnalytics.Param.SCREEN_NAME to screen.value,
                FirebaseAnalytics.Param.SCREEN_CLASS to screen.value,
            )
            is Login -> mapOf(FirebaseAnalytics.Param.METHOD to method.value)
            is SignUp -> mapOf(FirebaseAnalytics.Param.METHOD to method.value)
            GroupCreate, PaywallView -> emptyMap()
            is GroupJoin -> mapOf("via" to via.value)
            is ScheduleCreate -> mapOf("has_place" to if (hasPlace) 1 else 0)
            // 병원·종교 시설은 건강·신념을 드러내는 민감정보에 가까워 '기타'로 묶어 보낸다(iOS 와 같음)
            is PlaceAdd -> mapOf("place_kind" to (if (kind == PlaceKind.Hospital || kind == PlaceKind.Religion) PlaceKind.Other else kind).key)
            is PurchaseResult -> mapOf("result" to result.value)
        }
}

object AppAnalytics {
    private const val TAG = "Analytics"

    /**
     * 수집 스위치 — 개인정보처리방침 개정 전까지 false.
     * 켤 때는 이 값만 true 로 바꿔 출시한다(iOS AppAnalytics.collectionEnabled 도 함께). Manifest 의 false 는 그대로 둔다 —
     * init 전 짧은 구간을 막는 기본값이고, 실제 켜고 끄는 것은 init 이 매 실행 정한다
     */
    const val COLLECTION_ENABLED = false

    /** 설정 '이용 통계 보내기' 저장 파일·키 — 로그아웃이 지우는 인증 prefs 와 분리한다(기기 설정이라 로그아웃해도 남긴다) */
    private const val PREFS_NAME = "smap_analytics"
    private const val OPT_IN_KEY = "opt_in"

    /** 설정 화면에 토글을 보일지 — 방침 개정 전(COLLECTION_ENABLED = false)에는 숨긴다 */
    const val SHOWS_SETTING = COLLECTION_ENABLED

    @Volatile private var firebase: FirebaseAnalytics? = null
    @Volatile private var prefs: SharedPreferences? = null

    /** Debug 빌드는 DebugView 를 켰을 때만 — init 에서 정한다 */
    @Volatile private var buildAllows = false

    /** 이용자 선택 — 저장값이 없으면 켬(기본 켬) */
    val optIn: Boolean
        get() = checkNotNull(prefs) { "AppAnalytics.init 전에 optIn 조회" }.getBoolean(OPT_IN_KEY, true)

    /** 실제 수집 여부 = 코드 스위치 AND 이용자 선택 AND 빌드 조건. 꺼져 있으면 Firebase 를 아예 부르지 않는다 */
    @Volatile var isEnabled = false
        private set

    /**
     * 앱 시작 때 한 번(SmapApplication.onCreate). SDK 는 이 값을 기기에 저장하므로 매 실행 명시적으로 정한다.
     * Debug 빌드는 에뮬레이터·개발 기록이 운영 통계에 섞이지 않게, DebugView 를 켰을 때만
     * (adb shell setprop debug.firebase.analytics.app com.dmonster.smap) 수집한다
     */
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        buildAllows = !BuildConfig.DEBUG || debugViewTarget() == context.packageName
        firebase = FirebaseAnalytics.getInstance(context)
        applyCollection()
    }

    /**
     * 설정 토글을 바꿀 때. 저장하고 즉시 SDK 에 반영한다. 끄면 기기에 쌓인 통계와 앱 인스턴스 ID 를 지운다 —
     * 다시 켜면 새 ID 로 시작해 끄기 전 기록과 이어지지 않는다
     */
    fun setOptIn(on: Boolean) {
        checkNotNull(prefs) { "AppAnalytics.init 전에 setOptIn" }.edit().putBoolean(OPT_IN_KEY, on).apply()
        applyCollection()
        if (!on) checkNotNull(firebase).resetAnalyticsData()
    }

    private fun applyCollection() {
        val instance = checkNotNull(firebase) { "AppAnalytics.init 전에 수집 설정" }
        val enabled = COLLECTION_ENABLED && optIn && buildAllows
        isEnabled = enabled
        instance.setAnalyticsCollectionEnabled(enabled)
        val reason = when {
            enabled -> ""
            !COLLECTION_ENABLED -> " (코드 스위치 꺼짐)"
            !optIn -> " (이용자 설정)"
            else -> " (Debug — debug.firebase.analytics.app 로 켬)"
        }
        Log.i(TAG, "수집 ${if (enabled) "켜짐" else "꺼짐"}$reason")
    }

    fun log(event: AnalyticsEvent) {
        if (!isEnabled) return
        val instance = firebase ?: return
        instance.logEvent(event.name, event.params.toBundle())
    }

    /** Debug 빌드에서만 읽는 시스템 속성(DebugView 대상 앱). 읽지 못하면 null — 그때는 수집하지 않는다 */
    private fun debugViewTarget(): String? = try {
        val cls = Class.forName("android.os.SystemProperties")
        (cls.getMethod("get", String::class.java).invoke(null, "debug.firebase.analytics.app") as? String)
            ?.takeIf { it.isNotEmpty() }
    } catch (e: ReflectiveOperationException) {
        Log.w(TAG, "DebugView 속성을 읽지 못함", e)
        null
    }

    private fun Map<String, Any>.toBundle(): Bundle = Bundle().also { bundle ->
        for ((key, value) in this) {
            when (value) {
                is Int -> bundle.putLong(key, value.toLong())
                is String -> bundle.putString(key, value)
                else -> error("분석 파라미터 형식 아님: $key=$value")
            }
        }
    }
}
