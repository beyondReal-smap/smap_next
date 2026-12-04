/**
 * 개인정보 처리방침 개정 — 이용 통계(Google 애널리틱스 for Firebase) 도입.
 *
 * 개정 안내(RevisionNotice)와 개정 전문(revised/page.tsx)이 날짜를 모두 여기서 읽는다.
 * 시행일이 정해지면 effectiveDate 만 "YYYY-MM-DD" 로 바꾸고 다시 빌드한다.
 */
export const PRIVACY_REVISION: {
  /** 개정 안내 게시일 */
  noticeDate: string;
  /**
   * [시행일] — 이용 통계 수집을 켜는 앱 업데이트 출시일. 정해지기 전에는 null.
   * earliestEffectiveDate 보다 앞설 수 없고, 정한 날짜는 시행 7일 전까지 게시한다.
   */
  effectiveDate: string | null;
  /**
   * 가장 이른 시행 가능일 = 공지일 + 30일.
   * 처리방침에는 변경 공지 기간 조항이 없어, 이용약관 제4조(약관의 효력과 변경 — 이용자에게 불리하거나 중대한 변경은 30일 전 공지)를 따른다.
   */
  earliestEffectiveDate: string;
  /** 지금 시행 중인 방침의 시행일 */
  previousEffectiveDate: string;
} = {
  noticeDate: "2026-12-04",
  effectiveDate: null,
  earliestEffectiveDate: "2027-01-03",
  previousEffectiveDate: "2026-01-08",
};

/** 시행일 표시 문구 — 정해지기 전에는 날짜 대신 안내 문구 */
export const EFFECTIVE_DATE_LABEL =
  PRIVACY_REVISION.effectiveDate ??
  `이용 통계 기능을 포함한 앱 업데이트 출시일(${PRIVACY_REVISION.earliestEffectiveDate} 이후, 확정 시 시행 7일 전까지 안내)`;

/** 개정 이력 등 짧게 쓸 곳의 시행일 표시 */
export const EFFECTIVE_DATE_SHORT_LABEL =
  PRIVACY_REVISION.effectiveDate ?? "앱 업데이트 출시일";

/** 개정 안내 표 — 현재 → 변경 */
export const PRIVACY_REVISION_CHANGES: {
  clause: string;
  before: string;
  after: string;
}[] = [
  {
    clause: "1. 개인정보 수집 항목 및 이용목적",
    before: "위치 정보, 회원 정보, 기기 정보 3종",
    after:
      "[서비스 이용 기록 (자동 수집)] 추가 — 앱 인스턴스 ID, 화면·기능 이용 기록, 기기 모델, OS·앱 버전, 언어, 접속 국가·지역·도시(IP 주소로 추정한 대략적 위치). 이용 목적: 서비스 이용 통계 분석 및 서비스 개선",
  },
  {
    clause: "3. 개인정보의 제3자에 대한 제공",
    before: "사전 동의 없이 외부에 제공하지 않음(그룹 공유 예외)",
    after: "같은 내용에, 처리위탁은 '4.'에서 따로 안내한다는 문장 추가",
  },
  {
    clause: "4. 개인정보 처리의 위탁 및 국외 이전 (신설)",
    before: "없음",
    after:
      "Google LLC에 앱 이용 통계 분석을 위탁하며, 이 과정에서 미국으로 이전. 수집일로부터 14개월 후 자동 삭제",
  },
  {
    clause: "5. 개인정보 자동 수집 장치의 설치·운영 및 거부 (신설)",
    before: "없음",
    after:
      "앱에 Google 애널리틱스(Firebase) 설치·운영, 광고 식별자 미수집, [설정] > [이용 통계 보내기]를 끄면 수집 중단(거부해도 서비스 이용 제한 없음)",
  },
  {
    clause: "조항 번호",
    before: "4. 개인정보의 파기 / 5. 개인정보 보호책임자",
    after: "6. 개인정보의 파기 / 7. 개인정보 보호책임자 (내용 변경 없음)",
  },
  {
    clause: "개정 이력 (신설)",
    before: "없음",
    after: "시행일별 개정 내용 기록",
  },
];
