package com.black.feature.tvremote.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.black.core.bluetooth.HidRemoteState
import com.black.core.ui.component.ActionButton
import com.black.core.ui.component.NavigationChevron
import com.black.core.ui.component.PermissionStatusRow
import com.black.core.ui.component.SectionHeader
import com.black.core.ui.component.StatusRow
import com.black.core.ui.component.TOOL_TOP_BAR_HEIGHT
import com.black.core.ui.component.ToolScreenScaffold
import com.black.core.ui.component.TopBarIconButton
import com.black.core.ui.component.containerBox
import com.black.core.ui.component.keyPressHaptics
import com.black.core.ui.component.rememberKeyPressHaptics
import com.black.core.ui.theme.AppColors
import com.black.core.ui.theme.AppTypography
import com.black.core.util.PermissionHelper
import com.black.core.viewmodel.CollectEvents
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.model.TvRemoteSupport

/**
 * [TvRemoteScreen] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 상수로 공유.
 * 계측 테스트가 app 모듈 androidTest에 있어 internal 대신 public
 */
object TvRemoteTestTags {
    const val TITLE = "tv_remote_title"
    const val SETTINGS_BUTTON = "tv_remote_settings_button"
    const val PERMISSION_ROW = "tv_remote_permission_row"
    const val BLUETOOTH_ROW = "tv_remote_bluetooth_row"
    const val SUPPORT_ROW = "tv_remote_support_row"
    const val CONNECTION_ROW = "tv_remote_connection_row"
    const val BATTERY_ROW = "tv_remote_battery_row"
    const val UNSUPPORTED_MESSAGE = "tv_remote_unsupported_message"
    const val PAIR_BUTTON = "tv_remote_pair_button"
    const val NO_PAIRED_DEVICES = "tv_remote_no_paired_devices"

    /** 뒤에 기기 주소를 붙인 페어링 기기 행 */
    const val DEVICE_ROW_PREFIX = "tv_remote_device_"

    /** 뒤에 [TvRemoteButton.broadcastName]을 붙인 리모컨 버튼 */
    const val BUTTON_PREFIX = "tv_remote_button_"
    const val TOUCH_PAD = "tv_remote_touch_pad"

    /** 리모컨 위 연결 상태 줄(설정의 연결 행은 [CONNECTION_ROW]) */
    const val CONNECTION_STATUS = "tv_remote_connection_status"
}

/** 리모컨 너비 상한, 태블릿에서도 한 손 리모컨 비율 유지 */
private val REMOTE_MAX_WIDTH = 400.dp

/** 리모컨 위 연결 상태 줄 높이, 눌러 연결할 수 있을 때의 Android 권장 최소 터치 높이 */
private val CONNECTION_STATUS_HEIGHT = 48.dp

/** 연결 상태 점 지름 */
private val CONNECTION_DOT_SIZE = 8.dp

/** 리모컨 너비 하한, 높이가 낮은 창(분할 화면 등)에서는 버튼이 너무 작아지지 않게 이 너비를 지키고 스크롤 */
private val REMOTE_MIN_WIDTH = 240.dp

// 아래 크기·간격은 모두 리모컨 너비 대비 비율, 화면 크기가 달라도 같은 모양으로 커지고 줄어들게 함

/** 원형 버튼 지름 */
private const val ROUND_KEY_FRACTION = 0.2f

/** 전원 양옆 켜기·끄기 버튼 지름 */
private const val SMALL_KEY_FRACTION = 0.16f

/** 볼륨 크게·작게 각각의 높이, 너비는 원형 버튼 지름과 같아 위 메뉴·뒤로·홈 줄과 세로로 맞춤 */
private const val VOLUME_KEY_HEIGHT_FRACTION = 0.19f

/** 터치 패드 지름, 리모컨 너비를 모두 씀 */
private const val TOUCH_PAD_FRACTION = 1f

/** 줄 사이 간격과 리모컨 위아래 여백 */
private const val ROW_GAP_FRACTION = 0.05f
private const val VERTICAL_PADDING_FRACTION = 0.025f

