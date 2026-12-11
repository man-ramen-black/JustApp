package com.black.feature.tvremote.ui

import com.black.feature.tvremote.model.TvRemoteButton
import com.black.test.BaseTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [resolveTouchPadInput]의 스와이프 방향·탭 판정 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TvRemoteTouchPadTest : BaseTest() {
    companion object {
        private const val THRESHOLD = 100f
    }

    /**
     * 기준 이상 움직이면 네 방향으로 판정하는지 검증
     *
     * Given: 기준 100px
     * When: (150, 0), (-150, 0), (0, 150), (0, -150) 이동
     * Then: RIGHT, LEFT, DOWN, UP
     */
    @Test
    fun test_01_swipesResolveToFourDirections() {
        /** Given / When / Then **/
        assertEquals(TvRemoteButton.RIGHT, resolveTouchPadInput(150f, 0f, THRESHOLD))
        assertEquals(TvRemoteButton.LEFT, resolveTouchPadInput(-150f, 0f, THRESHOLD))
        assertEquals(TvRemoteButton.DOWN, resolveTouchPadInput(0f, 150f, THRESHOLD))
        assertEquals(TvRemoteButton.UP, resolveTouchPadInput(0f, -150f, THRESHOLD))
    }

    /**
     * 기준보다 짧게 움직이면 탭(확인)으로 판정하는지 검증
     *
     * Given: 기준 100px
     * When: (0, 0), (60, 60) 이동(거리 약 85px)
     * Then: OK
     */
    @Test
    fun test_02_shortMoveIsTap() {
        /** Given / When / Then **/
        assertEquals(TvRemoteButton.OK, resolveTouchPadInput(0f, 0f, THRESHOLD))
        assertEquals(TvRemoteButton.OK, resolveTouchPadInput(60f, 60f, THRESHOLD))
    }

    /**
     * 대각선 이동은 더 많이 움직인 축의 방향으로 판정하는지 검증
     *
     * Given: 기준 100px
     * When: (120, -80), (-30, 140) 이동
     * Then: RIGHT, DOWN
     */
    @Test
    fun test_03_diagonalUsesDominantAxis() {
        /** Given / When / Then **/
        assertEquals(TvRemoteButton.RIGHT, resolveTouchPadInput(120f, -80f, THRESHOLD))
        assertEquals(TvRemoteButton.DOWN, resolveTouchPadInput(-30f, 140f, THRESHOLD))
    }
}
