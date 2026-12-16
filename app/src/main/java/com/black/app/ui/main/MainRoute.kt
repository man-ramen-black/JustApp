package com.black.app.ui.main

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.black.app.R
import com.black.app.ui.navigation.AppNavHost
import com.black.app.ui.navigation.AppRoute
import com.black.core.ui.component.OverlayPermissionDialog
import com.black.core.util.AppPermission
import com.black.core.viewmodel.CollectEvents

/**
 * 메인 라우트
 *
 * [MainViewModel] 상태를 [MainScreen]에 넘기고, 화면 복귀(ON_RESUME)마다 권한과 저장 값을 다시 읽게 하며,
 * 도구 화면 이동, 권한 설정 화면 이동, 다른 앱 위에 표시 안내 대화상자, 토스트 이벤트를 처리.
 * 안내 대화상자 표시 여부는 [MainUiState]가 아니라 여기서 보관(이벤트 하나로만 열리고 ViewModel이 닫기를 알 필요 없음).
 *
 * @param navigateTo 도구 화면 이동([AppNavHost]가 기본 이동 옵션과 연타 방지를 적용해 넘김)
 */
@Composable
fun MainRoute(
    navigateTo: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showOverlayPermissionDialog by rememberSaveable { mutableStateOf(false) }

    // 설정 앱이나 도구 화면에서 돌아온 경우의 권한, 저장 값 갱신
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    // 일회성 이벤트 처리
    viewModel.CollectEvents { event ->
        when (event) {
            is MainViewModel.EventOpenTool -> navigateTo(event.tool.route)
            is MainViewModel.EventOpenPermissionSettings -> event.permission.openSettings(context)
            MainViewModel.EventShowOverlayPermissionDialog -> showOverlayPermissionDialog = true
            is MainViewModel.EventShowToast -> Toast.makeText(
                context,
                context.getString(event.messageResId, *event.formatArgs.toTypedArray()),
                Toast.LENGTH_SHORT,
            ).show()
            else -> Unit
        }
    }

    MainScreen(
        uiState = uiState,
        onClickTool = viewModel::openTool,
        onToggleTool = viewModel::setToolEnabled,
        onPinTool = viewModel::pinTool,
        onUnpinTool = viewModel::unpinTool,
        onAllowPermission = viewModel::allowPermission,
        onStopSleepRoutine = viewModel::stopSleepRoutine,
        onSelectTab = viewModel::recordTabSelection,
        onExportFeatureUsage = viewModel::exportFeatureUsage,
        modifier = modifier,
    )

    if (showOverlayPermissionDialog) {
        OverlayPermissionDialog(
            message = stringResource(R.string.main_overlay_permission_guide),
            onConfirm = {
                showOverlayPermissionDialog = false
                AppPermission.OVERLAY.openSettings(context)
            },
            onDismiss = { showOverlayPermissionDialog = false },
        )
    }
}