/** 전원 줄, 메뉴·뒤로·홈 줄과 볼륨 줄의 버튼 사이 간격 */
private const val POWER_ROW_SPACING_FRACTION = 0.08f
private const val KEY_ROW_SPACING_FRACTION = 0.1f

/**
 * 리모컨 전체 높이의 너비 대비 비율
 *
 * 위에서부터 여백, 전원 줄, 터치 패드, 메뉴·뒤로·홈 줄, 볼륨 두 칸(양옆 음소거·재생), 여백을 더한 값.
 * [RemoteControl]의 줄 구성을 바꾸면 함께 맞춰야 화면 높이에 맞춘 너비 계산이 어긋나지 않음.
 */
private const val REMOTE_HEIGHT_FRACTION = VERTICAL_PADDING_FRACTION * 2 +
    ROUND_KEY_FRACTION + ROW_GAP_FRACTION +
    TOUCH_PAD_FRACTION + ROW_GAP_FRACTION +
    ROUND_KEY_FRACTION + ROW_GAP_FRACTION +
    VOLUME_KEY_HEIGHT_FRACTION * 2

/** 버튼 아이콘 크기의 버튼 크기 대비 비율, 켜기·끄기 버튼은 [SMALL_ICON_RATIO] */
private const val KEY_ICON_RATIO = 0.42f
private const val SMALL_ICON_RATIO = 0.4f

/** 누르고 있는 동안 버튼 크기 비율 */
private const val PRESSED_SCALE = 0.94f

/** TV 리모컨 화면 */
@Composable
fun TvRemoteScreen(
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TvRemoteViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 근처 기기 권한 요청, 거부되면 다시 묻지 않는 경우를 위해 앱 정보 화면으로 이동
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.any { !it }) {
            PermissionHelper.showAppDetailsSettings(context)
        }
        viewModel.refreshStatus()
    }

    // 설정 화면에서 돌아오면 권한·블루투스·페어링 목록 다시 조회
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshStatus()
    }

    // 일회성 이벤트 처리
    viewModel.CollectEvents { event ->
        when (event) {
            is TvRemoteViewModel.EventShowToast -> {
                Toast.makeText(context, event.messageResId, Toast.LENGTH_SHORT).show()
            }
            TvRemoteViewModel.EventOpenBluetoothSettings -> {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            else -> Unit
        }
    }

    TvRemoteContent(
        uiState = uiState,
        modifier = modifier,
        onNavigateUp = onNavigateUp,
        onToggleSettings = viewModel::toggleSettings,
        onClickPermission = { permissionLauncher.launch(TvRemoteSystemControl.requiredPermissions) },
        onClickBluetooth = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        onClickBatteryOptimization = { PermissionHelper.showIgnoreBatteryOptimizationSettings(context) },
        onConnect = viewModel::connect,
        onSelectDevice = viewModel::selectTarget,
        onPair = viewModel::pair,
        onPress = viewModel::press,
        onLongPress = viewModel::pinShortcut,
        onHold = viewModel::hold,
        onRelease = viewModel::release,
    )
}

/**
 * TV 리모컨 화면 콘텐츠
 *
 * 권한·블루투스·HID 지원 여부가 기기 상태로 갈려 Screen으로는 한 분기만 실행되므로, 계측 테스트가 [uiState]를 주입해 분기마다 검증하도록 공개.
 * 계측 테스트가 app 모듈 androidTest에 있어 internal 대신 public
 */
