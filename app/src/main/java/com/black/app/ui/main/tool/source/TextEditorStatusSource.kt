package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.data.TextEditorRepository
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.core.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

/**
 * 메모 메인 상태
 *
 * 켜고 끄는 기능이 없어 늘 상태 없음이고, 마지막으로 연 파일이 있으면 그 이름만 보여 줌.
 * 파일 이름은 메모 화면과 같은 Flow라 `refresh`를 쓰지 않음.
 * 파일 이름 조회(문서 제공자 조회)가 클라우드 문서면 오래 걸려 메인 첫 화면을 붙잡지 않도록 조회 전 빈 상태를 먼저 냄
 */
class TextEditorStatusSource @Inject constructor(
    private val repository: TextEditorRepository,
) : ToolStatusSource {
    override val tool = ToolKey.TEXT_EDITOR

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = repository.fileNameFlow
        .map { fileName ->
            if (fileName.isBlank()) {
                ToolStatus(tool)
            } else {
                ToolStatus(tool, summary = listOf(ToolText(R.string.main_status_recent_file, listOf(fileName))))
            }
        }
        .onStart { emit(ToolStatus(tool)) }
        // 문서 제공자 조회 예외로 상태 Flow가 끝나지 않도록 상태 없음으로 둠
        .catch { failure ->
            Log.w("[TextEditorStatusSource] 파일 이름 조회 실패: ${failure::class.java.simpleName}")
            emit(ToolStatus(tool))
        }
}
