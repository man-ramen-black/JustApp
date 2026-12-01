package com.black.feature.sleeproutine.data.usecase

import com.black.core.system.MediaPlaybackState
import com.black.core.util.Log
import com.black.feature.sleeproutine.model.SleepRoutineFailure
import com.black.feature.sleeproutine.model.SleepRoutineSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * 수면 루틴 단계 순서·대기·마무리 진행
 *
 * 기기 동작은 [SleepRoutineActions]로 받아 가상 시간 유닛 테스트로 검증.
 * YouTube는 재생 중일 때 홈 화면으로 가면 PIP로 바뀌므로 일시정지 후 홈 화면으로 보내고 다시 재생해 백그라운드 재생으로 전환.
 * 백그라운드 재생 전환 뒤 화면 끄기.
 * 이번 실행에서 방해 금지·수면 기록이 실패했거나 YouTube 재생을 확인하지 못했으면 화면을 끄지 않고 기기의 자동 꺼짐에 맡기며, 처음 띄운 실패 안내가 화면 끄기 시점까지 시간이 지나 사라져 있으므로 그 실패를 다시 알림
 *
 * 마무리 여부를 되돌리지 않아 세션 하나의 실행에만 쓰고, 실행마다 새로 만듦.
 *
 * @param session 진행할 세션(종료 시각, 마무리 때 방해 금지 끄기 여부)
 * @param onFailure 실패해 건너뛴 단계 알림(서비스의 토스트 안내)
 * @param clock 종료 시각과 비교하는 현재 시각(벽시계)
 */
