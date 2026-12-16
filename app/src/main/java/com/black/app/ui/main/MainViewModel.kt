package com.black.app.ui.main

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.black.app.R
import com.black.app.ui.main.MainScreen
import com.black.app.ui.main.data.MainRepository
import com.black.app.ui.main.data.PinResult
import com.black.app.ui.main.permission.PERMISSION_REQUEST_TOOL
import com.black.app.ui.main.permission.PermissionItem
import com.black.app.ui.main.permission.PermissionItemsBuilder
import com.black.app.ui.main.records.RecordsStateLoader
import com.black.app.ui.main.records.RecordsUiState
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolOpenSource
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.app.ui.main.tool.source.ToggleableToolStatusSource
import com.black.app.ui.main.tool.source.ToolStatusSource
import com.black.core.data.featureusage.FeatureUsageKind
import com.black.core.data.featureusage.FeatureUsageRepository
import com.black.core.service.ForegroundServiceControl
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.feature.sleeproutine.ui.SleepRoutineSystemControl
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

/**
 * [MainScreen]의 도구 상태, 메인 스위치, 고정, 기록, 권한 상태 관리 ViewModel
 *
 * 도구 상태는 Hilt `@IntoSet`으로 모은 [ToolStatusSource]마다 받아 [ToolKey] 순서로 묶고, 공급이 없는 도구는 상태 없음으로 채움.
 * 권한, suspend 값은 화면 복귀마다 [refresh]가 내보내는 신호로 다시 읽음(첫 값도 이 신호로 시작).
 * 탭 전환, 도구 열기, 켜고 끄기 같은 메인 동작은 화면 개선 근거로 [FeatureUsageRepository]에 기록.
 * 주 생성자는 테스트용이고 운영 코드는 [Inject] 보조 생성자를 씀.
 *
 * @param isPermissionGranted 권한 허용 판정
 * @param ioDispatcher 권한 판정(시스템 서비스 조회)을 실행할 디스패처
 */
