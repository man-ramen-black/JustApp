package com.black.feature.usagelog.ui

import androidx.annotation.StringRes
import com.black.core.crypto.AesGcmCipher
import com.black.core.network.discord.DiscordWebhook
import com.black.core.util.InstalledAppResolver
import com.black.core.util.Log
import com.black.core.util.UsageAccessStatus
import com.black.core.util.runSuspendCatching
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.feature.usagelog.R
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.data.usecase.SmsCollector
import com.black.feature.usagelog.data.usecase.UsageLogCollectionController
import com.black.feature.usagelog.data.usecase.UsageStatsCollector
import com.black.feature.usagelog.model.NotificationPostedRecord
import com.black.feature.usagelog.model.NotificationRemovedRecord
import com.black.feature.usagelog.model.SendReason
import com.black.feature.usagelog.model.StoredUsageLogRecord
import com.black.feature.usagelog.ui.UsageLogScreen
import com.black.feature.usagelog.worker.UsageLogScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** [UsageLogScreen]의 상태·이벤트 관리 ViewModel */
@HiltViewModel
class UsageLogViewModel @Inject constructor(
    private val settings: UsageLogSettingsRepository,
    repository: UsageLogRepository,
    private val controller: UsageLogCollectionController,
    private val collector: UsageStatsCollector,
    private val smsCollector: SmsCollector,
    private val status: UsageLogSystemStatus,
    private val usageAccessStatus: UsageAccessStatus,
    private val installedAppResolver: InstalledAppResolver,
    private val scheduler: UsageLogScheduler,
) : EventViewModel() {

    /** 기기 사용 기록 화면 일회성 이벤트 */
    sealed class UsageLogEvent : ViewModelEvent

    /** 사용 정보 접근 설정 화면 이동 */
    data object EventOpenUsageAccessSettings : UsageLogEvent()
    /** 알림 접근 설정 화면 이동 */
    data object EventOpenNotificationAccessSettings : UsageLogEvent()
    /**
     * 권한을 고를 앱 정보 화면 이동
     *
     * 특정 권한 화면으로 바로 가는 공개 인텐트가 없어 앱 정보 화면을 엶.
     */
    data object EventOpenAppPermissionSettings : UsageLogEvent()
    /** 기기 위치 설정 화면 이동 */
    data object EventOpenLocationSourceSettings : UsageLogEvent()
    /** 배터리 최적화 설정 화면 이동 */
    data object EventOpenBatteryOptimizationSettings : UsageLogEvent()
    /** 문자열 리소스 토스트 표시 */
    data class EventShowToast(@StringRes val messageResId: Int) : UsageLogEvent()

    /**
     * 암호화 키 클립보드 복사
     *
     * 화면에 닿기 전까지 쌓여 있을 수 있는 이벤트에 키 원문을 담지 않도록 화면이 [uiState]에서 키를 읽음.
     */
    data object EventCopyEncryptionKey : UsageLogEvent()

    private var collectionToggleJob: Job? = null

    private val mutableUiState = MutableStateFlow(UsageLogUiState())
    val uiState: StateFlow<UsageLogUiState> = mutableUiState.asStateFlow()

    init {
        refreshSystemStatus()
        // 화면 진입 때 사라진 주기 작업 예약 복구
        launch { runLoggingFailure("작업 예약 복구") { controller.ensureScheduled() } }
        // 스위치·집 Wi-Fi·최근 기록은 저장된 값을 따름(저장 실패 시 이전 값으로 표시)
        launch {
            settings.collectionEnabled.collect { enabled ->
                mutableUiState.update { it.copy(collectionEnabled = enabled) }
            }
        }
        launch {
            settings.homeSsids.collect { ssids ->
                mutableUiState.update { it.copy(homeSsids = ssids.sorted()) }
            }
        }
        launch {
            settings.webhookUrl.collect { url ->
                mutableUiState.update {
                    it.copy(webhookUrl = url, webhookUrlValid = DiscordWebhook.isValidUrl(url))
                }
            }
        }
        launch {
            settings.encryptionKey.collect { key ->
                mutableUiState.update { it.copy(encryptionKey = key) }
            }
        }
        launch {
            settings.lastSendResult.collect { result ->
                mutableUiState.update { it.copy(lastSendResult = result) }
            }
        }
        launch {
            repository.unsentCount().collect { count ->
                mutableUiState.update { it.copy(pendingCount = count) }
            }
        }
        launch {
            // 앱 이름 조회가 블로킹 호출이라 화면용 항목 변환은 IO 디스패처에서 실행
            repository.recentRecords(RECENT_RECORD_LIMIT)
                .map(::toRecordItems)
                .flowOn(Dispatchers.IO)
                .collect { records ->
                    mutableUiState.update { it.copy(recentRecords = records) }
                }
        }
    }

    /** 설정 앱에서 바뀔 수 있는 권한·위치 설정과 현재 Wi-Fi 이름 재조회 */
    private fun refreshSystemStatus() {
        mutableUiState.update {
            it.copy(
                usageAccessGranted = usageAccessStatus.isUsageAccessGranted(),
                notificationAccessGranted = status.isNotificationAccessGranted(),
                fineLocationGranted = status.isFineLocationGranted(),
                approximateLocationOnly = status.isApproximateLocationOnly(),
                backgroundLocationGranted = status.isBackgroundLocationGranted(),
                locationEnabled = status.isLocationEnabled(),
                smsGranted = status.isSmsGranted(),
                contactsGranted = status.isContactsGranted(),
                batteryOptimizationIgnored = status.isBatteryOptimizationIgnored(),
                currentSsid = status.currentSsid(),
            )
        }
    }

    /**
     * 권한과 현재 Wi-Fi 이름을 다시 읽고 수집
     *
     * 권한을 허용하고 돌아온 직후의 기록을 바로 반영함.
     */
    fun refreshStatus() {
        refreshSystemStatus()
        launch {
            runLoggingFailure("수집") { collector.collect() }
            runLoggingFailure("문자 수집") { smsCollector.collect() }
        }
    }

    /**
     * [block] 실행
     *
     * 조회·저장 실패로 앱이 종료되지 않도록 [runSuspendCatching]이 실패로 담은 예외는 [action] 이름과 예외 클래스 이름만 로그로 남김.
     */
    private suspend fun runLoggingFailure(action: String, block: suspend () -> Unit) {
        runSuspendCatching { block() }.onFailure {
            Log.w("[UsageLogViewModel] $action 실패: ${it.javaClass.simpleName}")
        }
    }

    fun setCollectionEnabled(enabled: Boolean) {
        // 켜기·끄기가 진행 중이면 겹치지 않도록 새 요청 무시
        if (collectionToggleJob?.isActive == true) {
            return
        }
        collectionToggleJob = launch {
            val result = if (enabled) controller.enable() else controller.disable()
            result.onFailure { sendEvent(EventShowToast(R.string.usage_log_save_failed)) }
        }
    }

    /**
     * 지금 연결된 Wi-Fi를 집 Wi-Fi로 등록
     *
     * 누를 때 읽은 이름이 버튼에 표시된 이름과 다르면 표시와 다른 Wi-Fi를 등록하지 않도록 표시만 갱신함.
     * 이름을 읽을 수 없으면 안내 토스트를 보냄.
     */
    fun registerCurrentWifi() {
        val ssid = status.currentSsid()
        if (ssid != mutableUiState.value.currentSsid) {
            mutableUiState.update { it.copy(currentSsid = ssid) }
            return
        }
        if (ssid == null) {
            sendEvent(EventShowToast(R.string.usage_log_wifi_unknown))
            return
        }
        launch {
            settings.addHomeSsid(ssid).onFailure { sendEvent(EventShowToast(R.string.usage_log_save_failed)) }
        }
    }

    fun removeHomeWifi(ssid: String) {
        launch {
            settings.removeHomeSsid(ssid).onFailure { sendEvent(EventShowToast(R.string.usage_log_save_failed)) }
        }
    }

    /**
     * 웹후크 주소 저장
     *
     * 입력마다 호출되며 앞뒤 공백을 제거해 저장함. 주소는 로그에 남기지 않음.
     */
    fun updateWebhookUrl(text: String) {
        launch {
            settings.setWebhookUrl(text.trim()).onFailure { sendEvent(EventShowToast(R.string.usage_log_save_failed)) }
        }
    }

    fun copyEncryptionKey() {
        sendEvent(EventCopyEncryptionKey)
    }

    fun requestRegenerateKey() {
        mutableUiState.update { it.copy(showRegenerateKeyConfirm = true) }
    }

    fun dismissRegenerateKey() {
        mutableUiState.update { it.copy(showRegenerateKeyConfirm = false) }
    }

    /**
     * 암호화 키를 새로 만들어 저장
     *
     * 이 뒤 전송분부터 새 키로 암호화함. 저장이 실패해도 대화상자는 닫음.
     */
    fun confirmRegenerateKey() {
        dismissRegenerateKey()
        launch {
            settings.setEncryptionKey(AesGcmCipher.encodeKey(AesGcmCipher.generateKey()))
                .onFailure { sendEvent(EventShowToast(R.string.usage_log_save_failed)) }
        }
    }

    /**
     * 지금 보내기
     *
     * 저장된 웹후크 주소와 암호화 키가 올바르면 수동 전송을 예약함.
     * 아니면 전송 작업이 아무것도 보내지 않고 끝나므로 그 이유를 안내 토스트로 보냄.
     * 대기 기록이 0건이어도 예약하는데, 전송 작업이 먼저 수집해 새 앱 사용·문자 기록이 생길 수 있기 때문.
     * 그 작업이 수집 뒤에도 보낼 기록이 없어 끝나면 그때 안내 토스트를 보내며, 화면을 떠난 뒤 끝나면 안내하지 않음.
     */
    fun sendNow() {
        val currentState = mutableUiState.value
        val blockedMessageResId = when {
            !currentState.webhookUrlValid -> R.string.usage_log_webhook_invalid
            AesGcmCipher.decodeKey(currentState.encryptionKey) == null -> R.string.usage_log_key_missing
            else -> null
        }
        if (blockedMessageResId != null) {
            sendEvent(EventShowToast(blockedMessageResId))
            return
        }
        val requestId = scheduler.enqueueSend(SendReason.MANUAL)
        launch {
            if (scheduler.awaitNothingToSend(requestId)) {
                sendEvent(EventShowToast(R.string.usage_log_nothing_to_send))
            }
        }
    }

    fun openUsageAccessSettings() {
        sendEvent(EventOpenUsageAccessSettings)
    }

    fun openNotificationAccessSettings() {
        sendEvent(EventOpenNotificationAccessSettings)
    }

    /**
     * 위치 항상 허용을 고를 설정 화면이나 기기 위치 설정 화면 이동
     *
     * 권한 창으로 요청하면 앱 사용 중 허용 창과 항상 허용 설정 이동을 두 번에 나눠 거쳐야 하므로,
     * 처음부터 설정 화면에서 항상 허용과 정확한 위치를 고르게 함.
     * 권한이 모두 있으면 기기 위치 설정이 꺼져 있을 때만 위치 설정 화면으로 이동함.
     */
    fun openLocationSettings() {
        when {
            !status.isFineLocationGranted() || !status.isBackgroundLocationGranted() -> {
                sendEvent(EventOpenAppPermissionSettings)
            }
            !status.isLocationEnabled() -> sendEvent(EventOpenLocationSourceSettings)
        }
    }

    fun openAppPermissionSettings() {
        sendEvent(EventOpenAppPermissionSettings)
    }

    fun openBatteryOptimizationSettings() {
        sendEvent(EventOpenBatteryOptimizationSettings)
    }

    /**
     * 저장된 기록을 화면용 항목으로 변환
     *
     * 알림 제거 기록의 앱 이름은 같은 목록의 같은 key 알림 게시 기록에서 가져오고, 없을 때만 패키지별로 기억해 두는 조회([InstalledAppResolver.cachedLabel])를 씀.
     */
    private fun toRecordItems(records: List<StoredUsageLogRecord>): List<UsageLogRecordItem> {
        val postedAppNames = records.mapNotNull { it.record as? NotificationPostedRecord }
            .associate { it.key to it.appName }
        return records.map { stored ->
            val record = stored.record
            val appLabel = (record as? NotificationRemovedRecord)?.let { removed ->
                postedAppNames[removed.key]
                    ?: installedAppResolver.cachedLabel(removed.packageName)
            }
            UsageLogRecordItem(stored.id, record, appLabel)
        }
    }

    private companion object {
        const val RECENT_RECORD_LIMIT = 100
    }
}
