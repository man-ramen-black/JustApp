package com.black.app.ui.main

import com.black.app.ui.main.data.MainRepository
import com.black.app.ui.main.permission.PermissionItem
import com.black.app.ui.main.permission.PermissionStatus
import com.black.app.ui.main.records.RecordsUiState
import com.black.app.ui.main.tool.MainToolCounts
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolStatus

/**
 * 메인 화면 상태
 *
 * @property tools 도구 14개의 상태([ToolKey] 순서, 상태 공급이 없는 도구는 상태 없음)
 * @property pinned 고정한 도구(고정한 순서)
 * @property togglingTools 메인 스위치로 켜거나 끄는 중이라 스위치를 막을 도구
 * @property permissions 권한 탭 행(허용 필요, 허용 안 됨, 허용됨 순)
 */
data class MainUiState(
    val tools: List<ToolStatus> = ToolKey.entries.map { ToolStatus(it) },
    val pinned: List<ToolKey> = MainRepository.DEFAULT_PINNED,
    val togglingTools: Set<ToolKey> = emptySet(),
    val records: RecordsUiState = RecordsUiState(),
    val permissions: List<PermissionItem> = emptyList(),
) {
    /** 도구 탭 요약의 켜짐, 확인 필요 개수 */
    val counts: MainToolCounts get() = MainToolCounts.from(tools)

    /** 권한 탭 배지 수(허용 필요 권한 개수) */
    val permissionBadgeCount: Int get() = permissions.count { it.status == PermissionStatus.REQUIRED }

    fun statusOf(tool: ToolKey): ToolStatus = tools.first { it.tool == tool }
}
