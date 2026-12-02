package com.dmonster.smap.ui.common

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * 화면이 보이는 동안 "지금 다시 확인할 때"마다 [onActive] 를 부른다.
 * - 화면이 보이게 될 때(앱이 앞에 있으면 바로), 앱이 다시 앞으로 나올 때(ON_RESUME)
 * - 켜 둔 채로 날짜가 바뀌거나(자정) 시각·시간대가 바뀔 때
 * - [repeatEveryMs] 를 주면 앱이 앞에 있고 화면이 보이는 동안 그 간격마다 — 화면을 켜 둔 채 보고 있어도
 *   그사이 쌓인 기록이 반영되게(실제로 새로 받을지는 호출 쪽이 오래됐는지 보고 정한다)
 *
 * 탭 화면은 숨겨져도 ViewModel 이 살아 있어, 어제 띄운 화면이 오늘 다시 보일 때 날짜·기록이
 * 어제 기준에 머물렀다(2026-12-02). 날짜를 쓰는 탭은 이 신호에서 오늘이 바뀌었는지 확인한다.
 */
@Composable
fun ScreenActiveEffect(isVisible: Boolean, repeatEveryMs: Long? = null, onActive: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val currentOnActive = rememberUpdatedState(onActive)
    DisposableEffect(lifecycleOwner, context, isVisible) {
        if (!isVisible) return@DisposableEffect onDispose {}
        // 이미 RESUMED 면 등록 즉시 ON_RESUME 를 한 번 받는다 — 탭에 들어온 순간도 이것으로 처리된다.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) currentOnActive.value()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) currentOnActive.value()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        // 시스템 방송만 받으므로 앱 밖에 열지 않는다.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }
    if (repeatEveryMs != null) {
        LaunchedEffect(lifecycleOwner, isVisible, repeatEveryMs) {
            if (!isVisible) return@LaunchedEffect
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(repeatEveryMs)
                    currentOnActive.value()
                }
            }
        }
    }
}
