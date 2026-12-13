package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.ui.main.tool.ToolText
import com.black.core.util.AppPermission
import io.mockk.every
import io.mockk.mockkObject
import java.util.Calendar

/**
 * [AppPermission.isGranted]가 [granted]에 든 권한만 허용으로 돌려주도록 목업
 *
 * 12종을 모두 목업해 Robolectric의 실제 권한 판정이 섞이지 않게 함. 해제는 BaseTest의 unmockkAll
 */
fun mockGrantedPermissions(vararg granted: AppPermission) {
    AppPermission.entries.forEach { permission ->
        mockkObject(permission)
        every { permission.isGranted(any()) } returns (permission in granted)
    }
}

/** 권한 12종 모두 허용 */
fun mockAllPermissionsGranted() {
    mockGrantedPermissions(*AppPermission.entries.toTypedArray())
}

/** [permission]만 빼고 모두 허용 */
fun mockPermissionDenied(permission: AppPermission) {
    mockGrantedPermissions(*(AppPermission.entries - permission).toTypedArray())
}

/** "{권한 이름} 허용 필요" 이유 문구 */
fun permissionReason(permission: AppPermission) =
    ToolText(R.string.main_reason_permission_required, listOf(ToolText(permission.labelResId)))

/** 오늘 [hour]시 [minute]분 시각(기기 기본 시간대) */
fun todayAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis
