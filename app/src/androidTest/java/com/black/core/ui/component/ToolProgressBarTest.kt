package com.black.core.ui.component

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithTag
import com.black.app.testutil.BaseUiTest
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ToolProgressBar]가 진행값을 0~1로 잘라 접근성 범위 정보에 싣는지 검증하는 Compose UI 테스트 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ToolProgressBarTest : BaseUiTest() {

    /** 진행값을 넣어 막대를 호스팅하고 접근성 범위 정보의 현재 값을 읽음 */
    private fun currentProgress(progress: Float): Float {
        onHostActivity { activity ->
            activity.setContent {
                ToolProgressBar(progress = progress)
            }
        }
        val info = composeRule.onNodeWithTag(ToolProgressBarTestTags.BAR)
            .fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo]
        return info.current
    }

    /**
     * 범위를 넘는 진행값이 1로 잘리는지 검증
     *
     * Given:
     * - progress 1.5f
     * When:
     * - 막대를 그림
     * Then:
     * - 범위 정보의 현재 값이 1f
     */
    @Test
    fun test_01_progressClampedToRange() {
        /** Given / When **/
        val current = currentProgress(1.5f)

        /** Then **/
        assertEquals(1f, current, 0f)
    }

    /**
     * 범위 안의 진행값이 그대로 실리는지 검증
     *
     * Given:
     * - progress 0.3f
     * When:
     * - 막대를 그림
     * Then:
     * - 범위 정보의 현재 값이 0.3f
     */
    @Test
    fun test_02_progressZeroPointThreeKept() {
        /** Given / When **/
        val current = currentProgress(0.3f)

        /** Then **/
        assertEquals(0.3f, current, 0f)
    }

    /**
     * NaN 진행값이 0으로 처리되는지 검증
     *
     * Given:
     * - progress NaN
     * When:
     * - 막대를 그림
     * Then:
     * - 예외 없이 범위 정보의 현재 값이 0f
     */
    @Test
    fun test_03_nanProgressTreatedAsZero() {
        /** Given / When **/
        val current = currentProgress(Float.NaN)

        /** Then **/
        assertEquals(0f, current, 0f)
    }
}
