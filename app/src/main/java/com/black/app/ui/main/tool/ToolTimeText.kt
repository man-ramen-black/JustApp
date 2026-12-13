package com.black.app.ui.main.tool

import com.black.app.R

private const val MINUTE_MILLIS = 60_000L

private const val HOUR_MILLIS = 60 * MINUTE_MILLIS

/**
 * [timeMillis] 시각 문구
 *
 * 화면이 기기 12·24시간 설정 형식으로 바꿈.
 */
fun clockText(timeMillis: Long): ToolText = ToolText(R.string.main_time_clock, listOf(ToolClockTime(timeMillis)))

/**
 * [nowMillis] 기준 [timeMillis]의 상대 시각 문구
 *
 * 1시간 미만은 [recentRelativeTimeText]와 같고, 그 이상은 시각([clockText])
 */
fun relativeTimeText(timeMillis: Long, nowMillis: Long): ToolText =
    recentRelativeTimeText(timeMillis, nowMillis) ?: clockText(timeMillis)

/**
 * [nowMillis] 기준 1시간이 안 된 [timeMillis]의 상대 시각 문구, 1시간 이상이면 null
 *
 * 1분 미만은 "방금", 1시간 미만은 "N분 전". 미래 시각(기기 시계 변경)은 "방금"으로 취급
 */
fun recentRelativeTimeText(timeMillis: Long, nowMillis: Long): ToolText? {
    val elapsed = (nowMillis - timeMillis).coerceAtLeast(0L)
    return when {
        elapsed < MINUTE_MILLIS -> ToolText(R.string.main_time_just_now)
        elapsed < HOUR_MILLIS -> ToolText(R.string.main_time_minutes_ago, listOf((elapsed / MINUTE_MILLIS).toInt()))
        else -> null
    }
}
