package com.black.app.ui.main.tool

import com.black.test.BaseTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ToolKey]·[MainToolCounts] 모델 검증 */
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
    fun test_01_groupsInDisplayOrder() {
        /** When **/
        fun keysOf(group: ToolGroup) = ToolKey.entries.filter { it.group == group }

        /** Then **/
        assertEquals(
            listOf(
                ToolKey.USAGE_TIMER, ToolKey.TODO, ToolKey.DDAY,
                ToolKey.USAGE_LOG, ToolKey.SLEEP_ROUTINE, ToolKey.STUDY_POPUP,
            ),
            keysOf(ToolGroup.RECORD_ROUTINE),
        )
        assertEquals(
            listOf(ToolKey.TEXT_EDITOR, ToolKey.CALCULATOR, ToolKey.FLOATING_BUTTON, ToolKey.TV_REMOTE, ToolKey.BLACKOUT),
            keysOf(ToolGroup.QUICK_USE),
        )
        assertEquals(
            listOf(ToolKey.POKEROGUE, ToolKey.APP_INSTALL_NOTIFICATION, ToolKey.CHIIKAWA_PLAYER),
            keysOf(ToolGroup.NOTIFICATION_PLAY),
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
    fun test_02_fourteenToolsWithUniqueRoutes() {
        /** When **/
        val routes = ToolKey.entries.map { it.route }

        /** Then **/
        assertEquals(14, ToolKey.entries.size)
        assertEquals(14, routes.toSet().size)
    }

    /**
     * 켜짐·확인 필요 개수 계산 검증
     *
     * Given: ON, RUNNING, NEEDS_ACTION, OFF, NONE 상태 목록
     * When: [MainToolCounts.from] 호출
     * Then: ON·RUNNING은 켜짐 2, NEEDS_ACTION은 확인 필요 1
     */
    @Test
    fun test_03_counts() {
        /** Given **/
        val statuses = listOf(
            ToolStatus(ToolKey.USAGE_TIMER, ToolState.ON),
            ToolStatus(ToolKey.SLEEP_ROUTINE, ToolState.RUNNING),
            ToolStatus(ToolKey.TODO, ToolState.NEEDS_ACTION),
            ToolStatus(ToolKey.DDAY, ToolState.OFF),
            ToolStatus(ToolKey.CALCULATOR, ToolState.NONE),
        )

        /** When **/
        val counts = MainToolCounts.from(statuses)

        /** Then **/
        assertEquals(MainToolCounts(onCount = 2, needsActionCount = 1), counts)
    }
}