@Composable
fun TvRemoteContent(
    uiState: TvRemoteUiState,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit,
    onToggleSettings: () -> Unit,
    onClickPermission: () -> Unit,
    onClickBluetooth: () -> Unit,
    onClickBatteryOptimization: () -> Unit,
    onConnect: () -> Unit,
    onSelectDevice: (PairedDevice) -> Unit,
    onPair: () -> Unit,
    onPress: (TvRemoteButton) -> Unit,
    onLongPress: (TvRemoteButton) -> Unit,
    onHold: (TvRemoteButton) -> Unit,
    onRelease: (TvRemoteButton) -> Unit,
) {
    // 리모컨을 스크롤 없이 한 화면에 담도록 상단 바와 연결 상태 줄 아래 높이를 잼, ToolScreenScaffold가 상태 표시줄 여백과 상단 바를 위에 두는 구성과 맞춤
    BoxWithConstraints(modifier = modifier) {
        val remoteAvailableHeight = maxHeight - WindowInsets.statusBars.asPaddingValues().calculateTopPadding() -
            TOOL_TOP_BAR_HEIGHT - CONNECTION_STATUS_HEIGHT
        ToolScreenScaffold(
            title = stringResource(R.string.fragment_name_tv_remote),
            onNavigateUp = onNavigateUp,
            modifier = Modifier.fillMaxSize(),
            titleModifier = Modifier.testTag(TvRemoteTestTags.TITLE),
            actions = {
                TopBarIconButton(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.tv_remote_settings),
                    onClick = onToggleSettings,
                    modifier = Modifier.testTag(TvRemoteTestTags.SETTINGS_BUTTON),
                )
            },
        ) {
            // 설정을 읽기 전에는 settingsExpanded가 기본값 false라 대상 기기가 없는데 설정이 접혀 보이지 않도록 읽은 뒤에만 본문을 그림
            if (!uiState.settingsLoaded) {
                return@ToolScreenScaffold
            }
            if (uiState.settingsExpanded) {
                ConnectionSettings(
                    uiState = uiState,
                    onClickPermission = onClickPermission,
                    onClickBluetooth = onClickBluetooth,
                    onClickBatteryOptimization = onClickBatteryOptimization,
                    onConnect = onConnect,
                    onSelectDevice = onSelectDevice,
                    onPair = onPair,
                )
            }

            // 지원하지 않는 기기는 리모컨 대신 안내 문구 표시
            if (uiState.support == TvRemoteSupport.UNSUPPORTED) {
                Text(
                    text = stringResource(R.string.tv_remote_unsupported_message),
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .testTag(TvRemoteTestTags.UNSUPPORTED_MESSAGE),
                    style = AppTypography.Body,
                )
                return@ToolScreenScaffold
            }

            // 리모컨, 연결 설정을 펼쳤을 때만 구획 제목으로 구분
            if (uiState.settingsExpanded) {
                SectionHeader(title = stringResource(R.string.tv_remote_section_remote))
            }
            ConnectionStatus(
                connectionState = uiState.connectionState,
                targetName = uiState.targetName,
                onConnect = if (uiState.connectable) onConnect else null,
            )
            RemoteControl(
                availableHeight = remoteAvailableHeight,
                enabled = uiState.remoteEnabled,
                onPress = onPress,
                onLongPress = onLongPress,
                onHold = onHold,
                onRelease = onRelease,
            )
        }
    }
}

/**
 * 미박스 리모컨(XMRM-006) 배치를 따른 리모컨
 *
 * 위에서부터 전원, 원형 터치 패드(방향 패드 자리), 메뉴·뒤로·홈, 세로 볼륨 버튼.
 * 미박스에 없는 켜기·끄기는 전원 양옆에, 음소거·재생은 볼륨 버튼 양옆에 둠.
 * 미박스의 앱 바로가기 알약 줄을 없애고 그 높이를 터치 패드에 씀.
 * 리모컨 너비를 화면 너비와 [availableHeight] 중 좁은 쪽에 맞추고 모든 크기를 그 너비 대비 비율로 정해, 연결 설정을 접으면 스크롤 없이 한 화면에 들어감.
 */
