package com.black.feature.sleeproutine.receiver

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import com.black.core.service.BaseForegroundService
import com.black.feature.sleeproutine.data.SleepRoutineRepository
import com.black.feature.sleeproutine.data.datastore.SleepRoutineDataStore
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.service.SleepRoutineService
import com.black.test.BaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import kotlin.time.Duration.Companion.milliseconds

/**
 * [SleepRoutineFinishReceiver]의 종료 시각 알람 예약·취소와 알람 수신 때 마무리 경로 검증
 *
 * 수신 처리는 goAsync로 이어 가는 Dispatchers.Default 범위에서 돌아, 결과는 실제 시간으로 기다림
 */
@Config(sdk = [34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SleepRoutineFinishReceiverTest : BaseTest() {

    private val application = RuntimeEnvironment.getApplication()
    private val repository = SleepRoutineRepository(application)
    private val notificationManager = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val alarmManager = application.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** DataStore가 프로세스 단일 인스턴스라 다른 테스트 클래스가 남긴 설정·세션 삭제 */
    @Before
    fun clearBefore() = runTest {
        ShadowAlarmManager.reset()
        SleepRoutineDataStore(application).clear()
    }

    @After
    fun clearAfter() = runTest {
        SleepRoutineDataStore(application).clear()
    }

    /** 방해 금지 접근 허용 후 우선순위만 허용으로 켜 둠 */
    private fun enableDoNotDisturb() {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }

    /** 종료 시각 알람이 울린 것처럼 수신기에 알람 인텐트 전송 */
    private fun sendFinishAlarm() {
        application.sendBroadcast(SleepRoutineFinishReceiver.alarmIntent(application))
        shadowOf(application.mainLooper).idle()
    }

    /**
     * [condition]이 참이 될 때까지 실제 시간으로 최대 5초 대기
     *
     * 마무리의 기기 동작은 테스트 스케줄러(Dispatchers.Main 대체)로 넘어가므로 테스트 본문을 멈춰 그 작업이 돌게 함
     */
    private suspend fun awaitCondition(condition: suspend () -> Boolean) {
        repeat(500) {
            if (condition()) {
                return
            }
            withContext(Dispatchers.Default) { delay(10.milliseconds) }
        }
        throw AssertionError("condition not met")
    }

    /**
     * 알람 예약이 종료 시각의 RTC_WAKEUP 알람을 걸고 같은 알람을 다시 예약하면 바꾸며, 취소하면 지우는지 검증
     *
     * Given: 예약된 알람 없음
     * When: 5_000으로 예약, 6_000으로 다시 예약, 취소
     * Then: 다시 예약 뒤 알람은 6_000 하나(RTC_WAKEUP), 취소 뒤 알람 없음
     */
    @Test
    fun test_01_scheduleReplacesAndCancelRemovesAlarm() = runTest {
        /** Given / When **/
        SleepRoutineFinishReceiver.scheduleAlarm(application, 5_000L)
        SleepRoutineFinishReceiver.scheduleAlarm(application, 6_000L)
        val scheduled = shadowOf(alarmManager).scheduledAlarms.toList()
        SleepRoutineFinishReceiver.cancelAlarm(application)

        /** Then **/
        assertEquals(listOf(6_000L), scheduled.map { it.triggerAtMs })
        assertEquals(AlarmManager.RTC_WAKEUP, scheduled.single().type)
        assertEquals(emptyList<Any>(), shadowOf(alarmManager).scheduledAlarms)
    }

    /**
     * 서비스가 진행 중이 아닐 때 알람이 울리면 저장된 세션 기준으로 마무리하는지 검증
     *
     * Given: 방해 금지 접근 허용·우선순위만 허용, 마무리 때 방해 금지를 끄는 세션 저장, 서비스 미실행
     * When: 종료 시각 알람 수신 후 세션 삭제까지 대기
     * Then: 방해 금지 꺼짐(모두 허용), 세션 삭제, 서비스 시작 요청 없음
     */
    @Test
    fun test_02_alarmFinishesSavedSessionWithoutService() = runTest {
        /** Given **/
        enableDoNotDisturb()
        repository.startSession(SleepRoutineSession(System.currentTimeMillis() - 60 * 60_000L, System.currentTimeMillis(), disableDoNotDisturbOnFinish = true))

        /** When **/
        sendFinishAlarm()
        awaitCondition { repository.getSession() == null }

        /** Then **/
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, notificationManager.currentInterruptionFilter)
        assertNull(repository.getSession())
        assertNull(shadowOf(application).nextStartedService)
    }

    /**
     * 시작 전부터 방해 금지가 켜져 있던 세션은 알람으로 마무리해도 방해 금지를 그대로 두는지 검증
     *
     * Given: 방해 금지 접근 허용·우선순위만 허용, 마무리 때 방해 금지를 끄지 않는 세션 저장
     * When: 종료 시각 알람 수신 후 세션 삭제까지 대기
     * Then: 방해 금지 우선순위만 허용 유지, 세션 삭제
     */
    @Test
    fun test_03_alarmKeepsDoNotDisturbEnabledBeforeStart() = runTest {
        /** Given **/
        enableDoNotDisturb()
        repository.startSession(SleepRoutineSession(System.currentTimeMillis() - 60 * 60_000L, System.currentTimeMillis(), disableDoNotDisturbOnFinish = false))

        /** When **/
        sendFinishAlarm()
        awaitCondition { repository.getSession() == null }

        /** Then **/
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, notificationManager.currentInterruptionFilter)
        assertNull(repository.getSession())
    }

    /**
     * 서비스가 이 프로세스에서 진행 중이면 직접 마무리하지 않고 서비스에 중지 요청을 보내는지 검증
     *
     * Given: 방해 금지 접근 허용·우선순위만 허용, 세션 저장, 생성된(실행 중인) 서비스
     * When: 종료 시각 알람 수신 후 서비스 시작 요청까지 대기
     * Then: 중지 표시를 담은 서비스 시작 요청, 방해 금지·세션은 서비스가 처리하도록 그대로
     */
    @Test
    fun test_04_alarmRequestsStopWhileServiceRunning() = runTest {
        /** Given **/
        enableDoNotDisturb()
        repository.startSession(SleepRoutineSession(System.currentTimeMillis() - 60 * 60_000L, System.currentTimeMillis(), disableDoNotDisturbOnFinish = true))
        val controller = Robolectric.buildService(SleepRoutineService::class.java).create()

        /** When **/
        sendFinishAlarm()
        awaitCondition { shadowOf(application).peekNextStartedService() != null }
        val startedService = shadowOf(application).nextStartedService
        controller.destroy()

        /** Then **/
        assertEquals(SleepRoutineService::class.java.name, startedService.component?.className)
        assertTrue(startedService.getBooleanExtra(BaseForegroundService.EXTRA_STOP, false))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, notificationManager.currentInterruptionFilter)
        assertNotNull(repository.getSession())
    }
}
