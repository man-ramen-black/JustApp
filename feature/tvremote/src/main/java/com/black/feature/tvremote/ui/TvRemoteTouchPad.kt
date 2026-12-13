package com.black.feature.tvremote.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.black.core.ui.component.rememberKeyPressHaptics
import com.black.core.ui.theme.AppColors
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** 스와이프로 보는 최소 이동 거리 */
private val SWIPE_THRESHOLD = 48.dp

/** 가운데 원(확인 자리) 반지름의 터치 패드 반지름 대비 비율 */
private const val CENTER_RADIUS_RATIO = 0.4f

/** 판정한 입력 자리를 밝혔다가 끄는 시간 */
private const val FLASH_MILLIS = 350

/** 판정한 입력 자리를 밝히는 색의 처음 불투명도 */
private const val FLASH_ALPHA = 0.18f

/** 방향 호 사이를 띄우는 각도 */
private const val ARC_GAP_DEGREES = 6f

/**
 * 처음 닿은 자리부터의 이동량([dragX], [dragY])으로 스와이프 방향 판정
 *
 * 이동 거리가 [thresholdPx] 미만이면 아직 스와이프가 아니라 null, 이상이면 가로·세로 중 더 많이 움직인 축의 방향.
 * 두 축 이동량이 같으면 가로로 봄.
 */
fun resolveTouchPadDirection(dragX: Float, dragY: Float, thresholdPx: Float): TvRemoteButton? {
    if (hypot(dragX, dragY) < thresholdPx) {
        return null
    }
    if (abs(dragX) >= abs(dragY)) {
        return if (dragX > 0) TvRemoteButton.RIGHT else TvRemoteButton.LEFT
    }
    return if (dragY > 0) TvRemoteButton.DOWN else TvRemoteButton.UP
}

/**
 * 터치 위치([x], [y])가 [width]×[height] 영역에 내접한 원 안인지
 *
 * 원 밖 네 모서리에서 시작한 터치는 입력으로 보지 않고 화면 스크롤로 넘기기 위함.
 */
fun isInsideTouchPad(x: Float, y: Float, width: Float, height: Float): Boolean =
    hypot(x - width / 2, y - height / 2) <= min(width, height) / 2

/**
 * 미박스 리모컨 방향 패드 모양(바깥 고리와 가운데 원)의 원형 터치 패드
 *
 * 스와이프 방향으로 위·아래·왼쪽·오른쪽, 탭으로 확인을 보냄.
 * 방향은 이동이 기준을 넘는 순간 [onHold]로 누르고 손을 뗄 때 [onRelease]로 떼어, 끌어당긴 채 있으면 버튼을 누르고 있는 것과 같음.
 * 처음 정한 방향은 손을 뗄 때까지 바꾸지 않음(대각선 떨림으로 다른 방향 키가 섞이지 않도록).
 * 탭은 손을 뗄 때 [onTap]으로 확인을 한 번 보냄.
 * 고리를 눌러도 방향 버튼이 아니라 탭(확인)이며, 원 밖 모서리에서 시작한 터치는 무시.
 * 누른 방향 호는 손을 뗄 때까지 밝히고, 뗀 뒤나 탭한 가운데 원은 잠깐 밝혔다가 끔.
 * 하드웨어 리모컨처럼 손가락이 닿을 때와 뗄 때 짧게 진동.
 * 이동을 모두 소비해 화면의 세로 스크롤이 함께 움직이지 않음.
 */
