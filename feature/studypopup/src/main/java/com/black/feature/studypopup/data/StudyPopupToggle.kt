package com.black.feature.studypopup.data

import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.OverlayPermissionStatus
import com.black.feature.studypopup.R
import com.black.feature.studypopup.ui.StudyPopupSettingViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * 스터디 팝업 켜기·끄기
 *
 * [StudyPopupSettingViewModel]에서 호출하고 메인 도구 탭도 같은 결과로 처리
 */
class StudyPopupToggle @Inject constructor(
    private val repository: StudyPopupRepository,
    private val overlayPermissionStatus: OverlayPermissionStatus,
) {
    /** 표시 설정 */
    val enabled: Flow<Boolean> get() = repository.enabledFlow

    /**
     * 켜기·끄기
     *
     * 다른 앱 위에 표시 권한이 없어도 켜짐은 저장하고 [ToolToggleResult.PermissionRequired] 반환
     */
    suspend fun setEnabled(enabled: Boolean): ToolToggleResult {
        // 저장에 실패하면 스위치는 저장값을 따라 이전 상태로 남음
        if (repository.setEnabled(enabled).isFailure) {
            return ToolToggleResult.Failed(R.string.study_popup_save_failed)
        }
        // 권한이 없으면 화면이 켜져도 팝업을 띄우지 못하므로 켤 때 바로 허용하도록 안내
        if (enabled && !overlayPermissionStatus.canDrawOverlays()) {
            return ToolToggleResult.PermissionRequired(AppPermission.OVERLAY)
        }
        return ToolToggleResult.Done
    }
}
