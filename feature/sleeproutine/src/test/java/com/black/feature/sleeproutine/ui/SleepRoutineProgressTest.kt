package com.black.feature.sleeproutine.ui

import com.black.test.BaseTest
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.util.concurrent.TimeUnit

/** [SleepRoutineProgress]의 남은 분 올림, 시작·종료 시각에서 구한 길이와 경과, 남은 분이 바뀌는 때의 갱신 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SleepRoutineProgressTest : BaseTest() {

    /** 계산 기준 현재 시각(epoch ms) */
    private val nowMillis = 1_700_000_000_000L

    private fun minutes(value: Long): Long = TimeUnit.MINUTES.toMillis(value)

    private fun seconds(value: Long): Long = TimeUnit.SECONDS.toMillis(value)

    /**
     * 분 단위로 나누어떨어지지 않는 남은 시간을 올림하고 시작·종료 시각에서 길이·경과·비율을 구하는지 검증
     *
     * Given: 종료 시각 현재+41분 30초, 시작 시각 종료-60분
     * When: SleepRoutineProgress.of, millisUntilNextChange 호출
     * Then: 남은 42분, 경과 18분, 길이 60분, 비율 0.3, 다음 갱신까지 30초
     */
    @Test
    fun test_01_remainingMinutesRoundUp() = runTest {
        /** Given **/
        val endTimeMillis = nowMillis + minutes(41) + seconds(30)
        val startTimeMillis = endTimeMillis - minutes(60)

        /** When **/
        val progress = SleepRoutineProgress.of(startTimeMillis, endTimeMillis, nowMillis)
        val untilNextChange = SleepRoutineProgress.millisUntilNextChange(endTimeMillis, nowMillis)

        /** Then **/
        assertEquals(SleepRoutineProgress(remainingMinutes = 42, elapsedMinutes = 18, durationMinutes = 60), progress)
        assertEquals(0.3f, progress?.fraction ?: -1f, 0.0001f)
        assertEquals(seconds(30), untilNextChange)
    }

    /**
     * 남은 시간이 분 단위로 나누어떨어지면 그 분 그대로 보이고 다음 갱신이 1분 뒤인지 검증
     *
     * Given: 종료 시각 현재+42분 정각, 시작 시각 종료-60분
     * When: SleepRoutineProgress.of, millisUntilNextChange 호출
     * Then: 남은 42분, 경과 18분, 다음 갱신까지 1분
     */
    @Test
    fun test_02_exactMinuteBoundary() = runTest {
        /** Given **/
        val endTimeMillis = nowMillis + minutes(42)
        val startTimeMillis = endTimeMillis - minutes(60)

        /** When **/
        val progress = SleepRoutineProgress.of(startTimeMillis, endTimeMillis, nowMillis)
        val untilNextChange = SleepRoutineProgress.millisUntilNextChange(endTimeMillis, nowMillis)

        /** Then **/
        assertEquals(42, progress?.remainingMinutes)
        assertEquals(18, progress?.elapsedMinutes)
        assertEquals(minutes(1), untilNextChange)
    }

    /**
     * 종료 시각이 됐거나 지났으면 진행 상태가 없는지 검증
     *
     * Given: 종료 시각 현재, 종료 시각 현재-1분(둘 다 시작 시각 종료-60분)
     * When: SleepRoutineProgress.of 호출
     * Then: 둘 다 null
     */
    @Test
    fun test_03_passedEndTimeReturnsNull() = runTest {
        /** Given **/
        val endNowMillis = nowMillis
        val endPassedMillis = nowMillis - minutes(1)

        /** When **/
        val endNowProgress = SleepRoutineProgress.of(endNowMillis - minutes(60), endNowMillis, nowMillis)
        val endPassedProgress = SleepRoutineProgress.of(endPassedMillis - minutes(60), endPassedMillis, nowMillis)

        /** Then **/
        assertNull(endNowProgress)
        assertNull(endPassedProgress)
    }

    /**
     * 기기 시각이 시작 시각보다 앞서면 경과가 0으로 잘리는지 검증
     *
     * Given: 시작 시각 현재+1분, 종료 시각 시작+30분
     * When: SleepRoutineProgress.of 호출
     * Then: 남은 31분, 경과 0분, 길이 30분, 비율 0
     */
    @Test
    fun test_04_nowBeforeStartClampsElapsed() = runTest {
        /** Given **/
        val startTimeMillis = nowMillis + minutes(1)
        val endTimeMillis = startTimeMillis + minutes(30)

        /** When **/
        val progress = SleepRoutineProgress.of(startTimeMillis, endTimeMillis, nowMillis)

        /** Then **/
        assertEquals(SleepRoutineProgress(remainingMinutes = 31, elapsedMinutes = 0, durationMinutes = 30), progress)
        assertEquals(0f, progress?.fraction ?: -1f, 0f)
    }

    /**
     * 세션 길이가 1분 미만이면 진행 상태가 없는지 검증
     *
     * Given: 시작·종료 시각 모두 현재+10분
     * When: SleepRoutineProgress.of 호출
     * Then: null
     */
    @Test
    fun test_05_durationUnderOneMinuteReturnsNull() = runTest {
        /** Given **/
        val timeMillis = nowMillis + minutes(10)

        /** When **/
        val progress = SleepRoutineProgress.of(timeMillis, timeMillis, nowMillis)

        /** Then **/
        assertNull(progress)
    }

    /**
     * 남은 분 표시가 바뀌는 때마다 지금 시각을 내고 종료 시각에 끝나는지 검증
     *
     * Given: 테스트 가상 시간을 따라가는 현재 시각, 종료 시각 현재+2분 30초
     * When: SleepRoutineProgress.minuteTicks를 끝까지 수집
     * Then: 현재, +30초, +1분 30초, +2분 30초(종료 시각) 네 번
     */
    @Test
    fun test_06_minuteTicksEmitsAtEachChangeUntilEnd() = runTest {
        /** Given **/
        val endTimeMillis = nowMillis + minutes(2) + seconds(30)
        val clock = { nowMillis + testScheduler.currentTime }

        /** When **/
        val ticks = SleepRoutineProgress.minuteTicks(endTimeMillis, clock).toList()

        /** Then **/
        assertEquals(
            listOf(nowMillis, nowMillis + seconds(30), nowMillis + seconds(90), endTimeMillis),
            ticks,
        )
    }
}
