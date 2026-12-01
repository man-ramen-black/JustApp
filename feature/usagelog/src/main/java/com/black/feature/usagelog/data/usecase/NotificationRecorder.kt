package com.black.feature.usagelog.data.usecase

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import com.black.core.util.InstalledAppResolver
import com.black.core.util.Log
import com.black.core.util.SerialEventQueue
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.RemovalReason
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 알림 게시와 제거를 기기 사용 기록으로 저장하는 기록기
 *
 * 앱 공용 알림 리스너(앱의 `AppNotificationListenerService`)가 알림 콜백마다 [onPosted]·[onRemoved]로 넘김.
 * 콜백 안에서는 기록에 필요한 값만 꺼내 대기열에 넣고, 판정과 저장은 만들 때 [scope]에서 띄운 단일 소비 코루틴이 도착 순서대로 처리함.
 *
 * 알림 접근 연결이 끊긴 구간도 공백 기록으로 남김([NotificationRecordRules.listenerGap]).
 * 연결이 살아 있는 동안 알림을 처리할 때(최소 [ALIVE_SAVE_INTERVAL_MILLIS] 간격)와 [HEARTBEAT_INTERVAL_MILLIS]마다 살아 있던 시각을 저장하고,
 * 해제 콜백([onListenerDisconnected])에서 해제 시각을 저장해, 다시 연결될 때([onListenerConnected]) 그 시각부터 지금까지를 공백으로 남김.
 * 해제 콜백 없이 프로세스가 죽어도 마지막으로 저장한 시각부터 공백이 됨.
 * 기기가 깊은 절전에 들면 주기 저장이 밀려, 그동안 알림도 없었으면 공백이 실제보다 앞에서 시작할 수 있음.
 * 알림 제목·본문은 로그에 남기지 않음.
 *
 * @param ownPackageName 기록에서 뺄 이 앱의 패키지 이름
 * @param appNameOf 게시 기록에 남길 앱 이름 조회
 * @param clock 지금 시각(epoch ms)
 */
