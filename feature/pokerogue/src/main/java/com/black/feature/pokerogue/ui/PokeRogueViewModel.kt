package com.black.feature.pokerogue.ui

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebView
import com.black.core.util.Log
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.core.webkit.BKWebViewClient
import com.black.feature.pokerogue.data.PokeRepository
import com.black.feature.pokerogue.model.Damage
import com.black.feature.pokerogue.model.PokeType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * [PokeRogueScreen]의 상태·이벤트 관리 ViewModel
 *
 * WebView는 화면이 보관하고, 페이지 로딩 콜백([BKWebViewClient.Callback])으로 이 ViewModel을 등록·해제하는 것도 화면 담당
 */
@HiltViewModel
class PokeRogueViewModel @Inject constructor(
    private val repo: PokeRepository
): EventViewModel(), BKWebViewClient.Callback {

    /** PokeRogue 화면 일회성 이벤트 */
    sealed class PokeRogueEvent : ViewModelEvent

    /** WebView 새로고침 */
    data object EventReload : PokeRogueEvent()
    /** 화면 방향을 [orientation](ActivityInfo.SCREEN_ORIENTATION_*)으로 고정 */
    data class EventRequestOrientation(val orientation: Int) : PokeRogueEvent()
    /** WebView에서 [url] 페이지 열기 */
    data class EventLoadUrl(val url: String) : PokeRogueEvent()

    private val state = MutableStateFlow(PokeRogueUiState())
    val uiState: StateFlow<PokeRogueUiState> = state.asStateFlow()

    init {
        // 고른 타입이 바뀌면 상성 목록을 다시 계산(빠르게 바꾸면 이전 계산은 취소해 늦게 끝난 옛 결과가 덮어쓰지 않음)
        launch {
            state.map { it.selectedTypes }
                .distinctUntilChanged()
                .collectLatest { types ->
                    val attackDamageList = groupByDamage(repo.getAttackMatchUp(types))
                    val defenceDamageList = types.map { type ->
                        DamageListUiState(type, groupByDamage(repo.getDefenceMatchUp(type)))
                    }
                    state.update {
                        it.copy(attackDamageList = attackDamageList, defenceDamageList = defenceDamageList)
                    }
                }
        }
    }

    /**
     * 페이지를 열지 않은 새 WebView에 맞춰 게임 시작 전 상태로 되돌림
     *
     * WebView는 화면 컴포지션과 함께 파기되므로, 지정하지 않은 설정 변경으로 Activity가 다시 만들어져 ViewModel만 남으면 이전 게임의 시작·로딩 상태가 남아 있음
     */
    fun resetGameState() {
        state.update { it.copy(isStarted = false, isLoading = false) }
    }

    fun play() {
        sendEvent(EventLoadUrl(GAME_URL))
        state.update { it.copy(isStarted = true) }
    }

    /** 새로고침 확인 다이얼로그 표시(이미 떠 있으면 상태가 같아 겹쳐 뜨지 않음) */
    fun requestReload() {
        state.update { it.copy(showReloadConfirm = true) }
    }

    /** 새로고침 확인 다이얼로그를 닫고 WebView 새로고침 */
    fun confirmReload() {
        state.update { it.copy(showReloadConfirm = false) }
        sendEvent(EventReload)
    }

    fun dismissReloadConfirm() {
        state.update { it.copy(showReloadConfirm = false) }
    }

    /**
     * 게임을 시작하기 전(페이지를 열기 전)에만 화면 방향 전환
     *
     * 세로로 돌리면 가로 화면 버튼 숨김 상태도 풀어, 다시 가로로 돌렸을 때 버튼이 보이고 뒤로 가기가 숨김 해제에 쓰이지 않게 함
     *
     * @param isPortrait 지금 화면이 세로인지
     */
    fun rotate(isPortrait: Boolean) {
        if (state.value.isStarted) {
            return
        }

        val orientation = if (isPortrait) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            state.update { it.copy(isLandscapeButtonShowing = true) }
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        sendEvent(EventRequestOrientation(orientation))
    }

    fun toggleMatchUp() {
        state.update { it.copy(isMatchUpOpen = !it.isMatchUpOpen) }
    }

    fun hideLandscapeButton() {
        state.update { it.copy(isLandscapeButtonShowing = false) }
    }

    /** 고른 타입이면 빼고, 아니면 최대 2개까지 추가 */
    fun toggleType(type: PokeType) {
        Log.d(type)
        state.update {
            val selectedTypes = it.selectedTypes
            when {
                type in selectedTypes -> it.copy(selectedTypes = selectedTypes - type)
                selectedTypes.size < MAX_SELECTED_TYPE_COUNT -> it.copy(selectedTypes = selectedTypes + type)
                else -> it
            }
        }
    }

    /** 뒤로 가기를 화면 안에서 처리했으면 true(상성표 닫기, 숨긴 가로 버튼 다시 표시) */
    fun handleBack(): Boolean {
        val current = state.value
        return if (current.isMatchUpOpen) {
            state.update { it.copy(isMatchUpOpen = false) }
            true

        } else if (!current.isLandscapeButtonShowing) {
            state.update { it.copy(isLandscapeButtonShowing = true) }
            true

        } else {
            false
        }
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        state.update { it.copy(isLoading = true) }
    }

    override fun onPageLoading(view: WebView, uri: Uri): Boolean {
        return false
    }

    override fun onPageFinished(view: WebView, url: String, isError: Boolean) {
        state.update { it.copy(isLoading = false) }
    }

    override fun onVisitedHistoryUpdated(view: WebView, url: String, isReload: Boolean) {
    }

    /** 타입별 배율을 같은 배율끼리 묶어 배율 높은 순으로 정렬 */
    private fun groupByDamage(matchUp: Map<PokeType, Damage>): List<DamageUiState> {
        return matchUp.entries
            .groupBy({ it.value }, { it.key })
            .map { DamageUiState(it.key, it.value) }
            .sortedByDescending { it.damage.multiplier }
    }

    companion object {
        const val GAME_URL = "https://pokerogue.net/"

        /** 상성을 함께 볼 수 있는 타입 수(포켓몬 하나의 최대 타입 수) */
        private const val MAX_SELECTED_TYPE_COUNT = 2
    }
}