@Composable
private fun RemoteControl(
    availableHeight: Dp,
    enabled: Boolean,
    onPress: (TvRemoteButton) -> Unit,
    onLongPress: (TvRemoteButton) -> Unit,
    onHold: (TvRemoteButton) -> Unit,
    onRelease: (TvRemoteButton) -> Unit,
) {
    // 모든 버튼에 같은 활성 여부와 입력 콜백 전달
    @Composable
    fun Key(
        button: TvRemoteButton,
        @DrawableRes iconResId: Int,
        modifier: Modifier,
        iconSize: Dp,
        shape: Shape = CircleShape,
        iconTint: Color = AppColors.Icon,
    ) {
        RemoteKey(button, iconResId, enabled, onPress, onLongPress, modifier, shape, iconSize, iconTint)
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // 화면 너비, 상한, 높이에 맞는 너비 중 가장 좁은 값, 높이에 맞춘 너비가 하한보다 작으면 하한을 쓰고 스크롤
        val heightLimitedWidth = max(REMOTE_MIN_WIDTH, min(REMOTE_MAX_WIDTH, availableHeight / REMOTE_HEIGHT_FRACTION))
        val remoteWidth = min(maxWidth, heightLimitedWidth)
        val rowGap = remoteWidth * ROW_GAP_FRACTION
        val roundKeySize = remoteWidth * ROUND_KEY_FRACTION
        val roundKey = Modifier.size(roundKeySize)
        val roundIcon = roundKeySize * KEY_ICON_RATIO
        val smallKeySize = remoteWidth * SMALL_KEY_FRACTION
        val smallKey = Modifier.size(smallKeySize)
        val smallIcon = smallKeySize * SMALL_ICON_RATIO
        Column(
            modifier = Modifier
                .width(remoteWidth)
                .padding(vertical = remoteWidth * VERTICAL_PADDING_FRACTION),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 전원 줄
            Row(
                horizontalArrangement = Arrangement.spacedBy(remoteWidth * POWER_ROW_SPACING_FRACTION),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Key(TvRemoteButton.WAKE_UP, R.drawable.ic_tv_remote_wake_up, smallKey, smallIcon)
                Key(TvRemoteButton.POWER, R.drawable.ic_tv_remote_power, roundKey, roundIcon, iconTint = AppColors.PowerButton)
                Key(TvRemoteButton.SLEEP, R.drawable.ic_tv_remote_sleep, smallKey, smallIcon)
            }

            // 방향 패드 자리의 원형 터치 패드
            TvRemoteTouchPad(
                enabled = enabled,
                onTap = onPress,
                onHold = onHold,
                onRelease = onRelease,
                modifier = Modifier
                    .padding(top = rowGap)
                    .size(remoteWidth * TOUCH_PAD_FRACTION)
                    .testTag(TvRemoteTestTags.TOUCH_PAD),
            )

            // 메뉴·뒤로·홈 줄
            val keyRowSpacing = Arrangement.spacedBy(remoteWidth * KEY_ROW_SPACING_FRACTION)
            Row(
                modifier = Modifier.padding(top = rowGap),
                horizontalArrangement = keyRowSpacing,
            ) {
                Key(TvRemoteButton.MENU, R.drawable.ic_tv_remote_menu, roundKey, roundIcon)
                Key(TvRemoteButton.BACK, R.drawable.ic_arrow_back, roundKey, roundIcon)
                Key(TvRemoteButton.HOME, R.drawable.ic_tv_remote_home, roundKey, roundIcon)
            }

            // 위아래로 이어 붙인 볼륨 크게·작게와 양옆 음소거·재생, 메뉴·뒤로·홈과 같은 열에 놓임
            val volumeKey = Modifier.size(roundKeySize, remoteWidth * VOLUME_KEY_HEIGHT_FRACTION)
            Row(
                modifier = Modifier.padding(top = rowGap),
                horizontalArrangement = keyRowSpacing,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Key(TvRemoteButton.MUTE, R.drawable.ic_tv_remote_mute, roundKey, roundIcon)
                Column {
                    Key(TvRemoteButton.VOLUME_UP, R.drawable.ic_add, volumeKey, roundIcon, RoundedCornerShape(topStartPercent = 50, topEndPercent = 50))
                    Key(TvRemoteButton.VOLUME_DOWN, R.drawable.ic_remove, volumeKey, roundIcon, RoundedCornerShape(bottomStartPercent = 50, bottomEndPercent = 50))
                }
                Key(TvRemoteButton.PLAY_PAUSE, R.drawable.ic_tv_remote_play_pause, roundKey, roundIcon)
            }
        }
    }
}

