package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import kotlinx.coroutines.flow.Flow

/**
 * 도구 한 개의 메인 상태 공급
 *
 * Flow로 바뀌는 값은 이어서 받고, Flow가 없는 값(권한, suspend 조회)은 [status]의 `refresh`가 올 때마다 다시 읽음.
 * `refresh`는 메인 화면 ON_RESUME마다 한 번 옴(첫 값 포함).
 * 확인 필요는 켜져 있거나 설정된 도구에 동작을 막는 조건이 빠졌을 때만이고, 꺼진 도구의 권한 부족은 꺼짐으로 둠.
 * 예외로 Flow가 끝나면 그 도구가 화면을 다시 구독할 때까지 멈추므로, refresh 때 읽는 저장소 밖 조회(Room, Glance, 캘린더,
 * 사용 기록 등)는 실패하면 그 조각만 빼거나 기본값으로 둠.
 * 화면이 메인 스레드에서 구독하므로 권한, 설정, 시스템 상태를 읽는 공급은 Flow 전체를 주입받은 IO 디스패처에서 실행(`flowOn`)
 */
interface ToolStatusSource {
    val tool: ToolKey

    fun status(refresh: Flow<Unit>): Flow<ToolStatus>
}

/** 메인에서 켜고 끄는 도구 */
interface ToggleableToolStatusSource : ToolStatusSource {
    suspend fun setEnabled(enabled: Boolean): ToolToggleResult
}

/**
 * 동작에 필요한 [permission]이 빠진 확인 필요 상태
 *
 * 이유는 "{권한 이름} 허용 필요"이고 끝은 허용 버튼
 */
internal fun permissionRequiredStatus(
    tool: ToolKey,
    permission: AppPermission,
    summary: List<ToolText> = emptyList(),
): ToolStatus = ToolStatus(
    tool = tool,
    state = ToolState.NEEDS_ACTION,
    summary = summary,
    needsActionReason = ToolText(R.string.main_reason_permission_required, listOf(ToolText(permission.labelResId))),
    trailing = ToolTrailing.Allow(permission),
)
