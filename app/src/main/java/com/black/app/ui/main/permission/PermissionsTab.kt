package com.black.app.ui.main.permission

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.black.app.R
import com.black.app.ui.main.MAIN_TAB_HORIZONTAL_PADDING
import com.black.app.ui.main.MainAllowButton
import com.black.app.ui.main.MainScreen
import com.black.app.ui.main.MainTabTitle
import com.black.app.ui.main.isMainTabWide
import com.black.app.ui.main.tool.ToolKey
import com.black.core.ui.component.SectionHeader
import com.black.core.ui.component.containerBox
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppTypography
import com.black.core.util.AppPermission
import com.black.core.R as CoreR

/**
 * [PermissionsTab] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 공유
 */
object PermissionsTabTestTags {
    const val LIST = "permissions_tab_list"
    const val MATRIX = "permissions_tab_matrix"

    fun row(permission: AppPermission) = "permission_row_${permission.name.lowercase()}"

    fun allow(permission: AppPermission) = "permission_allow_${permission.name.lowercase()}"
}

/** 대응표 권한 이름 열 폭 */
private val MATRIX_PERMISSION_COLUMN_WIDTH = 184.dp

/**
 * 대응표 상태 열 폭
 *
 * 허용 버튼, 허용됨 글자.
 */
private val MATRIX_STATUS_COLUMN_WIDTH = 104.dp

/**
 * 대응표 도구 열 최소 폭
 *
 * 도구 이름 두 줄이 들어가는 폭이고, 탭 폭에서 도구 열이 이보다 좁아지면 대응표 대신 목록으로 그림.
 */
private val MATRIX_TOOL_COLUMN_MIN_WIDTH = 56.dp

/**
 * 도구 열이 모두 최소 폭일 때 대응표 폭
 *
 * 아래에 선언한 [MATRIX_TOOLS]를 읽으므로 초기화 순서와 무관하게 getter로 계산.
 */
private val MATRIX_MIN_WIDTH: Dp
    get() = MATRIX_PERMISSION_COLUMN_WIDTH + MATRIX_STATUS_COLUMN_WIDTH + MATRIX_TOOL_COLUMN_MIN_WIDTH * MATRIX_TOOLS.size

/** 대응표에서 그 권한을 쓰는 도구 칸의 네모 크기 */
private val MATRIX_MARK_SIZE = 10.dp

private val MatrixMarkShape = RoundedCornerShape(2.dp)

/** 허용 필요 행 숯 상자의 안쪽 여백 */
private val REQUIRED_ROW_INNER_PADDING = 16.dp

/**
 * 대응표 열에 놓을 도구
 *
 * 권한을 하나라도 쓰는 도구만 도구 탭과 같은 [ToolKey] 순서로 둠.
 */
private val MATRIX_TOOLS: List<ToolKey> = ToolKey.entries.filter { tool -> PERMISSION_TOOLS.values.any { tool in it } }

/**
 * [MainScreen]의 권한 탭
 *
 * 기본은 허용 필요, 허용 안 됨, 허용됨 섹션(빈 섹션 숨김)에 권한마다 쓰는 도구와 상태를 한 행으로 두고,
 * 대응표가 가로 스크롤 없이 들어가는 폭(태블릿 가로)이면 권한과 도구 대응표로 그림. [permissions]는 허용 필요, 허용 안 됨, 허용됨 순으로 받음.
 * 허용 필요 행만 뒤집은 허용 버튼을 써 도구 탭의 허용 버튼과 같은 강조를 줌.
 */
