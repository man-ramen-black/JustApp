package com.black.feature.tvremote.ui

import androidx.annotation.StringRes
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.feature.tvremote.R
import com.black.feature.tvremote.data.TvRemoteRepository
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.model.TvRemoteSupport
import com.black.feature.tvremote.ui.TvRemoteScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** [TvRemoteScreen]의 상태·이벤트 관리 ViewModel */
@HiltViewModel
class TvRemoteViewModel @Inject constructor(
    private val repository: TvRemoteRepository,
    private val systemControl: TvRemoteSystemControl,
) : EventViewModel() {

    /** TV 리모컨 화면 일회성 이벤트 */
    sealed class TvRemoteEvent : ViewModelEvent

    /** 문자열 리소스 토스트 표시 */
    data class EventShowToast(@StringRes val messageResId: Int) : TvRemoteEvent()

    /** 이 기기의 블루투스 설정 화면 표시(TV 기기와 페어링) */
    data object EventOpenBluetoothSettings : TvRemoteEvent()

    private val mutableUiState = MutableStateFlow(TvRemoteUiState())
    val uiState: StateFlow<TvRemoteUiState> = mutableUiState.asStateFlow()

    init {
        launch {
            repository.settings.collect { settings ->
                mutableUiState.update {
                    it.copy(
                        settingsLoaded = true,
                        targetAddress = settings.targetAddress,
                        targetName = settings.targetName,
                        // 처음 불러올 때만 대상 기기가 없으면 연결 설정을 펼침, 이후에는 사용자가 고른 펼침 상태 유지
                        settingsExpanded = if (it.settingsLoaded) it.settingsExpanded else settings.targetAddress == null,
                    )
                }
            }
        }
        launch {
            systemControl.connectionState.collect { state ->
                mutableUiState.update { it.copy(connectionState = state) }
            }
        }
    }

    /** 권한·블루투스·페어링 목록·배터리 최적화 예외와 HID 지원 여부 다시 조회 */
    fun refreshStatus() {
        val permissionGranted = systemControl.hasBluetoothPermission()
        val bluetoothEnabled = systemControl.isBluetoothEnabled()
        val pairedDevices = if (permissionGranted && bluetoothEnabled) systemControl.pairedDevices() else emptyList()
        mutableUiState.update {
            it.copy(
                permissionGranted = permissionGranted,
                bluetoothEnabled = bluetoothEnabled,
                pairedDevices = pairedDevices,
                ignoringBatteryOptimizations = systemControl.isIgnoringBatteryOptimizations(),
            )
        }

        // 블루투스가 꺼져 있으면 프로필 서비스가 없어 지원 안 함으로 잘못 판정하므로 켜졌을 때만, 한 번 지원으로 확인하면 다시 묻지 않음
        if (!bluetoothEnabled || mutableUiState.value.support == TvRemoteSupport.SUPPORTED) {
            return
        }
        launch {
            val support = if (systemControl.isHidDeviceSupported()) TvRemoteSupport.SUPPORTED else TvRemoteSupport.UNSUPPORTED
            mutableUiState.update { it.copy(support = support) }
        }
    }

    /** 연결 설정 구획 펼침·접힘 전환 */
    fun toggleSettings() {
        mutableUiState.update { it.copy(settingsExpanded = !it.settingsExpanded) }
    }

    /** 대상 기기 저장 뒤 연결 요청, 저장에 실패하면 토스트 */
    fun selectTarget(device: PairedDevice) {
        launch {
            repository.saveTarget(device)
                .onSuccess { connect() }
                .onFailure { sendEvent(EventShowToast(R.string.tv_remote_save_failed)) }
        }
    }

    /** 저장된 대상 기기 연결 요청, 서비스를 시작하지 못하면 토스트 */
    fun connect() {
        if (!systemControl.connect()) {
            sendEvent(EventShowToast(R.string.tv_remote_start_denied))
        }
    }

    /** 버튼 전송 요청, 서비스를 시작하지 못하면 토스트 */
    fun press(button: TvRemoteButton) {
        if (!systemControl.send(button)) {
            sendEvent(EventShowToast(R.string.tv_remote_start_denied))
        }
    }

    /** 버튼 누르고 있기 요청([release]로 뗌), 서비스를 시작하지 못하면 토스트 */
    fun hold(button: TvRemoteButton) {
        if (!systemControl.hold(button)) {
            sendEvent(EventShowToast(R.string.tv_remote_start_denied))
        }
    }

    /** [hold]로 누른 버튼 떼기 요청, 서비스를 시작하지 못하면 토스트 */
    fun release(button: TvRemoteButton) {
        if (!systemControl.release(button)) {
            sendEvent(EventShowToast(R.string.tv_remote_start_denied))
        }
    }

    /** 버튼을 누르는 홈 화면 바로가기 고정 요청, 런처가 지원하지 않으면 토스트 */
    fun pinShortcut(button: TvRemoteButton) {
        if (!systemControl.requestPinShortcut(button)) {
            sendEvent(EventShowToast(R.string.tv_remote_pin_unsupported))
        }
    }

    /**
     * HID 앱 등록 뒤 블루투스 설정 화면 요청
     *
     * 페어링은 이 기기에서 TV 기기로 검(미박스 실측: 이렇게 페어링하면 미박스가 이 기기를 입력 장치로 기억함).
     * TV 기기는 페어링 직후 이 기기의 SDP 기록에서 HID 서비스를 읽으므로 등록을 먼저 함.
     */
    fun pair() {
        if (!systemControl.prepare()) {
            sendEvent(EventShowToast(R.string.tv_remote_start_denied))
            return
        }
        sendEvent(EventOpenBluetoothSettings)
    }
}
