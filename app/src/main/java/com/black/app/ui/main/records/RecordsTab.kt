package com.black.app.ui.main.records

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.black.app.R
import com.black.app.ui.main.MAIN_TAB_COLUMN_GAP
import com.black.app.ui.main.MAIN_TAB_HORIZONTAL_PADDING
import com.black.app.ui.main.MainScreen
import com.black.app.ui.main.MainTabTitle
import com.black.app.ui.main.isMainTabWide
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.resolve
import com.black.core.ui.component.ActionButton
import com.black.core.ui.component.ContainerIconBox
import com.black.core.ui.component.NavigationChevron
import com.black.core.ui.component.PermissionStatusRow
import com.black.core.ui.component.SectionHeader
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppShapes
import com.black.core.ui.theme.AppTypography
import com.black.core.util.AppPermission
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.ui.UsageLogRecordItem
import com.black.feature.usagelog.ui.usageLogRecordDescription
import com.black.feature.usagetimer.overlay.UsageTimerGlobal
import com.black.feature.usagetimer.ui.formatUsageMinutes
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import android.text.format.DateFormat as AndroidDateFormat
import com.black.feature.usagelog.R as UsageLogR

/**
 * [RecordsTab] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 공유
 */
object RecordsTabTestTags {
    const val LIST = "records_tab_list"
    const val USAGE = "records_tab_usage"
    const val SYNC = "records_tab_sync"
    const val DEVICE_LOG = "records_tab_device_log"
    const val TOOL_OPENS = "records_tab_tool_opens"
    const val EXPORT_BUTTON = "records_tab_export_button"
}

/**
 * [MainScreen]의 기록 탭
 *
 * 위에서부터 제목, 앱 사용 시간, 동기화와 전송, 최근 기기 기록, 자주 연 도구 섹션. 넓은 배치는 왼쪽 열에 앱 사용 시간, 동기화,
 * 자주 연 도구, 오른쪽 열에 최근 기기 기록을 둠. 동기화와 전송은 보여 줄 결과(노션 연결된 Todo, 전송한 적 있는 기기 사용 기록)가 없으면 숨김.
 * 상태가 오기 전 첫 프레임은 섹션마다 빈 자리만 둬 진행 표시가 화면을 막지 않음.
 */
