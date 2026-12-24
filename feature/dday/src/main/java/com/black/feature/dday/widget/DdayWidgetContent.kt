package com.black.feature.dday.widget

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.visibility
import androidx.glance.Visibility
import com.black.core.ui.theme.AppColors
import com.black.core.util.Extensions.appLaunchIntent
import com.black.feature.dday.R
import com.black.feature.dday.data.usecase.DdayLoadResult
import com.black.feature.dday.model.DdayItem
import com.black.feature.dday.model.DdayStyle
import com.black.feature.dday.model.displayTitle

/**
 * D-Day 설정 화면으로 이동하는 앱 딥링크
 *
 * 앱의 `Deeplink`가 해석하는 `black://navigate/dday`이며, 기능 모듈은 앱 모듈을 참조할 수 없어 문자열로 둠.
 */
val DDAY_SETTINGS_DEEPLINK_URI: Uri = Uri.parse("black://navigate/dday")

/**
 * 설정 화면을 여는 인텐트
 *
 * black 스킴 인텐트 필터에는 DEFAULT 카테고리가 없어 인텐트 필터 해석에서 걸러지므로, 앱 시작 액티비티를 지정한 명시적 인텐트로 엶.
 * 시작 액티비티를 찾지 못하면 패키지만 지정함.
 */
fun ddaySettingsIntent(context: Context): Intent {
    val launcher = context.appLaunchIntent()?.component
    val intent = Intent(Intent.ACTION_VIEW, DDAY_SETTINGS_DEEPLINK_URI)
    return if (launcher != null) {
        intent.setComponent(launcher)
    } else {
        intent.setPackage(context.packageName)
    }
}

/** [item]의 캘린더 일정 상세를 여는 인텐트 */
fun calendarEventIntent(item: DdayItem): Intent {
    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, item.eventId)
    return Intent(Intent.ACTION_VIEW, uri)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, item.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, item.end)
}

/**
 * D-Day 위젯 본문
 *
 * 상태만 받아 그리므로 조회와 설정 읽기는 호출하는 쪽에서 끝냄.
 * [widestText]는 [findWidestText]로 고른 가장 넓은 남은 날짜·제목·날짜.
 * 위젯 색은 설정과 무관한 고정값이며 `AppColors`의 배경(`ScreenBackground`)·제목(`Title`)·보조 문구(`SubText`) 색을 씀.
 * 글꼴은 [WIDGET_FONT_FAMILY]로 고정함. 지정하지 않으면 런처 테마 글꼴로 그려져 [findWidestText]가 잰 것과 다른 문구가 가장 넓어질 수 있음.
 */
@Composable
fun DdayWidgetContent(style: DdayStyle, result: DdayLoadResult, widestText: DdayWidestText) {
    val context = LocalContext.current
    var rootModifier = GlanceModifier
        .fillMaxSize()
        .background(ColorProvider(AppColors.ScreenBackground))
        .padding(style.padding.dp)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        rootModifier = rootModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    }
    // 문구만 있는 상태는 안쪽 여백까지 위젯 바탕 전체를 누르도록 뿌리에 클릭을 둠
    when (result) {
        DdayLoadResult.NoPermission -> rootModifier = rootModifier.clickable(actionStartActivity(ddaySettingsIntent(context)))
        // 일시적인 조회 실패가 다음 자정·캘린더 변경까지 남지 않도록 누르면 다시 조회
        DdayLoadResult.Failed -> rootModifier = rootModifier.clickable(actionSendBroadcast(DdayWidgetReceiver.refreshIntent(context)))
        is DdayLoadResult.Loaded -> Unit
    }
    Box(modifier = rootModifier, contentAlignment = Alignment.CenterStart) {
        when (result) {
            DdayLoadResult.NoPermission -> MessageText(
                text = context.getString(R.string.dday_permission_required),
                style = style,
                modifier = GlanceModifier.fillMaxSize(),
            )

            DdayLoadResult.Failed -> MessageText(
                text = context.getString(R.string.dday_load_failed_retry),
                style = style,
                modifier = GlanceModifier.fillMaxSize(),
            )

            is DdayLoadResult.Loaded -> if (result.items.isEmpty()) {
                MessageText(
                    text = context.getString(R.string.dday_empty),
                    style = style,
                    modifier = GlanceModifier.fillMaxSize(),
                )
            } else {
                ItemList(style = style, items = result.items, widestText = widestText)
            }
        }
    }
}

/** 위젯 글자를 그리는 글꼴, [findWidestText]가 재는 글꼴과 같아야 함 */
private val WIDGET_FONT_FAMILY = FontFamily.SansSerif

