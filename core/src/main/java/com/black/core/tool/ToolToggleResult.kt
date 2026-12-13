package com.black.core.tool

import androidx.annotation.StringRes
import com.black.core.util.AppPermission

/**
 * 도구 켜기·끄기 결과
 *
 * 도구 화면 ViewModel과 메인이 같은 결과로 화면을 처리.
 */
sealed interface ToolToggleResult {
    /** 요청대로 바뀜 */
    data object Done : ToolToggleResult

    /**
     * 권한 필요
     *
     * 권한이 없어 켜지 못했거나 켰지만 동작하지 않는 경우이며, 설정을 켜 둔 채인지는 도구마다 다름.
     */
    data class PermissionRequired(val permission: AppPermission) : ToolToggleResult

    /**
     * 저장 또는 시작 실패
     *
     * [messageResId]는 토스트로 보여 줄 문구.
     */
    data class Failed(@StringRes val messageResId: Int) : ToolToggleResult
}
