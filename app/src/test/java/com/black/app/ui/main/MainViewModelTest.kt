package com.black.app.ui.main

import com.black.app.R
import com.black.app.ui.main.data.MainRepository
import com.black.app.ui.main.data.PinResult
import com.black.app.ui.main.permission.PermissionItem
import com.black.app.ui.main.permission.PermissionItemsBuilder
import com.black.app.ui.main.permission.PermissionStatus
import com.black.app.ui.main.records.RecordsStateLoader
import com.black.app.ui.main.records.RecordsUiState
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolOpenSource
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.app.ui.main.tool.source.ToggleableToolStatusSource
import com.black.app.ui.main.tool.source.ToolStatusSource
import com.black.core.data.featureusage.FeatureUsageKind
import com.black.core.data.featureusage.FeatureUsageRepository
import com.black.core.service.ForegroundServiceControl
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.sleeproutine.ui.SleepRoutineSystemControl
import com.black.test.BaseTest
import com.black.test.collectDuring
import com.black.test.collectValues
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import com.black.feature.usagelog.R as UsageLogR

/** [MainViewModel]의 첫 상태 전 행 끝, 도구 상태 모으기, 상태 갱신, 재조회, 실패한 공급 회복(실패 중 들어온 재조회 포함), 권한 행, 메인 스위치 결과 이벤트, 고정, 권한 이동, 수면 루틴 종료, 기능 사용 기록과 내보내기 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class MainViewModelTest : BaseTest() {

    @MockK
    lateinit var usageLogSource: ToggleableToolStatusSource

    @MockK
    lateinit var sleepRoutineSource: ToolStatusSource

    @MockK
    lateinit var mainRepository: MainRepository

    @MockK
    lateinit var permissionItemsBuilder: PermissionItemsBuilder

    @MockK
    lateinit var recordsStateLoader: RecordsStateLoader

    @MockK
    lateinit var foregroundServiceControl: ForegroundServiceControl

    @MockK
    lateinit var sleepRoutineSystemControl: SleepRoutineSystemControl

    @MockK
    lateinit var featureUsageRepository: FeatureUsageRepository

    /** 기기 사용 기록 공급이 내는 상태(refresh와 함께 묶어 내보냄) */
    private val usageLogStatus = MutableStateFlow(
        ToolStatus(ToolKey.USAGE_LOG, ToolState.ON, trailing = ToolTrailing.Switch(true)),
    )

    /** 기기 사용 기록 공급이 받은 refresh 신호 수 */
    private var usageLogRefreshCount = 0

    /** 허용된 권한 */
    private var grantedPermissions = setOf(AppPermission.CALENDAR, AppPermission.NOTIFICATION)

    /** 판정에서 예외가 나는 권한 */
    private var failingPermissions = emptySet<AppPermission>()

    /** 권한 허용 판정 호출 수 */
    private var permissionCheckCount = 0

    @Before
    fun setupDependencies() {
        every { usageLogSource.tool } returns ToolKey.USAGE_LOG
        every { usageLogSource.status(any()) } answers {
            val refresh = firstArg<Flow<Unit>>()
            combine(refresh.onEach { usageLogRefreshCount++ }, usageLogStatus) { _, status -> status }
        }
        every { sleepRoutineSource.tool } returns ToolKey.SLEEP_ROUTINE
        every { sleepRoutineSource.status(any()) } answers {
            val refresh = firstArg<Flow<Unit>>()
            combine(refresh, flowOf(ToolStatus(ToolKey.SLEEP_ROUTINE, ToolState.RUNNING))) { _, status -> status }
        }
        every { mainRepository.pinnedTools } returns MutableStateFlow(MainRepository.DEFAULT_PINNED)
        every { permissionItemsBuilder.build(any(), any()) } returns emptyList()
        every { recordsStateLoader.state(any()) } returns flowOf(RecordsUiState())
        coEvery { foregroundServiceControl.startIfActivated() } returns ForegroundServiceControl.StartResult.Started
        every { sleepRoutineSystemControl.stopRoutine() } just runs
        every { featureUsageRepository.record(any(), any(), any(), any()) } just runs
    }

    /** 권한 판정은 [grantedPermissions]로 하고([failingPermissions]는 예외) 호출 수를 세며, 테스트 스케줄러의 디스패처에서 실행 */
    private fun createViewModel(sources: Set<ToolStatusSource> = setOf(usageLogSource, sleepRoutineSource)) = MainViewModel(
        sources,
        mainRepository,
        permissionItemsBuilder,
        recordsStateLoader,
        foregroundServiceControl,
        sleepRoutineSystemControl,
        featureUsageRepository,
        isPermissionGranted = { permission ->
            permissionCheckCount++
            if (permission in failingPermissions) {
                throw SecurityException("permission check failed")
            }
            permission in grantedPermissions
        },
        ioDispatcher = testDispatcherRule.testDispatcher,
    )

    /**
     * 화면이 uiState를 구독하고 ON_RESUME으로 refresh를 한 번 부른 ViewModel
     *
     * uiState는 구독자가 있을 때만 공급을 모으므로 backgroundScope에서 구독을 유지.
     */
    private fun TestScope.createResumedViewModel(
        sources: Set<ToolStatusSource> = setOf(usageLogSource, sleepRoutineSource),
    ): MainViewModel {
        val viewModel = createViewModel(sources)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.refresh()
        waitCoroutine()
        return viewModel
    }

    /**
     * 공급이 없는 도구를 상태 없음으로 채워 14개 모두 ToolKey 순서로 담는지 검증
     *
     * Given: 기기 사용 기록(켜짐), 수면 루틴(진행 중) 공급 둘
     * When: 화면 구독 후 refresh
     * Then: tools가 ToolKey 순서 14개, 공급 없는 12개는 NONE
     */
    @Test
    fun test_01_missingSourcesFilledWithNone() = runTest {
        /** When **/
        val viewModel = createResumedViewModel()

        /** Then **/
        val tools = viewModel.uiState.value.tools
        assertEquals(ToolKey.entries.toList(), tools.map { it.tool })
        val missingTools = tools.filter { it.tool != ToolKey.USAGE_LOG && it.tool != ToolKey.SLEEP_ROUTINE }
        assertEquals(12, missingTools.size)
        assertTrue(missingTools.all { it == ToolStatus(it.tool) })
        assertEquals(ToolState.ON, viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).state)
        assertEquals(ToolState.RUNNING, viewModel.uiState.value.statusOf(ToolKey.SLEEP_ROUTINE).state)
    }

    /**
     * 공급 상태가 바뀌면 화면 상태도 바뀌는지 검증
     *
     * Given: 기기 사용 기록 켜짐, 수면 루틴 진행 중
     * When: 화면 구독 후 refresh, 이어서 기기 사용 기록이 확인 필요로 바뀜
     * Then: 기기 사용 기록은 확인 필요, 수면 루틴은 진행 중 그대로
     */
    @Test
    fun test_02_statusUpdatesFromSource() = runTest {
        /** Given **/
        val viewModel = createResumedViewModel()

        /** When **/
        usageLogStatus.value = ToolStatus(ToolKey.USAGE_LOG, ToolState.NEEDS_ACTION)
        waitCoroutine()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).state)
        assertEquals(ToolState.RUNNING, viewModel.uiState.value.statusOf(ToolKey.SLEEP_ROUTINE).state)
    }

    /**
     * refresh마다 공급의 refresh Flow가 내보내는지 검증
     *
     * Given: 화면 구독 후 refresh 한 번
     * When: refresh 한 번 더
     * Then: 기기 사용 기록 공급이 받은 refresh가 1번에서 2번
     */
    @Test
    fun test_03_refreshReloads() = runTest {
        /** Given **/
        val viewModel = createResumedViewModel()
        assertEquals(1, usageLogRefreshCount)

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        assertEquals(2, usageLogRefreshCount)
    }

    /**
     * 켜는 중에는 togglingTools에 두고 같은 도구 요청을 무시하며 결과 뒤 빼는지 검증
     *
     * Given: 기기 사용 기록 켜기 결과가 아직 오지 않음
     * When: 켜기 요청, 결과 전 끄기 요청, 이어서 Done 결과
     * Then: 결과 전 togglingTools에 USAGE_LOG, 끄기 요청은 공급에 전달 안 됨, 결과 뒤 비고 이벤트 없음
     */
    @Test
    fun test_04_toggleDoneClearsToggling() = runTest {
        /** Given **/
        val result = CompletableDeferred<ToolToggleResult>()
        coEvery { usageLogSource.setEnabled(true) } coAnswers { result.await() }
        val viewModel = createResumedViewModel()

        /** When **/
        viewModel.setToolEnabled(ToolKey.USAGE_LOG, true)
        waitCoroutine()
        viewModel.setToolEnabled(ToolKey.USAGE_LOG, false)
        waitCoroutine()

        /** Then **/
        assertEquals(setOf(ToolKey.USAGE_LOG), viewModel.uiState.value.togglingTools)
        coVerify(exactly = 0) { usageLogSource.setEnabled(false) }

        /** When **/
        val receivedEvents = collectDuring(viewModel.events) {
            result.complete(ToolToggleResult.Done)
        }

        /** Then **/
        assertEquals(emptySet<ToolKey>(), viewModel.uiState.value.togglingTools)
        assertEquals(emptyList<MainViewModel.Event>(), receivedEvents)
        coVerify(exactly = 1) { usageLogSource.setEnabled(true) }
    }

    /**
     * 권한 필요 결과를 권한 종류에 맞는 이벤트로 보내는지 검증
     *
     * Given: 켜기 결과가 차례로 다른 앱 위에 표시, 캘린더, 정확한 알람 권한 필요
     * When: 기기 사용 기록 켜기 세 번
     * Then: 안내 대화상자, 디데이 화면 이동, 정확한 알람 설정 이동 순
     */
    @Test
    fun test_05_togglePermissionRequiredSendsEvent() = runTest {
        /** Given **/
        coEvery { usageLogSource.setEnabled(true) } returnsMany listOf(
            ToolToggleResult.PermissionRequired(AppPermission.OVERLAY),
            ToolToggleResult.PermissionRequired(AppPermission.CALENDAR),
            ToolToggleResult.PermissionRequired(AppPermission.EXACT_ALARM),
        )
        val viewModel = createResumedViewModel()

        /** When **/
        repeat(3) {
            viewModel.setToolEnabled(ToolKey.USAGE_LOG, true)
            waitCoroutine()
        }
        val receivedEvents = viewModel.events.collectValues(count = 3)

        /** Then **/
        assertEquals(
            listOf(
                MainViewModel.EventShowOverlayPermissionDialog,
                MainViewModel.EventOpenTool(ToolKey.DDAY),
                MainViewModel.EventOpenPermissionSettings(AppPermission.EXACT_ALARM),
            ),
            receivedEvents,
        )
    }

    /**
     * 실패 결과를 토스트로 보내고 togglingTools를 비우는지 검증
     *
     * Given: 끄기 결과가 저장 실패
     * When: 기기 사용 기록 끄기
     * Then: EventShowToast(저장 실패 문구), togglingTools 빔
     */
    @Test
    fun test_06_toggleFailedSendsToast() = runTest {
        /** Given **/
        coEvery { usageLogSource.setEnabled(false) } returns ToolToggleResult.Failed(UsageLogR.string.usage_log_save_failed)
        val viewModel = createResumedViewModel()

        /** When **/
        viewModel.setToolEnabled(ToolKey.USAGE_LOG, false)
        waitCoroutine()
        val receivedEvents = viewModel.events.collectValues(count = 1)

        /** Then **/
        assertEquals(MainViewModel.EventShowToast(UsageLogR.string.usage_log_save_failed), receivedEvents[0])
        assertEquals(emptySet<ToolKey>(), viewModel.uiState.value.togglingTools)
    }

    /**
     * 공급이 예외를 던져도 togglingTools를 비우는지 검증
     *
     * Given: 켜기가 예외를 던짐
     * When: 기기 사용 기록 켜기
     * Then: togglingTools 빔, 이벤트 없음
     */
    @Test
    fun test_07_toggleExceptionClearsToggling() = runTest {
        /** Given **/
        coEvery { usageLogSource.setEnabled(true) } throws IllegalStateException("collector failed")
        val viewModel = createResumedViewModel()

        /** When **/
        val receivedEvents = collectDuring(viewModel.events) {
            viewModel.setToolEnabled(ToolKey.USAGE_LOG, true)
        }

        /** Then **/
        assertEquals(emptySet<ToolKey>(), viewModel.uiState.value.togglingTools)
        assertEquals(emptyList<MainViewModel.Event>(), receivedEvents)
        coVerify(exactly = 1) { usageLogSource.setEnabled(true) }
    }

    /**
     * 고정 추가, 해제를 저장소에 넘기고 최대 개수에 걸린 고정과 저장에 실패한 고정, 해제를 다른 토스트로 알리는지 검증
     *
     * Given: Blackout 고정은 성공, 계산기 고정은 최대 개수, 디데이 고정은 저장 실패, TV 리모컨 해제 성공, 수면 루틴 해제 저장 실패
     * When: Blackout 고정, 계산기 고정, 디데이 고정, TV 리모컨 고정 해제, 수면 루틴 고정 해제
     * Then: 이벤트는 EventShowToast(고정 최대 문구), EventShowToast(고정 저장 실패 문구), EventShowToast(고정 저장 실패 문구) 순,
     * 저장소에 다섯 요청 전달
     */
    @Test
    fun test_08_pinAndUnpin() = runTest {
        /** Given **/
        coEvery { mainRepository.pin(ToolKey.BLACKOUT) } returns PinResult.PINNED
        coEvery { mainRepository.pin(ToolKey.CALCULATOR) } returns PinResult.LIMIT_REACHED
        coEvery { mainRepository.pin(ToolKey.DDAY) } returns PinResult.SAVE_FAILED
        coEvery { mainRepository.unpin(ToolKey.TV_REMOTE) } returns true
        coEvery { mainRepository.unpin(ToolKey.SLEEP_ROUTINE) } returns false
        val viewModel = createResumedViewModel()

        /** When **/
        val receivedEvents = collectDuring(viewModel.events) {
            viewModel.pinTool(ToolKey.BLACKOUT)
            viewModel.pinTool(ToolKey.CALCULATOR)
            viewModel.pinTool(ToolKey.DDAY)
            viewModel.unpinTool(ToolKey.TV_REMOTE)
            viewModel.unpinTool(ToolKey.SLEEP_ROUTINE)
        }

        /** Then **/
        assertEquals(
            listOf(
                MainViewModel.EventShowToast(R.string.main_pin_limit),
                MainViewModel.EventShowToast(R.string.main_pin_save_failed),
                MainViewModel.EventShowToast(R.string.main_pin_save_failed),
            ),
            receivedEvents,
        )
        coVerify {
            mainRepository.pin(ToolKey.BLACKOUT)
            mainRepository.pin(ToolKey.CALCULATOR)
            mainRepository.pin(ToolKey.DDAY)
            mainRepository.unpin(ToolKey.TV_REMOTE)
            mainRepository.unpin(ToolKey.SLEEP_ROUTINE)
        }
    }

    /**
     * 허용 버튼이 도구 화면에서 요청하는 권한은 그 도구 화면, 나머지는 설정 화면으로 보내는지 검증
     *
     * Given: 화면 구독 후 refresh
     * When: 캘린더, 근처 기기, 다른 앱 위에 표시 허용
     * Then: 디데이 화면 이동, TV 리모컨 화면 이동, 다른 앱 위에 표시 설정 이동(안내 대화상자 없음)
     */
    @Test
    fun test_09_allowPermission() = runTest {
        /** Given **/
        val viewModel = createResumedViewModel()

        /** When **/
        viewModel.allowPermission(AppPermission.CALENDAR)
        viewModel.allowPermission(AppPermission.NEARBY_DEVICES)
        viewModel.allowPermission(AppPermission.OVERLAY)
        val receivedEvents = viewModel.events.collectValues(count = 3)

        /** Then **/
        assertEquals(
            listOf(
                MainViewModel.EventOpenTool(ToolKey.DDAY),
                MainViewModel.EventOpenTool(ToolKey.TV_REMOTE),
                MainViewModel.EventOpenPermissionSettings(AppPermission.OVERLAY),
            ),
            receivedEvents,
        )
    }

    /**
     * 수면 루틴 종료가 수면 루틴 화면과 같은 종료 경로를 부르는지 검증
     *
     * Given: 화면 구독 후 refresh
     * When: stopSleepRoutine
     * Then: SleepRoutineSystemControl.stopRoutine 한 번
     */
    @Test
    fun test_10_stopSleepRoutine() = runTest {
        /** Given **/
        val viewModel = createResumedViewModel()

        /** When **/
        viewModel.stopSleepRoutine()

        /** Then **/
        verify(exactly = 1) { sleepRoutineSystemControl.stopRoutine() }
    }

    /**
     * 공급 하나가 예외를 던져도 나머지 도구 상태가 나오는지 검증
     *
     * Given: Todo 공급이 첫 값 전에 예외, 기기 사용 기록 켜짐, 수면 루틴 진행 중
     * When: 화면 구독 후 refresh
     * Then: Todo는 NONE, 기기 사용 기록 ON, 수면 루틴 RUNNING
     */
    @Test
    fun test_11_failingSourceKeepsOtherStatuses() = runTest {
        /** Given **/
        val todoSource = mockk<ToolStatusSource>()
        every { todoSource.tool } returns ToolKey.TODO
        every { todoSource.status(any()) } returns flow { throw IllegalStateException("tasks failed") }

        /** When **/
        val viewModel = createResumedViewModel(setOf(usageLogSource, sleepRoutineSource, todoSource))

        /** Then **/
        val state = viewModel.uiState.value
        assertEquals(ToolStatus(ToolKey.TODO), state.statusOf(ToolKey.TODO))
        assertEquals(ToolState.ON, state.statusOf(ToolKey.USAGE_LOG).state)
        assertEquals(ToolState.RUNNING, state.statusOf(ToolKey.SLEEP_ROUTINE).state)
    }

    /**
     * refresh가 상시 서비스 시작을 요청하는지 검증
     *
     * Given: ViewModel 생성
     * When: refresh
     * Then: ForegroundServiceControl.startIfActivated 한 번
     */
    @Test
    fun test_12_refreshStartsForegroundService() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        coVerify(exactly = 1) { foregroundServiceControl.startIfActivated() }
    }

    /**
     * 도구 상태로 권한 행을 만들고 허용 필요 개수를 배지 수로 쓰는지 검증
     *
     * Given: 캘린더, 알림 표시 허용, 권한 분류기가 허용 필요 하나, 허용됨 하나 반환
     * When: 화면 구독 후 refresh
     * Then: permissions가 그 행, permissionBadgeCount 1, 분류기에 도구별 상태와 refresh 때 판정한 허용 여부 전달
     */
    @Test
    fun test_13_permissionsBuiltFromStatuses() = runTest {
        /** Given **/
        val permissions = listOf(
            PermissionItem(
                AppPermission.USAGE_ACCESS,
                listOf(ToolKey.USAGE_TIMER, ToolKey.USAGE_LOG),
                PermissionStatus.REQUIRED,
                R.string.main_permission_condition_usage_access,
            ),
            PermissionItem(
                AppPermission.CALENDAR,
                listOf(ToolKey.DDAY),
                PermissionStatus.GRANTED,
                R.string.main_permission_condition_calendar,
            ),
        )
        val isGranted = slot<(AppPermission) -> Boolean>()
        every { permissionItemsBuilder.build(any(), capture(isGranted)) } returns permissions

        /** When **/
        val viewModel = createResumedViewModel()

        /** Then **/
        assertEquals(permissions, viewModel.uiState.value.permissions)
        assertEquals(1, viewModel.uiState.value.permissionBadgeCount)
        verify {
            permissionItemsBuilder.build(
                match { statuses -> statuses.size == ToolKey.entries.size && statuses[ToolKey.USAGE_LOG]?.state == ToolState.ON },
                any(),
            )
        }
        assertEquals(grantedPermissions, AppPermission.entries.filter(isGranted.captured).toSet())
    }

    /**
     * 권한 판정을 도구 상태가 바뀔 때는 반복하지 않고 refresh마다 한 번만 하는지 검증
     *
     * Given: 화면 구독 후 refresh 한 번
     * When: 기기 사용 기록 상태가 바뀜, 이어서 refresh
     * Then: 판정 수가 12에서 상태가 바뀌어도 12, refresh 뒤 24
     */
    @Test
    fun test_14_permissionsCheckedOncePerRefresh() = runTest {
        /** Given **/
        val viewModel = createResumedViewModel()
        assertEquals(AppPermission.entries.size, permissionCheckCount)

        /** When **/
        usageLogStatus.value = ToolStatus(ToolKey.USAGE_LOG, ToolState.NEEDS_ACTION)
        waitCoroutine()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).state)
        assertEquals(AppPermission.entries.size, permissionCheckCount)

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        assertEquals(AppPermission.entries.size * 2, permissionCheckCount)
    }

    /**
     * 기록 탭 조회가 끝나기 전에도 도구 상태가 나오는지 검증
     *
     * Given: 첫 값을 내지 않는 기록 탭 상태
     * When: 화면 구독 후 refresh
     * Then: 기기 사용 기록 ON, 수면 루틴 RUNNING이 보이고 기록 탭은 기본 상태
     */
    @Test
    fun test_15_toolsShownBeforeRecordsLoaded() = runTest {
        /** Given **/
        every { recordsStateLoader.state(any()) } returns flow { awaitCancellation() }

        /** When **/
        val viewModel = createResumedViewModel()

        /** Then **/
        assertEquals(ToolState.ON, viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).state)
        assertEquals(ToolState.RUNNING, viewModel.uiState.value.statusOf(ToolKey.SLEEP_ROUTINE).state)
        assertEquals(RecordsUiState(), viewModel.uiState.value.records)
    }

    /**
     * 권한 판정 예외가 나면 그 권한은 직전 판정을 쓰고 상태 갱신이 이어지는지 검증
     *
     * Given: 첫 refresh에서 캘린더, 알림 허용으로 판정
     * When: 캘린더와 사용 정보 접근 판정이 예외, 알림만 허용인 채 refresh, 이어서 기기 사용 기록 상태 바뀜
     * Then: 분류기가 받은 허용은 캘린더(직전 허용), 알림이고 사용 정보 접근(직전 허용 안 됨)은 빠짐, 바뀐 기기 사용 기록 상태가 반영됨
     */
    @Test
    fun test_16_permissionCheckFailureKeepsLastJudgment() = runTest {
        /** Given **/
        val isGranted = slot<(AppPermission) -> Boolean>()
        every { permissionItemsBuilder.build(any(), capture(isGranted)) } returns emptyList()
        val viewModel = createResumedViewModel()

        /** When **/
        grantedPermissions = setOf(AppPermission.NOTIFICATION)
        failingPermissions = setOf(AppPermission.CALENDAR, AppPermission.USAGE_ACCESS)
        viewModel.refresh()
        waitCoroutine()
        usageLogStatus.value = ToolStatus(ToolKey.USAGE_LOG, ToolState.NEEDS_ACTION)
        waitCoroutine()

        /** Then **/
        assertEquals(
            setOf(AppPermission.CALENDAR, AppPermission.NOTIFICATION),
            AppPermission.entries.filter(isGranted.captured).toSet(),
        )
        assertEquals(ToolState.NEEDS_ACTION, viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).state)
    }

    /**
     * 첫 권한 판정에서 예외가 나면 그 권한을 허용 안 됨으로 두고 도구 상태는 나오는지 검증
     *
     * Given: 캘린더 판정이 예외, 알림은 허용
     * When: 화면 구독 후 refresh
     * Then: 분류기가 받은 허용은 알림뿐, 기기 사용 기록 ON
     */
    @Test
    fun test_17_firstPermissionCheckFailureTreatedAsNotGranted() = runTest {
        /** Given **/
        failingPermissions = setOf(AppPermission.CALENDAR)
        val isGranted = slot<(AppPermission) -> Boolean>()
        every { permissionItemsBuilder.build(any(), capture(isGranted)) } returns emptyList()

        /** When **/
        val viewModel = createResumedViewModel()

        /** Then **/
        assertEquals(setOf(AppPermission.NOTIFICATION), AppPermission.entries.filter(isGranted.captured).toSet())
        assertEquals(ToolState.ON, viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).state)
    }

    /**
     * 예외로 끝난 공급을 다음 refresh에 다시 구독해 상태가 회복되는지 검증
     *
     * Given: Todo 공급이 첫 구독에서는 refresh를 받으면 예외, 두 번째 구독부터는 refresh마다 켜짐
     * When: 화면 구독 후 refresh, 이어서 refresh 한 번 더
     * Then: 첫 refresh 뒤 Todo는 NONE, 다음 refresh 뒤 ON, 공급 구독은 두 번(실패 직후 남은 신호로 바로 다시 구독하지 않음)
     */
    @Test
    fun test_18_failedSourceResubscribesOnNextRefresh() = runTest {
        /** Given **/
        val todoSource = mockk<ToolStatusSource>()
        every { todoSource.tool } returns ToolKey.TODO
        var subscribeCount = 0
        every { todoSource.status(any()) } answers {
            val refresh = firstArg<Flow<Unit>>()
            subscribeCount++
            if (subscribeCount == 1) {
                refresh.map<Unit, ToolStatus> { throw IllegalStateException("tasks failed") }
            } else {
                refresh.map { ToolStatus(ToolKey.TODO, ToolState.ON) }
            }
        }
        val viewModel = createResumedViewModel(setOf(usageLogSource, sleepRoutineSource, todoSource))
        assertEquals(ToolStatus(ToolKey.TODO), viewModel.uiState.value.statusOf(ToolKey.TODO))

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        assertEquals(ToolState.ON, viewModel.uiState.value.statusOf(ToolKey.TODO).state)
        assertEquals(2, subscribeCount)
    }

    /**
     * 첫 상태를 받기 전 켜고 끄는 도구만 빈 스위치 자리로 두고, 상태가 오면 스위치로 바뀌는지 검증
     *
     * Given: 켜고 끄는 기기 사용 기록(켜짐), 켜고 끄지 않는 수면 루틴(진행 중) 공급
     * When: 화면 구독 후 refresh 전, 이어서 refresh
     * Then: refresh 전 기기 사용 기록은 빈 스위치 자리, 수면 루틴과 공급 없는 도구는 꺾쇠, 상태는 모두 NONE,
     * refresh 뒤 기기 사용 기록은 켜진 스위치
     */
    @Test
    fun test_19_switchPlaceholderBeforeFirstStatus() = runTest {
        /** Given **/
        val viewModel = createViewModel()

        /** When **/
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        waitCoroutine()

        /** Then **/
        val initialState = viewModel.uiState.value
        assertEquals(ToolTrailing.SwitchPlaceholder, initialState.statusOf(ToolKey.USAGE_LOG).trailing)
        assertEquals(ToolTrailing.Chevron, initialState.statusOf(ToolKey.SLEEP_ROUTINE).trailing)
        assertEquals(ToolTrailing.Chevron, initialState.statusOf(ToolKey.TODO).trailing)
        assertTrue(initialState.tools.all { it.state == ToolState.NONE })

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        assertEquals(ToolTrailing.Switch(true), viewModel.uiState.value.statusOf(ToolKey.USAGE_LOG).trailing)
    }

    /**
     * 실패한 공급이 처리하던 신호 뒤에 들어온 refresh를 놓치지 않고 그 신호로 다시 구독하는지 검증
     *
     * Given: Todo 공급이 첫 구독에서는 refresh를 받으면 그 처리 중에 새 refresh가 들어온 뒤 예외, 두 번째 구독부터는 refresh마다 켜짐
     * When: 화면 구독 후 refresh 한 번
     * Then: 추가 refresh 없이 Todo가 ON, 공급 구독은 두 번
     */
    @Test
    fun test_20_failedSourceResubscribesOnRefreshDuringFailure() = runTest {
        /** Given **/
        lateinit var viewModel: MainViewModel
        val todoSource = mockk<ToolStatusSource>()
        every { todoSource.tool } returns ToolKey.TODO
        var subscribeCount = 0
        every { todoSource.status(any()) } answers {
            val refresh = firstArg<Flow<Unit>>()
            subscribeCount++
            if (subscribeCount == 1) {
                refresh.map<Unit, ToolStatus> {
                    viewModel.refresh()
                    throw IllegalStateException("tasks failed")
                }
            } else {
                refresh.map { ToolStatus(ToolKey.TODO, ToolState.ON) }
            }
        }
        viewModel = createViewModel(setOf(usageLogSource, sleepRoutineSource, todoSource))

        /** When **/
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        assertEquals(ToolState.ON, viewModel.uiState.value.statusOf(ToolKey.TODO).state)
        assertEquals(2, subscribeCount)
    }

    /**
     * 메인 동작마다 기능 사용 기록을 남기는지 검증
     *
     * Given: 화면 구독 후 refresh, 기기 사용 기록 켜기는 바로 Done
     * When: 고정 타일로 Todo 열기, 기기 사용 기록 켜기, 계산기 고정과 고정 해제, 캘린더 허용, 수면 루틴 종료, 기록 탭 전환
     * Then: 동작 이름, 대상, 덧붙임(연 위치, 켬)이 담긴 ACTION 기록 7건
     */
    @Test
    fun test_21_actionsRecordFeatureUsage() = runTest {
        /** Given **/
        coEvery { usageLogSource.setEnabled(true) } returns ToolToggleResult.Done
        coEvery { mainRepository.pin(ToolKey.CALCULATOR) } returns PinResult.PINNED
        coEvery { mainRepository.unpin(ToolKey.CALCULATOR) } returns true
        val viewModel = createResumedViewModel()

        /** When **/
        viewModel.openTool(ToolKey.TODO, ToolOpenSource.PINNED)
        viewModel.setToolEnabled(ToolKey.USAGE_LOG, true)
        waitCoroutine()
        viewModel.pinTool(ToolKey.CALCULATOR)
        viewModel.unpinTool(ToolKey.CALCULATOR)
        viewModel.allowPermission(AppPermission.CALENDAR)
        viewModel.stopSleepRoutine()
        viewModel.recordTabSelection(MainTab.RECORDS)
        waitCoroutine()

        /** Then **/
        verify(exactly = 1) {
            featureUsageRepository.record(FeatureUsageKind.ACTION, "open_tool", "TODO", "PINNED")
            featureUsageRepository.record(FeatureUsageKind.ACTION, "toggle_tool", "USAGE_LOG", "on")
            featureUsageRepository.record(FeatureUsageKind.ACTION, "pin_tool", "CALCULATOR", null)
            featureUsageRepository.record(FeatureUsageKind.ACTION, "unpin_tool", "CALCULATOR", null)
            featureUsageRepository.record(FeatureUsageKind.ACTION, "allow_permission", "CALENDAR", null)
            featureUsageRepository.record(FeatureUsageKind.ACTION, "stop_sleep_routine", null, null)
            featureUsageRepository.record(FeatureUsageKind.ACTION, "select_main_tab", "RECORDS", null)
        }
    }

    /**
     * 기능 사용 기록 내보내기 결과를 토스트로 알리는지 검증
     *
     * Given: 첫 내보내기는 파일 경로, 두 번째는 예외
     * When: 내보내기 두 번
     * Then: 저장 위치 토스트(절대 경로 인자), 실패 토스트 순
     */
    @Test
    fun test_22_exportFeatureUsageShowsResult() = runTest {
        /** Given **/
        val file = File("/storage/emulated/0/Android/data/com.black.app/files/feature-usage/feature-usage.jsonl")
        coEvery { featureUsageRepository.exportJsonLines() } returns file andThenThrows IOException("disk full")
        val viewModel = createResumedViewModel()

        /** When **/
        viewModel.exportFeatureUsage()
        waitCoroutine()
        viewModel.exportFeatureUsage()
        waitCoroutine()
        val receivedEvents = viewModel.events.collectValues(count = 2)

        /** Then **/
        assertEquals(
            listOf(
                MainViewModel.EventShowToast(R.string.main_feature_usage_export_done, listOf(file.absolutePath)),
                MainViewModel.EventShowToast(R.string.main_feature_usage_export_failed),
            ),
            receivedEvents,
        )
    }
}
