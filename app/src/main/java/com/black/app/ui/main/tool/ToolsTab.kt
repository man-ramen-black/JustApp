package com.black.app.ui.main.tool

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.black.app.R
import com.black.app.ui.main.MAIN_TAB_COLUMN_GAP
import com.black.app.ui.main.MAIN_TAB_COLUMN_MIN_WIDTH
import com.black.app.ui.main.MAIN_TAB_HORIZONTAL_PADDING
import com.black.app.ui.main.MainAllowButton
import com.black.app.ui.main.MainScreen
import com.black.app.ui.main.MainTabTitle
import com.black.app.ui.main.MainUiState
import com.black.core.ui.component.ActionButton
import com.black.core.ui.component.AppSwitch
import com.black.core.ui.component.ContainerIconBox
import com.black.core.ui.component.NavigationChevron
import com.black.core.ui.component.SectionHeader
import com.black.core.ui.component.ToolProgressBar
import com.black.core.ui.component.containerBox
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppShapes
import com.black.core.ui.theme.AppTypography
import com.black.core.util.AppPermission
import com.black.core.util.DataUtil
import java.util.Locale

/**
 * [ToolsTab] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 공유
 */
object ToolsTabTestTags {
    const val LIST = "tools_tab_list"
    const val DATE = "tools_tab_date"
    const val SUMMARY = "tools_tab_summary"
    const val STOP_BUTTON = "tools_tab_stop_button"
    const val PIN_MENU_ITEM = "tools_tab_pin_menu_item"

    fun row(tool: ToolKey) = "tool_row_${tool.name.lowercase()}"

    fun tile(tool: ToolKey) = "tool_tile_${tool.name.lowercase()}"

    fun switch(tool: ToolKey) = "tool_switch_${tool.name.lowercase()}"

    fun allow(tool: ToolKey) = "tool_allow_${tool.name.lowercase()}"

    fun switchPlaceholder(tool: ToolKey) = "tool_switch_placeholder_${tool.name.lowercase()}"

    fun chevron(tool: ToolKey) = "tool_chevron_${tool.name.lowercase()}"
}

/** 머리 날짜의 숫자 부분 형식 */
private const val DATE_PATTERN = "yyyy.MM.dd"

/**
 * 머리 날짜의 요일 형식
 *
 * `Locale.KOREA`에서 "월요일".
 */
private const val WEEKDAY_PATTERN = "EEEE"

/**
 * 도구 행 최소 높이
 *
 * 휴대폰과 넓은 화면 공통.
 */
private val ROW_MIN_HEIGHT = 64.dp

/**
 * 묶음이 여러 열인 넓은 화면의 고정한 도구 섹션 머리 위 여백
 *
 * 태블릿 가로(1280x800dp)에서 가장 긴 묶음(6행)까지 첫 화면에 들어가도록 휴대폰 섹션 머리 위 여백(24dp)보다 줄임.
 */
private val WIDE_PINNED_HEADER_TOP_PADDING = 8.dp

/**
 * 묶음이 여러 열인 넓은 화면의 묶음 섹션 머리 위 여백
 *
 * [WIDE_PINNED_HEADER_TOP_PADDING]과 같은 이유로 휴대폰 섹션 머리 위 여백(24dp)보다 줄임.
 */
private val WIDE_GROUP_HEADER_TOP_PADDING = 12.dp

/**
 * 고정 타일 칸 수
 *
 * 휴대폰 2열, 묶음이 세 열로 나란히 놓이는 넓은 화면은 한 줄 4칸.
 */
private const val PINNED_COLUMNS_NARROW = 2
private const val PINNED_COLUMNS_WIDE = 4

/** 진행 중 타일이 차지하는 칸 수 */
private const val RUNNING_TILE_SPAN = 2

