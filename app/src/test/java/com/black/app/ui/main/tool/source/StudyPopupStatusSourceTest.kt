package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.service.ForegroundServiceControl
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.studypopup.data.StudyPopupRepository
import com.black.feature.studypopup.data.StudyPopupToggle
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [StudyPopupStatusSource]의 표시 설정·내용 개수·권한·상시 서비스 실행 설정별 상태와 켜기·끄기 위임 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class StudyPopupStatusSourceTest : BaseTest() {

    @MockK
    lateinit var toggle: StudyPopupToggle

    @MockK
    lateinit var repository: StudyPopupRepository

    @MockK
    lateinit var foregroundServiceControl: ForegroundServiceControl

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun TestScope.createSource() =
        StudyPopupStatusSource(context, toggle, repository, foregroundServiceControl, UnconfinedTestDispatcher(testScheduler))

    /** 표시 설정, 상시 서비스 실행 설정(앱 설치 알림), 내용 개수 설정 */
    private fun givenStudyPopup(enabled: Boolean, serviceActivated: Boolean = true, contentCount: Int = 12) {
        every { toggle.enabled } returns MutableStateFlow(enabled)
        every { foregroundServiceControl.activated } returns MutableStateFlow(serviceActivated)
        coEvery { repository.countContents() } returns contentCount
    }

    private fun contentsText(count: Int) = ToolText(R.string.main_status_contents, listOf(count))

    /**
     * 꺼져 있으면 꺼짐과 내용 개수인지 검증
     *
     * Given: 표시 설정 꺼짐, 내용 12개, 다른 앱 위에 표시 없음
     * When: 상태 수집
     * Then: OFF, Switch(false), "내용 12개"
     */
    @Test
    fun test_01_disabledShowsContents() = runTest {
        /** Given **/
        givenStudyPopup(enabled = false)
        mockPermissionDenied(AppPermission.OVERLAY)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.STUDY_POPUP, ToolState.OFF, summary = listOf(contentsText(12)), trailing = ToolTrailing.Switch(false)),
            status,
        )
    }

    /**
     * 켜져 있고 조건을 다 갖추면 켜짐인지 검증
     *
     * Given: 표시 설정 켜짐, 상시 서비스 실행 설정 켜짐, 내용 12개, 권한 모두 허용
     * When: 상태 수집
     * Then: ON, Switch(true), "내용 12개"
     */
    @Test
    fun test_02_enabledWithAllConditionsIsOn() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.STUDY_POPUP, ToolState.ON, summary = listOf(contentsText(12)), trailing = ToolTrailing.Switch(true)),
            status,
        )
    }

    /**
     * 켜져 있는데 다른 앱 위에 표시가 없으면 허용 버튼 확인 필요인지 검증
     *
     * Given: 표시 설정 켜짐, 다른 앱 위에 표시 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "다른 앱 위에 표시 허용 필요", Allow(OVERLAY)
     */
    @Test
    fun test_03_overlayMissingNeedsAction() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true)
        mockPermissionDenied(AppPermission.OVERLAY)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.OVERLAY), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.OVERLAY), status.trailing)
    }

    /**
     * 켜져 있는데 상시 서비스 실행 설정이 꺼져 있으면 꺾쇠 확인 필요인지 검증
     *
     * Given: 표시 설정 켜짐, 앱 설치 알림 실행 설정 꺼짐, 권한 모두 허용
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "앱 설치 알림이 꺼져 있어 동작하지 않음", 꺾쇠
     */
    @Test
    fun test_04_serviceDeactivatedNeedsAction() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true, serviceActivated = false)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(ToolText(R.string.main_reason_service_off), status.needsActionReason)
        assertEquals(ToolTrailing.Chevron, status.trailing)
    }

    /**
     * 실행 설정은 켜졌지만 배터리 최적화 제외가 없으면 허용 버튼 확인 필요인지 검증
     *
     * Given: 표시 설정 켜짐, 앱 설치 알림 실행 설정 켜짐, 배터리 최적화 제외만 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "배터리 최적화 제외 허용 필요", Allow(BATTERY_OPTIMIZATION), "내용 12개"
     */
    @Test
    fun test_05_batteryOptimizationMissingNeedsAction() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true)
        mockPermissionDenied(AppPermission.BATTERY_OPTIMIZATION)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.BATTERY_OPTIMIZATION), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.BATTERY_OPTIMIZATION), status.trailing)
        assertEquals(listOf(contentsText(12)), status.summary)
    }

    /**
     * 켜져 있는데 내용이 없으면 개수 글 없이 꺾쇠 확인 필요인지 검증
     *
     * Given: 표시 설정 켜짐, 내용 0개, 권한 모두 허용
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "저장된 내용 없음", 꺾쇠, 상태 글 없음
     */
    @Test
    fun test_06_noContentsNeedsAction() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true, contentCount = 0)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(ToolText(R.string.main_reason_no_contents), status.needsActionReason)
        assertEquals(ToolTrailing.Chevron, status.trailing)
        assertEquals(emptyList<ToolText>(), status.summary)
    }

    /**
     * 실행 설정과 배터리 최적화 제외를 갖췄으면 서비스가 아직 뜨기 전이어도 켜짐인지 검증
     *
     * Given: 표시 설정 켜짐, 실행 설정 켜짐, 권한 모두 허용, 상시 서비스 아직 실행 전
     * When: 상태 수집
     * Then: ON, Switch(true)
     */
    @Test
    fun test_07_serviceNotYetRunningIsOn() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true)
        every { foregroundServiceControl.running } returns MutableStateFlow(false)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.ON, status.state)
        assertEquals(ToolTrailing.Switch(true), status.trailing)
    }

    /**
     * 내용 개수 조회에서 예외가 나면 개수 글만 빼고 켜짐인지 검증
     *
     * Given: 표시 설정 켜짐, 권한 모두 허용, 내용 개수 조회가 IllegalStateException
     * When: 상태 수집
     * Then: ON, 상태 글 없음
     */
    @Test
    fun test_08_contentCountFailureOmitsCount() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true)
        coEvery { repository.countContents() } throws IllegalStateException()
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.STUDY_POPUP, ToolState.ON, trailing = ToolTrailing.Switch(true)), status)
    }

    /**
     * refresh가 올 때마다 내용 개수를 다시 읽는지 검증
     *
     * Given: 표시 설정 켜짐, 권한 모두 허용, 내용 개수 첫 조회 0개, 두 번째 조회 3개
     * When: refresh를 한 번 더 보냄
     * Then: NEEDS_ACTION 다음 ON("내용 3개")
     */
    @Test
    fun test_09_refreshRereadsContentCount() = runTest {
        /** Given **/
        givenStudyPopup(enabled = true)
        coEvery { repository.countContents() } returnsMany listOf(0, 3)
        mockAllPermissionsGranted()
        val refresh = MutableSharedFlow<Unit>(replay = 1)
        refresh.emit(Unit)

        /** When **/
        val statuses = collectDuring(createSource().status(refresh)) {
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(listOf(ToolState.NEEDS_ACTION, ToolState.ON), statuses.map { it.state })
        assertEquals(listOf(contentsText(3)), statuses.last().summary)
    }

    /**
     * 켜기·끄기를 StudyPopupToggle에 위임하는지 검증
     *
     * Given: StudyPopupToggle.setEnabled(true)가 PermissionRequired(OVERLAY) 반환
     * When: setEnabled(true)
     * Then: 같은 결과, StudyPopupToggle.setEnabled(true) 호출
     */
    @Test
    fun test_10_setEnabledDelegatesToToggle() = runTest {
        /** Given **/
        coEvery { toggle.setEnabled(true) } returns ToolToggleResult.PermissionRequired(AppPermission.OVERLAY)

        /** When **/
        val result = createSource().setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.PermissionRequired(AppPermission.OVERLAY), result)
        coVerify { toggle.setEnabled(true) }
    }
}
