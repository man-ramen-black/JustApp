package com.black.feature.tvremote.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import com.black.app.testutil.BaseUiTest
import com.black.core.bluetooth.HidRemoteState
import com.black.core.ui.theme.BlackTheme
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.model.TvRemoteSupport
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/**
 * [TvRemoteScreen]의 상태 표시, 기기 선택, 버튼·터치 패드 입력 연결을 검증하는 Compose UI 테스트
 *
 * 권한·블루투스·HID 지원 여부가 기기 상태로 갈리므로 [TvRemoteContent]에 상태를 주입해 분기마다 고정된 기대값으로 검증.
 * 테스트 기기가 실제 미박스와 페어링돼 있어 실제 전송이 일어나는 Screen의 버튼은 누르지 않음.
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TvRemoteScreenTest : BaseUiTest() {
    companion object {
        private val MIBOX = PairedDevice("EC:FA:5C:83:AF:C5", "MIBOX4")
        private val READY_STATE = TvRemoteUiState(
            settingsLoaded = true,
            permissionGranted = true,
            bluetoothEnabled = true,
            support = TvRemoteSupport.SUPPORTED,
            connectionState = HidRemoteState.CONNECTED,
            ignoringBatteryOptimizations = true,
            pairedDevices = listOf(MIBOX),
            targetAddress = MIBOX.address,
            settingsExpanded = true,
        )
    }

    /** [hostTvRemoteContent]로 호스팅한 콘텐츠에 주입하는 화면 상태 */
    private val contentUiState = mutableStateOf(READY_STATE)
    private val pressed = mutableListOf<TvRemoteButton>()
    private val longPressed = mutableListOf<TvRemoteButton>()
    private val selected = mutableListOf<PairedDevice>()
    private var connectCount = 0
    private var pairCount = 0
    private var toggleSettingsCount = 0

    /** TvRemoteScreen을 HiltTestActivity에 setContent로 호스팅 */
    private fun hostTvRemoteScreen() {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    TvRemoteScreen(onNavigateUp = {})
                }
            }
        }
    }

    /** [contentUiState]를 주입하고 입력을 기록하는 TvRemoteContent를 HiltTestActivity에 setContent로 호스팅 */
    private fun hostTvRemoteContent() {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    TvRemoteContent(
                        uiState = contentUiState.value,
                        onNavigateUp = {},
                        onToggleSettings = { toggleSettingsCount++ },
                        onClickPermission = {},
                        onClickBluetooth = {},
                        onClickBatteryOptimization = {},
                        onConnect = { connectCount++ },
                        onSelectDevice = { selected += it },
                        onPair = { pairCount++ },
                        onPress = { pressed += it },
                        onLongPress = { longPressed += it },
                    )
                }
            }
        }
    }

    /**
     * Screen이 제목과 연결 설정 버튼을 표시하는지 검증
     *
     * 연결 설정 펼침 여부는 기기에 저장된 대상 기기로 갈려 검증하지 않음
     *
     * Given:
     * - HiltTestActivity에 TvRemoteScreen 호스팅
     * When:
     * - 화면 표시
     * Then:
     * - 제목, 연결 설정 버튼 표시
     */
    @Test
    fun test_01_screenShowsTitleAndSettingsButton() {
        /** Given / When **/
        hostTvRemoteScreen()

        /** Then **/
        assertTagDisplayed(TvRemoteTestTags.TITLE)
        assertTagDisplayed(TvRemoteTestTags.SETTINGS_BUTTON)
    }

    /**
     * 페어링 기기 행을 누르면 그 기기를 고르는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태(MIBOX 페어링, 대상 MIBOX)
     * When:
     * - MIBOX 행 클릭
     * Then:
     * - onSelectDevice(MIBOX)
     */
    @Test
    fun test_02_deviceRowSelectsDevice() {
        /** Given **/
        hostTvRemoteContent()

        /** When **/
        clickTag(TvRemoteTestTags.DEVICE_ROW_PREFIX + MIBOX.address, scrollTo = true)

        /** Then **/
        assertEquals(listOf(MIBOX), selected)
    }

    /**
     * 버튼 클릭은 전송, 길게 누름은 바로가기 고정으로 이어지는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 켜기 버튼 클릭, 홈 버튼 길게 누름
     * Then:
     * - pressed [WAKE_UP], longPressed [HOME]
     */
    @Test
    fun test_03_buttonClickAndLongPress() {
        /** Given **/
        hostTvRemoteContent()

        /** When **/
        clickTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.WAKE_UP.broadcastName, scrollTo = true)
        composeRule.onNodeWithTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.HOME.broadcastName)
            .performScrollTo()
            .performTouchInput { longClick() }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(TvRemoteButton.WAKE_UP), pressed)
        assertEquals(listOf(TvRemoteButton.HOME), longPressed)
    }

    /**
     * 터치 패드 스와이프·탭이 방향·확인으로 이어지는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 터치 패드 왼쪽 스와이프, 위쪽 스와이프, 탭
     * Then:
     * - pressed [LEFT, UP, OK]
     */
    @Test
    fun test_04_touchPadSwipesAndTap() {
        /** Given **/
        hostTvRemoteContent()
        val touchPad = composeRule.onNodeWithTag(TvRemoteTestTags.TOUCH_PAD).performScrollTo()

        /** When **/
        touchPad.performTouchInput { swipeLeft() }
        touchPad.performTouchInput { swipeUp() }
        touchPad.performTouchInput { click() }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(TvRemoteButton.LEFT, TvRemoteButton.UP, TvRemoteButton.OK), pressed)
    }

    /**
     * 지원하지 않는 기기는 안내 문구만 보이고 기기 선택과 리모컨이 없는지 검증
     *
     * Given:
     * - support UNSUPPORTED
     * When:
     * - 콘텐츠 표시
     * Then:
     * - 안내 문구 표시, 페어링 버튼과 터치 패드 없음
     */
    @Test
    fun test_05_unsupportedShowsMessageOnly() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(support = TvRemoteSupport.UNSUPPORTED)

        /** When **/
        hostTvRemoteContent()

        /** Then **/
        assertTagDisplayed(TvRemoteTestTags.UNSUPPORTED_MESSAGE, scrollTo = true)
        assertTagNotExists(TvRemoteTestTags.PAIR_BUTTON)
        assertTagNotExists(TvRemoteTestTags.TOUCH_PAD)
    }

    /**
     * 대상 기기를 고르지 않으면 버튼이 비활성인지 검증
     *
     * Given:
     * - targetAddress null
     * When:
     * - 콘텐츠 표시
     * Then:
     * - 켜기 버튼 비활성
     */
    @Test
    fun test_06_noTargetDisablesButtons() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(targetAddress = null)

        /** When **/
        hostTvRemoteContent()

        /** Then **/
        assertTagExists(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.WAKE_UP.broadcastName)
            .assertIsNotEnabled()
    }

    /**
     * 연결 안 된 상태에서 연결 행을 누르면 연결을 요청하고, 연결된 상태에서는 요청하지 않는지 검증
     *
     * Given:
     * - connectionState REGISTERED
     * When:
     * - 연결 행 클릭, connectionState를 CONNECTED로 바꾼 뒤 다시 클릭
     * Then:
     * - onConnect 한 번
     */
    @Test
    fun test_07_connectionRowConnectsWhenDisconnected() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(connectionState = HidRemoteState.REGISTERED)
        hostTvRemoteContent()

        /** When **/
        clickTag(TvRemoteTestTags.CONNECTION_ROW, scrollTo = true)
        contentUiState.value = READY_STATE
        composeRule.waitForIdle()
        clickTag(TvRemoteTestTags.CONNECTION_ROW, scrollTo = true)

        /** Then **/
        assertEquals(1, connectCount)
    }

    /**
     * 페어링 버튼을 누르면 페어링을 요청하는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 페어링 버튼 클릭
     * Then:
     * - onPair 한 번
     */
    @Test
    fun test_08_pairButtonRequestsPairing() {
        /** Given **/
        hostTvRemoteContent()

        /** When **/
        clickTag(TvRemoteTestTags.PAIR_BUTTON, scrollTo = true)

        /** Then **/
        assertEquals(1, pairCount)
    }

    /**
     * 연결 설정을 접으면 리모컨만 보이는지 검증
     *
     * Given:
     * - settingsExpanded false
     * When:
     * - 콘텐츠 표시
     * Then:
     * - 켜기 버튼, 터치 패드 표시
     * - 권한 행, 연결 행, 페어링 버튼 없음
     */
    @Test
    fun test_09_collapsedSettingsShowsRemoteOnly() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false)

        /** When **/
        hostTvRemoteContent()

        /** Then **/
        assertTagDisplayed(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.WAKE_UP.broadcastName)
        assertTagDisplayed(TvRemoteTestTags.TOUCH_PAD)
        assertTagNotExists(TvRemoteTestTags.PERMISSION_ROW)
        assertTagNotExists(TvRemoteTestTags.CONNECTION_ROW)
        assertTagNotExists(TvRemoteTestTags.PAIR_BUTTON)
    }

    /**
     * 연결 설정 버튼을 누르면 연결 설정 전환을 요청하는지 검증
     *
     * Given:
     * - settingsExpanded false
     * When:
     * - 연결 설정 버튼 클릭
     * Then:
     * - onToggleSettings 한 번
     */
    @Test
    fun test_10_settingsButtonTogglesSettings() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false)
        hostTvRemoteContent()

        /** When **/
        clickTag(TvRemoteTestTags.SETTINGS_BUTTON)

        /** Then **/
        assertEquals(1, toggleSettingsCount)
    }
}
