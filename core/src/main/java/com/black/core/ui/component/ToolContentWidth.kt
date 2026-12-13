package com.black.core.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 도구 화면 콘텐츠 최대 폭
 *
 * 태블릿 가로에서 입력 칸과 버튼이 화면 폭 전체로 늘어나지 않게 함.
 */
val TOOL_CONTENT_MAX_WIDTH = 640.dp

/**
 * 콘텐츠 폭 제한
 *
 * [TOOL_CONTENT_MAX_WIDTH] 안으로 제한하고 가로 가운데 정렬.
 */
fun Modifier.toolContentWidth(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = TOOL_CONTENT_MAX_WIDTH)
    .fillMaxWidth()

/**
 * 화면 폭 전체를 쓰는 스크롤 목록의 가로 contentPadding
 *
 * 목록 자체를 줄이면 좌우 여백에서 스크롤·당겨서 새로고침이 안 되므로, 목록은 화면 폭으로 두고 [maxWidth]가 [TOOL_CONTENT_MAX_WIDTH]보다 넓은 만큼을 양쪽 여백으로 나눠 더함.
 */
fun toolContentHorizontalPadding(maxWidth: Dp, basePadding: Dp): Dp =
    ((maxWidth - TOOL_CONTENT_MAX_WIDTH).coerceAtLeast(0.dp) / 2) + basePadding