/**
 * 리모컨 위 대상 기기 이름과 연결 상태 줄
 *
 * 연결 설정을 접어도 연결 여부가 보이도록 리모컨 바로 위에 둠.
 * [onConnect]가 있으면 [StatusRow]의 조치가 필요한 상태값처럼 상자 버튼(상태 + 꺾쇠)으로 그리고 그 상자를 눌러 연결.
 * 기기 이름이 길면 꺾쇠 자리를 남기고 문구를 말줄임.
 */
@Composable
private fun ConnectionStatus(
    connectionState: HidRemoteState,
    targetName: String?,
    onConnect: (() -> Unit)?,
) {
    val stateLabel = stringResource(tvRemoteConnectionLabelResId(connectionState))
    val text = if (targetName.isNullOrEmpty()) stateLabel else stringResource(R.string.tv_remote_connection_status, targetName, stateLabel)
    val actionable = onConnect != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CONNECTION_STATUS_HEIGHT),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 꺾쇠 벡터 오른쪽의 빈 여백(약 6dp)을 감안해 버튼일 때 끝 여백을 줄임
        Row(
            modifier = Modifier
                .testTag(TvRemoteTestTags.CONNECTION_STATUS)
                .then(
                    if (onConnect == null) {
                        Modifier
                    } else {
                        // 줄이 아니라 보이는 상자만 눌리고 리플도 상자 모서리 안에만 그리도록 상자에 clip과 클릭을 둠
                        Modifier
                            .containerBox(clip = true)
                            .clickable(role = Role.Button, onClick = onConnect)
                    },
                )
                // 상태 점과 문구를 한 노드로 읽고 검증하도록 병합
                .semantics(mergeDescendants = true) {}
                .padding(start = 12.dp, end = if (actionable) 6.dp else 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConnectionDot(connectionState)
            Text(
                text = text,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 8.dp),
                style = if (actionable) AppTypography.StatusActionValue else AppTypography.StatusValue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (actionable) {
                NavigationChevron(size = 18.dp, tint = AppColors.Icon)
            }
        }
    }
}

/**
 * 연결 상태 점
 *
 * 무채색 체계에 맞춰 색 대신 밝기와 모양으로 구분(연결됨 흰 점, 연결 중 회색 점, 연결 안 됨 회색 테두리 원).
 * 상태는 옆 문구가 읽으므로 스크린 리더 설명을 두지 않음.
 */
@Composable
private fun ConnectionDot(state: HidRemoteState) {
    val dot = Modifier.size(CONNECTION_DOT_SIZE)
    Box(
        modifier = when (state) {
            HidRemoteState.CONNECTED -> dot.background(AppColors.Title, CircleShape)
            HidRemoteState.CONNECTING -> dot.background(AppColors.Caption, CircleShape)
            HidRemoteState.UNREGISTERED, HidRemoteState.REGISTERED -> dot.border(1.5.dp, AppColors.Caption, CircleShape)
        },
    )
}

