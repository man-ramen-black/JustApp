package com.black.feature.usagelog.data

import android.content.Context
import com.black.core.system.OpenUsageSession
import com.black.feature.usagelog.data.datastore.UsageLogDataStore
import com.black.feature.usagelog.model.CollectionOffState
import com.black.feature.usagelog.model.LastSendResult
import com.black.feature.usagelog.model.SentDatabaseState
import com.black.feature.usagelog.model.SmsProgress
import com.black.feature.usagelog.model.WifiState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 기기 사용 기록의 수집 설정, 집 SSID, 수집 진행 상태, 전송 설정 저장·조회 */
class UsageLogSettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = UsageLogDataStore(context)

    val collectionEnabled: Flow<Boolean> get() = dataStore.getCollectionEnabledFlow()

    suspend fun isCollectionEnabled(): Boolean = dataStore.getCollectionEnabled()

    suspend fun setCollectionEnabled(enabled: Boolean): Result<Unit> = dataStore.updateCollectionEnabled(enabled)

    /**
     * 수집을 끈 시점과 끌 때 아직 읽지 않은 범위의 시작
     *
     * null이면 끈 기록이 없음.
     */
    suspend fun getCollectionOff(): CollectionOffState? = dataStore.getCollectionOffState()

    /**
     * 수집을 끈 시점 저장
     *
     * null이면 끈 기록을 지움.
     */
    suspend fun setCollectionOff(state: CollectionOffState?): Result<Unit> = dataStore.updateCollectionOffState(state)

    val homeSsids: Flow<Set<String>> get() = dataStore.getHomeSsidsFlow()

    suspend fun getHomeSsids(): Set<String> = dataStore.getHomeSsids()

    suspend fun addHomeSsid(ssid: String): Result<Unit> = dataStore.addHomeSsid(ssid)

    suspend fun removeHomeSsid(ssid: String): Result<Unit> = dataStore.removeHomeSsid(ssid)

    suspend fun getUsageCursor(): Long = dataStore.getUsageCursor()

    suspend fun getOpenSession(): OpenUsageSession? = dataStore.getOpenSession()

    /**
     * 열린 구간과 커서를 한 번에 저장
     *
     * 둘 다 저장되거나 하나도 저장되지 않음. [session]이 null이면 열린 구간을 지움.
     */
    suspend fun setUsageProgress(session: OpenUsageSession?, cursor: Long): Result<Unit> =
        dataStore.updateUsageProgress(session, cursor)

    /**
     * 마지막 Wi-Fi 상태
     *
     * 저장값이 없으면 `WifiState(false, null)`.
     */
    suspend fun getLastWifiState(): WifiState = dataStore.getLastWifiState()

    suspend fun setLastWifiState(state: WifiState): Result<Unit> = dataStore.updateLastWifiState(state)

    /**
     * 설치 식별자
     *
     * 없으면 만들어 저장하며, 저장이 실패하면 실패 결과.
     */
    suspend fun getInstallId(): Result<String> = dataStore.getInstallId()

    /**
     * 전송에 쓰던 기록 DB와 그 DB의 미전송 기록을 마지막으로 모두 보낸 시각
     *
     * null이면 아직 확인한 적이 없음.
     */
    suspend fun getSentDatabase(): SentDatabaseState? = dataStore.getSentDatabaseState()

    suspend fun setSentDatabase(state: SentDatabaseState): Result<Unit> = dataStore.updateSentDatabaseState(state)

    /**
     * 다시 만들어진 기록 DB로 바꾸며 설치 식별자를 새로 만듦
     *
     * 새 설치 식별자와 [state]는 함께 저장되거나 하나도 저장되지 않음.
     */
    suspend fun replaceDatabase(state: SentDatabaseState): Result<Unit> = dataStore.replaceDatabase(state)

    val webhookUrl: Flow<String> get() = dataStore.getWebhookUrlFlow()

    suspend fun getWebhookUrl(): String = dataStore.getWebhookUrl()

    suspend fun setWebhookUrl(url: String): Result<Unit> = dataStore.updateWebhookUrl(url)

    val encryptionKey: Flow<String> get() = dataStore.getEncryptionKeyFlow()

    suspend fun getEncryptionKey(): String = dataStore.getEncryptionKey()

    suspend fun setEncryptionKey(key: String): Result<Unit> = dataStore.updateEncryptionKey(key)

    /**
     * 암호화 키 보장
     *
     * 없으면 만들어 저장하며, 저장이 실패하면 실패 결과.
     */
    suspend fun ensureEncryptionKey(): Result<String> = dataStore.ensureEncryptionKey()

    /**
     * 마지막으로 전송한 묶음 순번
     *
     * 0이면 아직 보낸 묶음이 없음.
     */
    suspend fun getSendSequence(): Long = dataStore.getSendSequence()

    suspend fun setSendSequence(sequence: Long): Result<Unit> = dataStore.updateSendSequence(sequence)

    val lastSendResult: Flow<LastSendResult?> get() = dataStore.getLastSendResultFlow()

    suspend fun setLastSendResult(result: LastSendResult): Result<Unit> = dataStore.updateLastSendResult(result)

    /**
     * 문자 수집 진행 상태
     *
     * null이면 문자를 아직 읽은 적이 없음.
     */
    suspend fun getSmsProgress(): SmsProgress? = dataStore.getSmsProgress()

    suspend fun setSmsProgress(progress: SmsProgress): Result<Unit> = dataStore.updateSmsProgress(progress)

    /**
     * 알림 접근 연결이 살아 있던 것으로 마지막에 확인한 시각
     *
     * 0이면 기록이 없음.
     */
    suspend fun getListenerAliveAt(): Long = dataStore.getListenerAliveAt()

    suspend fun setListenerAliveAt(time: Long): Result<Unit> = dataStore.updateListenerAliveAt(time)

    /**
     * 문자 수집 진행 상태 저장값이 있는지 여부
     *
     * [getSmsProgress]가 null인데 true면 저장값이 손상돼 복원하지 못한 것.
     */
    suspend fun hasSmsProgress(): Boolean = dataStore.hasSmsProgress()
}
