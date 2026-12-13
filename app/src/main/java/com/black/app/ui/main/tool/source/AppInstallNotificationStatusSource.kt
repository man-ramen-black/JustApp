package com.black.app.ui.main.tool.source

import android.content.Context
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.appinstallnotification.notification.AppInstallNotificationStatus
import com.black.feature.appinstallnotification.notification.AppInstallNotificationToggle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 앱 설치 알림 메인 상태
 *
 * 켜짐은 상시 서비스 실행 설정. 켜져 있는데 배터리 최적화 제외가 없거나(서비스 시작 불가)
 * 설치 알림을 표시할 수 없으면(알림 허용, 설치 알림 채널) 확인 필요이고, 권한은 `refresh`마다 다시 읽음.
 * 켜기·끄기는 앱 설치 알림 화면과 같은 [AppInstallNotificationToggle]에 위임
 *
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class AppInstallNotificationStatusSource(
    private val context: Context,
    private val toggle: AppInstallNotificationToggle,
    private val notificationStatus: AppInstallNotificationStatus,
    private val ioDispatcher: CoroutineDispatcher,
) : ToggleableToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        toggle: AppInstallNotificationToggle,
        notificationStatus: AppInstallNotificationStatus,
    ) : this(context, toggle, notificationStatus, Dispatchers.IO)

    override val tool = ToolKey.APP_INSTALL_NOTIFICATION

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = combine(
        toggle.activated,
        refresh.map { missingPermission() },
    ) { activated, missingPermission ->
        when {
            // 꺼져 있으면 권한이 없어도 꺼짐
            !activated -> ToolStatus(tool, ToolState.OFF, trailing = ToolTrailing.Switch(false))
            missingPermission != null -> permissionRequiredStatus(tool, missingPermission)
            else -> ToolStatus(tool, ToolState.ON, trailing = ToolTrailing.Switch(true))
        }
    }.flowOn(ioDispatcher)

    override suspend fun setEnabled(enabled: Boolean): ToolToggleResult = toggle.setEnabled(enabled)

    /** 배터리 최적화 제외가 없으면 배터리 최적화 제외, 설치 알림을 표시할 수 없으면 알림 표시, 모두 갖췄으면 null */
    private fun missingPermission(): AppPermission? = when {
        !AppPermission.BATTERY_OPTIMIZATION.isGranted(context) -> AppPermission.BATTERY_OPTIMIZATION
        !notificationStatus.canShowNotification() -> AppPermission.NOTIFICATION
        else -> null
    }
}
