//
// ScreenActiveModifier.swift
// smap
//
// 탭 화면이 "지금 다시 확인할 때"를 한곳에서 알린다 (Android ScreenActiveEffect 와 같은 신호).

import SwiftUI
import UIKit

extension View {
    /// 화면이 보이는 동안 다시 확인할 때마다 `perform` 을 부른다.
    /// - 화면이 보이게 될 때, 앱이 다시 앞으로 나올 때
    /// - 켜 둔 채로 자정을 넘기거나 시각·시간대가 바뀔 때(significantTimeChange)
    /// - `repeatEvery` 를 주면 앱이 앞에 있고 화면이 보이는 동안 그 간격마다
    ///   (실제로 새로 받을지는 부르는 쪽이 오래됐는지 보고 정한다)
    ///
    /// 탭 화면은 숨겨져도 ViewModel 이 살아 있어, 어제 띄운 화면이 오늘 다시 보일 때 날짜·기록이
    /// 어제 기준에 머물렀다(2026-12-02). 날짜를 쓰는 탭은 이 신호에서 오늘이 바뀌었는지 확인한다.
    func onScreenActive(_ isActive: Bool, repeatEvery: TimeInterval? = nil, perform: @escaping () -> Void) -> some View {
        modifier(ScreenActiveModifier(isActive: isActive, repeatEvery: repeatEvery, perform: perform))
    }
}

private struct ScreenActiveModifier: ViewModifier {
    let isActive: Bool
    let repeatEvery: TimeInterval?
    let perform: () -> Void

    func body(content: Content) -> some View {
        content
            .onChange(of: isActive) { _, active in
                if active { perform() }
            }
            .onReceive(NotificationCenter.default.publisher(for: UIApplication.willEnterForegroundNotification)) { _ in
                if isActive { perform() }
            }
            .onReceive(NotificationCenter.default.publisher(for: UIApplication.significantTimeChangeNotification)) { _ in
                if isActive { perform() }
            }
            // 보이는 동안만 도는 주기 확인 — 숨겨지면(id 변경) 작업이 취소된다.
            .task(id: isActive) {
                guard isActive, let repeatEvery else { return }
                while true {
                    do { try await Task.sleep(for: .seconds(repeatEvery)) } catch { return } // 취소됨
                    guard UIApplication.shared.applicationState == .active else { continue }
                    perform()
                }
            }
    }
}