/**
 * [MainScreen]의 도구 탭
 *
 * 위에서부터 머리(앱 이름과 날짜), 켜짐과 확인 필요 요약, 고정한 도구 타일, 묶음별 도구 행.
 * 콘텐츠 폭에 들어가는 만큼 묶음을 열로 나란히 놓고(최대 세 열), 한 열이면 지연 목록, 여러 열이면 세로 스크롤 열로 그림.
 * 묶음이 세 열이면 고정 타일을 한 줄 4칸에 놓고 진행 중 타일은 두 칸에 진행 막대를 옆으로 둠.
 * 상태가 오기 전 첫 프레임([MainUiState] 기본값)도 그대로 그림.
 */
@Composable
fun ToolsTab(
    uiState: MainUiState,
    onClickTool: (ToolKey) -> Unit,
    onToggleTool: (ToolKey, Boolean) -> Unit,
    onPinTool: (ToolKey) -> Unit,
    onUnpinTool: (ToolKey) -> Unit,
    onAllowPermission: (AppPermission) -> Unit,
    onStopSleepRoutine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusByTool = remember(uiState.tools) { uiState.tools.associateBy { it.tool } }
    val pinnedStatuses = uiState.pinned.map { tool -> statusByTool[tool] ?: ToolStatus(tool) }
    val groups = remember(uiState.tools) {
        ToolGroup.entries.map { group -> group to uiState.tools.filter { it.tool.group == group } }
    }
    val rowContent: @Composable (ToolStatus) -> Unit = { status ->
        ToolRow(
            status = status,
            toggling = status.tool in uiState.togglingTools,
            pinned = status.tool in uiState.pinned,
            onClick = { onClickTool(status.tool) },
            onToggle = { enabled -> onToggleTool(status.tool, enabled) },
            onPin = { onPinTool(status.tool) },
            onUnpin = { onUnpinTool(status.tool) },
            onAllow = onAllowPermission,
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val contentWidth = maxWidth - MAIN_TAB_HORIZONTAL_PADDING * 2
        val groupColumns = groupColumnCount(contentWidth)
        val pinnedColumns = if (groupColumns >= ToolGroup.entries.size) PINNED_COLUMNS_WIDE else PINNED_COLUMNS_NARROW
        val tileGap = if (groupColumns == 1) 8.dp else 16.dp
        val pinnedLayout = PinnedLayout(
            columns = pinnedColumns,
            unitWidth = (contentWidth - tileGap * (pinnedColumns - 1)) / pinnedColumns,
            gap = tileGap,
            horizontalRunning = pinnedColumns == PINNED_COLUMNS_WIDE,
        )
        val pinnedRows = pinnedTileRows(pinnedStatuses, pinnedColumns)

        if (groupColumns == 1) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(ToolsTabTestTags.LIST),
                contentPadding = PaddingValues(start = MAIN_TAB_HORIZONTAL_PADDING, end = MAIN_TAB_HORIZONTAL_PADDING, bottom = 24.dp),
            ) {
                item(key = "header") {
                    ToolsHeader(
                        counts = uiState.counts,
                        wide = false,
                    )
                }
                if (pinnedRows.isNotEmpty()) {
                    item(key = "pinned_title") {
                        Column {
                            SectionHeader(title = stringResource(R.string.main_pinned_title))
                        }
                    }
                    itemsIndexed(pinnedRows, key = { index, _ -> "pinned_$index" }) { index, statuses ->
                        PinnedTileRow(
                            statuses = statuses,
                            layout = pinnedLayout,
                            onClickTool = onClickTool,
                            onStopSleepRoutine = onStopSleepRoutine,
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else tileGap),
                        )
                    }
                }
                groups.forEach { (group, statuses) ->
                    item(key = "group_${group.name}") {
                        Column {
                            SectionHeader(title = stringResource(group.titleResId))
                        }
                    }
                    itemsIndexed(statuses, key = { _, status -> status.tool.name }) { index, status ->
                        Column {
                            if (index > 0) {
                                HorizontalDivider(color = AppColors.Divider)
                            }
                            rowContent(status)
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag(ToolsTabTestTags.LIST)
                    .padding(start = MAIN_TAB_HORIZONTAL_PADDING, end = MAIN_TAB_HORIZONTAL_PADDING, bottom = 24.dp),
            ) {
                ToolsHeader(
                    counts = uiState.counts,
                    wide = true,
                )
                if (pinnedRows.isNotEmpty()) {
                    SectionHeader(
                        title = stringResource(R.string.main_pinned_title),
                        topPadding = WIDE_PINNED_HEADER_TOP_PADDING,
                    )
                    pinnedRows.forEachIndexed { index, statuses ->
                        PinnedTileRow(
                            statuses = statuses,
                            layout = pinnedLayout,
                            onClickTool = onClickTool,
                            onStopSleepRoutine = onStopSleepRoutine,
                            modifier = Modifier.padding(top = if (index == 0) 0.dp else tileGap),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MAIN_TAB_COLUMN_GAP)) {
                    distributeGroups(groups, groupColumns).forEach { columnGroups ->
                        Column(modifier = Modifier.weight(1f)) {
                            columnGroups.forEach { (group, statuses) ->
                                SectionHeader(
                                    title = stringResource(group.titleResId),
                                    topPadding = WIDE_GROUP_HEADER_TOP_PADDING,
                                )
                                statuses.forEachIndexed { index, status ->
                                    if (index > 0) {
                                        HorizontalDivider(color = AppColors.Divider)
                                    }
                                    rowContent(status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 머리(앱 이름과 날짜) + 요약, 넓은 화면은 요약을 머리 줄 끝에 둠 */
@Composable
private fun ToolsHeader(
    counts: MainToolCounts,
    wide: Boolean,
) {
    if (wide) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTitle(wide = true, modifier = Modifier.weight(1f))
            ToolsSummary(counts = counts)
        }
        return
    }
    AppTitle(
        wide = false,
        modifier = Modifier.padding(top = 20.dp),
    )
    ToolsSummary(
        counts = counts,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/**
 * 앱 이름과 오늘 날짜
 *
 * 숫자는 모노스페이스.
 * 넓은 화면은 묶음 행이 한 화면에 더 들어가도록 날짜를 앱 이름 아래가 아니라 옆에 둠.
 */
@Composable
private fun AppTitle(
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    // 키 없는 remember는 다른 화면에 다녀와 복귀해도 컴포지션이 유지되는 동안 처음 값을 그대로 두므로 ON_RESUME마다 다시 계산
    // (화면을 켜 둔 채 자정을 넘기면 다음 ON_RESUME까지 전날 날짜)
    var date by remember { mutableStateOf(todayText()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        date = todayText()
    }
    val dateText: @Composable (Modifier) -> Unit = { dateModifier ->
        Text(
            text = date,
            modifier = dateModifier.testTag(ToolsTabTestTags.DATE),
            style = DateStyle,
        )
    }
    if (wide) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MainTabTitle(
                textResId = R.string.app_name,
                wide = true,
                modifier = Modifier.alignByBaseline(),
            )
            dateText(Modifier.alignByBaseline())
        }
        return
    }
    Column(modifier = modifier) {
        MainTabTitle(
            textResId = R.string.app_name,
            wide = false,
        )
        dateText(Modifier.padding(top = 2.dp))
    }
}

/**
 * 켜짐 N, 확인 필요 N 요약
 *
 * 확인 필요 0이면 숨김.
 * 누를 수 없는 정보라 상자, 테두리 없이 아이콘과 글자만 둠.
 */
@Composable
private fun ToolsSummary(
    counts: MainToolCounts,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.testTag(ToolsTabTestTags.SUMMARY),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SummaryItem(
            iconResId = R.drawable.ic_toggle_on,
            text = highlightNumber(stringResource(R.string.main_summary_on, counts.onCount), counts.onCount),
            alert = false,
        )
        if (counts.needsActionCount > 0) {
            SummaryItem(
                iconResId = R.drawable.ic_error,
                text = highlightNumber(
                    stringResource(R.string.main_summary_needs_action, counts.needsActionCount),
                    counts.needsActionCount,
                ),
                alert = true,
            )
        }
    }
}

/**
 * 요약 한 항목
 *
 * 확인 필요는 가장 밝은 색과 굵기로 강조.
 */
@Composable
private fun SummaryItem(
    @DrawableRes iconResId: Int,
    text: AnnotatedString,
    alert: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconResId),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (alert) AppColors.Title else AppColors.Icon,
        )
        Text(
            text = text,
            style = if (alert) SummaryAlertStyle else SummaryStyle,
        )
    }
}

/**
 * 고정 타일 배치
 *
 * @property unitWidth 한 칸 폭(두 칸 타일은 두 칸과 그 사이 간격을 합친 폭이라 줄마다 칸 경계가 맞음)
 * @property horizontalRunning 진행 중 타일의 진행 막대를 이름 옆에 둘지(아니면 이름 아래)
 */
private data class PinnedLayout(
    val columns: Int,
    val unitWidth: Dp,
    val gap: Dp,
    val horizontalRunning: Boolean,
) {
    fun width(span: Int): Dp = unitWidth * span + gap * (span - 1)
}

/**
 * 고정 타일 한 줄
 *
 * 줄 안 타일 높이를 가장 높은 타일에 맞춤.
 */
@Composable
private fun PinnedTileRow(
    statuses: List<ToolStatus>,
    layout: PinnedLayout,
    onClickTool: (ToolKey) -> Unit,
    onStopSleepRoutine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(layout.gap),
    ) {
        statuses.forEach { status ->
            val tileModifier = Modifier
                .width(layout.width(tileSpan(status, layout.columns)))
                .fillMaxHeight()
                .testTag(ToolsTabTestTags.tile(status.tool))
            if (status.state == ToolState.RUNNING) {
                RunningToolTile(
                    status = status,
                    horizontal = layout.horizontalRunning,
                    onClick = { onClickTool(status.tool) },
                    onStopSleepRoutine = onStopSleepRoutine,
                    modifier = tileModifier,
                )
            } else {
                ToolTile(
                    status = status,
                    onClick = { onClickTool(status.tool) },
                    modifier = tileModifier,
                )
            }
        }
    }
}

/**
 * 일반 고정 타일
 *
 * 아이콘 상자 + 이름 + 상태 글, 타일 안에 스위치를 두지 않음.
 */
@Composable
private fun ToolTile(
    status: ToolStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .containerBox(clip = true)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 116.dp)
            .padding(16.dp),
    ) {
        ToolIconBox(
            status = status,
            background = AppColors.ScreenBackground,
        )
        Text(
            text = stringResource(status.tool.nameResId),
            modifier = Modifier.padding(top = 12.dp),
            style = TileNameStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // 확인 필요면 이유를, 아니면 상태 글을 보여 줌
        val reason = status.needsActionReason
        val stateText = if (reason != null) reason.resolve() else status.summary.resolveJoined()
        if (stateText.isNotEmpty()) {
            Text(
                text = stateText,
                modifier = Modifier.padding(top = 2.dp),
                style = if (reason != null) ReasonTextStyle else StateTextStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 진행 중 고정 타일
 *
 * 밝은 테두리, 진행 막대, 남은 시간.
 * 종료 버튼은 수면 루틴만 둠(시작은 화면의 입력 검증을 거쳐야 해 타일에 두지 않음).
 * 남은 시간은 진행 막대 옆에 따로 보여 주므로 상태 글에서 같은 문구를 뺌.
 *
 * @param horizontal true면 이름 옆에 진행 막대와 시작, 종료 시각, false면 이름 아래에 진행 막대
 */
@Composable
private fun RunningToolTile(
    status: ToolStatus,
    horizontal: Boolean,
    onClick: () -> Unit,
    onStopSleepRoutine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = status.progress
    val remainText = progress?.let { stringResource(R.string.main_remain_minutes, it.remainMinutes) }
    val stateText = status.summary
        .filter { progress == null || it.resId != R.string.main_remain_minutes }
        .resolveJoined()
    val showStop = status.tool == ToolKey.SLEEP_ROUTINE
    Box(
        modifier = modifier
            .containerBox(borderColor = AppColors.Title, clip = true)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (horizontal) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RunningToolHead(
                    status = status,
                    stateText = stateText,
                    modifier = Modifier.weight(1f),
                )
                if (progress != null && remainText != null) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = remainText,
                            style = RemainTextStyle,
                        )
                        ToolProgressBar(
                            progress = progress.fraction,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = progress.startTime.resolve(), style = ScaleTextStyle)
                            Text(text = progress.endTime.resolve(), style = ScaleTextStyle)
                        }
                    }
                }
                if (showStop) {
                    StopButton(onClick = onStopSleepRoutine)
                }
            }
        } else {
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RunningToolHead(
                        status = status,
                        stateText = stateText,
                        modifier = Modifier.weight(1f),
                    )
                    if (showStop) {
                        StopButton(onClick = onStopSleepRoutine)
                    }
                }
                if (progress != null && remainText != null) {
                    Row(
                        modifier = Modifier.padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToolProgressBar(
                            progress = progress.fraction,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = remainText,
                            style = RemainTextStyle,
                        )
                    }
                }
            }
        }
    }
}

/** 진행 중 타일의 아이콘 상자 + 이름 + 상태 글 */
@Composable
private fun RunningToolHead(
    status: ToolStatus,
    stateText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolIconBox(
            status = status,
            background = AppColors.ScreenBackground,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(status.tool.nameResId),
                style = RunningNameStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (stateText.isNotEmpty()) {
                Text(
                    text = stateText,
                    modifier = Modifier.padding(top = 2.dp),
                    style = StateTextStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 진행 중 타일의 종료 버튼
 *
 * 숯 상자 타일 위라 먹 바탕.
 */
@Composable
private fun StopButton(onClick: () -> Unit) {
    ActionButton(
        text = stringResource(R.string.main_stop),
        onClick = onClick,
        modifier = Modifier.testTag(ToolsTabTestTags.STOP_BUTTON),
        background = AppColors.ScreenBackground,
    )
}

/**
 * 묶음 목록의 도구 행
 *
 * 행을 누르면 도구 화면을 열고, 끝의 스위치만 켜고 끔. 켜거나 끄는 중이면 결과가 올 때까지 스위치를 막음.
 * 길게 누르면 고정, 고정 해제 메뉴.
 */
@Composable
private fun ToolRow(
    status: ToolStatus,
    toggling: Boolean,
    pinned: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onPin: () -> Unit,
    onUnpin: () -> Unit,
    onAllow: (AppPermission) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val menuLabel = stringResource(if (pinned) R.string.main_unpin else R.string.main_pin)
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ROW_MIN_HEIGHT)
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = menuLabel,
                    onLongClick = { menuExpanded = true },
                    onClick = onClick,
                )
                .padding(vertical = 8.dp)
                .testTag(ToolsTabTestTags.row(status.tool)),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolIconBox(status = status)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(status.tool.nameResId),
                    style = AppTypography.ItemName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val reason = status.needsActionReason
                if (reason != null) {
                    Text(
                        text = reason.resolve(),
                        modifier = Modifier.padding(top = 2.dp),
                        style = ReasonTextStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (status.summary.isNotEmpty()) {
                    Text(
                        text = status.summary.resolveJoined(),
                        modifier = Modifier.padding(top = 2.dp),
                        style = StateTextStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ToolRowTrailing(
                status = status,
                toggling = toggling,
                onToggle = onToggle,
                onAllow = onAllow,
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            shape = AppShapes.Container,
            containerColor = AppColors.ContainerBackground,
            border = BorderStroke(1.dp, AppColors.ContainerBorder),
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = menuLabel,
                        style = AppTypography.BrightBody,
                    )
                },
                onClick = {
                    menuExpanded = false
                    if (pinned) {
                        onUnpin()
                    } else {
                        onPin()
                    }
                },
                modifier = Modifier.testTag(ToolsTabTestTags.PIN_MENU_ITEM),
            )
        }
    }
}

/**
 * 도구 행 끝
 *
 * 스위치, 첫 상태 전 빈 스위치 자리, 뒤집은 허용 버튼, 꺾쇠 중 하나.
 */
@Composable
private fun ToolRowTrailing(
    status: ToolStatus,
    toggling: Boolean,
    onToggle: (Boolean) -> Unit,
    onAllow: (AppPermission) -> Unit,
) {
    val toolName = stringResource(status.tool.nameResId)
    when (val trailing = status.trailing) {
        is ToolTrailing.Switch -> ToolRowSwitchArea {
            AppSwitch(
                checked = trailing.checked,
                onCheckedChange = onToggle,
                // 화면 낭독기가 어느 도구의 스위치인지 읽도록 도구 이름을 붙임
                modifier = Modifier
                    .semantics { contentDescription = toolName }
                    .testTag(ToolsTabTestTags.switch(status.tool)),
                enabled = !toggling,
            )
        }
        ToolTrailing.SwitchPlaceholder -> ToolRowSwitchArea {
            // 스위치 크기를 Material 내부 치수로 따로 적지 않도록 같은 스위치를 투명하게 그려 자리만 차지하고 낭독, 터치에서 뺌
            Box(modifier = Modifier.testTag(ToolsTabTestTags.switchPlaceholder(status.tool))) {
                AppSwitch(
                    checked = false,
                    onCheckedChange = null,
                    modifier = Modifier
                        .alpha(0f)
                        .clearAndSetSemantics {},
                )
            }
        }
        is ToolTrailing.Allow -> MainAllowButton(
            accessibilityLabel = stringResource(
                R.string.main_allow_tool_description,
                toolName,
                stringResource(trailing.permission.labelResId),
            ),
            onClick = { onAllow(trailing.permission) },
            modifier = Modifier.testTag(ToolsTabTestTags.allow(status.tool)),
        )
        ToolTrailing.Chevron -> NavigationChevron(modifier = Modifier.testTag(ToolsTabTestTags.chevron(status.tool)))
    }
}

/**
 * 도구 행 끝의 스위치 영역
 *
 * 행을 눌러 여는 동작과 스위치를 눌러 켜고 끄는 동작의 경계선 뒤에 [switch]를 둠.
 */
@Composable
private fun ToolRowSwitchArea(switch: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VerticalDivider(
            modifier = Modifier.height(32.dp),
            color = AppColors.ContainerBorder,
        )
        switch()
    }
}

/**
 * 도구 아이콘 상자
 *
 * 켜짐, 진행 중이면 밝은 테두리와 아이콘, 확인 필요면 밝은 아이콘, 그 밖은 잿빛 아이콘.
 *
 * @param background 상자 배경(숯 상자 타일 안에서는 먹 바탕으로 타일과 구분)
 */
@Composable
private fun ToolIconBox(
    status: ToolStatus,
    background: Color = AppColors.ContainerBackground,
) {
    val active = status.state == ToolState.ON || status.state == ToolState.RUNNING
    val bright = active || status.state == ToolState.NEEDS_ACTION
    ContainerIconBox(
        painter = painterResource(status.tool.iconResId),
        contentDescription = null,
        iconSize = 20.dp,
        tint = if (bright) AppColors.Title else AppColors.Caption,
        background = background,
        borderColor = if (active) AppColors.Title else AppColors.ContainerBorder,
    )
}

/**
 * 머리의 오늘 날짜
 *
 * 숫자 부분은 모노스페이스.
 */
private fun todayText(): AnnotatedString {
    val numbers = DataUtil.formatDateTime(DATE_PATTERN, Locale.KOREA)
    val weekday = DataUtil.formatDateTime(WEEKDAY_PATTERN, Locale.KOREA)
    return buildAnnotatedString {
        withStyle(NumberSpanStyle) {
            append(numbers)
        }
        append(" ")
        append(weekday)
    }
}

/**
 * [contentWidth]에 [MAIN_TAB_COLUMN_MIN_WIDTH] 열이 들어가는 수
 *
 * 1 이상 묶음 수 이하.
 */
private fun groupColumnCount(contentWidth: Dp): Int =
    ((contentWidth + MAIN_TAB_COLUMN_GAP) / (MAIN_TAB_COLUMN_MIN_WIDTH + MAIN_TAB_COLUMN_GAP)).toInt()
        .coerceIn(1, ToolGroup.entries.size)

/**
 * 묶음을 순서대로 [columns]개 열에 나눔
 *
 * 열마다 행 수(머리 포함)가 고르게 되도록 평균을 넘으면 다음 열로 넘기고, 마지막 열은 남은 묶음을 모두 받음.
 */
private fun distributeGroups(
    groups: List<Pair<ToolGroup, List<ToolStatus>>>,
    columns: Int,
): List<List<Pair<ToolGroup, List<ToolStatus>>>> {
    val target = groups.sumOf { it.second.size + 1 }.toFloat() / columns
    val result = mutableListOf(mutableListOf<Pair<ToolGroup, List<ToolStatus>>>())
    var height = 0
    groups.forEach { group ->
        val groupHeight = group.second.size + 1
        val current = result.last()
        if (current.isNotEmpty() && height + groupHeight > target && result.size < columns) {
            result.add(mutableListOf(group))
            height = groupHeight
        } else {
            current.add(group)
            height += groupHeight
        }
    }
    return result
}

/** 진행 중 타일은 두 칸(칸 수가 그보다 적으면 한 줄 전체), 나머지는 한 칸 */
private fun tileSpan(status: ToolStatus, columns: Int): Int =
    if (status.state == ToolState.RUNNING) minOf(RUNNING_TILE_SPAN, columns) else 1

/**
 * 고정 타일을 [columns]칸 줄로 나눔
 *
 * 고정한 순서 유지, 줄에 남은 칸이 모자라면 다음 줄.
 */
private fun pinnedTileRows(statuses: List<ToolStatus>, columns: Int): List<List<ToolStatus>> {
    val rows = mutableListOf<MutableList<ToolStatus>>()
    var usedColumns = columns
    statuses.forEach { status ->
        val span = tileSpan(status, columns)
        if (usedColumns + span > columns) {
            rows.add(mutableListOf())
            usedColumns = 0
        }
        rows.last().add(status)
        usedColumns += span
    }
    return rows
}

/** [text] 안의 [number]만 숫자 전용 모노스페이스와 가장 밝은 색으로 강조 */
private fun highlightNumber(text: String, number: Int): AnnotatedString {
    val numberText = number.toString()
    val start = text.lastIndexOf(numberText)
    return buildAnnotatedString {
        append(text)
        if (start >= 0) {
            addStyle(NumberSpanStyle.copy(color = AppColors.Title), start, start + numberText.length)
        }
    }
}

/**
 * 숫자 전용 모노스페이스
 *
 * 영문 캡션의 넓힌 자간을 쓰지 않음.
 */
private val NumberSpanStyle = SpanStyle(fontFamily = FontFamily.Monospace, letterSpacing = 0.sp)

private val DateStyle = AppTypography.Caption.copy(lineHeight = 16.sp)

private val SummaryStyle = AppTypography.Caption.copy(
    color = AppColors.SubText,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.sp,
    lineHeight = 18.sp,
)

private val SummaryAlertStyle = SummaryStyle.copy(color = AppColors.Title, fontWeight = FontWeight.ExtraBold)

/**
 * 행과 타일의 상태 글
 *
 * 한글이라 캡션의 넓힌 자간을 되돌림.
 */
private val StateTextStyle: TextStyle = AppTypography.Caption.copy(
    color = AppColors.SubText,
    letterSpacing = 0.sp,
    lineHeight = 16.sp,
)

/**
 * 확인 필요 이유
 *
 * 상태 글보다 밝고 굵게.
 */
private val ReasonTextStyle = StateTextStyle.copy(color = AppColors.Title, fontWeight = FontWeight.Bold)

private val TileNameStyle = AppTypography.ItemName.copy(fontSize = 14.sp, lineHeight = 20.sp)

private val RunningNameStyle = AppTypography.ItemName.copy(fontWeight = FontWeight.Black, lineHeight = 22.sp)

private val RemainTextStyle = AppTypography.ItemName.copy(fontSize = 14.sp, lineHeight = 20.sp)

/**
 * 진행 막대 아래 시작, 종료 시각
 *
 * 숫자 전용 모노스페이스.
 */
private val ScaleTextStyle = AppTypography.MonoCaption.copy(fontSize = 12.sp, letterSpacing = 0.sp, lineHeight = 16.sp)

