package com.black.feature.dday.ui

import com.black.core.system.DeviceCalendar
import com.black.feature.dday.R
import com.black.feature.dday.data.DdayRepository
import com.black.feature.dday.data.usecase.DdayLoadResult
import com.black.feature.dday.data.usecase.DdaySettingsData
import com.black.feature.dday.data.usecase.LoadDdayItemsUseCase
import com.black.feature.dday.model.DdayStyle
import com.black.feature.dday.model.DdayStyleField
import com.black.feature.dday.widget.DdayWidgetRefresher
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.impl.annotations.MockK
import io.mockk.justRun
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [DdayViewModel]의 불러오기, 캘린더 선택 저장, 스타일 조절 저장, 사라진 캘린더 정리와 위젯 갱신 요청 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DdayViewModelTest : BaseTest() {

    @MockK
    lateinit var repository: DdayRepository

    @MockK
    lateinit var loadItems: LoadDdayItemsUseCase

    @MockK
    lateinit var refresher: DdayWidgetRefresher

    private val calendars = listOf(
        DeviceCalendar(id = 3, displayName = "개인", accountName = "me@example.com", color = 0xFF112233.toInt()),
        DeviceCalendar(id = 5, displayName = "회사", accountName = "work@example.com", color = 0xFF445566.toInt()),
    )
    private val loadedPreview = DdayLoadResult.Loaded(emptyList())

    @Before
    fun setupDefaults() {
        coEvery { loadItems.loadWithCalendars() } returns DdaySettingsData(calendars, loadedPreview)
        coEvery { repository.getExcludedCalendarIds() } returns setOf(5L)
        coEvery { repository.retainExcludedCalendarIds(any()) } returns Result.success(Unit)
        coEvery { repository.getStyle() } returns DdayStyle()
        coEvery { repository.saveStyle(any()) } returns Result.success(Unit)
        coEvery { repository.setCalendarExcluded(any(), any()) } returns Result.success(Unit)
        coEvery { loadItems.load() } returns loadedPreview
        justRun { refresher.requestRefresh() }
    }

    private fun createViewModel() = DdayViewModel(repository, loadItems, refresher)

    /** 불러오기를 끝낸 ViewModel */
    private fun createLoadedViewModel() = createViewModel().also {
        it.refresh()
        waitCoroutine()
    }

    /**
     * 불러오기가 권한, 캘린더 선택 상태, 스타일, 미리보기를 상태에 반영하는지 검증
     *
     * Given: 캘린더 2개(5번 제외), 제목 글씨 30인 스타일, 미리보기 Loaded
     * When: refresh
     * Then: permissionGranted true, included는 [true, false], style·preview 반영, loaded true, 제외 목록 정리 없음
     */
    @Test
    fun test_01_refreshLoadsPermissionCalendarsStylePreview() = runTest {
        /** Given **/
        val style = DdayStyle().with(DdayStyleField.TITLE_TEXT_SIZE, 30)
        coEvery { repository.getStyle() } returns style
        val viewModel = createViewModel()
        assertFalse(viewModel.uiState.value.loaded)

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        val state = viewModel.uiState.value
        assertTrue(state.loaded)
        assertTrue(state.permissionGranted)
        assertEquals(listOf(true, false), state.calendars.map { it.included })
        assertEquals(calendars, state.calendars.map { it.calendar })
        assertEquals(style, state.style)
        assertEquals(loadedPreview, state.preview)
        coVerify(exactly = 0) { repository.retainExcludedCalendarIds(any()) }
    }

    /**
     * 권한이 없으면 캘린더 목록을 비우고 권한 없음 상태가 되는지 검증
     *
     * Given: 캘린더 목록 null, 미리보기 NoPermission
     * When: refresh
     * Then: permissionGranted false, calendars 비어 있음, preview NoPermission, 제외 목록 정리 없음
     */
    @Test
    fun test_02_refreshWithoutPermission() = runTest {
        /** Given **/
        coEvery { loadItems.loadWithCalendars() } returns DdaySettingsData(null, DdayLoadResult.NoPermission)
        val viewModel = createViewModel()

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        val state = viewModel.uiState.value
        assertTrue(state.loaded)
        assertFalse(state.permissionGranted)
        assertTrue(state.calendars.isEmpty())
        assertEquals(DdayLoadResult.NoPermission, state.preview)
        coVerify(exactly = 0) { repository.retainExcludedCalendarIds(any()) }
    }

    /**
     * 제외했던 캘린더를 다시 켜면 저장하고 상태·미리보기를 갱신하되 위젯은 바로 갱신하지 않는지 검증
     *
     * Given: 5번 캘린더가 제외된 불러오기 완료 상태
     * When: setCalendarIncluded(5, true)
     * Then: setCalendarExcluded(5, false) 호출, 5번 included true, 미리보기 다시 조회, 위젯 갱신 요청 없음
     */
    @Test
    fun test_03_setCalendarIncludedSavesAndReloadsPreview() = runTest {
        /** Given **/
        val viewModel = createLoadedViewModel()

        /** When **/
        viewModel.setCalendarIncluded(5, true)
        waitCoroutine()

        /** Then **/
        coVerify(exactly = 1) {
            repository.setCalendarExcluded(5, false)
            loadItems.load()
        }
        assertEquals(listOf(true, true), viewModel.uiState.value.calendars.map { it.included })
        verify(exactly = 0) { refresher.requestRefresh() }
    }

    /**
     * 범위 끝에서는 저장하지 않고, 범위 안에서는 값을 바꿔 저장하는지 검증
     *
     * Given: 제목 글씨 48(최댓값)로 불러온 상태
     * When: adjustStyle(TITLE_TEXT_SIZE, +1), 이어서 제목 글씨 16에서 +1
     * Then: 48은 그대로이고 saveStyle 호출 없음, 16은 17로 saveStyle 호출, 위젯 갱신 요청 없음
     */
    @Test
    fun test_04_adjustStyleClampsAndSaves() = runTest {
        /** Given **/
        coEvery { repository.getStyle() } returns DdayStyle().with(DdayStyleField.TITLE_TEXT_SIZE, 48)
        val maxViewModel = createLoadedViewModel()

        /** When **/
        maxViewModel.adjustStyle(DdayStyleField.TITLE_TEXT_SIZE, 1)
        waitCoroutine()

        /** Then **/
        assertEquals(48, maxViewModel.uiState.value.style.titleTextSize)
        coVerify(exactly = 0) { repository.saveStyle(any()) }

        /** Given **/
        coEvery { repository.getStyle() } returns DdayStyle()
        val viewModel = createLoadedViewModel()

        /** When **/
        viewModel.adjustStyle(DdayStyleField.TITLE_TEXT_SIZE, 1)
        waitCoroutine()

        /** Then **/
        assertEquals(17, viewModel.uiState.value.style.titleTextSize)
        coVerify(exactly = 1) { repository.saveStyle(DdayStyle().with(DdayStyleField.TITLE_TEXT_SIZE, 17)) }
        verify(exactly = 0) { refresher.requestRefresh() }
    }

    /**
     * 스타일 저장이 실패하면 토스트 이벤트를 보내고 값을 되돌리는지 검증
     *
     * Given: 저장이 실패를 돌려주는 상태
     * When: adjustStyle(TITLE_TEXT_SIZE, +1)
     * Then: EventShowToast(R.string.dday_save_failed), 제목 글씨 16 유지
     */
    @Test
    fun test_05_saveFailureShowsToast() = runTest {
        /** Given **/
        coEvery { repository.saveStyle(any()) } returns Result.failure(IllegalStateException("저장 실패"))
        val viewModel = createLoadedViewModel()

        /** When **/
        val events = collectDuring(viewModel.events) {
            viewModel.adjustStyle(DdayStyleField.TITLE_TEXT_SIZE, 1)
            waitCoroutine()
        }

        /** Then **/
        assertEquals(listOf(DdayViewModel.EventShowToast(R.string.dday_save_failed)), events)
        assertEquals(16, viewModel.uiState.value.style.titleTextSize)
    }

    /**
     * 위젯 갱신이 수신기 갱신 요청으로 이어지는지 검증
     *
     * Given: 불러오기 완료 상태
     * When: refreshWidget
     * Then: refresher.requestRefresh() 1번
     */
    @Test
    fun test_06_refreshWidgetRequestsRefresh() = runTest {
        /** Given **/
        val viewModel = createLoadedViewModel()

        /** When **/
        viewModel.refreshWidget()

        /** Then **/
        verify(exactly = 1) { refresher.requestRefresh() }
    }

    /**
     * 캘린더 선택 저장이 실패하면 토스트를 보내고 상태를 그대로 두는지 검증
     *
     * Given: 5번 캘린더가 제외된 불러오기 완료 상태, 저장 실패
     * When: setCalendarIncluded(5, true)
     * Then: EventShowToast(R.string.dday_save_failed), included [true, false] 유지, 미리보기 재조회 없음
     */
    @Test
    fun test_07_calendarSaveFailureShowsToastAndKeepsState() = runTest {
        /** Given **/
        val viewModel = createLoadedViewModel()
        coEvery { repository.setCalendarExcluded(any(), any()) } returns Result.failure(IllegalStateException("저장 실패"))

        /** When **/
        val events = collectDuring(viewModel.events) {
            viewModel.setCalendarIncluded(5, true)
            waitCoroutine()
        }

        /** Then **/
        assertEquals(listOf(DdayViewModel.EventShowToast(R.string.dday_save_failed)), events)
        assertEquals(listOf(true, false), viewModel.uiState.value.calendars.map { it.included })
        coVerify(exactly = 0) { loadItems.load() }
    }

    /**
     * 기기에서 사라진 캘린더 id를 제외 목록에서 지우는지 검증
     *
     * Given: 제외 목록 {5, 9}, 기기 캘린더 3·5
     * When: refresh
     * Then: retainExcludedCalendarIds({3, 5}) 호출, 5번은 제외 상태로 표시
     */
    @Test
    fun test_08_refreshRemovesMissingExcludedCalendars() = runTest {
        /** Given **/
        coEvery { repository.getExcludedCalendarIds() } returns setOf(5L, 9L)
        val viewModel = createViewModel()

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        coVerify(exactly = 1) { repository.retainExcludedCalendarIds(setOf(3L, 5L)) }
        assertEquals(listOf(true, false), viewModel.uiState.value.calendars.map { it.included })
    }

    /**
     * 캘린더 조회가 실패하면 제외 목록을 정리하지 않는지 검증
     *
     * Given: 제외 목록 {5, 9}, 권한은 있으나 캘린더 목록 조회 실패(null)
     * When: refresh
     * Then: retainExcludedCalendarIds 호출 없음, permissionGranted true, calendars 비어 있음
     */
    @Test
    fun test_09_calendarQueryFailureKeepsExcludedCalendars() = runTest {
        /** Given **/
        coEvery { repository.getExcludedCalendarIds() } returns setOf(5L, 9L)
        coEvery { loadItems.loadWithCalendars() } returns DdaySettingsData(null, loadedPreview)
        val viewModel = createViewModel()

        /** When **/
        viewModel.refresh()
        waitCoroutine()

        /** Then **/
        coVerify(exactly = 0) { repository.retainExcludedCalendarIds(any()) }
        assertTrue(viewModel.uiState.value.permissionGranted)
        assertTrue(viewModel.uiState.value.calendars.isEmpty())
    }
}
