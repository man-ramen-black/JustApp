package com.black.feature.dday.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * D-Day 위젯 수신기
 *
 * 위젯이 놓이거나 갱신될 때(`onUpdate`) 자정 알람과 캘린더 변경 감시를 걸고, 마지막 위젯이 지워지면 둘 다 취소함.
 * 재부팅·앱 업데이트 뒤에도 시스템이 `onUpdate`를 부르므로 따로 부팅 수신기를 두지 않음.
 * 첫 위젯을 놓으면 `onEnabled` 뒤에 `onUpdate`가 오므로 예약은 `onUpdate`에서만 함.
 * `onUpdate`·`onDisabled`의 예약과 취소는 suspend가 아닌 짧은 호출이라 `goAsync` 없이 동기로 처리함.
 * 자정·시간 변경·갱신 요청 액션은 [DdayWidgetRefresher.refreshAndReschedule]로 예약을 다시 걸고 위젯을 갱신함.
 */
class DdayWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = DdayWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        val refresher = DdayWidgetRefresher(context)
        refresher.scheduleNextMidnight()
        refresher.restartCalendarWatch()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DdayWidgetRefresher(context).cancelAll()
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_MIDNIGHT_REFRESH, ACTION_REFRESH, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> launchAsync {
                DdayWidgetRefresher(context).refreshAndReschedule(runningWatchWorkName = null)
            }

            else -> super.onReceive(context, intent)
        }
    }

    /**
     * [block]을 IO에서 실행하고 끝나면 `goAsync` 결과를 마침
     *
     * Glance 1.2.0의 `onUpdate`는 이미 `goAsync`를 써서 그 뒤의 `goAsync()`는 null이 되므로 `super.onReceive`를 거치지 않는 경로에서만 부름.
     * 이 경로에서는 `goAsync`가 처음 불려 non-null이지만, 단위 테스트처럼 직접 호출할 때는 null이라 안전 호출로 마침.
     */
    private fun BroadcastReceiver.launchAsync(block: suspend () -> Unit) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runSuspendCatching { block() }.onFailure {
                Log.w("[DdayWidgetReceiver] 위젯 갱신 실패: ${it::class.java.simpleName}")
            }
            pendingResult?.finish()
        }
    }

    companion object {
        const val ACTION_MIDNIGHT_REFRESH = "com.black.feature.dday.action.MIDNIGHT_REFRESH"

        /** 설정 화면을 떠날 때와 조회 실패 위젯을 누를 때 보내는 갱신 요청 액션 */
        const val ACTION_REFRESH = "com.black.feature.dday.action.REFRESH"

        /** [ACTION_REFRESH]를 이 수신기에 보내는 명시적 인텐트 */
        fun refreshIntent(context: Context): Intent = Intent(context, DdayWidgetReceiver::class.java).setAction(ACTION_REFRESH)
    }
}
