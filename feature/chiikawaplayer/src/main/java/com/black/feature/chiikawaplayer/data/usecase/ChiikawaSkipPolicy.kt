package com.black.feature.chiikawaplayer.data.usecase

import com.black.core.system.MediaSessionSnapshot

/**
 * 애니박스 먼작귀 영상의 넘김 판단과 이어 보기 상태
 *
 * 회차 영상은 끝의 엔딩 노래 구간에 닿으면 넘기고, 161화부터는 엔딩 뒤에 붙은 무음 끝 화면도 함께 넘김.
 * 엔딩·통째 넘김을 보낸 뒤 정책이 처음 보는 새 영상(넘김 뒤 [AUTO_ADVANCE_EXPIRE_MILLIS] 안)은 YouTube가 이어 튼 영상으로 보고,
 * 그 영상이 회차가 아니거나 이어 보기 중 본 가장 큰 회차 이하이면(재생목록의 155·156화 중복 항목) 그 영상도 넘김.
 * 이어 튼 영상을 한 번 보면 그 표시는 소진되고, 소진 뒤나 만료 뒤에 바뀐 영상은 사용자가 직접 고른 영상으로 보아
 * 엔딩만 넘기고 이어 보기 기준을 그 영상으로 다시 잡음.
 * 영상은 제목으로 식별함(같은 영상의 메타데이터 갱신으로 mediaKey나 길이가 바뀌어도 새 영상이 아님).
 * 상태를 가지므로 감시기 하나에 하나씩 씀. 시각은 [android.os.SystemClock.elapsedRealtime] 기준 ms를 받음.
 */
class ChiikawaSkipPolicy {
    private var currentVideoId: String? = null
    private var currentSeenAtMillis = 0L
    private var highestEpisode: Int? = null
    private var lastSkipAtMillis: Long? = null

    /** 넘김을 보낸 뒤 아직 새 영상을 보지 못해, 다음에 처음 보는 영상이 자동으로 이어 튼 영상인 상태 */
    private var awaitingAutoAdvance = false

    /** 현재 영상을 엔딩과 관계없이 통째로 넘길지 여부(자동으로 이어 튼 중복·회차 아닌 영상) */
    private var skipWholeVideo = false

    /** [snapshot]을 넘겨야 하면 true, true를 돌려주면 넘김을 보낸 것으로 기록 */
    fun shouldSkip(snapshot: MediaSessionSnapshot, endingSeconds: Int, nowMillis: Long): Boolean {
        val episode = episodeNumber(snapshot.title)
        // 영상이 바뀌면 자동으로 이어 튼 영상인지 가려 이어 보기 상태 갱신(표시는 새 영상을 처음 본 이 순간 소진)
        val videoId = snapshot.title ?: snapshot.mediaKey
        if (videoId != currentVideoId) {
            currentVideoId = videoId
            currentSeenAtMillis = nowMillis
            val skippedAt = lastSkipAtMillis
            val autoAdvanced = awaitingAutoAdvance && skippedAt != null && nowMillis - skippedAt <= AUTO_ADVANCE_EXPIRE_MILLIS
            awaitingAutoAdvance = false
            val highest = highestEpisode
            skipWholeVideo = autoAdvanced && (episode == null || (highest != null && episode <= highest))
            if (!skipWholeVideo) {
                highestEpisode = if (autoAdvanced) maxOf(episode ?: 0, highest ?: 0) else episode
            }
            if (skipWholeVideo) {
                return recordSkip(nowMillis)
            }
        }
        // 넘김을 보낸 뒤에는 영상이 바뀌는 동안 남은 이전 위치로 다시 넘기지 않도록 간격 유지
        val skippedAt = lastSkipAtMillis
        if (skippedAt != null && nowMillis - skippedAt < RESEND_INTERVAL_MILLIS) {
            return false
        }
        if (skipWholeVideo) {
            return recordSkip(nowMillis)
        }
        return isInEnding(snapshot, episode, endingSeconds, nowMillis) && recordSkip(nowMillis)
    }

    private fun isInEnding(snapshot: MediaSessionSnapshot, episode: Int?, endingSeconds: Int, nowMillis: Long): Boolean {
        if (episode == null || endingSeconds <= 0 || snapshot.durationMillis < MIN_EPISODE_DURATION_MILLIS) {
            return false
        }
        // 영상이 바뀐 직후의 첫 스냅샷은 이전 영상의 위치가 남아 있을 수 있음
        if (nowMillis - currentSeenAtMillis < NEW_VIDEO_SETTLE_MILLIS) {
            return false
        }
        val endScreenMillis = if (episode >= END_SCREEN_FIRST_EPISODE) END_SCREEN_MILLIS else 0L
        val skipFromMillis = snapshot.durationMillis - endingSeconds * 1_000L - endScreenMillis
        return snapshot.positionMillis >= skipFromMillis
    }

    private fun recordSkip(nowMillis: Long): Boolean {
        lastSkipAtMillis = nowMillis
        awaitingAutoAdvance = true
        return true
    }

    companion object {
        /** 엔딩 뒤 무음 끝 화면 5초가 붙기 시작한 회차, 2026-12-10 회차 20편을 직접 재서 160화까지 없고 161화부터 있음 */
        const val END_SCREEN_FIRST_EPISODE = 161
        const val END_SCREEN_MILLIS = 5_000L

        /** 광고 길이를 영상 길이로 알리는 경우 대비, 회차 영상은 모두 85초 이상 */
        const val MIN_EPISODE_DURATION_MILLIS = 60_000L

        const val RESEND_INTERVAL_MILLIS = 5_000L

        /** 넘김 뒤 이 시간이 지나 처음 보는 영상은 직접 고른 영상으로 봄(넘김 뒤 광고 여러 개가 붙는 경우 대비) */
        const val AUTO_ADVANCE_EXPIRE_MILLIS = 90_000L
        const val NEW_VIDEO_SETTLE_MILLIS = 1_000L

        private const val CHIIKAWA_KEYWORD = "먼작귀"
        private val EPISODE_PATTERN = Regex("""(\d+)화""")

        /** 애니박스 먼작귀 영상 여부, 이 기능은 제목에 먼작귀가 있는 영상만 건드림 */
        fun isChiikawa(title: String?): Boolean = title?.contains(CHIIKAWA_KEYWORD) == true

        /** 제목의 `N화`에서 읽은 회차 번호, `화제의 곡`처럼 숫자 없는 `화`는 회차로 보지 않음 */
        fun episodeNumber(title: String?): Int? =
            title?.let { EPISODE_PATTERN.find(it) }?.groupValues?.get(1)?.toIntOrNull()
    }
}
