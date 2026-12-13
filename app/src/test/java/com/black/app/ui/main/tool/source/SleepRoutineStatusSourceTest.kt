package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.feature.sleeproutine.data.SleepRoutineRepository
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.model.SleepRoutineSettings
import com.black.feature.sleeproutine.ui.SleepRoutineSystemControl
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import com.black.feature.sleeproutine.R as SleepRoutineR

/** [SleepRoutineStatusSource]의 진행 중·꺼짐 상태와 진행 막대 정보 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SleepRoutineStatusSourceTest : BaseTest() {

    @MockK
    lateinit var repository: SleepRoutineRepository

    @MockK
    lateinit var systemControl: SleepRoutineSystemControl

    private val endTimeMillis = todayAt(0, 50)

    private val nowMillis = todayAt(0, 8)

    /** 23:50 시작, 00:50 종료인 60분 세션 */
    private val session = SleepRoutineSession(
        startTimeMillis = endTimeMillis - 60 * 60_000L,
        endTimeMillis = endTimeMillis,
        disableDoNotDisturbOnFinish = true,
    )

    private fun TestScope.createSource(clock: () -> Long = { nowMillis }) =
        SleepRoutineStatusSource(repository, systemControl, clock, UnconfinedTestDispatcher(testScheduler))

    /** 서비스 실행 여부, 세션, 저장된 정지 시간 설정 */
    private fun givenRoutine(running: Boolean, session: SleepRoutineSession?, durationMinutes: Int = 60) {
        every { systemControl.running } returns MutableStateFlow(running)
        every { repository.session } returns MutableStateFlow(session)
        coEvery { repository.getSettings() } returns SleepRoutineSettings(durationMinutes = durationMinutes)
    }

    /**
     * 진행 중이면 종료 시각·남은 분과 진행 막대 정보가 채워지는지 검증
     *
     * Given: 서비스 실행 중, 23:50 시작·00:50 종료 세션, 지금 00:08, 정지 시간 60분
     * When: 상태 수집
     * Then: RUNNING, ["진행 중", "00:50 종료", "남은 42분"], 진행 0.3, 남은 42분, 시작 23:50, 종료 00:50
     */
    @Test
    fun test_01_runningShowsEndTimeAndProgress() = runTest {
        /** Given **/
        givenRoutine(running = true, session = session)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.RUNNING, status.state)
        assertEquals(
            listOf(
                ToolText(R.string.main_status_in_progress),
                ToolText(SleepRoutineR.string.sleep_routine_end_time_label, listOf(ToolClockTime(endTimeMillis))),
                ToolText(R.string.main_remain_minutes, listOf(42)),
            ),
            status.summary,
        )
        val progress = requireNotNull(status.progress)
        assertEquals(0.3f, progress.fraction, 0.001f)
        assertEquals(42, progress.remainMinutes)
        assertEquals(ToolClockTime(session.startTimeMillis), progress.startTime)
        assertEquals(ToolClockTime(endTimeMillis), progress.endTime)
    }

    /**
     * 진행 중이 아니면 꺼짐과 정지 시간이 보이는지 검증
     *
     * Given: 서비스 멈춤, 세션 없음, 정지 시간 60분
     * When: 상태 수집
     * Then: OFF, "정지 시간 60분"
     */
    @Test
    fun test_02_idleShowsDuration() = runTest {
        /** Given **/
        givenRoutine(running = false, session = null)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(
                ToolKey.SLEEP_ROUTINE,
                ToolState.OFF,
                summary = listOf(ToolText(R.string.main_status_duration_minutes, listOf(60))),
            ),
            status,
        )
    }

    /**
     * 서비스 없이 세션만 남아도 진행 중인지 검증(수면 루틴 화면의 진행 중 판단과 같음)
     *
     * Given: 서비스 멈춤, 23:50 시작·00:50 종료 세션
     * When: 상태 수집
     * Then: RUNNING
     */
    @Test
    fun test_03_sessionWithoutServiceIsRunning() = runTest {
        /** Given **/
        givenRoutine(running = false, session = session)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.RUNNING, status.state)
    }

    /**
     * 시작 직후 세션이 기록되기 전에는 진행 중만 보이는지 검증
     *
     * Given: 서비스 실행 중, 세션 없음
     * When: 상태 수집
     * Then: RUNNING, ["진행 중"], 진행 막대 정보 없음
     */
    @Test
    fun test_04_runningWithoutSessionShowsInProgressOnly() = runTest {
        /** Given **/
        givenRoutine(running = true, session = null)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(listOf(ToolText(R.string.main_status_in_progress)), status.summary)
        assertNull(status.progress)
    }

    /**
     * 남은 분 표시가 바뀌는 때에 상태를 다시 내는지 검증
     *
     * Given: 서비스 실행 중, 23:50 시작·00:50 종료 세션, 테스트 가상 시간을 따라가는 현재 시각(00:08 시작)
     * When: 상태 두 개 수집
     * Then: 남은 42분 다음 41분
     */
    @Test
    fun test_05_emitsAgainWhenRemainingMinuteChanges() = runTest {
        /** Given **/
        givenRoutine(running = true, session = session)
        val source = createSource { nowMillis + testScheduler.currentTime }

        /** When **/
        val statuses = source.status(flowOf(Unit)).take(2).toList()

        /** Then **/
        assertEquals(listOf(42, 41), statuses.map { requireNotNull(it.progress).remainMinutes })
    }

    /**
     * 진행 중에 정지 시간을 바꿔 저장해도 진행 막대가 세션의 시작·종료 시각으로 계산되는지 검증
     *
     * Given: 서비스 실행 중, 23:50 시작·00:50 종료 세션, 지금 00:08, 저장된 정지 시간 30분
     * When: 상태 수집
     * Then: 진행 0.3, 남은 42분, 시작 23:50
     */
    @Test
    fun test_06_progressUsesSessionStartTime() = runTest {
        /** Given **/
        givenRoutine(running = true, session = session, durationMinutes = 30)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        val progress = requireNotNull(status.progress)
        assertEquals(0.3f, progress.fraction, 0.001f)
        assertEquals(42, progress.remainMinutes)
        assertEquals(ToolClockTime(session.startTimeMillis), progress.startTime)
    }
}
