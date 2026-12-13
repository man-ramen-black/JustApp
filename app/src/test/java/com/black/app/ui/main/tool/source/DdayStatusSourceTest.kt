package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.util.AppPermission
import com.black.feature.dday.data.usecase.DdayLoadResult
import com.black.feature.dday.data.usecase.LoadDdayItemsUseCase
import com.black.feature.dday.model.DdayItem
import com.black.feature.dday.widget.DdayWidgetRefresher
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [DdayStatusSource]의 위젯 유무·첫 일정·캘린더 권한별 상태와 다시 구독할 때의 첫 값 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DdayStatusSourceTest : BaseTest() {

    @MockK
    lateinit var widgetRefresher: DdayWidgetRefresher

    @MockK
    lateinit var loadDdayItems: LoadDdayItemsUseCase

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun TestScope.createSource() =
        DdayStatusSource(context, widgetRefresher, loadDdayItems, UnconfinedTestDispatcher(testScheduler))

    private fun item(label: String, title: String?) =
        DdayItem(eventId = 1L, title = title, label = label, dateText = "", begin = 0L, end = 0L)

    /**
     * 놓인 위젯이 없으면 꺼짐인지 검증
     *
     * Given: 위젯 없음
     * When: 상태 수집
     * Then: OFF, "위젯 없음", 일정 조회 안 함
     */
    @Test
    fun test_01_noWidgetIsOff() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns false

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.DDAY, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_widget))), status)
        coVerify(exactly = 0) { loadDdayItems.load() }
    }

    /**
     * 위젯이 있으면 첫 일정의 남은 날짜와 제목이 보이는지 검증
     *
     * Given: 위젯 있음, 일정 "D-12 가족 여행", "D-30 친구 생일"
     * When: 상태 수집
     * Then: ON, "D-12 가족 여행"
     */
    @Test
    fun test_02_loadedShowsFirstItem() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true
        coEvery { loadDdayItems.load() } returns DdayLoadResult.Loaded(listOf(item("D-12", "가족 여행"), item("D-30", "친구 생일")))

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.DDAY, ToolState.ON, summary = listOf(ToolText(R.string.main_status_dday_item, listOf("D-12", "가족 여행")))),
            status,
        )
    }

    /**
     * 위젯이 있는데 캘린더 권한이 없으면 확인 필요인지 검증
     *
     * Given: 위젯 있음, 일정 조회 결과 권한 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "캘린더 허용 필요", Allow(CALENDAR)
     */
    @Test
    fun test_03_noPermissionNeedsAction() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true
        coEvery { loadDdayItems.load() } returns DdayLoadResult.NoPermission

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.CALENDAR), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.CALENDAR), status.trailing)
    }

    /**
     * 다가오는 일정이 없으면 일정 없음이 보이는지 검증
     *
     * Given: 위젯 있음, 일정 0개
     * When: 상태 수집
     * Then: ON, "다가오는 일정 없음"
     */
    @Test
    fun test_04_emptyItemsShowsNoUpcomingEvent() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true
        coEvery { loadDdayItems.load() } returns DdayLoadResult.Loaded(emptyList())

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(ToolState.ON, status.state)
        assertEquals(listOf(ToolText(R.string.main_status_no_upcoming_event)), status.summary)
    }

    /**
     * 제목 없는 일정은 위젯과 같은 제목 없음 문구를 쓰는지 검증
     *
     * Given: 위젯 있음, 제목 없는 일정 "D-3"
     * When: 상태 수집
     * Then: "D-3 (제목 없음)"
     */
    @Test
    fun test_05_untitledItemUsesWidgetText() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true
        coEvery { loadDdayItems.load() } returns DdayLoadResult.Loaded(listOf(item("D-3", null)))

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(listOf(ToolText(R.string.main_status_dday_item, listOf("D-3", "(제목 없음)"))), status.summary)
    }

    /**
     * 일정 조회가 실패면 켜짐과 일정 불러오기 실패인지 검증
     *
     * Given: 위젯 있음, 일정 조회 결과 Failed
     * When: 상태 수집
     * Then: ON, "일정 불러오기 실패"
     */
    @Test
    fun test_06_loadFailedShowsFailure() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true
        coEvery { loadDdayItems.load() } returns DdayLoadResult.Failed

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.DDAY, ToolState.ON, summary = listOf(ToolText(R.string.main_status_dday_load_failed))),
            status,
        )
    }

    /**
     * 일정 조회에서 예외가 나면 조회 실패와 같게 표시하는지 검증
     *
     * Given: 위젯 있음, 일정 조회가 SecurityException
     * When: 상태 수집
     * Then: ON, "일정 불러오기 실패"
     */
    @Test
    fun test_07_loadExceptionShowsFailure() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true
        coEvery { loadDdayItems.load() } throws SecurityException()

        /** When **/
        val status = createSource().status(flowOf(Unit)).last()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.DDAY, ToolState.ON, summary = listOf(ToolText(R.string.main_status_dday_load_failed))),
            status,
        )
    }

    /**
     * 위젯 조회에서 예외가 나면 상태 없음을 내고 다음 refresh 상태가 이어 나오는지 검증
     *
     * Given: 위젯 조회가 첫 번째는 IllegalStateException, 두 번째는 위젯 없음
     * When: refresh 두 번
     * Then: 구독 직후 상태 없음, 첫 refresh의 상태 없음, 두 번째 refresh의 OFF("위젯 없음") 순
     */
    @Test
    fun test_08_widgetQueryFailureKeepsFlow() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } throws IllegalStateException() andThen false

        /** When **/
        val statuses = createSource().status(flowOf(Unit, Unit)).toList()

        /** Then **/
        assertEquals(
            listOf(
                ToolStatus(ToolKey.DDAY),
                ToolStatus(ToolKey.DDAY),
                ToolStatus(ToolKey.DDAY, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_widget))),
            ),
            statuses,
        )
    }

    /**
     * refresh가 올 때마다 위젯 유무를 다시 읽는지 검증
     *
     * Given: 위젯 조회가 첫 번째는 없음, 두 번째는 있음, 일정 없음
     * When: refresh 두 번
     * Then: 구독 직후 상태 없음 다음 OFF, ON, 위젯 2번 조회
     */
    @Test
    fun test_09_refreshRereadsWidgets() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returnsMany listOf(false, true)
        coEvery { loadDdayItems.load() } returns DdayLoadResult.Loaded(emptyList())

        /** When **/
        val statuses = createSource().status(flowOf(Unit, Unit)).toList()

        /** Then **/
        assertEquals(listOf(ToolState.NONE, ToolState.OFF, ToolState.ON), statuses.map { it.state })
        coVerify(exactly = 2) { widgetRefresher.hasWidgets() }
    }

    /**
     * 위젯과 일정 조회가 끝나기 전에 상태 없음을 먼저 내는지 검증
     *
     * Given: 위젯 조회가 끝나지 않음
     * When: 상태 수집
     * Then: 첫 값이 상태 없음
     */
    @Test
    fun test_10_emitsNoneBeforeQueries() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } coAnswers { awaitCancellation() }

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.DDAY), status)
    }

    /**
     * 다시 구독하면 직전에 읽은 상태를 먼저 내는지 검증
     *
     * Given: 위젯 있음, 캘린더 권한 없음, 첫 구독에서 refresh 한 번으로 확인 필요를 읽은 공급
     * When: 같은 공급을 다시 구독하고 위젯 조회가 끝나지 않음
     * Then: 다시 구독한 첫 값이 상태 없음이 아니라 직전의 확인 필요(Allow(CALENDAR))
     */
    @Test
    fun test_11_resubscribeEmitsLastStatusFirst() = runTest {
        /** Given **/
        coEvery { widgetRefresher.hasWidgets() } returns true coAndThen { awaitCancellation() }
        coEvery { loadDdayItems.load() } returns DdayLoadResult.NoPermission
        val source = createSource()
        val loaded = source.status(flowOf(Unit)).last()

        /** When **/
        val resubscribed = source.status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(permissionRequiredStatus(ToolKey.DDAY, AppPermission.CALENDAR), loaded)
        assertEquals(loaded, resubscribed)
    }
}
