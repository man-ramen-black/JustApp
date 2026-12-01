package com.black.feature.pokerogue.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.black.core.ui.component.ConfirmDialog
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppShapes
import com.black.core.ui.theme.AppTypography
import com.black.core.util.BackPressHelper
import com.black.core.util.Cutout
import com.black.core.util.UiUtil
import com.black.core.viewmodel.CollectEvents
import com.black.core.webkit.BKWebView
import com.black.feature.pokerogue.R
import com.black.feature.pokerogue.model.Damage
import com.black.feature.pokerogue.model.PokeType
import com.black.core.R as CoreR

/**
 * [PokeRogueScreen] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 상수로 공유.
 * 계측 테스트가 HiltTestActivity·BaseUiTest가 있는 app 모듈 androidTest에 있어 internal 대신 public
 */
object PokeRogueTestTags {
    const val WEB_VIEW_CONTAINER = "web_view_container"
    const val PROGRESS_BAR = "progress_bar"
    const val PLAY_BUTTON = "play_button"
    const val ROTATE_BUTTON = "rotate_button"
    const val RELOAD_BUTTON = "reload_button"
    const val MATCH_UP_BUTTON = "match_up_button"
    const val HIDE_BUTTON = "hide_button"
    /** 상성표(세로는 화면 위쪽, 가로는 [MATCH_UP_CONTAINER] 창 안) */
    const val MATCH_UP = "match_up"
    /** 가로 화면에서 상성표를 띄우는 창 */
    const val MATCH_UP_CONTAINER = "match_up_container"
    const val RELOAD_CONFIRM_DIALOG = "reload_confirm_dialog"
    const val RELOAD_CONFIRM_BUTTON = "reload_confirm_button"

    /** 상성표 아래 타입 고르기 버튼 */
    fun typeSelectItem(type: PokeType): String = "type_select_${type.name.lowercase()}"

    /** 상성표 가운데 고른 타입 버튼(누르면 선택 해제) */
    fun selectedTypeItem(type: PokeType): String = "selected_type_${type.name.lowercase()}"

    /** 고른 타입이 [damage] 배율로 받는 공격 타입 줄 */
    fun attackDamageRow(damage: Damage): String = "attack_damage_${damage.name.lowercase()}"

    /** 고른 타입 [type]으로 공격할 때 [damage] 배율이 되는 방어 타입 줄 */
    fun defenceDamageRow(type: PokeType, damage: Damage): String =
        "defence_damage_${type.name.lowercase()}_${damage.name.lowercase()}"
}

/**
 * PokeRogue 게임 화면
 *
 * 게임 WebView와 타입 상성표를 보여 주고, 세로는 위쪽에 상성표를 늘 두고 가로는 오른쪽 위 버튼으로 상성표 창을 염.
 * 들어오면 가로 고정·몰입 모드로 바꾸고 나갈 때 되돌림
 */
