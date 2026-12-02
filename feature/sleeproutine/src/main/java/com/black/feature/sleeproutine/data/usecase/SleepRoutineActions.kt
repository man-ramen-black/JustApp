package com.black.feature.sleeproutine.data.usecase

import com.black.core.system.MediaPlaybackState

/**
 * [SleepRoutineRunner]가 진행하는 기기 동작
 *
 * 서비스는 실제 시스템 호출 구현을, 유닛 테스트는 가짜 구현을 넘김
 */
interface SleepRoutineActions {
    /** 방해 금지 켜기, 접근 권한이 없어 켜지 못하면 false */
    fun enableDoNotDisturb(): Boolean

    fun disableDoNotDisturb()

    /** Sleep as Android 수면 기록 시작, 실행하지 못하면 false */
    fun startSleepTracking(): Boolean

    fun applyMediaVolume(level: Int)

    /** YouTube 앱으로 URL 열기, 앱이 없으면 기본 앱으로 열기 */
    fun openYoutube(url: String): YoutubeOpenResult

    fun goHome()

    /** 알림 접근이 허용돼 YouTube 재생 상태를 읽을 수 있는지 여부 */
    fun canObserveYoutube(): Boolean

    fun youtubePlaybackState(): MediaPlaybackState

    /** YouTube 세션이 띄운 영상의 식별 값, 영상이 바뀌었는지 비교에 사용하며 읽을 수 없으면 null */
    fun youtubeMediaKey(): String?

    fun playYoutube()

    fun pauseYoutube()

    /**
     * 접근성 서비스에 화면 끄기 요청
     *
     * 요청을 보냈는지만 뜻하고 화면이 실제로 꺼졌는지는 알 수 없음.
     * 접근성 서비스가 꺼져 있거나 API 28 미만이라 보내지 못하면 false
     */
    fun requestScreenOff(): Boolean
}

/** [SleepRoutineActions.openYoutube]가 URL을 연 앱 */
enum class YoutubeOpenResult {
    /** YouTube 앱 */
    YOUTUBE_APP,

    /** YouTube 앱이 없어 기본 앱(브라우저 등) */
    OTHER_APP,

    /** 열 수 있는 앱이 없음 */
    NOT_OPENED,
}
