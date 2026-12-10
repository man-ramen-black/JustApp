package com.black.feature.chiikawaplayer.model

/** 치이카와 자동재생 설정 */
data class ChiikawaPlayerSettings(
    /** 자동 건너뛰기 켜짐 여부, 제목에 먼작귀가 없는 영상은 켜져 있어도 건드리지 않아 기본값이 켜짐 */
    val enabled: Boolean = true,
    /** 엔딩 노래 길이(초), 0이면 엔딩을 넘기지 않음 */
    val endingSeconds: Int = DEFAULT_ENDING_SECONDS,
) {
    companion object {
        /** 애니박스 먼작귀 회차 크레딧 길이, 2026-12-10 회차 20편을 직접 재서 모두 30초 */
        const val DEFAULT_ENDING_SECONDS = 30
        val ENDING_SECONDS_RANGE = 0..120
    }
}
