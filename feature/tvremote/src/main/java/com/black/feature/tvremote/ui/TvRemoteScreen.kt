package com.black.feature.tvremote.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.black.core.bluetooth.HidRemoteState
import com.black.core.ui.component.ActionButton
import com.black.core.ui.component.PermissionStatusRow
import com.black.core.ui.component.SectionHeader
import com.black.core.ui.component.StatusRow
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
}

/** 리모컨 전체의 최대 너비, 태블릿에서도 한 손 리모컨 비율 유지 */
private val REMOTE_MAX_WIDTH = 340.dp

/** 원형 버튼 지름 */
private val ROUND_KEY_SIZE = 56.dp

/** 전원 양옆 켜기·끄기 버튼 지름 */
private val SMALL_KEY_SIZE = 48.dp

/** 버튼 아이콘 크기, 작은 버튼과 알약 버튼은 [SMALL_ICON_SIZE] */
private val KEY_ICON_SIZE = 24.dp
private val SMALL_ICON_SIZE = 20.dp

/** 알약 버튼(음소거·재생) 크기 */
private val PILL_KEY_WIDTH = 88.dp
private val PILL_KEY_HEIGHT = 44.dp

/** 볼륨 버튼 너비와 크게·작게 각각의 높이 */
private val VOLUME_KEY_WIDTH = 60.dp
private val VOLUME_KEY_HEIGHT = 64.dp

/** 터치 패드 지름의 리모컨 너비 대비 비율 */
private const val TOUCH_PAD_WIDTH_FRACTION = 0.75f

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
) {
    ToolScreenScaffold(
        title = stringResource(R.string.fragment_name_tv_remote),
        onNavigateUp = onNavigateUp,
        modifier = modifier,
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
        RemoteControl(
            enabled = uiState.remoteEnabled,
            onPress = onPress,
            onLongPress = onLongPress,
        )
    }
}

/**
 * 미박스 리모컨(XMRM-006) 배치를 따른 리모컨
 *
 * 위에서부터 전원, 원형 터치 패드(방향 패드 자리), 메뉴·뒤로·홈, 알약 버튼 두 개(넷플릭스·라이브 자리), 세로 볼륨 버튼.
 * 미박스에 없는 켜기·끄기는 전원 양옆에, 음소거·재생은 앱 바로가기 알약 자리에 둠.
 */
@Composable
private fun RemoteControl(
    enabled: Boolean,
    onPress: (TvRemoteButton) -> Unit,
    onLongPress: (TvRemoteButton) -> Unit,
) {
    // 모든 버튼에 같은 활성 여부와 입력 콜백 전달
    @Composable
    fun Key(
        button: TvRemoteButton,
        @DrawableRes iconResId: Int,
        modifier: Modifier,
        shape: Shape = CircleShape,
        iconSize: Dp = KEY_ICON_SIZE,
        iconTint: Color = AppColors.Icon,
    ) {
        RemoteKey(button, iconResId, enabled, onPress, onLongPress, modifier, shape, iconSize, iconTint)
    }

    val roundKey = Modifier.size(ROUND_KEY_SIZE)
    val smallKey = Modifier.size(SMALL_KEY_SIZE)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = REMOTE_MAX_WIDTH)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 전원 줄
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Key(TvRemoteButton.WAKE_UP, R.drawable.ic_tv_remote_wake_up, smallKey, iconSize = SMALL_ICON_SIZE)
                Key(TvRemoteButton.POWER, R.drawable.ic_tv_remote_power, roundKey, iconTint = AppColors.PowerButton)
                Key(TvRemoteButton.SLEEP, R.drawable.ic_tv_remote_sleep, smallKey, iconSize = SMALL_ICON_SIZE)
            }

            // 방향 패드 자리의 원형 터치 패드
            TvRemoteTouchPad(
                enabled = enabled,
                onInput = onPress,
                modifier = Modifier
                    .padding(top = 28.dp)
                    .fillMaxWidth(TOUCH_PAD_WIDTH_FRACTION)
                    .aspectRatio(1f)
                    .testTag(TvRemoteTestTags.TOUCH_PAD),
            )

            // 메뉴·뒤로·홈 줄
            Row(
                modifier = Modifier.padding(top = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Key(TvRemoteButton.MENU, R.drawable.ic_tv_remote_menu, roundKey)
                Key(TvRemoteButton.BACK, R.drawable.ic_arrow_back, roundKey)
                Key(TvRemoteButton.HOME, R.drawable.ic_tv_remote_home, roundKey)
            }

            // 음소거·재생 알약 줄
            val pillKey = Modifier.size(PILL_KEY_WIDTH, PILL_KEY_HEIGHT)
            val pillShape = RoundedCornerShape(percent = 50)
            Row(
                modifier = Modifier.padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Key(TvRemoteButton.MUTE, R.drawable.ic_tv_remote_mute, pillKey, pillShape, SMALL_ICON_SIZE)
                Key(TvRemoteButton.PLAY_PAUSE, R.drawable.ic_tv_remote_play_pause, pillKey, pillShape, SMALL_ICON_SIZE)
            }

            // 위아래로 이어 붙인 볼륨 크게·작게
            val volumeKey = Modifier.size(VOLUME_KEY_WIDTH, VOLUME_KEY_HEIGHT)
            Column(modifier = Modifier.padding(top = 24.dp)) {
                Key(TvRemoteButton.VOLUME_UP, R.drawable.ic_add, volumeKey, RoundedCornerShape(topStartPercent = 50, topEndPercent = 50))
                Key(TvRemoteButton.VOLUME_DOWN, R.drawable.ic_remove, volumeKey, RoundedCornerShape(bottomStartPercent = 50, bottomEndPercent = 50))
            }
        }
    }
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
        value = stringResource(connectionLabelResId(uiState.connectionState)),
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
    iconSize: Dp = KEY_ICON_SIZE,
    iconTint: Color = AppColors.Icon,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) PRESSED_SCALE else 1f, label = "remoteKeyScale")
    val haptics = rememberKeyPressHaptics()
    Box(
        modifier = modifier
            .keyPressHaptics(haptics, enabled)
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

private fun connectionLabelResId(state: HidRemoteState): Int = when (state) {
    HidRemoteState.UNREGISTERED, HidRemoteState.REGISTERED -> R.string.tv_remote_connection_disconnected
    HidRemoteState.CONNECTING -> R.string.tv_remote_connection_connecting
    HidRemoteState.CONNECTED -> R.string.tv_remote_connection_connected
}
