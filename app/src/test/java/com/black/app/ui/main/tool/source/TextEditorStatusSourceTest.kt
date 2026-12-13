package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.data.TextEditorRepository
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [TextEditorStatusSource]의 최근 파일 상태와 첫 빈 상태, 조회 실패 회복 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TextEditorStatusSourceTest : BaseTest() {

    @MockK
    lateinit var repository: TextEditorRepository

    /**
     * 마지막 파일이 있으면 상태 없음과 최근 파일 이름인지 검증
     *
     * Given: 파일 이름 memo.txt
     * When: 상태 수집
     * Then: 조회 전 빈 상태 다음 NONE, "최근 파일 memo.txt"
     */
    @Test
    fun test_01_recentFileShowsName() = runTest {
        /** Given **/
        every { repository.fileNameFlow } returns flowOf("memo.txt")

        /** When **/
        val statuses = TextEditorStatusSource(repository).status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(
            listOf(
                ToolStatus(ToolKey.TEXT_EDITOR),
                ToolStatus(ToolKey.TEXT_EDITOR, ToolState.NONE, summary = listOf(ToolText(R.string.main_status_recent_file, listOf("memo.txt")))),
            ),
            statuses,
        )
    }

    /**
     * 마지막 파일이 없으면 상태 글 없는 상태 없음인지 검증
     *
     * Given: 파일 이름 빈 문자열
     * When: 상태 수집
     * Then: 조회 전과 조회 뒤 모두 NONE, 빈 summary
     */
    @Test
    fun test_02_noFileHasNoSummary() = runTest {
        /** Given **/
        every { repository.fileNameFlow } returns flowOf("")

        /** When **/
        val statuses = TextEditorStatusSource(repository).status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(listOf(ToolStatus(ToolKey.TEXT_EDITOR), ToolStatus(ToolKey.TEXT_EDITOR)), statuses)
    }

    /**
     * 파일 이름 조회가 끝나기 전에 빈 상태를 먼저 내는지 검증
     *
     * Given: 첫 값을 내지 않는 파일 이름 Flow
     * When: 상태 첫 값 수집
     * Then: NONE, 빈 summary
     */
    @Test
    fun test_03_emitsEmptyStatusBeforeFileName() = runTest {
        /** Given **/
        every { repository.fileNameFlow } returns flow { awaitCancellation() }

        /** When **/
        val status = TextEditorStatusSource(repository).status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.TEXT_EDITOR), status)
    }

    /**
     * 파일 이름 조회에서 예외가 나면 Flow를 끝내지 않고 상태 없음을 내는지 검증
     *
     * Given: 파일 이름 Flow가 IllegalArgumentException
     * When: 상태 수집
     * Then: 예외 없이 조회 전 빈 상태 다음 빈 상태
     */
    @Test
    fun test_04_fileNameFailureEmitsEmptyStatus() = runTest {
        /** Given **/
        every { repository.fileNameFlow } returns flow { throw IllegalArgumentException() }

        /** When **/
        val statuses = TextEditorStatusSource(repository).status(flowOf(Unit)).toList()

        /** Then **/
        assertEquals(listOf(ToolStatus(ToolKey.TEXT_EDITOR), ToolStatus(ToolKey.TEXT_EDITOR)), statuses)
    }
}
