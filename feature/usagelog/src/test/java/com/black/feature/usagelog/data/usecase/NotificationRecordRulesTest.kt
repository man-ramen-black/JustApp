package com.black.feature.usagelog.data.usecase

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.GapTarget
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.RemovalReason
import com.black.feature.usagelog.model.UsageLogRecord
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.mockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [NotificationRecordRules]의 기록 대상 판정, 제거 이유 변환, 본문 선택, 메시지 스타일·InboxStyle 읽기와 기록 변환, 이벤트 처리 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class NotificationRecordRulesTest : BaseTest() {

    private fun snapshot(
        packageName: String = "com.other",
        isOngoing: Boolean = false,
        isGroupSummary: Boolean = false,
    ) = NotificationSnapshot("key", packageName, 1_000L, isOngoing, isGroupSummary)

    /**
     * 진행 중 알림은 기록하지 않는지 검증
     *
     * Given: isOngoing=true 알림
     * When: shouldRecord 호출
     * Then: false
     */
    @Test
    fun test_01_ongoingSkipped() = runTest {
        /** Given / When **/
        val result = NotificationRecordRules.shouldRecord(snapshot(isOngoing = true), "com.black.app")

        /** Then **/
        assertFalse(result)
    }

    /**
     * 그룹 요약 알림은 기록하지 않는지 검증
     *
     * Given: isGroupSummary=true 알림
     * When: shouldRecord 호출
     * Then: false
     */
    @Test
    fun test_02_groupSummarySkipped() = runTest {
        /** Given / When **/
        val result = NotificationRecordRules.shouldRecord(snapshot(isGroupSummary = true), "com.black.app")

        /** Then **/
        assertFalse(result)
    }

    /**
     * 이 앱 자신의 알림은 기록하지 않는지 검증
     *
     * Given: 패키지가 ownPackageName과 같은 알림
     * When: shouldRecord 호출
     * Then: false
     */
    @Test
    fun test_03_ownPackageSkipped() = runTest {
        /** Given / When **/
        val result = NotificationRecordRules.shouldRecord(snapshot(packageName = "com.black.app"), "com.black.app")

        /** Then **/
        assertFalse(result)
    }

    /**
     * 일반 알림은 기록하는지 검증
     *
     * Given: 진행 중도 요약도 아닌 다른 앱 알림
     * When: shouldRecord 호출
     * Then: true
     */
    @Test
    fun test_04_normalRecorded() = runTest {
        /** Given / When **/
        val result = NotificationRecordRules.shouldRecord(snapshot(), "com.black.app")

        /** Then **/
        assertTrue(result)
    }

    /**
     * 제거 이유 코드가 기록 사유로 변환되는지 검증
     *
     * Given: 1, 2, 3, 8, 9, 10
     * When: removalReason 호출
     * Then: CLICK, DISMISS, DISMISS, APP_CANCEL, APP_CANCEL, OTHER
     */
    @Test
    fun test_05_removalReasonMapping() = runTest {
        /** Given / When **/
        val reasons = listOf(1, 2, 3, 8, 9, 10).map(NotificationRecordRules::removalReason)

        /** Then **/
        assertEquals(
            listOf(
                RemovalReason.CLICK,
                RemovalReason.DISMISS,
                RemovalReason.DISMISS,
                RemovalReason.APP_CANCEL,
                RemovalReason.APP_CANCEL,
                RemovalReason.OTHER,
            ),
            reasons,
        )
    }

    /**
     * 본문이 메시지 문구, 긴 본문, 본문 순으로 비어 있지 않은 첫 값이 되는지 검증
     *
     * Given: 세 값의 조합 네 가지
     * When: resolveText 호출
     * Then: 마지막, 긴 본문, 본문, null
     */
    @Test
    fun test_06_resolveTextPriority() = runTest {
        /** Given / When / Then **/
        assertEquals("마지막", NotificationRecordRules.resolveText("마지막", "긴 본문", "본문"))
        assertEquals("긴 본문", NotificationRecordRules.resolveText(null, "긴 본문", "본문"))
        assertEquals("본문", NotificationRecordRules.resolveText(null, null, "본문"))
        assertNull(NotificationRecordRules.resolveText(null, "", null))
    }

    private fun posted(
        snapshot: NotificationSnapshot = snapshot(),
        text: String? = "본문",
        messages: List<NotificationMessage> = emptyList(),
        lines: List<String> = emptyList(),
    ) = NotificationEvent.Posted(snapshot, "제목", text, "msg", postedWhen = 1_000L, messages, lines, eventTime = 9_000L)

    private fun removed(removalReason: RemovalReason) =
        NotificationEvent.Removed(snapshot(), removalReason, eventTime = 9_000L)

    private fun filter() = NotificationDuplicateFilter(startedAt = 0L)

    /**
     * 게시 이벤트가 알림 postTime의 게시 기록으로 변환되는지 검증
     *
     * Given: 게시 이벤트, 빈 중복 거르기
     * When: toRecords 호출
     * Then: postTime, 앱 이름, 제목, 본문, 카테고리를 담은 NotificationPostedRecord
     */
    @Test
    fun test_07_postedEventToRecord() = runTest {
        /** Given / When **/
        val records = NotificationRecordRules.toRecords(posted(), "com.black.app", { "${it}앱" }, filter())

        /** Then **/
        assertEquals(listOf(NotificationPostedRecord("key", "com.other", "com.other앱", 1_000L, "제목", "본문", "msg")), records)
    }

    /**
     * 제거 이벤트의 기록 시각이 콜백 시각인지 검증
     *
     * Given: eventTime 9000, postTime 1000인 CLICK 제거 이벤트
     * When: toRecords 호출
     * Then: time=9000인 NotificationRemovedRecord
     */
    @Test
    fun test_08_removedEventUsesEventTime() = runTest {
        /** Given / When **/
        val records = NotificationRecordRules.toRecords(removed(RemovalReason.CLICK), "com.black.app", { it }, filter())

        /** Then **/
        assertEquals(listOf(NotificationRemovedRecord("key", "com.other", 9_000L, RemovalReason.CLICK)), records)
    }

    /**
     * 기록 대상이 아니거나 중복인 게시 이벤트는 빈 목록인지 검증
     *
     * Given: 진행 중 알림, 같은 중복 거르기로 이미 기록한 알림
     * When: toRecords 호출
     * Then: 둘 다 빈 목록
     */
    @Test
    fun test_09_skippedOrDuplicateEventIsNull() = runTest {
        /** Given / When **/
        val duplicateFilter = filter()
        val ongoing = NotificationRecordRules.toRecords(
            posted(snapshot = snapshot(isOngoing = true)), "com.black.app", { it }, duplicateFilter,
        )
        NotificationRecordRules.toRecords(posted(), "com.black.app", { it }, duplicateFilter)
        val duplicate = NotificationRecordRules.toRecords(posted(), "com.black.app", { it }, duplicateFilter)

        /** Then **/
        assertEquals(emptyList<UsageLogRecord>(), ongoing)
        assertEquals(emptyList<UsageLogRecord>(), duplicate)
    }

    /**
     * 메시지 스타일 알림에서 모든 메시지의 시각과 문구를 오래된 순으로 읽는지 검증
     *
     * Given: 메시지 두 개인 메시지 스타일 알림, 일반 알림
     * When: messagesOf 호출
     * Then: 두 메시지(1000 첫 메시지, 2000 마지막 메시지), 일반 알림은 빈 목록
     */
    @Test
    fun test_10_messagesOfMessagingStyle() = runTest {
        /** Given **/
        val sender = Person.Builder().setName("보낸 사람").build()
        val messaging = NotificationCompat.Builder(context, CHANNEL_ID)
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName("나").build())
                    .addMessage("첫 메시지", 1_000L, sender)
                    .addMessage("마지막 메시지", 2_000L, sender),
            )
            .build()
        val plain = NotificationCompat.Builder(context, CHANNEL_ID).setContentText("본문").build()

        /** When **/
        val messages = NotificationRecordRules.messagesOf(messaging)
        val none = NotificationRecordRules.messagesOf(plain)

        /** Then **/
        assertEquals(listOf(NotificationMessage(1_000L, "첫 메시지"), NotificationMessage(2_000L, "마지막 메시지")), messages)
        assertEquals(emptyList<NotificationMessage>(), none)
    }

    /**
     * 메시지 스타일 읽기가 예외를 던지면 빈 목록으로 진행하는지 검증
     *
     * Given: 메시지 스타일 추출이 예외를 던지도록 모킹
     * When: messagesOf 호출
     * Then: 예외 없이 빈 목록
     */
    @Test
    fun test_11_messagesOfFailureIsEmpty() = runTest {
        /** Given **/
        mockkStatic(NotificationCompat.MessagingStyle::class)
        every { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(any()) } throws
            IllegalStateException("형식 오류")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID).setContentText("본문").build()

        /** When **/
        val messages = NotificationRecordRules.messagesOf(notification)

        /** Then **/
        assertEquals(emptyList<NotificationMessage>(), messages)
    }

    /**
     * 수집 켜짐을 이벤트마다 읽고, 꺼진 동안의 제거도 중복 판정 기억을 지우는지 검증
     *
     * Given: 켜짐에서 게시 하나를 저장한 뒤 수집을 끔
     * When: 같은 key 제거와 다른 내용 게시 처리, 다시 켠 뒤 처음과 같은 내용 게시 처리
     * Then: 꺼진 동안은 저장하지 않고, 다시 켠 뒤 같은 내용 게시는 중복으로 거르지 않고 저장
     */
    @Test
    fun test_12_processReadsCollectionEnabledPerEvent() = runTest {
        /** Given **/
        val filter = filter()
        val saved = mutableListOf<UsageLogRecord>()
        var enabled = true
        process(posted(), filter, { enabled }) { saved += it }
        enabled = false

        /** When **/
        process(removed(RemovalReason.DISMISS), filter, { enabled }) { saved += it }
        process(posted(text = "꺼진 동안 본문"), filter, { enabled }) { saved += it }
        enabled = true
        process(posted(), filter, { enabled }) { saved += it }

        /** Then **/
        assertEquals(listOf(postedRecord, postedRecord), saved)
    }

    /**
     * 저장하지 못한 게시는 기억을 지워 같은 내용의 재게시를 저장하는지 검증
     *
     * Given: 첫 호출만 예외를 던지는 저장 함수
     * When: 같은 게시를 두 번 처리
     * Then: 첫 처리는 저장 예외를 다시 던지고, 둘째 처리는 중복으로 거르지 않고 저장
     */
    @Test
    fun test_13_failedSaveForgetsContent() = runTest {
        /** Given **/
        val filter = filter()
        val saved = mutableListOf<UsageLogRecord>()
        var saveCount = 0
        val save: (List<UsageLogRecord>) -> Unit = { records ->
            saveCount++
            if (saveCount == 1) {
                throw IllegalStateException("저장 실패")
            }
            saved += records
        }

        /** When **/
        val failure = runCatching { process(posted(), filter, save = save) }.exceptionOrNull()
        process(posted(), filter, save = save)

        /** Then **/
        assertTrue(failure is IllegalStateException)
        assertEquals(listOf(postedRecord), saved)
    }

    /**
     * 메시지 스타일 게시가 아직 기록하지 않은 메시지마다 기록을 만들고, 문구 없는 메시지는 알림 본문을 쓰는지 검증
     *
     * Given: 메시지 m1을 기록한 중복 거르기
     * When: m1, 문구 m2, 문구 없는 m3을 담은 게시를 toRecords
     * Then: m2 문구 기록과 알림 본문 "사진" 기록 두 건
     */
    @Test
    fun test_14_messagingStyleRecordsEveryNewMessage() = runTest {
        /** Given **/
        val duplicateFilter = filter()
        val first = NotificationMessage(1_000L, "첫째")
        NotificationRecordRules.toRecords(posted(messages = listOf(first)), "com.black.app", { "${it}앱" }, duplicateFilter)
        val event = posted(text = "사진", messages = listOf(first, NotificationMessage(2_000L, "둘째"), NotificationMessage(3_000L, null)))

        /** When **/
        val records = NotificationRecordRules.toRecords(event, "com.black.app", { "${it}앱" }, duplicateFilter)

        /** Then **/
        assertEquals(
            listOf(
                NotificationPostedRecord("key", "com.other", "com.other앱", 1_000L, "제목", "둘째", "msg"),
                NotificationPostedRecord("key", "com.other", "com.other앱", 1_000L, "제목", "사진", "msg"),
            ),
            records,
        )
    }

    /**
     * InboxStyle 게시가 새 줄만 줄바꿈으로 이어 기록 하나를 만드는지 검증
     *
     * Given: 줄 A를 기록한 중복 거르기
     * When: 줄 A·B·C를 담은 게시를 toRecords
     * Then: 본문이 "B\nC"인 기록 한 건
     */
    @Test
    fun test_15_inboxStyleRecordsNewLines() = runTest {
        /** Given **/
        val duplicateFilter = filter()
        NotificationRecordRules.toRecords(posted(lines = listOf("A")), "com.black.app", { "${it}앱" }, duplicateFilter)

        /** When **/
        val records = NotificationRecordRules.toRecords(posted(lines = listOf("A", "B", "C")), "com.black.app", { "${it}앱" }, duplicateFilter)

        /** Then **/
        assertEquals(listOf(NotificationPostedRecord("key", "com.other", "com.other앱", 1_000L, "제목", "B\nC", "msg")), records)
    }

    /**
     * InboxStyle 알림의 비어 있지 않은 줄을 읽는지 검증
     *
     * Given: 줄 두 개인 InboxStyle 알림, 일반 알림
     * When: linesOf 호출
     * Then: 두 줄, 일반 알림은 빈 목록
     */
    @Test
    fun test_16_linesOfInboxStyle() = runTest {
        /** Given **/
        val inbox = NotificationCompat.Builder(context, CHANNEL_ID)
            .setStyle(NotificationCompat.InboxStyle().addLine("홍길동: 회의").addLine("김철수: 점심"))
            .build()
        val plain = NotificationCompat.Builder(context, CHANNEL_ID).setContentText("본문").build()

        /** When **/
        val lines = NotificationRecordRules.linesOf(inbox.extras)
        val none = NotificationRecordRules.linesOf(plain.extras)

        /** Then **/
        assertEquals(listOf("홍길동: 회의", "김철수: 점심"), lines)
        assertEquals(emptyList<String>(), none)
    }

    /**
     * 알림 접근이 다시 연결되면 마지막 확인 시각부터 연결 시각까지 알림·Wi-Fi 공백을 만드는지 검증
     *
     * Given: 마지막 확인 시각 1000, 확인 기록 없음(0), 연결 시각보다 늦은 확인 시각
     * When: 연결 시각 5000으로 listenerGap 호출
     * Then: GapRecord(1000, 5000, NOTIFICATION_LISTENER_STOPPED, [NOTIFICATION, WIFI]), 나머지는 null
     */
    @Test
    fun test_17_listenerGapFromLastAlive() = runTest {
        /** Given / When **/
        val gap = NotificationRecordRules.listenerGap(aliveAt = 1_000L, now = 5_000L)
        val neverAlive = NotificationRecordRules.listenerGap(aliveAt = 0L, now = 5_000L)
        val notBefore = NotificationRecordRules.listenerGap(aliveAt = 6_000L, now = 5_000L)

        /** Then **/
        assertEquals(
            GapRecord(1_000L, 5_000L, GapCause.NOTIFICATION_LISTENER_STOPPED, listOf(GapTarget.NOTIFICATION, GapTarget.WIFI)),
            gap,
        )
        assertNull(neverAlive)
        assertNull(notBefore)
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val postedRecord = NotificationPostedRecord("key", "com.other", "com.other앱", 1_000L, "제목", "본문", "msg")

    /** 실제 중복 거르기로 [NotificationRecordRules.process] 호출 */
    private suspend fun process(
        event: NotificationEvent,
        filter: NotificationDuplicateFilter,
        enabled: () -> Boolean = { true },
        save: (List<UsageLogRecord>) -> Unit,
    ) = NotificationRecordRules.process(event, "com.black.app", { "${it}앱" }, filter, { enabled() }, { save(it) })

    private companion object {
        const val CHANNEL_ID = "usage_log_test"
    }
}