class SleepRoutineRunner(
    private val actions: SleepRoutineActions,
    private val session: SleepRoutineSession,
    private val onFailure: (SleepRoutineFailure) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    companion object {
        /** 수면 기록 화면이 뜬 뒤 YouTube를 열기까지 대기, Tasker와 같은 3초 */
        val SLEEP_TO_YOUTUBE_DELAY = 3.seconds

        /**
         * 열기 전에 보던 영상이 지정 영상으로 바뀌기를 기다리는 제한 시간
         *
         * 바뀌기 전에 상태를 보면 이전 영상의 재생·일시정지를 지정 영상의 상태로 오인함.
         * 이전 영상이 지정 영상과 같으면 식별 값이 바뀌지 않아 이 시간을 다 기다린 뒤 진행하고, 줄이면 느린 기기에서 지정 영상을 불러오기 전에 진행함
         */
        val MEDIA_CHANGE_TIMEOUT = 10.seconds

        /** 지정 영상 재생 시작 제한 시간, 광고·느린 로딩으로 넘겨도 순서 진행 */
        val PLAYING_TIMEOUT = 20.seconds

        /**
         * 일시정지 반영 확인 제한 시간
         *
         * 재생 중인 채로 홈 화면에 가면 PIP로 바뀌므로 PAUSED를 확인한 뒤 홈 화면으로 감.
         * 줄이면 일시정지가 늦게 반영되는 기기에서 재생 중인 채로 홈 화면에 가 PIP로 남음
         */
        val PAUSED_TIMEOUT = 3.seconds

        /**
         * 홈 화면 이동 뒤 다시 재생하기까지 대기
         *
         * 홈 화면 전환 완료를 신호로 받지 않고 시간으로 추정함.
         * 줄이면 YouTube가 아직 앞에 있을 때 재생돼 홈 화면 전환과 함께 PIP로 바뀜
         */
        val AFTER_HOME_DELAY = 1.seconds

        /** 홈 화면 이동 뒤 재생 명령이 반영됐는지 확인하는 제한 시간, 넘기면 재생 명령을 한 번 더 보냄 */
        val RESUMED_TIMEOUT = 3.seconds
        val STATE_POLL_INTERVAL = 250.milliseconds

        /** 알림 접근이 없어 상태를 읽지 못할 때 재생 시작을 기다리는 고정 대기 */
        val FALLBACK_PLAYING_WAIT = 5.seconds

        /** 알림 접근이 없을 때 일시정지 뒤 홈 화면 이동까지 고정 대기 */
        val FALLBACK_PAUSED_WAIT = 1.seconds

        /** 벽시계 변경을 반영하도록 종료 대기를 나누는 최대 간격 */
        val MAX_WAIT_CHUNK = 60.seconds
    }

    private val finished = AtomicBoolean(false)

    /**
     * 마무리에서 YouTube 일시정지 여부
     *
     * 이번 실행에서 아무 앱도 열지 못했으면 false.
     * 알림 접근이 없으면 일시정지가 마지막으로 재생한 앱에 미디어 키를 보내, 열지 못한 실행에서는 다른 음악 앱을 멈추게 됨.
     * 기본 앱(브라우저 등)으로 연 경우는 그 앱의 재생을 멈추도록 일시정지함
     */
    private var pauseYoutubeOnFinish = true

    /**
     * 앱 실행 단계부터 종료 시각까지 진행한 뒤 마무리
     *
     * 이미 마무리한 러너면 아무것도 하지 않음.
     *
     * @param volumeLevel 맞출 미디어 볼륨 단계, null이면 볼륨을 바꾸지 않음
     */
    suspend fun start(youtubeUrl: String, volumeLevel: Int?) {
        if (finished.get()) {
            return
        }
        launchApps(youtubeUrl, volumeLevel)
        resume()
    }

    /**
     * 앱 실행 단계 없이 종료 시각까지 기다린 뒤 마무리
     *
     * 프로세스 정리 뒤 서비스가 다시 시작된 경우에 사용.
     */
    suspend fun resume() {
        if (finished.get()) {
            return
        }
        waitUntil(session.endTimeMillis)
        finish()
    }

    /**
     * YouTube 일시정지 후 방해 금지 끄기
     *
     * 시작 전부터 방해 금지가 켜져 있던 세션([SleepRoutineSession.disableDoNotDisturbOnFinish]가 false)은 방해 금지를 그대로 둠.
     *
     * 미리 종료와 종료 시각 도달이 겹쳐도 한 번만 실행하고, 한 단계가 실패해도 다음 단계 진행.
     *
     * 진행 중인 실행 단계를 멈추지 않으므로 미리 종료할 때는 호출자가 [start]·[resume] 코루틴을 먼저 취소한 뒤 그 코루틴과 같은 스레드에서 호출하는 것이 전제.
     * 취소하지 않으면 마무리 뒤 남은 실행 단계가 YouTube를 다시 재생하고, 다른 스레드에서 부르면 실행 중이던 단계와 마무리가 겹칠 수 있음
     */
    fun finish() {
        if (!finished.compareAndSet(false, true)) {
            return
        }
        if (pauseYoutubeOnFinish) {
            runStep { actions.pauseYoutube() }
        }
        if (session.disableDoNotDisturbOnFinish) {
            runStep { actions.disableDoNotDisturb() }
        }
    }

    private suspend fun launchApps(youtubeUrl: String, volumeLevel: Int?) {
        // 화면 끄기 직전에 다시 알릴 실패
        val launchFailures = mutableListOf<SleepRoutineFailure>()
        // 방해 금지 켜기
        if (runStep { actions.enableDoNotDisturb() } != true) {
            launchFailures += SleepRoutineFailure.DO_NOT_DISTURB
            reportFailure(SleepRoutineFailure.DO_NOT_DISTURB)
        }
        // 수면 기록 시작
        if (runStep { actions.startSleepTracking() } != true) {
            launchFailures += SleepRoutineFailure.SLEEP_TRACKING
            reportFailure(SleepRoutineFailure.SLEEP_TRACKING)
        }
        // 수면 기록 화면이 뜰 때까지 대기 뒤 볼륨 조정
        delay(SLEEP_TO_YOUTUBE_DELAY)
        if (volumeLevel != null) {
            runStep { actions.applyMediaVolume(volumeLevel) }
        }
        // 지정 영상으로 바뀌었는지 비교할 열기 전 영상
        val previousMediaKey = runStep { actions.youtubeMediaKey() }
        // YouTube 열기, YouTube 앱으로 열지 못하면 백그라운드 전환·화면 끄기 없이 종료 대기
        val openResult = runStep { actions.openYoutube(youtubeUrl) } ?: YoutubeOpenResult.NOT_OPENED
        if (openResult != YoutubeOpenResult.YOUTUBE_APP) {
            pauseYoutubeOnFinish = openResult == YoutubeOpenResult.OTHER_APP
            reportFailure(SleepRoutineFailure.YOUTUBE)
            return
        }
        // 백그라운드 재생 전환
        if (!moveYoutubeToBackground(previousMediaKey)) {
            launchFailures += SleepRoutineFailure.YOUTUBE
        }
        // 실패가 있으면 화면은 기기의 자동 꺼짐에 맡기고, 사라진 실패 안내를 다시 띄움
        if (launchFailures.isNotEmpty()) {
            launchFailures.forEach(::reportFailure)
            return
        }
        // 화면 끄기
        if (runStep { actions.requestScreenOff() } != true) {
            reportFailure(SleepRoutineFailure.SCREEN_OFF)
        }
    }

    /**
     * 일시정지 → 홈 화면 → 재생 순서로 PIP 없이 백그라운드 재생 전환
     *
     * 열기 전에 보던 영상([previousMediaKey])이 있으면 지정 영상으로 바뀐 뒤 상태를 봄.
     * 같은 영상이 일시정지 상태로 남아 있으면 URL을 다시 열어도 YouTube가 자동 재생하지 않으므로, PAUSED면 재생 명령을 먼저 보냄.
     * 세션이 없거나 버퍼링 중인 상태는 재생 시작을 그대로 기다림
     *
     * @return 홈 화면 이동 뒤 재생 중임을 확인했거나 알림 접근이 없어 확인할 수 없으면 true, 재생 명령을 다시 보내도 재생되지 않으면 false
     */
    private suspend fun moveYoutubeToBackground(previousMediaKey: String?): Boolean {
        if (runStep { actions.canObserveYoutube() } != true) {
            delay(FALLBACK_PLAYING_WAIT)
            runStep { actions.pauseYoutube() }
            delay(FALLBACK_PAUSED_WAIT)
            runStep { actions.goHome() }
            delay(AFTER_HOME_DELAY)
            runStep { actions.playYoutube() }
            return true
        }

        if (previousMediaKey != null) {
            awaitMediaChange(previousMediaKey)
        }
        if (runStep { actions.youtubePlaybackState() } == MediaPlaybackState.PAUSED) {
            runStep { actions.playYoutube() }
        }
        // 광고·느린 로딩으로 제한 시간 안에 재생 상태가 오지 않아도 순서 진행
        awaitYoutubeState(MediaPlaybackState.PLAYING, PLAYING_TIMEOUT)
        runStep { actions.pauseYoutube() }
        awaitYoutubeState(MediaPlaybackState.PAUSED, PAUSED_TIMEOUT)
        runStep { actions.goHome() }
        delay(AFTER_HOME_DELAY)
        runStep { actions.playYoutube() }
        if (awaitYoutubeState(MediaPlaybackState.PLAYING, RESUMED_TIMEOUT)) {
            return true
        }
        runStep { actions.playYoutube() }
        return awaitYoutubeState(MediaPlaybackState.PLAYING, RESUMED_TIMEOUT)
    }

    /** YouTube 영상 식별 값이 [previousMediaKey]와 달라질 때까지 [MEDIA_CHANGE_TIMEOUT] 동안 대기 */
    private suspend fun awaitMediaChange(previousMediaKey: String) {
        withTimeoutOrNull(MEDIA_CHANGE_TIMEOUT) {
            while (runStep { actions.youtubeMediaKey() } == previousMediaKey) {
                delay(STATE_POLL_INTERVAL)
            }
        }
    }

    /** YouTube 상태가 [expected]가 될 때까지 대기, 제한 시간을 넘기면 false */
    private suspend fun awaitYoutubeState(expected: MediaPlaybackState, timeout: Duration): Boolean =
        withTimeoutOrNull(timeout) {
            while (runStep { actions.youtubePlaybackState() } != expected) {
                delay(STATE_POLL_INTERVAL)
            }
            true
        } ?: false

    private suspend fun waitUntil(endTimeMillis: Long) {
        while (true) {
            val remainingMillis = endTimeMillis - clock()
            if (remainingMillis <= 0L) {
                return
            }
            delay(remainingMillis.milliseconds.coerceAtMost(MAX_WAIT_CHUNK))
        }
    }

    /** 실패 알림, 알림(토스트)이 예외를 던져도 루틴은 다음 단계 진행 */
    private fun reportFailure(failure: SleepRoutineFailure) {
        runStep { onFailure(failure) }
    }

    /**
     * 기기 동작 하나 실행, 예외는 기록하고 null을 반환해 다음 단계 진행
     *
     * [Exception]을 모두 잡아도 코루틴 취소를 삼키지 않는 것은 [block]이 일시 중단 함수가 아니라 그 안에서 취소 예외가 나지 않기 때문.
     * [block]에서 일시 중단 함수를 부르게 바꾸면 취소 예외를 다시 던지는 core `runSuspendCatching`으로 바꿔야 함
     */
    private fun <T> runStep(block: () -> T): T? = try {
        block()
    } catch (exception: Exception) {
        Log.e(exception)
        null
    }
}
