package com.black.feature.chiikawaplayer.data.usecase

import com.black.core.system.MediaPlaybackState
import com.black.core.system.MediaSessionSnapshot
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ChiikawaSkipPolicy]의 회차 번호 읽기, 엔딩 경계, 이어 보기 중 중복·회차 아닌 영상 넘김 판단 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ChiikawaSkipPolicyTest : BaseTest() {

    private val policy = ChiikawaSkipPolicy()

    private fun snapshot(key: String, title: String, durationMillis: Long, positionMillis: Long) = MediaSessionSnapshot(
        mediaKey = key,
        title = title,
        durationMillis = durationMillis,
        positionMillis = positionMillis,
        state = MediaPlaybackState.PLAYING,
    )

    private fun episodeTitle(episode: Int) = "[전편공개]먼작귀(먼가 작고 귀여운 녀석) ${episode}화_제목"

    /** 영상을 처음 본 뒤 안정 시간이 지난 시각으로 같은 영상의 위치를 판단 */
    private fun judgeAfterSettle(episode: Int, durationMillis: Long, positionMillis: Long, startMillis: Long = 0L): Boolean {
        val key = "key$episode"
        policy.shouldSkip(snapshot(key, episodeTitle(episode), durationMillis, 0L), 30, startMillis)
        return policy.shouldSkip(snapshot(key, episodeTitle(episode), durationMillis, positionMillis), 30, startMillis + 2_000L)
    }

    /**
     * 제목에서 회차 번호 읽기 검증
     *
     * Given: 재생목록의 회차 제목 2종(공백 있음·없음)과 회차 아닌 제목 2종
     * When: 회차 번호 조회
     * Then: 회차는 번호, 회차 아닌 제목은 null
     */
    @Test
    fun test_01_episodeNumberReadsTitles() = runTest {
        /** Given / When / Then **/
        assertEquals(1, ChiikawaSkipPolicy.episodeNumber("[전편공개]먼작귀(먼가 작고 귀여운 녀석) 1화_단단한 푸딩, 핫케이크"))
        assertEquals(214, ChiikawaSkipPolicy.episodeNumber("[전편공개]먼작귀(먼가 작고 귀여운 녀석)214화_제목"))
        assertNull(ChiikawaSkipPolicy.episodeNumber("『먼작귀』 화제의 곡! 혼잣말_1시간 ver."))
        assertNull(ChiikawaSkipPolicy.episodeNumber("먼가 작고 귀여운 녀석(먼작귀) 성우 인터뷰 공개!!"))
    }

    /**
     * 먼작귀 제목 판별 검증
     *
     * Given: 먼작귀가 든 제목, 없는 제목, null
     * When: 판별
     * Then: 든 제목만 true
     */
    @Test
    fun test_02_isChiikawaChecksKeyword() = runTest {
        /** Given / When / Then **/
        assertTrue(ChiikawaSkipPolicy.isChiikawa("먼가 작고 귀여운 녀석(먼작귀) 성우 인터뷰 공개!!"))
        assertFalse(ChiikawaSkipPolicy.isChiikawa("다른 영상"))
        assertFalse(ChiikawaSkipPolicy.isChiikawa(null))
    }

    /**
     * 160화 엔딩 경계 검증
     *
     * Given: 길이 91_000인 160화(끝 화면 없음)
     * When: 위치 60_000과 61_000 판단
     * Then: 60_000은 false, 61_000(끝에서 30초)은 true
     */
    @Test
    fun test_03_episode160SkipsAtThirtySecondsBeforeEnd() = runTest {
        /** Given / When / Then **/
        assertFalse(judgeAfterSettle(160, 91_000L, 60_000L))
        assertTrue(policy.shouldSkip(snapshot("key160", episodeTitle(160), 91_000L, 61_000L), 30, 2_500L))
    }

    /**
     * 161화 엔딩 경계 검증
     *
     * Given: 길이 95_000인 161화(끝 화면 5초)
     * When: 위치 59_000과 60_000 판단
     * Then: 59_000은 false, 60_000(끝에서 35초)은 true
     */
    @Test
    fun test_04_episode161SkipsAtThirtyFiveSecondsBeforeEnd() = runTest {
        /** Given / When / Then **/
        assertFalse(judgeAfterSettle(161, 95_000L, 59_000L))
        assertTrue(policy.shouldSkip(snapshot("key161", episodeTitle(161), 95_000L, 60_000L), 30, 2_500L))
    }

    /**
     * 영상 변경 직후 첫 스냅샷 무시 검증
     *
     * Given: 새 영상의 첫 스냅샷 위치가 끝(이전 영상 위치가 남은 상태)
     * When: 1초 안과 1초 뒤에 판단
     * Then: 1초 안은 false, 1초 뒤는 true
     */
    @Test
    fun test_05_firstSnapshotOfNewVideoIsIgnoredForOneSecond() = runTest {
        /** Given / When / Then **/
        val atEnd = snapshot("key160", episodeTitle(160), 91_000L, 90_000L)
        assertFalse(policy.shouldSkip(atEnd, 30, 0L))
        assertFalse(policy.shouldSkip(atEnd, 30, 999L))
        assertTrue(policy.shouldSkip(atEnd, 30, 1_000L))
    }

    /**
     * 넘김 뒤 재전송 간격 검증
     *
     * Given: 엔딩을 넘긴 뒤 같은 영상이 계속 끝 위치
     * When: 5초 안과 5초 뒤에 판단
     * Then: 5초 안은 false, 5초 뒤는 true
     */
    @Test
    fun test_06_resendsOnlyAfterFiveSeconds() = runTest {
        /** Given **/
        val atEnd = snapshot("key160", episodeTitle(160), 91_000L, 90_000L)
        policy.shouldSkip(atEnd, 30, 0L)
        assertTrue(policy.shouldSkip(atEnd, 30, 1_000L))

        /** When / Then **/
        assertFalse(policy.shouldSkip(atEnd, 30, 1_500L))
        assertFalse(policy.shouldSkip(atEnd, 30, 5_999L))
        assertTrue(policy.shouldSkip(atEnd, 30, 6_000L))
    }

    /**
     * 짧은 길이·엔딩 길이 0 검증
     *
     * Given: 길이 59_999인 회차 영상과 엔딩 길이 0
     * When: 끝 위치에서 판단
     * Then: 둘 다 false
     */
    @Test
    fun test_07_shortDurationAndZeroEndingNeverSkip() = runTest {
        /** Given / When / Then **/
        val short = snapshot("short", episodeTitle(5), 59_999L, 59_000L)
        policy.shouldSkip(short, 30, 0L)
        assertFalse(policy.shouldSkip(short, 30, 2_000L))

        val normal = snapshot("normal", episodeTitle(6), 91_000L, 90_000L)
        policy.shouldSkip(normal, 0, 0L)
        assertFalse(policy.shouldSkip(normal, 0, 2_000L))
    }

    /**
     * 직접 고른 회차 아닌 영상 유지 검증
     *
     * Given: 사용자가 직접 튼 혼잣말 1시간 영상
     * When: 끝 위치에서 판단
     * Then: false
     */
    @Test
    fun test_08_directlyChosenNonEpisodeIsNotSkipped() = runTest {
        /** Given / When / Then **/
        val loop = snapshot("loop", "『먼작귀』 화제의 곡! 혼잣말_1시간 ver.", 3_600_000L, 3_599_000L)
        assertFalse(policy.shouldSkip(loop, 30, 0L))
        assertFalse(policy.shouldSkip(loop, 30, 2_000L))
    }

    /**
     * 재생목록 중복 회차 넘김 검증
     *
     * Given: 156화 엔딩을 넘긴 뒤 3초 만에 155화로 바뀜
     * When: 155화, 156화, 157화 첫 스냅샷 판단
     * Then: 155화와 156화는 true, 157화는 false
     */
    @Test
    fun test_09_duplicateEpisodesAfterAutoAdvanceAreSkipped() = runTest {
        /** Given **/
        val ending156 = snapshot("k156", episodeTitle(156), 91_000L, 90_000L)
        policy.shouldSkip(ending156, 30, 0L)
        assertTrue(policy.shouldSkip(ending156, 30, 1_000L))

        /** When / Then **/
        assertTrue(policy.shouldSkip(snapshot("k155b", episodeTitle(155), 91_000L, 0L), 30, 4_000L))
        assertTrue(policy.shouldSkip(snapshot("k156b", episodeTitle(156), 91_000L, 0L), 30, 5_000L))
        assertFalse(policy.shouldSkip(snapshot("k157", episodeTitle(157), 91_000L, 0L), 30, 6_000L))
    }

    /**
     * 자동 이어 튼 회차 아닌 영상 넘김 검증
     *
     * Given: 엔딩을 넘긴 뒤 3초 만에 성우 인터뷰 영상으로 바뀜
     * When: 첫 스냅샷 판단
     * Then: true
     */
    @Test
    fun test_10_nonEpisodeAfterAutoAdvanceIsSkipped() = runTest {
        /** Given **/
        val ending = snapshot("k92", episodeTitle(91), 91_000L, 90_000L)
        policy.shouldSkip(ending, 30, 0L)
        assertTrue(policy.shouldSkip(ending, 30, 1_000L))

        /** When / Then **/
        val interview = snapshot("interview", "먼가 작고 귀여운 녀석(먼작귀) 성우 인터뷰 공개!!", 120_000L, 0L)
        assertTrue(policy.shouldSkip(interview, 30, 4_000L))
    }

    /**
     * 90초 뒤 직접 고른 지난 회차 유지 검증
     *
     * Given: 156화 엔딩을 넘긴 뒤 90초가 넘어 155화로 바뀜
     * When: 155화 판단, 155화 엔딩을 넘긴 직후 156화 판단
     * Then: 155화는 false(직접 고른 영상으로 보고 기준을 155로 재설정), 이어 튼 156화도 false(155보다 큰 회차)
     */
    @Test
    fun test_11_pastEpisodeChosenLaterIsNotSkipped() = runTest {
        /** Given **/
        val ending156 = snapshot("k156", episodeTitle(156), 91_000L, 90_000L)
        policy.shouldSkip(ending156, 30, 0L)
        assertTrue(policy.shouldSkip(ending156, 30, 1_000L))

        /** When / Then **/
        assertFalse(policy.shouldSkip(snapshot("k155", episodeTitle(155), 91_000L, 0L), 30, 92_000L))
        assertTrue(policy.shouldSkip(snapshot("k155", episodeTitle(155), 91_000L, 90_000L), 30, 94_000L))
        assertFalse(policy.shouldSkip(snapshot("k156c", episodeTitle(156), 91_000L, 0L), 30, 95_000L))
    }

    /**
     * 같은 제목의 메타데이터 갱신을 새 영상으로 보지 않음 검증
     *
     * Given: 길이 0인 160화 첫 스냅샷 뒤 같은 제목에 mediaKey와 길이만 바뀐 스냅샷
     * When: 첫 스냅샷 2초 뒤 끝 위치에서 판단
     * Then: true(안정 시간이 다시 시작되지 않음)
     */
    @Test
    fun test_12_sameTitleWithChangedKeyIsNotNewVideo() = runTest {
        /** Given **/
        policy.shouldSkip(snapshot("size6", episodeTitle(160), 0L, 0L), 30, 0L)

        /** When / Then **/
        assertTrue(policy.shouldSkip(snapshot("size7", episodeTitle(160), 91_000L, 90_000L), 30, 2_000L))
    }

    /**
     * 자동 이어 튼 영상의 메타데이터 갱신 뒤에도 넘기지 않음 검증
     *
     * Given: 156화 엔딩을 넘긴 뒤 157화가 mediaKey만 바뀌어 두 번 들어옴
     * When: 두 스냅샷 판단
     * Then: 둘 다 false
     */
    @Test
    fun test_13_metadataRefreshOfAutoAdvancedEpisodeIsNotSkipped() = runTest {
        /** Given **/
        val ending156 = snapshot("k156", episodeTitle(156), 91_000L, 90_000L)
        policy.shouldSkip(ending156, 30, 0L)
        assertTrue(policy.shouldSkip(ending156, 30, 1_000L))

        /** When / Then **/
        assertFalse(policy.shouldSkip(snapshot("size6", episodeTitle(157), 91_000L, 0L), 30, 4_000L))
        assertFalse(policy.shouldSkip(snapshot("size7", episodeTitle(157), 91_000L, 0L), 30, 6_000L))
    }

    /**
     * 광고로 늦게 처음 본 중복 회차 넘김 검증
     *
     * Given: 156화 엔딩을 넘긴 뒤 광고로 30초 늦게 155화를 처음 봄
     * When: 155화 판단
     * Then: true
     */
    @Test
    fun test_14_duplicateEpisodeSeenLateAfterAdIsSkipped() = runTest {
        /** Given **/
        val ending156 = snapshot("k156", episodeTitle(156), 91_000L, 90_000L)
        policy.shouldSkip(ending156, 30, 0L)
        assertTrue(policy.shouldSkip(ending156, 30, 1_000L))

        /** When / Then **/
        assertTrue(policy.shouldSkip(snapshot("k155", episodeTitle(155), 91_000L, 0L), 30, 31_000L))
    }

    /**
     * 자동 이어짐 표시 소진 뒤 직접 고른 영상 유지 검증
     *
     * Given: 156화 엔딩을 넘긴 뒤 157화를 이어 본 다음 사용자가 155화를 직접 고름
     * When: 155화 판단
     * Then: false
     */
    @Test
    fun test_15_videoAfterConsumedAutoAdvanceIsChosenByUser() = runTest {
        /** Given **/
        val ending156 = snapshot("k156", episodeTitle(156), 91_000L, 90_000L)
        policy.shouldSkip(ending156, 30, 0L)
        assertTrue(policy.shouldSkip(ending156, 30, 1_000L))
        assertFalse(policy.shouldSkip(snapshot("k157", episodeTitle(157), 91_000L, 0L), 30, 4_000L))

        /** When / Then **/
        assertFalse(policy.shouldSkip(snapshot("k155", episodeTitle(155), 91_000L, 0L), 30, 8_000L))
    }

    /**
     * 넘김 뒤 90초 경계 검증
     *
     * Given: 156화 엔딩을 넘긴 뒤 정확히 90초 뒤에 155화를 처음 봄
     * When: 155화 판단
     * Then: true(90초 이내라 자동 이어짐)
     */
    @Test
    fun test_16_autoAdvanceWindowIncludesNinetySeconds() = runTest {
        /** Given **/
        val ending156 = snapshot("k156", episodeTitle(156), 91_000L, 90_000L)
        policy.shouldSkip(ending156, 30, 0L)
        assertTrue(policy.shouldSkip(ending156, 30, 1_000L))

        /** When / Then **/
        assertTrue(policy.shouldSkip(snapshot("k155", episodeTitle(155), 91_000L, 0L), 30, 91_000L))
    }

    /**
     * 넘기지 못한 회차 영상 재전송 검증
     *
     * Given: 다음 영상이 없어 넘김이 무시돼 같은 영상이 남음
     * When: 5초 간격으로 판단
     * Then: 5초마다 true
     */
    @Test
    fun test_17_unskippableEpisodeResendsEveryFiveSeconds() = runTest {
        /** Given **/
        val atEnd = snapshot("last", episodeTitle(277), 95_000L, 92_000L)
        policy.shouldSkip(atEnd, 30, 0L)

        /** When / Then **/
        assertTrue(policy.shouldSkip(atEnd, 30, 1_000L))
        assertFalse(policy.shouldSkip(atEnd, 30, 3_000L))
        assertTrue(policy.shouldSkip(atEnd, 30, 6_000L))
        assertTrue(policy.shouldSkip(atEnd, 30, 11_000L))
    }
}
