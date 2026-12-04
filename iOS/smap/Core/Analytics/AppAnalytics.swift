//
//  AppAnalytics.swift
//  smap
//
//  이용 통계(Firebase Analytics) — 이벤트 이름·파라미터를 이 파일 한곳에서 정한다. 화면·서비스 코드는 Firebase 를 직접 부르지 않는다.
//  Android data/analytics/AppAnalytics.kt 와 이름·파라미터를 똑같이 맞춘다(GA 속성 하나에 두 앱 스트림이 모인다).
//
//  - 위치 공유 앱: 좌표·주소·장소명·그룹명·일정 제목·닉네임·전화번호·이메일·회원/그룹 id·사용자 입력 문자열은 보내지 않는다.
//    파라미터는 아래 열거형의 정해진 문자열과 0/1 숫자만 쓴다. setUserID 도 부르지 않는다.
//  - 광고 식별자를 쓰지 않는다: Firebase/AnalyticsWithoutAdIdSupport(IDFA 미사용, ATT 창 없음).
//    IDFV·광고 개인화 신호·광고 저장·자동 화면 수집은 Info.plist 에서 끈다.
//  - 수집 기본값은 꺼짐(Info.plist FIREBASE_ANALYTICS_COLLECTION_ENABLED = NO). 켜는 곳은 collectionEnabled 한 곳뿐이고,
//    켠 뒤에는 이용자가 설정 › 이용 통계 보내기(기본 켬)로 끌 수 있다.
//

import FirebaseAnalytics
import Foundation

/// 화면 이름 — screen_view 의 screen_name (하단 탭 5개)
enum AnalyticsScreen: String {
    case home
    case group
    case schedule
    case myPlace = "my_place"
    case activityLog = "activity_log"

    /// MainTabView 탭 번호 — 0 홈, 1 그룹, 2 일정, 3 내장소, 4 활동 로그
    init?(tabIndex: Int) {
        switch tabIndex {
        case 0: self = .home
        case 1: self = .group
        case 2: self = .schedule
        case 3: self = .myPlace
        case 4: self = .activityLog
        default: return nil
        }
    }
}

/// 로그인·가입 방식 — login 은 password·kakao·google·apple, sign_up 은 email·kakao·google·apple
enum AnalyticsAuthMethod: String {
    /// 아이디(전화번호·이메일) + 비밀번호 로그인
    case password
    /// 이메일 인증 가입
    case email
    case kakao
    case google
    case apple
}

/// 그룹에 들어간 경로
enum AnalyticsGroupJoinVia: String {
    /// 초대 코드 입력
    case code
    /// 초대 링크(딥링크)
    case link
}

/// 구독 결제 결과 — StoreKitManager.PurchaseOutcome 과 Android BillingManager 상태를 같은 값으로 모은다
enum AnalyticsPurchaseResult: String {
    case success
    case cancelled
    /// 승인 대기(자녀 계정 구매 요청 등)
    case pending
    /// 결제는 끝났지만 서버 확인이 지연됨
    case delayed
    case failed
}

enum AnalyticsEvent {
    case screen(AnalyticsScreen)
    case login(AnalyticsAuthMethod)
    case signUp(AnalyticsAuthMethod)
    case groupCreate
    case groupJoin(AnalyticsGroupJoinVia)
    case scheduleCreate(hasPlace: Bool)
    case placeAdd(PlaceKind)
    case paywallView
    case purchaseResult(AnalyticsPurchaseResult)

    /// GA 이벤트 이름 (40자 이하, 영문 소문자·밑줄). login·sign_up·screen_view 는 GA 권장 이벤트 이름을 그대로 쓴다
    var name: String {
        switch self {
        case .screen: return AnalyticsEventScreenView
        case .login: return AnalyticsEventLogin
        case .signUp: return AnalyticsEventSignUp
        case .groupCreate: return "group_create"
        case .groupJoin: return "group_join"
        case .scheduleCreate: return "schedule_create"
        case .placeAdd: return "place_add"
        case .paywallView: return "paywall_view"
        case .purchaseResult: return "purchase_result"
        }
    }

