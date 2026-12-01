package com.black.feature.sleeproutine.ui

import com.black.feature.sleeproutine.model.SleepRoutineSettings

/** 수면 루틴 화면 상태 */
data class SleepRoutineUiState(
    /** 저장된 설정 불러오기 완료 여부, 불러오기 전에는 기본값이 저장 설정을 덮어쓰지 않도록 입력·저장·시작 비활성 */
    val settingsLoaded: Boolean = false,
    val youtubeUrlInput: String = "",
    /** 분 단위 */
    val durationInput: String = SleepRoutineSettings.DEFAULT_DURATION_MINUTES.toString(),
    val volumeEnabled: Boolean = true,
    val volumeLevel: Int = SleepRoutineSettings.DEFAULT_VOLUME_LEVEL,
    val maxVolumeLevel: Int = 15,
    val youtubeUrlError: Boolean = false,
    val durationError: Boolean = false,
    /** 서비스 실행 여부, 서비스 없이 세션만 남은 경우까지 포함한 진행 여부는 [inProgress] */
    val running: Boolean = false,
    /** 진행 중 세션 종료 시각(epoch ms), 진행 중이 아니면 null */
    val sessionEndTimeMillis: Long? = null,
    val doNotDisturbAccessGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val accessibilityServiceEnabled: Boolean = false,
) {
    /**
     * 수면 루틴 진행 중 여부
     *
     * 앱 업데이트·강제 중지로 서비스가 멈추면 [running]은 false여도 세션과 켜진 방해 금지가 남을 수 있음.
     * 그 경우도 종료로 마무리하도록 세션이 남아 있으면 진행 중으로 판단
     */
    val inProgress: Boolean
        get() = running || sessionEndTimeMillis != null
}
