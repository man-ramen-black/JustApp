package com.black.feature.pokerogue.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import com.black.app.testutil.BaseUiTest
import com.black.app.testutil.HiltTestActivity
import com.black.core.ui.theme.BlackTheme
import com.black.feature.pokerogue.model.Damage
import com.black.feature.pokerogue.model.PokeType
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import com.black.core.R as CoreR

/**
 * [PokeRogueScreen]의 화면 방향·창 설정 복원, 뒤로 가기 처리, 상성표, 새로고침 확인, 버튼 숨기기, 회전, 게임 시작 검증
 *
 * 컴포지션에서 빼는 방식으로 화면 이탈을 재현.
 * HiltTestActivity는 MainActivity처럼 회전 시 재생성되지 않도록 개발 앱(debug) 매니페스트에서 configChanges를 처리
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PokeRogueScreenTest : BaseUiTest() {

    /** PokeRogueScreen을 컴포지션에 둘지 여부 */
    private val isPokeRogueShowing = mutableStateOf(true)

    /** [hostPokeRogueInNavHost]로 호스팅한 NavHost의 NavController */
    private lateinit var navController: NavHostController

    /**
     * PokeRogueScreen 진입 시 가로 고정되고, 이탈하면 방향 고정이 해제되는지 검증
     *
     * Given:
     * - PokeRogueScreen 호스팅(가로 고정 요청)
     * When:
     * - PokeRogueScreen을 컴포지션에서 제거(뒤로가기 이탈과 같은 폐기 경로)
     * Then:
     * - 진입 상태의 요청 방향이 LANDSCAPE
     * - 이탈 후 요청 방향이 USER로 복구
     */
    @Test
    fun test_01_leavingPokeRogueRestoresOrientation() {
        /** Given **/
        hostPokeRogueScreen()
        assertEquals(
            "PokeRogueScreen 진입 후 가로 고정이 요청되지 않았습니다",
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            currentActivity().requestedOrientation,
        )

        /** When **/
        composeRule.runOnIdle { isPokeRogueShowing.value = false }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(
            "PokeRogueScreen 이탈 후 가로 고정이 해제되지 않았습니다",
            ActivityInfo.SCREEN_ORIENTATION_USER,
            currentActivity().requestedOrientation,
        )
    }

    /**
     * 백그라운드에 갔다 돌아온 뒤에도 뒤로가기를 PokeRogueScreen이 NavHost보다 먼저 처리하는지 검증
     *
     * Given:
     * - NavHost 안의 PokeRogue 화면으로 이동
     * - Activity를 CREATED로 내렸다가 RESUMED로 복귀(홈 이동 후 복귀), 상성표 창 열림
     * When:
     * - 뒤로가기
     * Then:
     * - 상성표 창 닫힘
     * - PokeRogue 화면 유지
     */
    @Test
    fun test_02_backPressAfterRestartIsHandledByPokeRogue() {
        /** Given **/
        val scenario = launchHost()
        navigateToPokeRogue(scenario)
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        openMatchUp()

        /** When **/
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        /** Then **/
        assertTagNotExists(PokeRogueTestTags.MATCH_UP_CONTAINER)
        assertEquals("뒤로가기 한 번에 PokeRogue 화면을 벗어났습니다", ROUTE_POKE_ROGUE, navController.currentDestination?.route)
    }

    /**
     * Activity가 다시 만들어진 뒤에도 뒤로가기를 PokeRogueScreen이 먼저 처리하고 가로 고정을 다시 요청하지 않는지 검증
     *
     * MainActivity는 회전을 configChanges로 직접 처리하므로 언어·글꼴 크기 변경처럼 처리하지 않는 설정 변경으로 Activity가 다시 만들어지는 상황 재현.
     *
     * Given:
     * - NavHost 안의 PokeRogue 화면으로 이동, 요청 방향을 PORTRAIT로 바꿈(사용자가 세로로 돌린 상태)
     * - Activity 재생성 후 같은 NavHost 다시 호스팅, 상성표 창 열림
     * When:
     * - 뒤로가기
     * Then:
     * - 재생성 후에도 요청 방향이 PORTRAIT로 유지
     * - 상성표 창 닫힘
     * - PokeRogue 화면 유지
     */
    @Test
    fun test_03_backPressAfterRecreationIsHandledByPokeRogue() {
        /** Given **/
        val scenario = launchHost()
        navigateToPokeRogue(scenario)
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        scenario.recreate()
        // 재생성된 Activity에 콘텐츠를 다시 설정해 저장된 NavHost 백스택과 화면 상태를 이어받음
        scenario.onActivity { hostPokeRogueInNavHost(it) }
        composeRule.waitForIdle()
        assertEquals("재생성 후 PokeRogue 화면이 복원되지 않았습니다", ROUTE_POKE_ROGUE, navController.currentDestination?.route)
        val orientationAfterRecreation = currentActivity().requestedOrientation
        // 상성표 창은 가로 화면에만 있어 가로로 돌린 뒤 열기
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
        openMatchUp()

        /** When **/
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        /** Then **/
        assertEquals(
            "재생성 후 가로 고정을 다시 요청했습니다",
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            orientationAfterRecreation,
        )
        assertTagNotExists(PokeRogueTestTags.MATCH_UP_CONTAINER)
        assertEquals("뒤로가기 한 번에 PokeRogue 화면을 벗어났습니다", ROUTE_POKE_ROGUE, navController.currentDestination?.route)
    }

    /**
     * 타입을 고르면 상성 목록이 갱신되고, 최대 2개까지만 고르며, 고른 타입을 누르면 빠지는지 검증
     *
     * Given:
     * - PokeRogueScreen 호스팅, 상성표 창 열림
     * When:
     * - 불꽃 고르기
     * - 물, 풀 고르기
     * - 가운데 고른 불꽃 누르기
     * Then:
     * - 불꽃을 고르면 고른 타입에 불꽃, 공격 x2 줄, 불꽃 공격의 x2 줄 표시
     * - 세 번째 풀은 고르지 않음
     * - 불꽃이 빠지고 불꽃 공격 줄 사라짐
     */
    @Test
    fun test_04_selectingTypesUpdatesMatchUp() {
        /** Given **/
        hostPokeRogueScreen()
        openMatchUp()

        /** When **/
        clickTag(PokeRogueTestTags.typeSelectItem(PokeType.Fire))
        waitUntilTagExists(PokeRogueTestTags.attackDamageRow(Damage.X2))
        waitUntilTagExists(PokeRogueTestTags.defenceDamageRow(PokeType.Fire, Damage.X2))

        /** Then **/
        assertTagDisplayed(PokeRogueTestTags.selectedTypeItem(PokeType.Fire))

        /** When **/
        clickTag(PokeRogueTestTags.typeSelectItem(PokeType.Water))
        clickTag(PokeRogueTestTags.typeSelectItem(PokeType.Grass))

        /** Then **/
        assertTagDisplayed(PokeRogueTestTags.selectedTypeItem(PokeType.Water))
        assertTagNotExists(PokeRogueTestTags.selectedTypeItem(PokeType.Grass))

        /** When **/
        clickTag(PokeRogueTestTags.selectedTypeItem(PokeType.Fire))
        waitUntilTagNotExists(PokeRogueTestTags.defenceDamageRow(PokeType.Fire, Damage.X2))

        /** Then **/
        assertTagNotExists(PokeRogueTestTags.selectedTypeItem(PokeType.Fire))
        assertTagExists(PokeRogueTestTags.defenceDamageRow(PokeType.Water, Damage.X2))
    }

    /**
     * 새로고침 버튼은 확인 다이얼로그를 띄우고, 취소·확인 모두 다이얼로그를 닫는지 검증
     *
     * Given:
     * - PokeRogueScreen 호스팅
     * When:
     * - reload_button 클릭 뒤 취소
     * - reload_button 클릭 뒤 확인
     * Then:
     * - 클릭하면 reload_confirm_dialog 표시
     * - 취소·확인 뒤 다이얼로그 사라짐
     */
    @Test
    fun test_05_reloadShowsConfirmDialog() {
        /** Given **/
        hostPokeRogueScreen()

        /** When **/
        clickTag(PokeRogueTestTags.RELOAD_BUTTON)

        /** Then **/
        assertTagDisplayed(PokeRogueTestTags.RELOAD_CONFIRM_DIALOG)

        /** When **/
        clickText(context.getString(CoreR.string.cancel))

        /** Then **/
        assertTagNotExists(PokeRogueTestTags.RELOAD_CONFIRM_DIALOG)

        /** When **/
        clickTag(PokeRogueTestTags.RELOAD_BUTTON)
        clickTag(PokeRogueTestTags.RELOAD_CONFIRM_BUTTON)

        /** Then **/
        assertTagNotExists(PokeRogueTestTags.RELOAD_CONFIRM_DIALOG)
    }

    /**
     * 가로 화면 숨기기 버튼이 버튼을 모두 숨기고, 뒤로가기가 화면을 벗어나지 않고 버튼을 다시 보이는지 검증
     *
     * Given:
     * - PokeRogueScreen 호스팅(가로)
     * When:
     * - hide_button 클릭
     * - 뒤로가기
     * Then:
     * - 숨기기 뒤 상성표·회전·새로고침·숨기기 버튼 사라짐
     * - 뒤로가기 뒤 버튼 다시 표시, 화면 유지
     */
    @Test
    fun test_06_hideButtonHidesControlsUntilBack() {
        /** Given **/
        hostPokeRogueScreen()

        /** When **/
        clickTag(PokeRogueTestTags.HIDE_BUTTON)

        /** Then **/
        assertTagNotExists(PokeRogueTestTags.MATCH_UP_BUTTON)
        assertTagNotExists(PokeRogueTestTags.ROTATE_BUTTON)
        assertTagNotExists(PokeRogueTestTags.RELOAD_BUTTON)
        assertTagNotExists(PokeRogueTestTags.HIDE_BUTTON)

        /** When **/
        pressBack()

        /** Then **/
        assertTagDisplayed(PokeRogueTestTags.MATCH_UP_BUTTON)
        assertTagDisplayed(PokeRogueTestTags.HIDE_BUTTON)
        assertTrue("뒤로가기 한 번에 PokeRogue 화면을 벗어났습니다", isPokeRogueShowing.value)
        assertTagExists(PokeRogueTestTags.WEB_VIEW_CONTAINER)
    }

    /**
     * 회전 버튼으로 세로·가로를 오가도 고른 타입이 유지되고 방향별 배치로 바뀌는지 검증
     *
     * Given:
     * - PokeRogueScreen 호스팅(가로), 상성표 창에서 불꽃 고름
     * When:
     * - rotate_button 클릭(세로로)
     * - rotate_button 클릭(가로로)
     * Then:
     * - 세로에서는 상성표 버튼·숨기기 버튼이 없고 위쪽 상성표에 불꽃 표시
     * - 다시 가로에서는 상성표 버튼 표시, 상성표 창을 열면 불꽃 유지
     */
    @Test
    fun test_07_rotateKeepsSelectedTypes() {
        /** Given **/
        hostPokeRogueScreen()
        openMatchUp()
        clickTag(PokeRogueTestTags.typeSelectItem(PokeType.Fire))

        /** When **/
        clickTag(PokeRogueTestTags.ROTATE_BUTTON)
        waitForOrientation(Configuration.ORIENTATION_PORTRAIT)

        /** Then **/
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, currentActivity().requestedOrientation)
        assertTagNotExists(PokeRogueTestTags.MATCH_UP_BUTTON)
        assertTagNotExists(PokeRogueTestTags.HIDE_BUTTON)
        assertTagDisplayed(PokeRogueTestTags.MATCH_UP)
        assertTagDisplayed(PokeRogueTestTags.selectedTypeItem(PokeType.Fire))

        /** When **/
        clickTag(PokeRogueTestTags.ROTATE_BUTTON)
        waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)

        /** Then **/
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, currentActivity().requestedOrientation)
        assertTagDisplayed(PokeRogueTestTags.MATCH_UP_CONTAINER)
        assertTagDisplayed(PokeRogueTestTags.selectedTypeItem(PokeType.Fire))
    }

    /**
     * 게임을 시작하면 시작 버튼과 회전 버튼이 사라지는지 검증
     *
     * Given:
     * - PokeRogueScreen 호스팅
     * When:
     * - play_button 클릭
     * Then:
     * - play_button, rotate_button 사라짐
     * - 새로고침 버튼은 유지
     */
    @Test
    fun test_08_playHidesPlayAndRotateButtons() {
        /** Given **/
        hostPokeRogueScreen()

        /** When **/
        clickTag(PokeRogueTestTags.PLAY_BUTTON)

        /** Then **/
        assertTagNotExists(PokeRogueTestTags.PLAY_BUTTON)
        assertTagNotExists(PokeRogueTestTags.ROTATE_BUTTON)
        assertTagDisplayed(PokeRogueTestTags.RELOAD_BUTTON)
    }

    /** PokeRogueScreen을 HiltTestActivity에 setContent로 호스팅하고 가로 배치가 될 때까지 대기 */
    private fun hostPokeRogueScreen() {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    if (isPokeRogueShowing.value) {
                        PokeRogueScreen(
                            onNavigateUp = { isPokeRogueShowing.value = false },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
    }

    /** 앱의 AppNavHost와 같이 NavHost 안에 PokeRogueScreen을 호스팅 */
    private fun hostPokeRogueInNavHost(activity: HiltTestActivity) {
        activity.setContent {
            BlackTheme {
                val controller = rememberNavController().also { navController = it }
                NavHost(controller, startDestination = ROUTE_START) {
                    composable(ROUTE_START) {}
                    composable(ROUTE_POKE_ROGUE) {
                        PokeRogueScreen(
                            onNavigateUp = { controller.navigateUp() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    /** NavHost를 호스팅하고 시작 화면에서 PokeRogue 화면으로 이동해 가로 배치가 될 때까지 대기 */
    private fun navigateToPokeRogue(scenario: ActivityScenario<HiltTestActivity>) {
        scenario.onActivity { hostPokeRogueInNavHost(it) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { navController.navigate(ROUTE_POKE_ROGUE) }
        waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
    }

    /** 가로 화면의 상성표 버튼으로 상성표 창 열기 */
    private fun openMatchUp() {
        clickTag(PokeRogueTestTags.MATCH_UP_BUTTON)
        assertTagDisplayed(PokeRogueTestTags.MATCH_UP_CONTAINER)
    }

    /** 현재 Activity로 뒤로가기 전달 */
    private fun pressBack() {
        val activity = currentActivity() as ComponentActivity
        composeRule.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    /** 화면 방향이 [orientation]으로 바뀌어 그 배치가 그려질 때까지 대기 */
    private fun waitForOrientation(orientation: Int) {
        val changed = runBlocking {
            waitUntil { currentActivity().resources.configuration.orientation == orientation }
        }
        assertTrue("화면 방향이 $orientation(으)로 바뀌지 않았습니다", changed)
        composeRule.waitForIdle()
    }

    companion object {
        private const val ROUTE_START = "start"
        private const val ROUTE_POKE_ROGUE = "pokeRogue"
    }
}
