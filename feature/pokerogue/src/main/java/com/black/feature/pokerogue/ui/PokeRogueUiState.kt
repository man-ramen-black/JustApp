package com.black.feature.pokerogue.ui

import com.black.feature.pokerogue.model.Damage
import com.black.feature.pokerogue.model.PokeType

/** [PokeRogueScreen] 화면 상태 */
data class PokeRogueUiState(
    /** 게임 페이지를 불러오는 중 */
    val isLoading: Boolean = false,
    /** 게임 페이지를 열었는지(시작 버튼·회전 버튼 숨김) */
    val isStarted: Boolean = false,
    /** 가로 화면 상성표 창 열림 */
    val isMatchUpOpen: Boolean = false,
    /** 가로 화면 오른쪽 위 버튼 표시 */
    val isLandscapeButtonShowing: Boolean = true,
    /** 새로고침 확인 다이얼로그 표시 */
    val showReloadConfirm: Boolean = false,
    /** 상성을 볼 타입(최대 2개, 고른 순서) */
    val selectedTypes: List<PokeType> = emptyList(),
    /** 고른 타입을 방어 타입으로 둘 때 공격 타입별 배율(배율 높은 순) */
    val attackDamageList: List<DamageUiState> = emptyList(),
    /** 고른 타입마다 그 타입으로 공격할 때 방어 타입별 배율(배율 높은 순) */
    val defenceDamageList: List<DamageListUiState> = emptyList(),
)

/** 같은 배율 [damage]를 받는 타입 목록 */
data class DamageUiState(
    val damage: Damage,
    val typeList: List<PokeType>,
)

/** 공격 타입 [type]의 배율별 방어 타입 목록 */
data class DamageListUiState(
    val type: PokeType,
    val damageList: List<DamageUiState>,
)
