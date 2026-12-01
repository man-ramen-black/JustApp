package com.black.feature.dday.widget

import android.app.AlarmManager
import android.content.Context
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.ZoneId
import java.time.ZonedDateTime

/** [DdayWidgetRefresher]의 자정 알람 예약, 캘린더 변경 감시 작업, 취소 동작 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DdayWidgetRefresherTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val seoul = ZoneId.of("Asia/Seoul")
    private val primaryWorkName = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES[0]
    private val alternateWorkName = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES[1]

    private lateinit var refresher: DdayWidgetRefresher

    @Before
    fun setupRefresher() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        refresher = DdayWidgetRefresher(context)
    }

    private fun scheduledAlarmManager() = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

    private fun workInfos(workName: String): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName).get()

    /**
     * 다음 날 0시에 갱신 알람이 예약되는지 검증
     *
     * Given: 2026-11-20 18:00(서울)
     * When: scheduleNextMidnight 호출
     * Then: RTC 알람의 시각이 2026-11-21 00:00(서울) 밀리초이고 인텐트 액션이 ACTION_MIDNIGHT_REFRESH
     */
    @Test
    fun test_01_scheduleNextMidnightAtStartOfNextDay() = runTest {
        /** Given **/
        val now = ZonedDateTime.of(2026, 11, 20, 18, 0, 0, 0, seoul)
        val expectedTrigger = ZonedDateTime.of(2026, 11, 21, 0, 0, 0, 0, seoul).toInstant().toEpochMilli()

        /** When **/
        refresher.scheduleNextMidnight(now)

        /** Then **/
        val alarm = scheduledAlarmManager().peekNextScheduledAlarm()
        assertNotNull(alarm)
        assertEquals(AlarmManager.RTC, alarm.type)
        assertEquals(expectedTrigger, alarm.triggerAtMs)
        assertEquals(DdayWidgetReceiver.ACTION_MIDNIGHT_REFRESH, shadowOf(alarm.operation).savedIntent.action)
    }

    /**
     * 캘린더 변경 감시가 콘텐츠 URI 트리거 작업으로 대기하는지 검증
     *
     * Given: 감시 작업이 없는 상태
     * When: restartCalendarWatch 호출
     * Then: 첫 이름의 고유 작업이 대기 상태이고 이름 태그와 CalendarContract.CONTENT_URI(하위 포함) 트리거가 있음
     */
    @Test
    fun test_02_restartCalendarWatchEnqueuesContentTrigger() = runTest {
        /** Given / When **/
        refresher.restartCalendarWatch()

        /** Then **/
        val infos = workInfos(primaryWorkName)
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos.single().state)
        assertTrue(primaryWorkName in infos.single().tags)
        val triggers = infos.single().constraints.contentUriTriggers
        assertTrue(
            triggers.any { it.uri == CalendarContract.CONTENT_URI && it.isTriggeredForDescendants },
        )
    }

    /**
     * cancelAll이 알람과 두 이름의 감시 작업을 모두 지우는지 검증
     *
     * Given: 자정 알람과 두 이름의 캘린더 변경 감시 작업이 걸린 상태
     * When: cancelAll 호출
     * Then: 예약된 알람이 없고 두 이름 모두 고유 작업이 취소됨
     */
    @Test
    fun test_03_cancelAllRemovesAlarmAndWork() = runTest {
        /** Given **/
        refresher.scheduleNextMidnight(ZonedDateTime.of(2026, 11, 20, 18, 0, 0, 0, seoul))
        refresher.restartCalendarWatch()
        refresher.continueCalendarWatch(primaryWorkName)

        /** When **/
        refresher.cancelAll()

        /** Then **/
        assertNull(scheduledAlarmManager().peekNextScheduledAlarm())
        assertTrue(workInfos(primaryWorkName).all { it.state == WorkInfo.State.CANCELLED })
        assertTrue(workInfos(alternateWorkName).all { it.state == WorkInfo.State.CANCELLED })
    }

    /**
     * 감시 작업이 다음 감시를 다른 이름으로 걸어 바로 대기하고, 다시 걸기는 다른 이름의 감시를 지우는지 검증
     *
     * Given: 첫 이름의 감시가 대기 중인 상태
     * When: continueCalendarWatch(첫 이름), 이어서 restartCalendarWatch 호출
     * Then: continue 뒤 다른 이름의 작업이 대기(BLOCKED 아님), restart 뒤 다른 이름은 취소되고 첫 이름만 대기
     */
    @Test
    fun test_04_continueUsesOtherNameAndRestartKeepsOne() = runTest {
        /** Given **/
        refresher.restartCalendarWatch()

        /** When **/
        refresher.continueCalendarWatch(primaryWorkName)

        /** Then **/
        assertEquals(listOf(WorkInfo.State.ENQUEUED), workInfos(alternateWorkName).map { it.state })
        assertTrue(alternateWorkName in workInfos(alternateWorkName).single().tags)

        /** When **/
        refresher.restartCalendarWatch()

        /** Then **/
        assertTrue(workInfos(alternateWorkName).all { it.state == WorkInfo.State.CANCELLED })
        assertEquals(listOf(WorkInfo.State.ENQUEUED), workInfos(primaryWorkName).map { it.state })
    }

    /**
     * 갱신 요청이 수신기를 지정한 ACTION_REFRESH 브로드캐스트로 나가는지 검증
     *
     * Given: 보낸 브로드캐스트가 없는 상태
     * When: requestRefresh 호출
     * Then: 마지막 브로드캐스트의 액션이 ACTION_REFRESH이고 대상이 DdayWidgetReceiver
     */
    @Test
    fun test_05_requestRefreshSendsExplicitBroadcast() = runTest {
        /** Given / When **/
        refresher.requestRefresh()

        /** Then **/
        val intent = shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last()
        assertEquals(DdayWidgetReceiver.ACTION_REFRESH, intent.action)
        assertEquals(DdayWidgetReceiver::class.java.name, intent.component?.className)
    }
}
