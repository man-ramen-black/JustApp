package com.black.feature.usagelog.data.datastore

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.black.core.crypto.AesGcmCipher
import com.black.core.data.BaseDataStore
import com.black.core.data.PreferenceUpdate
import com.black.core.data.blackDataStore
import com.black.core.system.OpenUsageSession
import com.black.core.util.JsonUtil
import com.black.feature.usagelog.model.CollectionOffState
import com.black.feature.usagelog.model.LastSendResult
import com.black.feature.usagelog.model.SentDatabaseState
import com.black.feature.usagelog.model.SmsProgress
import com.black.feature.usagelog.model.WifiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * 기기 사용 기록의 수집 설정과 진행 상태 저장소
 *
 * 이 저장소의 읽기·저장·삭제는 값과 키 이름 모두 로그에 남기지 않음([logAccess]).
 * SSID, 열린 구간, 문자 키, 웹후크 주소, 암호화 키, 설치 식별자는 개인 데이터·비밀 값이고,
 * 실사용 앱(`stable`)도 core debug 변형을 써 core 로그가 찍혀 Wi-Fi 상태·전송 결과 저장 로그의 logcat 시각이 곧 집 출발·도착 시각이 되기 때문.
 * 보장 범위는 이 저장소의 로그뿐임.
 * 집 출발·도착 직후 예약되는 전송 작업은 WorkManager 자체 로그와 수집기·업로더의 건수 로그를 남겨, logcat 시각으로 전환 시각을 수 초 오차로 짐작할 수 있음.
 */
class UsageLogDataStore(context: Context) : BaseDataStore(context) {

    companion object {
        /**
         * DataStore 이름(파일은 `datastore/<이름>.preferences_pb`)
         *
         * 암호화 키·웹후크 주소·설치 식별자를 담아 앱 `res/xml/backup_rules.xml`·`data_extraction_rules.xml`에서 이 파일을 백업·기기 이전에서 뺌.
         * 이름을 바꾸면 두 규칙 파일도 함께 고쳐야 하며, 앱의 `AppManifestTest`가 이 상수로 규칙을 확인해 어긋나면 실패함.
         */
        const val DATASTORE_NAME = "usage_log"

        private val Context.usageLogDataStore: DataStore<Preferences> by blackDataStore(name = DATASTORE_NAME)

        private val KEY_COLLECTION_ENABLED = booleanPreferencesKey("UsageLogCollectionEnabled")
        /** 수집을 끈 시각만 저장하던 때의 키, 그때 끈 채로 업데이트한 설치를 위해 읽기만 함 */
        private val KEY_COLLECTION_OFF_SINCE = longPreferencesKey("UsageLogCollectionOffSince")
        private val KEY_COLLECTION_OFF_STATE = stringPreferencesKey("UsageLogCollectionOffState")
        private val KEY_HOME_SSIDS = stringSetPreferencesKey("UsageLogHomeSsids")
        private val KEY_USAGE_CURSOR = longPreferencesKey("UsageLogUsageCursor")
        private val KEY_OPEN_SESSION = stringPreferencesKey("UsageLogOpenSession")
        private val KEY_LAST_WIFI_STATE = stringPreferencesKey("UsageLogLastWifiState")
        private val KEY_INSTALL_ID = stringPreferencesKey("UsageLogInstallId")
        private val KEY_WEBHOOK_URL = stringPreferencesKey("UsageLogWebhookUrl")
        private val KEY_ENCRYPTION_KEY = stringPreferencesKey("UsageLogEncryptionKey")
        private val KEY_SEND_SEQUENCE = longPreferencesKey("UsageLogSendSequence")
        private val KEY_LAST_SEND_RESULT = stringPreferencesKey("UsageLogLastSendResult")
        private val KEY_SMS_PROGRESS = stringPreferencesKey("UsageLogSmsProgress")
        private val KEY_LISTENER_ALIVE_AT = longPreferencesKey("UsageLogListenerAliveAt")
        private val KEY_SENT_DATABASE = stringPreferencesKey("UsageLogSentDatabase")
    }