class NotificationRecorder(
    private val ownPackageName: String,
    private val settings: UsageLogSettingsRepository,
    private val repository: UsageLogRepository,
    private val appNameOf: (String) -> String,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {

    /** 알림 리스너 서비스가 [Factory]로 만드는 생성자이며, 서비스의 [scope]만 넘기고 나머지는 Hilt가 주입함 */
    @AssistedInject
    constructor(
        @ApplicationContext context: Context,
        settings: UsageLogSettingsRepository,
        repository: UsageLogRepository,
        installedAppResolver: InstalledAppResolver,
        @Assisted scope: CoroutineScope,
    ) : this(
        ownPackageName = context.packageName,
        settings = settings,
        repository = repository,
        appNameOf = installedAppResolver::cachedLabel,
        scope = scope,
        clock = System::currentTimeMillis,
    )

    /** 서비스의 코루틴 범위로 기록기를 만드는 Hilt 팩토리 */
    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope): NotificationRecorder
    }

    private val duplicateFilter = NotificationDuplicateFilter(startedAt = clock())

    /**
     * 콜백 도착 순서대로 하나씩 처리하기 위한 대기열
     *
     * 알림 이벤트와 연결·해제·주기 확인을 같은 대기열에 넣어 저장 순서가 도착 순서와 같으므로, 먼저 도착한 알림의 확인 시각이 나중 해제 시각을 덮어쓰지 않음.
     */
    private val events = SerialEventQueue<RecorderEvent>()

    /** 연결된 동안 살아 있던 시각을 주기적으로 넣는 코루틴 */
    private var heartbeatJob: Job? = null

    /** 알림 접근이 연결돼 있는지 여부, 연결된 적 없이 해제 시각을 저장해 공백 시작을 늦추지 않기 위함 */
    private var listenerConnected = false

    /** 소비 코루틴이 마지막으로 저장한 살아 있던 시각 */
    private var lastAliveSavedAt = 0L

    /** 대기열 소비 코루틴, [awaitProcessed]가 끝나기를 기다림(다른 상태 필드가 초기화된 뒤 띄우도록 마지막에 둠) */
    private val consumerJob: Job = scope.launch {
        // 단일 소비자라 같은 key의 게시와 제거가 도착 순서대로 판정되고 저장됨
        events.consume(
            // 한 건의 실패로 이후 알림이 모두 멈추지 않도록 실패는 로그만 남기고 다음 이벤트로 넘어감
            // 알림 내용이 섞일 수 있어 예외 메시지는 남기지 않고 클래스 이름만 기록
            onFailure = { Log.w("[NotificationRecorder] 알림 처리 실패: ${it::class.java.simpleName}") },
        ) { event -> handle(event) }
    }

    private suspend fun handle(event: RecorderEvent) {
        when (event) {
            is RecorderEvent.Received -> {
                saveAliveAt(event.notification.eventTime, force = false)
                NotificationRecordRules.process(
                    event = event.notification,
                    ownPackageName = ownPackageName,
                    appNameOf = appNameOf,
                    duplicateFilter = duplicateFilter,
                    // 끈 직후 도착한 알림도 끈 상태로 판정하도록 이벤트마다 읽음
                    isCollectionEnabled = { settings.isCollectionEnabled() },
                    save = { repository.add(it) },
                )
            }
            is RecorderEvent.ListenerConnected -> {
                val gap = NotificationRecordRules.listenerGap(settings.getListenerAliveAt(), event.time)
                if (gap != null && settings.isCollectionEnabled()) {
                    repository.add(listOf(gap))
                }
                saveAliveAt(event.time, force = true)
            }
            is RecorderEvent.Alive -> saveAliveAt(event.time, force = true)
        }
    }

    /** [force]가 아니면 마지막 저장 뒤 [ALIVE_SAVE_INTERVAL_MILLIS]가 지났을 때만 살아 있던 시각 저장 */
    private suspend fun saveAliveAt(time: Long, force: Boolean) {
        if (!force && time - lastAliveSavedAt < ALIVE_SAVE_INTERVAL_MILLIS) {
            return
        }
        settings.setListenerAliveAt(time)
            .onSuccess { lastAliveSavedAt = time }
            .onFailure { Log.w("[NotificationRecorder] 알림 접근 확인 시각 저장 실패: ${it::class.java.simpleName}") }
    }

    /**
     * 알림 접근 연결 콜백
     *
     * 끊겨 있던 구간을 공백으로 남기고, 연결된 동안 [HEARTBEAT_INTERVAL_MILLIS]마다 살아 있던 시각을 저장함.
     */
    fun onListenerConnected() {
        listenerConnected = true
        events.offer(RecorderEvent.ListenerConnected(clock()))
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (true) {
                delay(HEARTBEAT_INTERVAL_MILLIS)
                events.offer(RecorderEvent.Alive(clock()))
            }
        }
    }

    /**
     * 알림 접근 해제 콜백
     *
     * 해제 시각을 살아 있던 마지막 시각으로 저장해 다시 연결될 때 그 시각부터 공백이 됨.
     * 연결된 적이 없으면 저장된 이전 시각을 늦추지 않도록 아무것도 하지 않음.
     */
    fun onListenerDisconnected() {
        if (!listenerConnected) {
            return
        }
        listenerConnected = false
        heartbeatJob?.cancel()
        heartbeatJob = null
        events.offer(RecorderEvent.Alive(clock()))
    }

    /** 알림 게시 콜백 */
    fun onPosted(sbn: StatusBarNotification) {
        enqueue(sbn, null)
    }

    /**
     * 알림 제거 콜백
     *
     * [systemReason]은 시스템의 제거 이유 코드(`NotificationListenerService.REASON_*`)이며,
     * null이면 이유를 알 수 없는 제거(API 26 미만의 인자 하나짜리 제거 콜백)라 [RemovalReason.OTHER]로 기록함.
     */
    fun onRemoved(sbn: StatusBarNotification, systemReason: Int?) {
        val removalReason = if (systemReason != null) {
            NotificationRecordRules.removalReason(systemReason)
        } else {
            RemovalReason.OTHER
        }
        enqueue(sbn, removalReason)
    }

    /**
     * 대기열 닫기
     *
     * 뒤에 도착한 콜백은 버리고, 소비 코루틴은 이미 받은 이벤트까지 처리한 뒤 끝남(그 전에 scope가 취소되면 남은 이벤트는 처리하지 않음).
     * 남은 이벤트 처리를 기다리려면 [awaitProcessed]를 씀.
     */
    fun close() {
        heartbeatJob?.cancel()
        events.close()
    }

    /** [close] 뒤 이미 받은 이벤트를 모두 처리할 때까지 대기 */
    suspend fun awaitProcessed() {
        consumerJob.join()
    }

    /**
     * 콜백 안에서 시각과 기록에 필요한 값을 꺼내 대기열에 넣음
     *
     * 시스템 객체는 넘기지 않음.
     */
    private fun enqueue(sbn: StatusBarNotification, removalReason: RemovalReason?) {
        val eventTime = clock()
        try {
            val notification = sbn.notification
            val snapshot = NotificationSnapshot(
                key = sbn.key,
                packageName = sbn.packageName,
                postTime = sbn.postTime,
                isOngoing = sbn.isOngoing,
                isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            )
            // 제거 기록에는 제목·본문·카테고리가 쓰이지 않아 읽지 않음
            val event = if (removalReason != null) {
                NotificationEvent.Removed(snapshot = snapshot, removalReason = removalReason, eventTime = eventTime)
            } else {
                val extras = notification.extras
                NotificationEvent.Posted(
                    snapshot = snapshot,
                    title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                    text = NotificationRecordRules.resolveText(
                        null,
                        extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
                        extras.getCharSequence(Notification.EXTRA_TEXT),
                    ),
                    category = notification.category,
                    postedWhen = notification.`when`,
                    messages = NotificationRecordRules.messagesOf(notification),
                    lines = NotificationRecordRules.linesOf(extras),
                    eventTime = eventTime,
                )
            }
            events.offer(RecorderEvent.Received(event))
        } catch (failure: Exception) {
            Log.w("[NotificationRecorder] 알림 값 읽기 실패: ${failure::class.java.simpleName}")
        }
    }

    /** 소비 코루틴이 차례로 처리하는 이벤트 */
    private sealed interface RecorderEvent {
        class Received(val notification: NotificationEvent) : RecorderEvent
        class ListenerConnected(val time: Long) : RecorderEvent

        /** 연결이 살아 있던 시각(주기 확인과 해제 시각) */
        class Alive(val time: Long) : RecorderEvent
    }

    companion object {
        /** 연결된 동안 살아 있던 시각을 저장하는 주기 */
        const val HEARTBEAT_INTERVAL_MILLIS = 15 * 60 * 1000L

        /** 알림을 처리할 때 살아 있던 시각을 저장하는 최소 간격, 알림마다 DataStore를 쓰지 않기 위함 */
        const val ALIVE_SAVE_INTERVAL_MILLIS = 60 * 1000L
    }
}
