package com.black.feature.chiikawaplayer.ui

import com.black.feature.chiikawaplayer.R
import com.black.feature.chiikawaplayer.data.ChiikawaPlayerRepository
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.IOException

/** [ChiikawaPlayerViewModel]의 설정 불러오기, 즉시 저장·입력 검증, 알림 접근 상태 조회와 이벤트 발송 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ChiikawaPlayerViewModelTest : BaseTest() {

    @MockK
    lateinit var repository: ChiikawaPlayerRepository

    @MockK
    lateinit var systemControl: ChiikawaPlayerSystemControl

    @Before
    fun setupMocks() {
        every { repository.settings } returns flowOf(ChiikawaPlayerSettings())
        every { systemControl.isNotificationListenerEnabled() } returns true
        coEvery { repository.saveEnabled(any()) } returns Result.success(Unit)
        coEvery { repository.saveEndingSeconds(any()) } returns Result.success(Unit)
    }

    /** ViewModel 생성 후 init의 설정 불러오기까지 대기 */
    private fun createViewModel() = ChiikawaPlayerViewModel(repository, systemControl)
        .also { waitCoroutine() }

    /**
     * 설정을 불러오기 전에는 입력이 비활성 상태이고 불러온 뒤 저장값이 반영되는지 검증
     *
     * Given: 저장 설정을 늦게 내보내는 Flow
     * When: ViewModel 생성, 이어서 저장 설정(꺼짐, 45초) 내보냄
     * Then: 내보내기 전 settingsLoaded false, 이후 true와 저장값 반영
     */
    @Test
    fun test_01_settingsLoadedAfterSavedSettingsArrive() = runTest {
        /** Given **/
        val gate = CompletableDeferred<Unit>()
        every { repository.settings } returns flow {
            gate.await()
            emit(ChiikawaPlayerSettings(enabled = false, endingSeconds = 45))
        }

        /** When **/
        val viewModel = createViewModel()
        val loadedBefore = viewModel.uiState.value.settingsLoaded
        gate.complete(Unit)
        waitCoroutine()

        /** Then **/
        assertFalse(loadedBefore)
        val uiState = viewModel.uiState.value
        assertTrue(uiState.settingsLoaded)
        assertFalse(uiState.enabled)
        assertEquals("45", uiState.endingSecondsInput)
        assertTrue(uiState.notificationListenerEnabled)
    }

    /**
     * 자동 건너뛰기를 끄면 상태에 반영하고 즉시 저장하는지 검증
     *
     * Given: 설정을 불러온 ViewModel
     * When: setEnabled(false)
     * Then: enabled false, saveEnabled(false) 호출
     */
    @Test
    fun test_02_setEnabledSavesImmediately() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        viewModel.setEnabled(false)
        waitCoroutine()

        /** Then **/
        assertFalse(viewModel.uiState.value.enabled)
        coVerify(exactly = 1) { repository.saveEnabled(false) }
    }

    /**
     * 범위 안 엔딩 노래 길이를 입력하면 저장하고 오류를 표시하지 않는지 검증
     *
     * Given: 설정을 불러온 ViewModel
     * When: updateEndingSecondsInput("45")
     * Then: 입력 "45", 오류 false, saveEndingSeconds(45) 호출
     */
    @Test
    fun test_03_validEndingSecondsSaved() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        viewModel.updateEndingSecondsInput("45")
        waitCoroutine()

        /** Then **/
        assertEquals("45", viewModel.uiState.value.endingSecondsInput)
        assertFalse(viewModel.uiState.value.endingSecondsError)
        coVerify(exactly = 1) { repository.saveEndingSeconds(45) }
    }

    /**
     * 범위 경계값 0과 120은 저장하는지 검증
     *
     * Given: 설정을 불러온 ViewModel
     * When: "0", "120" 차례로 입력
     * Then: saveEndingSeconds(0), saveEndingSeconds(120) 호출, 오류 false
     */
    @Test
    fun test_04_boundaryEndingSecondsSaved() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        viewModel.updateEndingSecondsInput("0")
        viewModel.updateEndingSecondsInput("120")
        waitCoroutine()

        /** Then **/
        assertFalse(viewModel.uiState.value.endingSecondsError)
        coVerify(exactly = 1) { repository.saveEndingSeconds(0) }
        coVerify(exactly = 1) { repository.saveEndingSeconds(120) }
    }

    /**
     * 범위 밖이거나 숫자가 아닌 입력은 저장하지 않고 오류를 표시하는지 검증
     *
     * Given: 설정을 불러온 ViewModel
     * When: "121", "-1", "abc", "" 차례로 입력
     * Then: 입력마다 오류 true, saveEndingSeconds 미호출
     */
    @Test
    fun test_05_invalidEndingSecondsNotSaved() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When / Then **/
        listOf("121", "-1", "abc", "").forEach { input ->
            viewModel.updateEndingSecondsInput(input)
            waitCoroutine()
            assertEquals(input, viewModel.uiState.value.endingSecondsInput)
            assertTrue(viewModel.uiState.value.endingSecondsError)
        }
        coVerify(exactly = 0) { repository.saveEndingSeconds(any()) }
    }

    /**
     * 오류 표시 중 올바른 값을 입력하면 오류를 지우고 저장하는지 검증
     *
     * Given: "121" 입력으로 오류가 표시된 ViewModel
     * When: "60" 입력
     * Then: 오류 false, saveEndingSeconds(60) 호출
     */
    @Test
    fun test_06_validInputClearsError() = runTest {
        /** Given **/
        val viewModel = createViewModel()
        viewModel.updateEndingSecondsInput("121")

        /** When **/
        viewModel.updateEndingSecondsInput("60")
        waitCoroutine()

        /** Then **/
        assertFalse(viewModel.uiState.value.endingSecondsError)
        coVerify(exactly = 1) { repository.saveEndingSeconds(60) }
    }

    /**
     * 알림 접근 상태를 다시 조회해 반영하는지 검증
     *
     * Given: 알림 접근 허용으로 생성한 ViewModel
     * When: 알림 접근이 꺼진 뒤 refreshStatus
     * Then: notificationListenerEnabled false
     */
    @Test
    fun test_07_refreshStatusReflectsNotificationListener() = runTest {
        /** Given **/
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.notificationListenerEnabled)
        every { systemControl.isNotificationListenerEnabled() } returns false

        /** When **/
        viewModel.refreshStatus()

        /** Then **/
        assertFalse(viewModel.uiState.value.notificationListenerEnabled)
    }

    /**
     * 알림 접근 설정 열기 요청이 이벤트로 발송되는지 검증
     *
     * Given: 설정을 불러온 ViewModel
     * When: openNotificationListenerSettings
     * Then: EventOpenNotificationListenerSettings 발송
     */
    @Test
    fun test_08_openNotificationListenerSettingsSendsEvent() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        val receivedEvents = collectDuring(viewModel.events) { viewModel.openNotificationListenerSettings() }

        /** Then **/
        assertEquals(listOf(ChiikawaPlayerViewModel.EventOpenNotificationListenerSettings), receivedEvents)
    }

    /**
     * 저장에 실패하면 실패 토스트 이벤트를 발송하는지 검증
     *
     * Given: 저장이 실패하는 Repository
     * When: setEnabled(false)
     * Then: EventShowToast(저장 실패 문구) 발송
     */
    @Test
    fun test_09_saveFailureSendsToastEvent() = runTest {
        /** Given **/
        coEvery { repository.saveEnabled(any()) } returns Result.failure(IOException("disk"))
        val viewModel = createViewModel()

        /** When **/
        val receivedEvents = collectDuring(viewModel.events) { viewModel.setEnabled(false) }

        /** Then **/
        assertEquals(
            listOf(ChiikawaPlayerViewModel.EventShowToast(R.string.chiikawa_player_save_failed)),
            receivedEvents,
        )
    }
}
