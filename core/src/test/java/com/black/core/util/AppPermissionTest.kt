package com.black.core.util

import android.content.Context
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [AppPermission]의 판정·설정 이동이 [PermissionHelper]에 위임되는지 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppPermissionTest : BaseTest() {
    private val context = mockk<Context>(relaxed = true)

    override fun before() {
        super.before()
        mockkObject(PermissionHelper.Companion)
        every { PermissionHelper.showExactAlarmSetting(any()) } just runs
        every { PermissionHelper.showAppDetailsSettings(any()) } just runs
        every { PermissionHelper.showLocationSourceSettings(any()) } just runs
    }

    /** 위치 판정 조합(정확한 위치, 백그라운드 위치, 기기 위치 설정)을 설정 */
    private fun givenLocation(fine: Boolean, background: Boolean, enabled: Boolean) {
        every { PermissionHelper.isFineLocationGranted(context) } returns fine
        every { PermissionHelper.isBackgroundLocationGranted(context) } returns background
        every { PermissionHelper.isLocationEnabled(context) } returns enabled
    }

    /**
     * 다른 앱 위에 표시 판정이 위임되는지 검증
     *
     * Given:
     * - canDrawOverlays가 false 다음 true
     * When:
     * - OVERLAY.isGranted 호출
     * Then:
     * - 각각 false, true
     */
    @Test
    fun test_01_overlayDelegatesToCanDrawOverlays() = runTest {
        /** Given **/
        every { PermissionHelper.canDrawOverlays(context) } returns false

        /** When **/
        val withoutOverlay = AppPermission.OVERLAY.isGranted(context)

        /** Then **/
        assertFalse(withoutOverlay)

        /** Given **/
        every { PermissionHelper.canDrawOverlays(context) } returns true

        /** When / Then **/
        assertTrue(AppPermission.OVERLAY.isGranted(context))
    }

    /**
     * 위치 허용이 세 조건을 모두 요구하는지 검증
     *
     * Given:
     * - 정확한 위치, 백그라운드 위치, 기기 위치 설정을 하나씩 false로 둠
     * When:
     * - LOCATION.isGranted 호출
     * Then:
     * - 하나라도 false면 false, 셋 다 true면 true
     */
    @Test
    fun test_02_locationRequiresFineBackgroundAndEnabled() = runTest {
        /** Given **/
        val combinations = listOf(
            Triple(false, true, true),
            Triple(true, false, true),
            Triple(true, true, false),
        )

        /** When / Then **/
        combinations.forEach { (fine, background, enabled) ->
            givenLocation(fine, background, enabled)
            assertFalse("$fine $background $enabled", AppPermission.LOCATION.isGranted(context))
        }

        /** Given **/
        givenLocation(fine = true, background = true, enabled = true)

        /** When / Then **/
        assertTrue(AppPermission.LOCATION.isGranted(context))
    }

    /**
     * 도구 화면에서 요청하는 권한 구분을 검증
     *
     * Given:
     * - 권한 12종 전체
     * When:
     * - requestedInToolScreen 조회
     * Then:
     * - 캘린더, 근처 기기만 true
     */
    @Test
    fun test_03_calendarAndNearbyRequestedInToolScreen() = runTest {
        /** Given / When **/
        val requested = AppPermission.entries.filter { it.requestedInToolScreen }.toSet()

        /** Then **/
        assertEquals(setOf(AppPermission.CALENDAR, AppPermission.NEARBY_DEVICES), requested)
    }

    /**
     * 설정 화면 이동이 도구 화면에서 요청하는 권한은 건너뛰는지 검증
     *
     * Given:
     * - 설정 이동 함수를 받아 넘기도록 설정
     * When:
     * - CALENDAR와 EXACT_ALARM의 openSettings 호출
     * Then:
     * - CALENDAR는 false이고 설정 이동 함수를 하나도 부르지 않음
     * - EXACT_ALARM은 true이고 showExactAlarmSetting 1회
     */
    @Test
    fun test_04_openSettingsSkipsRequestedInToolScreen() = runTest {
        /** Given / When **/
        val calendarOpened = AppPermission.CALENDAR.openSettings(context)

        /** Then **/
        assertFalse(calendarOpened)
        verify(exactly = 0) { PermissionHelper.showExactAlarmSetting(any()) }
        verify(exactly = 0) { PermissionHelper.showAppDetailsSettings(any()) }
        verify(exactly = 0) { PermissionHelper.showLocationSourceSettings(any()) }
        verify(exactly = 0) { PermissionHelper.showAppNotificationSettings(any()) }
        verify(exactly = 0) { PermissionHelper.showUsageAccessSettings(any()) }
        verify(exactly = 0) { PermissionHelper.showDrawOverlaysSetting(any()) }

        /** When **/
        val exactAlarmOpened = AppPermission.EXACT_ALARM.openSettings(context)

        /** Then **/
        assertTrue(exactAlarmOpened)
        verify(exactly = 1) { PermissionHelper.showExactAlarmSetting(context) }
    }

    /**
     * 위치 설정 이동이 기기 사용 기록 화면과 같은 분기를 따르는지 검증
     *
     * Given:
     * - 정확한 위치가 없거나, 위치 권한은 있고 기기 위치가 꺼진 상태
     * When:
     * - LOCATION.openSettings 호출
     * Then:
     * - 권한이 없으면 앱 정보 화면, 기기 위치만 꺼졌으면 기기 위치 설정 화면으로 이동하고 true
     */
    @Test
    fun test_05_locationOpenSettingsFollowsUsageLogBranch() = runTest {
        /** Given **/
        givenLocation(fine = false, background = true, enabled = true)

        /** When **/
        val withoutFine = AppPermission.LOCATION.openSettings(context)

        /** Then **/
        assertTrue(withoutFine)
        verify(exactly = 1) { PermissionHelper.showAppDetailsSettings(context) }
        verify(exactly = 0) { PermissionHelper.showLocationSourceSettings(any()) }

        /** Given **/
        givenLocation(fine = true, background = true, enabled = false)

        /** When **/
        val withoutDeviceLocation = AppPermission.LOCATION.openSettings(context)

        /** Then **/
        assertTrue(withoutDeviceLocation)
        verify(exactly = 1) { PermissionHelper.showAppDetailsSettings(context) }
        verify(exactly = 1) { PermissionHelper.showLocationSourceSettings(context) }
    }

    /**
     * 문자·연락처 설정 이동이 앱 정보 화면으로 가는지 검증
     *
     * Given:
     * - 앱 정보 화면 이동 함수를 받아 넘기도록 설정
     * When:
     * - SMS_CONTACTS.openSettings 호출
     * Then:
     * - true이고 showAppDetailsSettings 1회
     */
    @Test
    fun test_06_smsContactsOpensAppDetails() = runTest {
        /** Given / When **/
        val opened = AppPermission.SMS_CONTACTS.openSettings(context)

        /** Then **/
        assertTrue(opened)
        verify(exactly = 1) { PermissionHelper.showAppDetailsSettings(context) }
    }

    /**
     * 목록 순서대로 허용되지 않은 첫 권한을 돌려주는지 검증
     *
     * Given:
     * - 접근성 서비스 허용, 다른 앱 위에 표시와 알림 표시 허용 안 됨
     * When:
     * - [ACCESSIBILITY, OVERLAY, NOTIFICATION].firstMissing, [ACCESSIBILITY].firstMissing 호출
     * Then:
     * - 각각 OVERLAY, null
     */
    @Test
    fun test_07_firstMissingFollowsListOrder() = runTest {
        /** Given **/
        every { PermissionHelper.isAccessibilityServiceEnabled(context) } returns true
        every { PermissionHelper.canDrawOverlays(context) } returns false
        every { PermissionHelper.areNotificationsEnabled(context) } returns false

        /** When **/
        val missing = listOf(AppPermission.ACCESSIBILITY, AppPermission.OVERLAY, AppPermission.NOTIFICATION).firstMissing(context)
        val allGranted = listOf(AppPermission.ACCESSIBILITY).firstMissing(context)

        /** Then **/
        assertEquals(AppPermission.OVERLAY, missing)
        assertNull(allGranted)
    }
}
