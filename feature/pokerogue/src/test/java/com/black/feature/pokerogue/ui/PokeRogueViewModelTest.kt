package com.black.feature.pokerogue.ui

import android.content.pm.ActivityInfo
import android.webkit.WebView
import com.black.feature.pokerogue.data.PokeRepository
import com.black.feature.pokerogue.model.Damage
import com.black.feature.pokerogue.model.PokeType
import com.black.test.BaseTest
import com.black.test.collectDuring
import com.black.test.collectValues
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [PokeRogueViewModel]의 게임 시작, 시작 상태 초기화, 새로고침 확인, 회전, 타입 상성, 뒤로 가기 동작 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PokeRogueViewModelTest : BaseTest() {

    private val repository: PokeRepository = mockk(relaxed = true)

    /**
     * 게임 시작 시 시작 상태가 되고 게임 페이지 열기 이벤트가 전달되는지 검증
     *
     * Given: 게임을 시작하지 않은 ViewModel
     * When: play 호출
     * Then: isStarted가 true, 게임 주소의 EventLoadUrl 수신
     */
    @Test
    fun test_01_playStartsAndSendsLoadUrl() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)

        /** When **/
        viewModel.play()

        /** Then **/
        assertTrue(viewModel.uiState.value.isStarted)
        assertEquals(PokeRogueViewModel.EventLoadUrl("https://pokerogue.net/"), viewModel.events.first())
    }

    /**
     * 새 WebView에 맞춰 시작·로딩 상태를 되돌리는지 검증
     *
     * Given: 게임을 시작하고 페이지를 불러오는 중인 ViewModel(Activity 재생성 뒤 남은 ViewModel과 같은 상태)
     * When: resetGameState 호출
     * Then: isStarted, isLoading 모두 false
     */
    @Test
    fun test_02_resetGameStateClearsStartAndLoading() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)
        val webView: WebView = mockk(relaxed = true)
        viewModel.play()
        viewModel.onPageStarted(webView, "https://pokerogue.net/", null)
        assertTrue(viewModel.uiState.value.isLoading)

        /** When **/
        viewModel.resetGameState()

        /** Then **/
        assertFalse(viewModel.uiState.value.isStarted)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    /**
     * 새로고침 요청은 확인 다이얼로그만 띄우고, 확인해야 새로고침 이벤트가 한 번 전달되는지 검증
     *
     * Given: ViewModel
     * When: requestReload를 두 번 호출(빠른 연타)한 뒤 confirmReload 호출
     * Then:
     * - 요청 뒤 showReloadConfirm이 true이고 이벤트 없음
     * - 확인 뒤 showReloadConfirm이 false, EventReload 하나만 수신
     */
    @Test
    fun test_03_reloadShowsConfirmThenSendsReload() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)

        /** When **/
        val requestEvents = collectDuring(viewModel.events) {
            viewModel.requestReload()
            viewModel.requestReload()
        }
        val showsConfirm = viewModel.uiState.value.showReloadConfirm
        val confirmEvents = collectDuring(viewModel.events) { viewModel.confirmReload() }

        /** Then **/
        assertTrue(showsConfirm)
        assertEquals(emptyList<Any>(), requestEvents)
        assertFalse(viewModel.uiState.value.showReloadConfirm)
        assertEquals(listOf(PokeRogueViewModel.EventReload), confirmEvents)
    }

    /**
     * 새로고침 확인 다이얼로그를 취소하면 닫히고 새로고침하지 않는지 검증
     *
     * Given: 새로고침 확인 다이얼로그가 떠 있는 ViewModel
     * When: dismissReloadConfirm 호출
     * Then: showReloadConfirm이 false, 이벤트 없음
     */
    @Test
    fun test_04_dismissReloadConfirmDoesNotReload() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)
        viewModel.requestReload()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.dismissReloadConfirm() }

        /** Then **/
        assertFalse(viewModel.uiState.value.showReloadConfirm)
        assertEquals(emptyList<Any>(), events)
    }

    /**
     * 세로에서는 가로로, 가로에서는 세로로 방향 고정을 요청하고, 세로로 돌릴 때 숨긴 가로 버튼을 다시 보이게 하는지 검증
     *
     * Given: 가로 화면 버튼을 숨긴, 게임을 시작하지 않은 ViewModel
     * When: rotate(isPortrait = false) 뒤 rotate(isPortrait = true) 호출
     * Then:
     * - SCREEN_ORIENTATION_PORTRAIT, SCREEN_ORIENTATION_SENSOR_LANDSCAPE 순서로 EventRequestOrientation 수신
     * - isLandscapeButtonShowing이 true
     */
    @Test
    fun test_05_rotateRequestsOppositeOrientation() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)
        viewModel.hideLandscapeButton()

        /** When **/
        viewModel.rotate(isPortrait = false)
        viewModel.rotate(isPortrait = true)
        val events = viewModel.events.collectValues(count = 2)

        /** Then **/
        assertEquals(
            listOf(
                PokeRogueViewModel.EventRequestOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
                PokeRogueViewModel.EventRequestOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
            ),
            events,
        )
        assertTrue(viewModel.uiState.value.isLandscapeButtonShowing)
    }

    /**
     * 게임을 시작한 뒤에는 회전 요청을 무시하는지 검증
     *
     * Given: play로 게임을 시작한 ViewModel
     * When: rotate 호출
     * Then: EventLoadUrl 말고 다른 이벤트 없음
     */
    @Test
    fun test_06_rotateIgnoredAfterPlay() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)
        viewModel.play()

        /** When **/
        val events = collectDuring(viewModel.events) { viewModel.rotate(isPortrait = true) }

        /** Then **/
        assertEquals(listOf(PokeRogueViewModel.EventLoadUrl("https://pokerogue.net/")), events)
    }

    /**
     * 타입은 최대 2개까지 고르고, 고른 타입을 다시 누르면 빠지는지 검증
     *
     * Given: ViewModel
     * When:
     * - 불꽃, 물, 풀 순서로 toggleType
     * - 불꽃 다시 toggleType
     * Then:
     * - 세 번째(풀)는 무시돼 [불꽃, 물]
     * - 불꽃이 빠져 [물]
     */
    @Test
    fun test_07_toggleTypeSelectsUpToTwo() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)

        /** When **/
        viewModel.toggleType(PokeType.Fire)
        viewModel.toggleType(PokeType.Water)
        viewModel.toggleType(PokeType.Grass)
        val selectedAfterThree = viewModel.uiState.value.selectedTypes
        viewModel.toggleType(PokeType.Fire)

        /** Then **/
        assertEquals(listOf(PokeType.Fire, PokeType.Water), selectedAfterThree)
        assertEquals(listOf(PokeType.Water), viewModel.uiState.value.selectedTypes)
    }

    /**
     * 고른 타입이 바뀌면 상성 목록을 배율별로 묶어 배율 높은 순으로 다시 계산하는지 검증
     *
     * Given: 불꽃 방어·공격 상성을 돌려주는 저장소
     * When: 불꽃 toggleType 뒤 대기열 실행, 다시 불꽃 toggleType 뒤 대기열 실행
     * Then:
     * - 선택 뒤 공격 목록은 x2(물, 땅), x0.5(불꽃) 순, 방어 목록은 불꽃의 x2(풀), x0.5(물) 순
     * - 해제 뒤 두 목록 모두 비어 있음
     */
    @Test
    fun test_08_matchUpListsFollowSelectedTypes() = runTest {
        /** Given **/
        coEvery { repository.getAttackMatchUp(listOf(PokeType.Fire)) } returns mapOf(
            PokeType.Fire to Damage.X05,
            PokeType.Water to Damage.X2,
            PokeType.Ground to Damage.X2,
        )
        coEvery { repository.getAttackMatchUp(emptyList()) } returns emptyMap()
        coEvery { repository.getDefenceMatchUp(PokeType.Fire) } returns mapOf(
            PokeType.Water to Damage.X05,
            PokeType.Grass to Damage.X2,
        )
        val viewModel = PokeRogueViewModel(repository)

        /** When **/
        viewModel.toggleType(PokeType.Fire)
        advanceUntilIdle()
        val selectedState = viewModel.uiState.value
        viewModel.toggleType(PokeType.Fire)
        advanceUntilIdle()
        val deselectedState = viewModel.uiState.value

        /** Then **/
        assertEquals(
            listOf(
                DamageUiState(Damage.X2, listOf(PokeType.Water, PokeType.Ground)),
                DamageUiState(Damage.X05, listOf(PokeType.Fire)),
            ),
            selectedState.attackDamageList,
        )
        assertEquals(
            listOf(
                DamageListUiState(
                    PokeType.Fire,
                    listOf(
                        DamageUiState(Damage.X2, listOf(PokeType.Grass)),
                        DamageUiState(Damage.X05, listOf(PokeType.Water)),
                    ),
                ),
            ),
            selectedState.defenceDamageList,
        )
        assertEquals(emptyList<DamageUiState>(), deselectedState.attackDamageList)
        assertEquals(emptyList<DamageListUiState>(), deselectedState.defenceDamageList)
    }

    /**
     * 뒤로 가기를 상성표 닫기, 숨긴 가로 버튼 표시 순으로 화면 안에서 처리하고, 처리할 것이 없으면 false인지 검증
     *
     * Given: 상성표를 열고 가로 버튼을 숨긴 ViewModel
     * When: handleBack 세 번 호출
     * Then:
     * - 첫 번째는 true, 상성표 닫힘
     * - 두 번째는 true, 가로 버튼 표시
     * - 세 번째는 false
     */
    @Test
    fun test_09_handleBackClosesMatchUpThenShowsButtons() = runTest {
        /** Given **/
        val viewModel = PokeRogueViewModel(repository)
        viewModel.toggleMatchUp()
        viewModel.hideLandscapeButton()

        /** When **/
        val first = viewModel.handleBack()
        val matchUpOpenAfterFirst = viewModel.uiState.value.isMatchUpOpen
        val second = viewModel.handleBack()
        val buttonShowingAfterSecond = viewModel.uiState.value.isLandscapeButtonShowing
        val third = viewModel.handleBack()

        /** Then **/
        assertTrue(first)
        assertFalse(matchUpOpenAfterFirst)
        assertTrue(second)
        assertTrue(buttonShowingAfterSecond)
        assertFalse(third)
    }
}
