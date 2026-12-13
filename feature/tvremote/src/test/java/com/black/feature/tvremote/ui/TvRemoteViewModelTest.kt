package com.black.feature.tvremote.ui

import com.black.core.bluetooth.HidRemoteState
import com.black.feature.tvremote.R
import com.black.feature.tvremote.data.TvRemoteRepository
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.model.TvRemoteSettings
import com.black.feature.tvremote.model.TvRemoteSupport
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

/** [TvRemoteViewModel]의 상태 조회, 대상 기기 저장, 버튼 요청과 이벤트 발송 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TvRemoteViewModelTest : BaseTest() {
    companion object {
        private val MIBOX = PairedDevice("EC:FA:5C:83:AF:C5", "MIBOX4")
    }

    @MockK
    lateinit var repository: TvRemoteRepository

    @MockK
    lateinit var systemControl: TvRemoteSystemControl

    private val connectionState = MutableStateFlow(HidRemoteState.UNREGISTERED)

    @Before
    fun setupMocks() {
        every { repository.settings } returns flowOf(TvRemoteSettings(MIBOX.address, MIBOX.name))
        coEvery { repository.saveTarget(any()) } returns Result.success(Unit)
        every { systemControl.connectionState } returns connectionState
        every { systemControl.hasBluetoothPermission() } returns true
        every { systemControl.isBluetoothEnabled() } returns true
        every { systemControl.pairedDevices() } returns listOf(MIBOX)
        coEvery { systemControl.isHidDeviceSupported() } returns true
        every { systemControl.isIgnoringBatteryOptimizations() } returns true
        every { systemControl.send(any()) } returns true
        every { systemControl.hold(any()) } returns true
        every { systemControl.release(any()) } returns true
        every { systemControl.prepare() } returns true
        every { systemControl.connect() } returns true
        every { systemControl.requestPinShortcut(any()) } returns true
    }

    private fun createViewModel() = TvRemoteViewModel(repository, systemControl)
        .also { waitCoroutine() }

    /**
     * 상태 조회가 권한·블루투스·페어링 목록·지원 여부를 반영하고 리모컨을 쓸 수 있게 하는지 검증
     *
     * Given: 권한 허용, 블루투스 켜짐, 페어링 기기 MIBOX, HID 지원, 저장된 대상 MIBOX
     * When: refreshStatus
     * Then: pairedDevices [MIBOX], support SUPPORTED, targetAddress MIBOX, remoteEnabled true
     */
    @Test
    fun test_01_refreshStatusEnablesRemote() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        viewModel.refreshStatus()
        waitCoroutine()

        /** Then **/
        val uiState = viewModel.uiState.value
        assertEquals(listOf(MIBOX), uiState.pairedDevices)
        assertEquals(TvRemoteSupport.SUPPORTED, uiState.support)
        assertEquals(MIBOX.address, uiState.targetAddress)
        assertTrue(uiState.remoteEnabled)
    }

    /**
     * 권한이 없으면 페어링 목록을 조회하지 않고 리모컨을 막는지 검증
     *
     * Given: 권한 없음
     * When: refreshStatus
     * Then: pairedDevices 호출 없음, 목록 비어 있음, remoteEnabled false
     */
    @Test
    fun test_02_noPermissionSkipsPairedDevices() = runTest {
        /** Given **/
        every { systemControl.hasBluetoothPermission() } returns false
        val viewModel = createViewModel()

        /** When **/
        viewModel.refreshStatus()
        waitCoroutine()

        /** Then **/
        verify(exactly = 0) { systemControl.pairedDevices() }
        assertEquals(emptyList<PairedDevice>(), viewModel.uiState.value.pairedDevices)
        assertFalse(viewModel.uiState.value.remoteEnabled)
    }

    /**
     * HID 기기 프로필을 지원하지 않으면 지원 안 함 상태로 리모컨을 막는지 검증
     *
     * Given: isHidDeviceSupported false
     * When: refreshStatus
     * Then: support UNSUPPORTED, remoteEnabled false
     */
    @Test
    fun test_03_unsupportedDeviceDisablesRemote() = runTest {
        /** Given **/
        coEvery { systemControl.isHidDeviceSupported() } returns false
        val viewModel = createViewModel()

        /** When **/
        viewModel.refreshStatus()
        waitCoroutine()

        /** Then **/
        assertEquals(TvRemoteSupport.UNSUPPORTED, viewModel.uiState.value.support)
        assertFalse(viewModel.uiState.value.remoteEnabled)
    }

    /**
     * 블루투스가 꺼져 있으면 지원 여부를 확인하지 않고 확인 중으로 두는지 검증
     *
     * Given: 블루투스 꺼짐
     * When: refreshStatus
     * Then: isHidDeviceSupported 호출 없음, support CHECKING
     */
    @Test
    fun test_04_bluetoothOffKeepsSupportChecking() = runTest {
        /** Given **/
        every { systemControl.isBluetoothEnabled() } returns false
        val viewModel = createViewModel()

        /** When **/
        viewModel.refreshStatus()
        waitCoroutine()

        /** Then **/
        coVerify(exactly = 0) { systemControl.isHidDeviceSupported() }
        assertEquals(TvRemoteSupport.CHECKING, viewModel.uiState.value.support)
    }

    /**
     * 기기를 고르면 저장하고, 저장에 실패하면 연결하지 않고 토스트 이벤트를 보내는지 검증
     *
     * Given: saveTarget 실패
     * When: selectTarget(MIBOX)
     * Then: saveTarget(MIBOX) 호출, connect 호출 없음, EventShowToast(tv_remote_save_failed)
     */
    @Test
    fun test_05_selectTargetSavesAndReportsFailure() = runTest {
        /** Given **/
        coEvery { repository.saveTarget(any()) } returns Result.failure(IOException())
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.selectTarget(MIBOX) }

        /** Then **/
        coVerify { repository.saveTarget(MIBOX) }
        verify(exactly = 0) { systemControl.connect() }
        assertEquals(listOf(TvRemoteViewModel.EventShowToast(R.string.tv_remote_save_failed)), events)
    }

    /**
     * 서비스를 시작하지 못하면 버튼 요청이 토스트 이벤트를 보내는지 검증
     *
     * Given: send false
     * When: press(HOME)
     * Then: send(HOME) 호출, EventShowToast(tv_remote_start_denied)
     */
    @Test
    fun test_06_pressStartDeniedShowsToast() = runTest {
        /** Given **/
        every { systemControl.send(any()) } returns false
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.press(TvRemoteButton.HOME) }

        /** Then **/
        verify { systemControl.send(TvRemoteButton.HOME) }
        assertEquals(listOf(TvRemoteViewModel.EventShowToast(R.string.tv_remote_start_denied)), events)
    }

    /**
     * 페어링이 HID 앱 등록을 요청한 뒤 블루투스 설정 화면 표시 이벤트를 보내는지 검증
     *
     * Given: prepare true
     * When: pair
     * Then: prepare 호출, EventOpenBluetoothSettings
     */
    @Test
    fun test_07_pairPreparesAndOpensBluetoothSettings() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.pair() }

        /** Then **/
        verify { systemControl.prepare() }
        assertEquals(listOf(TvRemoteViewModel.EventOpenBluetoothSettings), events)
    }

    /**
     * 런처가 고정을 지원하지 않으면 토스트 이벤트를 보내는지 검증
     *
     * Given: requestPinShortcut false
     * When: pinShortcut(WAKE_UP)
     * Then: EventShowToast(tv_remote_pin_unsupported)
     */
    @Test
    fun test_08_pinShortcutUnsupportedShowsToast() = runTest {
        /** Given **/
        every { systemControl.requestPinShortcut(any()) } returns false
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.pinShortcut(TvRemoteButton.WAKE_UP) }

        /** Then **/
        assertEquals(listOf(TvRemoteViewModel.EventShowToast(R.string.tv_remote_pin_unsupported)), events)
    }

    /**
     * 기기를 고르면 저장한 뒤 그 기기에 연결을 요청하는지 검증
     *
     * Given: saveTarget 성공
     * When: selectTarget(MIBOX)
     * Then: saveTarget(MIBOX) 뒤 connect 호출, 이벤트 없음
     */
    @Test
    fun test_09_selectTargetConnects() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.selectTarget(MIBOX) }

        /** Then **/
        coVerifyOrder {
            repository.saveTarget(MIBOX)
            systemControl.connect()
        }
        assertEquals(emptyList<TvRemoteViewModel.TvRemoteEvent>(), events)
    }

    /**
     * 서비스를 시작하지 못하면 연결 요청이 토스트 이벤트를 보내는지 검증
     *
     * Given: connect false
     * When: connect
     * Then: EventShowToast(tv_remote_start_denied)
     */
    @Test
    fun test_10_connectStartDeniedShowsToast() = runTest {
        /** Given **/
        every { systemControl.connect() } returns false
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.connect() }

        /** Then **/
        assertEquals(listOf(TvRemoteViewModel.EventShowToast(R.string.tv_remote_start_denied)), events)
    }

    /**
     * 저장된 대상 기기가 있으면 연결 설정을 접고, 전환하면 펼치는지 검증
     *
     * Given: 저장된 대상 MIBOX
     * When: ViewModel 생성 뒤 toggleSettings
     * Then: 생성 직후 settingsExpanded false, 전환 뒤 true
     */
    @Test
    fun test_11_savedTargetCollapsesSettingsAndToggleExpands() = runTest {
        /** Given **/
        val viewModel = createViewModel()
        val expandedAfterLoad = viewModel.uiState.value.settingsExpanded

        /** When **/
        viewModel.toggleSettings()

        /** Then **/
        assertFalse(expandedAfterLoad)
        assertTrue(viewModel.uiState.value.settingsExpanded)
    }

    /**
     * 저장된 대상 기기가 없으면 처음부터 연결 설정을 펼치고, 이후 설정이 다시 들어와도 접은 상태를 유지하는지 검증
     *
     * Given: 저장된 대상 없음
     * When: ViewModel 생성, toggleSettings로 접은 뒤 대상 없는 설정 다시 수신
     * Then: 생성 직후 settingsExpanded true, 다시 수신한 뒤 false
     */
    @Test
    fun test_12_noTargetExpandsSettingsOnlyOnFirstLoad() = runTest {
        /** Given **/
        val settings = MutableStateFlow(TvRemoteSettings(null, null))
        every { repository.settings } returns settings
        val viewModel = createViewModel()
        val expandedAfterLoad = viewModel.uiState.value.settingsExpanded

        /** When **/
        viewModel.toggleSettings()
        settings.value = TvRemoteSettings(null, "")
        waitCoroutine()

        /** Then **/
        assertTrue(expandedAfterLoad)
        assertFalse(viewModel.uiState.value.settingsExpanded)
    }

    /**
     * 누르고 있기·떼기 요청을 전달하고 서비스를 시작하지 못하면 토스트 이벤트를 보내는지 검증
     *
     * Given: hold true, release false
     * When: hold(RIGHT), release(RIGHT)
     * Then: hold(RIGHT)·release(RIGHT) 호출, EventShowToast(tv_remote_start_denied) 한 번
     */
    @Test
    fun test_13_holdAndReleaseRequestKeysAndToastOnDenied() = runTest {
        /** Given **/
        every { systemControl.release(any()) } returns false
        val viewModel = createViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) {
            viewModel.hold(TvRemoteButton.RIGHT)
            viewModel.release(TvRemoteButton.RIGHT)
        }

        /** Then **/
        verify {
            systemControl.hold(TvRemoteButton.RIGHT)
            systemControl.release(TvRemoteButton.RIGHT)
        }
        assertEquals(listOf(TvRemoteViewModel.EventShowToast(R.string.tv_remote_start_denied)), events)
    }

    /**
     * 저장된 대상 기기 이름과 서비스의 연결 상태를 화면 상태에 반영하는지 검증
     *
     * Given: 저장된 대상 MIBOX, 연결 상태 UNREGISTERED
     * When: ViewModel 생성 뒤 연결 상태가 CONNECTED로 바뀜
     * Then: targetName "MIBOX4", 생성 직후 connectionState UNREGISTERED, 바뀐 뒤 CONNECTED
     */
    @Test
    fun test_14_targetNameAndConnectionStateReflected() = runTest {
        /** Given **/
        val viewModel = createViewModel()
        val stateAfterLoad = viewModel.uiState.value.connectionState

        /** When **/
        connectionState.value = HidRemoteState.CONNECTED
        waitCoroutine()

        /** Then **/
        assertEquals(MIBOX.name, viewModel.uiState.value.targetName)
        assertEquals(HidRemoteState.UNREGISTERED, stateAfterLoad)
        assertEquals(HidRemoteState.CONNECTED, viewModel.uiState.value.connectionState)
    }
}
