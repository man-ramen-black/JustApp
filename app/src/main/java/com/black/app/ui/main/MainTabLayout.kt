package com.black.app.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.black.app.R
import com.black.core.ui.component.containerBox
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppShapes
import com.black.core.ui.theme.AppTypography

/** 메인 탭 콘텐츠의 좌우 여백 */
val MAIN_TAB_HORIZONTAL_PADDING = 24.dp

/**
 * 넓은 배치의 열 하나의 최소 폭
 *
 * 도구 이름과 행 끝 스위치가 함께 들어가는 폭. 도구 탭 묶음 열 수와 기록 탭 두 열, 큰 제목이 모두 이 값으로 바뀌어
 * 세 탭이 같은 폭에서 넓은 배치가 됨.
 */
val MAIN_TAB_COLUMN_MIN_WIDTH = 280.dp

/** 넓은 배치의 열 간격 */
val MAIN_TAB_COLUMN_GAP = 24.dp

/**
 * 탭 폭 [maxWidth]에서 좌우 여백을 뺀 콘텐츠 폭에 두 열이 들어가는지
 *
 * 기록 탭 두 열과 기록, 권한 탭 큰 제목의 기준.
 */
fun isMainTabWide(maxWidth: Dp): Boolean =
    maxWidth - MAIN_TAB_HORIZONTAL_PADDING * 2 >= MAIN_TAB_COLUMN_MIN_WIDTH * 2 + MAIN_TAB_COLUMN_GAP

/**
 * 메인 탭 제목
 *
 * 도구 탭 앱 이름과 기록, 권한 탭 제목이 같은 크기를 써 탭을 바꿔도 제목 자리가 같음(넓은 배치는 크게).
 */
@Composable
fun MainTabTitle(
    @StringRes textResId: Int,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(textResId),
        modifier = modifier,
        style = if (wide) WideTabTitleStyle else TabTitleStyle,
    )
}

/**
 * 도구 탭 행과 권한 탭 행의 허용 버튼
 *
 * 보이는 높이는 36dp로 두고 터치 영역은 Android 권장 최소 48dp 확보.
 * 화면 낭독기는 버튼 글자 "허용"만으로는 무엇을 허용하는지 알 수 없어 [accessibilityLabel]을 읽음.
 *
 * @param accessibilityLabel 무엇을 허용하는지 담은 문구(도구 이름이나 권한 이름 + 허용)
 * @param inverted true면 밝은 바탕, 먹 글자(화면에서 가장 강한 강조), false면 숯 상자
 */
@Composable
fun MainAllowButton(
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inverted: Boolean = true,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(36.dp)
            .then(
                if (inverted) {
                    Modifier
                        .clip(AppShapes.Container)
                        .background(AppColors.Title)
                } else {
                    Modifier.containerBox(clip = true)
                },
            )
            .clickable(
                interactionSource = null,
                indication = ripple(color = if (inverted) AppColors.ScreenBackground else AppColors.Title),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.main_allow),
            modifier = Modifier.semantics { contentDescription = accessibilityLabel },
            style = if (inverted) InvertedAllowLabelStyle else AppTypography.ButtonLabel,
        )
    }
}

private val TabTitleStyle = AppTypography.ScreenTitle.copy(lineHeight = 40.sp)

private val WideTabTitleStyle = AppTypography.ScreenTitle.copy(fontSize = 40.sp, lineHeight = 46.sp)

private val InvertedAllowLabelStyle = AppTypography.ButtonLabel.copy(color = AppColors.ScreenBackground)
