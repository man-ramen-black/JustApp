package com.black.core.ui.component

import androidx.activity.compose.setContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.black.app.testutil.BaseUiTest
import com.black.core.ui.theme.BlackTheme
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [StatusRow], [CollapsibleSectionHeader]의 누르는 영역과 리플이 보이는 모양과 맞는지 검증하는 Compose UI 테스트 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SettingRowsTest : BaseUiTest() {
    private companion object {
        const val ROW = "status_row"
        const val HEADER = "section_header"
        const val VALUE = "꺼짐"
        const val TITLE = "표시 위치"
    }

    private var clickCount = 0

    /**
     * 상태 행의 라벨을 눌러도 동작하되 리플은 상태값 버튼 상자 안에만 그려지는지 검증
     *
     * 상자 왼쪽 경계는 상태값 문구 왼쪽에서 상자 안쪽 여백 12dp를 뺀 자리.
     *
     * Given:
     * - 누를 수 있는 상태 행
     * When:
     * - 행 왼쪽 라벨 자리를 누른 채 리플이 퍼지기를 기다렸다가 뗌
     * Then:
     * - 누르는 동안 바뀐 픽셀이 있고 모두 상자 왼쪽 경계보다 오른쪽
     * - onClick 한 번
     */
    @Test
    fun test_01_statusRowRippleStaysInsideButton() {
        /** Given **/
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    StatusRow(label = "블루투스", value = VALUE, onClick = { clickCount++ }, modifier = Modifier.testTag(ROW))
                }
            }
        }
        val rowLeft = composeRule.onNodeWithTag(ROW).getUnclippedBoundsInRoot().left
        val valueLeft = composeRule.onNodeWithText(VALUE, useUnmergedTree = true).getUnclippedBoundsInRoot().left
        val boxLeft = with(composeRule.density) { (valueLeft - 12.dp - rowLeft).toPx() }

        /** When **/
        val changed = captureRippleChange(ROW) { Offset(10f, centerY) }

        /** Then **/
        assertNotNull(changed)
        // 픽셀 반올림 차이 1px 허용
        assertTrue("바뀐 영역 ${changed?.bounds}, 상자 왼쪽 $boxLeft", checkNotNull(changed).bounds.left >= boxLeft - 1)
        assertEquals(1, clickCount)
    }

    /**
     * 접는 섹션 머리는 구분선 아래 머리를 눌러야 토글되고 구분선 위 여백은 반응하지 않는지 검증
     *
     * Given:
     * - 구분선 위 여백이 24dp인 접는 섹션 머리
     * When:
     * - 여백 위쪽 끝에서 5dp 아래를 누르고, 제목 줄을 누름
     * Then:
     * - 여백을 누른 뒤 onToggle 0번, 제목 줄을 누른 뒤 1번
     */
    @Test
    fun test_02_collapsibleHeaderIgnoresGapAboveDivider() {
        /** Given **/
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    CollapsibleSectionHeader(title = TITLE, expanded = false, onToggle = { clickCount++ }, modifier = Modifier.testTag(HEADER))
                }
            }
        }
        val title = composeRule.onNodeWithText(TITLE, useUnmergedTree = true).getUnclippedBoundsInRoot()
        // 제목 위에는 제목 위 여백 12dp, 구분선, 구분선 위 여백 24dp가 차례로 있음
        val gapTop = title.top - 12.dp - 24.dp

        /** When **/
        clickRoot(title.left + 5.dp, gapTop + 5.dp)
        val gapCount = clickCount
        clickRoot(title.left + 5.dp, (title.top + title.bottom) / 2)

        /** Then **/
        assertEquals(0, gapCount)
        assertEquals(1, clickCount)
    }

    /** 루트 기준 ([x], [y]) 자리 탭 */
    private fun clickRoot(x: Dp, y: Dp) {
        composeRule.onRoot().performTouchInput { click(Offset(x.toPx(), y.toPx())) }
        composeRule.waitForIdle()
    }
}
