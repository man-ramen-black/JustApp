package com.black.feature.tvremote.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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

/** 터치 패드 위 버튼 줄 */
private val TOP_BUTTONS = listOf(TvRemoteButton.POWER, TvRemoteButton.WAKE_UP, TvRemoteButton.SLEEP)

/** 터치 패드 아래 버튼 줄 */
private val BOTTOM_BUTTON_ROWS = listOf(
    listOf(TvRemoteButton.BACK, TvRemoteButton.HOME, TvRemoteButton.MENU),
    listOf(TvRemoteButton.VOLUME_DOWN, TvRemoteButton.MUTE, TvRemoteButton.VOLUME_UP),
    listOf(TvRemoteButton.PLAY_PAUSE),
)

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
        RemoteButtonRow(TOP_BUTTONS, uiState.remoteEnabled, onPress, onLongPress)
        TvRemoteTouchPad(
            enabled = uiState.remoteEnabled,
            onInput = onPress,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .height(220.dp)
                .testTag(TvRemoteTestTags.TOUCH_PAD),
        )
        BOTTOM_BUTTON_ROWS.forEach { buttons ->
            RemoteButtonRow(buttons, uiState.remoteEnabled, onPress, onLongPress)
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

/** 같은 너비로 나눈 리모컨 버튼 한 줄 */
@Composable
private fun RemoteButtonRow(
    buttons: List<TvRemoteButton>,
    enabled: Boolean,
    onPress: (TvRemoteButton) -> Unit,
    onLongPress: (TvRemoteButton) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        buttons.forEach { button ->
            RemoteButton(
                button = button,
                enabled = enabled,
                onPress = onPress,
                onLongPress = onLongPress,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 누르면 전송, 길게 누르면 홈 화면 바로가기 고정 요청 */
@Composable
private fun RemoteButton(
    button: TvRemoteButton,
    enabled: Boolean,
    onPress: (TvRemoteButton) -> Unit,
    onLongPress: (TvRemoteButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .background(AppColors.ContainerBackground, shape)
            .border(1.dp, AppColors.ContainerBorder, shape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClick = { onLongPress(button) },
                onClick = { onPress(button) },
            )
            .testTag(TvRemoteTestTags.BUTTON_PREFIX + button.broadcastName),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = stringResource(button.labelResId), style = AppTypography.Body)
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
