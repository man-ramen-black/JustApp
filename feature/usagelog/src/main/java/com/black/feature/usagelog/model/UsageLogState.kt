package com.black.feature.usagelog.model

import kotlinx.serialization.Serializable

/**
 * 마지막으로 확인한 Wi-Fi 연결 상태
 *
 * DataStore에 JSON 문자열로 저장됨.
 */
@Serializable
data class WifiState(val connected: Boolean, val ssid: String? = null)

/**
 * 수집을 끈 시점과 끌 때 아직 읽지 않은 범위의 시작
 *
 * DataStore에 JSON 문자열로 저장됨.
 * 알림·Wi-Fi는 실시간으로 기록해 [offAt]부터 비고, 앱 사용·문자는 주기 수집으로 읽어 마지막으로 읽은 곳부터 비므로 종류마다 공백 시작이 다름.
 *
 * @property offAt 수집을 끈 시각
 * @property appUsageSince 앱 사용 기록을 아직 읽지 않은 범위의 시작(커서와 열린 구간 시작 중 이른 쪽, [offAt] 이하)
 * @property smsSince 문자를 아직 읽지 않은 범위의 시작([offAt] 이하). 문자 읽기 권한이 없어 문자를 모으지 않던 때는 [offAt]
 */
@Serializable
data class CollectionOffState(val offAt: Long, val appUsageSince: Long, val smsSince: Long) {

    /**
     * [now]에 다시 켤 때 남길 공백 기록
     *
     * [offAt]부터 [now]까지 모든 종류의 공백과, 그보다 앞서 비기 시작한 앱 사용·문자 공백을 시작 시각 순으로 돌려줌.
     */
    fun gapsUntil(now: Long): List<GapRecord> = listOfNotNull(
        GapRecord(appUsageSince, offAt, GapCause.COLLECTION_OFF, listOf(GapTarget.APP_USAGE)).takeIf { appUsageSince < offAt },
        GapRecord(smsSince, offAt, GapCause.COLLECTION_OFF, listOf(GapTarget.SMS)).takeIf { smsSince < offAt },
        GapRecord(offAt, now, GapCause.COLLECTION_OFF),
    ).sortedBy { it.start }
}

/**
 * 문자 수집 진행 상태
 *
 * DataStore에 JSON 문자열로 저장됨.
 *
 * @property floor 이 시각 전 문자는 읽지 않음(수집을 켠 시각이나 문자를 처음 읽은 시각)
 * @property cursor 마지막으로 읽은 구간의 끝
 * @property seenKeys 마지막으로 읽은 구간에서 이미 기록한 문자 키
 */
@Serializable
data class SmsProgress(val floor: Long, val cursor: Long, val seenKeys: Set<String> = emptySet())

/**
 * 전송에 쓰던 기록 DB와 그 DB의 미전송 기록을 마지막으로 모두 보낸 시각
 *
 * DataStore에 JSON 문자열로 저장되며, 기록 DB의 식별자와 비교해 DB가 다시 만들어졌는지 알아챔.
 *
 * @property databaseId 기록 DB 식별자
 * @property allSentAt 미전송 기록이 없음을 마지막으로 확인한 시각이며, DB가 다시 만들어졌을 때 잃은 구간의 시작
 */
@Serializable
data class SentDatabaseState(val databaseId: String, val allSentAt: Long)
