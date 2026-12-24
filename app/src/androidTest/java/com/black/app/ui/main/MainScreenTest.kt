package com.black.app.ui.main

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.black.app.R
import com.black.app.testutil.BaseUiTest
import com.black.app.ui.main.permission.PermissionItem
import com.black.app.ui.main.permission.PermissionStatus
import com.black.app.ui.main.permission.PermissionsTabTestTags
import com.black.app.ui.main.records.RecordsTabTestTags
import com.black.app.ui.main.records.RecordsUiState
import com.black.app.ui.main.records.UsageSection
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolOpenSource
import com.black.app.ui.main.tool.ToolProgress
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.app.ui.main.tool.ToolsTabTestTags
import com.black.core.ui.theme.BlackTheme
import com.black.core.util.AppPermission
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/**
 * [MainScreen]의 하단 탭 틀과 도구 탭을 검증하는 Compose UI 테스트
 *
 * 도구 상태가 권한, 서비스 실행 같은 기기 상태로 갈려 HiltTestActivity에 setContent로 [MainUiState]를 주입해 분기마다 검증.
 * 폭은 기기 화면과 무관하게 `requiredWidth`로 고정.
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class MainScreenTest : BaseUiTest() {

    private val clickedTools = mutableListOf<Pair<ToolKey, ToolOpenSource>>()
    private val selectedTabs = mutableListOf<MainTab>()
    private val toggledTools = mutableListOf<Pair<ToolKey, Boolean>>()
    private val pinnedTools = mutableListOf<ToolKey>()
    private val allowedPermissions = mutableListOf<AppPermission>()
    private var stopSleepRoutineCount = 0

    /**
     * 도구 탭이 묶음 머리 셋과 도구 14개 행을 모두 그리는지 검증
     *
     * Given:
     * - 휴대폰 폭에 기본 상태로 MainScreen 호스팅
     * When:
     * - 도구 목록을 묶음 머리와 행마다 스크롤
     * Then:
     * - 묶음 머리 "기록과 루틴", "간편 도구", "게임과 영상" 표시
     * - 도구 14개 행 표시
     */
    @Test
    fun test_01_toolsTabShowsGroupsAndAllTools() {
        /** Given **/
        hostMainScreen()

        /** When, Then **/
        listOf("기록과 루틴", "간편 도구", "게임과 영상").forEach { title ->
            composeRule.onNodeWithTag(ToolsTabTestTags.LIST).performScrollToNode(hasText(title))
            assertTextDisplayed(title)
        }
        ToolKey.entries.forEach { tool ->
            scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.row(tool))
            assertTagDisplayed(ToolsTabTestTags.row(tool))
        }
    }

    /**
     * 켜진 도구와 확인 필요 도구가 있어도 머리 아래에 개수 요약을 두지 않는지 검증
     *
     * Given:
     * - 켜짐 7개 + 진행 중 1개, 확인 필요 1개 상태
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - "켜짐", "확인 필요" 글이 없음
     */
    @Test
    fun test_02_noSummaryCounts() {
        /** Given **/
        val onTools = listOf(
            ToolKey.USAGE_TIMER,
            ToolKey.DDAY,
            ToolKey.USAGE_LOG,
            ToolKey.STUDY_POPUP,
            ToolKey.FLOATING_BUTTON,
            ToolKey.TV_REMOTE,
            ToolKey.APP_INSTALL_NOTIFICATION,
        )
        val statuses = onTools.map { ToolStatus(it, ToolState.ON) } +
            runningSleepRoutine() +
            ToolStatus(ToolKey.TODO, ToolState.NEEDS_ACTION, trailing = ToolTrailing.Allow(AppPermission.EXACT_ALARM))
        hostMainScreen(uiState = MainUiState(tools = statusesWith(*statuses.toTypedArray())))

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTextNotExists("켜짐", substring = true)
        assertTextNotExists("확인 필요", substring = true)
    }

    /**
     * 꺼진 도구의 행 끝 스위치를 누르면 켜기를 요청하고 스위치가 도구 이름으로 읽히는지 검증
     *
     * Given:
     * - 기기 사용 기록 행 끝이 꺼진 스위치인 상태
     * When:
     * - 기기 사용 기록 스위치 클릭
     * Then:
     * - 스위치 낭독 이름이 "기기 사용 기록"
     * - onToggleTool(기기 사용 기록, true) 호출
     */
    @Test
    fun test_03_switchInvokesToggle() {
        /** Given **/
        val status = ToolStatus(ToolKey.USAGE_LOG, ToolState.OFF, trailing = ToolTrailing.Switch(checked = false))
        hostMainScreen(uiState = MainUiState(tools = statusesWith(status)))
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.switch(ToolKey.USAGE_LOG))

        /** When **/
        clickTag(ToolsTabTestTags.switch(ToolKey.USAGE_LOG))

        /** Then **/
        assertTagMatches(ToolsTabTestTags.switch(ToolKey.USAGE_LOG), hasContentDescription("기기 사용 기록"))
        composeRule.runOnIdle {
            assertEquals(listOf(ToolKey.USAGE_LOG to true), toggledTools)
        }
    }

    /**
     * 켜거나 끄는 중인 도구는 결과가 올 때까지 스위치를 막는지 검증
     *
     * Given:
     * - 기기 사용 기록 행 끝이 스위치이고 켜거나 끄는 중인 상태
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 기기 사용 기록 스위치 비활성
     */
    @Test
    fun test_04_switchDisabledWhileToggling() {
        /** Given **/
        val status = ToolStatus(ToolKey.USAGE_LOG, ToolState.OFF, trailing = ToolTrailing.Switch(checked = false))
        hostMainScreen(uiState = MainUiState(tools = statusesWith(status), togglingTools = setOf(ToolKey.USAGE_LOG)))
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.switch(ToolKey.USAGE_LOG))

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTagMatches(ToolsTabTestTags.switch(ToolKey.USAGE_LOG), isNotEnabled())
    }

    /**
     * 확인 필요 행의 허용 버튼을 누르면 그 권한 허용을 요청하고 버튼이 도구와 권한 이름으로 읽히는지 검증
     *
     * Given:
     * - Todo 행 끝이 정확한 알람 허용 버튼인 확인 필요 상태
     * When:
     * - Todo 허용 버튼 클릭
     * Then:
     * - 허용 버튼 낭독 문구가 "Todo의 정확한 알람 허용"
     * - onAllowPermission(정확한 알람) 호출
     */
    @Test
    fun test_05_allowInvokesPermission() {
        /** Given **/
        val status = ToolStatus(
            ToolKey.TODO,
            ToolState.NEEDS_ACTION,
            needsActionReason = ToolText(R.string.main_reason_permission_required, listOf(ToolText(AppPermission.EXACT_ALARM.labelResId))),
            trailing = ToolTrailing.Allow(AppPermission.EXACT_ALARM),
        )
        hostMainScreen(uiState = MainUiState(tools = statusesWith(status)))
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.allow(ToolKey.TODO))

        /** When **/
        clickTag(ToolsTabTestTags.allow(ToolKey.TODO))

        /** Then **/
        assertTagMatches(ToolsTabTestTags.allow(ToolKey.TODO), hasContentDescription("Todo의 정확한 알람 허용"))
        composeRule.runOnIdle {
            assertEquals(listOf(AppPermission.EXACT_ALARM), allowedPermissions)
        }
    }

    /**
     * 도구 행을 누르면 그 도구 화면 열기를 요청하는지 검증
     *
     * Given:
     * - 기본 상태로 MainScreen 호스팅
     * When:
     * - 계산기 행 클릭
     * Then:
     * - onClickTool(계산기, 도구 행) 호출
     */
    @Test
    fun test_06_rowClickOpensTool() {
        /** Given **/
        hostMainScreen()
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.row(ToolKey.CALCULATOR))

        /** When **/
        clickTag(ToolsTabTestTags.row(ToolKey.CALCULATOR))

        /** Then **/
        composeRule.runOnIdle {
            assertEquals(listOf(ToolKey.CALCULATOR to ToolOpenSource.LIST), clickedTools)
        }
    }

    /**
     * 진행 중인 고정 수면 루틴 타일이 남은 시간을 한 번만 보여 주고 종료 버튼으로 종료를 요청하는지 검증
     *
     * Given:
     * - 수면 루틴이 고정돼 있고 진행 중(상태 글에 "남은 42분" 포함, 진행 막대 정보 있음)
     * When:
     * - 타일의 종료 버튼 클릭
     * Then:
     * - 타일 글 중 "남은 42분"은 한 번만 있음(상태 글에서 빠지고 진행 막대 옆에만 표시)
     * - onStopSleepRoutine 한 번 호출
     */
    @Test
    fun test_07_runningTileShowsStop() {
        /** Given **/
        hostMainScreen(uiState = MainUiState(tools = statusesWith(runningSleepRoutine()), pinned = listOf(ToolKey.SLEEP_ROUTINE)))

        /** When **/
        clickTag(ToolsTabTestTags.STOP_BUTTON)

        /** Then **/
        val tileTexts = composeRule.onNodeWithTag(ToolsTabTestTags.tile(ToolKey.SLEEP_ROUTINE))
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .map { it.text }
        assertEquals(1, tileTexts.count { it.contains("남은 42분") })
        composeRule.runOnIdle {
            assertEquals(1, stopSleepRoutineCount)
        }
    }

    /**
     * 고정 안 된 도구 행을 길게 누르면 고정 메뉴가 뜨고 고르면 고정을 요청하는지 검증
     *
     * Given:
     * - 기본 상태(계산기는 고정 안 됨)로 MainScreen 호스팅
     * When:
     * - 계산기 행 길게 누름
     * - 뜬 메뉴 항목 클릭
     * Then:
     * - 메뉴 항목 글자 "고정"
     * - onPinTool(계산기) 호출
     */
    @Test
    fun test_08_longPressPinMenu() {
        /** Given **/
        hostMainScreen()
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.row(ToolKey.CALCULATOR))

        /** When **/
        composeRule.onNodeWithTag(ToolsTabTestTags.row(ToolKey.CALCULATOR)).performTouchInput { longClick() }
        assertTagTextContains(ToolsTabTestTags.PIN_MENU_ITEM, "고정")
        clickTag(ToolsTabTestTags.PIN_MENU_ITEM)

        /** Then **/
        composeRule.runOnIdle {
            assertEquals(listOf(ToolKey.CALCULATOR), pinnedTools)
        }
    }

    /**
     * 하단 탭을 누르면 그 탭 화면으로 바뀌는지 검증
     *
     * Given:
     * - 기본 상태로 MainScreen 호스팅(도구 탭)
     * When:
     * - 기록 탭 클릭, 다음으로 권한 탭 클릭
     * - 이미 고른 권한 탭을 한 번 더 클릭
     * Then:
     * - 기록 탭 클릭 뒤 기록 탭 목록 표시
     * - 권한 탭 클릭 뒤 권한 탭 목록 표시, 기록 탭 목록 없음
     * - onSelectTab은 바뀐 탭만 기록 탭, 권한 탭 순으로 호출
     */
    @Test
    fun test_09_tabSwitch() {
        /** Given **/
        hostMainScreen()

        /** When, Then **/
        clickTag(MainTestTags.tab(MainTab.RECORDS))
        assertTagDisplayed(RecordsTabTestTags.LIST)
        clickTag(MainTestTags.tab(MainTab.PERMISSIONS))
        assertTagDisplayed(PermissionsTabTestTags.LIST)
        assertTagNotExists(RecordsTabTestTags.LIST)
        clickTag(MainTestTags.tab(MainTab.PERMISSIONS))
        composeRule.runOnIdle {
            assertEquals(listOf(MainTab.RECORDS, MainTab.PERMISSIONS), selectedTabs)
        }
    }

    /**
     * 허용 필요 권한이 있으면 권한 탭에 개수 배지와 "허용 필요 N" 낭독 설명을 두고 없으면 배지를 숨기는지 검증
     *
     * Given:
     * - 허용 필요 권한 1개인 상태로 MainScreen 호스팅
     * When:
     * - 권한을 모두 허용됨으로 바꿈
     * Then:
     * - 바꾸기 전 배지 있음, 권한 탭 상태 설명 "허용 필요 1"
     * - 바꾼 뒤 배지 없음
     */
    @Test
    fun test_10_permissionBadge() {
        /** Given **/
        val required = PermissionItem(
            AppPermission.EXACT_ALARM,
            listOf(ToolKey.TODO, ToolKey.SLEEP_ROUTINE),
            PermissionStatus.REQUIRED,
            R.string.main_permission_condition_exact_alarm,
        )
        val uiState = mutableStateOf(MainUiState(permissions = listOf(required)))
        hostMainScreen(uiState = uiState)
        composeRule.onNodeWithTag(MainTestTags.PERMISSION_BADGE, useUnmergedTree = true).assertExists()
        assertTagMatches(
            MainTestTags.tab(MainTab.PERMISSIONS),
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "허용 필요 1"),
        )

        /** When **/
        composeRule.runOnIdle {
            uiState.value = MainUiState(permissions = listOf(required.copy(status = PermissionStatus.GRANTED)))
        }

        /** Then **/
        assertTagNotExists(MainTestTags.PERMISSION_BADGE, useUnmergedTree = true)
    }

    /**
     * 넓은 폭은 왼쪽 내비게이션 레일, 휴대폰 폭은 하단 내비게이션 바로 탭을 두는지 검증
     *
     * Given:
     * - 폭 1280dp에 기본 상태로 MainScreen 호스팅
     * When:
     * - 폭을 390dp로 바꿈
     * Then:
     * - 1280dp는 레일 있음, 하단 바 없음
     * - 390dp는 하단 바 있음, 레일 없음
     */
    @Test
    fun test_11_railOnWideScreen() {
        /** Given **/
        val width = mutableStateOf(TABLET_LANDSCAPE_WIDTH)
        hostMainScreen(width = width, uiState = mutableStateOf(MainUiState()))
        assertTagExists(MainTestTags.NAVIGATION_RAIL)
        assertTagNotExists(MainTestTags.NAVIGATION_BAR)

        /** When **/
        composeRule.runOnIdle {
            width.value = PHONE_WIDTH
        }

        /** Then **/
        assertTagDisplayed(MainTestTags.NAVIGATION_BAR)
        assertTagNotExists(MainTestTags.NAVIGATION_RAIL)
    }

    /**
     * 첫 상태를 받기 전 켜고 끄는 도구 행 끝에 스위치도 꺾쇠도 없이 스위치 폭만큼 빈 자리를 두는지 검증
     *
     * Given:
     * - 기기 사용 기록 행 끝이 빈 스위치 자리, Todo 행 끝이 꺾쇠인 상태
     * When:
     * - 기기 사용 기록 상태가 와서 꺼진 스위치로 바뀜
     * Then:
     * - 바뀌기 전 기기 사용 기록 행에 빈 스위치 자리만 있고 스위치, 꺾쇠 없음(Todo 행에는 꺾쇠 있음)
     * - 바뀐 뒤 스위치 폭이 빈 스위치 자리 폭과 같음
     */
    @Test
    fun test_12_switchPlaceholderBeforeFirstStatus() {
        /** Given **/
        val uiState = mutableStateOf(
            MainUiState(tools = statusesWith(ToolStatus(ToolKey.USAGE_LOG, trailing = ToolTrailing.SwitchPlaceholder))),
        )
        hostMainScreen(uiState)
        // 지연 목록 스크롤이 찾은 행을 맨 위로 올려 위쪽 행이 빠지므로 행마다 스크롤한 뒤 확인
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.row(ToolKey.TODO))
        composeRule.onNodeWithTag(ToolsTabTestTags.chevron(ToolKey.TODO), useUnmergedTree = true).assertExists()
        scrollListToTag(ToolsTabTestTags.LIST, ToolsTabTestTags.row(ToolKey.USAGE_LOG))
        assertTagNotExists(ToolsTabTestTags.switch(ToolKey.USAGE_LOG), useUnmergedTree = true)
        assertTagNotExists(ToolsTabTestTags.chevron(ToolKey.USAGE_LOG), useUnmergedTree = true)
        val placeholderWidth = composeRule
            .onNodeWithTag(ToolsTabTestTags.switchPlaceholder(ToolKey.USAGE_LOG), useUnmergedTree = true)
            .assertExists()
            .getBoundsInRoot()
            .width

        /** When **/
        composeRule.runOnIdle {
            uiState.value = MainUiState(
                tools = statusesWith(ToolStatus(ToolKey.USAGE_LOG, ToolState.OFF, trailing = ToolTrailing.Switch(checked = false))),
            )
        }

        /** Then **/
        assertTagNotExists(ToolsTabTestTags.switchPlaceholder(ToolKey.USAGE_LOG), useUnmergedTree = true)
        val switchWidth = composeRule.onNodeWithTag(ToolsTabTestTags.switch(ToolKey.USAGE_LOG)).getBoundsInRoot().width
        assertEquals(placeholderWidth, switchWidth)
    }

    /** 진행 중 수면 루틴 상태(남은 42분, 23:50부터 00:50까지) */
    private fun runningSleepRoutine(): ToolStatus = ToolStatus(
        tool = ToolKey.SLEEP_ROUTINE,
        state = ToolState.RUNNING,
        summary = listOf(ToolText(R.string.main_status_in_progress), ToolText(R.string.main_remain_minutes, listOf(42))),
        progress = ToolProgress(
            fraction = 0.3f,
            remainMinutes = 42,
            startTime = ToolClockTime(SLEEP_START_MILLIS),
            endTime = ToolClockTime(SLEEP_START_MILLIS + SLEEP_DURATION_MILLIS),
        ),
    )

    /** [overrides]만 바꾸고 나머지 도구는 상태 없음인 14개 상태([ToolKey] 순서) */
    private fun statusesWith(vararg overrides: ToolStatus): List<ToolStatus> {
        val byTool = overrides.associateBy { it.tool }
        return ToolKey.entries.map { byTool[it] ?: ToolStatus(it) }
    }

    /**
     * 고정 타일과 기록 탭에서 도구를 열면 연 위치를 함께 넘기는지 검증
     *
     * Given:
     * - 기본 고정(수면 루틴, 앱 사용 타이머, TV 리모컨)으로 MainScreen 호스팅
     * When:
     * - TV 리모컨 고정 타일 클릭, 기록 탭으로 바꿔 대상 앱 없음 행 클릭
     * Then:
     * - onClickTool(TV 리모컨, 고정 타일), onClickTool(앱 사용 타이머, 기록 탭) 순으로 호출
     */
    @Test
    fun test_13_openSourcePassedFromTileAndRecords() {
        /** Given **/
        val records = RecordsUiState(usage = UsageSection.NoTargetApps)
        hostMainScreen(uiState = MainUiState(records = records))

        /** When **/
        clickTag(ToolsTabTestTags.tile(ToolKey.TV_REMOTE))
        clickTag(MainTestTags.tab(MainTab.RECORDS))
        clickText(NO_TARGET_APPS)

        /** Then **/
        composeRule.runOnIdle {
            assertEquals(
                listOf(ToolKey.TV_REMOTE to ToolOpenSource.PINNED, ToolKey.USAGE_TIMER to ToolOpenSource.RECORDS),
                clickedTools,
            )
        }
    }

    /**
     * 탭을 누를 때 리플이 선택 표시 상자의 둥근 모서리 밖으로 번지지 않는지 검증
     *
     * Given:
     * - 도구 탭을 고른 MainScreen 호스팅
     * When:
     * - 기록 탭을 누른 채 리플이 퍼지기를 기다림
     * Then:
     * - 바뀐 픽셀이 있고, 그 픽셀을 담는 사각형의 네 모서리 픽셀은 그대로
     */
    @Test
    fun test_14_tabRippleKeepsRoundedCorners() {
        /** Given **/
        hostMainScreen()

        /** When **/
        val changed = captureRippleChange(MainTestTags.tab(MainTab.RECORDS)) { center }

        /** Then **/
        assertNotNull(changed)
        val bounds = checkNotNull(changed).bounds
        val corners = listOf(bounds.topLeft, bounds.topRight, bounds.bottomLeft, bounds.bottomRight)
        assertEquals(emptyList<IntOffset>(), corners.filter { it in changed.pixels })
    }

    /** MainScreen을 [width] 폭, [uiState] 상태로 HiltTestActivity에 setContent로 호스팅 */
    private fun hostMainScreen(width: Dp = PHONE_WIDTH, uiState: MainUiState = MainUiState()) =
        hostMainScreen(mutableStateOf(width), mutableStateOf(uiState))

    /** MainScreen을 [uiState] 상태로 호스팅(테스트 도중 상태를 바꿀 때 사용) */
    private fun hostMainScreen(uiState: MutableState<MainUiState>) = hostMainScreen(mutableStateOf(PHONE_WIDTH), uiState)

    /**
     * MainScreen 호스팅
     *
     * 폭과 상태를 Compose 상태로 받아 테스트 도중 바꿀 수 있고, 콜백은 호출 기록 목록에 남김.
     */
    private fun hostMainScreen(width: MutableState<Dp>, uiState: MutableState<MainUiState>) {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    MainScreen(
                        uiState = uiState.value,
                        onClickTool = { tool, source -> clickedTools.add(tool to source) },
                        onToggleTool = { tool, enabled -> toggledTools.add(tool to enabled) },
                        onPinTool = { pinnedTools.add(it) },
                        onUnpinTool = {},
                        onAllowPermission = { allowedPermissions.add(it) },
                        onStopSleepRoutine = { stopSleepRoutineCount++ },
                        onSelectTab = { selectedTabs.add(it) },
                        onExportFeatureUsage = {},
                        modifier = Modifier.requiredWidth(width.value),
                    )
                }
            }
        }
    }

    private companion object {
        /** 기록 탭 앱 사용 시간 섹션의 대상 앱 없음 행 문구 */
        const val NO_TARGET_APPS = "앱 사용 타이머 대상 앱이 없습니다."

        val PHONE_WIDTH = 390.dp
        val TABLET_LANDSCAPE_WIDTH = 1280.dp

        /** 진행 중 수면 루틴 시작 시각(값은 표시 형식과 무관한 임의 시각) */
        const val SLEEP_START_MILLIS = 1_765_727_400_000L
        const val SLEEP_DURATION_MILLIS = 60 * 60_000L
    }
}
