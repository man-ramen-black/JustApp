package com.black.app.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.black.app.R
import com.black.app.ui.main.permission.PermissionsTab
import com.black.app.ui.main.records.RecordsTab
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolOpenSource
import com.black.app.ui.main.tool.ToolsTab
import com.black.core.ui.component.containerBox
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppShapes
import com.black.core.ui.theme.AppTypography
import com.black.core.util.AppPermission

/**
 * 메인 하단 탭
 *
 * 선언 순서가 탭 순서.
 */
enum class MainTab(@StringRes val labelResId: Int, @DrawableRes val iconResId: Int) {
    TOOLS(R.string.main_tab_tools, R.drawable.ic_apps),
    RECORDS(R.string.main_tab_records, R.drawable.ic_history),
    PERMISSIONS(R.string.main_tab_permissions, R.drawable.ic_verified_user),
}

/**
 * [MainScreen] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 상수로 공유
 */
object MainTestTags {
    const val NAVIGATION_BAR = "main_navigation_bar"
    const val NAVIGATION_RAIL = "main_navigation_rail"
    const val PERMISSION_BADGE = "main_permission_badge"

    fun tab(tab: MainTab) = "main_tab_${tab.name.lowercase()}"
}

/**
 * 이 폭 이상이면 왼쪽 내비게이션 레일, 미만이면 하단 내비게이션 바
 *
 * Material 창 크기 중간 폭 기준.
 */
private val RAIL_MIN_WIDTH = 600.dp

/**
 * 내비게이션 레일 폭
 *
 * Material 규격.
 */
private val RAIL_WIDTH = 80.dp

/** 탭 아이콘 뒤 선택 표시 상자 크기 */
private val TAB_INDICATOR_WIDTH = 56.dp
private val TAB_INDICATOR_HEIGHT = 32.dp

/**
 * 메인 화면
 *
 * 탭은 도구, 기록, 권한 세 개.
 * 폭이 [RAIL_MIN_WIDTH] 이상이면 탭을 왼쪽 내비게이션 레일, 미만이면 하단 내비게이션 바로 둠.
 * 고른 탭은 내비게이션 라우트가 아니라 화면 상태라 도구 화면에서 돌아와도 같은 탭이 보임.
 * 도구 상태가 권한, 서비스 실행 같은 기기 상태로 갈려 계측 테스트가 [uiState]를 주입해 분기마다 검증하도록 상태를 받는 함수로 공개
 * (ViewModel 연결은 [MainRoute]).
 *
 * @param onClickTool 도구 행, 타일을 누름(연 위치는 기능 사용 기록용)
 * @param onSelectTab 다른 탭으로 바꿈(기능 사용 기록용, 탭 상태는 이 화면이 보관)
 * @param initialTab 처음 보여 줄 탭(계측 테스트가 기록, 권한 탭을 바로 띄울 때 사용)
 */
@Composable
fun MainScreen(
    uiState: MainUiState,
    onClickTool: (ToolKey, ToolOpenSource) -> Unit,
    onToggleTool: (ToolKey, Boolean) -> Unit,
    onPinTool: (ToolKey) -> Unit,
    onUnpinTool: (ToolKey) -> Unit,
    onAllowPermission: (AppPermission) -> Unit,
    onStopSleepRoutine: () -> Unit,
    onSelectTab: (MainTab) -> Unit,
    onExportFeatureUsage: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: MainTab = MainTab.TOOLS,
) {
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    val selectTab: (MainTab) -> Unit = { tab ->
        if (tab != selectedTab) {
            selectedTab = tab
            onSelectTab(tab)
        }
    }
    // 탭을 바꿨다 돌아와도 그 탭의 스크롤 위치를 유지하도록 탭마다 저장 상태를 따로 둠
    val tabStateHolder = rememberSaveableStateHolder()
    val tabContent: @Composable () -> Unit = {
        tabStateHolder.SaveableStateProvider(selectedTab.name) {
            when (selectedTab) {
                MainTab.TOOLS -> ToolsTab(
                    uiState = uiState,
                    onClickTool = onClickTool,
                    onToggleTool = onToggleTool,
                    onPinTool = onPinTool,
                    onUnpinTool = onUnpinTool,
                    onAllowPermission = onAllowPermission,
                    onStopSleepRoutine = onStopSleepRoutine,
                )
                MainTab.RECORDS -> RecordsTab(
                    records = uiState.records,
                    onClickTool = { tool -> onClickTool(tool, ToolOpenSource.RECORDS) },
                    onAllowPermission = onAllowPermission,
                    onExportFeatureUsage = onExportFeatureUsage,
                )
                MainTab.PERMISSIONS -> PermissionsTab(
                    permissions = uiState.permissions,
                    onAllowPermission = onAllowPermission,
                )
            }
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.ScreenBackground)
            .statusBarsPadding(),
    ) {
        if (maxWidth >= RAIL_MIN_WIDTH) {
            Row(modifier = Modifier.fillMaxSize()) {
                MainNavigationRail(
                    selectedTab = selectedTab,
                    permissionBadgeCount = uiState.permissionBadgeCount,
                    onSelectTab = selectTab,
                )
                VerticalDivider(color = AppColors.Divider)
                // 레일이 왼쪽 시스템 바 여백을 맡으므로 콘텐츠는 아래, 오른쪽 내비게이션 바 여백만 둠
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)),
                ) {
                    tabContent()
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    tabContent()
                }
                HorizontalDivider(color = AppColors.Divider)
                MainNavigationBar(
                    selectedTab = selectedTab,
                    permissionBadgeCount = uiState.permissionBadgeCount,
                    onSelectTab = selectTab,
                )
            }
        }
    }
}

