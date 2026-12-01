package com.black.feature.usagelog.data.usecase

import android.app.Notification
import android.content.Context
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.GapTarget
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.RemovalReason
import com.black.feature.usagelog.model.UsageLogRecord
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import kotlin.time.Duration.Companion.seconds

/**
 * [NotificationRecorder]가 시스템 알림 객체에서 값을 꺼내 게시·제거 기록으로 저장하고, 닫은 뒤 멈추는지 검증
 *
 * 알림 처리가 시간 초과로 실패해도 다음 알림을 기록하는지도 검증.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class NotificationRecorderTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /**
     * 수집 켜짐인 설정 저장소와 저장한 기록을 [saved]에 모으는 기록 저장소
     *
     * 소비 코루틴이 테스트 스케줄러 밖의 스레드로 넘어가지 않도록 목업함.
     */
    private val settings = mockk<UsageLogSettingsRepository>()
    private val repository = mockk<UsageLogRepository>()
    private val saved = mutableListOf<UsageLogRecord>()

    /** 소비 코루틴의 부모 Job, 테스트가 끝나면 취소 */
    private val recorderJob = Job()

    /** runTest와 같은 테스트 스케줄러에서 도는 기록기 scope */
    private val recorderScope = CoroutineScope(testDispatcherRule.testDispatcher + recorderJob)

    /** 저장된 알림 접근 마지막 확인 시각 */
    private var aliveAt = 0L

    @Before
    fun setupRepositories() {
        coEvery { settings.isCollectionEnabled() } returns true
        coEvery { settings.getListenerAliveAt() } answers { aliveAt }
        coEvery { settings.setListenerAliveAt(any()) } answers {
            aliveAt = firstArg()
            Result.success(Unit)
        }
        coEvery { repository.add(any(), any()) } answers { saved += firstArg<List<UsageLogRecord>>() }
    }

    @After
    fun cancelRecorder() {
        recorderJob.cancel()
    }

    private fun createRecorder() = NotificationRecorder(
        ownPackageName = context.packageName,
        settings = settings,
        repository = repository,
        appNameOf = { packageName -> if (packageName == OTHER_PACKAGE) OTHER_APP_NAME else packageName },
        scope = recorderScope,
        clock = { now },
    )

    /** 기록기의 지금 시각 */
    private var now = 0L

    /** 다른 앱이 시각 [postTime]에 게시한 제목·본문·메시지 카테고리 알림 */
    private fun statusBarNotification(postTime: Long = 1000L): StatusBarNotification {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("제목")
            .setContentText("본문")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()
        return statusBarNotification(notification, postTime)
    }

    /** 다른 앱이 시각 [postTime]에 게시한 [notification] */
    private fun statusBarNotification(notification: Notification, postTime: Long): StatusBarNotification {
        return StatusBarNotification(
            OTHER_PACKAGE,
            OTHER_PACKAGE,
            1,
            null,
            OTHER_UID,
            0,
            0,
            notification,
            Process.myUserHandle(),
            postTime,
        )
    }

    /**
     * 다른 앱의 알림 게시 한 건이 게시 기록으로 저장되는지 검증
     *
     * Given: 수집 켜짐, 다른 앱의 제목·본문 알림
     * When: onPosted 호출
     * Then: key, 패키지, 앱 이름, 게시 시각, 제목, 본문, 카테고리를 담은 게시 기록 하나 저장
     */
    @Test
    fun test_01_postedNotificationIsSaved() = runTest {
        /** Given **/
        val recorder = createRecorder()
        val sbn = statusBarNotification(postTime = 1000L)

        /** When **/
        recorder.onPosted(sbn)
        advanceUntilIdle()

        /** Then **/
        val expected = NotificationPostedRecord(
            key = sbn.key,
            packageName = OTHER_PACKAGE,
            appName = OTHER_APP_NAME,
            time = 1000L,
            title = "제목",
            text = "본문",
            category = Notification.CATEGORY_MESSAGE,
        )
        assertEquals(listOf<UsageLogRecord>(expected), saved)
    }

    /**
     * 제거 이유 코드가 기록 사유로 바뀌고, 이유를 모르는 제거는 기타로 저장되는지 검증
     *
     * Given: 수집 켜짐, 다른 앱의 알림
     * When: 이유 없이(null) 제거, 클릭(REASON_CLICK)으로 제거 순서로 onRemoved 호출
     * Then: OTHER, CLICK 사유의 제거 기록 두 건이 도착 순서대로 저장
     */
    @Test
    fun test_02_removalReasonFromSystemCode() = runTest {
        /** Given **/
        val recorder = createRecorder()
        val sbn = statusBarNotification()

        /** When **/
        recorder.onRemoved(sbn, null)
        recorder.onRemoved(sbn, NotificationListenerService.REASON_CLICK)
        advanceUntilIdle()

        /** Then **/
        // 제거 기록의 시각은 콜백 도착 시각이라 비교에서 뺌
        val removed = saved.map { (it as NotificationRemovedRecord).copy(time = 0L) }
        assertEquals(
            listOf(
                NotificationRemovedRecord(sbn.key, OTHER_PACKAGE, 0L, RemovalReason.OTHER),
                NotificationRemovedRecord(sbn.key, OTHER_PACKAGE, 0L, RemovalReason.CLICK),
            ),
            removed,
        )
    }

    /**
     * 닫은 뒤 도착한 콜백은 버리고 소비 코루틴이 끝나는지 검증
     *
     * Given: 수집 켜짐인 기록기
     * When: close 뒤 onPosted 호출
     * Then: 저장한 기록 없음, 남은 소비 코루틴 없음
     */
    @Test
    fun test_03_closeDropsLaterCallbacks() = runTest {
        /** Given **/
        val recorder = createRecorder()

        /** When **/
        recorder.close()
        recorder.onPosted(statusBarNotification())
        advanceUntilIdle()

        /** Then **/
        assertEquals(emptyList<UsageLogRecord>(), saved)
        assertTrue(recorderJob.children.none())
    }

    /**
     * 처리 안의 시간 초과로 한 건이 실패해도 다음 알림을 기록하는지 검증
     *
     * Given: 첫 저장이 withTimeout의 시간 초과로 끝나는 기록 저장소
     * When: 다른 앱 알림의 게시 뒤 클릭 제거 순서로 콜백 호출
     * Then: 게시 기록은 저장되지 않고 실패는 클래스 이름으로 Log.w 기록, 이어진 CLICK 사유의 제거 기록은 저장
     */
    @Test
    fun test_04_timeoutInsideProcessingDoesNotStopLaterEvents() = runTest {
        /** Given **/
        var isFirstSave = true
        coEvery { repository.add(any(), any()) } coAnswers {
            if (isFirstSave) {
                isFirstSave = false
                // 저장 안에서 난 시간 초과라 소비 코루틴의 취소가 아님
                withTimeout(1.seconds) { awaitCancellation() }
            }
            saved += firstArg<List<UsageLogRecord>>()
        }
        val recorder = createRecorder()
        val sbn = statusBarNotification()

        /** When **/
        recorder.onPosted(sbn)
        recorder.onRemoved(sbn, NotificationListenerService.REASON_CLICK)
        advanceUntilIdle()

        /** Then **/
        // 제거 기록의 시각은 콜백 도착 시각이라 비교에서 뺌
        val savedWithoutRemovalTime = saved.map { if (it is NotificationRemovedRecord) it.copy(time = 0L) else it }
        assertEquals(
            listOf<UsageLogRecord>(NotificationRemovedRecord(sbn.key, OTHER_PACKAGE, 0L, RemovalReason.CLICK)),
            savedWithoutRemovalTime,
        )
        verify(exactly = 1) {
            Log.w(any<String>(), match<String> { it.contains("알림 처리 실패: TimeoutCancellationException") })
        }
    }

    companion object {
        private const val OTHER_PACKAGE = "com.example.chat"
        private const val OTHER_APP_NAME = "채팅"
        private const val OTHER_UID = 10_001
        private const val CHANNEL_ID = "chat"
    }

    /**
     * 메시지 스타일 알림이 밀린 메시지를 한 번에 담아 다시 게시돼도 기록하지 않은 메시지를 모두 저장하는지 검증
     *
     * Given: 수집 켜짐, 메시지 하나(1000)인 대화 알림을 이미 기록
     * When: 메시지 세 개(1000, 2000, 3000)를 담아 같은 key로 다시 게시
     * Then: 첫 게시의 메시지 하나와 다시 게시의 새 메시지 둘, 모두 세 건 저장
     */
    @Test
    fun test_05_messagingStyleRepostSavesEveryNewMessage() = runTest {
        /** Given **/
        val recorder = createRecorder()
        val sender = Person.Builder().setName("보낸 사람").build()
        fun conversation(vararg texts: Pair<String, Long>): Notification {
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName("나").build())
            texts.forEach { (text, time) -> style.addMessage(text, time, sender) }
            return NotificationCompat.Builder(context, CHANNEL_ID).setStyle(style).build()
        }
        recorder.onPosted(statusBarNotification(conversation("첫째" to 1_000L), postTime = 1_000L))
        advanceUntilIdle()

        /** When **/
        recorder.onPosted(statusBarNotification(conversation("첫째" to 1_000L, "둘째" to 2_000L, "셋째" to 3_000L), postTime = 3_000L))
        advanceUntilIdle()

        /** Then **/
        assertEquals(listOf("첫째", "둘째", "셋째"), saved.map { (it as NotificationPostedRecord).text })
    }

    /** 알림 접근 연결 중단 공백 기록 */
    private fun listenerGap(start: Long, end: Long) =
        GapRecord(start, end, GapCause.NOTIFICATION_LISTENER_STOPPED, listOf(GapTarget.NOTIFICATION, GapTarget.WIFI))

    /**
     * 해제 뒤 다시 연결되면 해제 시각부터 연결 시각까지 공백을 남기는지 검증
     *
     * Given: 수집 켜짐, 확인 기록 없이 시각 1000에 연결
     * When: 시각 2000에 해제, 시각 9000에 다시 연결
     * Then: 첫 연결은 공백 없음, 다시 연결에서 GapRecord(2000, 9000) 저장, 확인 시각 9000
     */
    @Test
    fun test_06_reconnectRecordsGapFromDisconnect() = runTest {
        /** Given **/
        val recorder = createRecorder()
        now = 1_000L
        recorder.onListenerConnected()
        runCurrent()

        /** When **/
        now = 2_000L
        recorder.onListenerDisconnected()
        runCurrent()
        now = 9_000L
        recorder.onListenerConnected()
        recorder.close()
        recorder.awaitProcessed()

        /** Then **/
        assertEquals(listOf<UsageLogRecord>(listenerGap(2_000L, 9_000L)), saved)
        assertEquals(9_000L, aliveAt)
    }

    /**
     * 해제 콜백 없이 프로세스가 죽은 경우 새 기록기가 마지막 주기 확인 시각부터 공백을 남기는지 검증
     *
     * Given: 수집 켜짐, 시각 0에 연결된 기록기가 15분 주기 확인을 한 번 저장한 뒤 해제 없이 멈춤
     * When: 새 기록기가 시각 1시간에 연결
     * Then: GapRecord(15분, 1시간) 저장
     */
    @Test
    fun test_07_processDeathRecordsGapFromLastHeartbeat() = runTest {
        /** Given **/
        val heartbeat = NotificationRecorder.HEARTBEAT_INTERVAL_MILLIS
        val dead = createRecorder()
        now = 0L
        dead.onListenerConnected()
        now = heartbeat
        advanceTimeBy(heartbeat + 1)
        runCurrent()
        dead.close()

        /** When **/
        now = 4 * heartbeat
        val restarted = createRecorder()
        restarted.onListenerConnected()
        restarted.close()
        restarted.awaitProcessed()

        /** Then **/
        assertEquals(listOf<UsageLogRecord>(listenerGap(heartbeat, 4 * heartbeat)), saved)
    }

    /**
     * 수집이 꺼져 있으면 다시 연결돼도 공백을 남기지 않고 확인 시각만 저장하는지 검증
     *
     * Given: 수집 꺼짐, 마지막 확인 시각 1000
     * When: 시각 5000에 연결
     * Then: 저장된 기록 없음, 확인 시각 5000
     */
    @Test
    fun test_08_disabledCollectionSkipsListenerGap() = runTest {
        /** Given **/
        coEvery { settings.isCollectionEnabled() } returns false
        aliveAt = 1_000L
        val recorder = createRecorder()

        /** When **/
        now = 5_000L
        recorder.onListenerConnected()
        recorder.close()
        recorder.awaitProcessed()

        /** Then **/
        assertEquals(emptyList<UsageLogRecord>(), saved)
        assertEquals(5_000L, aliveAt)
    }

    /**
     * 연결된 적 없이 해제 콜백이 와도 저장된 확인 시각을 늦추지 않는지 검증
     *
     * Given: 마지막 확인 시각 1000, 연결하지 않은 기록기
     * When: 시각 5000에 해제
     * Then: 확인 시각 1000 그대로
     */
    @Test
    fun test_09_disconnectWithoutConnectKeepsAliveAt() = runTest {
        /** Given **/
        aliveAt = 1_000L
        val recorder = createRecorder()

        /** When **/
        now = 5_000L
        recorder.onListenerDisconnected()
        recorder.close()
        recorder.awaitProcessed()

        /** Then **/
        assertEquals(1_000L, aliveAt)
    }

    /**
     * 닫은 뒤에도 이미 받은 알림을 모두 처리하고 나서 대기가 끝나는지 검증
     *
     * Given: 수집 켜짐, 알림 게시 두 건을 받은 기록기
     * When: close 뒤 awaitProcessed
     * Then: 두 건 모두 저장
     */
    @Test
    fun test_10_awaitProcessedDrainsQueue() = runTest {
        /** Given **/
        val recorder = createRecorder()
        recorder.onPosted(statusBarNotification(postTime = 1_000L))
        recorder.onPosted(statusBarNotification(postTime = 2_000L).also { it.notification.`when` = 2_000L })

        /** When **/
        recorder.close()
        recorder.awaitProcessed()

        /** Then **/
        assertEquals(2, saved.size)
    }
}
