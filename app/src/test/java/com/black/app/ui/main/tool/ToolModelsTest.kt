package com.black.app.ui.main.tool

import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ToolKey] 모델 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ToolModelsTest : BaseTest() {

    /**
     * 묶음별 도구가 표시 순서대로 선언됐는지 검증
     *
     * Given: [ToolKey] 선언
     * When: 묶음별로 걸러 냄
     * Then: 계획의 표시 순서와 같음
     */
    @Test
    fun test_01_groupsInDisplayOrder() = runTest {
        /** When **/
        fun keysOf(group: ToolGroup) = ToolKey.entries.filter { it.group == group }

        /** Then **/
        assertEquals(
            listOf(
                ToolKey.USAGE_TIMER, ToolKey.TODO, ToolKey.DDAY,
                ToolKey.USAGE_LOG, ToolKey.SLEEP_ROUTINE, ToolKey.STUDY_POPUP, ToolKey.APP_INSTALL_NOTIFICATION,
            ),
            keysOf(ToolGroup.RECORD_ROUTINE),
        )
        assertEquals(
            listOf(ToolKey.TEXT_EDITOR, ToolKey.CALCULATOR, ToolKey.FLOATING_BUTTON, ToolKey.TV_REMOTE, ToolKey.BLACKOUT),
            keysOf(ToolGroup.SIMPLE_TOOLS),
        )
        assertEquals(
            listOf(ToolKey.POKEROGUE, ToolKey.CHIIKAWA_PLAYER),
            keysOf(ToolGroup.GAME_VIDEO),
        )
    }

    /**
     * 도구가 14개이고 route가 서로 다른지 검증
     *
     * Given: [ToolKey] 선언
     * When: route를 모음
     * Then: 14개이고 중복 없음
     */
    @Test
    fun test_02_fourteenToolsWithUniqueRoutes() = runTest {
        /** When **/
        val routes = ToolKey.entries.map { it.route }

        /** Then **/
        assertEquals(14, ToolKey.entries.size)
        assertEquals(14, routes.toSet().size)
    }
}
