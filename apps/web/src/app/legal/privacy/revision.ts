/**
 * 개인정보 처리방침 개정 — 이용 통계(Google 애널리틱스 for Firebase) 도입.
 *
 * 방침 본문(page.tsx)이 시행일·공지일을 여기서 읽는다.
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
  effectiveDate: "2026-12-04", // 대표님 결정으로 공지 당일 시행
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
