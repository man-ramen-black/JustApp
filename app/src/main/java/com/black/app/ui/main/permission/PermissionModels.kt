package com.black.app.ui.main.permission

import androidx.annotation.StringRes
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.util.AppPermission

/** 권한 탭의 권한 분류(선언 순서가 탭 섹션 순서) */
enum class PermissionStatus {
    /**
     * 허용 필요(하단 탭 배지 수)
     *
     * 허용되지 않았고 그 권한을 쓰는 도구 중 하나 이상이 켜져 있거나 설정된 경우와, 허용됐어도 도구 탭이 그 권한의
     * 허용 버튼([ToolTrailing.Allow])을 보이는 경우.
     */
    REQUIRED,

    /** 허용되지 않았지만 그 권한을 쓰는 도구가 모두 꺼져 있음 */
    NOT_GRANTED,

    GRANTED,
}

/**
 * 권한 탭 한 행
 *
 * @property tools 이 권한을 쓰는 도구([PERMISSION_TOOLS] 순서)
 * @property conditionResId 허용 필요일 때 보여 줄 동작 조건 문구
 */
data class PermissionItem(
    val permission: AppPermission,
    val tools: List<ToolKey>,
    val status: PermissionStatus,
    @StringRes val conditionResId: Int,
)

/**
 * 권한별로 그 권한을 쓰는 도구
 *
 * 권한 탭 행의 도구 이름, 태블릿 대응표의 칸, 허용 필요 판정에 씀. 대응은 각 기능 모듈 코드 조사 결과(스펙 5.6 표)이고
 * 도구가 새 권한을 쓰게 되면 함께 고쳐야 권한 탭의 허용 필요 판정이 맞음.
 */
val PERMISSION_TOOLS: Map<AppPermission, List<ToolKey>> = mapOf(
    AppPermission.EXACT_ALARM to listOf(ToolKey.TODO, ToolKey.SLEEP_ROUTINE),
    AppPermission.ACCESSIBILITY to listOf(ToolKey.USAGE_TIMER, ToolKey.FLOATING_BUTTON, ToolKey.SLEEP_ROUTINE),
    AppPermission.NOTIFICATION_LISTENER to listOf(ToolKey.USAGE_LOG, ToolKey.TODO, ToolKey.SLEEP_ROUTINE, ToolKey.CHIIKAWA_PLAYER),
    AppPermission.OVERLAY to listOf(ToolKey.USAGE_TIMER, ToolKey.FLOATING_BUTTON, ToolKey.SLEEP_ROUTINE, ToolKey.STUDY_POPUP),
    AppPermission.NOTIFICATION to listOf(
        ToolKey.TODO,
        ToolKey.APP_INSTALL_NOTIFICATION,
        ToolKey.SLEEP_ROUTINE,
        ToolKey.FLOATING_BUTTON,
        ToolKey.TV_REMOTE,
    ),
    AppPermission.USAGE_ACCESS to listOf(ToolKey.USAGE_TIMER, ToolKey.USAGE_LOG),
    AppPermission.BATTERY_OPTIMIZATION to listOf(ToolKey.APP_INSTALL_NOTIFICATION, ToolKey.STUDY_POPUP, ToolKey.USAGE_LOG, ToolKey.TV_REMOTE),
    AppPermission.DO_NOT_DISTURB to listOf(ToolKey.SLEEP_ROUTINE),
    AppPermission.LOCATION to listOf(ToolKey.USAGE_LOG, ToolKey.TODO),
    AppPermission.SMS_CONTACTS to listOf(ToolKey.USAGE_LOG),
    AppPermission.CALENDAR to listOf(ToolKey.DDAY),
    AppPermission.NEARBY_DEVICES to listOf(ToolKey.TV_REMOTE),
)

/**
 * 도구 화면에서 요청하는 권한과 그 도구
 *
 * [AppPermission.requestedInToolScreen]인 권한은 요청 흐름(launcher, 다시 묻지 않음 분기)이 도구 화면에만 있어
 * 메인의 허용 버튼이 설정 화면 대신 이 도구 화면을 엶.
 */
val PERMISSION_REQUEST_TOOL: Map<AppPermission, ToolKey> = mapOf(
    AppPermission.CALENDAR to ToolKey.DDAY,
    AppPermission.NEARBY_DEVICES to ToolKey.TV_REMOTE,
)
