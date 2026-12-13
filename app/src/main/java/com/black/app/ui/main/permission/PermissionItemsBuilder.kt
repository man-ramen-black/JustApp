package com.black.app.ui.main.permission

import android.content.Context
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.util.AppPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * 권한 탭 행 만들기
 *
 * 허용 필요는 도구 상태의 확인 필요와 같은 기준으로, 쓰는 도구 중 하나라도 켜짐, 진행 중, 확인 필요이면 허용 필요로 분류.
 * 도구 탭이 허용 버튼([ToolTrailing.Allow])을 보이는 권한은 허용 판정과 상관없이 허용 필요(Todo 알림 채널만 꺼진 경우처럼
 * 권한 자체는 허용됐어도 도구가 그 권한 화면을 열어야 하는 상태라 두 탭의 안내를 맞춤).
 * 호출부는 도구 상태가 바뀔 때마다 부르고, 권한 허용 판정은 호출부가 화면 복귀(refresh) 때 계산해 둔 허용 집합을 [build]의
 * `isGranted`로 넘겨 씀(권한 판정은 Flow가 없는 시스템 서비스 조회라 매번 하지 않음).
 */
class PermissionItemsBuilder @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * 권한 12종의 행
     *
     * 허용 필요, 허용 안 됨, 허용됨 순이고 같은 분류 안은 [AppPermission] 선언 순서([sortedBy]가 안정 정렬).
     *
     * @param statuses 도구별 메인 상태(없는 도구는 꺼진 것으로 봄)
     * @param isGranted 권한 허용 여부. 호출자가 refresh 때 계산한 허용 집합을 넘기는 용도
     */
    fun build(
        statuses: Map<ToolKey, ToolStatus>,
        isGranted: (AppPermission) -> Boolean = { it.isGranted(context) },
    ): List<PermissionItem> {
        val allowRequestedPermissions = statuses.values.mapNotNull { (it.trailing as? ToolTrailing.Allow)?.permission }.toSet()
        return AppPermission.entries.map { permission ->
            val tools = PERMISSION_TOOLS.getValue(permission)
            val status = when {
                permission in allowRequestedPermissions -> PermissionStatus.REQUIRED
                isGranted(permission) -> PermissionStatus.GRANTED
                tools.any { statuses[it]?.state in IN_USE_STATES } -> PermissionStatus.REQUIRED
                else -> PermissionStatus.NOT_GRANTED
            }
            PermissionItem(permission, tools, status, CONDITION_RES_IDS.getValue(permission))
        }.sortedBy { it.status.ordinal }
    }

    private companion object {
        /** 그 도구가 쓰는 권한이 없으면 허용 필요가 되는 도구 상태 */
        val IN_USE_STATES = setOf(ToolState.ON, ToolState.RUNNING, ToolState.NEEDS_ACTION)

        /** 권한별 동작 조건 문구 */
        val CONDITION_RES_IDS = mapOf(
            AppPermission.EXACT_ALARM to R.string.main_permission_condition_exact_alarm,
            AppPermission.ACCESSIBILITY to R.string.main_permission_condition_accessibility,
            AppPermission.NOTIFICATION_LISTENER to R.string.main_permission_condition_notification_listener,
            AppPermission.OVERLAY to R.string.main_permission_condition_overlay,
            AppPermission.NOTIFICATION to R.string.main_permission_condition_notification,
            AppPermission.USAGE_ACCESS to R.string.main_permission_condition_usage_access,
            AppPermission.BATTERY_OPTIMIZATION to R.string.main_permission_condition_battery_optimization,
            AppPermission.DO_NOT_DISTURB to R.string.main_permission_condition_do_not_disturb,
            AppPermission.LOCATION to R.string.main_permission_condition_location,
            AppPermission.SMS_CONTACTS to R.string.main_permission_condition_sms_contacts,
            AppPermission.CALENDAR to R.string.main_permission_condition_calendar,
            AppPermission.NEARBY_DEVICES to R.string.main_permission_condition_nearby_devices,
        )
    }
}