@Composable
fun PermissionsTab(
    permissions: List<PermissionItem>,
    onAllowPermission: (AppPermission) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = isMainTabWide(maxWidth)
        // 대응표는 허용 버튼이 있는 상태 열까지 가로 스크롤 없이 들어갈 때만 씀(태블릿 세로처럼 모자라면 목록)
        if (maxWidth - MAIN_TAB_HORIZONTAL_PADDING * 2 >= MATRIX_MIN_WIDTH) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag(PermissionsTabTestTags.LIST)
                    .padding(start = MAIN_TAB_HORIZONTAL_PADDING, end = MAIN_TAB_HORIZONTAL_PADDING, bottom = 24.dp),
            ) {
                MainTabTitle(
                    textResId = R.string.main_permissions_title,
                    wide = true,
                    modifier = Modifier.padding(top = 20.dp),
                )
                PermissionMatrix(
                    permissions = permissions,
                    onAllowPermission = onAllowPermission,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        } else {
            val sections = PermissionStatus.entries.mapNotNull { status ->
                permissions.filter { it.status == status }.takeIf { it.isNotEmpty() }?.let { status to it }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(PermissionsTabTestTags.LIST),
                contentPadding = PaddingValues(start = MAIN_TAB_HORIZONTAL_PADDING, end = MAIN_TAB_HORIZONTAL_PADDING, bottom = 24.dp),
            ) {
                item(key = "title") {
                    MainTabTitle(
                        textResId = R.string.main_permissions_title,
                        wide = wide,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
                sections.forEach { (status, items) ->
                    item(key = "section_${status.name}") {
                        Column {
                            SectionHeader(title = stringResource(sectionTitleResId(status), items.size))
                        }
                    }
                    itemsIndexed(items, key = { _, item -> item.permission.name }) { index, item ->
                        Column {
                            if (index > 0) {
                                HorizontalDivider(color = AppColors.Divider)
                            }
                            PermissionRow(
                                item = item,
                                onAllow = { onAllowPermission(item.permission) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 목록 배치의 권한 한 행
 *
 * 왼쪽에 권한 이름, 쓰는 도구 이름들, 허용 필요면 동작 조건, 오른쪽에 상태.
 */
@Composable
private fun PermissionRow(
    item: PermissionItem,
    onAllow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(vertical = 12.dp)
            .testTag(PermissionsTabTestTags.row(item.permission)),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(item.permission.labelResId),
                style = AppTypography.ItemName,
            )
            ToolNames(
                tools = item.tools,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (item.status == PermissionStatus.REQUIRED) {
                Text(
                    text = stringResource(item.conditionResId),
                    modifier = Modifier.padding(top = 4.dp),
                    style = AppTypography.ParagraphCaption,
                )
            }
        }
        PermissionStatusTrailing(
            item = item,
            onAllow = onAllow,
        )
    }
}

/**
 * 권한을 쓰는 도구 이름들
 *
 * `·`로 구분하고, 줄을 바꿀 때 도구 이름 중간에서 끊지 않도록 이름 단위로 흘려 놓음.
 * 글자를 키워 이름 하나가 줄 폭보다 길어지면 말줄임.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolNames(
    tools: List<ToolKey>,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier = modifier) {
        tools.forEachIndexed { index, tool ->
            val name = stringResource(tool.nameResId)
            Text(
                text = if (index < tools.lastIndex) "$name · " else name,
                style = ToolNamesStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 행 오른쪽 상태
 *
 * 허용 필요는 뒤집은 허용 버튼, 허용 안 됨은 숯 상자 허용 버튼, 허용됨은 누를 수 없는 글자.
 */
@Composable
private fun PermissionStatusTrailing(
    item: PermissionItem,
    onAllow: () -> Unit,
) {
    when (item.status) {
        PermissionStatus.REQUIRED, PermissionStatus.NOT_GRANTED -> MainAllowButton(
            accessibilityLabel = stringResource(R.string.main_allow_description, stringResource(item.permission.labelResId)),
            inverted = item.status == PermissionStatus.REQUIRED,
            onClick = onAllow,
            modifier = Modifier.testTag(PermissionsTabTestTags.allow(item.permission)),
        )
        PermissionStatus.GRANTED -> Text(
            text = stringResource(CoreR.string.permission_status_allowed),
            style = GrantedStyle,
        )
    }
}

/**
 * 넓은 배치의 권한과 도구 대응표
 *
 * 열은 권한 이름, [MATRIX_TOOLS] 도구마다 한 열, 상태. 그 권한을 쓰는 도구 칸에 작은 네모를 둠.
 * 도구 열은 권한 이름, 상태 열을 뺀 폭을 나눠 가짐. 열 폭이 dp로 정해져 글자 크기를 키워도 글자가 열 안에서 줄을 바꿔
 * 가로 스크롤이 필요 없음(허용 버튼, 허용됨 글자는 상태 열 폭 안에 들어감).
 * 허용 필요 행은 숯 상자 바탕에 동작 조건 문구를 행 아래 표 폭 전체에 둠.
 */
@Composable
private fun PermissionMatrix(
    permissions: List<PermissionItem>,
    onAllowPermission: (AppPermission) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag(PermissionsTabTestTags.MATRIX),
    ) {
        // 탭이 [MATRIX_MIN_WIDTH] 이상일 때만 대응표를 그려 도구 열은 최소 폭 이상이 보장됨
        val fixedWidth = MATRIX_PERMISSION_COLUMN_WIDTH + MATRIX_STATUS_COLUMN_WIDTH
        val toolColumnWidth = (maxWidth - fixedWidth) / MATRIX_TOOLS.size
        Column(modifier = Modifier.fillMaxWidth()) {
            MatrixHeader(
                totalCount = permissions.size,
                requiredCount = permissions.count { it.status == PermissionStatus.REQUIRED },
                toolColumnWidth = toolColumnWidth,
            )
            HorizontalDivider(color = AppColors.ContainerBorder)
            permissions.forEach { item ->
                if (item.status == PermissionStatus.REQUIRED) {
                    Column(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .containerBox()
                            .testTag(PermissionsTabTestTags.row(item.permission)),
                    ) {
                        MatrixRow(
                            item = item,
                            toolColumnWidth = toolColumnWidth,
                            minHeight = 56.dp,
                            innerPadding = REQUIRED_ROW_INNER_PADDING,
                            onAllow = { onAllowPermission(item.permission) },
                        )
                        Text(
                            text = stringResource(item.conditionResId),
                            modifier = Modifier.padding(
                                start = REQUIRED_ROW_INNER_PADDING,
                                end = REQUIRED_ROW_INNER_PADDING,
                                bottom = 12.dp,
                            ),
                            style = AppTypography.ParagraphCaption,
                        )
                    }
                } else {
                    Column(modifier = Modifier.testTag(PermissionsTabTestTags.row(item.permission))) {
                        MatrixRow(
                            item = item,
                            toolColumnWidth = toolColumnWidth,
                            minHeight = 48.dp,
                            innerPadding = 0.dp,
                            onAllow = { onAllowPermission(item.permission) },
                        )
                        HorizontalDivider(color = AppColors.Divider)
                    }
                }
            }
        }
    }
}

/**
 * 대응표 머리 줄
 *
 * 왼쪽부터 권한 개수 캡션, 도구마다 아이콘과 이름, 상태 열 이름.
 */
@Composable
private fun MatrixHeader(
    totalCount: Int,
    requiredCount: Int,
    toolColumnWidth: Dp,
) {
    Row(
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = stringResource(R.string.main_permission_matrix_caption, totalCount, requiredCount),
            modifier = Modifier.width(MATRIX_PERMISSION_COLUMN_WIDTH),
            style = AppTypography.Caption,
        )
        MATRIX_TOOLS.forEach { tool ->
            // 이름이 두 줄인 도구가 있어도 아이콘 줄이 맞도록 도구 머리만 위쪽 정렬
            Column(
                modifier = Modifier
                    .align(Alignment.Top)
                    .width(toolColumnWidth)
                    .padding(horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(tool.iconResId),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = AppColors.Icon,
                )
                Text(
                    text = stringResource(tool.nameResId),
                    style = MatrixToolNameStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = stringResource(R.string.main_permission_matrix_status),
            modifier = Modifier.width(MATRIX_STATUS_COLUMN_WIDTH),
            style = AppTypography.Caption.copy(textAlign = TextAlign.End),
        )
    }
}

/**
 * 대응표 한 행
 *
 * 왼쪽부터 권한 이름, 도구 칸, 상태. 화면 낭독기는 도구 칸 대신 그 권한을 쓰는 도구 이름들을 읽음.
 *
 * @param innerPadding 권한 이름 앞, 상태 뒤 여백(숯 상자 행에서 글자가 상자 테두리에 붙지 않게 함, 열 위치는 그대로)
 */
@Composable
private fun MatrixRow(
    item: PermissionItem,
    toolColumnWidth: Dp,
    minHeight: Dp,
    innerPadding: Dp,
    onAllow: () -> Unit,
) {
    Row(
        modifier = Modifier.heightIn(min = minHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(item.permission.labelResId),
            modifier = Modifier
                .width(MATRIX_PERMISSION_COLUMN_WIDTH)
                .padding(start = innerPadding, end = 12.dp, top = 8.dp, bottom = 8.dp),
            style = MatrixPermissionNameStyle,
        )
        val toolNames = item.tools.map { stringResource(it.nameResId) }.joinToString(separator = ", ")
        val toolsDescription = stringResource(R.string.main_permission_matrix_tools_description, toolNames)
        // 허용 필요 행은 칸 네모도 가장 밝은 색, 나머지 행은 보조 글자색
        val markColor = if (item.status == PermissionStatus.REQUIRED) AppColors.Title else AppColors.SubText
        Row(modifier = Modifier.clearAndSetSemantics { contentDescription = toolsDescription }) {
            MATRIX_TOOLS.forEach { tool ->
                Box(
                    modifier = Modifier.width(toolColumnWidth),
                    contentAlignment = Alignment.Center,
                ) {
                    if (tool in item.tools) {
                        Box(
                            modifier = Modifier
                                .size(MATRIX_MARK_SIZE)
                                .clip(MatrixMarkShape)
                                .background(markColor),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(MATRIX_STATUS_COLUMN_WIDTH)
                .padding(end = innerPadding),
            contentAlignment = Alignment.CenterEnd,
        ) {
            PermissionStatusTrailing(
                item = item,
                onAllow = onAllow,
            )
        }
    }
}

private fun sectionTitleResId(status: PermissionStatus): Int = when (status) {
    PermissionStatus.REQUIRED -> R.string.main_permission_section_required
    PermissionStatus.NOT_GRANTED -> R.string.main_permission_section_not_granted
    PermissionStatus.GRANTED -> R.string.main_permission_section_granted
}

/**
 * 쓰는 도구 이름들
 *
 * 한글이라 캡션의 넓힌 자간을 되돌림.
 */
private val ToolNamesStyle = AppTypography.Caption.copy(
    color = AppColors.SubText,
    letterSpacing = 0.sp,
    lineHeight = 16.sp,
)

private val GrantedStyle = AppTypography.StatusValue.copy(color = AppColors.SubText, lineHeight = 20.sp)

/**
 * 대응표 도구 머리 이름
 *
 * 두 줄일 때 단어 중간에서 끊지 않음.
 */
private val MatrixToolNameStyle = AppTypography.Caption.copy(
    color = AppColors.SubText,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.sp,
    lineHeight = 16.sp,
    textAlign = TextAlign.Center,
    lineBreak = LineBreak.Heading.copy(wordBreak = LineBreak.WordBreak.Phrase),
)

private val MatrixPermissionNameStyle = AppTypography.ItemName.copy(fontSize = 15.sp, lineHeight = 20.sp)
