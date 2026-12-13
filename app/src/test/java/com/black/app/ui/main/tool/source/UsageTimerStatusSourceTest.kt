package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.R
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.system.AppUsageSession
import com.black.core.system.AppUsageTimeRepository
import com.black.core.system.RecentAppUsage
import com.black.core.util.AppPermission
import com.black.feature.usagetimer.data.UsageTimerRepository
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import kotlin.time.Duration.Companion.hours

/** [UsageTimerStatusSource]의 대상 앱·일시정지·최근 사용 시간·권한별 상태와 refresh 사이 상태 반영 시점 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageTimerStatusSourceTest : BaseTest() {

    @MockK
    lateinit var repository: UsageTimerRepository

    @MockK
    lateinit var appUsageTimeRepository: AppUsageTimeRepository

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val nowMillis = todayAt(12, 0)

    private val targetApps = listOf("com.a", "com.b", "com.c")

    private val targetAppsText = ToolText(R.string.main_status_target_apps, listOf(3))

    private fun TestScope.createSource() =
        UsageTimerStatusSource(context, repository, appUsageTimeRepository, UnconfinedTestDispatcher(testScheduler))

    /** 대상 앱 3개, 일시정지 중 아님, 모든 권한 허용 */
    private fun givenTargetAppsWithoutPause() {
        coEvery { repository.getSelectedApps() } returns targetApps
        coEvery { repository.getActivePauseEndTime() } returns null
        mockAllPermissionsGranted()
    }

    /** 대상 앱 3개, 12:30에 끝나는 일시정지, 모든 권한 허용 */
    private fun givenTargetAppsPausedUntilHalfPast() {
        givenTargetAppsWithoutPause()
        coEvery { repository.getActivePauseEndTime() } returns todayAt(12, 30)
    }

    /**
     * 대상 앱이 없으면 꺼짐인지 검증
     *
     * Given: 대상 앱 0개
     * When: 상태 수집
     * Then: OFF, "대상 앱 없음" 하나만 내고 일시정지와 사용 구간은 조회 안 함
     */
    @Test
    fun test_01_noTargetAppsIsOff() = runTest {
        /** Given **/
        coEvery { repository.getSelectedApps() } returns emptyList()
        mockAllPermissionsGranted()

        /** When **/
        val statuses = createSource().status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(
            listOf(ToolStatus(ToolKey.USAGE_TIMER, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_target_apps)))),
            statuses,
        )
        coVerify(exactly = 0) {
            repository.getActivePauseEndTime()
            appUsageTimeRepository.getRecentUsageSessions(any(), any(), any())
        }
    }

    /**
     * 일시정지 중이면 끝나는 시각만 보이는지 검증
     *
     * Given: 대상 앱 3개, 12:30에 끝나는 일시정지
     * When: 상태 수집
     * Then: ON, "일시정지 · 12:30까지" 하나만 내고 사용 구간 조회 안 함
     */
    @Test
    fun test_02_pausedShowsEndTime() = runTest {
        /** Given **/
        givenTargetAppsPausedUntilHalfPast()

        /** When **/
        val statuses = createSource().status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(
            listOf(
                ToolStatus(
                    ToolKey.USAGE_TIMER,
                    ToolState.ON,
                    summary = listOf(ToolText(R.string.main_status_paused_until, listOf(ToolClockTime(todayAt(12, 30))))),
                ),
            ),
            statuses,
        )
        coVerify(exactly = 0) { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) }
    }

    /**
     * 대상 앱 수와 최근 24시간 사용 시간 합계가 보이는지 검증
     *
     * Given: 대상 앱 3개, 권한 모두 허용, 두 앱의 사용 구간 합 102분
     * When: 상태 수집
     * Then: ["대상 앱 3개"]를 먼저 내고 ["대상 앱 3개", "최근 24시간 1시간 42분"]을 이어서 냄, 화면과 같은 기간·간격으로 조회
     */
    @Test
    fun test_03_onShowsTargetAppsAndRecentUsage() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        val start = todayAt(9, 0)
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns RecentAppUsage(
            queriedAtMillis = nowMillis,
            sessions = mapOf(
                "com.a" to listOf(AppUsageSession(start, start + 60 * 60_000L)),
                "com.b" to listOf(AppUsageSession(start + 90 * 60_000L, start + 132 * 60_000L)),
            ),
        )

        /** When **/
        val statuses = createSource().status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(
            listOf(
                ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON, summary = listOf(targetAppsText)),
                ToolStatus(
                    ToolKey.USAGE_TIMER,
                    ToolState.ON,
                    summary = listOf(targetAppsText, ToolText(R.string.main_status_recent_usage, listOf(24L, "1시간 42분"))),
                ),
            ),
            statuses,
        )
        coVerify { appUsageTimeRepository.getRecentUsageSessions(targetApps, 24.hours, 10_000L) }
    }

    /**
     * 사용 정보 접근이 없으면 사용 시간을 빼는지 검증
     *
     * Given: 대상 앱 3개, 사용 구간 조회 결과 null(사용 정보 접근 없음)
     * When: 상태 수집
     * Then: ON, ["대상 앱 3개"] 하나만 냄
     */
    @Test
    fun test_04_usageAccessMissingOmitsUsage() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns null

        /** When **/
        val statuses = createSource().status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(listOf(ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON, summary = listOf(targetAppsText))), statuses)
    }

    /**
     * 대상 앱이 있는데 접근성 서비스가 없으면 확인 필요인지 검증
     *
     * Given: 대상 앱 3개, 접근성 서비스만 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "접근성 서비스 허용 필요", Allow(ACCESSIBILITY)
     */
    @Test
    fun test_05_accessibilityMissingNeedsAction() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns null
        mockPermissionDenied(AppPermission.ACCESSIBILITY)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.ACCESSIBILITY), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.ACCESSIBILITY), status.trailing)
        assertEquals(listOf(targetAppsText), status.summary)
    }

    /**
     * 대상 앱이 있는데 다른 앱 위에 표시가 없으면 확인 필요인지 검증
     *
     * Given: 대상 앱 3개, 다른 앱 위에 표시만 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, Allow(OVERLAY)
     */
    @Test
    fun test_06_overlayMissingNeedsAction() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns null
        mockPermissionDenied(AppPermission.OVERLAY)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(ToolTrailing.Allow(AppPermission.OVERLAY), status.trailing)
    }

    /**
     * refresh가 올 때마다 대상 앱을 다시 읽는지 검증
     *
     * Given: 첫 조회 대상 앱 0개, 두 번째 조회 3개
     * When: refresh 두 번
     * Then: OFF 다음 ON, 대상 앱 2번 조회
     */
    @Test
    fun test_07_refreshRereadsValues() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        coEvery { repository.getSelectedApps() } returnsMany listOf(emptyList(), targetApps)
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns null

        /** When **/
        val statuses = createSource().status(flowOf(Unit, Unit)).toList()

        /** Then **/
        assertEquals(listOf(ToolState.OFF, ToolState.ON), statuses.map { it.state })
        coVerify(exactly = 2) { repository.getSelectedApps() }
    }

    /**
     * 사용 구간 조회에서 예외가 나도 사용 시간만 빼고 다음 refresh 상태가 이어 나오는지 검증
     *
     * Given: 대상 앱 3개, 사용 구간 조회가 SecurityException
     * When: refresh 두 번
     * Then: refresh마다 ON, ["대상 앱 3개"] 하나씩
     */
    @Test
    fun test_08_recentUsageFailureKeepsFlow() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } throws SecurityException()

        /** When **/
        val statuses = createSource().status(flowOf(Unit, Unit)).toList()

        /** Then **/
        val expected = ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON, summary = listOf(targetAppsText))
        assertEquals(listOf(expected, expected), statuses)
    }

    /**
     * 일시정지 중에도 다른 앱 위에 표시가 없으면 끝나는 시각을 둔 채 확인 필요인지 검증
     *
     * Given: 대상 앱 3개, 12:30에 끝나는 일시정지, 다른 앱 위에 표시만 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, ["일시정지 · 12:30까지"], Allow(OVERLAY)
     */
    @Test
    fun test_09_pausedWithMissingPermissionNeedsAction() = runTest {
        /** Given **/
        givenTargetAppsPausedUntilHalfPast()
        mockPermissionDenied(AppPermission.OVERLAY)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(listOf(ToolText(R.string.main_status_paused_until, listOf(ToolClockTime(todayAt(12, 30))))), status.summary)
        assertEquals(ToolTrailing.Allow(AppPermission.OVERLAY), status.trailing)
    }

    /**
     * 사용 시간 없는 상태를 첫 refresh에서만 먼저 내는지 검증
     *
     * Given: 대상 앱 3개, 권한 모두 허용, 한 앱의 사용 구간 90분
     * When: refresh 두 번
     * Then: ["대상 앱 3개"], ["대상 앱 3개", "최근 24시간 1시간 30분"], ["대상 앱 3개", "최근 24시간 1시간 30분"] 순(두 번째 refresh는 사용 시간 없는 상태를 내지 않음)
     */
    @Test
    fun test_10_targetAppsOnlyStatusOnFirstRefresh() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        val start = todayAt(9, 0)
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns RecentAppUsage(
            queriedAtMillis = nowMillis,
            sessions = mapOf("com.a" to listOf(AppUsageSession(start, start + 90 * 60_000L))),
        )

        /** When **/
        val statuses = createSource().status(flowOf(Unit, Unit)).toList()

        /** Then **/
        val withUsage = listOf(targetAppsText, ToolText(R.string.main_status_recent_usage, listOf(24L, "1시간 30분")))
        assertEquals(listOf(listOf(targetAppsText), withUsage, withUsage), statuses.map { it.summary })
    }

    /**
     * 일시정지 여부를 저장소의 일시정지 중 종료 시각 한 번 읽기로만 판정하는지 검증
     *
     * Given: 대상 앱 3개, 일시정지 중 종료 시각 없음(null), 사용 구간 조회 결과 null
     * When: 상태 수집
     * Then: ON, ["대상 앱 3개"] 하나만 내고 일시정지 문구 없음, 일시정지 중 종료 시각만 한 번 읽음
     */
    @Test
    fun test_11_pauseJudgedByActivePauseEndTimeOnce() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns null

        /** When **/
        val statuses = createSource().status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(listOf(ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON, summary = listOf(targetAppsText))), statuses)
        coVerify(exactly = 1) { repository.getActivePauseEndTime() }
        coVerify(exactly = 0) {
            repository.getPauseEndTime()
            repository.isPaused()
        }
    }

    /**
     * 권한이 바뀐 refresh는 사용 시간 조회를 기다리지 않고 직전 사용 시간 글을 붙인 상태를 바로 내는지 검증
     *
     * Given: 대상 앱 3개, 첫 refresh에는 접근성 서비스 없음, 두 번째 refresh에는 허용, 사용 구간 90분(두 번째 조회는 완료 전까지 대기)
     * When: refresh 두 번, 두 번째 사용 구간 조회가 끝나기 전과 끝난 뒤의 상태 확인
     * Then: 조회가 끝나기 전에 ON, ["대상 앱 3개", "최근 24시간 1시간 30분"]이 나오고, 조회가 끝나면 110분으로 바뀐 상태가 이어 나옴
     */
    @Test
    fun test_12_permissionChangeEmitsBeforeUsageQuery() = runTest {
        /** Given **/
        givenTargetAppsWithoutPause()
        every { AppPermission.ACCESSIBILITY.isGranted(any()) } returnsMany listOf(false, true)
        val start = todayAt(9, 0)
        val secondQuery = CompletableDeferred<RecentAppUsage?>()
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns RecentAppUsage(
            queriedAtMillis = nowMillis,
            sessions = mapOf("com.a" to listOf(AppUsageSession(start, start + 90 * 60_000L))),
        ) coAndThen { secondQuery.await() }
        val refresh = MutableSharedFlow<Unit>()
        val statuses = mutableListOf<ToolStatus>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            createSource().status(refresh).toList(statuses)
        }

        /** When **/
        refresh.emit(Unit)
        refresh.emit(Unit)
        val beforeQueryDone = statuses.toList()
        secondQuery.complete(
            RecentAppUsage(
                queriedAtMillis = nowMillis,
                sessions = mapOf("com.a" to listOf(AppUsageSession(start, start + 110 * 60_000L))),
            ),
        )

        /** Then **/
        val usage90 = ToolText(R.string.main_status_recent_usage, listOf(24L, "1시간 30분"))
        val usage110 = ToolText(R.string.main_status_recent_usage, listOf(24L, "1시간 50분"))
        assertEquals(
            listOf(
                permissionRequiredStatus(ToolKey.USAGE_TIMER, AppPermission.ACCESSIBILITY, listOf(targetAppsText)),
                permissionRequiredStatus(ToolKey.USAGE_TIMER, AppPermission.ACCESSIBILITY, listOf(targetAppsText, usage90)),
                ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON, summary = listOf(targetAppsText, usage90)),
            ),
            beforeQueryDone,
        )
        assertEquals(ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON, summary = listOf(targetAppsText, usage110)), statuses.last())
        assertEquals(4, statuses.size)
    }
}
