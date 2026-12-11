package com.black.core.system

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import com.black.core.util.Log
import com.black.core.util.PermissionHelper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * [targetPackages] 앱 미디어 세션의 재생 상태·미디어 식별 값 조회와 재생·일시정지
 *
 * 활성 미디어 세션 목록은 알림 접근이 허용된 리스너 컴포넌트로만 받을 수 있어 앱의 알림 리스너([PermissionHelper.findNotificationListenerService])를 씀.
 * 알림 접근이 없으면 상태는 [MediaPlaybackState.OTHER], 재생·일시정지는 시스템 미디어 키(마지막으로 재생한 앱이 받음)로 대신함.
 * 알림 접근이 있는데 대상 앱 세션이 없으면 다른 음악 앱이 재생되지 않도록 재생·일시정지는 아무것도 하지 않음
 *
 * @param targetPackages 제어할 미디어 세션의 앱 패키지명들, 여럿이 활성이면 활성 세션 목록에서 앞선(우선순위가 높은) 세션을 씀
 * @param elapsedRealtime 재생 위치 보정에 쓰는 부팅 이후 경과 시간 시계(테스트에서 대체)
 */
class MediaSessionPlaybackController(
    private val context: Context,
    private val targetPackages: Set<String>,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) {
    /** 앱 하나의 세션만 제어하는 컨트롤러 */
    constructor(
        context: Context,
        targetPackage: String,
        elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
    ) : this(context, setOf(targetPackage), elapsedRealtime)

    private val audioManager: AudioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val listenerComponent: ComponentName? = PermissionHelper.findNotificationListenerService(context)

    /**
     * 대상 앱 세션 상태를 읽을 수 있는지 여부
     *
     * 생성 때 찾은 알림 리스너의 알림 접근 허용 여부와 같음.
     * 수면 루틴이 짧은 주기로 상태를 읽어 매번 매니페스트를 조회하지 않도록 허용 목록만 다시 확인함.
     */
    fun canObserve(): Boolean =
        listenerComponent != null && PermissionHelper.isNotificationListenerEnabled(context, listenerComponent)

    fun playbackState(): MediaPlaybackState = playbackStateOf(findTargetController()?.playbackState?.state)

    /**
     * 대상 앱 세션이 띄운 미디어의 식별 값
     *
     * 다른 영상으로 바뀌었는지 비교하는 용도라 미디어 ID·제목·길이를 이어 만듦.
     * YouTube는 영상이 바뀐 직후 같은 영상의 메타데이터를 항목을 채워 한 번 더 보내므로, 같은 영상에서도 값이 한 번 더 바뀔 수 있음.
     * 알림 접근이 없거나 세션·메타데이터가 없으면 null
     */
    fun mediaKey(): String? {
        val metadata = findTargetController()?.metadata ?: return null
        return mediaKeyOf(metadata)
    }

    /**
     * 대상 앱 세션의 제목·길이·현재 위치·재생 상태
     *
     * [PlaybackState.getPosition]은 마지막 갱신 시각의 값이라 재생 중이면 지난 시간 × 재생 속도만큼 더함.
     * 알림 접근이 없거나 세션·메타데이터가 없으면 null
     */
    fun snapshot(): MediaSessionSnapshot? {
        val controller = findTargetController() ?: return null
        val metadata = controller.metadata ?: return null
        val playback = controller.playbackState
        return MediaSessionSnapshot(
            mediaKey = mediaKeyOf(metadata),
            title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE),
            durationMillis = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMillis = playback?.let(::currentPosition) ?: 0L,
            state = playbackStateOf(playback?.state),
        )
    }

    fun play() {
        if (!canObserve()) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            return
        }
        findActiveTargetController()?.transportControls?.play()
    }

    fun pause() {
        if (!canObserve()) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            return
        }
        findActiveTargetController()?.transportControls?.pause()
    }

    /** 대상 앱 세션을 다음 미디어로 넘김, 알림 접근이 없으면 미디어 키로 대신하고 세션이 없으면 아무것도 하지 않음 */
    fun skipToNext() {
        if (!canObserve()) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            return
        }
        findActiveTargetController()?.transportControls?.skipToNext()
    }

    /**
     * 활성 세션 목록 변화와 대상 앱 세션의 메타데이터·재생 상태 변화 신호
     *
     * 수집을 시작하면 바로 한 번 내보내고, 이후 콜백마다 내보냄(값 자체는 의미 없음, 받은 쪽이 [snapshot]을 다시 읽음).
     * 알림 접근이 없으면 콜백을 등록하지 않고 시작 신호만 내보냄.
     * 수집이 끝나면 등록한 콜백을 모두 해제함.
     */
    fun sessionChanges(): Flow<Unit> = callbackFlow {
        trySend(Unit)
        val listener = listenerComponent
        val sessionManager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        if (listener == null || sessionManager == null || !canObserve()) {
            awaitClose()
            return@callbackFlow
        }
        // 세션 목록·세션 콜백 등록 API가 Handler를 요구해 메인 Looper의 Handler를 씀
        val handler = Handler(Looper.getMainLooper())
        var registered: MediaController? = null
        val controllerCallback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                trySend(Unit)
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                trySend(Unit)
            }

            override fun onSessionDestroyed() {
                trySend(Unit)
            }
        }
        // 대상 앱 세션이 바뀌었을 때만 콜백을 옮겨 등록, 모든 호출이 메인 Looper에서 일어나 registered 경쟁 없음
        val attach = { controllers: List<MediaController>? ->
            val target = controllers?.firstOrNull { it.packageName in targetPackages }
            if (target?.sessionToken != registered?.sessionToken) {
                registered?.unregisterCallback(controllerCallback)
                target?.registerCallback(controllerCallback, handler)
                registered = target
            }
            trySend(Unit)
        }
        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { attach(it) }
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listener, handler)
            handler.post { attach(findActiveSessions(sessionManager, listener)) }
        } catch (e: SecurityException) {
            // 확인 직후 알림 접근이 해제된 경우
            Log.w("addOnActiveSessionsChangedListener failed : $e")
        }
        awaitClose {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
            handler.post { registered?.unregisterCallback(controllerCallback) }
        }
    }.conflate()

    /** 활성 세션 중 대상 앱 세션, 알림 접근이 없거나 세션이 없으면 null */
    private fun findTargetController(): MediaController? {
        if (!canObserve()) {
            return null
        }
        return findActiveTargetController()
    }

    /**
     * 활성 세션 중 대상 앱 세션, 세션이 없으면 null
     *
     * 알림 접근 확인([canObserve])은 호출부가 먼저 함.
     * 재생·일시정지가 확인 결과로 미디어 키 전송 여부를 정한 뒤 다시 확인하지 않도록 나눔
     */
    private fun findActiveTargetController(): MediaController? {
        val listener = listenerComponent ?: return null
        val sessionManager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return null
        return findActiveSessions(sessionManager, listener)?.firstOrNull { it.packageName in targetPackages }
    }

    /** 활성 세션 목록, 알림 접근이 확인 직후 해제됐으면 null */
    private fun findActiveSessions(sessionManager: MediaSessionManager, listener: ComponentName): List<MediaController>? =
        try {
            sessionManager.getActiveSessions(listener)
        } catch (e: SecurityException) {
            // 확인 직후 알림 접근이 해제된 경우
            Log.w("getActiveSessions failed : $e")
            null
        }

    private fun playbackStateOf(state: Int?): MediaPlaybackState = when (state) {
        PlaybackState.STATE_PLAYING -> MediaPlaybackState.PLAYING
        PlaybackState.STATE_PAUSED, PlaybackState.STATE_STOPPED -> MediaPlaybackState.PAUSED
        else -> MediaPlaybackState.OTHER
    }

    private fun currentPosition(playback: PlaybackState): Long {
        if (playback.state != PlaybackState.STATE_PLAYING || playback.lastPositionUpdateTime <= 0L) {
            return playback.position
        }
        val elapsed = elapsedRealtime() - playback.lastPositionUpdateTime
        return playback.position + (elapsed * playback.playbackSpeed).toLong()
    }

    private fun mediaKeyOf(metadata: MediaMetadata): String = listOf(
        metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
        metadata.getString(MediaMetadata.METADATA_KEY_TITLE),
        metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).toString(),
    ).joinToString(MEDIA_KEY_SEPARATOR)

    private fun dispatchMediaKey(keyCode: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    companion object {
        /** YouTube 앱 패키지, 수면 루틴과 치이카와 자동재생이 함께 씀 */
        const val YOUTUBE_PACKAGE = "com.google.android.youtube"

        /** Android TV용 YouTube 앱 패키지(미박스 등 TV 기기에 설치됨) */
        const val YOUTUBE_TV_PACKAGE = "com.google.android.youtube.tv"

        private const val MEDIA_KEY_SEPARATOR = "|"
    }
}

/** [MediaSessionPlaybackController]가 읽은 대상 앱 미디어 세션의 재생 상태 */
enum class MediaPlaybackState {
    /** 재생 중 */
    PLAYING,

    /** 일시정지·정지 */
    PAUSED,

    /** 세션 없음, 읽을 수 없음, 버퍼링 등 그 밖의 상태 */
    OTHER,
}

/** [MediaSessionPlaybackController.snapshot]이 읽은 대상 앱 세션 상태 */
data class MediaSessionSnapshot(
    /** 다른 미디어로 바뀌었는지 비교하는 식별 값([MediaSessionPlaybackController.mediaKey]와 같음) */
    val mediaKey: String,
    val title: String?,
    /** 메타데이터에 길이가 없으면 0 */
    val durationMillis: Long,
    /** 재생 중이면 마지막 갱신 뒤 지난 시간을 더한 위치 */
    val positionMillis: Long,
    val state: MediaPlaybackState,
)
