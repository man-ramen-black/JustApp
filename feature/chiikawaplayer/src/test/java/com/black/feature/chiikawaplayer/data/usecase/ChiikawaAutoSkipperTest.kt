package com.black.feature.chiikawaplayer.data.usecase

import com.black.core.system.MediaPlaybackState
import com.black.core.system.MediaSessionPlaybackController
import com.black.core.system.MediaSessionSnapshot
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ChiikawaAutoSkipper]가 재생 중인 먼작귀 영상이 있을 때만 감시해 엔딩에서 한 번 넘기는지 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ChiikawaAutoSkipperTest : BaseTest() {

    private val playbackController = mockk<MediaSessionPlaybackController>(relaxed = true)
    private val sessionChanges = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }
    private val settings = MutableStateFlow(ChiikawaPlayerSettings())

    private fun snapshot(
        title: String = "[전편공개]먼작귀(먼가 작고 귀여운 녀석) 160화_제목",
        state: MediaPlaybackState = MediaPlaybackState.PLAYING,
        positionMillis: Long = 90_000L,
    ) = MediaSessionSnapshot("key", title, 91_000L, positionMillis, state)

    /** 가상 시간(ms)을 시계로 쓰는 감시기 */
    private fun TestScope.createSkipper() = ChiikawaAutoSkipper(
        settings = settings,
        playbackController = playbackController,
        scope = backgroundScope,
        clock = { testScheduler.currentTime },
    ).also {
        every { playbackController.sessionChanges() } returns sessionChanges
    }

    /**
     * 꺼짐 상태 감시 안 함 검증
     *
     * Given: 설정이 꺼짐이고 엔딩 위치의 160화가 재생 중
     * When: 감시 시작 후 시간이 지남
     * Then: 상태를 읽지 않고 넘기지도 않음
     */
    @Test
    fun test_01_disabledDoesNotRead() = runTest {
        /** Given **/
        settings.value = ChiikawaPlayerSettings(enabled = false)
        every { playbackController.snapshot() } returns snapshot()
        val skipper = createSkipper()

        /** When **/
        skipper.start()
        advanceTimeBy(3_000)
        runCurrent()

        /** Then **/
        verify(exactly = 0) { playbackController.snapshot() }
        verify(exactly = 0) { playbackController.skipToNext() }
    }

    /**
     * 재생 아님·먼작귀 아님에서 감시 루프 중단 검증
     *
     * Given: 일시정지 상태, 이어서 제목에 먼작귀가 없는 재생 상태
     * When: 감시 시작 후 시간이 지남
     * Then: 넘기지 않고, 처음 한 번 읽은 뒤 시간이 지나도 읽는 횟수가 늘지 않음
     */
    @Test
    fun test_02_notPlayingOrNotChiikawaStopsLoop() = runTest {
        /** Given **/
        every { playbackController.snapshot() } returns snapshot(state = MediaPlaybackState.PAUSED)
        val skipper = createSkipper()

        /** When **/
        skipper.start()
        advanceTimeBy(3_000)
        runCurrent()
        every { playbackController.snapshot() } returns snapshot(title = "다른 영상")
        sessionChanges.emit(Unit)
        advanceTimeBy(3_000)
        runCurrent()

        /** Then **/
        verify(exactly = 2) { playbackController.snapshot() }
        verify(exactly = 0) { playbackController.skipToNext() }
    }

    /**
     * 엔딩 위치에서 한 번만 넘김 검증
     *
     * Given: 엔딩 위치에서 재생 중인 160화
     * When: 감시 시작 후 5초 안에 0.5초씩 계속 읽음
     * Then: skipToNext 1번
     */
    @Test
    fun test_03_skipsOnceAtEnding() = runTest {
        /** Given **/
        every { playbackController.snapshot() } returns snapshot()
        val skipper = createSkipper()

        /** When **/
        skipper.start()
        advanceTimeBy(5_900)
        runCurrent()

        /** Then **/
        verify(exactly = 1) { playbackController.skipToNext() }
    }

    /**
     * stop 뒤 감시 중단 검증
     *
     * Given: 일시정지로 한 번 읽은 뒤 stop
     * When: 세션 신호가 옴
     * Then: 상태를 더 읽지 않음
     */
    @Test
    fun test_04_stopIgnoresSessionSignals() = runTest {
        /** Given **/
        every { playbackController.snapshot() } returns snapshot(state = MediaPlaybackState.PAUSED)
        val skipper = createSkipper()
        skipper.start()
        runCurrent()
        skipper.stop()

        /** When **/
        sessionChanges.emit(Unit)
        advanceTimeBy(2_000)
        runCurrent()

        /** Then **/
        verify(exactly = 1) { playbackController.snapshot() }
    }

    /**
     * 읽기 예외 뒤 감시 지속 검증
     *
     * Given: 첫 읽기는 예외, 이후 엔딩 위치의 160화
     * When: 감시 시작 후 2초가 지남
     * Then: 수집이 끝나지 않고 다음 주기에 다시 읽어 skipToNext 1번
     */
    @Test
    fun test_05_snapshotFailureKeepsWatching() = runTest {
        /** Given **/
        every { playbackController.snapshot() } throws IllegalStateException("읽기 실패") andThen snapshot()
        val skipper = createSkipper()

        /** When **/
        skipper.start()
        advanceTimeBy(2_000)
        runCurrent()

        /** Then **/
        verify(exactly = 1) { playbackController.skipToNext() }
    }

    /**
     * 설정 수집 예외 시 프로세스 유지 검증
     *
     * Given: 설정 Flow가 예외를 던짐
     * When: 감시 시작
     * Then: 예외가 밖으로 나가지 않고 상태를 읽지 않으며, 다시 start하면 새로 시작함
     */
    @Test
    fun test_06_settingsFailureEndsJobWithoutCrash() = runTest {
        /** Given **/
        var failing = true
        val failingSettings = flow {
            if (failing) {
                throw IllegalStateException("설정 읽기 실패")
            }
            emit(ChiikawaPlayerSettings())
        }
        every { playbackController.snapshot() } returns snapshot()
        every { playbackController.sessionChanges() } returns sessionChanges
        val skipper = ChiikawaAutoSkipper(failingSettings, playbackController, backgroundScope) { testScheduler.currentTime }

        /** When **/
        skipper.start()
        runCurrent()
        failing = false
        skipper.start()
        advanceTimeBy(1_000)
        runCurrent()

        /** Then **/
        verify(exactly = 1) { playbackController.skipToNext() }
    }
}