@Composable
fun PokeRogueScreen(
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PokeRogueViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // JS 다이얼로그를 Activity에서 띄우도록 WebView를 Activity context로 만들고, 창 설정·방향 고정도 Activity에 적용
    val activity = checkNotNull(LocalActivity.current) { "PokeRogueScreen은 Activity 안에서만 표시" }
    // MainActivity가 회전을 configChanges로 직접 처리해 컴포지션이 유지되므로 방향은 Configuration으로 구분
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val webView = rememberGameWebView(activity, viewModel)

    GameWindowEffect(activity)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        webView.onResume()
        // 게임 화면만 쓰는 프로세스 전역 JS 타이머 재개
        webView.resumeTimers()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        webView.onPause()
        // 백그라운드에서 게임 JS가 돌지 않도록 프로세스 전역 JS 타이머 정지
        webView.pauseTimers()
    }

    val backPressedMessage = stringResource(R.string.poke_rogue_back_pressed_message)
    BackHandler {
        if (viewModel.handleBack()) {
            return@BackHandler
        }
        BackPressHelper.onBackPressed(activity, backPressedMessage, onNavigateUp)
    }

    // 일회성 이벤트 처리
    viewModel.CollectEvents { event ->
        when (event) {
            is PokeRogueViewModel.EventLoadUrl -> {
                webView.loadUrl(event.url)
            }
            is PokeRogueViewModel.EventReload -> {
                webView.reload()
            }
            is PokeRogueViewModel.EventRequestOrientation -> {
                activity.requestedOrientation = event.orientation
            }
            else -> Unit
        }
    }

    PokeRogueContent(
        uiState = uiState,
        isLandscape = isLandscape,
        modifier = modifier,
        gameView = {
            GameWebView(
                webView = webView,
                modifier = Modifier.fillMaxSize(),
            )
        },
        onClickPlay = viewModel::play,
        onClickReload = viewModel::requestReload,
        onClickRotate = { viewModel.rotate(isPortrait = !isLandscape) },
        onClickMatchUp = viewModel::toggleMatchUp,
        onClickHide = viewModel::hideLandscapeButton,
        onClickType = viewModel::toggleType,
    )

    if (uiState.showReloadConfirm) {
        ConfirmDialog(
            message = stringResource(R.string.reload_confirm_message),
            confirmText = stringResource(CoreR.string.ok),
            onConfirm = viewModel::confirmReload,
            onDismiss = viewModel::dismissReloadConfirm,
            modifier = Modifier.testTag(PokeRogueTestTags.RELOAD_CONFIRM_DIALOG),
            confirmButtonModifier = Modifier.testTag(PokeRogueTestTags.RELOAD_CONFIRM_BUTTON),
        )
    }
}

/**
 * 화면 수명 동안 보관하는 게임 WebView
 *
 * 회전해도 컴포지션이 유지돼 같은 WebView(JS 메모리)를 그대로 쓰고, 화면을 떠나거나 Activity가 다시 만들어질 때 파기.
 * 새 WebView는 페이지가 없으므로 Activity 재생성으로 남은 ViewModel의 시작 상태도 되돌림
 */
@Composable
private fun rememberGameWebView(activity: Activity, viewModel: PokeRogueViewModel): BKWebView {
    val webView = remember(activity) { BKWebView(activity) }
    DisposableEffect(webView) {
        webView.addWebViewClientCallback(viewModel)
        viewModel.resetGameState()
        onDispose {
            webView.removeWebViewClientCallback(viewModel)
            // destroy는 뷰 계층에서 뗀 뒤 호출해야 함
            (webView.parent as? ViewGroup)?.removeView(webView)
            // pauseTimers는 프로세스 전역이라 이후 만드는 WebView가 멈춘 채 시작하지 않도록 되돌림
            webView.resumeTimers()
            webView.clear()
        }
    }
    return webView
}

/**
 * 게임용 창 설정(몰입 모드, 컷아웃 영역 사용, 처음 들어올 때 가로 고정)
 *
 * 화면을 떠날 때만 되돌리고, 지정하지 않은 설정 변경으로 Activity가 다시 만들어질 때는 유지.
 * 다시 만들어진 뒤에는 사용자가 돌려 둔 방향을 지키도록 가로 고정을 다시 요청하지 않음
 */
@Composable
private fun GameWindowEffect(activity: Activity) {
    var isOrientationRequested by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(activity) {
        val window = activity.window
        UiUtil.setImmersiveMode(window, true)
        UiUtil.setCutout(window, Cutout.SHORT_EDGES)
        if (!isOrientationRequested) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            isOrientationRequested = true
        }

        onDispose {
            if (activity.isChangingConfigurations) {
                return@onDispose
            }
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
            UiUtil.setImmersiveMode(window, false)
            UiUtil.setCutout(window, Cutout.DEFAULT)
        }
    }
}

/**
 * 화면이 보관하는 [webView]를 붙이는 자리
 *
 * 컴포지션 구조가 바뀌어 다시 만들어지면 이전 자리에서 떼어 새 자리에 붙임
 */
@Composable
private fun GameWebView(webView: BKWebView, modifier: Modifier = Modifier) {
    AndroidView(
        factory = {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView
        },
        modifier = modifier,
    )
}

