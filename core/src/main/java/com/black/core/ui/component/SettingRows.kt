package com.black.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.black.core.R
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppTypography

/**
 * 도구 화면 섹션 위 디바이더 + 한글 캡션
 *
 * [trailing]이 있으면 캡션 줄 끝에 붙여 표시(접고 펴는 구획의 상태 아이콘 등).
 *
 * @param topPadding 디바이더 위 여백(한 화면에 행을 더 담아야 하는 넓은 배치에서 줄임)
 */
@Composable
fun SectionHeader(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    topPadding: Dp = SECTION_TOP_PADDING,
) {
    HorizontalDivider(modifier = Modifier.padding(top = topPadding))
    if (trailing == null) {
        Text(
            text = title,
            modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
            style = AppTypography.Caption,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(top = 12.dp, bottom = 12.dp),
            style = AppTypography.Caption,
        )
        trailing()
    }
}

/**
 * 눌러 펴고 접는 섹션 머리
 *
 * [SectionHeader] 끝에 펼침·접힘 아이콘을 붙이고 머리 전체를 눌러 [onToggle] 호출.
 * 구분선 위 여백은 앞 구획과의 간격이라 누르는 영역에서 뺌.
 * 스크린 리더가 버튼과 현재 상태(펼침·접힘)를 읽도록 역할과 상태 설명을 붙임.
 */
@Composable
fun CollapsibleSectionHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = SECTION_TOP_PADDING)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state },
    ) {
        SectionHeader(
            title = title,
            trailing = {
                // 상태는 머리의 stateDescription이 읽으므로 아이콘 설명은 비움
                Icon(
                    painter = painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = AppColors.Caption,
                )
            },
            topPadding = 0.dp,
        )
    }
}

/** 섹션 머리 구분선 위 여백 */
private val SECTION_TOP_PADDING = 24.dp

/**
 * 라벨 + 스위치 행
 *
 * 라벨까지 행 전체를 눌러 토글하고, TalkBack이 라벨과 스위치를 한 항목으로 읽도록 행에 토글 의미 부여.
 * [enabled]가 false면 [ActionButton]처럼 흐리게 보이고 눌리지 않음.
 * [leading]은 라벨 앞 장식(색 점 등), [supportingText]는 라벨 아래 보조 문구(계정 이름 등).
 */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    supportingText: String? = null,
) {
    Row(
        // 스위치(32dp)만으로는 Android 권장 최소 터치 높이(48dp)에 못 미쳐 행 높이를 보장
        modifier = modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = AppTypography.ItemName,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = AppTypography.Caption,
                )
            }
        }
        // 흐림은 행 전체에 주므로 스위치는 활성 모양 그대로 둠
        AppSwitch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

/**
 * 앱 공용 스위치
 *
 * 테마 primary(#121212)가 검은 배경과 구분되지 않아 토큰 색을 지정하고, [enabled]가 false면 [ActionButton]처럼 흐리게 보이고 눌리지 않음.
 * [onCheckedChange]가 null이면 모양만 그림([SwitchRow]처럼 행 전체가 토글을 받을 때).
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
        enabled = enabled,
        // 흐림은 투명도로 주므로 비활성 색은 활성 색과 같게 둠(기본 비활성 색은 테마 색에서 만들어져 토큰 색과 어긋남)
        colors = SwitchDefaults.colors(
            checkedThumbColor = AppColors.ScreenBackground,
            checkedTrackColor = AppColors.Title,
            uncheckedThumbColor = AppColors.UncheckedControl,
            uncheckedTrackColor = AppColors.ContainerBackground,
            uncheckedBorderColor = AppColors.UncheckedControl,
            disabledCheckedThumbColor = AppColors.ScreenBackground,
            disabledCheckedTrackColor = AppColors.Title,
            disabledUncheckedThumbColor = AppColors.UncheckedControl,
            disabledUncheckedTrackColor = AppColors.ContainerBackground,
            disabledUncheckedBorderColor = AppColors.UncheckedControl,
        ),
    )
}

/**
 * 상태 섹션 한 행(라벨 + 상태값)
 *
 * [onClick]이 있으면 조치가 필요한 상태라 상태값을 [containerBox] 버튼(값 + [NavigationChevron])으로 그리고,
 * 행을 누르면 조치 화면으로 이동. 라벨을 눌러도 리플은 버튼 상자 안에만 그림. [value]가 비어 있으면 버튼에 꺾쇠만 표시.
 */
@Composable
fun StatusRow(
    label: String,
    value: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 누를 수 있는 행이 Android 권장 최소 터치 높이(48dp)를 갖도록 보장
            .heightIn(min = 48.dp)
            .clickableIfPresent(interactionSource, onClick)
            // 라벨·상태값을 한 노드로 검증하도록 병합
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 상하 여백을 행 대신 글자에 둬 상태값 버튼(36dp)이 행 높이(48dp)를 늘리지 않게 함
        Text(
            text = label,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp),
            style = AppTypography.Body,
        )
        if (onClick == null) {
            Text(
                text = value,
                modifier = Modifier.padding(vertical = 10.dp),
                style = AppTypography.StatusValue,
            )
        } else {
            StatusActionButton(value = value, interactionSource = interactionSource)
        }
    }
}

/**
 * [StatusRow]의 조치가 필요한 상태값 버튼
 *
 * 클릭은 행 전체가 받으므로 모양과, 행의 [interactionSource]를 받은 리플만 그림. 꺾쇠 벡터 오른쪽의 빈 여백(약 6dp)을 감안해 끝 여백을 줄이고,
 * 값이 비어 꺾쇠만 있으면 좌우 여백을 같게 둠.
 */
@Composable
private fun StatusActionButton(value: String, interactionSource: InteractionSource) {
    Row(
        modifier = Modifier
            .containerBox(clip = true)
            .indication(interactionSource, ripple())
            .padding(start = if (value.isEmpty()) 6.dp else 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (value.isNotEmpty()) {
            // 조치가 필요한 상태값은 가장 밝은 색으로 강조
            Text(
                text = value,
                style = AppTypography.StatusActionValue,
            )
        }
        NavigationChevron(size = 18.dp, tint = AppColors.Icon)
    }
}

/**
 * 권한 상태 행
 *
 * 허용됨이면 누를 수 없고, 아니면 [requiredValue] 상태값을 보여 주며 눌러 조치 화면으로 이동.
 */
@Composable
fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    requiredValue: String = stringResource(R.string.permission_status_required),
) {
    StatusRow(
        label = label,
        value = if (granted) stringResource(R.string.permission_status_allowed) else requiredValue,
        onClick = if (granted) null else onClick,
        modifier = modifier,
    )
}

/**
 * 누르면 다른 화면이나 편집이 열리는 행 끝에 붙이는 꺾쇠(›) 아이콘
 *
 * 장식이라 스크린 리더가 읽지 않도록 설명을 비움.
 */
@Composable
fun NavigationChevron(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = AppColors.Caption,
) {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = tint,
    )
}

/** [onClick]이 있을 때만 버튼 역할의 클릭 처리 추가, 리플은 [interactionSource]를 받는 [StatusActionButton]이 그림 */
private fun Modifier.clickableIfPresent(interactionSource: MutableInteractionSource, onClick: (() -> Unit)?): Modifier {
    if (onClick == null) {
        return this
    }
    return clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
}
