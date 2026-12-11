package com.black.feature.tvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.black.core.ui.theme.AppColors
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import kotlin.math.abs
import kotlin.math.hypot

/** 스와이프로 보는 최소 이동 거리 */
private val SWIPE_THRESHOLD = 48.dp

/**
 * 손을 뗄 때까지의 이동량([dragX], [dragY])으로 터치 패드 입력 판정
 *
 * 이동 거리가 [thresholdPx] 미만이면 탭(확인), 이상이면 가로·세로 중 더 많이 움직인 축의 방향 한 번.
 * 두 축 이동량이 같으면 가로로 봄.
 */
fun resolveTouchPadInput(dragX: Float, dragY: Float, thresholdPx: Float): TvRemoteButton {
    if (hypot(dragX, dragY) < thresholdPx) {
        return TvRemoteButton.OK
    }
    if (abs(dragX) >= abs(dragY)) {
        return if (dragX > 0) TvRemoteButton.RIGHT else TvRemoteButton.LEFT
    }
    return if (dragY > 0) TvRemoteButton.DOWN else TvRemoteButton.UP
}

/**
 * 스와이프 방향으로 위·아래·왼쪽·오른쪽, 탭으로 확인을 보내는 터치 패드
 *
 * 길게 끌어도 손을 뗄 때 한 번만 보냄.
 * 이동을 모두 소비해 화면의 세로 스크롤이 함께 움직이지 않음.
 */
@Composable
fun TvRemoteTouchPad(
    enabled: Boolean,
    onInput: (TvRemoteButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thresholdPx = with(LocalDensity.current) { SWIPE_THRESHOLD.toPx() }
    val currentOnInput by rememberUpdatedState(onInput)
    val shape = RoundedCornerShape(16.dp)
    val description = stringResource(R.string.tv_remote_touch_pad)
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .background(AppColors.ContainerBackground, shape)
            .border(1.dp, AppColors.ContainerBorder, shape)
            .semantics { contentDescription = description }
            .pointerInput(enabled, thresholdPx) {
                if (!enabled) {
                    return@pointerInput
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last: Offset = down.position
                    // 손을 뗄 때까지 마지막 위치 추적
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        last = change.position
                        change.consume()
                        if (!change.pressed) {
                            break
                        }
                    }
                    val drag = last - down.position
                    currentOnInput(resolveTouchPadInput(drag.x, drag.y, thresholdPx))
                }
            },
    )
}
