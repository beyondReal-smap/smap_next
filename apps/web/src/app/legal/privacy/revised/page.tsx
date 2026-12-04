import type { Metadata } from "next";
import Link from "next/link";

import JsonLd from "@/components/JsonLd";
import { findPage } from "@/content/pages";
import { breadcrumbNode, jsonLdGraph, webPageNode } from "@/lib/jsonld";
import { pageMetadata } from "@/lib/metadata";

import {
  EFFECTIVE_DATE_LABEL,
  EFFECTIVE_DATE_SHORT_LABEL,
  PRIVACY_REVISION,
} from "@/app/legal/privacy/revision";

/**
 * 개인정보 처리방침 개정 전문 — 이용 통계(Google 애널리틱스 for Firebase) 도입.
 * 공지 기간에는 /legal/privacy/revised 로 공개하고, 시행일에 ../page.tsx 자리로 옮긴다.
 * 옮길 때 고칠 곳은 "시행일 교체" 주석 4곳(제목·함수 이름·경로·개정 예정 문단).
 */
const page = findPage("privacy")!;

// layout의 template("%s | SMAP")이 브랜드를 붙이므로 제목에서 중복을 제거했습니다.
export const metadata: Metadata = pageMetadata(page, {
  // 시행일 교체: "개인정보 처리방침"
  title: "개인정보 처리방침 (개정 예정)",
  alternates: {
    markdown: { url: `/md/${page.slug}`, title: "개인정보 처리방침 (Markdown)" },
  },
});

/** 4. 위탁 및 국외 이전 표 — [항목, 내용] */
const OUTSOURCING_ROWS: [string, string][] = [
  ["수탁자(이전받는 자)", "Google LLC"],
  [
    "연락처",
    "googlekrsupport@google.com (Google 개인정보처리방침에 안내된 문의처)",
  ],
  [
    "위탁 업무 / 이용 목적",
    "앱 이용 통계 분석(Google 애널리틱스 for Firebase)",
  ],
  [
    "이전되는 항목",
    "앱 인스턴스 ID, 화면·기능 이용 기록, 기기 모델, OS·앱 버전, 언어, 접속 국가·지역·도시",
  ],
  ["이전 국가", "미국 (Google이 운영하는 데이터센터)"],
  [
    "이전 시기 및 방법",
    "앱 이용 시 정보통신망을 통해 수시로 전송(암호화 통신)",
  ],
  [
    "보유 및 이용 기간",
    "수집일로부터 14개월 경과 후 자동 삭제. 회원 탈퇴 또는 이용 통계 수집 거부 시 그 이후로는 수집하지 않음",
  ],
];