    override fun getDataStore(context: Context): DataStore<Preferences> = context.usageLogDataStore

    override val logAccess: Boolean = false

    fun getCollectionEnabledFlow(): Flow<Boolean> = flow(KEY_COLLECTION_ENABLED).map { it ?: false }

    fun getHomeSsidsFlow(): Flow<Set<String>> = flow(KEY_HOME_SSIDS).map { it ?: emptySet() }

    suspend fun getCollectionEnabled(): Boolean = get(KEY_COLLECTION_ENABLED, false)

    suspend fun updateCollectionEnabled(enabled: Boolean): Result<Unit> = update(KEY_COLLECTION_ENABLED, enabled)

    /**
     * 수집을 끈 시점
     *
     * 끈 기록이 없거나 복원할 수 없으면 null.
     * 끈 시각만 저장하던 때의 값이 남아 있으면 모든 종류가 그 시각부터 빈 것으로 돌려줌.
     */
    suspend fun getCollectionOffState(): CollectionOffState? {
        val json = get(KEY_COLLECTION_OFF_STATE, "")
        if (json.isNotEmpty()) {
            return JsonUtil.from<CollectionOffState>(json, true, logInput = false)
        }
        val legacyOffSince = get(KEY_COLLECTION_OFF_SINCE, 0L)
        return if (legacyOffSince > 0) CollectionOffState(legacyOffSince, legacyOffSince, legacyOffSince) else null
    }

    /**
     * 수집을 끈 시점 저장
     *
     * null이면 끈 기록을 지우며, 끈 시각만 저장하던 때의 키도 함께 지움.
     */
    suspend fun updateCollectionOffState(state: CollectionOffState?): Result<Unit> {
        val json = state?.let {
            JsonUtil.to(it, true) ?: return Result.failure(IllegalStateException("수집 끈 시점 직렬화 실패"))
        }
        return updateAll(
            PreferenceUpdate(KEY_COLLECTION_OFF_STATE, json),
            PreferenceUpdate<Long>(KEY_COLLECTION_OFF_SINCE, null),
        )
    }

    /**
     * 끈 시각만 저장하던 때의 값을 그대로 저장
     *
     * 업데이트 전 상태를 만드는 테스트에만 사용.
     */
    @VisibleForTesting
    suspend fun updateLegacyCollectionOffSince(time: Long): Result<Unit> = update(KEY_COLLECTION_OFF_SINCE, time)

    suspend fun getHomeSsids(): Set<String> = get(KEY_HOME_SSIDS, emptySet())

    /**
     * 집 SSID 추가
     *
     * 읽고 쓰기를 한 번에 처리.
     */
    suspend fun addHomeSsid(ssid: String): Result<Unit> =
        updateWith(KEY_HOME_SSIDS, emptySet()) { it + ssid }.map { }

    /**
     * 집 SSID 삭제
     *
     * 읽고 쓰기를 한 번에 처리.
     */
    suspend fun removeHomeSsid(ssid: String): Result<Unit> =
        updateWith(KEY_HOME_SSIDS, emptySet()) { it - ssid }.map { }

    suspend fun getUsageCursor(): Long = get(KEY_USAGE_CURSOR, 0L)

    /**
     * 열린 구간과 커서를 DataStore `edit` 한 번에 저장
     *
     * 하나만 저장된 채 끊기면 다음 수집이 이미 반영한 이벤트를 열린 구간에 다시 이어 붙이므로 함께 저장.
     * [session]이 null이면 열린 구간 저장값을 삭제.
     */
    suspend fun updateUsageProgress(session: OpenUsageSession?, cursor: Long): Result<Unit> {
        val json = session?.let {
            JsonUtil.to(it, true) ?: return Result.failure(IllegalStateException("열린 구간 직렬화 실패"))
        }
        return updateAll(
            PreferenceUpdate(KEY_OPEN_SESSION, json),
            PreferenceUpdate(KEY_USAGE_CURSOR, cursor),
        )
    }