@Composable
fun RecordsTab(
    records: RecordsUiState,
    onClickTool: (ToolKey) -> Unit,
    onAllowPermission: (AppPermission) -> Unit,
    onExportFeatureUsage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = isMainTabWide(maxWidth)
        val usageSection: @Composable () -> Unit = {
            UsageSectionContent(
                usage = records.usage,
                onClickTool = onClickTool,
                onAllowPermission = onAllowPermission,
            )
        }
        val syncSection: @Composable () -> Unit = {
            SyncSectionContent(
                syncs = records.syncs,
                onClickTool = onClickTool,
            )
        }
        val deviceLogSection: @Composable () -> Unit = {
            DeviceLogSectionContent(
                deviceLog = records.deviceLog,
                onClickTool = onClickTool,
            )
        }
        val toolOpensSection: @Composable () -> Unit = {
            ToolOpensSectionContent(
                toolOpens = records.toolOpens,
                onExportFeatureUsage = onExportFeatureUsage,
            )
        }

        if (wide) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag(RecordsTabTestTags.LIST)
                    .padding(start = MAIN_TAB_HORIZONTAL_PADDING, end = MAIN_TAB_HORIZONTAL_PADDING, bottom = 24.dp),
            ) {
                MainTabTitle(
                    textResId = R.string.main_records_title,
                    wide = true,
                    modifier = Modifier.padding(top = 20.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MAIN_TAB_COLUMN_GAP)) {
                    Column(modifier = Modifier.weight(1f)) {
                        usageSection()
                        if (records.syncs.isNotEmpty()) {
                            syncSection()
                        }
                        toolOpensSection()
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        deviceLogSection()
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(RecordsTabTestTags.LIST),
                contentPadding = PaddingValues(start = MAIN_TAB_HORIZONTAL_PADDING, end = MAIN_TAB_HORIZONTAL_PADDING, bottom = 24.dp),
            ) {
                item(key = "title") {
                    MainTabTitle(
                        textResId = R.string.main_records_title,
                        wide = false,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
                item(key = "usage") {
                    usageSection()
                }
                if (records.syncs.isNotEmpty()) {
                    item(key = "sync") {
                        syncSection()
                    }
                }
                item(key = "device_log") {
                    deviceLogSection()
                }
                item(key = "tool_opens") {
                    toolOpensSection()
                }
            }
        }
    }
}

/**
 * 앱 사용 시간 섹션
 *
 * 머리 오른쪽 캡션은 대상 앱 수를 알 때만 개수를 붙이고, 모르거나 대상 앱이 없으면 조회 기간만 보여 줌.
 */
@Composable
private fun UsageSectionContent(
    usage: UsageSection,
    onClickTool: (ToolKey) -> Unit,
    onAllowPermission: (AppPermission) -> Unit,
) {
    val periodHours = UsageTimerGlobal.RECENT_USAGE_PERIOD.inWholeHours.toInt()
    val targetAppCount = when (usage) {
        is UsageSection.Loaded -> usage.targetAppCount
        is UsageSection.NoPermission -> usage.targetAppCount
        is UsageSection.Failed -> usage.targetAppCount
        UsageSection.Loading, UsageSection.NoTargetApps -> null
    }
    val caption = if (targetAppCount != null) {
        stringResource(R.string.main_records_usage_caption, periodHours, targetAppCount)
    } else {
        stringResource(R.string.main_records_usage_caption_period, periodHours)
    }
    Column(modifier = Modifier.testTag(RecordsTabTestTags.USAGE)) {
        RecordsSectionHeader(
            title = stringResource(R.string.main_records_usage_title),
            caption = caption,
        )
        when (usage) {
            UsageSection.Loading -> LoadingPlaceholder()
            UsageSection.NoTargetApps -> NavigationLineRow(
                text = stringResource(R.string.main_records_no_target_apps),
                onClick = { onClickTool(ToolKey.USAGE_TIMER) },
            )
            is UsageSection.NoPermission -> PermissionStatusRow(
                label = stringResource(AppPermission.USAGE_ACCESS.labelResId),
                granted = false,
                onClick = { onAllowPermission(AppPermission.USAGE_ACCESS) },
            )
            is UsageSection.Failed -> NoticeText(text = stringResource(R.string.main_records_usage_failed))
            is UsageSection.Loaded -> UsageLoadedContent(usage = usage)
        }
    }
}

/**
 * 사용 시간 합계와 앱별 막대
 *
 * 막대 길이는 합계 대비 비율.
 */
@Composable
private fun UsageLoadedContent(usage: UsageSection.Loaded) {
    val resources = LocalContext.current.resources
    Text(
        text = formatUsageMinutes(resources, usage.totalMinutes.toLong(), usage.hasSessions),
        style = UsageTotalStyle,
    )
    Column(
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        usage.apps.forEach { app ->
            val fraction = if (usage.totalMinutes > 0) app.minutes.toFloat() / usage.totalMinutes else 0f
            Row(
                modifier = Modifier.heightIn(min = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = app.appName,
                    modifier = Modifier.width(USAGE_APP_NAME_WIDTH),
                    style = AppNameStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                UsageBar(
                    fraction = fraction,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatUsageMinutes(resources, app.minutes.toLong(), app.hasSessions),
                    modifier = Modifier.widthIn(min = USAGE_VALUE_MIN_WIDTH),
                    style = UsageValueStyle,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 앱별 사용 비율 막대
 *
 * 진행 막대(`ToolProgressBar`)와 구분되도록 채움은 보조 글자색, 바탕은 재 테두리 색.
 */
@Composable
private fun UsageBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(8.dp)
            .clip(AppShapes.Container)
            .background(AppColors.ContainerBorder),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(AppColors.SubText),
        )
    }
}

/**
 * 동기화와 전송 섹션
 *
 * 행을 누르면 그 도구 화면.
 */
@Composable
private fun SyncSectionContent(
    syncs: List<SyncItem>,
    onClickTool: (ToolKey) -> Unit,
) {
    Column(modifier = Modifier.testTag(RecordsTabTestTags.SYNC)) {
        RecordsSectionHeader(
            title = stringResource(R.string.main_records_sync_title),
            caption = stringResource(R.string.main_records_sync_caption),
        )
        syncs.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(color = AppColors.Divider)
            }
            SyncRow(
                item = item,
                onClick = { onClickTool(item.tool) },
            )
        }
    }
}

/**
 * 동기화, 전송 한 행
 *
 * 아이콘 상자 + 도구 이름 + 마지막 시각과 덧붙임 + 성공, 실패 + 꺾쇠.
 */
@Composable
private fun SyncRow(
    item: SyncItem,
    onClick: () -> Unit,
) {
    val stateText = listOfNotNull(
        item.timeText.resolve(),
        item.relativeText?.resolve(),
        item.detail?.resolve(),
    ).joinToString(separator = " · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContainerIconBox(
            painter = painterResource(item.tool.iconResId),
            contentDescription = null,
            iconSize = 20.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(item.tool.nameResId),
                style = AppTypography.ItemName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stateText,
                modifier = Modifier.padding(top = 2.dp),
                style = StateTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 실패는 다시 확인해야 하는 결과라 가장 밝은 색과 굵기로 강조
        Text(
            text = stringResource(if (item.success) R.string.main_records_success else R.string.main_records_failure),
            style = if (item.success) ResultStyle else FailureResultStyle,
        )
        NavigationChevron()
    }
}

/**
 * 최근 기기 기록 섹션
 *
 * 수집이 켜져 있으면 날짜 머리 아래 기록을 최신 순으로, 맨 아래 기기 사용 기록 화면으로 가는 행.
 * 기록 문구는 기기 사용 기록 화면과 같은 함수([usageLogRecordDescription])로 만들고, 시각은 날짜 머리가 날짜를 보여 주므로
 * 기기 12·24시간 설정 형식의 시각만 씀. 공백 기록은 시작 시각의 날짜 머리 아래에 묶이므로 끝 시각이 다른 날이면 끝 시각에 날짜를 붙임.
 */
@Composable
private fun DeviceLogSectionContent(
    deviceLog: DeviceLogSection,
    onClickTool: (ToolKey) -> Unit,
) {
    Column(modifier = Modifier.testTag(RecordsTabTestTags.DEVICE_LOG)) {
        RecordsSectionHeader(
            title = stringResource(R.string.main_records_device_title),
            caption = stringResource(R.string.main_records_device_caption),
        )
        when (deviceLog) {
            DeviceLogSection.Loading -> LoadingPlaceholder()
            DeviceLogSection.Off -> NavigationLineRow(
                text = stringResource(R.string.main_records_device_off),
                onClick = { onClickTool(ToolKey.USAGE_LOG) },
            )
            DeviceLogSection.Failed -> {
                NoticeText(text = stringResource(R.string.main_records_device_failed))
                NavigationLineRow(
                    text = stringResource(R.string.main_records_device_all),
                    onClick = { onClickTool(ToolKey.USAGE_LOG) },
                    bright = true,
                )
            }
            is DeviceLogSection.On -> {
                if (deviceLog.days.isEmpty()) {
                    NoticeText(text = stringResource(UsageLogR.string.usage_log_empty_records))
                } else {
                    // 날짜 머리 아래라 시각만, 기기 12·24시간 설정 형식(도구 탭 시각과 같은 방식)으로 목록 전체가 하나를 공유
                    val context = LocalContext.current
                    val timeFormat = remember(deviceLog) { AndroidDateFormat.getTimeFormat(context) }
                    val dateTimeFormat = remember(deviceLog) { monthDayTimeFormat(context) }
                    deviceLog.days.forEach { day ->
                        Text(
                            text = day.label.resolve(),
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            style = AppTypography.Caption,
                        )
                        HorizontalDivider(color = AppColors.Divider)
                        day.items.forEach { item ->
                            key(item.id) {
                                DeviceLogRow(item = item, timeFormat = timeFormat, dateTimeFormat = dateTimeFormat)
                                HorizontalDivider(color = AppColors.Divider)
                            }
                        }
                    }
                }
                NavigationLineRow(
                    text = stringResource(R.string.main_records_device_all),
                    onClick = { onClickTool(ToolKey.USAGE_LOG) },
                    bright = true,
                )
            }
        }
    }
}

/**
 * 자주 연 도구 섹션
 *
 * 도구별 화면 진입 횟수를 앱 사용 시간 섹션과 같은 막대로 보여 주고(가장 많이 연 도구가 막대 끝), 맨 아래 기능 사용 기록 내보내기 버튼.
 * 내보내기는 기록이 없어도 빈 파일로 동작해 섹션 상태와 상관없이 둠.
 */
@Composable
private fun ToolOpensSectionContent(
    toolOpens: ToolOpenSection,
    onExportFeatureUsage: () -> Unit,
) {
    Column(modifier = Modifier.testTag(RecordsTabTestTags.TOOL_OPENS)) {
        RecordsSectionHeader(
            title = stringResource(R.string.main_records_tool_opens_title),
            caption = stringResource(R.string.main_records_tool_opens_caption, TOOL_OPEN_PERIOD_DAYS),
        )
        when (toolOpens) {
            ToolOpenSection.Loading -> LoadingPlaceholder()
            ToolOpenSection.Failed -> NoticeText(text = stringResource(R.string.main_records_tool_opens_failed))
            is ToolOpenSection.Loaded -> if (toolOpens.items.isEmpty()) {
                NoticeText(text = stringResource(R.string.main_records_tool_opens_empty, TOOL_OPEN_PERIOD_DAYS))
            } else {
                ToolOpensLoadedContent(items = toolOpens.items)
            }
        }
        ActionButton(
            text = stringResource(R.string.main_records_export_feature_usage),
            onClick = onExportFeatureUsage,
            modifier = Modifier
                .padding(top = 8.dp)
                .testTag(RecordsTabTestTags.EXPORT_BUTTON),
        )
    }
}

/** 도구별 진입 횟수 막대(막대 길이는 가장 많이 연 도구 대비 비율) */
@Composable
private fun ToolOpensLoadedContent(items: List<ToolOpenItem>) {
    val maxCount = items.maxOf { it.count }
    Column(
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            Row(
                modifier = Modifier.heightIn(min = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(item.tool.nameResId),
                    modifier = Modifier.width(TOOL_OPEN_NAME_WIDTH),
                    style = AppNameStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                UsageBar(
                    fraction = item.count.toFloat() / maxCount,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.main_records_tool_open_count, item.count),
                    modifier = Modifier.widthIn(min = TOOL_OPEN_COUNT_MIN_WIDTH),
                    style = UsageValueStyle,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 기기 기록 한 줄
 *
 * 시각 + 종류별 내용.
 *
 * @param dateTimeFormat 시작 시각과 다른 날에 끝난 공백 기록의 끝 시각 형식
 */
@Composable
private fun DeviceLogRow(
    item: UsageLogRecordItem,
    timeFormat: DateFormat,
    dateTimeFormat: DateFormat,
) {
    val timeText = remember(item.record.time, timeFormat) { timeFormat.format(Date(item.record.time)) }
    val record = item.record
    val descriptionFormat = if (record is GapRecord && !isSameDay(record.start, record.end)) dateTimeFormat else timeFormat
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = timeText,
            style = RecordTimeStyle,
        )
        Text(
            text = usageLogRecordDescription(item, descriptionFormat),
            modifier = Modifier.weight(1f),
            style = RecordDescriptionStyle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 날짜 머리(`main_records_month_day`)와 같은 월.일 형식 */
private const val MONTH_DAY_PATTERN = "MM.dd"

/**
 * 날짜 머리와 같은 월.일 뒤에 기기 12·24시간 설정 형식 시각을 붙인 형식
 *
 * 한국어에서 "12.11 오전 7:00", "12.11 7:00".
 */
private fun monthDayTimeFormat(context: Context): DateFormat {
    val locale = Locale.getDefault()
    val timeSkeleton = if (AndroidDateFormat.is24HourFormat(context)) "Hmm" else "hmma"
    return SimpleDateFormat("$MONTH_DAY_PATTERN ${AndroidDateFormat.getBestDateTimePattern(locale, timeSkeleton)}", locale)
}

/** 두 시각이 기기 기본 시간대에서 같은 날짜인지(날짜 머리 묶음과 같은 기준) */
private fun isSameDay(firstMillis: Long, secondMillis: Long): Boolean {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(firstMillis).atZone(zone).toLocalDate() == Instant.ofEpochMilli(secondMillis).atZone(zone).toLocalDate()
}

/**
 * 섹션 머리
 *
 * 위 구분선 + 왼쪽 섹션 이름, 오른쪽 보조 캡션.
 */
@Composable
private fun RecordsSectionHeader(
    title: String,
    caption: String,
) {
    SectionHeader(
        title = title,
        trailing = {
            Text(
                text = caption,
                style = AppTypography.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/**
 * 누르면 도구 화면으로 가는 한 줄 안내
 *
 * 문구 + 꺾쇠.
 */
@Composable
private fun NavigationLineRow(
    text: String,
    onClick: () -> Unit,
    bright: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = if (bright) AppTypography.BrightBody else AppTypography.Body,
        )
        NavigationChevron()
    }
}

/**
 * 누를 수 없는 한 줄 안내
 *
 * 조회 실패, 기록 없음.
 */
@Composable
private fun NoticeText(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(vertical = 14.dp),
        style = AppTypography.DimBody,
    )
}

/**
 * 첫 조회 중 섹션 자리
 *
 * 진행 표시 없이 빈 자리만 둬 내용이 오면 그 자리에 그림.
 */
@Composable
private fun LoadingPlaceholder() {
    Box(modifier = Modifier.height(48.dp))
}

/**
 * 앱별 사용 시간 막대 앞 앱 이름 칸 폭
 *
 * 이름이 길면 말줄임.
 */
private val USAGE_APP_NAME_WIDTH = 72.dp

/**
 * 앱별 사용 분 칸 최소 폭
 *
 * "23시간 59분"까지 막대 끝이 줄마다 맞음.
 */
private val USAGE_VALUE_MIN_WIDTH = 72.dp

/**
 * 자주 연 도구 막대 앞 도구 이름 칸 폭
 *
 * "치이카와 자동재생"까지 말줄임 없이 들어가는 폭.
 */
private val TOOL_OPEN_NAME_WIDTH = 128.dp

/** 자주 연 도구 횟수 칸 최소 폭("999회"까지 막대 끝이 줄마다 맞음) */
private val TOOL_OPEN_COUNT_MIN_WIDTH = 48.dp

private val UsageTotalStyle = AppTypography.ResultValue.copy(fontWeight = FontWeight.Black, lineHeight = 40.sp)

private val AppNameStyle = AppTypography.BrightBody.copy(lineHeight = 20.sp)

private val UsageValueStyle = AppTypography.Body.copy(
    color = AppColors.SubText,
    fontSize = 13.sp,
    lineHeight = 20.sp,
    textAlign = TextAlign.End,
)

/**
 * 행의 상태 글
 *
 * 도구 탭 행 상태 글과 같은 모양, 한글이라 캡션의 넓힌 자간을 되돌림.
 */
private val StateTextStyle = AppTypography.Caption.copy(
    color = AppColors.SubText,
    letterSpacing = 0.sp,
    lineHeight = 16.sp,
)

private val ResultStyle = AppTypography.StatusValue.copy(color = AppColors.SubText, lineHeight = 20.sp)

private val FailureResultStyle = ResultStyle.copy(color = AppColors.Title, fontWeight = FontWeight.ExtraBold)

/**
 * 기록 시각
 *
 * 숫자 전용 모노스페이스.
 */
private val RecordTimeStyle = AppTypography.Body.copy(
    color = AppColors.SubText,
    fontSize = 13.sp,
    fontFamily = FontFamily.Monospace,
    lineHeight = 20.sp,
)

private val RecordDescriptionStyle = AppTypography.BrightBody.copy(lineHeight = 20.sp)