/**
 * PokeRogue 화면 콘텐츠
 *
 * 상태 무관 렌더링 전용.
 * 게임 영역([gameView])은 방향과 관계없이 같은 자리에 두어 회전할 때 WebView를 다시 붙이지 않고,
 * 세로는 그 위에 상성표를, 가로는 게임 영역 위 오른쪽 위에 버튼과 상성표 창을 겹쳐 표시
 */
@Composable
private fun PokeRogueContent(
    uiState: PokeRogueUiState,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
    gameView: @Composable () -> Unit,
    onClickPlay: () -> Unit,
    onClickReload: () -> Unit,
    onClickRotate: () -> Unit,
    onClickMatchUp: () -> Unit,
    onClickHide: () -> Unit,
    onClickType: (PokeType) -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.ScreenBackground),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isLandscape) {
                PortraitHeader(
                    uiState = uiState,
                    onClickReload = onClickReload,
                    onClickRotate = onClickRotate,
                    onClickType = onClickType,
                )
            }
            GameArea(
                uiState = uiState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                gameView = gameView,
                onClickPlay = onClickPlay,
            )
        }

        if (isLandscape) {
            LandscapeControls(
                uiState = uiState,
                modifier = Modifier.align(Alignment.TopEnd),
                onClickReload = onClickReload,
                onClickRotate = onClickRotate,
                onClickMatchUp = onClickMatchUp,
                onClickHide = onClickHide,
                onClickType = onClickType,
            )
        }
    }
}

/** 게임 WebView와 그 가운데의 로딩 표시·시작 버튼 */
@Composable
private fun GameArea(
    uiState: PokeRogueUiState,
    modifier: Modifier = Modifier,
    gameView: @Composable () -> Unit,
    onClickPlay: () -> Unit,
) {
    Box(
        modifier = modifier.testTag(PokeRogueTestTags.WEB_VIEW_CONTAINER),
        contentAlignment = Alignment.Center,
    ) {
        gameView()

        if (uiState.isLoading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(50.dp)
                    .testTag(PokeRogueTestTags.PROGRESS_BAR),
            )
        }

        if (!uiState.isStarted) {
            GameIconButton(
                iconRes = R.drawable.ic_play,
                contentDescription = stringResource(R.string.poke_rogue_play),
                onClick = onClickPlay,
                modifier = Modifier.testTag(PokeRogueTestTags.PLAY_BUTTON),
                size = 70.dp,
                iconPadding = 0.dp,
            )
        }
    }
}

/**
 * 세로 화면 위쪽 영역(상성표 + 오른쪽 위 회전·새로고침 버튼)
 *
 * 높이는 300dp이고, 화면이 넓어 타입 버튼이 커지면 상성표가 잘리지 않도록 늘어남
 */
@Composable
private fun PortraitHeader(
    uiState: PokeRogueUiState,
    onClickReload: () -> Unit,
    onClickRotate: () -> Unit,
    onClickType: (PokeType) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp),
    ) {
        MatchUp(
            uiState = uiState,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            onClickType = onClickType,
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = BUTTON_MARGIN, end = BUTTON_MARGIN),
            horizontalArrangement = Arrangement.spacedBy(BUTTON_MARGIN),
        ) {
            if (!uiState.isStarted) {
                RotateButton(onClick = onClickRotate)
            }
            ReloadButton(onClick = onClickReload)
        }
    }
}

/**
 * 가로 화면 오른쪽 위 버튼 줄과 그 왼쪽의 상성표 창
 *
 * 숨기기 버튼을 누르면 버튼이 모두 사라지고, 열려 있던 상성표 창은 오른쪽 끝으로 붙음
 */
