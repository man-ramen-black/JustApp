package com.black.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppShapes

/** 진행 막대 테스트 태그 */
object ToolProgressBarTestTags {
    const val BAR = "tool_progress_bar"
}

/**
 * 4dp 높이 진행 막대
 *
 * 채운 부분은 가장 밝은 색, 남은 부분은 석판 색. [progress]는 0~1로 잘라 씀(NaN은 0)
 */
@Composable
fun ToolProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clamped = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(AppShapes.Container)
            .background(AppColors.Arrow)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) }
            .testTag(ToolProgressBarTestTags.BAR),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped)
                .background(AppColors.Title),
        )
    }
}
