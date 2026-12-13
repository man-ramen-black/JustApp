package com.black.app.ui.main.tool.source

import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.floatingbutton.service.FloatingButtonToggle
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [FloatingButtonStatusSource]의 실행 상태와 켜기·끄기 위임 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class FloatingButtonStatusSourceTest : BaseTest() {

    @MockK
    lateinit var toggle: FloatingButtonToggle

    /**
     * 서비스가 실행 중이면 켜짐과 켜진 스위치인지 검증
     *
     * Given: running true
     * When: 상태 수집
     * Then: ON, Switch(true)
     */
    @Test
    fun test_01_runningIsOn() = runTest {
        /** Given **/
        every { toggle.running } returns MutableStateFlow(true)

        /** When **/
        val status = FloatingButtonStatusSource(toggle).status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.FLOATING_BUTTON, ToolState.ON, trailing = ToolTrailing.Switch(true)), status)
    }

    /**
     * 서비스가 멈춰 있으면 꺼짐과 꺼진 스위치인지 검증
     *
     * Given: running false
     * When: 상태 수집
     * Then: OFF, Switch(false)
     */
    @Test
    fun test_02_stoppedIsOff() = runTest {
        /** Given **/
        every { toggle.running } returns MutableStateFlow(false)

        /** When **/
        val status = FloatingButtonStatusSource(toggle).status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.FLOATING_BUTTON, ToolState.OFF, trailing = ToolTrailing.Switch(false)), status)
    }

    /**
     * 켜기·끄기를 FloatingButtonToggle에 위임하는지 검증
     *
     * Given: FloatingButtonToggle.setEnabled(true)가 PermissionRequired(OVERLAY) 반환
     * When: setEnabled(true)
     * Then: 같은 결과, FloatingButtonToggle.setEnabled(true) 호출
     */
    @Test
    fun test_03_setEnabledDelegatesToToggle() = runTest {
        /** Given **/
        every { toggle.setEnabled(true) } returns ToolToggleResult.PermissionRequired(AppPermission.OVERLAY)

        /** When **/
        val result = FloatingButtonStatusSource(toggle).setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.OVERLAY), result)
        verify { toggle.setEnabled(true) }
    }
}
