package com.black.feature.usagelog.data.usecase

import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [NotificationDuplicateFilter]의 같은 내용 재게시 판정, 메시지·줄 단위 새 내용 판정, 보관 상한 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class NotificationDuplicateFilterTest : BaseTest() {

    /**
     * 같은 key와 내용의 두 번째 호출이 중복인지 검증
     *
     * Given: 빈 필터
     * When: 같은 key, 제목, 본문으로 두 번 호출
     * Then: false, true
     */
    @Test
    fun test_01_sameContentSameKeyIsDuplicate() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)

        /** When / Then **/
        assertFalse(filter.isDuplicate("a", "제목", "본문", 1_000L))
        assertTrue(filter.isDuplicate("a", "제목", "본문", 1_000L))
    }

    /**
     * 본문이 바뀌면 중복이 아닌지 검증
     *
     * Given: 같은 key로 한 번 호출
     * When: 본문을 바꿔 호출
     * Then: false
     */
    @Test
    fun test_02_changedTextNotDuplicate() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        filter.isDuplicate("a", "제목", "본문", 1_000L)

        /** When / Then **/
        assertFalse(filter.isDuplicate("a", "제목", "바뀐 본문", 1_000L))
    }

    /**
     * 다른 key는 같은 내용이어도 중복이 아닌지 검증
     *
     * Given: key a로 한 번 호출
     * When: key b로 같은 내용 호출
     * Then: false
     */
    @Test
    fun test_03_otherKeyNotDuplicate() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        filter.isDuplicate("a", "제목", "본문", 1_000L)

        /** When / Then **/
        assertFalse(filter.isDuplicate("b", "제목", "본문", 1_000L))
    }

    /**
     * 상한을 넘으면 가장 오래된 항목부터 잊는지 검증
     *
     * Given: maxEntries=2, key a, b, c 순으로 호출
     * When: a를 같은 내용으로 다시 호출
     * Then: false
     */
    @Test
    fun test_04_evictsOldestBeyondMax() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L, maxEntries = 2)
        filter.isDuplicate("a", "제목", "본문", 1_000L)
        filter.isDuplicate("b", "제목", "본문", 1_000L)
        filter.isDuplicate("c", "제목", "본문", 1_000L)

        /** When / Then **/
        assertFalse(filter.isDuplicate("a", "제목", "본문", 1_000L))
    }

    /**
     * 잊은 key는 같은 내용이 다시 와도 중복이 아닌지 검증
     *
     * Given: key a로 한 번 호출 후 forgetContent("a")
     * When: 같은 내용으로 다시 호출
     * Then: false
     */
    @Test
    fun test_05_forgetAllowsSameContentAgain() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        filter.isDuplicate("a", "제목", "본문", 1_000L)
        filter.forgetContent("a")

        /** When / Then **/
        assertFalse(filter.isDuplicate("a", "제목", "본문", 1_000L))
    }

    /**
     * 같은 제목·본문이어도 알림 시각이 다르면 중복이 아니고, 같은 알림의 재게시는 중복인지 검증
     *
     * 고정 알림 id로 같은 금액을 다시 결제한 알림처럼 문구가 같은 새 알림을 거르지 않기 위함.
     *
     * Given: 알림 시각 1000으로 key a, 제목, 본문 호출
     * When: 알림 시각 2000으로 같은 key, 제목, 본문 호출 뒤 같은 값으로 다시 호출
     * Then: false, true
     */
    @Test
    fun test_06_differentPostedWhenNotDuplicate() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        filter.isDuplicate("a", "제목", "결제 10,000원", 1_000L)

        /** When **/
        val newNotification = filter.isDuplicate("a", "제목", "결제 10,000원", 2_000L)
        val repost = filter.isDuplicate("a", "제목", "결제 10,000원", 2_000L)

        /** Then **/
        assertFalse(newNotification)
        assertTrue(repost)
    }

    /**
     * 메시지 스타일 게시마다 아직 기록하지 않은 메시지만 돌려주는지 검증
     *
     * Given: 시작 시각 0, 메시지 m1 게시
     * When: m1·m2·m3을 담은 게시, 같은 게시 반복, 같은 문구의 새 메시지 m4를 더한 게시
     * Then: [m1], [m2, m3], [], [m4]
     */
    @Test
    fun test_07_newMessagesReturnsOnlyUnrecorded() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        val first = NotificationMessage(1_000L, "ㅇㅇ")
        val second = NotificationMessage(2_000L, "둘째")
        val third = NotificationMessage(3_000L, "셋째")
        val repeated = NotificationMessage(4_000L, "ㅇㅇ")
        val firstResult = filter.newMessages("a", listOf(first))

        /** When **/
        val batch = filter.newMessages("a", listOf(first, second, third))
        val repost = filter.newMessages("a", listOf(first, second, third))
        val withRepeatedText = filter.newMessages("a", listOf(second, third, repeated))

        /** Then **/
        assertEquals(listOf(first), firstResult)
        assertEquals(listOf(second, third), batch)
        assertEquals(emptyList<NotificationMessage>(), repost)
        assertEquals(listOf(repeated), withRepeatedText)
    }

    /**
     * 처음 보는 key의 메시지는 시작 시각 이후만 돌려주고, 없으면 마지막 메시지 하나를 돌려주는지 검증
     *
     * 기록기가 다시 시작된 뒤 대화 이력이 통째로 다시 기록되지 않게 하기 위함.
     *
     * Given: 시작 시각 5000
     * When: key a에 시각 1000·2000 메시지와 6000·7000 메시지 게시, key b에 1000·2000 메시지만 게시
     * Then: a는 6000·7000 메시지, b는 2000 메시지 하나
     */
    @Test
    fun test_08_firstSightingSkipsMessagesBeforeStart() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 5_000L)
        val old = listOf(NotificationMessage(1_000L, "옛 1"), NotificationMessage(2_000L, "옛 2"))
        val fresh = listOf(NotificationMessage(6_000L, "새 1"), NotificationMessage(7_000L, "새 2"))

        /** When **/
        val withFresh = filter.newMessages("a", old + fresh)
        val onlyOld = filter.newMessages("b", old)

        /** Then **/
        assertEquals(fresh, withFresh)
        assertEquals(listOf(old.last()), onlyOld)
    }

    /**
     * 제거 뒤에도 메시지 기억은 남고, 저장하지 못한 메시지는 다시 돌려주는지 검증
     *
     * Given: 메시지 m1·m2를 기록한 key a
     * When: forgetContent 뒤 같은 메시지 게시, forgetUnsaved(m2) 뒤 같은 메시지 게시
     * Then: 제거 뒤에는 없음, 저장 실패 뒤에는 m2
     */
    @Test
    fun test_09_removalKeepsMessagesButUnsavedAreForgotten() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        val messages = listOf(NotificationMessage(1_000L, "첫째"), NotificationMessage(2_000L, "둘째"))
        filter.newMessages("a", messages)

        /** When **/
        filter.forgetContent("a")
        val afterRemoval = filter.newMessages("a", messages)
        filter.forgetUnsaved("a", listOf(messages[1]))
        val afterFailure = filter.newMessages("a", messages)

        /** Then **/
        assertEquals(emptyList<NotificationMessage>(), afterRemoval)
        assertEquals(listOf(messages[1]), afterFailure)
    }

    /**
     * InboxStyle 줄은 새 줄만 돌려주고, 제거 뒤에는 같은 줄도 다시 돌려주는지 검증
     *
     * Given: 줄 A를 기록한 key a
     * When: A·B 게시, 같은 게시 반복, forgetContent 뒤 A 게시
     * Then: [B], [], [A]
     */
    @Test
    fun test_10_newLinesReturnsOnlyUnrecorded() = runTest {
        /** Given **/
        val filter = NotificationDuplicateFilter(startedAt = 0L)
        filter.newLines("a", listOf("A"))

        /** When **/
        val added = filter.newLines("a", listOf("A", "B"))
        val repost = filter.newLines("a", listOf("A", "B"))
        filter.forgetContent("a")
        val afterRemoval = filter.newLines("a", listOf("A"))

        /** Then **/
        assertEquals(listOf("B"), added)
        assertEquals(emptyList<String>(), repost)
        assertEquals(listOf("A"), afterRemoval)
    }
}
