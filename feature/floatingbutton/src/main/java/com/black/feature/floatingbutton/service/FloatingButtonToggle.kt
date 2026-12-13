package com.black.feature.floatingbutton.service

import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.OverlayPermissionStatus
import com.black.feature.floatingbutton.ui.FloatingSettingViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * 플로팅 버튼 켜기·끄기
 *
 * [FloatingSettingViewModel]에서 호출하고 메인 도구 탭도 같은 결과로 처리
 */
class FloatingButtonToggle @Inject constructor(
    private val controller: FloatingButtonController,
    private val overlayPermissionStatus: OverlayPermissionStatus,
) {
    /** 실행 여부 */
    val running: StateFlow<Boolean> get() = controller.running

    /**
     * 켜기·끄기
     *
     * 다른 앱 위에 표시 권한이 없으면 시작하지 않고 [ToolToggleResult.PermissionRequired] 반환
     */
    fun setEnabled(enabled: Boolean): ToolToggleResult {
        if (!enabled) {
            controller.stop()
            return ToolToggleResult.Done
        }
        // 권한 없이 시작하면 버튼을 띄우지 못하므로 시작하지 않고 권한부터 안내
        if (!overlayPermissionStatus.canDrawOverlays()) {
            return ToolToggleResult.PermissionRequired(AppPermission.OVERLAY)
        }
        controller.start()
        return ToolToggleResult.Done
    }
}
