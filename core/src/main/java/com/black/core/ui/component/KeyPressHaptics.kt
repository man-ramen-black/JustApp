package com.black.core.ui.component

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView

/**
 * 하드웨어 버튼처럼 누를 때와 뗄 때의 짧은 진동
 *
 * 누름은 [HapticFeedbackConstants.VIRTUAL_KEY], 뗌은 [HapticFeedbackConstants.VIRTUAL_KEY_RELEASE](API 27 미만은 뗌 진동 없음).
 * [View.performHapticFeedback]을 쓰므로 시스템 터치 진동 설정이 꺼져 있으면 진동하지 않음.
 */
class KeyPressHaptics(private val view: View) {
    /** 누름 진동 */
    fun press() {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** 뗌 진동 */
    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE)
        }
    }
}

/** 현재 화면 View로 진동하는 [KeyPressHaptics] */
@Composable
fun rememberKeyPressHaptics(): KeyPressHaptics {
    val view = LocalView.current
    return remember(view) { KeyPressHaptics(view) }
}

/**
 * 손가락이 닿는 즉시 [KeyPressHaptics.press], 떼면 [KeyPressHaptics.release]
 *
 * 스크롤 영역 안의 clickable은 스크롤과 구분하려고 누름 상호작용을 늦게 알리므로, 상호작용 대신 포인터 입력을 Initial 단계에서 바로 관찰.
 * 입력을 소비하지 않아 함께 단 clickable은 그대로 동작하고, 스크롤·영역 밖 이동으로 제스처가 취소되면 뗌 진동을 생략.
 * [enabled]가 false면 진동하지 않음.
 */
fun Modifier.keyPressHaptics(haptics: KeyPressHaptics, enabled: Boolean = true): Modifier {
    if (!enabled) {
        return this
    }
    return pointerInput(haptics) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            haptics.press()
            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) {
                haptics.release()
            }
        }
    }
}
