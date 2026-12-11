package com.black.feature.chiikawaplayer.data.usecase

import android.content.Context
import android.os.SystemClock
import com.black.core.system.MediaPlaybackState
import com.black.core.system.MediaSessionPlaybackController
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import com.black.feature.chiikawaplayer.data.ChiikawaPlayerRepository
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * 앱 공용 알림 리스너 안에서 YouTube(휴대폰·TV용 앱) 먼작귀 영상의 엔딩을 넘기는 감시기
 *
 * 알림 접근이 연결돼 있는 동안 리스너가 [start]하고, 세션 변화 신호가 올 때마다 재생 중인 먼작귀 영상이 있는지 보고
 * 그 동안만 [CHECK_INTERVAL]마다 상태를 읽어 [ChiikawaSkipPolicy]로 판단함.
 * 포그라운드 서비스 없이 리스너 프로세스에서 도는 근거는 시스템이 알림 리스너를 BIND_FOREGROUND_SERVICE로 연결해 두기 때문임.
 * 영상 제목은 로그에 남기지 않음.
 */
class ChiikawaAutoSkipper internal constructor(
    private val settings: Flow<ChiikawaPlayerSettings>,
    private val playbackController: MediaSessionPlaybackController,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {

    /** 알림 리스너 서비스가 [Factory]로 만드는 생성자이며, 서비스의 [scope]만 넘기고 나머지는 Hilt가 주입함 */
    @AssistedInject
    constructor(
        @ApplicationContext context: Context,
        repository: ChiikawaPlayerRepository,
        @Assisted scope: CoroutineScope,
    ) : this(
        settings = repository.settings,
        playbackController = MediaSessionPlaybackController(
            context,
            setOf(MediaSessionPlaybackController.YOUTUBE_PACKAGE, MediaSessionPlaybackController.YOUTUBE_TV_PACKAGE),
        ),
        scope = scope,
        clock = SystemClock::elapsedRealtime,
    )

    /** 서비스의 코루틴 범위로 감시기를 만드는 Hilt 팩토리 */
    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope): ChiikawaAutoSkipper
    }

    private val policy = ChiikawaSkipPolicy()
    private var job: Job? = null

    /** 감시 시작, 이미 돌고 있으면 무시 */
    fun start() {
        if (job?.isActive == true) {
            return
        }
        job = scope.launch {
            // 설정 읽기 오류 등으로 수집이 실패해도 리스너 범위에 예외 핸들러가 없어 프로세스가 죽지 않도록 잡음
            val result = runSuspendCatching {
                combine(settings, playbackController.sessionChanges()) { current, _ -> current }
                    .collectLatest { current ->
                        if (current.enabled) {
                            watchWhilePlaying(current.endingSeconds)
                        }
                    }
            }
            result.onFailure { Log.w("[ChiikawaAutoSkipper] 감시 중단: ${it::class.java.simpleName}") }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** 재생 중인 먼작귀 영상이 있는 동안 주기적으로 넘김 판단, 없으면 다음 세션 신호까지 멈춤 */
    private suspend fun watchWhilePlaying(endingSeconds: Int) {
        while (true) {
            val result = runSuspendCatching {
                val snapshot = playbackController.snapshot()
                if (snapshot == null || snapshot.state != MediaPlaybackState.PLAYING || !ChiikawaSkipPolicy.isChiikawa(snapshot.title)) {
                    return
                }
                if (policy.shouldSkip(snapshot, endingSeconds, clock())) {
                    playbackController.skipToNext()
                }
            }
            result.onFailure { Log.w("[ChiikawaAutoSkipper] 감시 실패: ${it::class.java.simpleName}") }
            delay(CHECK_INTERVAL)
        }
    }

    private companion object {
        val CHECK_INTERVAL = 500.milliseconds
    }
}
