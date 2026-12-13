package com.black.app.ui.main.tool.source

import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.feature.floatingbutton.service.FloatingButtonToggle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 플로팅 버튼 메인 상태
 *
 * 켜짐은 서비스 실행 여부. 권한이 없으면 서비스가 스스로 멈춰 꺼짐이 되므로 확인 필요는 없음.
 * 켜기·끄기는 플로팅 버튼 화면과 같은 [FloatingButtonToggle]에 위임
 */
class FloatingButtonStatusSource @Inject constructor(
    private val toggle: FloatingButtonToggle,
) : ToggleableToolStatusSource {
    override val tool = ToolKey.FLOATING_BUTTON

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = toggle.running.map { running ->
        ToolStatus(
            tool = tool,
            state = if (running) ToolState.ON else ToolState.OFF,
            trailing = ToolTrailing.Switch(running),
        )
    }

    override suspend fun setEnabled(enabled: Boolean): ToolToggleResult = toggle.setEnabled(enabled)
}
