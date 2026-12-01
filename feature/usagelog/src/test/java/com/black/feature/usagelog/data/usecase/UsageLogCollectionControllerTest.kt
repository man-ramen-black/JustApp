package com.black.feature.usagelog.data.usecase

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.black.core.system.OpenUsageSession
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.data.database.UsageLogDatabase
import com.black.feature.usagelog.data.datastore.UsageLogDataStore
import com.black.feature.usagelog.model.CollectionOffState
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.GapTarget
import com.black.feature.usagelog.model.ScreenOnRecord
import com.black.feature.usagelog.model.SmsProgress
import com.black.feature.usagelog.model.WifiState
import com.black.feature.usagelog.worker.UsageLogScheduler
import com.black.test.BaseTest
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifySequence
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

/** [UsageLogCollectionController]의 수집 켜기·끄기 상태 전환과 주기 작업 예약 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogCollectionControllerTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = UsageLogSettingsRepository(context)
    private lateinit var database: UsageLogDatabase
    private lateinit var repository: UsageLogRepository
    private val scheduler = mockk<UsageLogScheduler>()
    private var now = 0L

    /**
     * 각 테스트 전 저장값 삭제와 메모리 DB, 시계 초기화
     *
     * 실제 DataStore가 프로세스 단일 인스턴스라 테스트 간 공유되기 때문.
     */
    @Before
    fun setupController() {
        runTest { UsageLogDataStore(context).clear() }
        database = Room.inMemoryDatabaseBuilder(context, UsageLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UsageLogRepository(database.dao())
        now = 0L
        coEvery { scheduler.schedulePeriodicCollect() } just Runs
        coEvery { scheduler.reenqueuePeriodicCollect() } just Runs
        every { scheduler.cancelPeriodicCollect() } just Runs
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun createController(
        smsGranted: Boolean = true,
        settingsToUse: UsageLogSettingsRepository = settings,
        repositoryToUse: UsageLogRepository = repository,
        collectSmsWithinLock: suspend (UsageLogCollectionLock.Held) -> Unit = {},
    ) = UsageLogCollectionController(settingsToUse, repositoryToUse, scheduler, { smsGranted }, collectSmsWithinLock) { now }

    /**
     * 처음 켜면 공백 기록 없이 켜지고 주기 작업이 예약되는지 검증
     *
     * Given: 꺼진 기록이 없는 초기 상태
     * When: enable 호출
     * Then: 미전송 기록 없음, 켜짐, 주기 작업 예약
     */
    @Test
    fun test_01_firstEnableAddsNoGapAndSchedules() = runTest {
        /** Given **/
        val controller = createController()

        /** When **/
        val result = controller.enable()

        /** Then **/
        assertTrue(result.isSuccess)
        assertEquals(emptyList<Any>(), repository.getUnsentReplacingCorruptWithGap(10))
        assertTrue(settings.isCollectionEnabled())
        coVerify { scheduler.schedulePeriodicCollect() }
    }

    /**
     * 껐다 다시 켜면 꺼진 구간이 공백 기록으로 남고 커서가 옮겨지는지 검증
     *
     * Given: 시각 1000에 disable
     * When: 시각 5000에 enable
     * Then: GapRecord(1000, 5000, COLLECTION_OFF) 추가, 커서 5000, 꺼진 시점 없음
     */
    @Test
    fun test_02_reEnableAddsCollectionOffGap() = runTest {
        /** Given **/
        val controller = createController()
        now = 1000L
        controller.disable()

        /** When **/
        now = 5000L
        controller.enable()

        /** Then **/
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(listOf(GapRecord(1000L, 5000L, GapCause.COLLECTION_OFF)), records)
        assertEquals(5000L, settings.getUsageCursor())
        assertNull(settings.getCollectionOff())
    }

    /**
     * 끄면 꺼진 시점에 열린 구간 시작과 문자 커서가 반영되고 주기 작업이 취소되는지 검증
     *
     * Given: 켜진 상태, 저장된 열린 구간(시작 100), 문자 커서 5000
     * When: 시각 7000에 disable
     * Then: 꺼진 시점(끈 시각 7000, 앱 사용 100, 문자 5000), 꺼짐, 주기 작업 취소
     */
    @Test
    fun test_03_disableSavesOpenSessionStartAndCancels() = runTest {
        /** Given **/
        val controller = createController()
        controller.enable()
        settings.setUsageProgress(OpenUsageSession("com.example.app", 100L), settings.getUsageCursor())
        settings.setSmsProgress(SmsProgress(0L, 5000L))
        now = 7000L

        /** When **/
        val result = controller.disable()

        /** Then **/
        assertTrue(result.isSuccess)
        assertEquals(CollectionOffState(offAt = 7000L, appUsageSince = 100L, smsSince = 5000L), settings.getCollectionOff())
        assertEquals(false, settings.isCollectionEnabled())
        verify { scheduler.cancelPeriodicCollect() }
    }

    /**
     * 켤 때 저장된 Wi-Fi 상태와 커서가 초기화되는지 검증
     *
     * Given: 마지막 Wi-Fi (true, MyHome_5G), 커서 10
     * When: 시각 9000에 enable
     * Then: Wi-Fi 상태 WifiState(false, null), 커서 9000
     */
    @Test
    fun test_04_enableResetsWifiStateAndCursor() = runTest {
        /** Given **/
        val controller = createController()
        settings.setLastWifiState(WifiState(true, "MyHome_5G"))
        settings.setUsageProgress(null, 10L)
        now = 9000L

        /** When **/
        controller.enable()

        /** Then **/
        assertEquals(WifiState(false, null), settings.getLastWifiState())
        assertEquals(9000L, settings.getUsageCursor())
    }

    /**
     * 켜져 있을 때만 ensureScheduled가 예약하는지 검증
     *
     * Given: 꺼진 상태
     * When: ensureScheduled 호출 후 켜고 다시 호출
     * Then: 꺼짐에서는 예약 없음, 켜짐에서는 예약 한 번
     */
    @Test
    fun test_05_ensureScheduledOnlyWhenEnabled() = runTest {
        /** Given **/
        val controller = createController()

        /** When / Then **/
        controller.ensureScheduled()
        coVerify(exactly = 0) { scheduler.schedulePeriodicCollect() }
        settings.setCollectionEnabled(true)
        controller.ensureScheduled()
        coVerify(exactly = 1) { scheduler.schedulePeriodicCollect() }
    }

    /**
     * 공백 기록 추가가 실패하면 실패 결과를 돌려주고 이후 단계를 하지 않는지 검증
     *
     * Given: 꺼진 시각이 저장되고 repository.add가 예외를 던짐
     * When: enable 호출
     * Then: Result.failure, 켜짐 미저장, 예약 호출 없음
     */
    @Test
    fun test_06_enableReturnsFailureWhenGapAddFails() = runTest {
        /** Given **/
        val failure = IOException("add failed")
        val failingRepository = mockk<UsageLogRepository>()
        coEvery { failingRepository.add(any(), any()) } throws failure
        settings.setCollectionOff(CollectionOffState(1000L, 1000L, 1000L))
        now = 5000L
        val controller = createController(repositoryToUse = failingRepository)

        /** When **/
        val result = controller.enable()

        /** Then **/
        assertSame(failure, result.exceptionOrNull())
        assertEquals(false, settings.isCollectionEnabled())
        coVerify(exactly = 0) { scheduler.schedulePeriodicCollect() }
    }

    /**
     * 켜면 암호화 키가 만들어지는지 검증
     *
     * Given: 암호화 키 없음
     * When: enable 호출
     * Then: 성공, 저장된 암호화 키가 비어 있지 않음
     */
    @Test
    fun test_07_enableCreatesEncryptionKey() = runTest {
        /** Given **/
        val controller = createController()

        /** When **/
        val result = controller.enable()

        /** Then **/
        assertTrue(result.isSuccess)
        assertTrue(settings.getEncryptionKey().isNotEmpty())
    }

    /**
     * 켜져 있을 때만 ensureScheduled가 암호화 키를 만드는지 검증
     *
     * Given: 꺼진 상태, 암호화 키 없음
     * When: ensureScheduled 호출 후 켜고 다시 호출
     * Then: 꺼짐에서는 키 없음, 켜짐에서는 키가 비어 있지 않음
     */
    @Test
    fun test_08_ensureScheduledCreatesKeyWhenEnabled() = runTest {
        /** Given **/
        val controller = createController()

        /** When **/
        controller.ensureScheduled()
        val keyWhenDisabled = settings.getEncryptionKey()
        settings.setCollectionEnabled(true)
        controller.ensureScheduled()

        /** Then **/
        assertEquals("", keyWhenDisabled)
        assertTrue(settings.getEncryptionKey().isNotEmpty())
    }

    /**
     * 끈 시각보다 앞선 열린 구간 시작과 문자 커서부터 종류별 공백 기록이 시작되는지 검증
     *
     * Given: 켜진 상태, 커서 5000, 문자 커서 6000, 시작 4000인 열린 구간
     * When: 시각 7000에 disable, 시각 9000에 enable
     * Then: 앱 사용 공백 4000~7000, 문자 공백 6000~7000, 전체 공백 7000~9000
     */
    @Test
    fun test_09_disableGapStartsAtUnreadRange() = runTest {
        /** Given **/
        val controller = createController()
        controller.enable()
        settings.setUsageProgress(OpenUsageSession("com.example.app", 4000L), 5000L)
        settings.setSmsProgress(SmsProgress(0L, 6000L))

        /** When **/
        now = 7000L
        controller.disable()
        now = 9000L
        controller.enable()

        /** Then **/
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(
            listOf(
                GapRecord(4000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)),
                GapRecord(6000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.SMS)),
                GapRecord(7000L, 9000L, GapCause.COLLECTION_OFF),
            ),
            records,
        )
    }

    /**
     * 켤 때 켜짐 저장이 실패하면 꺼진 시각이 남아 다음 켜기에서 공백 기록을 잃지 않는지 검증
     *
     * Given: 꺼진 시각 1000, 켜짐 저장이 실패하는 설정 저장소
     * When: 시각 5000에 enable
     * Then: Result.failure, 꺼짐 그대로, 꺼진 시점 1000 유지, 예약 호출 없음
     */
    @Test
    fun test_10_enableKeepsOffSinceWhenEnabledSaveFails() = runTest {
        /** Given **/
        settings.setCollectionOff(CollectionOffState(1000L, 1000L, 1000L))
        val failingSettings = spyk(settings)
        coEvery { failingSettings.setCollectionEnabled(true) } returns Result.failure(IOException("save failed"))
        val controller = createController(settingsToUse = failingSettings)
        now = 5000L

        /** When **/
        val result = controller.enable()

        /** Then **/
        assertTrue(result.isFailure)
        assertEquals(false, settings.isCollectionEnabled())
        assertEquals(CollectionOffState(1000L, 1000L, 1000L), settings.getCollectionOff())
        coVerify(exactly = 0) { scheduler.schedulePeriodicCollect() }
    }

    /**
     * 끌 때 꺼진 시각 저장이 실패하면 꺼짐을 저장하지 않아 공백 기록 없이 꺼지지 않는지 검증
     *
     * Given: 켜진 상태, 꺼진 시각 저장이 실패하는 설정 저장소
     * When: 시각 7000에 disable
     * Then: Result.failure, 켜짐 그대로, 꺼진 시점 없음, 주기 작업 취소 없음
     */
    @Test
    fun test_11_disableKeepsEnabledWhenOffSinceSaveFails() = runTest {
        /** Given **/
        createController().enable()
        val failingSettings = spyk(settings)
        coEvery { failingSettings.setCollectionOff(any()) } returns Result.failure(IOException("save failed"))
        val controller = createController(settingsToUse = failingSettings)
        now = 7000L

        /** When **/
        val result = controller.disable()

        /** Then **/
        assertTrue(result.isFailure)
        assertTrue(settings.isCollectionEnabled())
        assertNull(settings.getCollectionOff())
        verify(exactly = 0) { scheduler.cancelPeriodicCollect() }
    }

    /**
     * 수집 도중 끄고 켜도 수집이 끝난 뒤에 실행돼 커서가 켠 시각으로 남는지 검증
     *
     * Given: 켜진 상태, 커서 1000, 열린 구간을 읽는 시점에 멈추는 수집기(읽는 범위 끝 5000)
     * When: 수집이 멈춘 동안 시각 6000에 disable, 시각 9000에 enable을 시작한 뒤 수집 재개
     * Then: 수집이 멈춘 동안 켜기·끄기가 끝나지 않음, 커서 9000, 앱 사용 공백 5000~6000과 전체 공백 6000~9000
     */
    @Test
    fun test_12_toggleDuringCollectKeepsEnableCursor() = runTest {
        /** Given **/
        settings.setCollectionEnabled(true)
        settings.setUsageProgress(null, 1000L)
        val collectPaused = CompletableDeferred<Unit>()
        val resumeCollect = CompletableDeferred<Unit>()
        val pausingSettings = spyk(settings)
        // callOriginal은 실제로 중단되는 함수에서 호출부를 두 번 재개하므로 실제 설정 저장소를 직접 호출
        coEvery { pausingSettings.getOpenSession() } coAnswers {
            collectPaused.complete(Unit)
            resumeCollect.await()
            settings.getOpenSession()
        }
        val collector = UsageStatsCollector(
            source = { _, _ -> emptyList() },
            settings = pausingSettings,
            repository = repository,
            appNameOf = { it },
            clock = { UsageStatsCollector.SETTLE_DELAY_MILLIS + 5000L },
        )
        val controller = createController()

        /** When **/
        val collectJob = launch(Dispatchers.Default) { collector.collect() }
        collectPaused.await()
        val toggleJob = launch(Dispatchers.Default) {
            now = 6000L
            controller.disable()
            now = 9000L
            controller.enable()
        }
        // 수집이 멈춘 동안 켜기·끄기가 끝나는지 실제 시간으로 잠시 대기
        val finishedDuringCollect = withContext(Dispatchers.Default) {
            withTimeoutOrNull(500.milliseconds) { toggleJob.join() } != null
        }
        resumeCollect.complete(Unit)
        collectJob.join()
        toggleJob.join()

        /** Then **/
        assertFalse(finishedDuringCollect)
        assertEquals(9000L, settings.getUsageCursor())
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(
            listOf(
                GapRecord(5000L, 6000L, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)),
                GapRecord(6000L, 9000L, GapCause.COLLECTION_OFF),
            ),
            records,
        )
    }

    /**
     * 수집이 꺼져 있어도 ensureScheduled가 보관 기간이 지난 기록을 정리하는지 검증
     *
     * Given: 꺼진 상태, 시각 0에 저장한 미전송 ScreenOnRecord(500)
     * When: 보관 기간보다 1초 뒤에 ensureScheduled 호출
     * Then: 기록이 GapRecord(500, 500, UNSENT_DELETED)로 바뀜, 예약 호출 없음
     */
    @Test
    fun test_13_ensureScheduledPurgesExpiredWhenDisabled() = runTest {
        /** Given **/
        repository.add(listOf(ScreenOnRecord(500L)), now = 0L)
        val controller = createController()
        now = UsageLogRepository.RETENTION_MILLIS + 1000L

        /** When **/
        controller.ensureScheduled()

        /** Then **/
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(listOf(GapRecord(500L, 500L, GapCause.UNSENT_DELETED)), records)
        coVerify(exactly = 0) { scheduler.schedulePeriodicCollect() }
    }

    /**
     * 보관 기간 정리가 실패해도 예약은 진행하고 로그에는 예외 클래스 이름만 남기는지 검증
     *
     * Given: 켜진 상태, purgeExpired가 메시지를 담은 IOException을 던지는 저장소
     * When: ensureScheduled 호출
     * Then: 예외 없이 예약 한 번, 경고 로그에 IOException은 있고 예외 메시지는 없음
     */
    @Test
    fun test_14_ensureScheduledContinuesWhenPurgeFails() = runTest {
        /** Given **/
        settings.setCollectionEnabled(true)
        val failingRepository = mockk<UsageLogRepository>()
        coEvery { failingRepository.purgeExpired(any()) } throws IOException("purge-detail")
        val controller = createController(repositoryToUse = failingRepository)

        /** When **/
        controller.ensureScheduled()

        /** Then **/
        coVerify(exactly = 1) { scheduler.schedulePeriodicCollect() }
        verify { Log.w(any<String>(), match<String> { it.contains("IOException") }) }
        verify(exactly = 0) { Log.w(any<String>(), match<String> { it.contains("purge-detail") }) }
    }

    /**
     * 켜면 문자 진행 상태가 켠 시각으로 초기화되는지 검증
     *
     * Given: 문자 진행 상태가 옛 값
     * When: 시각 9000에 enable
     * Then: SmsProgress(9000, 9000)
     */
    @Test
    fun test_15_enableResetsSmsProgress() = runTest {
        /** Given **/
        val controller = createController()
        settings.setSmsProgress(SmsProgress(10L, 20L, setOf("sms:1:1")))
        now = 9000L

        /** When **/
        controller.enable()

        /** Then **/
        assertEquals(SmsProgress(9000L, 9000L), settings.getSmsProgress())
    }

    /**
     * 끄기 전 문자 수집으로도 문자 커서가 옮겨지지 않으면 문자 공백이 문자 커서부터 시작하는지 검증
     *
     * Given: 켜진 상태, 앱 사용 커서 5000, 문자 커서 3000, 커서를 옮기지 않는 문자 수집
     * When: 시각 7000에 disable, 시각 9000에 enable
     * Then: 문자 공백 3000~7000, 앱 사용 공백 5000~7000, 전체 공백 7000~9000
     */
    @Test
    fun test_16_disableGapStartsAtSmsCursorWhenEarliest() = runTest {
        /** Given **/
        val controller = createController()
        controller.enable()
        settings.setUsageProgress(null, 5000L)
        settings.setSmsProgress(SmsProgress(0L, 3000L))

        /** When **/
        now = 7000L
        controller.disable()
        now = 9000L
        controller.enable()

        /** Then **/
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(
            listOf(
                GapRecord(3000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.SMS)),
                GapRecord(5000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)),
                GapRecord(7000L, 9000L, GapCause.COLLECTION_OFF),
            ),
            records,
        )
    }

    /**
     * 문자 읽기 권한이 없으면 문자 커서로 문자 공백을 만들지 않는지 검증
     *
     * Given: 켜진 상태, 앱 사용 커서 5000, 문자 커서 3000, 문자 읽기 권한 없음
     * When: 시각 7000에 disable, 시각 9000에 enable
     * Then: 앱 사용 공백 5000~7000, 전체 공백 7000~9000(문자 공백 없음)
     */
    @Test
    fun test_17_disableGapIgnoresSmsCursorWithoutPermission() = runTest {
        /** Given **/
        val controller = createController(smsGranted = false)
        controller.enable()
        settings.setUsageProgress(null, 5000L)
        settings.setSmsProgress(SmsProgress(0L, 3000L))

        /** When **/
        now = 7000L
        controller.disable()
        now = 9000L
        controller.enable()

        /** Then **/
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(
            listOf(
                GapRecord(5000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)),
                GapRecord(7000L, 9000L, GapCause.COLLECTION_OFF),
            ),
            records,
        )
    }

    /**
     * 끄기 전에 문자를 수집해, 멈춰 있던 문자 커서가 문자 공백 시작을 앞당기지 않는지 검증
     *
     * Given: 켜진 상태, 앱 사용 커서 1,000,000, 문자 커서 300,000, 새 문자가 없는 문자 저장소
     * When: 시각 1,200,000에 disable, 시각 1,500,000에 enable
     * Then: 끈 직후 문자 커서가 끈 시각에서 미룸 시간을 뺀 값, 앱 사용 공백 1,000,000~1,200,000, 문자 공백 1,080,000~1,200,000, 전체 공백 1,200,000~1,500,000
     */
    @Test
    fun test_18_disableCollectsSmsBeforeGapStart() = runTest {
        /** Given **/
        val smsCollector = SmsCollector({ _, _ -> emptyList() }, settings, repository) { now }
        val controller = createController(collectSmsWithinLock = { held -> smsCollector.collectWithinLock(held) })
        controller.enable()
        settings.setUsageProgress(null, 1_000_000L)
        settings.setSmsProgress(SmsProgress(0L, 300_000L))

        /** When **/
        now = 1_200_000L
        controller.disable()
        val smsCursorAfterDisable = settings.getSmsProgress()?.cursor
        now = 1_500_000L
        controller.enable()

        /** Then **/
        assertEquals(1_200_000L - SmsCollector.SETTLE_DELAY_MILLIS, smsCursorAfterDisable)
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(
            listOf(
                GapRecord(1_000_000L, 1_200_000L, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)),
                GapRecord(1_080_000L, 1_200_000L, GapCause.COLLECTION_OFF, listOf(GapTarget.SMS)),
                GapRecord(1_200_000L, 1_500_000L, GapCause.COLLECTION_OFF),
            ),
            records,
        )
    }

    /**
     * 끄기 전 문자 수집이 예외로 실패해도 끄기가 계속되는지 검증
     *
     * Given: 켜진 상태, 앱 사용 커서 5000, 문자 커서 3000, 예외를 던지는 문자 수집
     * When: 시각 7000에 disable, 시각 9000에 enable
     * Then: disable 성공, 문자 공백 3000~7000, 앱 사용 공백 5000~7000, 전체 공백 7000~9000
     */
    @Test
    fun test_19_disableContinuesWhenSmsCollectFails() = runTest {
        /** Given **/
        val controller = createController(collectSmsWithinLock = { throw IOException("sms") })
        controller.enable()
        settings.setUsageProgress(null, 5000L)
        settings.setSmsProgress(SmsProgress(0L, 3000L))

        /** When **/
        now = 7000L
        val result = controller.disable()
        now = 9000L
        controller.enable()

        /** Then **/
        assertTrue(result.isSuccess)
        val records = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        assertEquals(
            listOf(
                GapRecord(3000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.SMS)),
                GapRecord(5000L, 7000L, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)),
                GapRecord(7000L, 9000L, GapCause.COLLECTION_OFF),
            ),
            records,
        )
    }

    /**
     * 예약 복구가 켜짐을 확인한 뒤 끄기가 끼어들어도 끄기가 취소한 주기 작업을 다시 예약하지 않는지 검증
     *
     * Given: 켜진 상태, 켜짐 확인 뒤 암호화 키 보장에서 멈추는 설정 저장소로 만든 컨트롤러
     * When: 그 컨트롤러의 ensureScheduled가 멈춘 동안 다른 컨트롤러로 disable을 시작한 뒤 ensureScheduled 재개
     * Then: 멈춘 동안 disable이 끝나지 않음, 꺼짐, 주기 작업 호출이 예약 한 번 뒤 취소 한 번뿐(취소 뒤 다시 예약 없음)
     */
    @Test
    fun test_20_disableDuringEnsureScheduledStaysCancelled() = runTest {
        /** Given **/
        settings.setCollectionEnabled(true)
        val ensurePaused = CompletableDeferred<Unit>()
        val resumeEnsure = CompletableDeferred<Unit>()
        val pausingSettings = spyk(settings)
        // callOriginal은 실제로 중단되는 함수에서 호출부를 두 번 재개하므로 실제 설정 저장소를 직접 호출
        coEvery { pausingSettings.ensureEncryptionKey() } coAnswers {
            ensurePaused.complete(Unit)
            resumeEnsure.await()
            settings.ensureEncryptionKey()
        }
        val pausingController = createController(settingsToUse = pausingSettings)
        val controller = createController()

        /** When **/
        val ensureJob = launch(Dispatchers.Default) { pausingController.ensureScheduled() }
        ensurePaused.await()
        val disableJob = launch(Dispatchers.Default) {
            now = 6000L
            controller.disable()
        }
        // ensureScheduled가 멈춘 동안 끄기가 끝나는지 실제 시간으로 잠시 대기
        val finishedDuringEnsure = withContext(Dispatchers.Default) {
            withTimeoutOrNull(500.milliseconds) { disableJob.join() } != null
        }
        resumeEnsure.complete(Unit)
        ensureJob.join()
        disableJob.join()

        /** Then **/
        assertFalse(finishedDuringEnsure)
        assertFalse(settings.isCollectionEnabled())
        // 순서만 보는 검사는 취소 뒤 다시 예약이 있어도 통과하므로 예약기 호출 전체를 대조
        coVerifySequence {
            scheduler.schedulePeriodicCollect()
            scheduler.cancelPeriodicCollect()
        }
    }

    /**
     * 앱 업데이트 직후 재예약은 켜져 있을 때만 조회 없이 새로 예약하고 보관 기간 정리는 늘 하는지 검증
     *
     * Given: 꺼진 상태, 보관 기간이 지난 미전송 기록 1건
     * When: reenqueueAfterAppUpdate 호출 후 켜고 다시 호출
     * Then: 꺼짐에서는 예약 없이 정리만 해 지난 기록이 공백 기록으로 바뀜, 켜짐에서는 reenqueuePeriodicCollect 한 번, schedulePeriodicCollect 호출 없음
     */
    @Test
    fun test_21_reenqueueAfterAppUpdateOnlyWhenEnabled() = runTest {
        /** Given **/
        repository.add(listOf(ScreenOnRecord(1)), now = 0)
        now = UsageLogRepository.RETENTION_MILLIS + 1
        val controller = createController()

        /** When **/
        controller.reenqueueAfterAppUpdate()
        val disabledUnsent = repository.getUnsentReplacingCorruptWithGap(10).map { it.record }
        coVerify(exactly = 0) { scheduler.reenqueuePeriodicCollect() }
        settings.setCollectionEnabled(true)
        controller.reenqueueAfterAppUpdate()

        /** Then **/
        assertEquals(listOf(GapRecord(1, 1, GapCause.UNSENT_DELETED)), disabledUnsent)
        coVerify(exactly = 1) { scheduler.reenqueuePeriodicCollect() }
        coVerify(exactly = 0) { scheduler.schedulePeriodicCollect() }
    }
}
