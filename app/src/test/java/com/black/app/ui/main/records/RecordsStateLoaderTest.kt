package com.black.app.ui.main.records

import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.clockText
import com.black.core.data.featureusage.FeatureUsageCount
import com.black.core.data.featureusage.FeatureUsageKind
import com.black.core.data.featureusage.FeatureUsageRepository
import com.black.core.system.AppUsageSession
import com.black.core.system.AppUsageTimeRepository
import com.black.core.system.RecentAppUsage
import com.black.core.util.InstalledAppResolver
import com.black.core.util.UsageAccessStatus
import com.black.feature.todo.data.TodoSettingsRepository
import com.black.feature.todo.model.TodoConnection
import com.black.feature.todo.model.TodoSyncState
import com.black.feature.todo.model.TodoSyncStatus
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.LastSendResult
import com.black.feature.usagelog.model.ScreenOffRecord
import com.black.feature.usagelog.model.ScreenOnRecord
import com.black.feature.usagelog.model.StoredUsageLogRecord
import com.black.feature.usagelog.model.UnlockRecord
import com.black.feature.usagelog.ui.UsageLogRecordItem
import com.black.feature.usagelog.ui.UsageLogRecordItemMapper
import com.black.feature.usagetimer.data.UsageTimerRepository
import com.black.feature.usagetimer.overlay.UsageTimerGlobal
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.time.LocalDate
import java.time.ZoneId

