package com.black.core.ui.component

import android.view.HapticFeedbackConstants
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.black.app.testutil.BaseUiTest
import com.black.app.testutil.HapticRecordingView
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/**
 * [keyPressHaptics]가 누름·뗌 진동을 하드웨어 버튼처럼 요청하는지 검증하는 Compose UI 테스트
 *
 * 진동 모터가 없는 기기에서도 검증하도록 [HapticRecordingView]로 [KeyPressHaptics]를 만듦.
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class KeyPressHapticsModifierTest : BaseUiTest() {
    companion object {
        private const val KEY = "haptics_key"
    }

    private lateinit var recordingView: HapticRecordingView
    private var clickCount = 0

    /** 세로 스크롤 영역 맨 위에 진동과 클릭을 함께 단 상자를 HiltTestActivity에 setContent로 호스팅 */
    private fun hostKey(enabled: Boolean = true) {
        onHostActivity { activity ->
            recordingView = HapticRecordingView(activity)
            val haptics = KeyPressHaptics(recordingView)
            activity.setContent {
                Column(
                    modifier = Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .keyPressHaptics(haptics, enabled)
                            .clickable { clickCount++ }
                            .testTag(KEY),
                    )
                    Spacer(modifier = Modifier.height(1000.dp))
                }
            }
        }
    }

    /**
     * 탭하면 누름·뗌 진동을 차례로 요청하고 클릭도 그대로 동작하는지 검증
     *
     * Given:
     * - 스크롤 영역 안의 진동 상자
     * When:
     * - 상자 탭
     * Then:
     * - 진동 [VIRTUAL_KEY, VIRTUAL_KEY_RELEASE], 클릭 한 번
     */
    @Test
    fun test_01_tapVibratesOnPressAndRelease() {
        /** Given **/
        hostKey()

        /** When **/
        composeRule.onNodeWithTag(KEY).performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.VIRTUAL_KEY_RELEASE), recordingView.feedbacks)
        assertEquals(1, clickCount)
    }

    /**
     * 스크롤 영역 안이어도 손가락이 닿는 즉시 누름 진동을 요청하는지 검증
     *
     * Given:
     * - 스크롤 영역 안의 진동 상자
     * When:
     * - 상자를 누른 채 유지
     * Then:
     * - 진동 [VIRTUAL_KEY]
     */
    @Test
    fun test_02_pressVibratesBeforeRelease() {
        /** Given **/
        hostKey()

        /** When **/
        composeRule.onNodeWithTag(KEY).performTouchInput { down(center) }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(HapticFeedbackConstants.VIRTUAL_KEY), recordingView.feedbacks)
    }

    /**
     * 누른 채 끌어 스크롤하면 뗌 진동을 생략하는지 검증
     *
     * Given:
     * - 스크롤 영역 안의 진동 상자
     * When:
     * - 상자를 누른 채 위로 100px씩 세 번 끈 뒤 뗌
     * Then:
     * - 진동 [VIRTUAL_KEY], 클릭 없음
     */
    @Test
    fun test_03_scrollSkipsReleaseVibration() {
        /** Given **/
        hostKey()

        /** When **/
        composeRule.onNodeWithTag(KEY).performTouchInput {
            down(center)
            repeat(3) {
                moveBy(Offset(0f, -100f))
            }
            up()
        }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(HapticFeedbackConstants.VIRTUAL_KEY), recordingView.feedbacks)
        assertEquals(0, clickCount)
    }

    /**
     * 꺼진 상태면 진동을 요청하지 않는지 검증
     *
     * Given:
     * - enabled false인 진동 상자
     * When:
     * - 상자 탭
     * Then:
     * - 진동 없음
     */
    @Test
    fun test_04_disabledDoesNotVibrate() {
        /** Given **/
        hostKey(enabled = false)

        /** When **/
        composeRule.onNodeWithTag(KEY).performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(emptyList<Int>(), recordingView.feedbacks)
    }
}
