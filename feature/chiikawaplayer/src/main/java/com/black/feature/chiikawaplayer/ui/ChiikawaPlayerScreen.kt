package com.black.feature.chiikawaplayer.ui

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.black.core.ui.component.AppTextFieldDefaults
import com.black.core.ui.component.PermissionStatusRow
import com.black.core.ui.component.SectionHeader
import com.black.core.ui.component.SwitchRow
import com.black.core.ui.component.ToolScreenScaffold
import com.black.core.ui.theme.AppTypography
import com.black.core.util.PermissionHelper
import com.black.core.viewmodel.CollectEvents
import com.black.feature.chiikawaplayer.R

/**
 * [ChiikawaPlayerScreen] 요소의 testTag
 *
 * 화면과 계측 테스트가 같은 값을 쓰도록 상수로 공유.
 * 계측 테스트가 app 모듈 androidTest에 있어 internal 대신 public
 */
object ChiikawaPlayerTestTags {
    const val TITLE = "chiikawa_player_title"
    const val DESCRIPTION = "chiikawa_player_description"
    const val ENABLED_SWITCH = "chiikawa_player_enabled_switch"
    const val ENDING_SECONDS_INPUT = "chiikawa_player_ending_seconds_input"
    const val NOTIFICATION_LISTENER_STATUS = "chiikawa_player_notification_listener_status"
}

/** 치이카와 자동재생 화면 */
@Composable
fun ChiikawaPlayerScreen(
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChiikawaPlayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 설정 앱에서 알림 접근을 바꾸고 돌아온 경우의 상태 갱신
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshStatus()
    }

    // 일회성 이벤트 처리
    viewModel.CollectEvents { event ->
        when (event) {
            is ChiikawaPlayerViewModel.EventOpenNotificationListenerSettings -> {
                PermissionHelper.showNotificationListenerSettings(context)
            }
            is ChiikawaPlayerViewModel.EventShowToast -> {
                Toast.makeText(context, event.messageResId, Toast.LENGTH_SHORT).show()
            }
            else -> Unit
        }
    }

    ChiikawaPlayerContent(
        uiState = uiState,
        modifier = modifier,
        onNavigateUp = onNavigateUp,
        onEnabledChange = viewModel::setEnabled,
        onEndingSecondsChange = viewModel::updateEndingSecondsInput,
        onClickNotificationListener = viewModel::openNotificationListenerSettings,
    )
}

/**
 * 치이카와 자동재생 화면 콘텐츠
 *
 * [uiState]와 콜백만 받는 렌더링 전용.
 * 계측 테스트가 기기의 권한 상태와 무관하게 상태를 주입해 분기마다 검증하도록 공개.
 * 계측 테스트가 app 모듈 androidTest에 있어 internal 대신 public
 */
@Composable
fun ChiikawaPlayerContent(
    uiState: ChiikawaPlayerUiState,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onEndingSecondsChange: (String) -> Unit,
    onClickNotificationListener: () -> Unit,
) {
    ToolScreenScaffold(
        title = stringResource(R.string.fragment_name_chiikawa_player),
        onNavigateUp = onNavigateUp,
        modifier = modifier,
        titleModifier = Modifier.testTag(ChiikawaPlayerTestTags.TITLE),
    ) {
        Text(
            text = stringResource(R.string.chiikawa_player_description),
            modifier = Modifier.testTag(ChiikawaPlayerTestTags.DESCRIPTION),
            style = AppTypography.ParagraphCaption,
        )

        // 설정 섹션
        SectionHeader(title = stringResource(R.string.chiikawa_player_section_settings))
        SwitchRow(
            label = stringResource(R.string.chiikawa_player_enabled),
            checked = uiState.enabled,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.testTag(ChiikawaPlayerTestTags.ENABLED_SWITCH),
            enabled = uiState.settingsLoaded,
        )
        OutlinedTextField(
            value = uiState.endingSecondsInput,
            onValueChange = onEndingSecondsChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag(ChiikawaPlayerTestTags.ENDING_SECONDS_INPUT),
            enabled = uiState.settingsLoaded,
            label = {
                Text(text = stringResource(R.string.chiikawa_player_ending_seconds), style = AppTypography.Caption)
            },
            supportingText = {
                if (uiState.endingSecondsError) {
                    Text(
                        text = stringResource(R.string.chiikawa_player_ending_seconds_error),
                        style = AppTextFieldDefaults.ErrorMessageTextStyle,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.chiikawa_player_ending_seconds_supporting),
                        style = AppTypography.Caption,
                    )
                }
            },
            isError = uiState.endingSecondsError,
            textStyle = AppTextFieldDefaults.InputTextStyle,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            singleLine = true,
            colors = AppTextFieldDefaults.colors(),
        )

        // 권한 섹션
        SectionHeader(title = stringResource(R.string.chiikawa_player_section_permission))
        PermissionStatusRow(
            label = stringResource(R.string.chiikawa_player_notification_listener),
            granted = uiState.notificationListenerEnabled,
            onClick = onClickNotificationListener,
            modifier = Modifier.testTag(ChiikawaPlayerTestTags.NOTIFICATION_LISTENER_STATUS),
        )
        Text(
            text = stringResource(R.string.chiikawa_player_notification_listener_description),
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            style = AppTypography.ParagraphCaption,
        )
    }
}