// 시행일 교체: PrivacyPage
export default function RevisedPrivacyPage() {
  return (
    <main className="min-h-screen bg-[#F7F9FC] pt-28 pb-20 px-4">
      <JsonLd
        data={jsonLdGraph([
          webPageNode(page),
          breadcrumbNode([
            { name: "홈", path: "/" },
            // 시행일 교체: path "/legal/privacy"
            { name: "개인정보 처리방침", path: "/legal/privacy/revised" },
          ]),
        ])}
      />
      <div className="max-w-4xl mx-auto">
        <div className="bg-white rounded-2xl shadow-sm border border-gray-100 overflow-hidden">
          <div className="p-6 sm:p-10 text-sm leading-relaxed">
            <h1 className="text-2xl font-bold mb-2 text-center text-gray-900">
              개인정보 처리방침
            </h1>
            <p className="text-sm text-gray-500 mb-8 text-center">
              시행일: {EFFECTIVE_DATE_LABEL}
            </p>
            {/* 시행일 교체: 아래 문단 삭제 */}
            <p className="mb-8 -mt-4 text-center text-gray-600">
              개정 예정 방침입니다. 시행일 전까지는{" "}
              <Link href="/legal/privacy" className="underline underline-offset-2">
                현행 방침
              </Link>
              이 적용됩니다.
            </p>

            <div className="space-y-6 text-gray-800 leading-7">
              <p>
                비욘드리얼("회사"라 함)는 이용자의 개인정보를 소중하게 생각하며,
                『개인정보 보호법』 및 『위치정보의 보호 및 이용 등에 관한 법률』 등
                관련 법령을 준수하고 있습니다.
              </p>

              <p>
                본 방침은 "도착했어" 서비스 이용 시 수집되는 위치 데이터를 포함한
                개인정보의 처리 과정을 상세히 공개합니다.
              </p>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                1. 개인정보 수집 항목 및 이용목적
              </h2>
              <p>
                회사는 서비스 제공을 위해 아래와 같은 개인정보 및 기기 액세스
                권한을 수집·이용합니다.
              </p>

              <div className="overflow-x-auto mb-2">
                <table className="w-full border-collapse border border-gray-300 text-sm">
                  <thead>
                    <tr className="bg-gray-100">
                      <th className="border border-gray-300 px-3 py-2 text-left font-semibold">
                        구분
                      </th>
                      <th className="border border-gray-300 px-3 py-2 text-left font-semibold">
                        수집 항목
                      </th>
                      <th className="border border-gray-300 px-3 py-2 text-left font-semibold">
                        이용 목적
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr>
                      <td className="border border-gray-300 px-3 py-2 font-medium">
                        위치 정보 (필수)
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        실시간 GPS 위치 데이터, 이동 경로, 기기 위치 정보
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        그룹 내 실시간 위치 공유, 일정 장소 기반 알림, 위치 기반
                        서비스 제공
                      </td>
                    </tr>
                    <tr>
                      <td className="border border-gray-300 px-3 py-2 font-medium">
                        회원 정보 (필수)
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        이메일 주소, 비밀번호, 닉네임, 프로필 사진
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        서비스 가입 및 본인 확인, 사용자 식별
                      </td>
                    </tr>
                    <tr>
                      <td className="border border-gray-300 px-3 py-2 font-medium">
                        기기 정보 (필수)
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        단말기 식별번호(ID), OS 버전, 방문 기록
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        서비스 최적화 및 부정 이용 방지
                      </td>
                    </tr>
                    <tr>
                      <td className="border border-gray-300 px-3 py-2 font-medium">
                        서비스 이용 기록 (자동 수집)
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        앱 인스턴스 ID(앱 설치마다 무작위로 만들어지는 식별값),
                        화면·기능 이용 기록(본 화면, 로그인·가입 방식, 그룹·일정·장소
                        등록 여부 등), 기기 모델, OS·앱 버전, 언어, 접속
                        국가·지역·도시(IP 주소로 추정한 대략적 위치)
                      </td>
                      <td className="border border-gray-300 px-3 py-2">
                        서비스 이용 통계 분석 및 서비스 개선
                        <br />
                        (수집 방법: 앱에 포함된 Google 애널리틱스(Firebase) 도구가
                        자동으로 수집)
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <p className="text-gray-600">
                ※ 위치 공유에 쓰는 GPS 위치·이동 경로, 장소명·주소, 그룹명·일정
                내용, 이름·이메일·전화번호는 이용 통계에 포함되지 않습니다. 광고
                식별자(IDFA·광고 ID)는 수집하지 않습니다.
              </p>

              <div className="bg-amber-50 border-l-4 border-amber-500 p-4 rounded-r-lg">
                <h4 className="font-semibold text-amber-800 mb-2">
                  [중요] 위치 정보 액세스 고지
                </h4>
                <p className="text-amber-900 text-sm mb-2">
                  "도착했어"는 앱이 닫혀 있거나 사용 중이 아닐 때도 실시간 위치 공유
                  기능을 지원하기 위해 위치 데이터를 수집합니다.
                </p>
                <p className="text-amber-900 text-sm">
                  이용자가 '항상 허용'으로 설정한 경우에 한해 백그라운드에서 위치
                  정보를 액세스하며, 이는 그룹 멤버 간의 원활한 일정 및 위치
                  공유를 위한 핵심 기능입니다.
                </p>
              </div>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                2. 위치정보의 보호 및 이용 (추가)
              </h2>
              <p>
                회사는 위치기반서비스를 제공하기 위해 이용자의 위치정보를
                처리하며, 다음과 같은 원칙을 준수합니다.
              </p>
              <ul className="list-disc pl-6 space-y-2">
                <li>
                  <strong>수집 방법:</strong> GPS, Wi-Fi, 기기 센서 등을 통해
                  실시간으로 수집합니다.
                </li>
                <li>
                  <strong>보유 및 이용:</strong> 이용 목적이 달성되거나 이용자가
                  동의를 철회할 경우 즉시 파기합니다. 단, 관련 법령에 따라 기록을
                  보존해야 하는 경우 해당 기간(예: 위치정보 이용·제공사실
                  확인자료 6개월) 동안 보관합니다.
                </li>
                <li>
                  <strong>이용자 권리:</strong> 이용자는 언제든지 위치 정보 수집에
                  대한 동의를 거부하거나 철회할 수 있으며, 이 경우 서비스의
                  일부(실시간 공유 등) 이용이 제한될 수 있습니다.
                </li>
              </ul>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                3. 개인정보의 제3자에 대한 제공
              </h2>
              <p>회사는 이용자의 사전 동의 없이 개인정보를 외부에 제공하지 않습니다.</p>
              <p>
                단, 그룹 공유 기능을 선택하여 이용자가 스스로 위치 정보를 그룹
                멤버에게 노출하는 경우는 예외로 합니다.
              </p>
              <p>
                다만 서비스 운영에 필요한 업무를 외부에 맡기는 경우(처리위탁)는
                &apos;4. 개인정보 처리의 위탁 및 국외 이전&apos;에서 따로
                안내합니다.
              </p>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                4. 개인정보 처리의 위탁 및 국외 이전
              </h2>
              <p>
                회사는 서비스 개선을 위한 이용 통계 분석을 위해 아래와 같이
                개인정보 처리 업무를 위탁하고 있으며, 이 과정에서 개인정보가
                국외로 이전됩니다.
              </p>

              <div className="overflow-x-auto mb-2">
                <table className="w-full border-collapse border border-gray-300 text-sm">
                  <tbody>
                    {OUTSOURCING_ROWS.map(([label, value]) => (
                      <tr key={label}>
                        <th className="border border-gray-300 px-3 py-2 text-left font-semibold bg-gray-100 w-1/3">
                          {label}
                        </th>
                        <td className="border border-gray-300 px-3 py-2">
                          {value}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <p>
                회사는 위탁 계약 시 개인정보가 안전하게 처리되도록 필요한 사항을
                규정하고 있으며, 수탁자가 변경되면 본 방침을 통해 알려 드립니다.
              </p>
              <p>
                <strong>국외 이전 거부 방법 및 효과:</strong> 이용자는 아래
                &apos;5. 개인정보 자동 수집 장치의 설치·운영 및 거부에 관한
                사항&apos;의 방법으로 이용 통계 수집을 거부할 수 있으며,
                거부하더라도 서비스 이용에는 제한이 없습니다.
              </p>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                5. 개인정보 자동 수집 장치의 설치·운영 및 거부에 관한 사항
              </h2>
              <ol className="list-none space-y-2">
                <li>
                  ① 회사는 앱 이용 현황을 파악해 서비스를 개선하기 위해 앱에
                  Google 애널리틱스(Firebase) 분석 도구를 설치·운영합니다. 이
                  도구는 &apos;1. 개인정보 수집 항목 및 이용목적&apos;의 [서비스
                  이용 기록] 항목을 자동으로 수집합니다.
                </li>
                <li>
                  ② 회사는 이 정보를 광고나 맞춤형 광고에 사용하지 않으며, 광고
                  식별자(iOS IDFA, Android 광고 ID)를 수집하지 않고 앱 추적
                  허용(ATT) 요청도 하지 않습니다. 수집된 통계는 특정 개인을 알아볼
                  수 없는 형태로 분석합니다.
                </li>
                <li>
                  ③ 거부 방법: 앱의 [설정] &gt; [이용 통계 보내기]를 끄면 그
                  시점부터 수집이 중단되고 기기에 남은 통계 식별값이 초기화됩니다.
                  다시 켜면 그때부터 수집됩니다.
                </li>
                <li>
                  ④ 이용 통계 수집을 거부하더라도 서비스 이용에는 제한이 없습니다.
                </li>
              </ol>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                6. 개인정보의 파기
              </h2>
              <p>
                개인정보는 수집 및 이용목적이 달성되면 지체 없이 파기합니다.
                전자적 파일 형태는 복구가 불가능한 기술적 방법을 사용하여
                삭제합니다.
              </p>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                7. 개인정보 보호책임자
              </h2>
              <p>
                회사는 개인정보 및 위치정보와 관련한 고충 처리를 위하여 아래와
                같이 책임자를 지정하고 있습니다.
              </p>

              <div className="bg-gray-50 p-4 rounded-lg border-t-4 border-[#495E83]">
                <h4 className="font-semibold mb-3 text-sm">개인정보 보호책임자</h4>
                <div className="space-y-1 text-sm text-gray-700">
                  <p>
                    <strong>성명:</strong> 정진
                  </p>
                  <p>
                    <strong>전화:</strong> 070-8065-2207
                  </p>
                  <p>
                    <strong>이메일:</strong> admin@aiagnt.kr
                  </p>
                </div>
              </div>

              <h2 className="text-lg font-semibold mt-6 mb-2 text-[#344968]">
                개정 이력
              </h2>
              <ul className="list-disc pl-6 space-y-2">
                <li>
                  {EFFECTIVE_DATE_SHORT_LABEL} 시행 (공지 {PRIVACY_REVISION.noticeDate}) —
                  이용 통계(Google 애널리틱스 for Firebase) 도입: 서비스 이용 기록
                  수집 항목 추가, &apos;4. 개인정보 처리의 위탁 및 국외 이전&apos;과
                  &apos;5. 개인정보 자동 수집 장치의 설치·운영 및 거부에 관한
                  사항&apos; 신설, 이후 조항 번호 조정
                </li>
                <li>{PRIVACY_REVISION.previousEffectiveDate} 시행 — 이전 방침</li>
              </ul>
            </div>
          </div>
        </div>
      </div>
    </main>
  );
}
