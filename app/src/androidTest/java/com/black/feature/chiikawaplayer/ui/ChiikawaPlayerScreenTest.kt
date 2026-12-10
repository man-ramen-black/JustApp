package com.black.feature.chiikawaplayer.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isNotEnabled
import com.black.app.testutil.BaseUiTest
import com.black.core.ui.component.ToolTopBarTestTags
import com.black.core.ui.theme.BlackTheme
import com.black.feature.chiikawaplayer.R
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/**
 * [ChiikawaPlayerScreen]이 설명·설정·권한 상태를 표시하는지 검증하는 Compose UI 테스트
 *
 * 권한 상태·설정 불러오기 전후는 기기 상태에 따라 한 분기만 실행되지 않도록 [ChiikawaPlayerContent]에
 * 테스트가 고른 상태를 주입해 검증하고, 입력·스위치·행 클릭은 콜백 호출로 검증.
 * 실제 저장 동작은 ViewModel 유닛 테스트로 검증
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ChiikawaPlayerScreenTest : BaseUiTest() {

    /** 저장된 설정을 불러온 뒤의 화면 상태, 입력이 활성인 기본값 */
    private val loadedUiState = ChiikawaPlayerUiState(settingsLoaded = true)

    /** [hostChiikawaPlayerContent]로 호스팅한 콘텐츠에 주입하는 화면 상태 */
    private val contentUiState = mutableStateOf(loadedUiState)

    /** ChiikawaPlayerScreen을 HiltTestActivity에 setContent로 호스팅 */
    private fun hostChiikawaPlayerScreen(onNavigateUp: () -> Unit = {}) {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    ChiikawaPlayerScreen(onNavigateUp = onNavigateUp)
                }
            }
        }
    }

    /** [contentUiState]를 주입한 ChiikawaPlayerContent를 HiltTestActivity에 setContent로 호스팅 */
    private fun hostChiikawaPlayerContent(
        onEnabledChange: (Boolean) -> Unit = {},
        onEndingSecondsChange: (String) -> Unit = {},
        onClickNotificationListener: () -> Unit = {},
    ) {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    ChiikawaPlayerContent(
                        uiState = contentUiState.value,
                        onNavigateUp = {},
                        onEnabledChange = onEnabledChange,
                        onEndingSecondsChange = onEndingSecondsChange,
                        onClickNotificationListener = onClickNotificationListener,
                    )
                }
            }
        }
    }

    /**
     * 제목·설명·스위치·입력 칸·권한 행이 표시되는지 검증
     *
     * Given:
     * - HiltTestActivity에 ChiikawaPlayerScreen 호스팅
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 제목 "치이카와 자동재생", 설명 문구 표시
     * - 자동 건너뛰기 스위치, 엔딩 노래 길이 입력 칸, 알림 접근 행 표시
     */
    @Test
    fun test_01_displaysTitleDescriptionAndSections() {
        /** Given **/
        hostChiikawaPlayerScreen()

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTagText(ChiikawaPlayerTestTags.TITLE, context.getString(R.string.fragment_name_chiikawa_player))
        assertTagDisplayed(ChiikawaPlayerTestTags.DESCRIPTION, scrollTo = true)
        assertTagDisplayed(ChiikawaPlayerTestTags.ENABLED_SWITCH, scrollTo = true)
        assertTagDisplayed(ChiikawaPlayerTestTags.ENDING_SECONDS_INPUT, scrollTo = true)
        assertTagDisplayed(ChiikawaPlayerTestTags.NOTIFICATION_LISTENER_STATUS, scrollTo = true)
    }

    /**
     * 알림 접근이 없으면 행이 허용 필요로 표시되고 누르면 설정 이동을 요청하는지 검증
     *
     * Given:
     * - 알림 접근 미허용 상태로 ChiikawaPlayerContent 호스팅
     * When:
     * - 알림 접근 행 클릭
     * Then:
     * - 행에 "알림 접근"과 "허용 필요" 표시
     * - onClickNotificationListener 1회 호출
     */
    @Test
    fun test_02_notificationListenerRequiredRowClickRequestsSettings() {
        /** Given **/
        var clickCount = 0
        contentUiState.value = loadedUiState.copy(notificationListenerEnabled = false)
        hostChiikawaPlayerContent(onClickNotificationListener = { clickCount++ })

        /** When **/
        clickTag(ChiikawaPlayerTestTags.NOTIFICATION_LISTENER_STATUS, scrollTo = true)

        /** Then **/
        assertTagTextContains(
            ChiikawaPlayerTestTags.NOTIFICATION_LISTENER_STATUS,
            "알림 접근",
            context.getString(R.string.permission_status_required),
            scrollTo = true,
        )
        assertEquals(1, clickCount)
    }

    /**
     * 알림 접근이 있으면 행이 허용으로 표시되고 누를 수 없는지 검증
     *
     * Given:
     * - 알림 접근 허용 상태로 ChiikawaPlayerContent 호스팅
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 행에 "허용됨" 표시, 클릭 동작 없음
     */
    @Test
    fun test_03_notificationListenerAllowedRowIsNotClickable() {
        /** Given **/
        contentUiState.value = loadedUiState.copy(notificationListenerEnabled = true)
        hostChiikawaPlayerContent()

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTagTextContains(
            ChiikawaPlayerTestTags.NOTIFICATION_LISTENER_STATUS,
            context.getString(R.string.permission_status_allowed),
            scrollTo = true,
        )
        assertTagMatches(ChiikawaPlayerTestTags.NOTIFICATION_LISTENER_STATUS, !hasClickAction())
    }

    /**
     * 엔딩 노래 길이 오류 상태에서만 오류 문구가, 아니면 보조 문구가 표시되는지 검증
     *
     * Given:
     * - 오류 없는 상태로 ChiikawaPlayerContent 호스팅, 보조 문구 표시
     * When:
     * - 상태를 endingSecondsInput "121", endingSecondsError true로 변경
     * Then:
     * - 오류 문구 "0부터 120 사이의 숫자를 입력해주세요." 표시, 보조 문구 없음
     */
    @Test
    fun test_04_endingSecondsErrorShowsMessage() {
        /** Given **/
        val errorMessage = context.getString(R.string.chiikawa_player_ending_seconds_error)
        val supportingMessage = context.getString(R.string.chiikawa_player_ending_seconds_supporting)
        contentUiState.value = loadedUiState
        hostChiikawaPlayerContent()
        assertTextNotExists(errorMessage)
        assertTextDisplayed(supportingMessage, scrollTo = true)

        /** When **/
        composeRule.runOnIdle {
            contentUiState.value = contentUiState.value.copy(endingSecondsInput = "121", endingSecondsError = true)
        }

        /** Then **/
        assertTextDisplayed(errorMessage, scrollTo = true)
        assertTextNotExists(supportingMessage)
    }

    /**
     * 켜진 스위치를 누르면 끄기를, 입력 칸에 입력하면 입력값을 콜백으로 전달하는지 검증
     *
     * Given:
     * - enabled true 상태로 ChiikawaPlayerContent 호스팅, 입력 콜백은 받은 값을 주입 상태에 반영
     * When:
     * - 스위치 클릭, 입력 칸을 "45"로 교체
     * Then:
     * - onEnabledChange(false) 1회, onEndingSecondsChange("45") 1회
     */
    @Test
    fun test_05_switchAndInputInvokeCallbacks() {
        /** Given **/
        val enabledChanges = mutableListOf<Boolean>()
        val endingSecondsInputs = mutableListOf<String>()
        contentUiState.value = loadedUiState.copy(enabled = true)
        // 값을 상태에 반영하지 않으면 포커스 이동 때 이전 값으로 콜백이 다시 불려 ViewModel처럼 반영
        hostChiikawaPlayerContent(
            onEnabledChange = { enabledChanges.add(it) },
            onEndingSecondsChange = { input ->
                endingSecondsInputs.add(input)
                contentUiState.value = contentUiState.value.copy(endingSecondsInput = input)
            },
        )

        /** When **/
        clickTag(ChiikawaPlayerTestTags.ENABLED_SWITCH, scrollTo = true)
        replaceTagText(ChiikawaPlayerTestTags.ENDING_SECONDS_INPUT, "45")

        /** Then **/
        assertEquals(listOf(false), enabledChanges)
        assertEquals(listOf("45"), endingSecondsInputs)
    }

    /**
     * 설정을 불러오기 전에는 스위치와 입력 칸이 비활성인지 검증
     *
     * Given:
     * - settingsLoaded false 상태로 ChiikawaPlayerContent 호스팅
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 스위치와 입력 칸 비활성
     */
    @Test
    fun test_06_settingsNotLoadedDisablesInputs() {
        /** Given **/
        contentUiState.value = ChiikawaPlayerUiState(settingsLoaded = false)
        hostChiikawaPlayerContent()

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTagMatches(ChiikawaPlayerTestTags.ENABLED_SWITCH, isNotEnabled())
        assertTagMatches(ChiikawaPlayerTestTags.ENDING_SECONDS_INPUT, isNotEnabled())
    }

    /**
     * 상단 바 뒤로 가기 버튼을 누르면 onNavigateUp이 호출되는지 검증
     *
     * Given:
     * - ChiikawaPlayerScreen 호스팅
     * When:
     * - 뒤로 가기 버튼 클릭
     * Then:
     * - onNavigateUp 1회 호출
     */
    @Test
    fun test_07_clickNavigateUpCallsCallback() {
        /** Given **/
        var navigateUpCount = 0
        hostChiikawaPlayerScreen(onNavigateUp = { navigateUpCount++ })

        /** When **/
        clickTag(ToolTopBarTestTags.NAVIGATE_UP_BUTTON)

        /** Then **/
        assertEquals(1, navigateUpCount)
    }
}
