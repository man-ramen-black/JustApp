package com.black.core.util

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import com.black.core.R

/**
 * 도구들이 쓰는 권한·특수 접근 12종
 *
 * 권한 탭·도구 상태·도구 켜기 결과가 같은 값을 씀. 판정과 이동은 [PermissionHelper]에 위임.
 * 캘린더·근처 기기는 요청 흐름(launcher·다시 묻지 않음 분기)이 각 도구 화면에 있어
 * [requestedInToolScreen]이 true이고 [openSettings]가 아무것도 하지 않음.
 * 위치·문자·연락처는 기기 사용 기록 화면이 launcher 없이 설정 화면으로 보내므로 [openSettings]가 같은 경로를 씀
 */
enum class AppPermission(
    @StringRes val labelResId: Int,
    val requestedInToolScreen: Boolean = false,
) {
    EXACT_ALARM(R.string.app_permission_exact_alarm),
    ACCESSIBILITY(R.string.app_permission_accessibility),
    NOTIFICATION_LISTENER(R.string.app_permission_notification_listener),
    OVERLAY(R.string.app_permission_overlay),
    NOTIFICATION(R.string.app_permission_notification),
    USAGE_ACCESS(R.string.app_permission_usage_access),
    BATTERY_OPTIMIZATION(R.string.app_permission_battery_optimization),
    DO_NOT_DISTURB(R.string.app_permission_do_not_disturb),
    LOCATION(R.string.app_permission_location),
    SMS_CONTACTS(R.string.app_permission_sms_contacts),
    CALENDAR(R.string.app_permission_calendar, requestedInToolScreen = true),
    NEARBY_DEVICES(R.string.app_permission_nearby_devices, requestedInToolScreen = true),
    ;

    /**
     * 허용 여부
     *
     * 위치는 정확한 위치, 백그라운드 위치, 기기 위치 설정을 모두 만족해야 허용.
     */
    fun isGranted(context: Context): Boolean = when (this) {
        EXACT_ALARM -> PermissionHelper.canScheduleExactAlarms(context)
        ACCESSIBILITY -> PermissionHelper.isAccessibilityServiceEnabled(context)
        NOTIFICATION_LISTENER -> PermissionHelper.isNotificationListenerEnabled(context)
        OVERLAY -> PermissionHelper.canDrawOverlays(context)
        NOTIFICATION -> PermissionHelper.areNotificationsEnabled(context)
        USAGE_ACCESS -> PermissionHelper.isUsageAccessGranted(context)
        BATTERY_OPTIMIZATION -> PermissionHelper.isIgnoringBatteryOptimizations(context)
        DO_NOT_DISTURB -> PermissionHelper.isNotificationPolicyAccessGranted(context)
        LOCATION -> PermissionHelper.isFineLocationGranted(context) &&
            PermissionHelper.isBackgroundLocationGranted(context) &&
            PermissionHelper.isLocationEnabled(context)
        SMS_CONTACTS -> SMS_CONTACTS_PERMISSIONS.all { PermissionHelper.isGranted(context, it) }
        CALENDAR -> PermissionHelper.isGranted(context, Manifest.permission.READ_CALENDAR)
        NEARBY_DEVICES -> Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            PermissionHelper.isGranted(context, Manifest.permission.BLUETOOTH_CONNECT)
    }

    /**
     * 허용 설정 화면 열기
     *
     * 위치는 정확한 위치나 백그라운드 위치가 없으면 앱 정보 화면, 둘 다 있고 기기 위치가 꺼져 있으면 기기 위치 설정 화면으로 이동.
     *
     * @return 설정 화면 이동을 시도했으면 true, 도구 화면에서 요청하는 권한이면 false
     */
    fun openSettings(context: Context): Boolean {
        when (this) {
            EXACT_ALARM -> PermissionHelper.showExactAlarmSetting(context)
            ACCESSIBILITY -> PermissionHelper.openAccessibilityServiceDetailSetting(context)
            NOTIFICATION_LISTENER -> PermissionHelper.showNotificationListenerSettings(context)
            OVERLAY -> PermissionHelper.showDrawOverlaysSetting(context)
            NOTIFICATION -> PermissionHelper.showAppNotificationSettings(context)
            USAGE_ACCESS -> PermissionHelper.showUsageAccessSettings(context)
            BATTERY_OPTIMIZATION -> PermissionHelper.showIgnoreBatteryOptimizationSettings(context, withToast = true)
            DO_NOT_DISTURB -> PermissionHelper.showNotificationPolicyAccessSettings(context)
            LOCATION -> openLocationSettings(context)
            SMS_CONTACTS -> PermissionHelper.showAppDetailsSettings(context)
            CALENDAR, NEARBY_DEVICES -> return false
        }
        return true
    }

    /** 위치 설정 화면 이동(기기 사용 기록 화면의 `UsageLogViewModel.openLocationSettings`와 같은 분기) */
    private fun openLocationSettings(context: Context) {
        if (!PermissionHelper.isFineLocationGranted(context) || !PermissionHelper.isBackgroundLocationGranted(context)) {
            PermissionHelper.showAppDetailsSettings(context)
            return
        }
        if (!PermissionHelper.isLocationEnabled(context)) {
            PermissionHelper.showLocationSourceSettings(context)
        }
    }

    private companion object {
        /**
         * 문자·연락처 행 판정 권한
         *
         * 기기 사용 기록 화면의 `UsageLogSystemStatus.isSmsGranted`·`isContactsGranted`와 같은 목록.
         */
        val SMS_CONTACTS_PERMISSIONS = listOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_CONTACTS,
        )
    }
}

/** 허용되지 않은 첫 권한(목록 순서대로 판정), 모두 허용이면 null */
fun Iterable<AppPermission>.firstMissing(context: Context): AppPermission? = firstOrNull { !it.isGranted(context) }
