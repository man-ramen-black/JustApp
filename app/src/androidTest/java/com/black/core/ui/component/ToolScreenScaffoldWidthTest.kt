package com.black.core.ui.component

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.black.app.testutil.BaseUiTest
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ToolScreenScaffold]가 콘텐츠 폭을 640dp로 제한하고 가운데 정렬하는지 검증하는 Compose UI 테스트 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ToolScreenScaffoldWidthTest : BaseUiTest() {
    companion object {
        private const val HOST = "scaffold_host"
        private const val CONTENT = "content"
    }

    /** 지정한 폭의 상자 안에 틀을 두고 폭 전체를 채우는 콘텐츠 상자를 호스팅 */
    private fun hostScaffold(hostWidth: Dp) {
        onHostActivity { activity ->
            activity.setContent {
                Box(modifier = Modifier.requiredWidth(hostWidth).testTag(HOST)) {
                    ToolScreenScaffold(title = "제목", onNavigateUp = {}) {
                        Box(modifier = Modifier.fillMaxWidth().testTag(CONTENT))
                    }
                }
            }
        }
    }

    /**
     * 넓은 화면에서 콘텐츠 폭이 제한되는지 검증
     *
     * Given:
     * - 폭 1000dp 상자 안의 틀
     * When:
     * - 폭을 채우는 콘텐츠를 그림
     * Then:
     * - 콘텐츠 폭이 640dp에서 좌우 여백 48dp를 뺀 592dp
     */
    @Test
    fun test_01_contentWidthLimitedOnWideScreen() {
        /** Given / When **/
        hostScaffold(1000.dp)

        /** Then **/
        composeRule.onNodeWithTag(CONTENT).assertWidthIsEqualTo(592.dp)
    }

    /**
     * 좁은 화면에서 콘텐츠가 폭을 채우는지 검증
     *
     * Given:
     * - 폭 360dp 상자 안의 틀
     * When:
     * - 폭을 채우는 콘텐츠를 그림
     * Then:
     * - 콘텐츠 폭이 360dp에서 좌우 여백 48dp를 뺀 312dp
     */
    @Test
    fun test_02_contentFillsNarrowScreen() {
        /** Given / When **/
        hostScaffold(360.dp)

        /** Then **/
        composeRule.onNodeWithTag(CONTENT).assertWidthIsEqualTo(312.dp)
    }

    /**
     * 넓은 화면에서 제한된 콘텐츠가 가운데 정렬되는지 검증
     *
     * Given:
     * - 폭 1000dp 상자 안의 틀
     * When:
     * - 폭을 채우는 콘텐츠를 그림
     * Then:
     * - 콘텐츠 왼쪽 좌표가 상자 왼쪽 + (1000 - 640) / 2 + 24dp
     */
    @Test
    fun test_03_contentCenteredOnWideScreen() {
        /** Given / When **/
        hostScaffold(1000.dp)

        /** Then **/
        val hostLeft = composeRule.onNodeWithTag(HOST).getUnclippedBoundsInRoot().left
        composeRule.onNodeWithTag(CONTENT).assertLeftPositionInRootIsEqualTo(hostLeft + 204.dp)
    }
}