    /**
     * 열린 구간
     *
     * 저장값이 없거나 복원할 수 없으면 null.
     */
    suspend fun getOpenSession(): OpenUsageSession? {
        val json = get(KEY_OPEN_SESSION, "")
        if (json.isEmpty()) {
            return null
        }
        return JsonUtil.from<OpenUsageSession>(json, true, logInput = false)
    }

    /**
     * 열린 구간 JSON 문자열을 그대로 저장
     *
     * 손상된 저장값 상황을 만드는 테스트에만 사용.
     */
    @VisibleForTesting
    suspend fun updateRawOpenSession(json: String): Result<Unit> = update(KEY_OPEN_SESSION, json)

    /**
     * 마지막 Wi-Fi 상태
     *
     * 저장값이 없거나 복원할 수 없으면 `WifiState(false, null)`.
     */
    suspend fun getLastWifiState(): WifiState {
        val json = get(KEY_LAST_WIFI_STATE, "")
        if (json.isEmpty()) {
            return WifiState(false, null)
        }
        return JsonUtil.from<WifiState>(json, true, logInput = false) ?: WifiState(false, null)
    }

    /** 마지막 Wi-Fi 상태를 SSID 포함 한 키에 한 번에 저장 */
    suspend fun updateLastWifiState(state: WifiState): Result<Unit> {
        val json = JsonUtil.to(state, true)
            ?: return Result.failure(IllegalStateException("Wi-Fi 상태 직렬화 실패"))
        return update(KEY_LAST_WIFI_STATE, json)
    }

    /**
     * 설치 식별자
     *
     * 없으면 UUID를 만들어 저장하며, 확인과 저장을 한 번에 처리해 동시 호출에도 하나만 만들어짐.
     * 저장이 실패하면 식별자가 여러 개 생기지 않도록 실패 결과를 돌려줌.
     */
    suspend fun getInstallId(): Result<String> {
        // 없을 때만 새 UUID 저장
        return updateWith(KEY_INSTALL_ID, "") { saved -> saved.ifEmpty { UUID.randomUUID().toString() } }
    }

    /**
     * 전송에 쓰던 기록 DB 상태
     *
     * 저장값이 없거나 복원할 수 없으면 null.
     */
    suspend fun getSentDatabaseState(): SentDatabaseState? {
        val json = get(KEY_SENT_DATABASE, "")
        if (json.isEmpty()) {
            return null
        }
        return JsonUtil.from<SentDatabaseState>(json, true, logInput = false)
    }

    suspend fun updateSentDatabaseState(state: SentDatabaseState): Result<Unit> {
        val json = JsonUtil.to(state, true)
            ?: return Result.failure(IllegalStateException("기록 DB 상태 직렬화 실패"))
        return update(KEY_SENT_DATABASE, json)
    }

    /**
     * 다시 만들어진 기록 DB로 바꾸며 설치 식별자를 새로 만듦
     *
     * 새 DB의 행 id가 1부터 다시 쓰여 기록 id(`설치 식별자-행 id`)가 이전 것과 겹치지 않도록, 새 설치 식별자와 DB 상태를 DataStore `edit` 한 번에 저장.
     */
    suspend fun replaceDatabase(state: SentDatabaseState): Result<Unit> {
        val json = JsonUtil.to(state, true)
            ?: return Result.failure(IllegalStateException("기록 DB 상태 직렬화 실패"))
        return updateAll(
            PreferenceUpdate(KEY_INSTALL_ID, UUID.randomUUID().toString()),
            PreferenceUpdate(KEY_SENT_DATABASE, json),
        )
    }