@Composable
fun TvRemoteTouchPad(
    enabled: Boolean,
    onTap: (TvRemoteButton) -> Unit,
    onHold: (TvRemoteButton) -> Unit,
    onRelease: (TvRemoteButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thresholdPx = with(LocalDensity.current) { SWIPE_THRESHOLD.toPx() }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnHold by rememberUpdatedState(onHold)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val description = stringResource(R.string.tv_remote_touch_pad)
    val scope = rememberCoroutineScope()
    val haptics = rememberKeyPressHaptics()
    var pressed by remember { mutableStateOf(false) }
    var flashTarget by remember { mutableStateOf<TvRemoteButton?>(null) }
    val flash = remember { Animatable(0f) }
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .drawBehind { drawTouchPad(pressed, flashTarget, flash.value) }
            .semantics { contentDescription = description }
            .pointerInput(enabled, thresholdPx, haptics) {
                if (!enabled) {
                    return@pointerInput
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!isInsideTouchPad(down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat())) {
                        return@awaitEachGesture
                    }
                    pressed = true
                    haptics.press()
                    var held: TvRemoteButton? = null
                    var lifted = false
                    // 손을 뗄 때까지 위치 추적, 이동이 처음 기준을 넘으면 그 방향을 누르고 밝혀 둠
                    // 제스처가 취소돼도(화면 이탈·비활성) 누른 방향을 떼고 눌림 표시를 끔
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (held == null) {
                                val drag = change.position - down.position
                                held = resolveTouchPadDirection(drag.x, drag.y, thresholdPx)?.also { direction ->
                                    flashTarget = direction
                                    scope.launch { flash.snapTo(1f) }
                                    currentOnHold(direction)
                                }
                            }
                            if (!change.pressed) {
                                lifted = true
                                break
                            }
                        }
                    } finally {
                        pressed = false
                        held?.let { currentOnRelease(it) }
                    }

                    // 뗌 진동과 함께 입력 자리를 밝혔다가 서서히 끔, 방향을 누르지 않고 뗐으면 탭(확인)
                    haptics.release()
                    val tapped = lifted && held == null
                    if (tapped) {
                        flashTarget = TvRemoteButton.OK
                        currentOnTap(TvRemoteButton.OK)
                    }
                    scope.launch {
                        if (tapped) {
                            flash.snapTo(1f)
                        }
                        flash.animateTo(0f, tween(FLASH_MILLIS))
                    }
                }
            },
    )
}

/** 바깥 고리, 판정한 입력 자리 강조, 가운데 원 순서로 터치 패드 그리기 */
private fun DrawScope.drawTouchPad(pressed: Boolean, flashTarget: TvRemoteButton?, flash: Float) {
    val radius = size.minDimension / 2
    val centerRadius = radius * CENTER_RADIUS_RATIO
    val borderWidth = 1.dp.toPx()
    val background = if (pressed) AppColors.ContainerPressed else AppColors.ContainerBackground
    val highlight = AppColors.Title.copy(alpha = FLASH_ALPHA * flash)

    // 바깥 고리
    drawCircle(background, radius)
    drawCircle(AppColors.ContainerBorder, radius - borderWidth / 2, style = Stroke(borderWidth))

    // 방향 입력이면 고리의 그 방향 호 강조
    val arcCenterAngle = when (flashTarget) {
        TvRemoteButton.RIGHT -> 0f
        TvRemoteButton.DOWN -> 90f
        TvRemoteButton.LEFT -> 180f
        TvRemoteButton.UP -> 270f
        else -> null
    }
    if (arcCenterAngle != null && flash > 0f) {
        val ringWidth = radius - centerRadius
        val arcRadius = (radius + centerRadius) / 2
        drawArc(
            color = highlight,
            startAngle = arcCenterAngle - 45f + ARC_GAP_DEGREES,
            sweepAngle = 90f - ARC_GAP_DEGREES * 2,
            useCenter = false,
            topLeft = center - Offset(arcRadius, arcRadius),
            size = Size(arcRadius * 2, arcRadius * 2),
            style = Stroke(ringWidth - borderWidth * 8),
        )
    }

    // 가운데 원(확인 자리), 확인 입력이면 강조
    drawCircle(background, centerRadius)
    if (flashTarget == TvRemoteButton.OK && flash > 0f) {
        drawCircle(highlight, centerRadius)
    }
    drawCircle(AppColors.ContainerBorder, centerRadius, style = Stroke(borderWidth))
}