    /// GA 파라미터 — 열거값 문자열과 0/1 숫자만. 참·거짓은 0/1 (Android 와 같은 값)
    var parameters: [String: Any] {
        switch self {
        case .screen(let screen):
            return [AnalyticsParameterScreenName: screen.rawValue, AnalyticsParameterScreenClass: screen.rawValue]
        case .login(let method), .signUp(let method):
            return [AnalyticsParameterMethod: method.rawValue]
        case .groupCreate, .paywallView:
            return [:]
        case .groupJoin(let via):
            return ["via": via.rawValue]
        case .scheduleCreate(let hasPlace):
            return ["has_place": hasPlace ? 1 : 0]
        case .placeAdd(let kind):
            // 병원·종교 시설은 건강·신념을 드러내는 민감정보에 가까워 '기타'로 묶어 보낸다(Android 와 같음)
            let sent: PlaceKind = (kind == .hospital || kind == .religion) ? .other : kind
            return ["place_kind": sent.rawValue]
        case .purchaseResult(let result):
            return ["result": result.rawValue]
        }
    }
}

enum AppAnalytics {
    /// 수집 스위치 — 개인정보처리방침 개정 전까지 false.
    /// 켤 때는 이 값만 true 로 바꿔 출시한다(Android AppAnalytics.COLLECTION_ENABLED 도 함께). Info.plist 의 NO 는 그대로 둔다 —
    /// start() 전 짧은 구간을 막는 기본값이고, 실제 켜고 끄는 것은 start() 가 매 실행 정한다
    static let collectionEnabled = false

    /// Debug 빌드는 시뮬레이터·개발 기록이 운영 통계에 섞이지 않게, -FIRDebugEnabled 실행 인자로 DebugView 를 볼 때만 수집한다
    private static var buildAllows: Bool {
        #if DEBUG
        return ProcessInfo.processInfo.arguments.contains("-FIRDebugEnabled")
        #else
        return true
        #endif
    }

    /// 설정 '이용 통계 보내기' 저장 키 — 설정 화면이 @AppStorage 로 같은 키를 읽는다. 기기 설정이라 로그아웃해도 남긴다
    static let optInKey = "analytics.optIn"

    /// 이용자 선택 — 저장값이 없으면 켬(기본 켬)
    static var optIn: Bool { UserDefaults.standard.object(forKey: optInKey) as? Bool ?? true }

    /// 설정 화면에 토글을 보일지 — 방침 개정 전(collectionEnabled = false)에는 숨긴다
    static var showsSetting: Bool { collectionEnabled }

    /// 실제 수집 여부 = 코드 스위치 AND 이용자 선택 AND 빌드 조건
    static var isEnabled: Bool { collectionEnabled && optIn && buildAllows }

    /// FirebaseApp.configure() 직후 한 번(AppDelegate). SDK 는 이 값을 기기에 저장하므로 매 실행 명시적으로 정한다 —
    /// 3.3.8 까지 광고 ID 지원 Analytics 가 기본 켜짐으로 자동 수집하던 설치본도 여기서 꺼진다
    static func start() {
        applyCollection()
    }

    /// 설정 토글을 바꿀 때. 저장하고 즉시 SDK 에 반영한다. 끄면 기기에 쌓인 통계와 앱 인스턴스 ID 를 지운다 —
    /// 다시 켜면 새 ID 로 시작해 끄기 전 기록과 이어지지 않는다
    static func setOptIn(_ on: Bool) {
        UserDefaults.standard.set(on, forKey: optInKey)
        applyCollection()
        if !on { Analytics.resetAnalyticsData() }
    }

    private static func applyCollection() {
        let enabled = isEnabled
        Analytics.setAnalyticsCollectionEnabled(enabled)
        let reason: String
        if enabled { reason = "" }
        else if !collectionEnabled { reason = " (코드 스위치 꺼짐)" }
        else if !optIn { reason = " (이용자 설정)" }
        else { reason = " (Debug — -FIRDebugEnabled 로 켬)" }
        print("[Analytics] 수집", enabled ? "켜짐" : "꺼짐" + reason)
    }

    /// 꺼져 있으면 Firebase 를 아예 부르지 않는다. logEvent 는 스레드 안전해서 어느 스레드에서 불러도 된다
    static func log(_ event: AnalyticsEvent) {
        guard isEnabled else { return }
        Analytics.logEvent(event.name, parameters: event.parameters)
    }
}
