package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.appinstallnotification.notification.AppInstallNotificationStatus
import com.black.feature.appinstallnotification.notification.AppInstallNotificationToggle
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [AppInstallNotificationStatusSource]의 실행 설정·권한별 상태와 켜기·끄기 위임 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppInstallNotificationStatusSourceTest : BaseTest() {

    @MockK
    lateinit var toggle: AppInstallNotificationToggle

    @MockK
    lateinit var notificationStatus: AppInstallNotificationStatus

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun TestScope.createSource() =
        AppInstallNotificationStatusSource(context, toggle, notificationStatus, UnconfinedTestDispatcher(testScheduler))

    /** 실행 설정과 설치 알림 표시 가능 여부 설정 */
    private fun givenAppInstallNotification(activated: Boolean, canShowNotification: Boolean = true) {
        every { toggle.activated } returns MutableStateFlow(activated)
        every { notificationStatus.canShowNotification() } returns canShowNotification
    }

    /**
     * 실행 설정이 꺼져 있으면 권한이 없어도 꺼짐인지 검증
     *
     * Given: 실행 설정 꺼짐, 배터리 최적화 제외 없음
     * When: 상태 수집
     * Then: OFF, Switch(false)
     */
    @Test
    fun test_01_deactivatedIsOff() = runTest {
        /** Given **/
        givenAppInstallNotification(activated = false)
        mockPermissionDenied(AppPermission.BATTERY_OPTIMIZATION)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.APP_INSTALL_NOTIFICATION, ToolState.OFF, trailing = ToolTrailing.Switch(false)), status)
    }

    /**
     * 켜져 있고 조건을 다 갖추면 켜짐인지 검증
     *
     * Given: 실행 설정 켜짐, 알림 표시 가능, 권한 모두 허용
     * When: 상태 수집
     * Then: ON, Switch(true)
     */
    @Test
    fun test_02_activatedWithAllConditionsIsOn() = runTest {
        /** Given **/
        givenAppInstallNotification(activated = true)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.APP_INSTALL_NOTIFICATION, ToolState.ON, trailing = ToolTrailing.Switch(true)), status)
    }

    /**
     * 켜져 있는데 배터리 최적화 제외가 없으면 확인 필요인지 검증
     *
     * Given: 실행 설정 켜짐, 배터리 최적화 제외 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "배터리 최적화 제외 허용 필요", Allow(BATTERY_OPTIMIZATION)
     */
    @Test
    fun test_03_batteryOptimizationMissingNeedsAction() = runTest {
        /** Given **/
        givenAppInstallNotification(activated = true)
        mockPermissionDenied(AppPermission.BATTERY_OPTIMIZATION)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.BATTERY_OPTIMIZATION), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.BATTERY_OPTIMIZATION), status.trailing)
    }

    /**
     * 켜져 있는데 설치 알림을 표시할 수 없으면 알림 표시 확인 필요인지 검증
     *
     * Given: 실행 설정 켜짐, 권한 모두 허용, 설치 알림 표시 불가
     * When: 상태 수집
     * Then: NEEDS_ACTION, Allow(NOTIFICATION)
     */
    @Test
    fun test_04_notificationBlockedNeedsAction() = runTest {
        /** Given **/
        givenAppInstallNotification(activated = true, canShowNotification = false)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(ToolTrailing.Allow(AppPermission.NOTIFICATION), status.trailing)
    }

    /**
     * 켜기·끄기를 AppInstallNotificationToggle에 위임하는지 검증
     *
     * Given: AppInstallNotificationToggle.setEnabled(true)가 PermissionRequired(BATTERY_OPTIMIZATION) 반환
     * When: setEnabled(true)
     * Then: 같은 결과, AppInstallNotificationToggle.setEnabled(true) 호출
     */
    @Test
    fun test_05_setEnabledDelegatesToToggle() = runTest {
        /** Given **/
        coEvery { toggle.setEnabled(true) } returns ToolToggleResult.PermissionRequired(AppPermission.BATTERY_OPTIMIZATION)

        /** When **/
        val result = createSource().setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.BATTERY_OPTIMIZATION), result)
        coVerify { toggle.setEnabled(true) }
    }

    /**
     * refresh가 올 때마다 권한을 다시 읽는지 검증
     *
     * Given: 실행 설정 켜짐, 배터리 최적화 제외 없음
     * When: 배터리 최적화 제외 허용 후 refresh를 한 번 더 보냄
     * Then: NEEDS_ACTION 다음 ON
     */
    @Test
    fun test_06_refreshRereadsPermission() = runTest {
        /** Given **/
        givenAppInstallNotification(activated = true)
        mockPermissionDenied(AppPermission.BATTERY_OPTIMIZATION)
        val refresh = MutableSharedFlow<Unit>(replay = 1)
        refresh.emit(Unit)

        /** When **/
        val statuses = collectDuring(createSource().status(refresh)) {
            every { AppPermission.BATTERY_OPTIMIZATION.isGranted(any()) } returns true
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(listOf(ToolState.NEEDS_ACTION, ToolState.ON), statuses.map { it.state })
    }
}
