package com.black.feature.sleeproutine.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.black.core.service.BaseForegroundService
import com.black.core.service.ServiceActivityTarget
import com.black.core.system.DoNotDisturbController
import com.black.core.system.PartialWakeLock
import com.black.core.util.Extensions.appLaunchIntent
import com.black.core.util.Log
import com.black.core.util.NotificationUtil
import com.black.core.util.PermissionHelper
import com.black.core.util.runSuspendCatching
import com.black.feature.sleeproutine.R
import com.black.feature.sleeproutine.data.SleepRoutineRepository
import com.black.feature.sleeproutine.data.usecase.SleepRoutineRunner
import com.black.feature.sleeproutine.data.usecase.SleepRoutineSystemActions
import com.black.feature.sleeproutine.model.SleepRoutineFailure
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.model.SleepRoutineSettings
import com.black.feature.sleeproutine.receiver.SleepRoutineFinishReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

/**
 * 수면 루틴 진행 포그라운드 서비스
 *
 * 바로가기가 ServiceActivity를 거쳐 시작하므로 [ServiceActivityTarget] 구현.
 * 진행 중에는 종료 시각까지 남은 시간 알림과 부분 wake lock을 유지(CPU가 잠들면 코루틴 대기가 멈춤).
 * 종료 시각 알람([SleepRoutineFinishReceiver])도 함께 걸어, 프로세스가 정리돼 이 서비스의 대기가 사라져도 종료 시각에 마무리.
 * 시스템이 프로세스를 정리하면 START_STICKY로 빈 인텐트와 함께 다시 시작되어 저장된 세션의 남은 대기와 마무리만 진행.
 * START_STICKY 재생성이 없는 앱 업데이트·재부팅 뒤에는 [restoreSession]이 같은 재개를 요청.
 *
 * 방해 금지가 켜진 채 남지 않도록 포그라운드 시작 거부, 중지 인텐트 없는 종료(stopService 등)에서도 마무리
 */