/** [RecordsStateLoader]의 앱 사용 시간 합계, 동기화 결과 행, 최근 기기 기록 날짜 묶음, 자주 연 도구, 섹션별 실패 처리와 재조회 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RecordsStateLoaderTest : BaseTest() {

    @MockK
    lateinit var usageTimerRepository: UsageTimerRepository

    @MockK
    lateinit var appUsageTimeRepository: AppUsageTimeRepository

    @MockK
    lateinit var usageAccessStatus: UsageAccessStatus

    @MockK
    lateinit var installedAppResolver: InstalledAppResolver

    @MockK
    lateinit var todoSettingsRepository: TodoSettingsRepository

    @MockK
    lateinit var usageLogSettingsRepository: UsageLogSettingsRepository

    @MockK
    lateinit var usageLogRepository: UsageLogRepository

    @MockK
    lateinit var featureUsageRepository: FeatureUsageRepository

    @Before
    fun setupDependencies() {
        coEvery { usageTimerRepository.getSelectedApps() } returns listOf(YOUTUBE, CHROME, KAKAO_TALK)
        every { usageAccessStatus.isUsageAccessGranted() } returns true
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns RecentAppUsage(NOON, emptyMap())
        every { installedAppResolver.resolveLabel(any()) } answers { APP_LABELS.getValue(firstArg()) }
        every { todoSettingsRepository.connection } returns flowOf(TodoConnection("", ""))
        every { todoSettingsRepository.lastSync } returns flowOf(null)
        every { usageLogSettingsRepository.lastSendResult } returns flowOf(null)
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(false)
        every { usageLogRepository.unsentCount() } returns flowOf(0)
        every { usageLogRepository.recentRecords(any()) } returns flowOf(emptyList())
        coEvery { featureUsageRepository.counts(any(), any()) } returns emptyList()
    }

    /**
     * 현재 시각을 [clock]으로 고정한 로더
     *
     * 앱 이름 조회와 기록 변환은 Unconfined 테스트 디스패처에서 바로 실행. [collectDuring]의 backgroundScope 구독에서
     * StandardTestDispatcher로 넘기면 advanceUntilIdle이 그 작업을 기다리지 않아 값이 나오지 않음.
     */
    private fun createLoader(clock: () -> Long = { NOON }) = RecordsStateLoader(
        usageTimerRepository,
        appUsageTimeRepository,
        usageAccessStatus,
        installedAppResolver,
        todoSettingsRepository,
        usageLogSettingsRepository,
        usageLogRepository,
        UsageLogRecordItemMapper(installedAppResolver),
        featureUsageRepository,
        UnconfinedTestDispatcher(testDispatcherRule.testDispatcher.scheduler),
        clock,
    )

    /** refresh 한 번으로 만든 첫 상태 */
    private suspend fun loadOnce(clock: () -> Long = { NOON }): RecordsUiState = createLoader(clock).state(flowOf(Unit)).first()

    /** 호출자(MainViewModel)가 넘기는 형태의 refresh 신호, 첫 신호를 담아 둠 */
    private fun refreshSignal() = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST).apply {
        tryEmit(Unit)
    }

    /** Todo가 노션에 연결된 상태로 응답 */
    private fun mockTodoConnected(lastSync: TodoSyncState?) {
        every { todoSettingsRepository.connection } returns flowOf(TodoConnection("token", "data-source"))
        every { todoSettingsRepository.lastSync } returns flowOf(lastSync)
    }

    /**
     * 사용 정보 접근이 없으면 대상 앱 수를 가진 권한 없음 섹션인지 검증
     *
     * Given: 대상 앱 3개, 사용 정보 접근 없음
     * When: 첫 상태 생성
     * Then: UsageSection.NoPermission(3), 사용 기록 조회 안 함
     */
    @Test
    fun test_01_usageNoPermission() = runTest {
        /** Given **/
        every { usageAccessStatus.isUsageAccessGranted() } returns false

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(UsageSection.NoPermission(targetAppCount = 3), state.usage)
        coVerify(exactly = 0) { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) }
    }

    /**
     * 대상 앱이 없으면 사용 정보 접근과 상관없이 대상 앱 없음 섹션인지 검증
     *
     * Given: 대상 앱 0개, 사용 정보 접근 없음
     * When: 첫 상태 생성
     * Then: UsageSection.NoTargetApps, 사용 기록 조회 안 함
     */
    @Test
    fun test_02_usageNoTargetApps() = runTest {
        /** Given **/
        coEvery { usageTimerRepository.getSelectedApps() } returns emptyList()
        every { usageAccessStatus.isUsageAccessGranted() } returns false

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(UsageSection.NoTargetApps, state.usage)
        coVerify(exactly = 0) { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) }
    }

    /**
     * 앱별 분이 사용 시간 내림차순이고 합계가 앱별 분의 합인지 검증
     *
     * Given: 대상 앱 Chrome, 카카오톡, YouTube 순, 사용 구간 YouTube 58분, Chrome 31분, 카카오톡 13분
     * When: 첫 상태 생성
     * Then: Loaded(102, [YouTube 58, Chrome 31, 카카오톡 13]), 대상 앱 3개, 사용 타이머 화면과 같은 기간과 이어 붙이기 간격으로 조회
     */
    @Test
    fun test_03_usageLoadedSortedByMinutes() = runTest {
        /** Given **/
        coEvery { usageTimerRepository.getSelectedApps() } returns listOf(CHROME, KAKAO_TALK, YOUTUBE)
        val start = NOON - 3 * HOUR_MILLIS
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns RecentAppUsage(
            queriedAtMillis = NOON,
            sessions = mapOf(
                YOUTUBE to listOf(AppUsageSession(start, start + 58 * MINUTE_MILLIS)),
                CHROME to listOf(
                    AppUsageSession(start, start + 20 * MINUTE_MILLIS),
                    AppUsageSession(start + HOUR_MILLIS, start + HOUR_MILLIS + 11 * MINUTE_MILLIS),
                ),
                KAKAO_TALK to listOf(AppUsageSession(start, start + 13 * MINUTE_MILLIS)),
            ),
        )

        /** When **/
        val state = loadOnce()

        /** Then **/
        val expected = UsageSection.Loaded(
            totalMinutes = 102,
            apps = listOf(
                AppUsageItem("YouTube", 58, hasSessions = true),
                AppUsageItem("Chrome", 31, hasSessions = true),
                AppUsageItem("카카오톡", 13, hasSessions = true),
            ),
        )
        assertEquals(expected, state.usage)
        assertEquals(3, (state.usage as UsageSection.Loaded).targetAppCount)
        coVerify {
            appUsageTimeRepository.getRecentUsageSessions(
                listOf(CHROME, KAKAO_TALK, YOUTUBE),
                UsageTimerGlobal.RECENT_USAGE_PERIOD,
                UsageTimerGlobal.SESSION_GRACE_MILLIS,
            )
        }
    }

    /**
     * 1분 미만 사용은 0분이어도 사용 구간이 있다고 표시하는지 검증
     *
     * Given: YouTube만 같은 분 안의 30초 구간, Chrome과 카카오톡은 구간 없음
     * When: 첫 상태 생성
     * Then: 합계 0분, YouTube hasSessions true, 나머지 false, Loaded.hasSessions true
     */
    @Test
    fun test_04_subMinuteUsageKeepsHasSessions() = runTest {
        /** Given **/
        val start = NOON - HOUR_MILLIS
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } returns RecentAppUsage(
            queriedAtMillis = NOON,
            sessions = mapOf(YOUTUBE to listOf(AppUsageSession(start, start + 30_000L))),
        )

        /** When **/
        val usage = loadOnce().usage as UsageSection.Loaded

        /** Then **/
        assertEquals(0, usage.totalMinutes)
        assertEquals(
            listOf(
                AppUsageItem("YouTube", 0, hasSessions = true),
                AppUsageItem("Chrome", 0, hasSessions = false),
                AppUsageItem("카카오톡", 0, hasSessions = false),
            ),
            usage.apps,
        )
        assertTrue(usage.hasSessions)
    }

    /**
     * Todo 동기화와 기기 사용 기록 전송 결과가 순서대로 행이 되는지 검증
     *
     * Given: Todo 연결 + 00:05 동기화 성공, 기기 사용 기록 어제 23:40 전송 성공 + 미전송 18건, 현재 00:08
     * When: 첫 상태 생성
     * Then: Todo(마지막 동기화 00:05, 3분 전, 성공), 기기 사용 기록(마지막 전송 23:40, 28분 전, 성공, 미전송 18건) 순
     */
    @Test
    fun test_05_syncItems() = runTest {
        /** Given **/
        mockTodoConnected(TodoSyncState(timeOf(TODAY, 0, 5), TodoSyncStatus.SUCCESS))
        every { usageLogSettingsRepository.lastSendResult } returns flowOf(LastSendResult(timeOf(YESTERDAY, 23, 40), true))
        every { usageLogRepository.unsentCount() } returns flowOf(18)

        /** When **/
        val state = loadOnce { timeOf(TODAY, 0, 8) }

        /** Then **/
        val expected = listOf(
            SyncItem(
                ToolKey.TODO,
                ToolText(R.string.main_records_todo_sync, listOf(clockText(timeOf(TODAY, 0, 5)))),
                ToolText(R.string.main_time_minutes_ago, listOf(3)),
                success = true,
            ),
            SyncItem(
                ToolKey.USAGE_LOG,
                ToolText(R.string.main_records_usage_log_send, listOf(clockText(timeOf(YESTERDAY, 23, 40)))),
                ToolText(R.string.main_time_minutes_ago, listOf(28)),
                success = true,
                detail = ToolText(R.string.main_records_unsent, listOf(18)),
            ),
        )
        assertEquals(expected, state.syncs)
    }

    /**
     * 실패한 동기화와 전송은 실패 행이고 미전송이 없으면 건수를 덧붙이지 않는지 검증
     *
     * Given: Todo 연결 + 00:05 네트워크 오류, 기기 사용 기록 어제 23:40 전송 실패 + 미전송 0건, 현재 00:08
     * When: 첫 상태 생성
     * Then: 두 행 모두 success false, 기기 사용 기록 detail null
     */
    @Test
    fun test_06_syncFailuresMarked() = runTest {
        /** Given **/
        mockTodoConnected(TodoSyncState(timeOf(TODAY, 0, 5), TodoSyncStatus.NETWORK_ERROR))
        every { usageLogSettingsRepository.lastSendResult } returns flowOf(LastSendResult(timeOf(YESTERDAY, 23, 40), false))

        /** When **/
        val state = loadOnce { timeOf(TODAY, 0, 8) }

        /** Then **/
        assertEquals(listOf(ToolKey.TODO, ToolKey.USAGE_LOG), state.syncs.map { it.tool })
        assertEquals(listOf(false, false), state.syncs.map { it.success })
        assertNull(state.syncs[1].detail)
    }

    /**
     * 1시간 이상 지난 결과는 시각이 두 번 보이지 않도록 상대 시각이 없는지 검증
     *
     * Given: Todo 연결 + 08:00 동기화 성공, 기기 사용 기록 08:00 전송 성공, 현재 12:00
     * When: 첫 상태 생성
     * Then: timeText는 마지막 동기화 08:00과 마지막 전송 08:00, relativeText는 둘 다 null
     */
    @Test
    fun test_07_relativeTextOmittedAfterOneHour() = runTest {
        /** Given **/
        mockTodoConnected(TodoSyncState(timeOf(TODAY, 8, 0), TodoSyncStatus.SUCCESS))
        every { usageLogSettingsRepository.lastSendResult } returns flowOf(LastSendResult(timeOf(TODAY, 8, 0), true))

        /** When **/
        val state = loadOnce()

        /** Then **/
        val expectedTimeTexts = listOf(
            ToolText(R.string.main_records_todo_sync, listOf(clockText(timeOf(TODAY, 8, 0)))),
            ToolText(R.string.main_records_usage_log_send, listOf(clockText(timeOf(TODAY, 8, 0)))),
        )
        assertEquals(expectedTimeTexts, state.syncs.map { it.timeText })
        assertEquals(listOf(null, null), state.syncs.map { it.relativeText })
    }

    /**
     * 노션 연결이 없으면 동기화 결과가 있어도 Todo 행이 없고, 전송한 적이 없으면 기기 사용 기록 행이 없는지 검증
     *
     * Given: Todo 연결 없음 + 동기화 성공 기록 있음, 마지막 전송 결과 없음 + 미전송 5건
     * When: 첫 상태 생성
     * Then: syncs 비어 있음
     */
    @Test
    fun test_08_syncItemsNeedConnectionAndResult() = runTest {
        /** Given **/
        every { todoSettingsRepository.lastSync } returns flowOf(TodoSyncState(timeOf(TODAY, 0, 5), TodoSyncStatus.SUCCESS))
        every { usageLogRepository.unsentCount() } returns flowOf(5)

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(emptyList<SyncItem>(), state.syncs)
    }

    /**
     * 연결 전 시도의 미설정 결과는 Todo 행으로 만들지 않는지 검증
     *
     * Given: Todo 연결 + 마지막 동기화 결과 NOT_CONFIGURED
     * When: 첫 상태 생성
     * Then: syncs 비어 있음
     */
    @Test
    fun test_09_todoNotConfiguredResultOmitted() = runTest {
        /** Given **/
        mockTodoConnected(TodoSyncState(timeOf(TODAY, 0, 5), TodoSyncStatus.NOT_CONFIGURED))

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(emptyList<SyncItem>(), state.syncs)
    }

    /**
     * 수집이 꺼져 있으면 기록이 있어도 최근 기기 기록이 꺼짐 섹션이고, 첫 값 전 기본 상태는 조회 중인지 검증
     *
     * Given: 수집 꺼짐, 저장된 기록 1건
     * When: 첫 상태 생성
     * Then: DeviceLogSection.Off, RecordsUiState 기본값은 DeviceLogSection.Loading
     */
    @Test
    fun test_10_deviceLogOff() = runTest {
        /** Given **/
        every { usageLogRepository.recentRecords(any()) } returns flowOf(listOf(StoredUsageLogRecord(1L, ScreenOnRecord(timeOf(TODAY, 9, 0)))))

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(DeviceLogSection.Off, state.deviceLog)
        assertEquals(DeviceLogSection.Loading, RecordsUiState().deviceLog)
    }

    /**
     * 최근 기기 기록이 오늘, 어제, MM.dd 날짜 머리로 묶이는지 검증
     *
     * Given: 수집 켜짐, 최신 순 기록 오늘 2건, 어제 1건, 12월 10일 1건
     * When: 첫 상태 생성
     * Then: On([오늘(2), 어제(1), 12.10(1)]), 묶음 안은 저장소 순서, 최근 30건 조회
     */
    @Test
    fun test_11_deviceLogGroupedByDay() = runTest {
        /** Given **/
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(true)
        val todayScreenOn = StoredUsageLogRecord(4L, ScreenOnRecord(timeOf(TODAY, 9, 0)))
        val todayUnlock = StoredUsageLogRecord(3L, UnlockRecord(timeOf(TODAY, 8, 0)))
        val yesterdayScreenOff = StoredUsageLogRecord(2L, ScreenOffRecord(timeOf(YESTERDAY, 22, 0)))
        val earlierScreenOn = StoredUsageLogRecord(1L, ScreenOnRecord(timeOf(TODAY.minusDays(4), 10, 0)))
        every { usageLogRepository.recentRecords(any()) } returns
            flowOf(listOf(todayScreenOn, todayUnlock, yesterdayScreenOff, earlierScreenOn))

        /** When **/
        val state = loadOnce()

        /** Then **/
        val expected = DeviceLogSection.On(
            listOf(
                DeviceLogDay(ToolText(R.string.main_records_today), listOf(todayScreenOn.toItem(), todayUnlock.toItem())),
                DeviceLogDay(ToolText(R.string.main_records_yesterday), listOf(yesterdayScreenOff.toItem())),
                DeviceLogDay(ToolText(R.string.main_records_month_day, listOf(12, 10)), listOf(earlierScreenOn.toItem())),
            ),
        )
        assertEquals(expected, state.deviceLog)
        verify { usageLogRepository.recentRecords(RecordsStateLoader.RECENT_RECORD_LIMIT) }
        assertEquals(30, RecordsStateLoader.RECENT_RECORD_LIMIT)
    }

    /**
     * refresh 없이 자정을 넘긴 뒤 새 기록이 오면 그 순간의 시각으로 날짜 머리를 다시 계산하는지 검증
     *
     * Given: 수집 켜짐, 오늘 23:50 기록 1건, 현재 23:55, refresh 한 번
     * When: refresh 없이 현재를 다음 날 00:05로 넘기고 다음 날 00:01 기록이 추가된 목록이 옴
     * Then: 첫 상태 [오늘(23:50)], 마지막 상태 [오늘(00:01), 어제(23:50)]
     */
    @Test
    fun test_12_dayLabelsUseClockAtRecordChange() = runTest {
        /** Given **/
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(true)
        val lateNightScreenOn = StoredUsageLogRecord(1L, ScreenOnRecord(timeOf(TODAY, 23, 50)))
        val records = MutableStateFlow(listOf(lateNightScreenOn))
        every { usageLogRepository.recentRecords(any()) } returns records
        var nowMillis = timeOf(TODAY, 23, 55)

        /** When **/
        val states = collectDuring(createLoader { nowMillis }.state(refreshSignal())) {
            nowMillis = timeOf(TODAY.plusDays(1), 0, 5)
            records.value = listOf(StoredUsageLogRecord(2L, UnlockRecord(timeOf(TODAY.plusDays(1), 0, 1))), lateNightScreenOn)
        }

        /** Then **/
        val firstDeviceLog = DeviceLogSection.On(listOf(DeviceLogDay(ToolText(R.string.main_records_today), listOf(lateNightScreenOn.toItem()))))
        val lastDeviceLog = DeviceLogSection.On(
            listOf(
                DeviceLogDay(ToolText(R.string.main_records_today), listOf(records.value.first().toItem())),
                DeviceLogDay(ToolText(R.string.main_records_yesterday), listOf(lateNightScreenOn.toItem())),
            ),
        )
        assertEquals(firstDeviceLog, states.first().deviceLog)
        assertEquals(lastDeviceLog, states.last().deviceLog)
    }

    /**
     * 앱 사용 시간 조회 실패가 다른 섹션을 막지 않는지 검증
     *
     * Given: 대상 앱 3개, 사용 기록 조회가 예외, 기기 사용 기록 전송 결과 있음
     * When: 첫 상태 생성
     * Then: UsageSection.Failed(3), 기기 사용 기록 행은 그대로
     */
    @Test
    fun test_13_usageFailureKeepsOtherSections() = runTest {
        /** Given **/
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } throws IllegalStateException("usage")
        every { usageLogSettingsRepository.lastSendResult } returns flowOf(LastSendResult(timeOf(TODAY, 11, 30), true))

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(UsageSection.Failed(targetAppCount = 3), state.usage)
        assertEquals(listOf(ToolKey.USAGE_LOG), state.syncs.map { it.tool })
    }

    /**
     * 대상 앱 목록부터 읽지 못하면 대상 앱 수 없는 실패인지 검증
     *
     * Given: 대상 앱 목록 조회가 예외
     * When: 첫 상태 생성
     * Then: UsageSection.Failed(null), 사용 정보 접근 판정과 사용 기록 조회 안 함
     */
    @Test
    fun test_14_selectedAppsFailureHasNoCount() = runTest {
        /** Given **/
        coEvery { usageTimerRepository.getSelectedApps() } throws IllegalStateException("selected apps")

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(UsageSection.Failed(targetAppCount = null), state.usage)
        verify(exactly = 0) { usageAccessStatus.isUsageAccessGranted() }
        coVerify(exactly = 0) { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) }
    }

    /**
     * 기록 DB 조회 실패는 기록 실패 상태와 건수 없는 전송 행으로 대신하는지 검증
     *
     * Given: 수집 켜짐, 최근 기록과 미전송 건수 조회가 예외, 전송 결과 있음
     * When: 첫 상태 생성
     * Then: DeviceLogSection.Failed, 기기 사용 기록 행 detail null, 앱 사용 시간은 Loaded
     */
    @Test
    fun test_15_databaseFailuresFallBack() = runTest {
        /** Given **/
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(true)
        every { usageLogRepository.recentRecords(any()) } returns failingFlow()
        every { usageLogRepository.unsentCount() } returns failingFlow()
        every { usageLogSettingsRepository.lastSendResult } returns flowOf(LastSendResult(timeOf(TODAY, 11, 30), true))

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(DeviceLogSection.Failed, state.deviceLog)
        assertNull(state.syncs.single().detail)
        assertTrue(state.usage is UsageSection.Loaded)
    }

    /**
     * refresh마다 사용 정보 접근과 사용 기록을 다시 읽고 상대 시각을 다시 계산하는지 검증
     *
     * Given: 첫 refresh에는 사용 정보 접근 없음 + 현재 00:08, Todo 00:05 동기화 성공
     * When: 사용 정보 접근 허용 + 현재 00:18로 바꾸고 refresh 한 번 더
     * Then: 첫 상태 NoPermission(3) + 3분 전, 마지막 상태 Loaded + 13분 전, 사용 정보 접근 판정 2번
     */
    @Test
    fun test_16_refreshReloads() = runTest {
        /** Given **/
        var granted = false
        var nowMillis = timeOf(TODAY, 0, 8)
        every { usageAccessStatus.isUsageAccessGranted() } answers { granted }
        mockTodoConnected(TodoSyncState(timeOf(TODAY, 0, 5), TodoSyncStatus.SUCCESS))
        val refresh = refreshSignal()

        /** When **/
        val states = collectDuring(createLoader { nowMillis }.state(refresh)) {
            advanceUntilIdle()
            granted = true
            nowMillis = timeOf(TODAY, 0, 18)
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(UsageSection.NoPermission(targetAppCount = 3), states.first().usage)
        assertEquals(ToolText(R.string.main_time_minutes_ago, listOf(3)), states.first().syncs.single().relativeText)
        assertTrue(states.last().usage is UsageSection.Loaded)
        assertEquals(ToolText(R.string.main_time_minutes_ago, listOf(13)), states.last().syncs.single().relativeText)
        verify(exactly = 2) { usageAccessStatus.isUsageAccessGranted() }
    }

    /**
     * 새 refresh가 오면 끝나지 않은 옛 사용 기록 조회를 취소하고 새로 조회하는지 검증
     *
     * Given: 첫 사용 기록 조회는 취소될 때까지 끝나지 않고 두 번째 조회는 바로 결과(모든 앱 0분)
     * When: 첫 조회 중 refresh 한 번 더
     * Then: 앱 사용 시간은 두 번째 결과만 나오고 조회는 2번
     */
    @Test
    fun test_17_newRefreshCancelsOldUsageLoad() = runTest {
        /** Given **/
        var calls = 0
        coEvery { appUsageTimeRepository.getRecentUsageSessions(any(), any(), any()) } coAnswers {
            calls++
            if (calls == 1) awaitCancellation() else RecentAppUsage(NOON, emptyMap())
        }
        val refresh = refreshSignal()

        /** When **/
        val states = collectDuring(createLoader().state(refresh)) {
            refresh.emit(Unit)
        }

        /** Then **/
        val expected = UsageSection.Loaded(
            totalMinutes = 0,
            apps = listOf(
                AppUsageItem("YouTube", 0, hasSessions = false),
                AppUsageItem("Chrome", 0, hasSessions = false),
                AppUsageItem("카카오톡", 0, hasSessions = false),
            ),
        )
        assertEquals(listOf(expected), states.map { it.usage }.distinct())
        assertEquals(2, calls)
    }

    /**
     * 최근 기록 조회 성공으로 기록이 없으면 실패가 아니라 빈 목록인지 검증
     *
     * Given: 수집 켜짐, 최근 기록 조회 결과 0건
     * When: 첫 상태 생성
     * Then: DeviceLogSection.On(빈 목록)
     */
    @Test
    fun test_18_emptyRecordsAreNotFailure() = runTest {
        /** Given **/
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(true)
        every { usageLogRepository.recentRecords(any()) } returns flowOf(emptyList())

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(DeviceLogSection.On(emptyList()), state.deviceLog)
    }

    /**
     * 수집이 꺼져 있으면 최근 기록 조회가 실패해도 실패가 아니라 꺼짐 섹션인지 검증
     *
     * Given: 수집 꺼짐, 최근 기록 조회가 예외
     * When: 첫 상태 생성
     * Then: DeviceLogSection.Off
     */
    @Test
    fun test_19_recordsFailureWhileOffShowsOff() = runTest {
        /** Given **/
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(false)
        every { usageLogRepository.recentRecords(any()) } returns failingFlow()

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(DeviceLogSection.Off, state.deviceLog)
    }

    /**
     * 최근 기기 기록 조회가 실패하면 다음 refresh에 다시 조회하고, 조회가 이어지는 동안의 refresh로는 다시 구독하지 않는지 검증
     *
     * Given: 수집 켜짐, 첫 최근 기록 조회는 예외, 두 번째 조회부터는 오늘 09:00 화면 켜짐 1건
     * When: refresh 한 번 더, 이어서 refresh 한 번 더
     * Then: 첫 상태 Failed, 마지막 상태 On([오늘(1)]), 최근 기록 조회는 2번
     */
    @Test
    fun test_20_deviceLogFailureRetriedOnNextRefresh() = runTest {
        /** Given **/
        every { usageLogSettingsRepository.collectionEnabled } returns flowOf(true)
        val screenOn = StoredUsageLogRecord(1L, ScreenOnRecord(timeOf(TODAY, 9, 0)))
        var subscribeCount = 0
        every { usageLogRepository.recentRecords(any()) } answers {
            subscribeCount++
            if (subscribeCount == 1) failingFlow() else flowOf(listOf(screenOn))
        }
        val refresh = refreshSignal()

        /** When **/
        val states = collectDuring(createLoader().state(refresh)) {
            advanceUntilIdle()
            refresh.emit(Unit)
            advanceUntilIdle()
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(DeviceLogSection.Failed, states.first().deviceLog)
        val expected = DeviceLogSection.On(listOf(DeviceLogDay(ToolText(R.string.main_records_today), listOf(screenOn.toItem()))))
        assertEquals(expected, states.last().deviceLog)
        assertEquals(2, subscribeCount)
    }

    /**
     * 자주 연 도구가 최근 30일 화면 진입 기록 중 도구 화면만 최대 5개 횟수 순으로 담기는지 검증
     *
     * Given: 화면 진입 횟수 순으로 Main 9회, 도구 화면 6개(Todo 7회 등), 라우트가 없는 이름 1회
     * When: refresh 한 번
     * Then: 30일 전 시각부터 화면 기록을 조회하고 Main, 모르는 이름을 뺀 도구 5개가 횟수 순
     */
    @Test
    fun test_21_toolOpensFromScreenCounts() = runTest {
        /** Given **/
        fun count(name: String, count: Int) = FeatureUsageCount(name = name, target = null, count = count, lastTime = NOON)
        coEvery { featureUsageRepository.counts(FeatureUsageKind.SCREEN, any()) } returns listOf(
            count("Main", 9),
            count("Todo", 7),
            count("UsageTimer", 5),
            count("Unknown", 4),
            count("Dday", 3),
            count("Calculator", 2),
            count("TvRemote", 1),
            count("Black", 1),
        )

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(
            ToolOpenSection.Loaded(
                listOf(
                    ToolOpenItem(ToolKey.TODO, 7),
                    ToolOpenItem(ToolKey.USAGE_TIMER, 5),
                    ToolOpenItem(ToolKey.DDAY, 3),
                    ToolOpenItem(ToolKey.CALCULATOR, 2),
                    ToolOpenItem(ToolKey.TV_REMOTE, 1),
                ),
            ),
            state.toolOpens,
        )
        coVerify(exactly = 1) { featureUsageRepository.counts(FeatureUsageKind.SCREEN, NOON - 30 * 24 * HOUR_MILLIS) }
    }

    /**
     * 기능 사용 기록 조회 실패가 자주 연 도구 섹션만 실패로 두는지 검증
     *
     * Given: 기능 사용 기록 조회가 예외
     * When: refresh 한 번
     * Then: 자주 연 도구는 Failed, 앱 사용 시간은 그대로 Loaded
     */
    @Test
    fun test_22_toolOpensFailureKeepsOtherSections() = runTest {
        /** Given **/
        coEvery { featureUsageRepository.counts(any(), any()) } throws IllegalStateException("database")

        /** When **/
        val state = loadOnce()

        /** Then **/
        assertEquals(ToolOpenSection.Failed, state.toolOpens)
        assertTrue(state.usage is UsageSection.Loaded)
    }

    /** 수집하면 바로 예외를 던지는 Flow */
    private fun <T> failingFlow(): Flow<T> = flow { throw IllegalStateException("database") }

    /** 매퍼가 만드는 화면용 항목(알림 제거 기록이 아니라 앱 이름 없음) */
    private fun StoredUsageLogRecord.toItem() = UsageLogRecordItem(id, record)

    private companion object {
        const val YOUTUBE = "com.google.android.youtube"
        const val CHROME = "com.android.chrome"
        const val KAKAO_TALK = "com.kakao.talk"
        val APP_LABELS = mapOf(YOUTUBE to "YouTube", CHROME to "Chrome", KAKAO_TALK to "카카오톡")

        const val MINUTE_MILLIS = 60_000L
        const val HOUR_MILLIS = 60 * MINUTE_MILLIS

        val TODAY: LocalDate = LocalDate.of(2026, 12, 14)
        val YESTERDAY: LocalDate = TODAY.minusDays(1)

        /** 기기 기본 시간대의 [date] [hour]시 [minute]분 */
        fun timeOf(date: LocalDate, hour: Int, minute: Int): Long =
            date.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        /** 대부분의 테스트가 쓰는 현재 시각(오늘 12:00) */
        val NOON = timeOf(TODAY, 12, 0)
    }
}