    fun getWebhookUrlFlow(): Flow<String> = flow(KEY_WEBHOOK_URL).map { it ?: "" }

    suspend fun getWebhookUrl(): String = get(KEY_WEBHOOK_URL, "")

    suspend fun updateWebhookUrl(url: String): Result<Unit> = update(KEY_WEBHOOK_URL, url)

    fun getEncryptionKeyFlow(): Flow<String> = flow(KEY_ENCRYPTION_KEY).map { it ?: "" }

    suspend fun getEncryptionKey(): String = get(KEY_ENCRYPTION_KEY, "")

    suspend fun updateEncryptionKey(key: String): Result<Unit> = update(KEY_ENCRYPTION_KEY, key)

    /**
     * 암호화 키 보장
     *
     * 없으면 새 키를 만들어 저장하며, 확인과 저장을 한 번에 처리해 동시 호출에도 하나만 만들어짐.
     * 저장이 실패하면 키가 여러 개 생기지 않도록 실패 결과를 돌려줌.
     */
    suspend fun ensureEncryptionKey(): Result<String> {
        // 없을 때만 새 키 저장
        return updateWith(KEY_ENCRYPTION_KEY, "") { saved ->
            saved.ifEmpty { AesGcmCipher.encodeKey(AesGcmCipher.generateKey()) }
        }
    }

    suspend fun getSendSequence(): Long = get(KEY_SEND_SEQUENCE, 0L)

    suspend fun updateSendSequence(sequence: Long): Result<Unit> = update(KEY_SEND_SEQUENCE, sequence)

    /**
     * 마지막 전송 결과 흐름
     *
     * 저장값이 없거나 복원할 수 없으면 null.
     */
    fun getLastSendResultFlow(): Flow<LastSendResult?> = flow(KEY_LAST_SEND_RESULT).map { json ->
        if (json.isNullOrEmpty()) null else JsonUtil.from<LastSendResult>(json, true, JsonUtil.kotlinSerializationCompact, logInput = false)
    }

    suspend fun updateLastSendResult(result: LastSendResult): Result<Unit> {
        val json = JsonUtil.to(result, true, JsonUtil.kotlinSerializationCompact)
            ?: return Result.failure(IllegalStateException("전송 결과 직렬화 실패"))
        return update(KEY_LAST_SEND_RESULT, json)
    }

    /**
     * 문자 수집 진행 상태
     *
     * 저장값이 없거나 복원할 수 없으면 null.
     */
    suspend fun getSmsProgress(): SmsProgress? {
        val json = get(KEY_SMS_PROGRESS, "")
        if (json.isEmpty()) {
            return null
        }
        return JsonUtil.from<SmsProgress>(json, true, logInput = false)
    }

    suspend fun getListenerAliveAt(): Long = get(KEY_LISTENER_ALIVE_AT, 0L)

    suspend fun updateListenerAliveAt(time: Long): Result<Unit> = update(KEY_LISTENER_ALIVE_AT, time)

    /** 문자 수집 진행 상태 저장값이 있는지 여부(복원할 수 없는 값도 있음으로 봄) */
    suspend fun hasSmsProgress(): Boolean = get(KEY_SMS_PROGRESS, "").isNotEmpty()

    /**
     * 문자 수집 진행 상태 JSON 문자열을 그대로 저장
     *
     * 손상된 저장값 상황을 만드는 테스트에만 사용.
     */
    @VisibleForTesting
    suspend fun updateRawSmsProgress(json: String): Result<Unit> = update(KEY_SMS_PROGRESS, json)

    /** 문자 수집 진행 상태를 한 키에 한 번에 저장 */
    suspend fun updateSmsProgress(progress: SmsProgress): Result<Unit> {
        val json = JsonUtil.to(progress, true)
            ?: return Result.failure(IllegalStateException("문자 수집 진행 상태 직렬화 실패"))
        return update(KEY_SMS_PROGRESS, json)
    }
}
