package com.black.feature.floatingbutton.service

import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.OverlayPermissionStatus
import com.black.test.BaseTest
import io.mockk.Runs
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.just
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [FloatingButtonToggle]의 권한 확인·시작·중지 결과 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class FloatingButtonToggleTest : BaseTest() {

    @MockK
    lateinit var controller: FloatingButtonController

    @MockK
    lateinit var overlayPermissionStatus: OverlayPermissionStatus

    private lateinit var toggle: FloatingButtonToggle

    @Before
    fun setupMocks() {
        every { controller.start() } just Runs
        every { controller.stop() } just Runs
        toggle = FloatingButtonToggle(controller, overlayPermissionStatus)
    }

    /**
     * 권한이 없으면 시작하지 않고 권한 필요 결과를 돌려주는지 검증
     *
     * Given: 다른 앱 위에 표시 권한 없음
     * When: setEnabled(true)
     * Then: PermissionRequired(OVERLAY), start 호출 없음
     */
    @Test
    fun test_01_enableWithoutOverlayReturnsPermissionRequired() = runTest {
        /** Given **/
        every { overlayPermissionStatus.canDrawOverlays() } returns false

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.OVERLAY), result)
        verify(exactly = 0) { controller.start() }
    }

    /**
     * 권한이 있으면 시작하는지 검증
     *
     * Given: 다른 앱 위에 표시 권한 있음
     * When: setEnabled(true)
     * Then: Done, start 1회
     */
    @Test
    fun test_02_enableWithOverlayStarts() = runTest {
        /** Given **/
        every { overlayPermissionStatus.canDrawOverlays() } returns true

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
        verify(exactly = 1) { controller.start() }
    }

    /**
     * 끄면 중지하는지 검증
     *
     * Given: 없음
     * When: setEnabled(false)
     * Then: Done, stop 1회
     */
    @Test
    fun test_03_disableStops() = runTest {
        /** When **/
        val result = toggle.setEnabled(false)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
        verify(exactly = 1) { controller.stop() }
    }
}
