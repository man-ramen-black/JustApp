package com.black.core.ui.component

import android.view.HapticFeedbackConstants
import android.view.View
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.annotation.Config

/** [KeyPressHaptics]의 누름·뗌 진동 종류 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class KeyPressHapticsTest : BaseTest() {

    /** performHapticFeedback 호출을 기록하는 View 목업 */
    private fun mockView(): View = mockk {
        every { performHapticFeedback(any()) } returns true
    }

    /**
     * 누름은 VIRTUAL_KEY 진동인지 검증
     *
     * Given: View 목업으로 만든 KeyPressHaptics
     * When: press 호출
     * Then: performHapticFeedback(VIRTUAL_KEY) 한 번
     */
    @Test
    fun test_01_pressPerformsVirtualKey() = runTest {
        /** Given **/
        val view = mockView()
        val haptics = KeyPressHaptics(view)

        /** When **/
        haptics.press()

        /** Then **/
        verify(exactly = 1) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    }

    /**
     * API 27 이상에서 뗌은 VIRTUAL_KEY_RELEASE 진동인지 검증
     *
     * Given: API 34, View 목업으로 만든 KeyPressHaptics
     * When: release 호출
     * Then: performHapticFeedback(VIRTUAL_KEY_RELEASE) 한 번
     */
    @Test
    @Config(sdk = [34])
    fun test_02_releasePerformsVirtualKeyRelease() = runTest {
        /** Given **/
        val view = mockView()
        val haptics = KeyPressHaptics(view)

        /** When **/
        haptics.release()

        /** Then **/
        verify(exactly = 1) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE) }
    }

    /**
     * API 27 미만에서 뗌은 진동하지 않는지 검증
     *
     * Given: API 25, View 목업으로 만든 KeyPressHaptics
     * When: release 호출
     * Then: performHapticFeedback 호출 없음
     */
    @Test
    @Config(sdk = [25])
    fun test_03_releaseSkippedBelowApi27() = runTest {
        /** Given **/
        val view = mockView()
        val haptics = KeyPressHaptics(view)

        /** When **/
        haptics.release()

        /** Then **/
        verify(exactly = 0) { view.performHapticFeedback(any()) }
    }
}