/** 설명, 상태, 대상 기기 구획으로 이뤄진 연결 설정 */
@Composable
private fun ConnectionSettings(
    uiState: TvRemoteUiState,
    onClickPermission: () -> Unit,
    onClickBluetooth: () -> Unit,
    onClickBatteryOptimization: () -> Unit,
    onConnect: () -> Unit,
    onSelectDevice: (PairedDevice) -> Unit,
    onPair: () -> Unit,
) {
    Text(
        text = stringResource(R.string.tv_remote_description),
        style = AppTypography.ParagraphCaption,
    )

    // 상태 섹션
    SectionHeader(title = stringResource(R.string.tv_remote_section_status))
    PermissionStatusRow(
        label = stringResource(R.string.tv_remote_permission),
        granted = uiState.permissionGranted,
        onClick = onClickPermission,
        modifier = Modifier.testTag(TvRemoteTestTags.PERMISSION_ROW),
    )
    StatusRow(
        label = stringResource(R.string.tv_remote_bluetooth),
        value = stringResource(if (uiState.bluetoothEnabled) R.string.tv_remote_bluetooth_on else R.string.tv_remote_bluetooth_off),
        onClick = if (uiState.bluetoothEnabled) null else onClickBluetooth,
        modifier = Modifier.testTag(TvRemoteTestTags.BLUETOOTH_ROW),
    )
    StatusRow(
        label = stringResource(R.string.tv_remote_support),
        value = stringResource(supportLabelResId(uiState.support)),
        onClick = null,
        modifier = Modifier.testTag(TvRemoteTestTags.SUPPORT_ROW),
    )
    StatusRow(
        label = stringResource(R.string.tv_remote_connection),
        value = stringResource(tvRemoteConnectionLabelResId(uiState.connectionState)),
        onClick = if (uiState.connectable) onConnect else null,
        modifier = Modifier.testTag(TvRemoteTestTags.CONNECTION_ROW),
    )
    PermissionStatusRow(
        label = stringResource(R.string.tv_remote_battery),
        granted = uiState.ignoringBatteryOptimizations,
        onClick = onClickBatteryOptimization,
        modifier = Modifier.testTag(TvRemoteTestTags.BATTERY_ROW),
    )

    // 지원하지 않는 기기는 기기 선택을 표시하지 않음
    if (uiState.support == TvRemoteSupport.UNSUPPORTED) {
        return
    }

    // 대상 기기 섹션
    SectionHeader(title = stringResource(R.string.tv_remote_section_device))
    if (uiState.pairedDevices.isEmpty()) {
        Text(
            text = stringResource(R.string.tv_remote_no_paired_devices),
            modifier = Modifier.testTag(TvRemoteTestTags.NO_PAIRED_DEVICES),
            style = AppTypography.ParagraphCaption,
        )
    }
    uiState.pairedDevices.forEach { device ->
        StatusRow(
            label = device.name,
            value = if (device.address == uiState.targetAddress) stringResource(R.string.tv_remote_device_selected) else "",
            onClick = { onSelectDevice(device) },
            modifier = Modifier.testTag(TvRemoteTestTags.DEVICE_ROW_PREFIX + device.address),
        )
    }
    ActionButton(
        text = stringResource(R.string.tv_remote_pair),
        onClick = onPair,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag(TvRemoteTestTags.PAIR_BUTTON),
        enabled = uiState.permissionGranted && uiState.bluetoothEnabled,
    )
}

/**
 * 누르면 전송, 길게 누르면 홈 화면 바로가기 고정을 요청하는 아이콘 버튼
 *
 * 하드웨어 리모컨처럼 손가락이 닿을 때와 뗄 때 짧게 진동하고, 누르고 있는 동안 배경을 밝히고 살짝 줄여 눌림을 표시.
 * 스크린 리더는 아이콘 설명으로 버튼 이름([TvRemoteButton.labelResId])을 읽음.
 */
@Composable
private fun RemoteKey(
    button: TvRemoteButton,
    @DrawableRes iconResId: Int,
    enabled: Boolean,
    onPress: (TvRemoteButton) -> Unit,
    onLongPress: (TvRemoteButton) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    iconSize: Dp,
    iconTint: Color = AppColors.Icon,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) PRESSED_SCALE else 1f, label = "remoteKeyScale")
    val haptics = rememberKeyPressHaptics()
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.4f)
            .containerBox(
                shape = shape,
                background = if (pressed) AppColors.ContainerPressed else AppColors.ContainerBackground,
                clip = true,
            )
            // 원 밖 모서리를 눌렀을 때 전송 없이 진동만 하지 않도록 clip 뒤에 둠
            .keyPressHaptics(haptics, enabled)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onLongClick = { onLongPress(button) },
                onClick = { onPress(button) },
            )
            .testTag(TvRemoteTestTags.BUTTON_PREFIX + button.broadcastName),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconResId),
            contentDescription = stringResource(button.labelResId),
            modifier = Modifier.size(iconSize),
            tint = iconTint,
        )
    }
}

private fun supportLabelResId(support: TvRemoteSupport): Int = when (support) {
    TvRemoteSupport.CHECKING -> R.string.tv_remote_support_checking
    TvRemoteSupport.SUPPORTED -> R.string.tv_remote_support_supported
    TvRemoteSupport.UNSUPPORTED -> R.string.tv_remote_support_unsupported
}
