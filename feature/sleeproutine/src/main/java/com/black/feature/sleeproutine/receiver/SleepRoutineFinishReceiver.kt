package com.black.feature.sleeproutine.receiver

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.black.core.alarm.ExactAlarmScheduler
import com.black.core.service.BaseForegroundService
import com.black.core.util.ComponentExtensions.launchAsync
import com.black.core.util.Log
import com.black.feature.sleeproutine.data.SleepRoutineRepository
import com.black.feature.sleeproutine.service.SleepRoutineService

/**
 * 수면 루틴 종료 시각 알람 수신기
 *
 * 서비스의 종료 대기는 살아 있는 프로세스의 코루틴이라, 프로세스가 정리되고 START_STICKY 재생성이 없거나 늦으면 마무리가 실행되지 않음.
 * 벽시계가 뒤로 바뀌어 wake lock이 종료 대기보다 먼저 풀려도 CPU가 잠들어 마무리가 밀림.
 * 종료 시각 알람(벽시계 기준 RTC_WAKEUP)이 기기를 깨워 두 경우 모두 종료 시각에 마무리하게 함.
 *
 * 서비스가 이 프로세스에서 진행 중이면 중지 요청을 보내 서비스가 마무리하고, 아니면 저장된 세션 기준으로 여기서 마무리.
 * 저장된 세션이 없으면 이미 마무리된 것이라 아무것도 하지 않음
 */
class SleepRoutineFinishReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // 알람이 보낸 인텐트만 처리
        if (intent.action != ACTION_FINISH) {
            return
        }
        val appContext = context.applicationContext
        launchAsync {
            if (SleepRoutineRepository(appContext).getSession() == null) {
                return@launchAsync
            }
            if (SleepRoutineService.running.value && requestServiceStop(appContext)) {
                return@launchAsync
            }
            SleepRoutineService.finishSavedSession(appContext)
        }
    }

    /**
     * 진행 중인 서비스에 중지 요청
     *
     * 포그라운드 서비스가 실행 중이면 백그라운드에서도 startService가 허용되지만, 그사이 서비스가 멈췄으면 거부될 수 있음.
     *
     * @return 요청을 보냈으면 true, 거부되면 false
     */
    private fun requestServiceStop(context: Context): Boolean = try {
        BaseForegroundService.stop(context, SleepRoutineService::class.java)
        true
    } catch (exception: IllegalStateException) {
        Log.w(exception)
        false
    }

    companion object {
        /** 종료 시각 알람 인텐트 액션 */
        const val ACTION_FINISH = "com.black.feature.sleeproutine.FINISH"

        /**
         * [endTimeMillis](epoch ms)에 울리는 종료 시각 알람 예약
         *
         * 세션은 하나뿐이라 같은 인텐트를 다시 예약하면 이전 알람을 바꿈.
         * [AlarmManager][android.app.AlarmManager] 호출이 스레드를 막으므로 메인 스레드 밖에서 부름
         */
        fun scheduleAlarm(context: Context, endTimeMillis: Long) {
            val operation = alarmPendingIntent(context, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
            ExactAlarmScheduler(context).schedule(endTimeMillis, operation)
        }

        /** 예약된 종료 시각 알람 취소, 없으면 무시 */
        fun cancelAlarm(context: Context) {
            alarmPendingIntent(context, PendingIntent.FLAG_NO_CREATE)?.let { ExactAlarmScheduler.cancel(context, it) }
        }

        /** 종료 시각 알람이 이 수신기에 보내는 인텐트 */
        internal fun alarmIntent(context: Context): Intent =
            Intent(context, SleepRoutineFinishReceiver::class.java).setAction(ACTION_FINISH)

        private fun alarmPendingIntent(context: Context, flag: Int): PendingIntent? =
            PendingIntent.getBroadcast(context, 0, alarmIntent(context), flag or PendingIntent.FLAG_IMMUTABLE)
    }
}