@Composable
private fun LandscapeControls(
    uiState: PokeRogueUiState,
    modifier: Modifier = Modifier,
    onClickReload: () -> Unit,
    onClickRotate: () -> Unit,
    onClickMatchUp: () -> Unit,
    onClickHide: () -> Unit,
    onClickType: (PokeType) -> Unit,
) {
    val isButtonShowing = uiState.isLandscapeButtonShowing
    Row(
        modifier = modifier.padding(top = BUTTON_MARGIN, end = BUTTON_MARGIN),
        horizontalArrangement = Arrangement.spacedBy(BUTTON_MARGIN),
    ) {
        AnimatedVisibility(visible = uiState.isMatchUpOpen) {
            MatchUpPanel(
                uiState = uiState,
                onClickType = onClickType,
            )
        }
        AnimatedVisibility(visible = isButtonShowing) {
            GameIconButton(
                iconRes = if (uiState.isMatchUpOpen) R.drawable.pkrg_ic_close else R.drawable.ic_menu,
                contentDescription = stringResource(
                    if (uiState.isMatchUpOpen) R.string.poke_rogue_close_match_up else R.string.poke_rogue_open_match_up
                ),
                onClick = onClickMatchUp,
                modifier = Modifier.testTag(PokeRogueTestTags.MATCH_UP_BUTTON),
            )
        }
        AnimatedVisibility(visible = isButtonShowing && !uiState.isStarted) {
            RotateButton(onClick = onClickRotate)
        }
        AnimatedVisibility(visible = isButtonShowing) {
            ReloadButton(onClick = onClickReload)
        }
        AnimatedVisibility(visible = isButtonShowing) {
            GameIconButton(
                iconRes = CoreR.drawable.ic_invisible,
                contentDescription = stringResource(R.string.poke_rogue_hide_button),
                onClick = onClickHide,
                modifier = Modifier.testTag(PokeRogueTestTags.HIDE_BUTTON),
            )
        }
    }
}

/** 가로 화면에서 게임 위에 띄우는 상성표 창 */
@Composable
private fun MatchUpPanel(
    uiState: PokeRogueUiState,
    onClickType: (PokeType) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 500.dp, height = 290.dp)
            .testTag(PokeRogueTestTags.MATCH_UP_CONTAINER)
            // 테두리는 창 가장자리에서 1dp 안쪽, 상성표는 가장자리에서 5dp 안쪽
            .padding(1.dp)
            .background(AppColors.ScreenBackground, AppShapes.OverlayPanel)
            .border(1.dp, AppColors.OverlayPanelBorder, AppShapes.OverlayPanel)
            .padding(4.dp),
    ) {
        MatchUp(
            uiState = uiState,
            modifier = Modifier.fillMaxSize(),
            onClickType = onClickType,
        )
    }
}

/**
 * 타입 상성표
 *
 * 위쪽 150dp 줄은 왼쪽부터 고른 타입으로 공격할 때의 방어 타입, 고른 타입, 고른 타입을 공격하는 타입 순으로 표시하고 화살표는 공격 방향.
 * 아래는 18개 타입을 9칸 2줄로 고르는 버튼
 */
