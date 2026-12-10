package com.black.feature.chiikawaplayer.ui

import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings

/** [ChiikawaPlayerScreen]의 화면 상태 */
data class ChiikawaPlayerUiState(
    /** 저장된 설정 불러오기 완료 여부, 불러오기 전에는 기본값이 저장 설정을 덮어쓰지 않도록 입력 비활성 */
    val settingsLoaded: Boolean = false,
    val enabled: Boolean = true,
    val endingSecondsInput: String = ChiikawaPlayerSettings.DEFAULT_ENDING_SECONDS.toString(),
    val endingSecondsError: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
)
