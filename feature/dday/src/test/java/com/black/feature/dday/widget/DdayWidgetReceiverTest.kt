package com.black.feature.dday.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.black.test.BaseTest
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockkConstructor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBroadcastPendingResult
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** [DdayWidgetReceiver]의 자정·시간 변경 액션 처리와 위젯 갱신·비활성 콜백 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DdayWidgetReceiverTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val receiver = DdayWidgetReceiver()
    private val primaryWorkName = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES[0]
    private val alternateWorkName = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES[1]

    @Before
    fun setupWorkManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    private fun alarmShadow() = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

    private fun workStates(workName: String): List<WorkInfo.State> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName).get().map { it.state }

    /** 위젯이 놓인 상태처럼 자정 알람과 두 이름의 감시 작업을 모두 걺 */
    private fun scheduleAll() {
        val refresher = DdayWidgetRefresher(context)
        refresher.scheduleNextMidnight()
        refresher.restartCalendarWatch()
        refresher.continueCalendarWatch(primaryWorkName)
    }

    /**
     * 시스템이 브로드캐스트를 전달할 때처럼 `goAsync`가 null이 아니도록 수신기에 PendingResult를 넣음
     *
     * Glance의 `onUpdate`는 `goAsync` 결과를 null 확인 없이 마치므로, 직접 호출하는 테스트에서 이것 없이 부르면 백그라운드에서 예외가 남.
     */
    private fun BroadcastReceiver.attachPendingResult() {
        val pendingResult = ReflectionHelpers.callStaticMethod<BroadcastReceiver.PendingResult>(
            ShadowBroadcastPendingResult::class.java,
            "create",
            ClassParameter.from(Int::class.javaPrimitiveType, 0),
            ClassParameter.from(String::class.java, null),
            ClassParameter.from(Bundle::class.java, null),
            ClassParameter.from(Boolean::class.javaPrimitiveType, false),
        )
        ReflectionHelpers.callInstanceMethod<Unit>(
            this,
            "setPendingResult",
            ClassParameter.from(BroadcastReceiver.PendingResult::class.java, pendingResult),
        )
    }

    /** IO에서 도는 수신기 처리가 알람과 두 이름의 감시 작업을 모두 지울 때까지 실제 시간으로 대기 */
    private suspend fun awaitAllCancelled() = withContext(Dispatchers.Default) {
        withTimeout(10_000L) {
            while (
                alarmShadow().peekNextScheduledAlarm() != null ||
                DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES.any { WorkInfo.State.ENQUEUED in workStates(it) }
            ) {
                delay(50L)
            }
        }
    }

    /**
     * 자정 액션을 받으면 다음 자정 알람과 캘린더 변경 감시를 다시 걸고 위젯을 갱신하는지 검증
     *
     * Given: 위젯이 놓였고(갱신은 실제 Glance 대신 생략) 예약된 알람과 감시가 없는 상태
     * When: ACTION_MIDNIGHT_REFRESH 브로드캐스트 수신
     * Then: refresh 호출, ACTION_MIDNIGHT_REFRESH 알람 예약, 첫 이름의 감시 작업 대기
     */
    @Test
    fun test_01_midnightActionReschedulesAndRefreshes() = runTest {
        /** Given **/
        mockkConstructor(DdayWidgetRefresher::class)
        coEvery { anyConstructed<DdayWidgetRefresher>().hasWidgets() } returns true
        coEvery { anyConstructed<DdayWidgetRefresher>().refresh() } just Runs
        assertNull(alarmShadow().peekNextScheduledAlarm())

        /** When **/
        receiver.onReceive(context, Intent(DdayWidgetReceiver.ACTION_MIDNIGHT_REFRESH))

        /** Then **/
        // 예약이 갱신보다 먼저이므로 갱신 호출을 기다리면 예약도 끝나 있음
        coVerify(timeout = 10_000L) { anyConstructed<DdayWidgetRefresher>().refresh() }
        val alarm = alarmShadow().peekNextScheduledAlarm()
        assertNotNull(alarm)
        assertEquals(DdayWidgetReceiver.ACTION_MIDNIGHT_REFRESH, shadowOf(alarm.operation).savedIntent.action)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), workStates(primaryWorkName))
    }

    /**
     * 위젯이 갱신되면 goAsync 없이 알람과 캘린더 변경 감시가 바로 걸리는지 검증
     *
     * Given: 예약이 없는 상태
     * When: onUpdate 호출
     * Then: 반환 직후 알람과 첫 이름의 대기 중인 감시 작업이 있음
     */
    @Test
    fun test_02_onUpdateSchedulesSynchronously() = runTest {
        /** Given **/
        receiver.attachPendingResult()

        /** When **/
        receiver.onUpdate(context, AppWidgetManager.getInstance(context), intArrayOf())

        /** Then **/
        assertNotNull(alarmShadow().peekNextScheduledAlarm())
        assertEquals(listOf(WorkInfo.State.ENQUEUED), workStates(primaryWorkName))
    }

    /**
     * 마지막 위젯이 지워지면 goAsync 없이 알람과 두 이름의 감시가 바로 취소되는지 검증
     *
     * Given: 알람과 두 이름의 감시가 걸린 상태
     * When: onDisabled 호출
     * Then: 반환 직후 알람이 없고 두 이름 모두 감시 작업이 대기 상태로 남지 않음
     */
    @Test
    fun test_03_onDisabledCancelsSynchronously() = runTest {
        /** Given **/
        scheduleAll()

        /** When **/
        receiver.onDisabled(context)

        /** Then **/
        assertNull(alarmShadow().peekNextScheduledAlarm())
        assertTrue(workStates(primaryWorkName).none { it == WorkInfo.State.ENQUEUED })
        assertTrue(workStates(alternateWorkName).none { it == WorkInfo.State.ENQUEUED })
    }

    /**
     * 놓인 위젯이 없으면 자정 액션이 알람과 감시를 취소하고 끝나는지 검증
     *
     * Given: 위젯은 없는데 알람과 두 이름의 감시가 남아 있는 상태
     * When: ACTION_MIDNIGHT_REFRESH 브로드캐스트 수신
     * Then: 알람이 지워지고 두 이름 모두 감시 작업이 대기 상태로 남지 않음
     */
    @Test
    fun test_04_midnightActionWithoutWidgetCancelsAll() = runTest {
        /** Given **/
        scheduleAll()
        assertNotNull(alarmShadow().peekNextScheduledAlarm())

        /** When **/
        receiver.onReceive(context, Intent(DdayWidgetReceiver.ACTION_MIDNIGHT_REFRESH))
        awaitAllCancelled()

        /** Then **/
        assertNull(alarmShadow().peekNextScheduledAlarm())
        assertTrue(workStates(primaryWorkName).none { it == WorkInfo.State.ENQUEUED })
        assertTrue(workStates(alternateWorkName).none { it == WorkInfo.State.ENQUEUED })
    }

    /**
     * 설정 화면의 갱신 요청을 받으면 위젯을 갱신하는지 검증
     *
     * Given: 위젯이 놓였고(갱신은 실제 Glance 대신 생략) 예약이 없는 상태
     * When: refreshIntent 브로드캐스트 수신
     * Then: refresh 호출, 자정 알람 예약
     */
    @Test
    fun test_06_refreshActionRefreshes() = runTest {
        /** Given **/
        mockkConstructor(DdayWidgetRefresher::class)
        coEvery { anyConstructed<DdayWidgetRefresher>().hasWidgets() } returns true
        coEvery { anyConstructed<DdayWidgetRefresher>().refresh() } just Runs

        /** When **/
        receiver.onReceive(context, DdayWidgetReceiver.refreshIntent(context))

        /** Then **/
        coVerify(timeout = 10_000L) { anyConstructed<DdayWidgetRefresher>().refresh() }
        assertNotNull(alarmShadow().peekNextScheduledAlarm())
    }

    /**
     * 첫 위젯 배치의 onEnabled는 예약하지 않고 뒤이은 onUpdate에 맡기는지 검증
     *
     * Given: 예약이 없는 상태
     * When: onEnabled 호출
     * Then: 알람과 감시 작업이 없음
     */
    @Test
    fun test_05_onEnabledDoesNotSchedule() = runTest {
        /** Given / When **/
        receiver.onEnabled(context)

        /** Then **/
        assertNull(alarmShadow().peekNextScheduledAlarm())
        assertTrue(workStates(primaryWorkName).isEmpty())
    }
}
