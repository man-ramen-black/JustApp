package com.black.feature.usagelog.model

import com.black.feature.usagelog.data.UsageLogRecordCodec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 기기 사용 기록 한 건
 *
 * DB 저장과 PC 전송의 공통 모델.
 * 하위 클래스의 [SerialName]이 전송 JSON의 type 값이고, 프로퍼티의 [SerialName]이 JSON 키.
 *
 * `id`와 `type`은 예약 키라 하위 기록의 프로퍼티(JSON 키)로 쓰지 않음.
 * `type`은 직렬화 구분자라 같은 이름의 프로퍼티가 있으면 인코딩 예외로 수집이 매번 실패하고,
 * `id`는 전송 줄 맨 앞에 붙이는 기록 식별자([UsageLogRecordCodec.toJsonLine])라 한 줄에 `id`가 둘이 되어 PC의 중복 거르기 키가 바뀜.
 * `UsageLogRecordCodecTest`가 모든 하위 기록의 키를 확인함.
 */
@Serializable
sealed interface UsageLogRecord {
    /**
     * 기록 시각
     *
     * epoch ms이며 구간 기록은 시작 시각, JSON 키는 t.
     */
    val time: Long
}

/**
 * 앱 사용 구간 기록
 *
 * @property time [start]와 같아야 하며 `copy(start = …)`를 쓸 때 함께 바꿀 것.
 */
@Serializable
@SerialName("app_usage")
data class AppUsageRecord(
    @SerialName("package") val packageName: String,
    val appName: String,
    val start: Long,
    val end: Long,
    @SerialName("t") override val time: Long = start,
) : UsageLogRecord

/** 화면 켜짐 기록 */
@Serializable
@SerialName("screen_on")
data class ScreenOnRecord(@SerialName("t") override val time: Long) : UsageLogRecord

/** 화면 꺼짐 기록 */
@Serializable
@SerialName("screen_off")
data class ScreenOffRecord(@SerialName("t") override val time: Long) : UsageLogRecord

/** 잠금 해제 기록 */
@Serializable
@SerialName("unlock")
data class UnlockRecord(@SerialName("t") override val time: Long) : UsageLogRecord

/** 알림 게시 기록 */
@Serializable
@SerialName("notification")
data class NotificationPostedRecord(
    val key: String,
    @SerialName("package") val packageName: String,
    val appName: String,
    @SerialName("t") override val time: Long,
    val title: String? = null,
    val text: String? = null,
    val category: String? = null,
) : UsageLogRecord

/** 알림 제거 사유 */
@Serializable
enum class RemovalReason {
    @SerialName("click") CLICK,
    @SerialName("dismiss") DISMISS,
    @SerialName("app_cancel") APP_CANCEL,
    @SerialName("other") OTHER,
}

/** 알림 제거 기록 */
@Serializable
@SerialName("notification_removed")
data class NotificationRemovedRecord(
    val key: String,
    @SerialName("package") val packageName: String,
    @SerialName("t") override val time: Long,
    val reason: RemovalReason,
) : UsageLogRecord

/** Wi-Fi 연결·해제 기록의 공통 필드 */
@Serializable
sealed interface WifiRecord : UsageLogRecord {
    val ssid: String?
    val home: Boolean?
    val inferred: Boolean
}

/** Wi-Fi 연결 기록 */
@Serializable
@SerialName("wifi_connected")
data class WifiConnectedRecord(
    @SerialName("t") override val time: Long,
    override val ssid: String? = null,
    override val home: Boolean? = null,
    override val inferred: Boolean,
) : WifiRecord

/** Wi-Fi 해제 기록 */
@Serializable
@SerialName("wifi_disconnected")
data class WifiDisconnectedRecord(
    @SerialName("t") override val time: Long,
    override val ssid: String? = null,
    override val home: Boolean? = null,
    override val inferred: Boolean,
) : WifiRecord

/** 기록 공백 원인 */
@Serializable
enum class GapCause {
    @SerialName("collection_off") COLLECTION_OFF,
    @SerialName("usage_events_expired") USAGE_EVENTS_EXPIRED,
    @SerialName("unsent_deleted") UNSENT_DELETED,

    /** 수집 진행 상태가 손상돼 마지막으로 읽은 곳을 잃은 기간 */
    @SerialName("progress_lost") PROGRESS_LOST,

    /** 알림 접근 연결이 끊기거나 앱 프로세스가 죽어 알림과 Wi-Fi 변화를 받지 못한 기간 */
    @SerialName("notification_listener_stopped") NOTIFICATION_LISTENER_STOPPED,

    /** 기록 DB가 다시 만들어져 보내지 못한 기록을 잃은 기간, 시작은 미전송 기록을 마지막으로 모두 보낸 시각이라 추정 */
    @SerialName("database_reset") DATABASE_RESET,
}

/** 공백 기록이 가리키는 기록 종류 */
@Serializable
enum class GapTarget {
    /** 시스템 사용 기록에서 읽는 앱 사용 구간과 화면 켜짐·꺼짐·잠금 해제 */
    @SerialName("app_usage") APP_USAGE,
    @SerialName("notification") NOTIFICATION,
    @SerialName("wifi") WIFI,
    @SerialName("sms") SMS,
}

/**
 * 기록이 비어 있는 구간
 *
 * @property targets 기록이 비어 있는 기록 종류. 기본값은 모든 종류이고, 이 필드가 없던 때 저장된 공백도 복원하면 모든 종류
 * @property time [start]와 같아야 하며 `copy(start = …)`를 쓸 때 함께 바꿀 것.
 */
@Serializable
@SerialName("gap")
data class GapRecord(
    val start: Long,
    val end: Long,
    val cause: GapCause,
    val targets: List<GapTarget> = GapTarget.entries.toList(),
    @SerialName("t") override val time: Long = start,
) : UsageLogRecord

/** 문자 방향 */
@Serializable
enum class SmsDirection {
    @SerialName("received") RECEIVED,
    @SerialName("sent") SENT,
}

/**
 * 문자 상대
 *
 * @property name 연락처 표시 이름. 연락처 권한이 없거나 연락처에 없으면 null
 */
@Serializable
data class SmsPeer(val address: String, val name: String? = null)

/**
 * 문자 저장소에서 읽은 받은·보낸 문자 기록
 *
 * @property messageKey `sms:<_id>:<date>`나 `mms:<_id>:<date>`. 폰과 PC가 같은 문자를 한 번만 쌓는 데 씀
 * @property peers 받은 문자는 보낸 사람, 보낸 문자는 받는 사람 목록
 * @property subject MMS 제목
 * @property attachments 본문 외 첨부 수
 * @property incomplete MMS 파트·주소를 끝내 다 읽지 못해 본문·상대·첨부 수가 빠졌을 수 있으면 true
 */
@Serializable
@SerialName("sms")
data class SmsRecord(
    @SerialName("t") override val time: Long,
    val messageKey: String,
    val direction: SmsDirection,
    val peers: List<SmsPeer>,
    val subject: String? = null,
    val text: String? = null,
    val mms: Boolean,
    val attachments: Int = 0,
    val incomplete: Boolean = false,
) : UsageLogRecord

/** DB에 저장된 기록과 그 행 id */
data class StoredUsageLogRecord(val id: Long, val record: UsageLogRecord)
