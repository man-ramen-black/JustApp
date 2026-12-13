package com.black.feature.appinstallnotification.notification

import com.black.core.service.ForegroundServiceControl
import com.black.core.service.ForegroundServiceControl.StartResult
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.appinstallnotification.R
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.IOException

/** [AppInstallNotificationToggle]의 켜기·끄기 결과를 [ToolToggleResult]로 바꾸는 동작 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppInstallNotificationToggleTest : BaseTest() {

    @MockK
    lateinit var foregroundServiceControl: ForegroundServiceControl

    @MockK
    lateinit var status: AppInstallNotificationStatus

    private lateinit var toggle: AppInstallNotificationToggle

    @Before
    fun setupToggle() {
        every { status.canShowNotification() } returns true
        toggle = AppInstallNotificationToggle(foregroundServiceControl, status)
    }

    /**
     * 배터리 최적화 예외가 없으면 배터리 권한 필요 결과인지 검증
     *
     * Given: activate가 BatteryOptimizationRequired
     * When: setEnabled(true)
     * Then: PermissionRequired(BATTERY_OPTIMIZATION)
     */
    @Test
    fun test_01_batteryRequired() = runTest {
        /** Given **/
        coEvery { foregroundServiceControl.activate() } returns StartResult.BatteryOptimizationRequired

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.BATTERY_OPTIMIZATION), result)
    }

    /**
     * 시작됐지만 알림을 표시할 수 없으면 알림 권한 필요 결과인지 검증
     *
     * Given: activate가 Started, 알림 표시 불가
     * When: setEnabled(true)
     * Then: PermissionRequired(NOTIFICATION)
     */
    @Test
    fun test_02_startedButNotificationBlocked() = runTest {
        /** Given **/
        coEvery { foregroundServiceControl.activate() } returns StartResult.Started
        every { status.canShowNotification() } returns false

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.NOTIFICATION), result)
    }

    /**
     * 시작되고 알림도 표시할 수 있으면 완료 결과인지 검증
     *
     * Given: activate가 Started, 알림 표시 가능
     * When: setEnabled(true)
     * Then: Done
     */
    @Test
    fun test_03_startedOk() = runTest {
        /** Given **/
        coEvery { foregroundServiceControl.activate() } returns StartResult.Started

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
    }

    /**
     * 저장 실패가 실패 결과로 바뀌는지 검증
     *
     * Given: activate가 SaveFailed
     * When: setEnabled(true)
     * Then: Failed(저장 실패 문구)
     */
    @Test
    fun test_04_saveFailed() = runTest {
        /** Given **/
        coEvery { foregroundServiceControl.activate() } returns StartResult.SaveFailed

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Failed(R.string.app_install_notification_save_failed), result)
    }

    /**
     * 실행 설정이 이미 꺼진 경우 완료 결과인지 검증
     *
     * Given: activate가 NotActivated
     * When: setEnabled(true)
     * Then: Done
     */
    @Test
    fun test_05_notActivated() = runTest {
        /** Given **/
        coEvery { foregroundServiceControl.activate() } returns StartResult.NotActivated

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
    }

    /**
     * 끄기의 저장 실패·성공이 각각 실패·완료 결과인지 검증
     *
     * Given: deactivate가 실패 후 성공
     * When: setEnabled(false)를 두 번 호출
     * Then: Failed(저장 실패 문구) 후 Done
     */
    @Test
    fun test_06_disableFailure() = runTest {
        /** Given **/
        coEvery { foregroundServiceControl.deactivate() } returns Result.failure(IOException()) andThen Result.success(Unit)

        /** When **/
        val failure = toggle.setEnabled(false)
        val success = toggle.setEnabled(false)

        /** Then **/
        assertEquals(ToolToggleResult.Failed(R.string.app_install_notification_save_failed), failure)
        assertEquals(ToolToggleResult.Done, success)
    }
}
