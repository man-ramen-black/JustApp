package com.black.feature.tvremote.ui

import com.black.feature.tvremote.model.TvRemoteButton
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [resolveTouchPadDirection]의 스와이프 방향 판정과 [isInsideTouchPad]의 원형 영역 판정 검증 */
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
    fun test_01_swipesResolveToFourDirections() = runTest {
        /** Given / When / Then **/
        assertEquals(TvRemoteButton.RIGHT, resolveTouchPadDirection(150f, 0f, THRESHOLD))
        assertEquals(TvRemoteButton.LEFT, resolveTouchPadDirection(-150f, 0f, THRESHOLD))
        assertEquals(TvRemoteButton.DOWN, resolveTouchPadDirection(0f, 150f, THRESHOLD))
        assertEquals(TvRemoteButton.UP, resolveTouchPadDirection(0f, -150f, THRESHOLD))
    }

    /**
     * 기준보다 짧게 움직이면 방향 없음(탭 후보)으로 판정하는지 검증
     *
     * Given: 기준 100px
     * When: (0, 0), (60, 60) 이동(거리 약 85px)
     * Then: null
     */
    @Test
    fun test_02_shortMoveHasNoDirection() = runTest {
        /** Given / When / Then **/
        assertNull(resolveTouchPadDirection(0f, 0f, THRESHOLD))
        assertNull(resolveTouchPadDirection(60f, 60f, THRESHOLD))
    }

    /**
     * 대각선 이동은 더 많이 움직인 축의 방향으로 판정하는지 검증
     *
     * Given: 기준 100px
     * When: (120, -80), (-30, 140) 이동
     * Then: RIGHT, DOWN
     */
    @Test
    fun test_03_diagonalUsesDominantAxis() = runTest {
        /** Given / When / Then **/
        assertEquals(TvRemoteButton.RIGHT, resolveTouchPadDirection(120f, -80f, THRESHOLD))
        assertEquals(TvRemoteButton.DOWN, resolveTouchPadDirection(-30f, 140f, THRESHOLD))
    }

    /**
     * 내접원 안과 경계의 터치는 터치 패드 입력으로 보는지 검증
     *
     * Given: 200×200 영역(중심 (100, 100), 반지름 100)
     * When: 중심 (100, 100), 오른쪽 경계 (200, 100), 위쪽 고리 (100, 20)
     * Then: 모두 true
     */
    @Test
    fun test_04_insideCircleIsTouchPad() = runTest {
        /** Given / When / Then **/
        assertTrue(isInsideTouchPad(100f, 100f, 200f, 200f))
        assertTrue(isInsideTouchPad(200f, 100f, 200f, 200f))
        assertTrue(isInsideTouchPad(100f, 20f, 200f, 200f))
    }

    /**
     * 내접원 밖 네 모서리의 터치는 터치 패드 입력으로 보지 않는지 검증
     *
     * Given: 200×200 영역(중심 (100, 100), 반지름 100)
     * When: 왼쪽 위 (10, 10), 오른쪽 아래 (190, 190)(중심에서 약 127px)
     * Then: 모두 false
     */
    @Test
    fun test_05_cornerOutsideCircleIsNotTouchPad() = runTest {
        /** Given / When / Then **/
        assertFalse(isInsideTouchPad(10f, 10f, 200f, 200f))
        assertFalse(isInsideTouchPad(190f, 190f, 200f, 200f))
    }
}
