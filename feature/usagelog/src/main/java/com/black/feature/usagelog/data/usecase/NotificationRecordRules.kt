package com.black.feature.usagelog.data.usecase

import android.app.Notification
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.black.core.util.Log
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.GapTarget
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.RemovalReason
import com.black.feature.usagelog.model.UsageLogRecord

/** 알림 기록 여부 판정에 필요한 알림 정보 */
data class NotificationSnapshot(
    val key: String,
    val packageName: String,
    val postTime: Long,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean,
)

/**
 * 메시지 스타일 알림의 메시지 한 건
 *
 * @property time 앱이 메시지에 붙인 시각
 * @property text 메시지 문구. 사진처럼 문구가 없으면 null
 */
data class NotificationMessage(val time: Long, val text: String?)

/**
 * 알림 콜백 한 건을 콜백 안에서 꺼낸 불변 값으로 옮긴 것
 *
 * 처리가 늦어져도 `StatusBarNotification`에 접근하지 않도록 기록에 필요한 값만 담음.
 *
 * @property eventTime 콜백이 도착한 시각(epoch ms)
 */
sealed interface NotificationEvent {
    val snapshot: NotificationSnapshot
    val eventTime: Long

    /**
     * 알림 게시
     *
     * @property text 긴 본문, 본문 순으로 비어 있지 않은 첫 값
     * @property postedWhen 알림의 `when`. 고정 알림 id로 같은 문구를 새로 게시한 알림을 중복으로 거르지 않기 위함
     * @property messages 메시지 스타일 알림의 메시지(오래된 순). 메시지 스타일이 아니면 빈 목록
     * @property lines InboxStyle 알림의 줄(`EXTRA_TEXT_LINES`). 없으면 빈 목록
     */
    data class Posted(
        override val snapshot: NotificationSnapshot,
        val title: String?,
        val text: String?,
        val category: String?,
        val postedWhen: Long,
        val messages: List<NotificationMessage>,
        val lines: List<String>,
        override val eventTime: Long,
    ) : NotificationEvent

    /** 알림 제거 */
    data class Removed(
        override val snapshot: NotificationSnapshot,
        val removalReason: RemovalReason,
        override val eventTime: Long,
    ) : NotificationEvent
}

/** 알림 기록 대상 판정, 제거 이유 변환, 본문 선택 규칙과 이벤트 처리 */
object NotificationRecordRules {
    // NotificationListenerService.REASON_* 상수값(JVM 유닛 테스트에서 안드로이드 상수에 기대지 않으려고 복사)
    private const val REASON_CLICK = 1
    private const val REASON_CANCEL = 2
    private const val REASON_CANCEL_ALL = 3
    private const val REASON_APP_CANCEL = 8
    private const val REASON_APP_CANCEL_ALL = 9

    /** 진행 중 알림, 그룹 요약, 이 앱 자신의 알림은 기록하지 않음 */
    fun shouldRecord(snapshot: NotificationSnapshot, ownPackageName: String): Boolean =
        !snapshot.isOngoing && !snapshot.isGroupSummary && snapshot.packageName != ownPackageName

    /** 시스템의 제거 이유 코드를 기록 사유로 변환 */
    fun removalReason(reasonCode: Int): RemovalReason = when (reasonCode) {
        REASON_CLICK -> RemovalReason.CLICK
        REASON_CANCEL, REASON_CANCEL_ALL -> RemovalReason.DISMISS
        REASON_APP_CANCEL, REASON_APP_CANCEL_ALL -> RemovalReason.APP_CANCEL
        else -> RemovalReason.OTHER
    }

    /**
     * 메시지 스타일 알림의 메시지(오래된 순)
     *
     * 메시지 스타일이 아니면 빈 목록.
     * 다른 앱이 넣은 값이 형식에 맞지 않아 읽다가 예외가 나면, 알림 전체를 버리지 않도록 메시지 스타일이 아닌 알림처럼 빈 목록.
     */
    fun messagesOf(notification: Notification): List<NotificationMessage> = try {
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            ?.messages
            ?.map { NotificationMessage(it.timestamp, it.text?.toString()) }
            .orEmpty()
    } catch (failure: Exception) {
        Log.w("[NotificationRecordRules] 메시지 스타일 읽기 실패: ${failure::class.java.simpleName}")
        emptyList()
    }

    /** InboxStyle 알림의 비어 있지 않은 줄, 없으면 빈 목록 */
    fun linesOf(extras: Bundle): List<String> =
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { line -> line?.toString()?.takeIf { it.isNotEmpty() } }
            .orEmpty()

    /** 메시지 문구, 긴 본문, 본문 순으로 비어 있지 않은 첫 값 */
    fun resolveText(messageText: CharSequence?, bigText: CharSequence?, text: CharSequence?): String? =
        listOf(messageText, bigText, text).firstOrNull { !it.isNullOrEmpty() }?.toString()

