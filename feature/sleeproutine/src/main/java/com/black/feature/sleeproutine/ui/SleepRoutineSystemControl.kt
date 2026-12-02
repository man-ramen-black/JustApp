package com.black.feature.sleeproutine.ui

import android.content.Context
import com.black.core.service.BaseForegroundService
import com.black.core.system.MediaVolumeController
import com.black.core.util.AccessibilityServiceStatus
import com.black.core.util.OverlayPermissionStatus
import com.black.core.util.PermissionHelper
import com.black.feature.sleeproutine.service.SleepRoutineService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * [SleepRoutineScreen]이 쓰는 기기 기능: 권한·볼륨 범위·서비스 실행 상태 조회와 수면 루틴 서비스 시작·종료
 *
 * ViewModel에 주입하기 위한 얇은 래퍼
 */
class SleepRoutineSystemControl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val overlayPermissionStatus: OverlayPermissionStatus,
    private val accessibilityServiceStatus: AccessibilityServiceStatus,
) {
    /** 수면 루틴 서비스 실행 여부 */
    val running: StateFlow<Boolean> = SleepRoutineService.running

    fun hasDoNotDisturbAccess(): Boolean = PermissionHelper.isNotificationPolicyAccessGranted(context)

    /**
     * 다른 앱 위에 표시 허용 여부
     *
     * 서비스에서 YouTube·홈 화면을 띄울 때 백그라운드 실행 제한 예외로 필요
     */
    fun canDrawOverlays(): Boolean = overlayPermissionStatus.canDrawOverlays()

    /**
     * 알림 접근 허용 여부
     *
     * YouTube 재생 상태 확인과 재생·일시정지에 필요
     */
    fun isNotificationListenerEnabled(): Boolean = PermissionHelper.isNotificationListenerEnabled(context)

    fun canShowNotification(): Boolean = PermissionHelper.areNotificationsEnabled(context)

    /**
     * 앱 접근성 서비스 켜짐 여부
     *
     * YouTube를 백그라운드 재생으로 넘긴 뒤 화면을 끄는 데 필요
     */
    fun isAccessibilityServiceEnabled(): Boolean = accessibilityServiceStatus.isAccessibilityServiceEnabled()

    fun maxVolumeLevel(): Int = MediaVolumeController(context).maxLevel()

    fun startRoutine() {
        BaseForegroundService.start(context, SleepRoutineService::class.java)
    }

    fun stopRoutine() {
        BaseForegroundService.stop(context, SleepRoutineService::class.java)
    }
}
