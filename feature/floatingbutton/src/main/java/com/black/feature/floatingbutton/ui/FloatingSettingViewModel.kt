package com.black.feature.floatingbutton.ui

import androidx.annotation.StringRes
import com.black.core.tool.ToolToggleResult
import com.black.core.ui.component.OverlayPositionInput
import com.black.core.util.AppPermission
import com.black.core.util.OverlayPermissionStatus
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.feature.floatingbutton.R
import com.black.feature.floatingbutton.data.datastore.FloatingDataStore
import com.black.feature.floatingbutton.service.FloatingButtonController
import com.black.feature.floatingbutton.service.FloatingButtonToggle
import com.black.feature.floatingbutton.ui.FloatingSettingScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** [FloatingSettingScreen]의 상태·이벤트 관리 ViewModel */
@HiltViewModel
class FloatingSettingViewModel @Inject constructor(
    private val controller: FloatingButtonController,
    private val overlayPermissionStatus: OverlayPermissionStatus,
    private val dataStore: FloatingDataStore,
    private val toggle: FloatingButtonToggle,
) : EventViewModel() {

    /** 플로팅 버튼 설정 화면 일회성 이벤트 */
    sealed class FloatingSettingEvent : ViewModelEvent

    /** 이 앱의 다른 앱 위에 표시 권한 설정 화면 이동 */
    data object EventOpenOverlaySettings : FloatingSettingEvent()
    /** 플로팅 버튼 접근성 서비스 설정 화면 이동 */
    data object EventOpenAccessibilitySettings : FloatingSettingEvent()
    /** 문자열 리소스 토스트 표시 */
    data class EventShowToast(@StringRes val messageResId: Int) : FloatingSettingEvent()

    private val mutableUiState = MutableStateFlow(FloatingSettingUiState())
    val uiState: StateFlow<FloatingSettingUiState> = mutableUiState.asStateFlow()

    init {
        // 스위치는 낙관적으로 바꾸지 않고 서비스 실행 여부를 따름(알림·바로가기로 켜고 끈 경우도 반영)
        launch {
            controller.running.collect { running ->
                mutableUiState.update { it.copy(running = running) }
            }
        }
        // 저장된 표시 위치는 처음 한 번만 읽어 입력 칸에 채움(이후 입력은 이 화면이 소유)
        launch {
            val position = dataStore.getPositionFlow().first()
            mutableUiState.update { it.copy(positionInput = OverlayPositionInput.from(position)) }
        }
        refreshStatus()
    }

    /** 설정 앱에서 바뀔 수 있는 권한·접근성 서비스 상태 재조회 */
    fun refreshStatus() {
        mutableUiState.update {
            it.copy(
                overlayPermissionGranted = overlayPermissionStatus.canDrawOverlays(),
                accessibilityServiceEnabled = controller.isAccessibilityServiceEnabled(),
            )
        }
    }

    /** 플로팅 버튼 서비스 시작·중지 */
    fun setRunning(running: Boolean) {
        when (val result = toggle.setEnabled(running)) {
            is ToolToggleResult.PermissionRequired -> when (result.permission) {
                AppPermission.OVERLAY -> showOverlayPermissionDialog()
                else -> Unit
            }
            is ToolToggleResult.Failed -> sendEvent(EventShowToast(result.messageResId))
            ToolToggleResult.Done -> Unit
        }
    }

    fun showOverlayPermissionDialog() {
        mutableUiState.update { it.copy(showOverlayPermissionDialog = true) }
    }

    fun dismissOverlayPermissionDialog() {
        mutableUiState.update { it.copy(showOverlayPermissionDialog = false) }
    }

    /** 권한 안내 다이얼로그를 닫고 이 앱의 권한 스위치가 있는 설정 화면으로 이동 */
    fun openOverlaySettings() {
        dismissOverlayPermissionDialog()
        sendEvent(EventOpenOverlaySettings)
    }

    fun openAccessibilitySettings() {
        sendEvent(EventOpenAccessibilitySettings)
    }

    /** 표시 위치 입력 반영과 저장, 저장에 실패하면 토스트 이벤트 */
    fun updatePosition(input: OverlayPositionInput) {
        mutableUiState.update { it.copy(positionInput = input) }
        launch {
            dataStore.putPosition(input.toPosition())
                .onFailure { sendEvent(EventShowToast(R.string.floating_setting_save_failed)) }
        }
    }
}