@HiltViewModel
class MainViewModel(
    sources: Set<ToolStatusSource>,
    private val mainRepository: MainRepository,
    private val permissionItemsBuilder: PermissionItemsBuilder,
    recordsStateLoader: RecordsStateLoader,
    private val foregroundServiceControl: ForegroundServiceControl,
    private val sleepRoutineSystemControl: SleepRoutineSystemControl,
    private val featureUsageRepository: FeatureUsageRepository,
    isPermissionGranted: (AppPermission) -> Boolean,
    ioDispatcher: CoroutineDispatcher,
) : EventViewModel() {

    @Inject
    constructor(
        sources: Set<@JvmSuppressWildcards ToolStatusSource>,
        mainRepository: MainRepository,
        permissionItemsBuilder: PermissionItemsBuilder,
        recordsStateLoader: RecordsStateLoader,
        foregroundServiceControl: ForegroundServiceControl,
        sleepRoutineSystemControl: SleepRoutineSystemControl,
        featureUsageRepository: FeatureUsageRepository,
        @ApplicationContext context: Context,
    ) : this(
        sources,
        mainRepository,
        permissionItemsBuilder,
        recordsStateLoader,
        foregroundServiceControl,
        sleepRoutineSystemControl,
        featureUsageRepository,
        { permission -> permission.isGranted(context) },
        Dispatchers.IO,
    )

    /** 메인 화면 일회성 이벤트 */
    sealed class Event : ViewModelEvent

    /** 도구 화면 이동 */
    data class EventOpenTool(val tool: ToolKey) : Event()

    /** 권한 설정 화면 이동 */
    data class EventOpenPermissionSettings(val permission: AppPermission) : Event()

    /** 다른 앱 위에 표시 안내 대화상자 표시 */
    data object EventShowOverlayPermissionDialog : Event()

    /**
     * 문자열 리소스 토스트 표시
     *
     * @property formatArgs 문자열 리소스의 서식 인자
     */
    data class EventShowToast(@StringRes val messageResId: Int, val formatArgs: List<Any> = emptyList()) : Event()

    /**
     * 화면 복귀마다 내보내는 재조회 신호
     *
     * 도구 공급과 기록 섹션이 따로 구독하므로 마지막 값을 다시 줌.
     * 구독자가 이전 신호를 처리하는 중이어도 [MutableSharedFlow.tryEmit]이 실패하지 않도록 밀린 신호는 최신 하나만 남김.
     * 값은 1부터 늘어나는 신호 번호이고, 실패한 공급이 어느 신호까지 받았는지 가려 그 뒤 신호를 놓치지 않는 데 씀([statusFlow]).
     */
    private val refreshSignal = MutableSharedFlow<Long>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** 공급, 기록 로더에 넘기는 번호 없는 재조회 신호 */
    private val refreshes: Flow<Unit> = refreshSignal.map { }
    private val refreshCount = AtomicLong()
    private val sourcesByTool = sources.associateBy { it.tool }
    private val togglingTools = MutableStateFlow<Set<ToolKey>>(emptySet())

    /**
     * refresh마다 한 번 판정한 허용 권한
     *
     * 권한 12종 판정은 시스템 서비스 조회라 IO에서 실행하고, 도구 상태가 바뀔 때마다 메인 스레드에서 반복하지 않도록 이 결과를 다시 씀.
     * 예외가 Flow를 끝내면 [uiState]가 다시 구독할 때까지 멈추므로 권한마다 판정 예외를 막음. 판정에 실패한 권한은
     * 시스템 서비스 일시 오류일 가능성이 커 직전 판정을 그대로 쓰고, 직전 판정이 없으면(첫 판정) 허용 안 됨으로 둠.
     */
    private val grantedPermissions: Flow<Set<AppPermission>> = flow {
        var lastGranted = emptySet<AppPermission>()
        refreshSignal.collect {
            lastGranted = AppPermission.entries.filterTo(mutableSetOf()) { permission ->
                runSuspendCatching { isPermissionGranted(permission) }.getOrElse { failure ->
                    Log.w("[MainViewModel] ${permission.name} 권한 판정 실패: ${failure::class.java.simpleName}")
                    permission in lastGranted
                }
            }
            emit(lastGranted)
        }
    }.flowOn(ioDispatcher)

    /** 도구 14개 상태와 그 상태로 분류한 권한 행 */
    private val toolsAndPermissions: Flow<Pair<List<ToolStatus>, List<PermissionItem>>> = combine(
        combine(ToolKey.entries.map(::statusFlow)) { statuses -> statuses.toList() },
        grantedPermissions,
    ) { statuses, granted ->
        statuses to permissionItemsBuilder.build(statuses.associateBy { it.tool }, isGranted = granted::contains)
    }

    val uiState: StateFlow<MainUiState> = combine(
        toolsAndPermissions,
        mainRepository.pinnedTools,
        togglingTools,
        recordsState(recordsStateLoader),
    ) { (tools, permissions), pinned, toggling, records ->
        MainUiState(tools = tools, pinned = pinned, togglingTools = toggling, records = records, permissions = permissions)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState(tools = ToolKey.entries.map(::initialStatus)))

    /**
     * 화면 복귀 때 권한, suspend 값 재조회와 상시 서비스 시작
     *
     * 메인에서 앱 설치 알림을 켜다가 배터리 최적화 설정으로 나갔다 돌아온 경우 서비스를 시작하는 경로가 이것뿐임
     * (앱 설치 알림 화면은 자기 `refreshStatus`에서 같은 일을 함). 실행 설정 확인은 컨트롤러가 하고 실행 중 재요청은 무해.
     */
    fun refresh() {
        refreshSignal.tryEmit(refreshCount.incrementAndGet())
        launch {
            foregroundServiceControl.startIfActivated()
        }
    }

    /**
     * 메인 스위치로 도구 켜기, 끄기
     *
     * 켜고 끄는 공급([ToggleableToolStatusSource])이 있는 도구만 처리하고, 같은 도구의 요청이 끝나기 전 요청은 무시.
     * 결과가 올 때까지 [MainUiState.togglingTools]에 두고 성공, 실패, 예외, 취소 모든 경로에서 뺌.
     */
    fun setToolEnabled(tool: ToolKey, enabled: Boolean) {
        val source = sourcesByTool[tool] as? ToggleableToolStatusSource ?: return
        launch {
            if (tool in togglingTools.value) {
                return@launch
            }
            togglingTools.update { it + tool }
            recordAction(MainUsageAction.TOGGLE_TOOL, target = tool.name, detail = if (enabled) "on" else "off")
            try {
                runSuspendCatching { source.setEnabled(enabled) }
                    .onSuccess(::handleToggleResult)
                    .onFailure { failure -> Log.w("[MainViewModel] ${tool.name} 켜기, 끄기 실패: ${failure::class.java.simpleName}") }
            } finally {
                togglingTools.update { it - tool }
            }
        }
    }

    /**
     * 도구 고정
     *
     * 이미 [MainRepository.MAX_PINNED]개이거나 저장에 실패하면 각각의 토스트.
     */
    fun pinTool(tool: ToolKey) {
        recordAction(MainUsageAction.PIN_TOOL, target = tool.name)
        launch {
            when (mainRepository.pin(tool)) {
                PinResult.PINNED -> Unit
                PinResult.LIMIT_REACHED -> sendEvent(EventShowToast(R.string.main_pin_limit))
                PinResult.SAVE_FAILED -> sendEvent(EventShowToast(R.string.main_pin_save_failed))
            }
        }
    }

    /**
     * 도구 고정 해제
     *
     * 저장에 실패하면 고정 저장 실패와 같은 토스트.
     */
    fun unpinTool(tool: ToolKey) {
        recordAction(MainUsageAction.UNPIN_TOOL, target = tool.name)
        launch {
            if (!mainRepository.unpin(tool)) {
                sendEvent(EventShowToast(R.string.main_pin_save_failed))
            }
        }
    }

    /**
     * 권한 허용 화면 이동
     *
     * 다른 앱 위에 표시도 사용자가 그 권한을 골라 누른 것이라 안내 대화상자 없이 설정 화면을 엶.
     */
    fun allowPermission(permission: AppPermission) {
        recordAction(MainUsageAction.ALLOW_PERMISSION, target = permission.name)
        openPermission(permission)
    }

    /** [source]는 기록에만 쓰고 이동은 같음 */
    fun openTool(tool: ToolKey, source: ToolOpenSource) {
        recordAction(MainUsageAction.OPEN_TOOL, target = tool.name, detail = source.name)
        sendEvent(EventOpenTool(tool))
    }

    /** 진행 중인 수면 루틴 종료(수면 루틴 화면의 종료 버튼과 같은 경로) */
    fun stopSleepRoutine() {
        recordAction(MainUsageAction.STOP_SLEEP_ROUTINE)
        sleepRoutineSystemControl.stopRoutine()
    }

    /** 하단 탭 전환 기록(탭 상태는 화면이 보관) */
    fun recordTabSelection(tab: MainTab) {
        recordAction(MainUsageAction.SELECT_TAB, target = tab.name)
    }

    /**
     * 기능 사용 기록을 파일로 내보내고 저장 위치를 토스트로 알림
     *
     * 파일 경로는 adb로 가져갈 때 그대로 쓰도록 절대 경로로 보여 줌.
     */
    fun exportFeatureUsage() {
        launch {
            runSuspendCatching { featureUsageRepository.exportJsonLines() }
                .onSuccess { file -> sendEvent(EventShowToast(R.string.main_feature_usage_export_done, listOf(file.absolutePath))) }
                .onFailure { failure ->
                    Log.w("[MainViewModel] 기능 사용 기록 내보내기 실패: ${failure::class.java.simpleName}")
                    sendEvent(EventShowToast(R.string.main_feature_usage_export_failed))
                }
        }
    }

    private fun recordAction(name: String, target: String? = null, detail: String? = null) {
        featureUsageRepository.record(FeatureUsageKind.ACTION, name, target, detail)
    }

    /**
     * 첫 상태를 받기 전 도구 상태
     *
     * [uiState]는 도구 14개의 첫 상태가 모두 와야 첫 값을 내므로 그 전까지 이 상태로 그림.
     * 켜고 끄는 도구는 상태가 와서 스위치로 바뀔 때 행 끝 폭이 바뀌지 않도록 빈 스위치 자리로 둠.
     */
    private fun initialStatus(tool: ToolKey): ToolStatus = if (sourcesByTool[tool] is ToggleableToolStatusSource) {
        ToolStatus(tool, trailing = ToolTrailing.SwitchPlaceholder)
    } else {
        ToolStatus(tool)
    }

    /**
     * 도구 상태 Flow
     *
     * 공급 클래스가 막지 못한 예외(공급이 직접 잡는 조회 밖의 실패)를 여기서 막아 한 도구의 실패가 나머지 상태를 멈추지 않게 함.
     * 실패한 도구는 상태 없음으로 두고 다음 refresh 신호가 오면 공급을 다시 구독해 회복함.
     * 실패 직후 바로 다시 구독하면 [refreshSignal]이 다시 주는 마지막 신호로 같은 실패를 되풀이할 수 있어, 공급이 받은 신호(구독 당시
     * 남아 있던 신호 포함)보다 번호가 큰 신호를 기다림. 공급이 신호를 처리하는 중이나 실패 직후에 들어온 신호는 공급이 받지 못했으므로
     * 그 신호로 바로 다시 구독함.
     */
    private fun statusFlow(tool: ToolKey): Flow<ToolStatus> {
        val source = sourcesByTool[tool] ?: return flowOf(ToolStatus(tool))
        return flow {
            while (true) {
                var failed = false
                var handledSignal = refreshSignal.replayCache.lastOrNull() ?: 0L
                emitAll(
                    source.status(refreshSignal.onEach { handledSignal = it }.map { }).catch { failure ->
                        Log.w("[MainViewModel] ${tool.name} 상태 조회 실패: ${failure::class.java.simpleName}")
                        failed = true
                        emit(ToolStatus(tool))
                    },
                )
                if (!failed) {
                    return@flow
                }
                // 공급이 받지 못한 refresh 신호까지 대기
                refreshSignal.first { it > handledSignal }
            }
        }
    }

    /**
     * 기록 탭 상태
     *
     * [uiState]는 기록 상태의 첫 값도 기다리므로, 사용 기록 조회가 끝나기 전에 섹션마다 조회 중인 기본 상태를 먼저 내
     * 도구 상태가 기록 조회를 기다리지 않게 함. 로더가 막지 못한 예외는 기본 상태로 두어 도구 상태를 멈추지 않게 함.
     */
    private fun recordsState(recordsStateLoader: RecordsStateLoader): Flow<RecordsUiState> =
        recordsStateLoader.state(refreshes)
            .onStart { emit(RecordsUiState()) }
            .catch { failure ->
                Log.w("[MainViewModel] 기록 탭 상태 조회 실패: ${failure::class.java.simpleName}")
                emit(RecordsUiState())
            }

    /**
     * 켜기, 끄기 결과 처리
     *
     * 다른 앱 위에 표시는 도구 화면처럼 안내 대화상자를 먼저 띄움.
     */
    private fun handleToggleResult(result: ToolToggleResult) {
        when (result) {
            ToolToggleResult.Done -> Unit
            is ToolToggleResult.PermissionRequired -> if (result.permission == AppPermission.OVERLAY) {
                sendEvent(EventShowOverlayPermissionDialog)
            } else {
                openPermission(result.permission)
            }
            is ToolToggleResult.Failed -> sendEvent(EventShowToast(result.messageResId))
        }
    }

    /**
     * 권한을 허용할 화면 열기
     *
     * 도구 화면에서 요청하는 권한([AppPermission.requestedInToolScreen])은 요청 흐름이 있는 도구 화면, 그 밖은 설정 화면.
     */
    private fun openPermission(permission: AppPermission) {
        val requestTool = PERMISSION_REQUEST_TOOL[permission]
        if (requestTool != null) {
            sendEvent(EventOpenTool(requestTool))
        } else {
            sendEvent(EventOpenPermissionSettings(permission))
        }
    }
}

/**
 * 메인 동작의 기능 사용 기록 이름
 *
 * 내보낸 기록을 분석할 때 쓰는 값이라 바꾸면 이전 기록과 이름이 갈림.
 */
internal object MainUsageAction {
    const val OPEN_TOOL = "open_tool"
    const val TOGGLE_TOOL = "toggle_tool"
    const val PIN_TOOL = "pin_tool"
    const val UNPIN_TOOL = "unpin_tool"
    const val ALLOW_PERMISSION = "allow_permission"
    const val STOP_SLEEP_ROUTINE = "stop_sleep_routine"
    const val SELECT_TAB = "select_main_tab"
}
