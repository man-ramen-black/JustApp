package com.black.feature.appinstallnotification.notification

import com.black.core.service.ForegroundServiceControl
import com.black.core.service.ForegroundServiceControl.StartResult
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.appinstallnotification.R
import com.black.feature.appinstallnotification.ui.AppInstallNotificationViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * 앱 설치 알림 켜기·끄기
 *
 * [AppInstallNotificationViewModel]에서 호출하고 메인 도구 탭도 같은 결과로 처리
 */
class AppInstallNotificationToggle @Inject constructor(
    private val foregroundServiceControl: ForegroundServiceControl,
    private val status: AppInstallNotificationStatus,
) {
    /** 실행 설정 */
    val activated: Flow<Boolean> get() = foregroundServiceControl.activated

    /**
     * 켜기·끄기
     *
     * 실행 설정이 저장되면 권한이 부족해도 켜진 채로 두고 [ToolToggleResult.PermissionRequired] 반환
     */
    suspend fun setEnabled(enabled: Boolean): ToolToggleResult {
        if (!enabled) {
            // 저장에 실패하면 서비스를 멈추지 않으므로 스위치도 저장값(켜짐)을 따라 켜진 채 표시
            return foregroundServiceControl.deactivate().fold(
                onSuccess = { ToolToggleResult.Done },
                onFailure = { ToolToggleResult.Failed(R.string.app_install_notification_save_failed) },
            )
        }
        return when (foregroundServiceControl.activate()) {
            // 스위치는 켜 둔 채 예외 허용으로 안내, 허용 후 화면 복귀 때 호출부의 startIfActivated로 시작
            StartResult.BatteryOptimizationRequired -> ToolToggleResult.PermissionRequired(AppPermission.BATTERY_OPTIMIZATION)
            // 서비스는 돌아도 알림을 표시할 수 없으면 설치 알림이 보이지 않아 알림 설정으로 안내
            StartResult.Started -> if (status.canShowNotification()) {
                ToolToggleResult.Done
            } else {
                ToolToggleResult.PermissionRequired(AppPermission.NOTIFICATION)
            }
            // 시작 직전 다른 경로에서 설정이 꺼진 경우, 스위치는 저장값을 따라 꺼진 채 표시
            StartResult.NotActivated -> ToolToggleResult.Done
            // 스위치는 저장값을 따라 꺼진 채 표시
            StartResult.SaveFailed -> ToolToggleResult.Failed(R.string.app_install_notification_save_failed)
        }
    }
}