class SleepRoutineService : BaseForegroundService(), ServiceActivityTarget {
    companion object {
        private const val NOTIFICATION_ID = 1115
        private const val NOTIFICATION_CHANNEL_ID = "SleepRoutine"
        private const val WAKE_LOCK_TAG = "JustApp:SleepRoutine"

        /** 종료 시각 뒤 마무리까지 wake lock을 더 쥐는 여유 */
        private const val WAKE_LOCK_MARGIN_MILLIS = 60_000L

        /**
         * 새로 시작하지 않고 저장된 세션의 남은 대기와 마무리만 진행하라는 표시
         *
         * 부팅·업데이트 리시버 테스트가 app 모듈에 있어 internal 대신 public
         */
        @VisibleForTesting
        const val EXTRA_RESUME = "SleepRoutineService.EXTRA_RESUME"

        /**
         * 서비스 실행 여부
         *
         * 매니페스트에 android:process가 없어 앱 프로세스 안에서 유효.
         */
        val running: StateFlow<Boolean> = BaseForegroundService.running(SleepRoutineService::class.java)

        /** 서비스 종료 뒤에도 마무리와 세션 삭제를 마치도록 서비스 수명과 분리한 범위 */
        private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /**
         * 마지막으로 시작한 정리 코루틴(마무리와 세션 삭제)
         *
         * 서비스 인스턴스가 바뀌어도 새 루틴이 이전 정리를 기다리도록 프로세스 전체에 하나만 둠.
         * 메인 스레드에서만 읽고 씀
         */
        @VisibleForTesting
        internal var cleanupJob: Job? = null
            private set

        /**
         * 이전 정리가 끝난 뒤 [block]을 실행하는 정리 코루틴 시작
         *
         * 지금 종료 직후 다시 시작해도 세션 삭제와 새 세션 쓰기가 겹치지 않도록 정리를 차례로 진행.
         * [cleanupJob]을 바꾸므로 메인 스레드에서 호출
         */
        private fun launchCleanup(block: suspend () -> Unit): Job {
            val previousCleanup = cleanupJob
            return cleanupScope.launch {
                previousCleanup?.join()
                block()
            }.also { cleanupJob = it }
        }

        private fun createRunner(
            context: Context,
            session: SleepRoutineSession,
            onFailure: (SleepRoutineFailure) -> Unit,
        ): SleepRoutineRunner = SleepRoutineRunner(SleepRoutineSystemActions(context), session, onFailure)

        /**
         * 저장된 세션 재개 인텐트
         *
         * 서비스가 비공개이고 ServiceActivity는 중지 표시만 전달하므로 외부 앱은 재개 표시를 보낼 수 없음
         */
        private fun createResumeIntent(context: Context): Intent =
            Intent(context, SleepRoutineService::class.java).putExtra(EXTRA_RESUME, true)

        /**
         * 앱 업데이트·재부팅 뒤 진행 중이던 세션이 있으면 서비스를 재개 모드로 시작
         *
         * 두 시점은 프로세스가 함께 종료되고 START_STICKY 재생성도 없으며, 재부팅은 종료 시각 알람도 지움.
         * 그대로 두면 세션과 방해 금지가 켜진 채 남음.
         * 세션이 없으면 서비스를 시작하지 않아 업데이트마다 진행 알림이 잠깐 떴다 사라지지 않음.
         * 남은 시간은 서비스가 기다리고, 종료 시각이 지났으면 바로 마무리.
         *
         * @return 시작 요청 여부
         */
        suspend fun restoreSession(context: Context): Boolean {
            val appContext = context.applicationContext
            if (SleepRoutineRepository(appContext).getSession() == null) {
                return false
            }
            return try {
                appContext.startService(createResumeIntent(appContext))
                true
            } catch (exception: IllegalStateException) {
                // 부팅·업데이트 수신은 백그라운드 시작 허용 대상이지만, 거부돼도 리시버의 다른 시작 처리는 이어 가도록 기록만 함
                Log.w(exception)
                false
            }
        }

        /**
         * 저장된 세션이 있으면 서비스 루틴 없이 마무리하고 세션 정리
         *
         * 프로세스 정리 뒤 서비스 재생성 전의 중지 요청, 포그라운드 시작 거부, 종료 시각 알람에서 사용
         */
        internal suspend fun finishSavedSession(context: Context) {
            val appContext = context.applicationContext
            val session = SleepRoutineRepository(appContext).getSession() ?: return
            // 기기 동작은 서비스의 루틴 코루틴과 같은 메인 스레드에서 실행
            withContext(Dispatchers.Main) { createRunner(appContext, session, onFailure = {}).finish() }
            clearSession(appContext)
        }

        /** 세션 삭제와 종료 시각 알람 취소 */
        private suspend fun clearSession(context: Context) {
            SleepRoutineRepository(context).clearSession()
            runAlarmCall { SleepRoutineFinishReceiver.cancelAlarm(context) }
        }

        private suspend fun scheduleFinishAlarm(context: Context, endTimeMillis: Long) {
            runAlarmCall { SleepRoutineFinishReceiver.scheduleAlarm(context, endTimeMillis) }
        }

        /**
         * 종료 시각 알람 예약·취소 실행
         *
         * AlarmManager 호출은 Binder 왕복 동안 스레드를 막아 IO에서 실행.
         * 알람은 서비스의 종료 대기를 받치는 수단이라 실패해도 기록만 하고 루틴은 이어 감
         */
        private suspend fun runAlarmCall(block: () -> Unit) {
            withContext(Dispatchers.IO) {
                runSuspendCatching { block() }
                    .onFailure { Log.w("finish alarm failed : ${it::class.java.simpleName}") }
            }
        }
    }

    /**
     * 루틴 코루틴 범위
     *
     * [SleepRoutineRunner.finish]는 취소한 루틴 코루틴과 같은 스레드에서 불러야 실행 단계와 겹치지 않으므로,
     * 서비스 콜백(메인 스레드)에서 바로 마무리하는 [stopRoutine]과 같은 메인 스레드에서 루틴을 돌림
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository by lazy { SleepRoutineRepository(applicationContext) }

    /** 이 인스턴스가 마지막으로 시작·재개한 세션의 러너, 마무리 여부를 되돌리지 않으므로 실행마다 새로 만듦 */
    private var runner: SleepRoutineRunner? = null

