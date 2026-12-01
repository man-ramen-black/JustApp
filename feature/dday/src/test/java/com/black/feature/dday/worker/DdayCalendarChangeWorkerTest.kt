package com.black.feature.dday.worker

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.black.feature.dday.widget.DdayWidgetRefresher
import com.black.test.BaseTest
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockkConstructor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.Shadows.shadowOf

/**
 * [DdayCalendarChangeWorker]의 다음 감시 등록, 자정 알람 재예약, 위젯이 없을 때 취소 검증
 *
 * 테스트용 WorkManager로 작업을 실행하면 작업이 WorkManager의 동기 실행기 안에서 돌아 작업 상태 조회가 끝나지 않으므로,
 * 작업은 [TestListenableWorkerBuilder]로 직접 실행하고 같은 이름의 감시는 끝나지 않은(대기) 상태로 둠.
 * 같은 이름에 이어 붙이면 앞 작업이 끝나지 않아 `BLOCKED`가 되므로, 실행 중인 작업과 같은 조건을 검증함.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DdayCalendarChangeWorkerTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val primaryWorkName = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES[0]
    private val alternateWorkName = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES[1]

    @Before
    fun setupWorkManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        mockkConstructor(DdayWidgetRefresher::class)
        coEvery { anyConstructed<DdayWidgetRefresher>().refresh() } just Runs
    }

    private fun alarmShadow() = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

    private fun workStates(workName: String): List<WorkInfo.State> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName).get().map { it.state }

    /** [workName] 태그를 단 감시 작업을 직접 실행 */
    private suspend fun runWatchWork(workName: String): ListenableWorker.Result =
        TestListenableWorkerBuilder<DdayCalendarChangeWorker>(context)
            .setTags(listOf(workName))
            .build()
            .doWork()

    /**
     * 감시 작업이 다음 감시를 다른 이름으로 걸어 바로 관찰하고 자정 알람과 위젯 갱신까지 하는지 검증
     *
     * Given: 위젯이 놓였고 첫 이름의 감시가 끝나지 않은 상태
     * When: 첫 이름으로 감시 작업 실행
     * Then: 성공, 다른 이름의 작업이 대기(ENQUEUED, BLOCKED 아님), 자정 알람 예약, 위젯 갱신 1번
     */
    @Test
    fun test_01_workWatchesNextChangeUnderOtherName() = runTest {
        /** Given **/
        coEvery { anyConstructed<DdayWidgetRefresher>().hasWidgets() } returns true
        DdayWidgetRefresher(context).restartCalendarWatch()
        assertNull(alarmShadow().peekNextScheduledAlarm())

        /** When **/
        val result = runWatchWork(primaryWorkName)

        /** Then **/
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), workStates(alternateWorkName))
        assertNotNull(alarmShadow().peekNextScheduledAlarm())
        coVerify(exactly = 1) { anyConstructed<DdayWidgetRefresher>().refresh() }
    }

    /**
     * 다른 이름으로 실행된 감시 작업은 다시 첫 이름으로 다음 감시를 거는지 검증
     *
     * Given: 위젯이 놓였고 다른 이름의 감시만 끝나지 않은 상태
     * When: 다른 이름으로 감시 작업 실행
     * Then: 첫 이름의 작업이 대기
     */
    @Test
    fun test_02_alternateWorkWatchesNextChangeUnderPrimaryName() = runTest {
        /** Given **/
        coEvery { anyConstructed<DdayWidgetRefresher>().hasWidgets() } returns true
        DdayWidgetRefresher(context).continueCalendarWatch(primaryWorkName)

        /** When **/
        runWatchWork(alternateWorkName)

        /** Then **/
        assertEquals(listOf(WorkInfo.State.ENQUEUED), workStates(primaryWorkName))
    }

    /**
     * 놓인 위젯이 없으면 감시 작업이 다음 감시와 자정 알람을 남기지 않는지 검증
     *
     * Given: 위젯이 없고 첫 이름의 감시가 대기 중인 상태
     * When: 첫 이름으로 감시 작업 실행
     * Then: 두 이름 모두 대기 중인 작업이 없고 알람도 없으며 위젯 갱신을 부르지 않음
     */
    @Test
    fun test_03_noWidgetStopsWatching() = runTest {
        /** Given **/
        coEvery { anyConstructed<DdayWidgetRefresher>().hasWidgets() } returns false
        DdayWidgetRefresher(context).restartCalendarWatch()

        /** When **/
        runWatchWork(primaryWorkName)

        /** Then **/
        assertTrue(WorkInfo.State.ENQUEUED !in workStates(primaryWorkName))
        assertTrue(WorkInfo.State.ENQUEUED !in workStates(alternateWorkName))
        assertNull(alarmShadow().peekNextScheduledAlarm())
        coVerify(exactly = 0) { anyConstructed<DdayWidgetRefresher>().refresh() }
    }
}
