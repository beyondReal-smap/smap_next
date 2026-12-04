import Link from "next/link";

import {
  EFFECTIVE_DATE_LABEL,
  PRIVACY_REVISION,
  PRIVACY_REVISION_CHANGES,
} from "./revision";

/**
 * 개인정보 처리방침 개정 안내 — 현행 방침(page.tsx) 맨 위에 붙인다.
 * 시행일에 개정 전문(revised/page.tsx)으로 바꿔 끼우면 이 안내는 뺀다.
 */
export default function RevisionNotice() {
  return (
    <section className="mb-8 bg-[#EEF2F8] border-l-4 border-[#495E83] p-4 sm:p-5 rounded-r-lg text-gray-800">
      <h2 className="text-lg font-semibold mb-2 text-[#344968]">
        개인정보 처리방침 개정 안내
      </h2>
      <p className="mb-3">
        앱 이용 통계 분석 도구(Google 애널리틱스 for Firebase) 도입에 따라
        개인정보 처리방침을 아래와 같이 개정합니다. 시행일 전까지는 현재
        방침이 그대로 적용됩니다.
      </p>
      <ul className="mb-3 space-y-1">
        <li>
          <strong>공지일:</strong> {PRIVACY_REVISION.noticeDate}
        </li>
        <li>
          <strong>시행일:</strong> {EFFECTIVE_DATE_LABEL}
        </li>
      </ul>

      <div className="overflow-x-auto mb-3">
        <table className="w-full border-collapse border border-gray-300 text-sm bg-white">
          <thead>
            <tr className="bg-gray-100">
              <th className="border border-gray-300 px-3 py-2 text-left font-semibold">
                조항
              </th>
              <th className="border border-gray-300 px-3 py-2 text-left font-semibold">
                현재
              </th>
              <th className="border border-gray-300 px-3 py-2 text-left font-semibold">
                변경
              </th>
            </tr>
          </thead>
          <tbody>
            {PRIVACY_REVISION_CHANGES.map((change) => (
              <tr key={change.clause}>
                <td className="border border-gray-300 px-3 py-2 font-medium">
                  {change.clause}
                </td>
                <td className="border border-gray-300 px-3 py-2">
                  {change.before}
                </td>
                <td className="border border-gray-300 px-3 py-2">
                  {change.after}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <p className="mb-1">
        위치 정보, 이름·이메일·전화번호, 그룹명·일정 내용은 이용 통계에
        포함되지 않으며, 광고 식별자는 수집하지 않습니다.
      </p>
      <p>
        <Link
          href="/legal/privacy/revised"
          className="font-semibold text-[#344968] underline underline-offset-2"
        >
          개정 방침 전문 보기
        </Link>
      </p>
    </section>
  );
}