    /**
     * 알림 접근이 [now]에 다시 연결될 때 남길 연결 중단 공백
     *
     * [aliveAt]은 연결이 살아 있던 것으로 마지막에 확인한 시각이며, 0이면 확인한 적이 없어 null.
     * 연결 해제 콜백 없이 프로세스가 죽은 경우도 마지막 확인 시각부터 비므로 해제 여부와 관계없이 그 시각부터 공백으로 봄.
     * 마지막 확인 뒤 실제로 끊기기까지는 기록이 있을 수 있어 공백이 실제보다 앞에서 시작할 수 있음.
     * 알림과, 같은 연결에 묶인 Wi-Fi 감시가 함께 멈추므로 두 종류를 가리킴.
     */
    fun listenerGap(aliveAt: Long, now: Long): GapRecord? {
        if (aliveAt <= 0 || now <= aliveAt) {
            return null
        }
        return GapRecord(aliveAt, now, GapCause.NOTIFICATION_LISTENER_STOPPED, listOf(GapTarget.NOTIFICATION, GapTarget.WIFI))
    }

    /**
     * 이벤트를 저장할 기록으로 변환
     *
     * 기록 대상이 아니거나 게시가 이미 기록한 내용뿐이면 빈 목록.
     * 제거 기록의 시각은 [NotificationEvent.eventTime], 게시 기록의 시각은 알림의 postTime.
     * 메시지 스타일 게시는 아직 기록하지 않은 메시지마다 기록 하나(문구가 없는 메시지는 알림 본문), InboxStyle 게시는 새 줄을 줄바꿈으로 이은 기록 하나.
     */
    fun toRecords(
        event: NotificationEvent,
        ownPackageName: String,
        appNameOf: (String) -> String,
        duplicateFilter: NotificationDuplicateFilter,
    ): List<UsageLogRecord> {
        val snapshot = event.snapshot
        if (!shouldRecord(snapshot, ownPackageName)) {
            return emptyList()
        }
        return when (event) {
            is NotificationEvent.Removed -> {
                listOf(NotificationRemovedRecord(snapshot.key, snapshot.packageName, event.eventTime, event.removalReason))
            }
            is NotificationEvent.Posted -> newTexts(event, duplicateFilter).map { text ->
                NotificationPostedRecord(
                    key = snapshot.key,
                    packageName = snapshot.packageName,
                    appName = appNameOf(snapshot.packageName),
                    time = snapshot.postTime,
                    title = event.title,
                    text = text,
                    category = event.category,
                )
            }
        }
    }

    /** 게시에서 아직 기록하지 않은 본문들, 모두 기록했으면 빈 목록 */
    private fun newTexts(event: NotificationEvent.Posted, duplicateFilter: NotificationDuplicateFilter): List<String?> {
        val key = event.snapshot.key
        return when {
            event.messages.isNotEmpty() -> {
                duplicateFilter.newMessages(key, event.messages).map { resolveText(it.text, event.text, null) }
            }
            event.lines.isNotEmpty() -> {
                val newLines = duplicateFilter.newLines(key, event.lines)
                if (newLines.isEmpty()) emptyList() else listOf(newLines.joinToString("\n"))
            }
            duplicateFilter.isDuplicate(key, event.title, event.text, event.postedWhen) -> emptyList()
            else -> listOf(event.text)
        }
    }

    /**
     * 알림 이벤트 하나를 기록으로 바꿔 [save]로 저장
     *
     * 제거는 수집 여부와 관계없이 그 key의 내용 기억을 지워 같은 내용의 재게시를 놓치지 않음([NotificationDuplicateFilter.forgetContent]).
     * 수집 켜짐은 이벤트마다 [isCollectionEnabled]로 읽어, 끈 직후 도착한 알림도 끈 상태로 판정함.
     * 저장하지 못한 게시는 기억을 지워 같은 내용이 다시 게시되면 기록하며, 예외는 호출부로 다시 던짐.
     */
    suspend fun process(
        event: NotificationEvent,
        ownPackageName: String,
        appNameOf: (String) -> String,
        duplicateFilter: NotificationDuplicateFilter,
        isCollectionEnabled: suspend () -> Boolean,
        save: suspend (List<UsageLogRecord>) -> Unit,
    ) {
        val key = event.snapshot.key
        if (event is NotificationEvent.Removed) {
            duplicateFilter.forgetContent(key)
        }
        if (!isCollectionEnabled()) {
            return
        }
        try {
            val records = toRecords(event, ownPackageName, appNameOf, duplicateFilter)
            if (records.isNotEmpty()) {
                save(records)
            }
        } catch (failure: Exception) {
            // 기록하지 못한 내용을 기억한 채 두면 같은 내용의 재게시가 중복으로 걸러져 빠짐
            if (event is NotificationEvent.Posted) {
                duplicateFilter.forgetUnsaved(key, event.messages)
            }
            throw failure
        }
    }
}
