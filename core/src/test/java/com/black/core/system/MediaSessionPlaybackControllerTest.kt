package com.black.core.system

import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** [MediaSessionPlaybackController]의 재생 상태 변환, 미디어 식별 값, 재생·일시정지 경로(세션 제어·미디어 키) 검증 */
@Config(sdk = [34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class MediaSessionPlaybackControllerTest : BaseTest() {

    private lateinit var realContext: Context
    private lateinit var audioManager: AudioManager
    private lateinit var sessionManager: MediaSessionManager
    private lateinit var context: Context
    private lateinit var controller: MediaSessionPlaybackController

    /** snapshot의 현재 위치 계산에 쓰는 가짜 시계 */
    private var clockMillis = 0L

    /** 앱 모듈이 선언하는 알림 리스너를 core 테스트에서 대신 등록한 컴포넌트 */
    private lateinit var listenerService: ComponentName

    @Before
    fun setupController() {
        realContext = RuntimeEnvironment.getApplication()
        // 컨트롤러가 생성 시 매니페스트 선언으로 리스너를 찾으므로 생성 전에 등록
        listenerService = ComponentName(realContext.packageName, "${realContext.packageName}.TestNotificationListenerService")
        shadowOf(realContext.packageManager).apply {
            addServiceIfNotPresent(listenerService)
            addIntentFilterForService(listenerService, IntentFilter(NotificationListenerService.SERVICE_INTERFACE))
        }
        audioManager = mockk(relaxed = true)
        sessionManager = mockk()
        every { sessionManager.getActiveSessions(any()) } returns emptyList()
        context = mockk {
            every { packageName } returns realContext.packageName
            every { contentResolver } returns realContext.contentResolver
            every { packageManager } returns realContext.packageManager
            every { getSystemService(Context.AUDIO_SERVICE) } returns audioManager
            every { getSystemService(Context.MEDIA_SESSION_SERVICE) } returns sessionManager
        }
        controller = createController()
    }

    /** 시계를 [clockMillis]로 고정한 컨트롤러 */
    private fun createController() =
        MediaSessionPlaybackController(context, TARGET_PACKAGE, elapsedRealtime = { clockMillis })

    private fun setNotificationAccess(granted: Boolean) {
        val value = if (granted) {
            listenerService.flattenToString()
        } else {
            null
        }
        Settings.Secure.putString(realContext.contentResolver, "enabled_notification_listeners", value)
    }

    /** transportControls 호출 중 바인더 메서드 이름 기록(세션 컨트롤러 인터페이스가 숨김 API라 프록시로 대신함) */
    private val binderCalls = mutableMapOf<MediaController, MutableList<String>>()

    /**
     * 실제 [MediaController] 생성
     *
     * 최종 클래스라 MockK로 대신할 수 없어, Robolectric 쉐도우로 패키지·재생 상태를 정하고 바인더는 호출 기록 프록시로 둠
     */
    private fun session(playbackStateValue: Int?, packageName: String = TARGET_PACKAGE): MediaController {
        val calls = mutableListOf<String>()
        val binderInterface = Class.forName("android.media.session.ISessionController")
        val binder = Proxy.newProxyInstance(binderInterface.classLoader, arrayOf(binderInterface)) { _, method, _ ->
            calls.add(method.name)
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                else -> null
            }
        }
        val token = MediaSession.Token::class.java
            .getDeclaredConstructor(Integer.TYPE, binderInterface)
            .apply { isAccessible = true }
            .newInstance(0, binder)
        val controller = MediaController(realContext, token)
        shadowOf(controller).setPackageName(packageName)
        playbackStateValue?.let { shadowOf(controller).setPlaybackState(PlaybackState.Builder().setState(it, 0L, 1f).build()) }
        binderCalls[controller] = calls
        return controller
    }

    private fun callsOf(controller: MediaController): List<String> = binderCalls.getValue(controller)

    /**
     * 재생 상태가 PlaybackState 값별로 변환되는지 검증
     *
     * Given: 알림 접근 허용, 대상 앱 세션의 상태가 PLAYING·PAUSED·STOPPED·BUFFERING으로 바뀜
     * When: 상태마다 playbackState 호출
     * Then: PLAYING, PAUSED, PAUSED, OTHER
     */
    @Test
    fun test_01_playbackStateConversion() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val states = listOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_PAUSED,
            PlaybackState.STATE_STOPPED,
            PlaybackState.STATE_BUFFERING,
        )

        /** When **/
        val results = states.map { state ->
            every { sessionManager.getActiveSessions(any()) } returns listOf(session(state))
            controller.playbackState()
        }

        /** Then **/
        assertEquals(
            listOf(
                MediaPlaybackState.PLAYING,
                MediaPlaybackState.PAUSED,
                MediaPlaybackState.PAUSED,
                MediaPlaybackState.OTHER,
            ),
            results,
        )
    }

    /**
     * 대상 앱 세션이 없거나 알림 접근이 없으면 OTHER인지 검증
     *
     * Given: 알림 접근 허용에 다른 앱 세션만 있음, 알림 접근 해제
     * When: 각 상태에서 playbackState 호출
     * Then: 둘 다 OTHER, canObserve는 허용 시 true, 해제 시 false
     */
    @Test
    fun test_02_playbackStateOtherWithoutSessionOrAccess() = runTest {
        /** Given **/
        setNotificationAccess(true)
        every { sessionManager.getActiveSessions(any()) } returns
            listOf(session(PlaybackState.STATE_PLAYING, packageName = "com.other.music"))

        /** When **/
        val withoutSession = controller.playbackState()
        val observableWithAccess = controller.canObserve()
        setNotificationAccess(false)
        every { sessionManager.getActiveSessions(any()) } returns
            listOf(session(PlaybackState.STATE_PLAYING))
        val withoutAccess = controller.playbackState()
        val observableWithoutAccess = controller.canObserve()

        /** Then **/
        assertEquals(MediaPlaybackState.OTHER, withoutSession)
        assertEquals(MediaPlaybackState.OTHER, withoutAccess)
        assertTrue(observableWithAccess)
        assertFalse(observableWithoutAccess)
    }

    /**
     * 알림 접근이 있고 대상 앱 세션이 있으면 세션의 transportControls로 제어하는지 검증
     *
     * Given: 알림 접근 허용, 대상 앱 세션과 다른 앱 세션
     * When: play, pause 호출
     * Then: 대상 앱 세션 바인더에 play·pause 호출, 다른 앱 세션과 미디어 키는 호출 없음
     */
    @Test
    fun test_03_controlsTargetSessionWithAccess() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val other = session(PlaybackState.STATE_PLAYING, packageName = "com.other.music")
        val target = session(PlaybackState.STATE_PAUSED)
        every { sessionManager.getActiveSessions(any()) } returns listOf(other, target)

        /** When **/
        controller.play()
        controller.pause()

        /** Then **/
        assertEquals(listOf("play", "pause"), callsOf(target))
        assertEquals(emptyList<String>(), callsOf(other))
        verify(exactly = 0) { audioManager.dispatchMediaKeyEvent(any()) }
    }

    /**
     * 알림 접근이 있어도 대상 앱 세션이 없으면 아무것도 하지 않는지 검증
     *
     * Given: 알림 접근 허용, 활성 세션 없음
     * When: play, pause 호출
     * Then: 미디어 키 전송 없음
     */
    @Test
    fun test_04_doesNothingWithAccessButNoSession() = runTest {
        /** Given **/
        setNotificationAccess(true)

        /** When **/
        controller.play()
        controller.pause()

        /** Then **/
        verify(exactly = 0) { audioManager.dispatchMediaKeyEvent(any()) }
    }

    /**
     * 알림 접근이 없으면 미디어 키로 재생·일시정지하는지 검증
     *
     * Given: 알림 접근 없음
     * When: play, pause 호출
     * Then: PLAY의 DOWN·UP, PAUSE의 DOWN·UP 순으로 미디어 키 전송, 세션 조회 없음
     */
    @Test
    fun test_05_dispatchesMediaKeysWithoutAccess() = runTest {
        /** Given **/
        setNotificationAccess(false)
        val events = mutableListOf<Pair<Int, Int>>()
        every { audioManager.dispatchMediaKeyEvent(any()) } answers {
            val event = firstArg<KeyEvent>()
            events.add(event.action to event.keyCode)
        }

        /** When **/
        controller.play()
        controller.pause()

        /** Then **/
        assertEquals(
            listOf(
                KeyEvent.ACTION_DOWN to KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.ACTION_UP to KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.ACTION_DOWN to KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.ACTION_UP to KeyEvent.KEYCODE_MEDIA_PAUSE,
            ),
            events,
        )
        verify(exactly = 0) { sessionManager.getActiveSessions(any()) }
    }

    /**
     * canObserve가 생성 때 찾은 알림 리스너로 허용 목록만 확인하고 매니페스트를 다시 조회하지 않는지 검증
     *
     * Given: 알림 접근 허용, 생성 때 리스너 조회를 마친 컨트롤러
     * When: canObserve 세 번 호출
     * Then: 모두 true, packageManager 접근은 생성 때 한 번뿐
     */
    @Test
    fun test_06_canObserveReusesListenerFoundAtCreation() = runTest {
        /** Given **/
        setNotificationAccess(true)

        /** When **/
        val results = List(3) { controller.canObserve() }

        /** Then **/
        assertEquals(listOf(true, true, true), results)
        verify(exactly = 1) { context.packageManager }
    }

    /**
     * 미디어 식별 값이 대상 앱 세션의 메타데이터로 만들어지고 영상마다 달라지는지 검증
     *
     * Given: 알림 접근 허용, 대상 앱 세션의 메타데이터가 영상 A, 이어서 영상 B
     * When: 영상마다 mediaKey 호출, 이어서 알림 접근을 끄고 호출
     * Then: A와 B의 값이 서로 다르고 null이 아님, 알림 접근이 없으면 null
     */
    @Test
    fun test_07_mediaKeyFollowsTargetMetadata() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val target = session(PlaybackState.STATE_PLAYING)
        every { sessionManager.getActiveSessions(any()) } returns listOf(target)

        /** When **/
        shadowOf(target).setMetadata(metadata("A"))
        val keyA = controller.mediaKey()
        shadowOf(target).setMetadata(metadata("B"))
        val keyB = controller.mediaKey()
        setNotificationAccess(false)
        val keyWithoutAccess = controller.mediaKey()

        /** Then **/
        assertNotNull(keyA)
        assertNotNull(keyB)
        assertNotEquals(keyA, keyB)
        assertNull(keyWithoutAccess)
    }

    /**
     * 메타데이터가 없는 세션이면 미디어 식별 값이 null인지 검증
     *
     * Given: 알림 접근 허용, 메타데이터 없는 대상 앱 세션
     * When: mediaKey 호출
     * Then: null
     */
    @Test
    fun test_08_mediaKeyNullWithoutMetadata() = runTest {
        /** Given **/
        setNotificationAccess(true)
        every { sessionManager.getActiveSessions(any()) } returns listOf(session(PlaybackState.STATE_PLAYING))

        /** When **/
        val key = controller.mediaKey()

        /** Then **/
        assertNull(key)
    }

    /**
     * 재생·일시정지 한 번에 알림 접근 허용 목록을 한 번만 읽는지 검증
     *
     * Given: 알림 접근 허용, 대상 앱 세션
     * When: play, pause 호출
     * Then: contentResolver 접근 2회(호출마다 1회), 세션 바인더에 play·pause 호출
     */
    @Test
    fun test_09_playAndPauseCheckAccessOnce() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val target = session(PlaybackState.STATE_PAUSED)
        every { sessionManager.getActiveSessions(any()) } returns listOf(target)

        /** When **/
        controller.play()
        controller.pause()

        /** Then **/
        verify(exactly = 2) { context.contentResolver }
        assertEquals(listOf("play", "pause"), callsOf(target))
    }

    /**
     * 알림 접근·세션·메타데이터가 없으면 snapshot이 null인지 검증
     *
     * Given: 알림 접근 없음, 이어서 접근 허용에 세션 없음, 이어서 메타데이터 없는 세션
     * When: 단계마다 snapshot 호출
     * Then: 모두 null
     */
    @Test
    fun test_10_snapshotNullWithoutAccessSessionOrMetadata() = runTest {
        /** Given **/
        setNotificationAccess(false)
        every { sessionManager.getActiveSessions(any()) } returns listOf(session(PlaybackState.STATE_PLAYING))

        /** When **/
        val withoutAccess = controller.snapshot()
        setNotificationAccess(true)
        every { sessionManager.getActiveSessions(any()) } returns emptyList()
        val withoutSession = controller.snapshot()
        every { sessionManager.getActiveSessions(any()) } returns listOf(session(PlaybackState.STATE_PLAYING))
        val withoutMetadata = controller.snapshot()

        /** Then **/
        assertNull(withoutAccess)
        assertNull(withoutSession)
        assertNull(withoutMetadata)
    }

    /**
     * 재생 중이면 지난 시간과 재생 속도를 더한 위치를 돌려주는지 검증
     *
     * Given: 위치 10_000, 갱신 시각 1_000, 시계 3_000, 속도 1.0·2.0의 재생 중 세션과 일시정지 세션
     * When: 각각 snapshot 호출
     * Then: 12_000, 14_000, 일시정지는 10_000 그대로
     */
    @Test
    fun test_11_snapshotPositionAddsElapsedTimeOnlyWhilePlaying() = runTest {
        /** Given **/
        setNotificationAccess(true)
        clockMillis = 3_000L
        val target = session(PlaybackState.STATE_PLAYING)
        shadowOf(target).setMetadata(metadata("A"))
        every { sessionManager.getActiveSessions(any()) } returns listOf(target)

        /** When **/
        shadowOf(target).setPlaybackState(playbackState(PlaybackState.STATE_PLAYING, speed = 1f))
        val normal = controller.snapshot()
        shadowOf(target).setPlaybackState(playbackState(PlaybackState.STATE_PLAYING, speed = 2f))
        val doubled = controller.snapshot()
        shadowOf(target).setPlaybackState(playbackState(PlaybackState.STATE_PAUSED, speed = 1f))
        val paused = controller.snapshot()

        /** Then **/
        assertEquals(12_000L, normal?.positionMillis)
        assertEquals(14_000L, doubled?.positionMillis)
        assertEquals(10_000L, paused?.positionMillis)
    }

    /**
     * snapshot이 제목·길이·식별 값·재생 상태를 담는지 검증
     *
     * Given: 알림 접근 허용, 제목 A·길이 60_000의 재생 중 대상 앱 세션
     * When: snapshot과 mediaKey 호출
     * Then: 제목·길이·상태가 맞고 mediaKey는 mediaKey() 값과 같음
     */
    @Test
    fun test_12_snapshotCarriesMetadataAndState() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val target = session(PlaybackState.STATE_PLAYING)
        shadowOf(target).setMetadata(metadata("A"))
        every { sessionManager.getActiveSessions(any()) } returns listOf(target)

        /** When **/
        val snapshot = controller.snapshot()
        val key = controller.mediaKey()

        /** Then **/
        assertEquals("A", snapshot?.title)
        assertEquals(60_000L, snapshot?.durationMillis)
        assertEquals(MediaPlaybackState.PLAYING, snapshot?.state)
        assertEquals(key, snapshot?.mediaKey)
    }

    /**
     * 알림 접근이 없으면 skipToNext가 다음 미디어 키를 보내는지 검증
     *
     * Given: 알림 접근 없음
     * When: skipToNext 호출
     * Then: MEDIA_NEXT의 DOWN·UP 전송, 세션 조회 없음
     */
    @Test
    fun test_13_skipToNextDispatchesMediaKeyWithoutAccess() = runTest {
        /** Given **/
        setNotificationAccess(false)
        val events = mutableListOf<Pair<Int, Int>>()
        every { audioManager.dispatchMediaKeyEvent(any()) } answers {
            val event = firstArg<KeyEvent>()
            events.add(event.action to event.keyCode)
        }

        /** When **/
        controller.skipToNext()

        /** Then **/
        assertEquals(
            listOf(
                KeyEvent.ACTION_DOWN to KeyEvent.KEYCODE_MEDIA_NEXT,
                KeyEvent.ACTION_UP to KeyEvent.KEYCODE_MEDIA_NEXT,
            ),
            events,
        )
        verify(exactly = 0) { sessionManager.getActiveSessions(any()) }
    }

    /**
     * 알림 접근이 있으면 대상 앱 세션의 next를 호출하고 세션이 없으면 아무것도 하지 않는지 검증
     *
     * Given: 알림 접근 허용, 대상 앱 세션과 다른 앱 세션, 이어서 세션 없음
     * When: skipToNext 호출
     * Then: 대상 앱 세션 바인더에 next 호출, 다른 앱 세션·미디어 키는 호출 없음
     */
    @Test
    fun test_14_skipToNextControlsTargetSessionOnly() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val other = session(PlaybackState.STATE_PLAYING, packageName = "com.other.music")
        val target = session(PlaybackState.STATE_PLAYING)
        every { sessionManager.getActiveSessions(any()) } returns listOf(other, target)

        /** When **/
        controller.skipToNext()
        every { sessionManager.getActiveSessions(any()) } returns emptyList()
        controller.skipToNext()

        /** Then **/
        assertEquals(listOf("next"), callsOf(target))
        assertEquals(emptyList<String>(), callsOf(other))
        verify(exactly = 0) { audioManager.dispatchMediaKeyEvent(any()) }
    }

    /**
     * sessionChanges가 시작 값을 내보내고 세션 목록 콜백마다 값을 더 내보내며 취소하면 해제하는지 검증
     *
     * Given: 알림 접근 허용, 대상 앱 세션
     * When: 수집 시작, 등록된 세션 목록 리스너 호출, 수집 취소
     * Then: 시작 값 1개 뒤 리스너 호출로 값이 늘고, 취소하면 리스너 해제
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun test_15_sessionChangesEmitsOnCallbackAndUnregistersOnCancel() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val target = session(PlaybackState.STATE_PLAYING)
        every { sessionManager.getActiveSessions(any()) } returns listOf(target)
        var registeredListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
        every { sessionManager.addOnActiveSessionsChangedListener(any(), any(), any()) } answers {
            registeredListener = firstArg()
        }
        justRun { sessionManager.removeOnActiveSessionsChangedListener(any()) }
        val values = mutableListOf<Unit>()

        /** When **/
        val job: Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            controller.sessionChanges().toList(values)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val afterStart = values.size
        registeredListener?.onActiveSessionsChanged(listOf(target))
        shadowOf(Looper.getMainLooper()).idle()
        val afterCallback = values.size
        job.cancel()
        job.join()
        shadowOf(Looper.getMainLooper()).idle()

        /** Then **/
        assertTrue(afterStart >= 1)
        assertTrue(afterCallback > afterStart)
        verify(exactly = 1) { sessionManager.addOnActiveSessionsChangedListener(any(), any(), any()) }
        verify(exactly = 1) { sessionManager.removeOnActiveSessionsChangedListener(any()) }
    }

    /**
     * 알림 접근이 없으면 sessionChanges가 시작 값만 내보내고 콜백을 등록하지 않는지 검증
     *
     * Given: 알림 접근 없음
     * When: 수집 시작
     * Then: 값 1개, 세션 목록 리스너 등록 없음
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun test_16_sessionChangesDoesNotRegisterWithoutAccess() = runTest {
        /** Given **/
        setNotificationAccess(false)
        val values = mutableListOf<Unit>()

        /** When **/
        val job: Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            controller.sessionChanges().toList(values)
        }
        shadowOf(Looper.getMainLooper()).idle()
        job.cancel()

        /** Then **/
        assertEquals(1, values.size)
        verify(exactly = 0) { sessionManager.addOnActiveSessionsChangedListener(any(), any(), any()) }
    }

    /**
     * 대상 패키지가 여럿이면 활성 세션 목록에서 앞선 대상 세션을 쓰는지 검증
     *
     * Given: 알림 접근 허용, 대상 패키지 두 개(TARGET_PACKAGE·SECOND_TARGET_PACKAGE)의 컨트롤러,
     *   활성 세션이 다른 앱·두 번째 대상·첫 번째 대상 순
     * When: snapshot, skipToNext 호출
     * Then: 두 번째 대상 세션의 제목을 읽고 그 세션에만 next 호출
     */
    @Test
    fun test_17_multipleTargetPackagesUseFirstActiveTarget() = runTest {
        /** Given **/
        setNotificationAccess(true)
        val multiController = MediaSessionPlaybackController(
            context,
            setOf(TARGET_PACKAGE, SECOND_TARGET_PACKAGE),
            elapsedRealtime = { clockMillis },
        )
        val other = session(PlaybackState.STATE_PLAYING, packageName = "com.other.music")
        val second = session(PlaybackState.STATE_PLAYING, packageName = SECOND_TARGET_PACKAGE)
        shadowOf(second).setMetadata(metadata("TV"))
        val first = session(PlaybackState.STATE_PLAYING)
        shadowOf(first).setMetadata(metadata("Phone"))
        every { sessionManager.getActiveSessions(any()) } returns listOf(other, second, first)

        /** When **/
        val snapshot = multiController.snapshot()
        multiController.skipToNext()

        /** Then **/
        assertEquals("TV", snapshot?.title)
        assertEquals(listOf("next"), callsOf(second).filter { it == "next" })
        assertEquals(emptyList<String>(), callsOf(first).filter { it == "next" })
        assertEquals(emptyList<String>(), callsOf(other))
    }

    /** 위치 10_000, 갱신 시각 1_000인 [state] 재생 상태 */
    private fun playbackState(state: Int, speed: Float): PlaybackState = PlaybackState.Builder()
        .setState(state, 10_000L, speed, 1_000L)
        .build()

    /** 제목이 [title]인 영상 메타데이터 */
    private fun metadata(title: String): MediaMetadata = MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, 60_000L)
        .build()

    private companion object {
        /** 제어 대상으로 넘기는 미디어 앱 패키지명 */
        const val TARGET_PACKAGE = "com.example.player"

        /** 대상 패키지가 여럿인 컨트롤러에 함께 넘기는 두 번째 미디어 앱 패키지명 */
        const val SECOND_TARGET_PACKAGE = "com.example.player.tv"
    }
}
