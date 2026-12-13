package com.black.feature.studypopup.data

import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.OverlayPermissionStatus
import com.black.feature.studypopup.R
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.IOException

/** [StudyPopupToggle]의 저장 결과와 권한 확인에 따른 [ToolToggleResult] 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class StudyPopupToggleTest : BaseTest() {

    @MockK
    lateinit var repository: StudyPopupRepository

    @MockK
    lateinit var overlayPermissionStatus: OverlayPermissionStatus

    private lateinit var toggle: StudyPopupToggle

    @Before
    fun setupToggle() {
        coEvery { repository.setEnabled(any()) } returns Result.success(Unit)
        every { overlayPermissionStatus.canDrawOverlays() } returns true
        toggle = StudyPopupToggle(repository, overlayPermissionStatus)
    }

    /**
     * 켜기 저장 실패가 실패 결과인지 검증
     *
     * Given: 저장 실패
     * When: setEnabled(true)
     * Then: Failed(저장 실패 문구)
     */
    @Test
    fun test_01_enableSaveFails() = runTest {
        /** Given **/
        coEvery { repository.setEnabled(true) } returns Result.failure(IOException())

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Failed(R.string.study_popup_save_failed), result)
        verify(exactly = 0) { overlayPermissionStatus.canDrawOverlays() }
    }

    /**
     * 권한이 없어도 켜짐은 저장된 채 권한 필요 결과인지 검증
     *
     * Given: 저장 성공, 다른 앱 위에 표시 권한 없음
     * When: setEnabled(true)
     * Then: PermissionRequired(OVERLAY), 끄는 저장 호출 없음
     */
    @Test
    fun test_02_enableWithoutOverlay() = runTest {
        /** Given **/
        every { overlayPermissionStatus.canDrawOverlays() } returns false

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.OVERLAY), result)
        coVerify(exactly = 1) { repository.setEnabled(true) }
        coVerify(exactly = 0) { repository.setEnabled(false) }
    }

    /**
     * 권한이 있으면 완료 결과인지 검증
     *
     * Given: 저장 성공, 권한 있음
     * When: setEnabled(true)
     * Then: Done
     */
    @Test
    fun test_03_enableOk() = runTest {
        /** Given **/
        every { overlayPermissionStatus.canDrawOverlays() } returns true

        /** When **/
        val result = toggle.setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
        coVerify(exactly = 1) { repository.setEnabled(true) }
    }

    /**
     * 끄기가 권한과 무관하게 완료 결과인지 검증
     *
     * Given: 저장 성공, 권한 없음
     * When: setEnabled(false)
     * Then: Done
     */
    @Test
    fun test_04_disable() = runTest {
        /** Given **/
        every { overlayPermissionStatus.canDrawOverlays() } returns false

        /** When **/
        val result = toggle.setEnabled(false)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
        coVerify(exactly = 1) { repository.setEnabled(false) }
    }
}
