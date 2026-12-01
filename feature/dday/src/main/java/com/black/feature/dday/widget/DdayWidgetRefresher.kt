package com.black.feature.dday.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.black.core.alarm.WindowAlarmScheduler
import com.black.feature.dday.worker.DdayCalendarChangeWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * D-Day 위젯 갱신과 갱신 예약
 *
 * 남은 날짜는 자정에 바뀌므로 다음 자정 알람을 걸고, 일정이 바뀐 때는 캘린더 콘텐츠 변경 작업으로 갱신함.
 * 알람은 정확한 알람 권한 없이 [WindowAlarmScheduler]의 창 알람을 쓰며 분 단위 폴링은 하지 않음.
 * 알람 예약·취소는 짧은 Binder 호출 한 번이라 수신기 콜백(메인 스레드)에서 바로 불러도 되며, 갱신([refresh])만 suspend라 코루틴에서 부름.
 *
 * 캘린더 변경 감시는 [CALENDAR_CHANGE_WORK_NAMES]의 두 이름을 번갈아 씀.
 * 같은 이름 하나로는 실행 중인 감시 작업이 다음 감시를 걸 때 `REPLACE`는 자신을 취소하고, `APPEND_OR_REPLACE`는 자신이 끝날 때까지
 * 다음 작업을 `BLOCKED`로 둬 그동안 콘텐츠 URI 관찰이 등록되지 않으므로 갱신 도중 생긴 변경을 놓침.
 */
class DdayWidgetRefresher @Inject constructor(@ApplicationContext context: Context) {

    private val context = context.applicationContext

    /** 놓인 위젯이 하나라도 있는지 */
    suspend fun hasWidgets(): Boolean =
        GlanceAppWidgetManager(context).getGlanceIds(DdayWidget::class.java).isNotEmpty()

    /**
     * 수신기에 갱신 요청을 보내 [refreshAndReschedule]을 수신기(`goAsync`)의 수명 안에서 실행
     *
     * 화면처럼 곧 사라질 수 있는 곳에서 부름. 부른 쪽의 코루틴 범위가 끝나도 갱신이 취소되지 않음.
     */
    fun requestRefresh() {
        context.sendBroadcast(DdayWidgetReceiver.refreshIntent(context))
    }

    /**
     * 놓인 위젯 전부 갱신
     *
     * Glance 세션이 살아 있으면 `update()`는 `provideGlance`를 다시 부르지 않고 상태만 바꿔 다시 구성하므로,
     * 먼저 위젯 상태의 [DDAY_REFRESH_TOKEN_KEY]를 새 값으로 써서 [DdayWidgetRoot]가 일정과 스타일을 다시 읽게 함.
     */
    suspend fun refresh() {
        val glanceIds = GlanceAppWidgetManager(context).getGlanceIds(DdayWidget::class.java)
        glanceIds.forEach { glanceId ->
            updateAppWidgetState(context, glanceId) { preferences ->
                preferences[DDAY_REFRESH_TOKEN_KEY] = UUID.randomUUID().toString()
            }
            DdayWidget().update(context, glanceId)
        }
    }

    /**
     * 놓인 위젯이 있으면 자정 알람과 캘린더 변경 감시를 다시 걸고 위젯을 갱신, 없으면 둘 다 취소
     *
     * 강제 종료·제조사 정리로 알람이나 감시 작업 하나가 사라져도 어느 갱신 경로든 한 번 지나가면 둘 다 다시 걸리도록,
     * 자정·시간 변경·갱신 요청 수신과 감시 작업이 모두 이 함수를 씀.
     * 감시 작업 안에서 부를 때는 실행 중인 작업 이름을 [runningWatchWorkName]으로 넘겨 다른 이름으로 다음 감시를 걸고([continueCalendarWatch]),
     * 그 밖에서는 null을 넘겨 감시를 처음부터 다시 검([restartCalendarWatch]).
     * 위젯이 없는 기기에서 매일 자정 앱이 뜨지 않도록 위젯이 없으면 예약을 남기지 않으며,
     * 갱신이 실패해도 예약이 남도록 예약을 갱신보다 먼저 함.
     */
    suspend fun refreshAndReschedule(runningWatchWorkName: String?) {
        if (!hasWidgets()) {
            cancelAll()
            return
        }
        scheduleNextMidnight()
        if (runningWatchWorkName == null) {
            restartCalendarWatch()
        } else {
            continueCalendarWatch(runningWatchWorkName)
        }
        refresh()
    }

