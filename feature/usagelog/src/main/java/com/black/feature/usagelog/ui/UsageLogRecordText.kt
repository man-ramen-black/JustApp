package com.black.feature.usagelog.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.black.core.util.DataUtil
import com.black.feature.usagelog.R
import com.black.feature.usagelog.model.AppUsageRecord
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.RemovalReason
import com.black.feature.usagelog.model.ScreenOffRecord
import com.black.feature.usagelog.model.ScreenOnRecord
import com.black.feature.usagelog.model.SmsDirection
import com.black.feature.usagelog.model.SmsRecord
import com.black.feature.usagelog.model.UnlockRecord
import com.black.feature.usagelog.model.WifiConnectedRecord
import com.black.feature.usagelog.model.WifiDisconnectedRecord
import com.black.feature.usagelog.model.WifiRecord
import java.text.DateFormat
import java.util.Date

/**
 * 기록 종류별 한 줄 설명
 *
 * 최근 기록은 사용자가 수집 결과를 폰에서 바로 확인하는 용도라 알림 제목·본문, 문자 상대·본문, Wi-Fi 이름, 집 여부도 그대로 표시함.
 *
 * @param timeFormat 공백 기록의 끝 시각 형식(기기 사용 기록 화면은 날짜와 시각, 메인 기록 탭은 날짜 머리 아래라 시각만이고 끝 시각이 다른 날이면 날짜와 시각)
 */
@Composable
fun usageLogRecordDescription(
    item: UsageLogRecordItem,
    timeFormat: DateFormat,
): String = when (val record = item.record) {
    is AppUsageRecord -> stringResource(
        R.string.usage_log_record_app_usage,
        record.appName,
        DataUtil.milliSecondsToTimeString("H:mm:ss", (record.end - record.start).coerceAtLeast(0L)),
    )
    is ScreenOnRecord -> stringResource(R.string.usage_log_record_screen_on)
    is ScreenOffRecord -> stringResource(R.string.usage_log_record_screen_off)
    is UnlockRecord -> stringResource(R.string.usage_log_record_unlock)
    is NotificationPostedRecord -> listOfNotNull(record.appName, record.title, record.text).joinToString(RECORD_SEPARATOR)
    is NotificationRemovedRecord -> stringResource(
        R.string.usage_log_record_notification_removed,
        item.appLabel ?: record.packageName,
        stringResource(removalReasonResId(record.reason)),
    )
    is WifiConnectedRecord -> stringResource(R.string.usage_log_record_wifi_connected, wifiDescription(record))
    is WifiDisconnectedRecord -> stringResource(R.string.usage_log_record_wifi_disconnected, wifiDescription(record))
    is GapRecord -> stringResource(
        R.string.usage_log_record_gap,
        stringResource(gapCauseResId(record.cause)),
        timeFormat.format(Date(record.end)),
    )
    is SmsRecord -> listOfNotNull(
        stringResource(smsDirectionResId(record.direction)),
        record.peers.joinToString(", ") { it.name ?: it.address }.ifEmpty { null },
        record.text ?: record.subject,
    ).joinToString(RECORD_SEPARATOR)
}

/**
 * Wi-Fi 기록 설명
 *
 * Wi-Fi 이름 뒤에 집이면 (집), 추정이면 (추정)을 이어 붙이며, 이름을 모르면 이름 대신 안내 문구를 씀.
 */
@Composable
private fun wifiDescription(record: WifiRecord): String = listOfNotNull(
    record.ssid ?: stringResource(R.string.usage_log_wifi_name_unknown),
    if (record.home == true) stringResource(R.string.usage_log_record_home) else null,
    if (record.inferred) stringResource(R.string.usage_log_record_inferred) else null,
).joinToString(" ")

@StringRes
private fun removalReasonResId(reason: RemovalReason): Int = when (reason) {
    RemovalReason.CLICK -> R.string.usage_log_removal_click
    RemovalReason.DISMISS -> R.string.usage_log_removal_dismiss
    RemovalReason.APP_CANCEL -> R.string.usage_log_removal_app_cancel
    RemovalReason.OTHER -> R.string.usage_log_removal_other
}

@StringRes
private fun smsDirectionResId(direction: SmsDirection): Int = when (direction) {
    SmsDirection.RECEIVED -> R.string.usage_log_record_sms_received
    SmsDirection.SENT -> R.string.usage_log_record_sms_sent
}

@StringRes
private fun gapCauseResId(cause: GapCause): Int = when (cause) {
    GapCause.COLLECTION_OFF -> R.string.usage_log_gap_collection_off
    GapCause.USAGE_EVENTS_EXPIRED -> R.string.usage_log_gap_usage_events_expired
    GapCause.UNSENT_DELETED -> R.string.usage_log_gap_unsent_deleted
    GapCause.PROGRESS_LOST -> R.string.usage_log_gap_progress_lost
    GapCause.NOTIFICATION_LISTENER_STOPPED -> R.string.usage_log_gap_notification_listener_stopped
    GapCause.DATABASE_RESET -> R.string.usage_log_gap_database_reset
}

/** 기록 시각 표시 형식 */
const val USAGE_LOG_RECORD_TIME_PATTERN = "MM-dd HH:mm"
private const val RECORD_SEPARATOR = " · "
