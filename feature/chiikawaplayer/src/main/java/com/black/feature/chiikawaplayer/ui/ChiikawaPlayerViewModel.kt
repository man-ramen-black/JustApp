package com.black.feature.chiikawaplayer.ui

import androidx.annotation.StringRes
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.feature.chiikawaplayer.R
import com.black.feature.chiikawaplayer.data.ChiikawaPlayerRepository
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import com.black.feature.chiikawaplayer.ui.ChiikawaPlayerScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** [ChiikawaPlayerScreen]의 상태·이벤트 관리 ViewModel */
@HiltViewModel
class ChiikawaPlayerViewModel @Inject constructor(
    private val repository: ChiikawaPlayerRepository,
    private val systemControl: ChiikawaPlayerSystemControl,
) : EventViewModel() {

    /** 치이카와 자동재생 화면 일회성 이벤트 */
    sealed class ChiikawaPlayerEvent : ViewModelEvent

    /** 알림 접근 설정 화면 이동 */
    data object EventOpenNotificationListenerSettings : ChiikawaPlayerEvent()
    /** 문자열 리소스 토스트 표시 */
    data class EventShowToast(@StringRes val messageResId: Int) : ChiikawaPlayerEvent()

    private val mutableUiState = MutableStateFlow(ChiikawaPlayerUiState())
    val uiState: StateFlow<ChiikawaPlayerUiState> = mutableUiState.asStateFlow()

    init {
        refreshStatus()
        launch { loadSettings() }
    }

    /** 입력 중인 글자를 저장 Flow가 덮어쓰지 않도록 첫 값만 반영 */
    private suspend fun loadSettings() {
        val settings = repository.settings.first()
        mutableUiState.update {
            it.copy(
                settingsLoaded = true,
                enabled = settings.enabled,
                endingSecondsInput = settings.endingSeconds.toString(),
            )
        }
    }

    /** 설정 앱에서 바뀔 수 있는 알림 접근 상태 재조회 */
    fun refreshStatus() {
        mutableUiState.update {
            it.copy(notificationListenerEnabled = systemControl.isNotificationListenerEnabled())
        }
    }

    fun setEnabled(enabled: Boolean) {
        mutableUiState.update { it.copy(enabled = enabled) }
        launch {
            repository.saveEnabled(enabled)
                .onFailure { sendEvent(EventShowToast(R.string.chiikawa_player_save_failed)) }
        }
    }

    /** 범위 안의 숫자일 때만 저장하고, 아니면 저장하지 않고 오류 표시 */
    fun updateEndingSecondsInput(input: String) {
        val seconds = input.toIntOrNull()?.takeIf { it in ChiikawaPlayerSettings.ENDING_SECONDS_RANGE }
        mutableUiState.update { it.copy(endingSecondsInput = input, endingSecondsError = seconds == null) }
        if (seconds == null) {
            return
        }
        launch {
            repository.saveEndingSeconds(seconds)
                .onFailure { sendEvent(EventShowToast(R.string.chiikawa_player_save_failed)) }
        }
    }

    fun openNotificationListenerSettings() {
        sendEvent(EventOpenNotificationListenerSettings)
    }
}