    /** [now] 기준 다음 날 0시에 [MIDNIGHT_WINDOW_MILLIS] 창으로 갱신 알람 예약 */
    fun scheduleNextMidnight(now: ZonedDateTime = ZonedDateTime.now()) {
        val triggerAtMillis = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli()
        WindowAlarmScheduler(context).schedule(triggerAtMillis, MIDNIGHT_WINDOW_MILLIS, midnightPendingIntent())
    }

    /**
     * 캘린더 변경 감시를 처음부터 다시 걺
     *
     * 감시 작업 밖(수신기)에서 부름. 다른 이름의 감시를 취소하고 첫 이름을 [ExistingWorkPolicy.REPLACE]로 걸어 대기 중인 감시를 하나로 맞춤.
     * 실행 중인 감시 작업이 있으면 함께 취소되지만, 부르는 쪽이 이어서 위젯을 갱신하므로 그 갱신을 대신함.
     */
    fun restartCalendarWatch() {
        val workManager = WorkManager.getInstance(context)
        CALENDAR_CHANGE_WORK_NAMES.drop(1).forEach { workManager.cancelUniqueWork(it) }
        watchCalendarChanges(CALENDAR_CHANGE_WORK_NAMES.first(), ExistingWorkPolicy.REPLACE)
    }

    /**
     * 실행 중인 감시 작업 [runningWorkName]이 끝나기 전에 다른 이름으로 다음 감시를 걺
     *
     * 다른 이름은 실행 중인 작업과 무관해 바로 대기(`ENQUEUED`) 상태가 되므로 갱신 도중 생긴 변경도 관찰됨.
     * 두 감시가 함께 실행되는 드문 경우에도 서로를 취소하지 않도록 `REPLACE` 대신 [ExistingWorkPolicy.APPEND_OR_REPLACE]로 이어 붙임.
     */
    fun continueCalendarWatch(runningWorkName: String) {
        val nextWorkName = CALENDAR_CHANGE_WORK_NAMES.first { it != runningWorkName }
        watchCalendarChanges(nextWorkName, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    /**
     * 캘린더 콘텐츠 변경 감시 작업을 [workName]으로 [policy]에 따라 예약
     *
     * 변경이 잦은 동기화 중에 매번 갱신하지 않도록 변경 뒤 5초(최대 1분) 모아서 실행됨.
     * 작업이 자신의 이름을 알 수 있도록 [workName]을 태그로 붙임.
     * 정책을 잘못 고르면 실행 중인 감시 작업이 자신을 취소하거나(`REPLACE`) 다음 감시가 버려지므로(`KEEP`) 기본값 없이 부르는 쪽이 정함.
     */
    fun watchCalendarChanges(workName: String, policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
            .setTriggerContentUpdateDelay(CHANGE_UPDATE_DELAY_SECONDS, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(CHANGE_MAX_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()
        val request = OneTimeWorkRequestBuilder<DdayCalendarChangeWorker>()
            .setConstraints(constraints)
            .addTag(workName)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName, policy, request)
    }

    /** 자정 알람과 두 이름의 캘린더 변경 감시 작업 취소 */
    fun cancelAll() {
        WindowAlarmScheduler.cancel(context, midnightPendingIntent())
        val workManager = WorkManager.getInstance(context)
        CALENDAR_CHANGE_WORK_NAMES.forEach { workManager.cancelUniqueWork(it) }
    }

    private fun midnightPendingIntent(): PendingIntent {
        val intent = Intent(context, DdayWidgetReceiver::class.java).setAction(DdayWidgetReceiver.ACTION_MIDNIGHT_REFRESH)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        /** 번갈아 쓰는 캘린더 변경 감시 작업 이름, 감시 작업 밖에서 다시 걸 때는 첫 이름을 씀 */
        val CALENDAR_CHANGE_WORK_NAMES = listOf("dday_calendar_change", "dday_calendar_change_alternate")

        /** 자정 알람 창, 시스템이 이 안에서 배터리 효율을 위해 시각을 조정함 */
        const val MIDNIGHT_WINDOW_MILLIS = 600_000L
        private const val CHANGE_UPDATE_DELAY_SECONDS = 5L
        private const val CHANGE_MAX_DELAY_SECONDS = 60L
    }
}
