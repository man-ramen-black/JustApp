package com.black.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppTypography

/**
 * 화면 공용 액션 버튼
 *
 * 컨테이너 톤 박스 + ExtraBold 라벨 형태
 * 기본 자간(0)은 한글 라벨용, 영문 대문자 라벨은 자간을 넓혀 전달
 *
 * [enabled]가 false면 흐리게 보이고 눌리지 않음.
 *
 * @param background 버튼 배경색(컨테이너 톤 카드 안에서 버튼이 카드와 구분되도록 변경)
 */
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = AppTypography.ButtonLabel.letterSpacing,
    enabled: Boolean = true,
    background: Color = AppColors.ContainerBackground,
) {
    Box(
        // 투명도가 배경·테두리까지 흐리게 하도록 그리기 Modifier보다 앞에 둠
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            // 클릭 리플을 모서리 안에만 그리도록 clip
            .containerBox(background = background, clip = true)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = AppTypography.ButtonLabel,
            letterSpacing = letterSpacing,
        )
    }
}

/** 비활성 버튼·스위치 행의 투명도 */
internal const val DISABLED_ALPHA = 0.4f
