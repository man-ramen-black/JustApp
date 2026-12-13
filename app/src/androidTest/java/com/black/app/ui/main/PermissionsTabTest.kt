package com.black.app.ui.main

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.black.app.R
import com.black.app.testutil.BaseUiTest
import com.black.app.ui.main.permission.PermissionItem
import com.black.app.ui.main.permission.PermissionStatus
import com.black.app.ui.main.permission.PermissionsTab
import com.black.app.ui.main.permission.PermissionsTabTestTags
import com.black.app.ui.main.tool.ToolKey
import com.black.core.ui.theme.BlackTheme
import com.black.core.util.AppPermission
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/**
 * [PermissionsTab]이 권한 분류별 섹션, 허용 버튼, 넓은 폭의 대응표를 그리는지 검증하는 Compose UI 테스트
 *
 * 권한 분류가 기기 권한 상태와 도구 상태로 갈려 HiltTestActivity에 setContent로 권한 행 목록을 주입해 검증.
 * 폭은 기기 화면과 무관하게 `requiredWidth`로 고정.
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PermissionsTabTest : BaseUiTest() {

    private val allowedPermissions = mutableListOf<AppPermission>()

    /**
     * 허용 필요, 허용 안 됨, 허용됨 섹션 머리에 각 개수를 붙이는지 검증
     *
     * Given:
     * - 휴대폰 폭, 허용 필요 1개, 허용 안 됨 2개, 허용됨 1개
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - "허용 필요 1", "허용 안 됨 2", "허용됨 1" 표시
     */
    @Test
    fun test_01_sectionsWithCounts() {
        /** Given **/
        hostPermissionsTab()

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        listOf("허용 필요 1", "허용 안 됨 2", "허용됨 1").forEach { title ->
            scrollListToText(title)
            assertTextDisplayed(title)
        }
    }

    /**
     * 권한 행이 그 권한을 쓰는 도구 이름들을 보여 주는지 검증
     *
     * Given:
     * - 휴대폰 폭, 정확한 알람을 Todo와 수면 루틴이 씀
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 정확한 알람 행 안에 "Todo · "와 "수면 루틴" 표시
     */
    @Test
    fun test_02_toolNamesShown() {
        /** Given **/
        hostPermissionsTab()

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        val inExactAlarmRow = hasAnyAncestor(hasTestTag(PermissionsTabTestTags.row(AppPermission.EXACT_ALARM)))
        composeRule.onNode(hasText("Todo · ") and inExactAlarmRow).assertIsDisplayed()
        composeRule.onNode(hasText("수면 루틴") and inExactAlarmRow).assertIsDisplayed()
    }

    /**
     * 허용 필요 행의 허용 버튼이 권한 이름으로 읽히고 누르면 그 권한 허용을 요청하는지 검증
     *
     * Given:
     * - 휴대폰 폭, 정확한 알람이 허용 필요
     * When:
     * - 정확한 알람 허용 버튼 클릭
     * Then:
     * - 허용 버튼 낭독 문구가 "정확한 알람 허용"
     * - 동작 조건 문구 표시
     * - onAllowPermission(정확한 알람) 호출
     */
    @Test
    fun test_03_allowRequired() {
        /** Given **/
        hostPermissionsTab()

        /** When **/
        clickTag(PermissionsTabTestTags.allow(AppPermission.EXACT_ALARM))

        /** Then **/
        assertTagMatches(PermissionsTabTestTags.allow(AppPermission.EXACT_ALARM), hasContentDescription("정확한 알람 허용"))
        composeRule.onNodeWithText("없으면 Todo 시각 알림", substring = true).assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(listOf(AppPermission.EXACT_ALARM), allowedPermissions)
        }
    }

    /**
     * 허용된 권한은 허용 버튼 없이 누를 수 없는 "허용됨" 글자만 두는지 검증
     *
     * Given:
     * - 휴대폰 폭, 사용 정보 접근이 허용됨
     * When:
     * - 사용 정보 접근 행까지 스크롤
     * Then:
     * - 사용 정보 접근 허용 버튼 없음
     * - 사용 정보 접근 행 안 "허용됨" 글자는 누를 수 없음
     */
    @Test
    fun test_04_grantedNotClickable() {
        /** Given **/
        hostPermissionsTab()

        /** When **/
        scrollListToTag(PermissionsTabTestTags.LIST, PermissionsTabTestTags.row(AppPermission.USAGE_ACCESS))

        /** Then **/
        assertTagNotExists(PermissionsTabTestTags.allow(AppPermission.USAGE_ACCESS), useUnmergedTree = true)
        composeRule.onNode(hasText("허용됨") and hasAnyAncestor(hasTestTag(PermissionsTabTestTags.row(AppPermission.USAGE_ACCESS))))
            .assertIsDisplayed()
            .assert(hasClickAction().not())
    }

    /**
     * 대응표가 들어가는 넓은 폭에서는 권한과 도구 대응표를 그리고 칸 대신 쓰는 도구 이름을 낭독하는지 검증
     *
     * Given:
     * - 폭 1232dp(태블릿 가로에서 레일을 뺀 탭 폭 근사)
     * When:
     * - 폭을 752dp(태블릿 세로에서 레일을 뺀 탭 폭 근사)로 바꿈
     * Then:
     * - 1232dp는 대응표 있음, 정확한 알람 행 칸 낭독 문구 "쓰는 도구 Todo, 수면 루틴"
     * - 752dp는 대응표 없음, 목록 표시
     */
    @Test
    fun test_05_matrixOnWide() {
        /** Given **/
        val width = mutableStateOf(TABLET_LANDSCAPE_TAB_WIDTH)
        hostPermissionsTab(width)
        assertTagExists(PermissionsTabTestTags.MATRIX)
        composeRule.onNode(hasContentDescription("쓰는 도구 Todo, 수면 루틴"), useUnmergedTree = true).assertExists()

        /** When **/
        composeRule.runOnIdle {
            width.value = TABLET_PORTRAIT_TAB_WIDTH
        }

        /** Then **/
        assertTagNotExists(PermissionsTabTestTags.MATRIX)
        assertTagDisplayed(PermissionsTabTestTags.LIST)
    }

    /** 권한 목록을 [text]가 있는 항목이 보일 때까지 스크롤(화면 밖 지연 목록 항목은 의미 트리에 없음) */
    private fun scrollListToText(text: String) {
        composeRule.onNodeWithTag(PermissionsTabTestTags.LIST).performScrollToNode(hasText(text))
    }

    /** PermissionsTab을 휴대폰 폭으로 호스팅 */
    private fun hostPermissionsTab() = hostPermissionsTab(mutableStateOf(PHONE_WIDTH))

    /** PermissionsTab을 [width] 폭, [PERMISSIONS] 목록으로 HiltTestActivity에 setContent로 호스팅 */
    private fun hostPermissionsTab(width: MutableState<Dp>) {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    PermissionsTab(
                        permissions = PERMISSIONS,
                        onAllowPermission = { allowedPermissions.add(it) },
                        modifier = Modifier.requiredWidth(width.value),
                    )
                }
            }
        }
    }

    private companion object {
        val PHONE_WIDTH = 390.dp
        val TABLET_LANDSCAPE_TAB_WIDTH = 1232.dp
        val TABLET_PORTRAIT_TAB_WIDTH = 752.dp

        /** 허용 필요 1개, 허용 안 됨 2개, 허용됨 1개(권한 탭이 받는 순서) */
        val PERMISSIONS = listOf(
            PermissionItem(
                AppPermission.EXACT_ALARM,
                listOf(ToolKey.TODO, ToolKey.SLEEP_ROUTINE),
                PermissionStatus.REQUIRED,
                R.string.main_permission_condition_exact_alarm,
            ),
            PermissionItem(
                AppPermission.OVERLAY,
                listOf(ToolKey.USAGE_TIMER, ToolKey.FLOATING_BUTTON, ToolKey.SLEEP_ROUTINE, ToolKey.STUDY_POPUP),
                PermissionStatus.NOT_GRANTED,
                R.string.main_permission_condition_overlay,
            ),
            PermissionItem(
                AppPermission.CALENDAR,
                listOf(ToolKey.DDAY),
                PermissionStatus.NOT_GRANTED,
                R.string.main_permission_condition_calendar,
            ),
            PermissionItem(
                AppPermission.USAGE_ACCESS,
                listOf(ToolKey.USAGE_TIMER, ToolKey.USAGE_LOG),
                PermissionStatus.GRANTED,
                R.string.main_permission_condition_usage_access,
            ),
        )
    }
}
