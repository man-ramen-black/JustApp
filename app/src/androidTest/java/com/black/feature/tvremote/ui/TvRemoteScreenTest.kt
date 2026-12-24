package com.black.feature.tvremote.ui

import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.black.app.testutil.BaseUiTest
import com.black.app.testutil.HapticRecordingView
import com.black.core.bluetooth.HidRemoteState
import com.black.core.ui.theme.BlackTheme
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.model.TvRemoteSupport
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import kotlin.math.abs

/**
 * [TvRemoteScreen]의 상태 표시, 리모컨 위 연결 상태 줄, 기기 선택, 버튼·터치 패드 입력 연결, 버튼 배치와 접근성 설명을 검증하는 Compose UI 테스트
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
            targetName = MIBOX.name,
            settingsExpanded = true,
        )
    }

    /** [hostTvRemoteContent]로 호스팅한 콘텐츠에 주입하는 화면 상태 */
    private val contentUiState = mutableStateOf(READY_STATE)
    private val pressed = mutableListOf<TvRemoteButton>()
    private val longPressed = mutableListOf<TvRemoteButton>()
    private val held = mutableListOf<TvRemoteButton>()
    private val released = mutableListOf<TvRemoteButton>()
    private val selected = mutableListOf<PairedDevice>()
    private var connectCount = 0
    private var pairCount = 0
    private var toggleSettingsCount = 0
    private lateinit var hapticView: HapticRecordingView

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

    /**
     * [contentUiState]를 주입하고 입력을 기록하는 TvRemoteContent를 HiltTestActivity에 setContent로 호스팅
     *
     * [recordHaptics]가 true면 화면 View 대신 [hapticView]가 진동 요청을 받아 기록.
     * 리플이 LocalView의 부모 ViewGroup에 그려지므로 [hapticView]를 화면 콘텐츠 영역에 붙임
     */
    private fun hostTvRemoteContent(recordHaptics: Boolean = false) {
        onHostActivity { activity ->
            hapticView = HapticRecordingView(activity)
            activity.setContent {
                val view = if (recordHaptics) hapticView else LocalView.current
                CompositionLocalProvider(LocalView provides view) {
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
                            onHold = { held += it },
                            onRelease = { released += it },
                        )
                    }
                }
            }
            // setContent가 콘텐츠 영역을 비우므로 그 뒤에 붙임
            if (recordHaptics) {
                activity.addContentView(hapticView, ViewGroup.LayoutParams(0, 0))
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
     * 원형 터치 패드 안의 스와이프는 방향 누르고 떼기, 탭은 확인으로 이어지는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 터치 패드 원 안에서 왼쪽 스와이프, 위쪽 스와이프, 가운데 탭
     * Then:
     * - held [LEFT, UP], released [LEFT, UP]
     * - pressed [OK]
     */
    @Test
    fun test_04_touchPadSwipesAndTap() {
        /** Given **/
        hostTvRemoteContent()
        val touchPad = composeRule.onNodeWithTag(TvRemoteTestTags.TOUCH_PAD).performScrollTo()

        /** When **/
        touchPad.performTouchInput { swipeLeft(startX = centerX + width / 4f, endX = centerX - width / 4f) }
        touchPad.performTouchInput { swipeUp(startY = centerY + height / 4f, endY = centerY - height / 4f) }
        touchPad.performTouchInput { click() }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(TvRemoteButton.LEFT, TvRemoteButton.UP), held)
        assertEquals(listOf(TvRemoteButton.LEFT, TvRemoteButton.UP), released)
        assertEquals(listOf(TvRemoteButton.OK), pressed)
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

    /**
     * 원형 터치 패드 밖 모서리를 누르면 아무 입력도 보내지 않는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 터치 패드 영역의 왼쪽 위 모서리(원 밖) 탭
     * Then:
     * - pressed·held 비어 있음
     */
    @Test
    fun test_11_touchPadCornerOutsideCircleIgnored() {
        /** Given **/
        hostTvRemoteContent()
        val touchPad = composeRule.onNodeWithTag(TvRemoteTestTags.TOUCH_PAD).performScrollTo()

        /** When **/
        touchPad.performTouchInput { click(Offset(2f, 2f)) }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(emptyList<TvRemoteButton>(), pressed)
        assertEquals(emptyList<TvRemoteButton>(), held)
    }

    /**
     * 아이콘 버튼이 버튼 이름을 접근성 설명으로 노출하는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 콘텐츠 표시
     * Then:
     * - 전원 "전원", 켜기 "켜기", 끄기 "끄기", 메뉴 "메뉴", 뒤로 "뒤로", 홈 "홈"
     * - 음소거 "음소거", 재생·일시정지 "재생·일시정지", 볼륨 크게 "볼륨 크게", 볼륨 작게 "볼륨 작게"
     */
    @Test
    fun test_12_iconButtonsHaveDescriptions() {
        /** Given / When **/
        hostTvRemoteContent()

        /** Then **/
        val expected = mapOf(
            TvRemoteButton.POWER to "전원",
            TvRemoteButton.WAKE_UP to "켜기",
            TvRemoteButton.SLEEP to "끄기",
            TvRemoteButton.MENU to "메뉴",
            TvRemoteButton.BACK to "뒤로",
            TvRemoteButton.HOME to "홈",
            TvRemoteButton.MUTE to "음소거",
            TvRemoteButton.PLAY_PAUSE to "재생·일시정지",
            TvRemoteButton.VOLUME_UP to "볼륨 크게",
            TvRemoteButton.VOLUME_DOWN to "볼륨 작게",
        )
        expected.forEach { (button, description) ->
            assertTagExists(TvRemoteTestTags.BUTTON_PREFIX + button.broadcastName)
                .assertContentDescriptionEquals(description)
        }
    }

    /**
     * 버튼이 미박스 리모컨 순서(전원, 방향 패드, 메뉴·뒤로·홈, 볼륨)로 위에서 아래로 놓이고 음소거·재생이 볼륨 양옆에 놓이는지 검증
     *
     * Given:
     * - 연결 설정을 접은 상태
     * When:
     * - 콘텐츠 표시
     * Then:
     * - 전원 < 터치 패드 < 홈 < 볼륨 크게 < 볼륨 작게 순서의 위쪽 좌표
     * - 켜기·전원·끄기는 한 줄, 메뉴·뒤로·홈은 한 줄에 왼쪽부터 차례
     * - 음소거·재생은 볼륨 크게·작게 경계 높이에서 각각 메뉴·홈과 같은 열
     */
    @Test
    fun test_13_layoutFollowsMiBoxRemoteOrder() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false)

        /** When **/
        hostTvRemoteContent()

        /** Then **/
        val power = TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.POWER.broadcastName
        val home = TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.HOME.broadcastName
        val volumeUp = TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.VOLUME_UP.broadcastName
        val volumeDown = TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.VOLUME_DOWN.broadcastName
        val topOrder = listOf(power, TvRemoteTestTags.TOUCH_PAD, home, volumeUp, volumeDown).map { tagTop(it) }
        assertTrue("위쪽 좌표 $topOrder", topOrder.zipWithNext().all { (upper, lower) -> upper < lower })

        val powerRow = listOf(TvRemoteButton.WAKE_UP, TvRemoteButton.POWER, TvRemoteButton.SLEEP).map { tagCenter(it) }
        val navigationRow = listOf(TvRemoteButton.MENU, TvRemoteButton.BACK, TvRemoteButton.HOME).map { tagCenter(it) }
        listOf(powerRow, navigationRow).forEach { row ->
            // 크기가 다른 버튼을 세로 가운데 맞춤해 픽셀 반올림 차이만 허용
            assertTrue("가운데 좌표 $row", row.all { abs((it.y - row.first().y).value) < 1f })
            assertTrue("가운데 좌표 $row", row.zipWithNext().all { (left, right) -> left.x < right.x })
        }

        val volumeBoundary = composeRule.onNodeWithTag(volumeDown).getUnclippedBoundsInRoot().top
        listOf(TvRemoteButton.MENU to TvRemoteButton.MUTE, TvRemoteButton.HOME to TvRemoteButton.PLAY_PAUSE).forEach { (upper, lower) ->
            val upperCenter = tagCenter(upper)
            val lowerCenter = tagCenter(lower)
            assertTrue("$upper $upperCenter, $lower $lowerCenter", abs((upperCenter.x - lowerCenter.x).value) < 1f)
            assertTrue("$lower $lowerCenter, 볼륨 경계 $volumeBoundary", abs((lowerCenter.y - volumeBoundary).value) < 1f)
        }
    }

    /**
     * 연결 설정을 접으면 리모컨이 스크롤 없이 한 화면에 들어가고 터치 패드와 버튼이 이전 고정 크기보다 큰지 검증
     *
     * 이전 고정 크기는 터치 패드 최대 255dp(리모컨 최대 너비 340dp의 75%), 메뉴·뒤로·홈 버튼 56dp.
     *
     * Given:
     * - 연결 설정을 접은 상태
     * When:
     * - 콘텐츠 표시
     * Then:
     * - 볼륨 작게 버튼 아래쪽 좌표가 화면 높이 이하
     * - 터치 패드 지름 280dp 이상, 홈 버튼 지름 60dp 이상
     */
    @Test
    fun test_15_collapsedRemoteFitsScreenWithLargeKeys() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false)

        /** When **/
        hostTvRemoteContent()

        /** Then **/
        val rootHeight = composeRule.onRoot().getUnclippedBoundsInRoot().height
        val volumeDown = composeRule.onNodeWithTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.VOLUME_DOWN.broadcastName).getUnclippedBoundsInRoot()
        assertTrue("볼륨 작게 아래 ${volumeDown.bottom}, 화면 높이 $rootHeight", volumeDown.bottom <= rootHeight)
        val touchPadWidth = composeRule.onNodeWithTag(TvRemoteTestTags.TOUCH_PAD).getUnclippedBoundsInRoot().width
        assertTrue("터치 패드 지름 $touchPadWidth", touchPadWidth >= 280.dp)
        val homeWidth = composeRule.onNodeWithTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.HOME.broadcastName).getUnclippedBoundsInRoot().width
        assertTrue("홈 버튼 지름 $homeWidth", homeWidth >= 60.dp)
    }

    /**
     * 리모컨 버튼과 터치 패드가 누를 때와 뗄 때 진동을 요청하는지 검증
     *
     * Given:
     * - 진동 요청을 기록하는 View로 콘텐츠 호스팅
     * When:
     * - 홈 버튼 탭, 터치 패드 가운데 탭
     * Then:
     * - 진동 [VIRTUAL_KEY, VIRTUAL_KEY_RELEASE, VIRTUAL_KEY, VIRTUAL_KEY_RELEASE]
     * - pressed [HOME, OK]
     */
    @Test
    fun test_14_keysVibrateOnPressAndRelease() {
        /** Given **/
        hostTvRemoteContent(recordHaptics = true)

        /** When **/
        clickTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.HOME.broadcastName, scrollTo = true)
        composeRule.onNodeWithTag(TvRemoteTestTags.TOUCH_PAD).performScrollTo().performTouchInput { click() }
        composeRule.waitForIdle()

        /** Then **/
        val keyPress = listOf(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.VIRTUAL_KEY_RELEASE)
        assertEquals(keyPress + keyPress, hapticView.feedbacks)
        assertEquals(listOf(TvRemoteButton.HOME, TvRemoteButton.OK), pressed)
    }

    /**
     * 터치 패드를 끌어당긴 채 있으면 방향을 누르고 있다가 손을 뗄 때 떼는지 검증
     *
     * Given:
     * - 리모컨을 쓸 수 있는 상태
     * When:
     * - 가운데를 누르고 오른쪽으로 너비 1/4만큼 끈 뒤 1초 유지, 위로 다시 끌고 1초 유지
     * - 손을 뗌
     * Then:
     * - 떼기 전 held [RIGHT], released 비어 있음(처음 정한 방향 유지)
     * - 뗀 뒤 released [RIGHT], pressed 비어 있음
     */
    @Test
    fun test_16_touchPadDragHoldsDirectionUntilLift() {
        /** Given **/
        hostTvRemoteContent()
        val touchPad = composeRule.onNodeWithTag(TvRemoteTestTags.TOUCH_PAD).performScrollTo()

        /** When **/
        touchPad.performTouchInput {
            down(center)
            moveBy(Offset(width / 4f, 0f), delayMillis = 100)
            advanceEventTime(1_000)
            moveBy(Offset(0f, -height / 4f), delayMillis = 100)
            advanceEventTime(1_000)
        }
        composeRule.waitForIdle()
        val heldBeforeLift = held.toList()
        val releasedBeforeLift = released.toList()
        touchPad.performTouchInput { up() }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(TvRemoteButton.RIGHT), heldBeforeLift)
        assertEquals(emptyList<TvRemoteButton>(), releasedBeforeLift)
        assertEquals(listOf(TvRemoteButton.RIGHT), released)
        assertEquals(emptyList<TvRemoteButton>(), pressed)
    }

    /**
     * 리모컨 위 연결 상태 줄이 대상 기기 이름과 연결 상태를 전원 버튼 위에 표시하는지 검증
     *
     * Given:
     * - 연결 설정을 접은 상태, 대상 MIBOX4
     * When:
     * - connectionState를 CONNECTED, CONNECTING, REGISTERED로 차례로 바꾸고, 대상 기기를 지움
     * Then:
     * - 상태 줄 "MIBOX4 · 연결됨", "MIBOX4 · 연결 중", "MIBOX4 · 연결 안 됨"
     * - 대상 기기가 없으면 "연결 안 됨"
     * - 상태 줄 위쪽 좌표가 전원 버튼 위쪽 좌표보다 작음
     */
    @Test
    fun test_17_connectionStatusShowsTargetAndState() {
        /** Given **/
        val collapsed = READY_STATE.copy(settingsExpanded = false)
        contentUiState.value = collapsed
        hostTvRemoteContent()

        /** When **/
        val stateTexts = listOf(HidRemoteState.CONNECTED, HidRemoteState.CONNECTING, HidRemoteState.REGISTERED).map { state ->
            contentUiState.value = collapsed.copy(connectionState = state)
            composeRule.waitForIdle()
            connectionStatusText()
        }
        contentUiState.value = collapsed.copy(connectionState = HidRemoteState.REGISTERED, targetAddress = null, targetName = null)
        composeRule.waitForIdle()
        val noTargetText = connectionStatusText()

        /** Then **/
        assertEquals(listOf("MIBOX4 · 연결됨", "MIBOX4 · 연결 중", "MIBOX4 · 연결 안 됨"), stateTexts)
        assertEquals("연결 안 됨", noTargetText)
        val statusTop = tagTop(TvRemoteTestTags.CONNECTION_STATUS)
        val powerTop = tagTop(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.POWER.broadcastName)
        assertTrue("상태 줄 위 $statusTop, 전원 위 $powerTop", statusTop < powerTop)
    }

    /**
     * 연결할 수 있을 때만 연결 상태 줄을 눌러 연결을 요청하는지 검증
     *
     * Given:
     * - 연결 설정을 접은 상태, connectionState REGISTERED
     * When:
     * - 상태 줄 클릭, connectionState를 CONNECTING으로 바꾼 뒤 다시 클릭
     * Then:
     * - onConnect 한 번
     * - CONNECTING 상태의 상태 줄에 클릭 동작 없음
     */
    @Test
    fun test_18_connectionStatusConnectsOnlyWhenConnectable() {
        /** Given **/
        val collapsed = READY_STATE.copy(settingsExpanded = false)
        contentUiState.value = collapsed.copy(connectionState = HidRemoteState.REGISTERED)
        hostTvRemoteContent()

        /** When **/
        clickTag(TvRemoteTestTags.CONNECTION_STATUS)
        contentUiState.value = collapsed.copy(connectionState = HidRemoteState.CONNECTING)
        composeRule.waitForIdle()
        clickTag(TvRemoteTestTags.CONNECTION_STATUS)

        /** Then **/
        assertEquals(1, connectCount)
        assertTagMatches(TvRemoteTestTags.CONNECTION_STATUS, !hasClickAction())
    }

    /**
     * 연결 상태 버튼은 보이는 상자 안을 눌러야 연결을 요청하고 상자 옆 빈 자리는 반응하지 않는지 검증
     *
     * 상자 경계는 문구 경계에서 안쪽 요소를 더해 구함(왼쪽은 여백 12dp, 점 8dp, 점과 문구 사이 8dp, 오른쪽은 꺾쇠 18dp, 여백 6dp).
     *
     * Given:
     * - 연결 설정을 접은 상태, connectionState REGISTERED
     * When:
     * - 상자 왼쪽과 오른쪽 가장자리에서 10dp 바깥을 차례로 누름
     * - 상자 왼쪽과 오른쪽 가장자리에서 2dp 안쪽을 차례로 누름
     * Then:
     * - 바깥을 누른 뒤 onConnect 0번, 안쪽을 누른 뒤 2번
     */
    @Test
    fun test_19_connectionStatusTouchAreaMatchesVisibleBox() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false, connectionState = HidRemoteState.REGISTERED)
        hostTvRemoteContent()
        val text = composeRule.onNodeWithText("MIBOX4 · 연결 안 됨", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val boxLeft = text.left - 28.dp
        val boxRight = text.right + 24.dp
        val centerY = (text.top + text.bottom) / 2

        /** When **/
        clickRoot(boxLeft - 10.dp, centerY)
        clickRoot(boxRight + 10.dp, centerY)
        val outsideCount = connectCount
        clickRoot(boxLeft + 2.dp, centerY)
        clickRoot(boxRight - 2.dp, centerY)

        /** Then **/
        assertEquals(0, outsideCount)
        assertEquals(2, connectCount)
    }

    /**
     * 둥근 리모컨 버튼의 원 밖 모서리를 누르면 진동도 전송도 하지 않는지 검증
     *
     * Given:
     * - 연결 설정을 접은 상태, 진동 요청을 기록하는 View로 콘텐츠 호스팅
     * When:
     * - 홈 버튼 영역의 왼쪽 위 모서리(원 밖) 탭
     * Then:
     * - 진동과 pressed 비어 있음
     */
    @Test
    fun test_20_roundKeyCornerOutsideCircleIgnored() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false)
        hostTvRemoteContent(recordHaptics = true)

        /** When **/
        composeRule.onNodeWithTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.HOME.broadcastName)
            .performTouchInput { click(Offset(2f, 2f)) }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(emptyList<Int>(), hapticView.feedbacks)
        assertEquals(emptyList<TvRemoteButton>(), pressed)
    }

    /**
     * 둥근 리모컨 버튼의 가장자리를 눌러도 전송하는지 검증
     *
     * 누르는 동안 버튼이 작아지므로, 줄어든 뒤에 손을 떼어도 처음 보이던 가장자리 안이면 눌린 것으로 처리해야 함.
     *
     * Given:
     * - 연결 설정을 접은 상태, 진동 요청을 기록하는 View로 콘텐츠 호스팅
     * When:
     * - 홈 버튼 왼쪽 끝에서 1px 안쪽을 누르고, 줄어든 뒤 손을 뗌
     * Then:
     * - 진동 [VIRTUAL_KEY, VIRTUAL_KEY_RELEASE], pressed [HOME]
     */
    @Test
    fun test_21_roundKeyEdgePressSendsAfterShrink() {
        /** Given **/
        contentUiState.value = READY_STATE.copy(settingsExpanded = false)
        hostTvRemoteContent(recordHaptics = true)
        val homeBounds = composeRule.onNodeWithTag(TvRemoteTestTags.BUTTON_PREFIX + TvRemoteButton.HOME.broadcastName).fetchSemanticsNode().boundsInRoot
        val edge = Offset(homeBounds.left + 1f, homeBounds.center.y)

        /** When **/
        composeRule.onRoot().performTouchInput {
            down(edge)
            advanceEventTime(200)
        }
        composeRule.waitForIdle()
        composeRule.onRoot().performTouchInput { up() }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(listOf(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.VIRTUAL_KEY_RELEASE), hapticView.feedbacks)
        assertEquals(listOf(TvRemoteButton.HOME), pressed)
    }

    /** 루트 기준 ([x], [y]) 자리 탭 */
    private fun clickRoot(x: Dp, y: Dp) {
        composeRule.onRoot().performTouchInput { click(Offset(x.toPx(), y.toPx())) }
        composeRule.waitForIdle()
    }

    /** 리모컨 위 연결 상태 줄의 병합된 문구 */
    private fun connectionStatusText(): String = composeRule.onNodeWithTag(TvRemoteTestTags.CONNECTION_STATUS)
        .fetchSemanticsNode()
        .config[SemanticsProperties.Text]
        .joinToString { it.text }

    /** [button] 리모컨 버튼의 루트 기준 가운데 좌표 */
    private fun tagCenter(button: TvRemoteButton): DpOffset {
        val bounds = composeRule.onNodeWithTag(TvRemoteTestTags.BUTTON_PREFIX + button.broadcastName).getUnclippedBoundsInRoot()
        return DpOffset((bounds.left + bounds.right) / 2, (bounds.top + bounds.bottom) / 2)
    }
}
