package com.black.feature.sleeproutine.data.usecase

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import com.black.core.system.DoNotDisturbController
import com.black.core.system.MediaPlaybackState
import com.black.core.system.MediaSessionPlaybackController
import com.black.core.system.MediaVolumeController
import com.black.core.system.SystemActions
import com.black.core.util.Util
import java.util.UUID

/**
 * [SleepRoutineActions]의 실제 기기 동작 구현
 *
 * 서비스에서 수면 기록·YouTube·홈 화면을 띄우므로 Android 10 이상은 다른 앱 위에 표시 권한(백그라운드 실행 제한 예외)이 있어야 실제로 뜸.
 * 제한으로 막힌 실행은 예외 없이 무시되어 성공으로 반환되고, [SleepRoutineRunner]가 YouTube 재생 상태로 실패를 가림
 */
class SleepRoutineSystemActions(private val context: Context) : SleepRoutineActions {
    companion object {
        const val SLEEP_PACKAGE = "com.urbandroid.sleep"

        /** 수면 루틴이 영상을 열고 미디어 세션으로 재생·일시정지하는 YouTube 앱 */
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        /** Tasker SleepTracking Task가 수면 기록 시작에 쓰던 Sleep as Android Activity */
        const val SLEEP_TRACK_START_ACTIVITY = "com.urbandroid.sleep.SleepTrackStartHelperActivity"

        fun createSleepTrackingIntent(): Intent =
            Intent().setComponent(ComponentName(SLEEP_PACKAGE, SLEEP_TRACK_START_ACTIVITY))

        /**
         * [url]을 여는 인텐트 생성
         *
         * [packageName]이 null이면 기본 앱(브라우저 등)으로 열림.
         *
         * 대상 앱 태스크가 같은 인텐트(이전 수면 루틴이 연 같은 주소)로 만들어져 있으면 시스템이 태스크만 앞으로 가져오고 새 인텐트를 전달하지 않아, 백그라운드에서 보던 영상이 그대로 재생됨.
         * 그래서 만들 때마다 고유 식별자를 붙여 태스크의 인텐트와 다르게 만들고, 식별자가 없는 Android 10 미만은 기존 태스크를 비우고 새로 엶.
         * 태스크 비우기는 [Intent.FLAG_ACTIVITY_NEW_TASK]와 함께여야 동작해 직접 넣고, 패키지 없는 기본 앱 인텐트는 브라우저 태스크의 다른 탭을 지우지 않도록 비우지 않음
         */
        fun createYoutubeIntent(url: String, packageName: String?): Intent =
            Intent(Intent.ACTION_VIEW, url.trim().toUri()).apply {
                if (packageName != null) {
                    setPackage(packageName)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    identifier = UUID.randomUUID().toString()
                } else if (packageName != null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            }
    }

    private val doNotDisturbController = DoNotDisturbController(context)
    private val mediaVolumeController = MediaVolumeController(context)
    private val youtubePlaybackController = MediaSessionPlaybackController(context, YOUTUBE_PACKAGE)

    override fun enableDoNotDisturb(): Boolean = doNotDisturbController.enable()

    override fun disableDoNotDisturb() = doNotDisturbController.disable()

    /**
     * 수면 기록 시작
     *
     * Sleep as Android가 없으면 false
     */
    override fun startSleepTracking(): Boolean = Util.startActivitySafely(context, createSleepTrackingIntent())

    override fun applyMediaVolume(level: Int) = mediaVolumeController.apply(level)

    /**
     * [url]을 YouTube 앱으로 열기
     *
     * 앱이 없으면 기본 앱으로 열고 그것도 실패하면 [YoutubeOpenResult.NOT_OPENED].
     * 백그라운드 실행 제한으로 막힌 실행은 알 수 없어 연 것으로 반환
     */
    override fun openYoutube(url: String): YoutubeOpenResult = when {
        Util.startActivitySafely(context, createYoutubeIntent(url, YOUTUBE_PACKAGE)) -> YoutubeOpenResult.YOUTUBE_APP
        Util.startActivitySafely(context, createYoutubeIntent(url, null)) -> YoutubeOpenResult.OTHER_APP
        else -> YoutubeOpenResult.NOT_OPENED
    }

    /** 홈 화면 실행 결과는 다음 단계 진행에 쓰지 않아 무시 */
    override fun goHome() {
        SystemActions.goHome(context)
    }

    override fun canObserveYoutube(): Boolean = youtubePlaybackController.canObserve()

    override fun youtubePlaybackState(): MediaPlaybackState = youtubePlaybackController.playbackState()

    override fun youtubeMediaKey(): String? = youtubePlaybackController.mediaKey()

    override fun playYoutube() = youtubePlaybackController.play()

    override fun pauseYoutube() = youtubePlaybackController.pause()

    /**
     * 접근성 서비스의 화면 잠금 전역 동작으로 화면 끄기 요청
     *
     * 요청은 브로드캐스트라 서비스의 실행 결과를 받지 못하므로, 요청을 보낼 수 있는 상태면 true.
     * 접근성 서비스 연결이 끊겨 요청이 처리되지 않아도 기기의 자동 꺼짐이 화면을 끔
     */
    override fun requestScreenOff(): Boolean = SystemActions.requestLockScreen(context)
}
