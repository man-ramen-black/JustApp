package com.black.core.system

import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [AppUsageTimeCalculator]의 기간 자르기, 짧은 이탈 합치기, 보이는 구간 포함 검증(home은 런처 패키지 역할) */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppUsageTimeCalculatorTest : BaseTest() {

    private fun resumed(packageName: String, time: Long) =
        RawUsageEvent(RawUsageEventKind.RESUMED, packageName, time)

    private fun paused(packageName: String, time: Long) =
        RawUsageEvent(RawUsageEventKind.PAUSED, packageName, time)

    private fun stopped(packageName: String, time: Long) =
        RawUsageEvent(RawUsageEventKind.STOPPED, packageName, time)

    private fun screen(kind: RawUsageEventKind, time: Long) = RawUsageEvent(kind, null, time)

    /** a가 홈을 거쳐 1000~2000, 5000~6000 사용되는 이벤트 */
    private fun gapEvents() = listOf(
        resumed("a", 1000), paused("a", 2000), resumed("home", 2000), paused("home", 5000),
        resumed("a", 5000), paused("a", 6000), resumed("home", 6000),
    )

    /** a와 b를 번갈아 1000~3000 a, 3000~6000 b, 6000~8000 a, 8000~9000 b로 쓰는 이벤트 */
    private fun alternatingEvents() = listOf(
        resumed("a", 1000), paused("a", 3000), resumed("b", 3000), paused("b", 6000),
        resumed("a", 6000), paused("a", 8000), resumed("b", 8000), paused("b", 9000), resumed("home", 9000),
    )

    /** [AppUsageTimeCalculator.usageSessions] 결과를 앱별 구간 길이 합으로 변환(합계 검증용) */
    private fun sumUsageMillis(
        events: List<RawUsageEvent>,
        begin: Long,
        end: Long,
        packageNames: Collection<String>,
        mergeGapMillis: Long,
        includeVisible: Boolean = false,
    ): Map<String, Long> =
        AppUsageTimeCalculator.usageSessions(events, begin, end, packageNames, mergeGapMillis, includeVisible)
            .mapValues { (_, sessions) -> sessions.sumOf { it.end - it.start } }

    /**
     * 요청한 앱만 합산하는지 검증
     *
     * Given: a, b, a 순서로 사용
     * When: [a] 합산
     * Then: a 2000만 반환
     */
    @Test
    fun test_01_sumsOnlyRequestedPackage() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 2000), resumed("b", 2000), paused("b", 5000),
            resumed("a", 5000), paused("a", 6000), resumed("home", 6000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), result)
    }

    /**
     * 기간 시작 앞부분을 잘라내는지 검증
     *
     * Given: a 1000~5000
     * When: begin 3000
     * Then: a 2000
     */
    @Test
    fun test_02_clipsAtBegin() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 5000), resumed("home", 5000))

        /** When **/
        val result = sumUsageMillis(events, 3000, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), result)
    }

    /**
     * 열린 구간을 pausedAt 또는 end에 닫는지 검증
     *
     * Given: a가 pausedAt 3000으로 열림, a가 pausedAt 없이 열림
     * When: end 10000, end 4000
     * Then: 2000, 3000
     */
    @Test
    fun test_03_closesOpenSessionAtPausedAtOrEnd() = runTest {
        /** Given / When **/
        val withPause = sumUsageMillis(
            listOf(resumed("a", 1000), paused("a", 3000)), 0, 10_000, listOf("a"), 0,
        )
        val withoutPause = sumUsageMillis(listOf(resumed("a", 1000)), 0, 4000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), withPause)
        assertEquals(mapOf("a" to 3000L), withoutPause)
    }

    /**
     * 이벤트 없는 앱이 0으로 들어가는지 검증
     *
     * Given: c 이벤트 없음
     * When: [a, c] 합산
     * Then: c 0
     */
    @Test
    fun test_04_unusedPackageIsZero() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 2000), resumed("home", 2000))

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a", "c"), 0)

        /** Then **/
        assertEquals(mapOf("a" to 1000L, "c" to 0L), result)
    }

    /**
     * 선택하지 않은 앱으로 간 간격 이하의 이탈을 간격까지 포함해 합치는지 검증
     *
     * Given: a 1000~2000, 요청하지 않은 홈 3000ms, a 5000~6000
     * When: gap 10000
     * Then: 1000~6000 합쳐 5000
     */
    @Test
    fun test_05_mergesShortGapIncludingGap() = runTest {
        /** Given / When **/
        val result = sumUsageMillis(gapEvents(), 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 5000L), result)
    }

    /**
     * 간격보다 긴 이탈은 합치지 않는지 검증
     *
     * Given: test_05 이벤트
     * When: gap 2000
     * Then: 2000
     */
    @Test
    fun test_06_gapOverThresholdNotMerged() = runTest {
        /** Given / When **/
        val result = sumUsageMillis(gapEvents(), 0, 10_000, listOf("a"), 2000)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), result)
    }

    /**
     * 사이에 화면 꺼짐이 있으면 합치지 않는지 검증
     *
     * Given: a 1000~2000, SCREEN_OFF 2500, a 4000~5000
     * When: gap 10000
     * Then: 2000
     */
    @Test
    fun test_07_screenOffInGapNotMerged() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 2000),
            screen(RawUsageEventKind.SCREEN_OFF, 2500), screen(RawUsageEventKind.SCREEN_ON, 3000),
            resumed("a", 4000), paused("a", 5000), resumed("home", 5000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), result)
    }

    /**
     * 간격 0이면 합치지 않는지 검증
     *
     * Given: test_05 이벤트
     * When: gap 0
     * Then: 2000
     */
    @Test
    fun test_08_zeroGapDoesNotMerge() = runTest {
        /** Given / When **/
        val result = sumUsageMillis(gapEvents(), 0, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), result)
    }

    /**
     * 합친 구간을 기간 시작에서 자르는지 검증
     *
     * Given: a 1000~2000, 홈 2000~3000, a 3000~4000
     * When: begin 2500, gap 10000
     * Then: 합친 1000~4000 중 2500 이후 1500
     */
    @Test
    fun test_09_mergedIntervalClippedAtBegin() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 2000), resumed("home", 2000),
            resumed("a", 3000), paused("a", 4000), resumed("home", 4000),
        )

        /** When **/
        val result = sumUsageMillis(events, 2500, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 1500L), result)
    }

    /**
     * 화면 꺼짐이 일시 정지보다 먼저 기록돼도 합치지 않는지 검증
     *
     * Given: a 1000~2000(화면 꺼짐 2000, 일시 정지 2050), 화면 켜짐 3000, a 4000~5000
     * When: gap 10000
     * Then: 구간이 화면 꺼짐 시각 2000에 닫혀 합치지 않으므로 a 2000
     */
    @Test
    fun test_10_screenOffBeforePauseNotMerged() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), screen(RawUsageEventKind.SCREEN_OFF, 2000), paused("a", 2050),
            screen(RawUsageEventKind.SCREEN_ON, 3000), resumed("a", 4000), paused("a", 5000),
            resumed("home", 5000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 2000L), result)
    }

    /**
     * 간격이 합침 기준과 정확히 같으면 합치는지 검증
     *
     * Given: a 1000~2000, 홈 2000~12000, a 12000~13000
     * When: gap 10000
     * Then: 이탈 시간을 포함해 합쳐 a 12000
     */
    @Test
    fun test_11_gapEqualToThresholdMerged() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 2000), resumed("home", 2000),
            resumed("a", 12_000), paused("a", 13_000), resumed("home", 13_000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 20_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 12_000L), result)
    }

    /**
     * 작은 창으로 보이던 시간을 보이는 구간 포함일 때만 세는지 검증
     *
     * Given: a 재개 1000, a 일시 정지 2000, 홈 재개 2000, a 정지 9000
     * When: includeVisible true, false로 각각 합산
     * Then: true면 a 8000, false면 a 1000
     */
    @Test
    fun test_12_includesPipTime() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 2000), resumed("home", 2000), stopped("a", 9000))

        /** When **/
        val withVisible = sumUsageMillis(events, 0, 10_000, listOf("a"), 0, includeVisible = true)
        val foregroundOnly = sumUsageMillis(events, 0, 10_000, listOf("a"), 0, includeVisible = false)

        /** Then **/
        assertEquals(mapOf("a" to 8000L), withVisible)
        assertEquals(mapOf("a" to 1000L), foregroundOnly)
    }

    /**
     * 같은 클래스 화면을 하나 더 열어 생긴 보이는 구간의 틈을 포그라운드 구간이 덮는지 검증
     *
     * Given: a 재개 1000, 일시 정지 2000, 같은 클래스 재개 2000, 앞 화면 정지 2500, 일시 정지 4000, 홈 재개 4000, 정지 4500
     * When: includeVisible true로 합산
     * Then: 포그라운드 1000~4000과 보이는 구간 1000~2500, 4000~4500의 합집합 1000~4500으로 a 3500
     */
    @Test
    fun test_13_sameClassTwoInstancesCoveredByForeground() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 2000), resumed("a", 2000), stopped("a", 2500),
            paused("a", 4000), resumed("home", 4000), stopped("a", 4500),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 0, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to 3500L), result)
    }

    /**
     * 포그라운드 구간과 보이는 구간이 겹친 시간을 두 번 세지 않는지 검증
     *
     * Given: a 재개 1000, a 일시 정지 3000, 홈 재개 3000, a 정지 3500
     * When: includeVisible true로 합산
     * Then: 포그라운드 1000~3000과 보이는 구간 1000~3500의 합집합으로 a 2500
     */
    @Test
    fun test_14_overlapNotDoubleCounted() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 3000), resumed("home", 3000), stopped("a", 3500))

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 0, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to 2500L), result)
    }

    /**
     * 합집합으로 합친 뒤 짧은 이탈 합치기를 적용하는지 검증
     *
     * Given: a 1000~2000(정지 2000), 5초 뒤 a 7000~8000(정지 8000)
     * When: includeVisible true, gap 10000으로 합산
     * Then: 이탈 시간을 포함해 1000~8000으로 합쳐 a 7000
     */
    @Test
    fun test_15_mergeGapAppliesAfterUnion() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 2000), resumed("home", 2000), stopped("a", 2000),
            paused("home", 7000), resumed("a", 7000), paused("a", 8000), resumed("home", 8000), stopped("a", 8000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to 7000L), result)
    }

    /**
     * 구간을 시작 오름차순으로 돌려주고 기간 시작에서 잘린 구간을 표시하는지 검증
     *
     * Given: a 1000~5000, 홈 5000~7000, a 7000~9000
     * When: begin 3000, end 10000, gap 0으로 구간 계산
     * Then: [3000~5000(잘림), 7000~9000]
     */
    @Test
    fun test_16_sessionsSortedAndClippedAtBegin() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 5000), resumed("home", 5000),
            paused("home", 7000), resumed("a", 7000), paused("a", 9000), resumed("home", 9000),
        )

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 3000, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(
            mapOf("a" to listOf(AppUsageSession(3000, 5000, startsBeforePeriod = true), AppUsageSession(7000, 9000))),
            result,
        )
    }

    /**
     * 조회 끝까지 열려 있던 구간을 진행 중으로 표시하는지 검증
     *
     * Given: a 재개 1000 뒤 일시 정지 없음
     * When: end 4000으로 구간 계산
     * Then: [1000~4000(진행 중)]
     */
    @Test
    fun test_17_openSessionIsInProgress() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 0, 4000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(1000, 4000, inProgress = true))), result)
    }

    /**
     * 1초 미만 구간을 빼는지 검증
     *
     * Given: a 1000~1999(999ms), a 3000~4000(1000ms)
     * When: gap 0으로 구간 계산
     * Then: [3000~4000]만 남음
     */
    @Test
    fun test_18_dropsSessionsUnderOneSecond() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), paused("a", 1999), resumed("home", 1999),
            paused("home", 3000), resumed("a", 3000), paused("a", 4000), resumed("home", 4000),
        )

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 0, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(3000, 4000))), result)
    }

    /**
     * 짧은 이탈로 이어 붙인 구간을 한 건으로 돌려주는지 검증
     *
     * Given: a 1000~2000, 홈 3000ms, a 5000~6000
     * When: gap 10000으로 구간 계산
     * Then: [1000~6000] 한 건
     */
    @Test
    fun test_19_mergedGapIsOneSession() = runTest {
        /** Given / When **/
        val result = AppUsageTimeCalculator.usageSessions(gapEvents(), 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(1000, 6000))), result)
    }

    /**
     * 쓰지 않은 앱이 빈 목록으로 들어가는지 검증
     *
     * Given: c 이벤트 없음
     * When: [a, c] 구간 계산
     * Then: c 빈 목록
     */
    @Test
    fun test_20_unusedPackageIsEmptyList() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 2000), resumed("home", 2000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 0, 10_000, listOf("a", "c"), 0)

        /** Then **/
        assertEquals(emptyList<AppUsageSession>(), result["c"])
    }

    /**
     * pausedAt에 닫힌 구간이 기간 끝 전이면 진행 중이 아닌지 검증
     *
     * Given: a 재개 1000, 일시 정지 3000, 다른 앱 없음
     * When: end 10000으로 구간 계산
     * Then: [1000~3000] 기본 표시(진행 중 아님)
     */
    @Test
    fun test_21_closedAtPausedAtIsNotInProgress() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 3000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 0, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(1000, 3000))), result)
    }

    /**
     * 기간 시작 시각에 시작한 구간은 기간 앞에서 시작한 구간으로 표시하지 않는지 검증
     *
     * Given: a 3000~5000
     * When: begin 3000으로 구간 계산
     * Then: [3000~5000] startsBeforePeriod false
     */
    @Test
    fun test_22_startAtBeginIsNotBeforePeriod() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 3000), paused("a", 5000), resumed("home", 5000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 3000, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(3000, 5000))), result)
    }

    /**
     * 기간 앞에서 시작해 끝까지 열린 구간에 두 표시가 모두 켜지는지 검증
     *
     * Given: a 재개 1000 뒤 일시 정지 없음
     * When: begin 3000, end 10000으로 구간 계산
     * Then: [3000~10000] startsBeforePeriod·inProgress 모두 true
     */
    @Test
    fun test_23_beforePeriodAndInProgressBothFlagged() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 3000, 10_000, listOf("a"), 0)

        /** Then **/
        assertEquals(
            mapOf("a" to listOf(AppUsageSession(3000, 10_000, startsBeforePeriod = true, inProgress = true))),
            result,
        )
    }

    /**
     * 화면 꺼짐 뒤에 온 일시 정지가 화면이 꺼진 시간을 보이는 구간으로 세지 않는지 검증
     *
     * Given: a 1000~2000(화면 꺼짐 2000, 일시 정지 2050), 화면 켜짐 3000, a 4000~5000(정지 5500)
     * When: includeVisible true, gap 10000으로 합산
     * Then: 화면이 꺼진 2000~3000을 빼고 a 1000~2000, 4000~5500으로 2500
     */
    @Test
    fun test_24_pausedAfterScreenOffNotCounted() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), screen(RawUsageEventKind.SCREEN_OFF, 2000), paused("a", 2050),
            screen(RawUsageEventKind.SCREEN_ON, 3000), resumed("a", 4000), paused("a", 5000),
            resumed("home", 5000), stopped("a", 5500),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to 2500L), result)
    }

    /**
     * 화면 꺼짐 뒤 일시 정지와 정지가 모두 와도 화면이 꺼진 시간을 합치지 않는지 검증
     *
     * Given: a 1000~2000(화면 꺼짐 2000, 일시 정지 2050, 정지 2100), 화면 켜짐 3000, a 4000~5000(정지 5500)
     * When: includeVisible true, gap 10000으로 합산
     * Then: a 1000~2000, 4000~5500으로 2500
     */
    @Test
    fun test_25_pausedAndStoppedAfterScreenOffNotMerged() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), screen(RawUsageEventKind.SCREEN_OFF, 2000), paused("a", 2050), stopped("a", 2100),
            screen(RawUsageEventKind.SCREEN_ON, 3000), resumed("a", 4000), paused("a", 5000),
            resumed("home", 5000), stopped("a", 5500),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to 2500L), result)
    }

    /**
     * 화면이 꺼진 동안 끝난 구간을 화면을 켠 뒤 구간과 합치지 않는지 검증
     *
     * Given: 화면 꺼짐 2000, 꺼진 동안 a 2100~2200(잠금 화면 위 재개), 화면 켜짐 3000, a 4000~5000
     * When: gap 10000으로 합산
     * Then: 틈 2200~4000이 화면이 꺼진 2000~3000과 겹쳐 합치지 않으므로 a 100 + 1000 중 1초 미만을 뺀 1000
     */
    @Test
    fun test_26_intervalEndedWhileScreenOffNotMerged() = runTest {
        /** Given **/
        val events = listOf(
            screen(RawUsageEventKind.SCREEN_OFF, 2000), resumed("a", 2100), paused("a", 2200),
            resumed("home", 2200), screen(RawUsageEventKind.SCREEN_ON, 3000),
            resumed("a", 4000), paused("a", 5000), resumed("home", 5000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 1000L), result)
    }

    /**
     * 조회 직전에 떠나 정지가 아직 없는 앱을 진행 중으로 표시하지 않는지 검증
     *
     * Given: a 재개 1000, a 일시 정지 3000, 이 앱 재개 3000, a 정지 없음
     * When: includeVisible true, end 3500으로 구간 계산
     * Then: [1000~3000] 진행 중 아님
     */
    @Test
    fun test_27_justLeftAppIsNotInProgress() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 3000), resumed("self", 3000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 0, 3500, listOf("a"), 10_000, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(1000, 3000))), result)
    }

    /**
     * 작은 창으로 계속 보이는 앱은 조회 시각까지 진행 중으로 표시하는지 검증
     *
     * Given: a 재개 1000, a 일시 정지 2000, 홈 재개 2000, a 정지 없음
     * When: includeVisible true, end 10000으로 구간 계산
     * Then: [1000~10000(진행 중)]
     */
    @Test
    fun test_28_pipAppIsInProgress() = runTest {
        /** Given **/
        val events = listOf(resumed("a", 1000), paused("a", 2000), resumed("home", 2000))

        /** When **/
        val result = AppUsageTimeCalculator.usageSessions(events, 0, 10_000, listOf("a"), 10_000, includeVisible = true)

        /** Then **/
        assertEquals(mapOf("a" to listOf(AppUsageSession(1000, 10_000, inProgress = true))), result)
    }

    /**
     * 요청한 두 앱을 번갈아 쓰면 서로의 사용 시간을 이탈로 합치지 않는지 검증
     *
     * Given: a 1000~3000, b 3000~6000, a 6000~8000, b 8000~9000
     * When: [a, b], gap 10000으로 합산
     * Then: 합치지 않아 a 4000, b 4000
     */
    @Test
    fun test_29_alternatingRequestedAppsNotMerged() = runTest {
        /** Given / When **/
        val result = sumUsageMillis(alternatingEvents(), 0, 10_000, listOf("a", "b"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 4000L, "b" to 4000L), result)
    }

    /**
     * 번갈아 쓴 다른 앱을 요청하지 않으면 그 앱에 있던 시간을 이탈로 합치는지 검증
     *
     * Given: test_29 이벤트
     * When: [a], gap 10000으로 합산
     * Then: 1000~8000으로 합쳐 a 7000
     */
    @Test
    fun test_30_alternatingUnrequestedAppMerged() = runTest {
        /** Given / When **/
        val result = sumUsageMillis(alternatingEvents(), 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 7000L), result)
    }

    /**
     * 종료 이벤트 없이 기기 시작만 있어도 재부팅을 건너 구간을 합치지 않는지 검증
     *
     * Given: a 1000~2000(정지 없이 재개 상태), 기기 시작 5000, 잠금 해제 6000, a 7000~8000
     * When: gap 10000으로 합산
     * Then: a는 기기 시작 시각 5000에 닫힌 1000~5000과 7000~8000으로 합치지 않아 5000
     */
    @Test
    fun test_31_deviceStartupBlocksMergeAcrossReboot() = runTest {
        /** Given **/
        val events = listOf(
            resumed("a", 1000), screen(RawUsageEventKind.DEVICE_STARTUP, 5000), screen(RawUsageEventKind.UNLOCK, 6000),
            resumed("a", 7000), paused("a", 8000), resumed("home", 8000),
        )

        /** When **/
        val result = sumUsageMillis(events, 0, 10_000, listOf("a"), 10_000)

        /** Then **/
        assertEquals(mapOf("a" to 5000L), result)
    }
}