    /** 시작·재개한 루틴 코루틴 */
    @VisibleForTesting
    internal var routineJob: Job? = null
        private set

    /**
     * 이 인스턴스에서 루틴 시작·재개 여부
     *
     * 중지 요청 때 바로 마무리할지 판단에 사용.
     */
    @VisibleForTesting
    internal val routineStarted: Boolean
        get() = runner != null

    /** onCreate의 포그라운드 시작 거부 여부 */
    private var foregroundStartFailed = false
    private val wakeLock by lazy { PartialWakeLock(this, WAKE_LOCK_TAG) }

    override val notificationId: Int = NOTIFICATION_ID

    override val type: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
    } else {
        0
    }

    override fun onCreateNotification(): Notification = createNotification(endTimeMillis = null)

    /**
     * 포그라운드 시작 거부 대비
     *
     * Android 12 이상에서 백그라운드 START_STICKY 재생성 때 startForeground가 ForegroundServiceStartNotAllowedException(IllegalStateException 하위)을 던짐.
     * 그대로 두면 크래시 뒤 재생성이 반복되므로 표시만 남기고 [onStartCommand]에서 처리
     */
    override fun onCreate() {
        try {
            super.onCreate()
        } catch (exception: IllegalStateException) {
            Log.w(exception)
            foregroundStartFailed = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        if (foregroundStartFailed) {
            handleWithoutForeground(stopRequested = isStopping)
            return result
        }
        if (isStopping) {
            stopRoutine(stopStartId = startId)
            return result
        }
        if (routineJob?.isActive == true) {
            // 같은 바로가기를 다시 눌러 YouTube가 처음부터 다시 열리지 않도록 무시
            showToast(R.string.sleep_routine_already_running)
            return result
        }
        val previousCleanup = cleanupJob
        routineJob = scope.launch {
            // 지금 종료 직후 다시 시작하면 이전 세션 삭제를 마친 뒤 세션을 읽고 써야 새 세션이 지워지지 않음
            previousCleanup?.join()
            // START_STICKY 재생성은 인텐트가 null, 앱 업데이트·재부팅 뒤 재개는 재개 표시
            runRoutine(resumeRequested = intent == null || intent.getBooleanExtra(EXTRA_RESUME, false))
            stopSelf()
        }
        return result
    }

    /**
     * 중지 인텐트를 받아도 바로 멈추지 않음
     *
     * 마무리와 세션 정리를 포그라운드 서비스가 살아 있는 동안 마치도록, [onStartCommand]의 [stopRoutine]·[handleWithoutForeground]가 정리 뒤 멈춤
     */
    override fun onStopRequested(startId: Int) = Unit

    /**
     * 시작·재개 요청 처리
     *
     * 재개 요청이면 저장된 세션의 남은 대기와 마무리만 진행.
     * 시작 요청이면 저장된 설정으로 새 세션을 만들어 앱 실행 단계부터 진행
     */
    private suspend fun runRoutine(resumeRequested: Boolean) {
        val savedSession = repository.getSession()
        if (resumeRequested) {
            savedSession?.let { progress(it, settings = null) }
            return
        }
        if (savedSession != null && savedSession.endTimeMillis > System.currentTimeMillis()) {
            // 프로세스 정리 뒤 START_STICKY 재생성 전에 바로가기를 누른 경우, 앱을 다시 실행하지 않고 남은 대기를 이어 감
            showToast(R.string.sleep_routine_already_running)
            progress(savedSession, settings = null)
            return
        }
        val settings = repository.getSettings()
        if (!SleepRoutineSettings.isValidYoutubeUrl(settings.youtubeUrl)) {
            showToast(R.string.sleep_routine_url_required)
            return
        }
        val startTimeMillis = System.currentTimeMillis()
        val session = SleepRoutineSession(
            startTimeMillis = startTimeMillis,
            // Int 곱셈은 넘칠 수 있어 Long으로 계산
            endTimeMillis = startTimeMillis + settings.durationMinutes * 60_000L,
            // 방해 금지를 켜기 전 상태로 판단해야 하므로 앱 실행 단계 전에 확인
            disableDoNotDisturbOnFinish = DoNotDisturbController(applicationContext).isOff(),
        )
        // 저장에 실패해도 루틴은 진행(프로세스가 정리되면 재개할 세션이 없음)
        repository.startSession(session)
            .onFailure { Log.w("startSession failed : $it") }
        progress(session, settings)
    }

    /**
     * [session]을 종료 시각까지 진행한 뒤 세션 정리
     *
     * [settings]가 있으면 앱 실행 단계부터, 없으면 남은 대기와 마무리만 진행
     */
    private suspend fun progress(session: SleepRoutineSession, settings: SleepRoutineSettings?) {
        val sessionRunner = createRunner(applicationContext, session, ::showFailureToast)
        runner = sessionRunner
        acquireWakeLock(session.endTimeMillis)
        updateNotification(session.endTimeMillis)
        scheduleFinishAlarm(applicationContext, session.endTimeMillis)
        if (settings == null) {
            sessionRunner.resume()
        } else {
            sessionRunner.start(
                youtubeUrl = settings.youtubeUrl,
                volumeLevel = settings.volumeLevel.takeIf { settings.volumeEnabled },
            )
        }
        clearSession(applicationContext)
    }

    /**
     * 알림·화면·종료 시각 알람의 종료 요청과 중지 인텐트 없는 종료 처리
     *
     * 남은 대기를 취소하고 바로 마무리.
     * 프로세스 정리 뒤 START_STICKY 재시작 전에 요청이 오면 이 인스턴스가 시작한 루틴이 없으므로, 저장된 세션이 있을 때 마무리.
     * 중지 요청이면 세션 정리를 마친 뒤 멈춰, 정리가 포그라운드 서비스 없는 프로세스에서 돌지 않게 함.
     * 그사이 새 시작 요청이 왔으면 [stopStartId]가 최신 시작 ID가 아니라 멈추지 않음
     *
     * @param stopStartId 중지 인텐트의 시작 ID, 이미 종료 중인 onDestroy에서 부르면 null
     */
    private fun stopRoutine(stopStartId: Int?) {
        routineJob?.cancel()
        val startedRunner = runner
        // 취소한 루틴 코루틴과 같은 메인 스레드에서 바로 마무리
        startedRunner?.finish()
        val appContext = applicationContext
        launchCleanup {
            if (startedRunner == null) {
                finishSavedSession(appContext)
            } else {
                clearSession(appContext)
            }
            if (stopStartId != null) {
                withContext(Dispatchers.Main) { stopSelf(stopStartId) }
            }
        }
    }

    /**
     * 포그라운드 시작이 거부된 인스턴스의 처리
     *
     * 포그라운드가 아닌 서비스는 wake lock을 쥐어도 백그라운드에서 곧 시스템이 멈추므로 종료 시각까지 기다리지 않음.
     * 중지 요청이거나 종료 시각이 지났으면 바로 마무리하고, 남은 시간이 있으면 종료 시각 알람을 다시 걸어 마무리를 알람에 맡김.
     * 정리를 마칠 때까지 서비스를 유지해 프로세스가 먼저 정리되지 않게 하고, 마친 뒤 stopSelf로 재생성 반복을 막음
     */
    private fun handleWithoutForeground(stopRequested: Boolean) {
        val appContext = applicationContext
        launchCleanup {
            val session = SleepRoutineRepository(appContext).getSession()
            if (session != null) {
                if (stopRequested || session.endTimeMillis <= System.currentTimeMillis()) {
                    finishSavedSession(appContext)
                } else {
                    scheduleFinishAlarm(appContext, session.endTimeMillis)
                }
            }
            withContext(Dispatchers.Main) { stopSelf() }
        }
    }

    override fun onDestroy() {
        if (routineStarted && routineJob?.isActive == true) {
            // stopService처럼 중지 인텐트 없이 멈추면 루틴 코루틴이 취소만 되고 방해 금지가 켜진 채 남음
            stopRoutine(stopStartId = null)
        }
        scope.cancel()
        wakeLock.release()
        super.onDestroy()
    }

    /**
     * 기본 재시작 끔
     *
     * 멈추면 바로 다시 시작하는 기본 동작은 끝난 루틴을 다시 시작함.
     * 프로세스 정리 뒤 재개는 START_STICKY 재시작과 종료 시각 알람이 담당
     */
    override fun restartIfNeeded() = Unit

    /**
     * 종료 시각 뒤 여유까지 wake lock 획득
     *
     * 제한 시간은 지금 벽시계로 한 번 계산하므로 진행 중 벽시계가 뒤로 바뀌면 종료 대기보다 먼저 풀릴 수 있음.
     * 그때도 종료 시각 알람(벽시계 기준 RTC_WAKEUP)이 기기를 깨워 마무리함
     */
    private fun acquireWakeLock(endTimeMillis: Long) {
        val timeoutMillis = (endTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L) + WAKE_LOCK_MARGIN_MILLIS
        wakeLock.acquire(timeoutMillis.milliseconds)
    }

    private fun createNotification(endTimeMillis: Long?): Notification {
        NotificationUtil.createNotificationChannel(
            this,
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.sleep_routine_notification_channel),
            NotificationManagerCompat.IMPORTANCE_LOW,
        )
        val title = getString(
            if (endTimeMillis == null) R.string.sleep_routine_notification_preparing else R.string.sleep_routine_notification_title
        )
        val message = endTimeMillis
            ?.let { getString(R.string.sleep_routine_notification_text, DateFormat.getTimeFormat(this).format(Date(it))) }
            .orEmpty()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        // 기능 모듈은 앱의 화면 클래스를 모르므로 앱 실행 인텐트 사용, 런처 액티비티가 없으면 터치 동작 없음
        val contentIntent = appLaunchIntent()
            ?.let { PendingIntent.getActivity(this, NOTIFICATION_ID, it, flags) }
        // 포그라운드 서비스가 실행 중이라 백그라운드에서도 startService 허용
        val stopIntent = PendingIntent.getService(
            this,
            NOTIFICATION_ID,
            createStopIntent(this, SleepRoutineService::class.java),
            flags,
        )
        return NotificationUtil.createNotification(this, NOTIFICATION_CHANNEL_ID, title, message) { builder ->
            builder.setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(contentIntent)
                .addAction(0, getString(R.string.sleep_routine_notification_stop), stopIntent)
            if (endTimeMillis != null) {
                // 남은 시간을 시스템이 그려 주기적으로 알림을 갱신하지 않음
                builder.setWhen(endTimeMillis)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
            }
        }
    }

    @SuppressLint("MissingPermission") // 알림 권한 확인 뒤 호출
    private fun updateNotification(endTimeMillis: Long) {
        if (!PermissionHelper.isNotificationPermissionGranted(this)) {
            return
        }
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, createNotification(endTimeMillis))
    }

    private fun showFailureToast(failure: SleepRoutineFailure) {
        showToast(
            when (failure) {
                SleepRoutineFailure.DO_NOT_DISTURB -> R.string.sleep_routine_failed_do_not_disturb
                SleepRoutineFailure.SLEEP_TRACKING -> R.string.sleep_routine_failed_sleep_tracking
                SleepRoutineFailure.YOUTUBE -> R.string.sleep_routine_failed_youtube
                SleepRoutineFailure.SCREEN_OFF -> R.string.sleep_routine_failed_screen_off
            }
        )
    }

    private fun showToast(@StringRes messageResId: Int) {
        Toast.makeText(this, messageResId, Toast.LENGTH_LONG).show()
    }
}