/**
 * 하단 내비게이션 바
 *
 * 시스템 내비게이션 바 여백은 [NavigationBar] 기본 여백이 맡음.
 */
@Composable
private fun MainNavigationBar(
    selectedTab: MainTab,
    permissionBadgeCount: Int,
    onSelectTab: (MainTab) -> Unit,
) {
    NavigationBar(
        modifier = Modifier.testTag(MainTestTags.NAVIGATION_BAR),
        containerColor = AppColors.ScreenBackground,
        tonalElevation = 0.dp,
    ) {
        MainTab.entries.forEach { tab ->
            MainTabItem(
                tab = tab,
                selected = tab == selectedTab,
                badgeCount = if (tab == MainTab.PERMISSIONS) permissionBadgeCount else 0,
                onClick = { onSelectTab(tab) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 왼쪽 내비게이션 레일 */
@Composable
private fun MainNavigationRail(
    selectedTab: MainTab,
    permissionBadgeCount: Int,
    onSelectTab: (MainTab) -> Unit,
) {
    NavigationRail(
        // 항목이 레일 폭을 채우도록 fillMaxWidth를 쓰므로 레일 폭을 Material 규격(80dp)으로 고정(안 하면 화면 폭까지 늘어남)
        modifier = Modifier
            .width(RAIL_WIDTH)
            .testTag(MainTestTags.NAVIGATION_RAIL),
        containerColor = AppColors.ScreenBackground,
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        MainTab.entries.forEach { tab ->
            MainTabItem(
                tab = tab,
                selected = tab == selectedTab,
                badgeCount = if (tab == MainTab.PERMISSIONS) permissionBadgeCount else 0,
                onClick = { onSelectTab(tab) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
        }
    }
}

/**
 * 탭 하나
 *
 * 선택 표시 상자 안 아이콘과 그 아래 이름.
 * Material 기본 항목의 알약 모양 선택 표시 대신 앱 공용 4dp 모서리 숯 상자를 쓰려고 직접 그림.
 * 누름 효과는 항목 전체가 아니라 선택 표시 상자에만 그림(Material 기본 항목과 같음).
 * [badgeCount]가 0보다 크면 아이콘 오른쪽 위에 개수 배지 표시. 화면 낭독기는 배지 숫자 대신 탭 상태 설명으로 "허용 필요 N"을 읽음.
 */
@Composable
private fun MainTabItem(
    tab: MainTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (selected) AppColors.Title else AppColors.Caption
    val badgeDescription = if (badgeCount > 0) stringResource(R.string.main_permission_section_required, badgeCount) else null
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                if (badgeDescription != null) {
                    stateDescription = badgeDescription
                }
            }
            .padding(vertical = 8.dp)
            .testTag(MainTestTags.tab(tab)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = TAB_INDICATOR_WIDTH, height = TAB_INDICATOR_HEIGHT)
                .then(if (selected) Modifier.containerBox() else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            // 리플을 상자 모서리 안에만 그림, 글자 크기를 키운 배지가 상자 밖으로 나가도 잘리지 않도록 clip을 상자가 아닌 이 층에만 둠
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(AppShapes.Container)
                    .indication(interactionSource, ripple()),
            )
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        MainTabBadge(count = badgeCount)
                    }
                },
            ) {
                Icon(
                    painter = painterResource(tab.iconResId),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = contentColor,
                )
            }
        }
        Text(
            text = stringResource(tab.labelResId),
            modifier = Modifier.padding(top = 4.dp),
            style = TabLabelStyle.copy(
                color = contentColor,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Normal,
            ),
        )
    }
}

/**
 * 탭 개수 배지
 *
 * 먹 바탕, 밝은 테두리와 숫자로 뒤집지 않은 표시.
 */
@Composable
private fun MainTabBadge(count: Int) {
    Badge(
        // 숫자만으로는 무슨 개수인지 알 수 없어 탭 상태 설명이 대신 읽고 배지는 낭독에서 뺌
        modifier = Modifier
            .border(1.dp, AppColors.Title, CircleShape)
            .clearAndSetSemantics { testTag = MainTestTags.PERMISSION_BADGE },
        containerColor = AppColors.ScreenBackground,
        contentColor = AppColors.Title,
    ) {
        Text(
            text = count.toString(),
            style = BadgeNumberStyle,
        )
    }
}

/**
 * 탭 이름 글자
 *
 * 한글 라벨이라 캡션의 넓힌 자간을 되돌림.
 */
private val TabLabelStyle = AppTypography.Caption.copy(letterSpacing = 0.sp, lineHeight = 16.sp)

/**
 * 배지 숫자
 *
 * 숫자 전용 모노스페이스, 영문 캡션의 넓힌 자간을 되돌림.
 */
private val BadgeNumberStyle = AppTypography.MonoCaption.copy(
    color = AppColors.Title,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.sp,
    lineHeight = 15.sp,
)