@Composable
private fun MatchUp(
    uiState: PokeRogueUiState,
    modifier: Modifier = Modifier,
    onClickType: (PokeType) -> Unit,
) {
    Column(
        modifier = modifier.testTag(PokeRogueTestTags.MATCH_UP),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .height(150.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DefenceMatchUp(
                defenceDamageList = uiState.defenceDamageList,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            MatchUpArrow()
            SelectedTypes(
                selectedTypes = uiState.selectedTypes,
                onClickType = onClickType,
            )
            MatchUpArrow()
            AttackMatchUp(
                attackDamageList = uiState.attackDamageList,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
        TypeSelectGrid(onClickType = onClickType)
    }
}

/**
 * 고른 타입마다 그 타입으로 공격할 때의 배율별 방어 타입
 *
 * 고른 타입마다 높이를 똑같이 나눠 그 안 가운데에 두고, 넘치면 그 안에서 스크롤
 */
@Composable
private fun DefenceMatchUp(
    defenceDamageList: List<DamageListUiState>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        defenceDamageList.forEach { damageList ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    damageList.damageList.forEach { damage ->
                        DamageRow(
                            damage = damage,
                            isLabelAtEnd = true,
                            modifier = Modifier.testTag(
                                PokeRogueTestTags.defenceDamageRow(damageList.type, damage.damage)
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 고른 타입을 공격할 때의 배율별 공격 타입(세로 가운데, 넘치면 스크롤) */
@Composable
private fun AttackMatchUp(
    attackDamageList: List<DamageUiState>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            attackDamageList.forEach { damage ->
                DamageRow(
                    damage = damage,
                    isLabelAtEnd = false,
                    modifier = Modifier.testTag(PokeRogueTestTags.attackDamageRow(damage.damage)),
                )
            }
        }
    }
}

/**
 * 배율 라벨과 그 배율의 타입 아이콘 한 줄
 *
 * 라벨이 오른쪽([isLabelAtEnd])이면 아이콘을 라벨 쪽(오른쪽)에 붙이고, 넘치면 가로 스크롤
 */
@Composable
private fun DamageRow(
    damage: DamageUiState,
    isLabelAtEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(25.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isLabelAtEnd) {
            DamageLabel(damage.damage)
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = if (isLabelAtEnd) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            // 오른쪽에 붙인 줄은 처음에 끝(라벨 쪽)이 보이도록 반대 방향 스크롤
            Row(modifier = Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = isLabelAtEnd)) {
                damage.typeList.forEach { type ->
                    Image(
                        painter = painterResource(type.iconRes),
                        contentDescription = type.name,
                        modifier = Modifier
                            .padding(1.dp)
                            .size(23.dp),
                    )
                }
            }
        }
        if (isLabelAtEnd) {
            DamageLabel(damage.damage)
        }
    }
}

/** 배율 라벨(x2, x0.5 등) */
@Composable
private fun DamageLabel(damage: Damage) {
    Text(
        text = damage.label,
        modifier = Modifier.width(35.dp),
        style = AppTypography.BrightBody,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}

/** 상성표의 공격 방향 화살표 */
@Composable
private fun MatchUpArrow() {
    Image(
        painter = painterResource(R.drawable.ic_arrow_left),
        contentDescription = null,
        modifier = Modifier.size(25.dp),
    )
}

/** 상성표 가운데 고른 타입(누르면 선택 해제) */
@Composable
private fun SelectedTypes(
    selectedTypes: List<PokeType>,
    onClickType: (PokeType) -> Unit,
) {
    Column(modifier = Modifier.width(50.dp)) {
        selectedTypes.forEach { type ->
            TypeButton(
                type = type,
                onClick = { onClickType(type) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(PokeRogueTestTags.selectedTypeItem(type)),
            )
        }
    }
}

/** 18개 타입을 9칸씩 나눈 타입 고르기 버튼 */
@Composable
private fun TypeSelectGrid(onClickType: (PokeType) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        PokeType.entries.chunked(TYPE_SELECT_COLUMN_COUNT).forEach { rowTypes ->
            Row(modifier = Modifier.fillMaxWidth()) {
                rowTypes.forEach { type ->
                    TypeButton(
                        type = type,
                        onClick = { onClickType(type) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag(PokeRogueTestTags.typeSelectItem(type)),
                    )
                }
            }
        }
    }
}

/** 정사각형 타입 아이콘 버튼 */
@Composable
private fun TypeButton(
    type: PokeType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(type.iconRes),
        contentDescription = type.name,
        modifier = modifier
            .aspectRatio(1f)
            .padding(1.dp)
            .clip(AppShapes.Container)
            .clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun RotateButton(onClick: () -> Unit) {
    GameIconButton(
        iconRes = R.drawable.ic_screen_rotate,
        contentDescription = stringResource(R.string.poke_rogue_rotate),
        onClick = onClick,
        modifier = Modifier.testTag(PokeRogueTestTags.ROTATE_BUTTON),
    )
}

@Composable
private fun ReloadButton(onClick: () -> Unit) {
    GameIconButton(
        iconRes = R.drawable.ic_refresh,
        contentDescription = stringResource(R.string.poke_rogue_reload),
        onClick = onClick,
        modifier = Modifier.testTag(PokeRogueTestTags.RELOAD_BUTTON),
    )
}

/** 게임 화면 위에 겹쳐 두는 배경 없는 아이콘 버튼 */
@Composable
private fun GameIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    iconPadding: Dp = 5.dp,
) {
    Image(
        painter = painterResource(iconRes),
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .clip(AppShapes.Container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(iconPadding),
    )
}

/** 상성표 타입 고르기 버튼 한 줄 칸 수 */
private const val TYPE_SELECT_COLUMN_COUNT = 9

/** 오른쪽 위 버튼의 화면 가장자리·버튼 사이 간격 */
private val BUTTON_MARGIN = 15.dp