@Composable
private fun MessageText(text: String, style: DdayStyle, modifier: GlanceModifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = TextStyle(
                color = ColorProvider(AppColors.Title),
                fontSize = style.titleTextSize.sp,
                textAlign = TextAlign.Center,
                fontFamily = WIDGET_FONT_FAMILY,
            ),
        )
    }
}

/**
 * 일정 목록
 *
 * 높이를 내용에 맞춰 위젯 세로 가운데에 놓음. 항목이 위젯보다 길면 위젯 높이까지만 늘어나 스크롤됨.
 */
@Composable
private fun ItemList(style: DdayStyle, items: List<DdayItem>, widestText: DdayWidestText) {
    LazyColumn(modifier = GlanceModifier.fillMaxWidth()) {
        itemsIndexed(items) { index, item ->
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                if (index > 0) {
                    Spacer(modifier = GlanceModifier.height(style.itemGap.dp))
                }
                ItemRow(style = style, item = item, widestText = widestText)
            }
        }
    }
}

/**
 * 일정 한 줄
 *
 * 항목 묶음(남은 날짜 칸, 간격, 제목·날짜)을 양옆 여백으로 가로 가운데에 놓음.
 * 목록 항목 뿌리에서 정렬로 가운데에 놓으면 묶음이 위젯보다 넓을 때 양쪽이 잘려 남은 날짜까지 가려지므로, 가로 `Row`의 양옆 여백으로 둠.
 * 넓을 때는 여백이 0이 되고 묶음이 왼쪽부터 놓임.
 */
@Composable
private fun ItemRow(style: DdayStyle, item: DdayItem, widestText: DdayWidestText) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .clickable(actionStartActivity(calendarEventIntent(item))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = GlanceModifier.defaultWeight())
        ItemContent(style = style, item = item, widestText = widestText)
        Spacer(modifier = GlanceModifier.defaultWeight())
    }
}

/**
 * 남은 날짜 칸과 제목·날짜 묶음
 *
 * 항목마다 묶음 너비가 다르면 가운데에 놓을 때 남은 날짜 칸의 시작 위치가 어긋나므로, 가장 넓은 남은 날짜·제목·날짜([widestText])를
 * 보이지 않게 겹쳐 모든 항목의 남은 날짜 칸과 제목 칸을 그 너비로 맞춤.
 * 너비를 고정값으로 주지 않고 글자로 맞추는 것은, 런처가 지금 글씨 배율로 그린 글자 폭을 그대로 따르고(`D-Day`가 잘리지 않음),
 * 위젯보다 넓을 때 고정 너비는 글자 가운데에서 잘리지만 글자 칸은 위젯 안에서 줄어들어 기존처럼 한 줄만 보이기 때문.
 */
@Composable
private fun ItemContent(style: DdayStyle, item: DdayItem, widestText: DdayWidestText) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(contentAlignment = Alignment.Center) {
            Label(style = style, label = widestText.label, modifier = GlanceModifier.visibility(Visibility.Invisible))
            Label(style = style, label = item.label, modifier = GlanceModifier)
        }
        Spacer(modifier = GlanceModifier.width(style.labelGap.dp))
        Box {
            TitleDate(
                style = style,
                title = widestText.title,
                date = widestText.date,
                modifier = GlanceModifier.visibility(Visibility.Invisible),
            )
            TitleDate(
                style = style,
                title = item.displayTitle(context),
                date = item.dateText,
                modifier = GlanceModifier,
            )
        }
    }
}

@Composable
private fun Label(style: DdayStyle, label: String, modifier: GlanceModifier) {
    Text(
        text = label,
        modifier = modifier,
        style = TextStyle(
            color = ColorProvider(AppColors.Title),
            fontSize = style.labelTextSize.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            fontFamily = WIDGET_FONT_FAMILY,
        ),
        maxLines = 1,
    )
}

@Composable
private fun TitleDate(style: DdayStyle, title: String, date: String, modifier: GlanceModifier) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = TextStyle(
                color = ColorProvider(AppColors.Title),
                fontSize = style.titleTextSize.sp,
                fontFamily = WIDGET_FONT_FAMILY,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.height(style.titleDateGap.dp))
        Text(
            text = date,
            style = TextStyle(
                color = ColorProvider(AppColors.SubText),
                fontSize = style.dateTextSize.sp,
                fontFamily = WIDGET_FONT_FAMILY,
            ),
            maxLines = 1,
        )
    }
}
