package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.R
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.data.usecase.UsageLogCollectionController
import com.black.feature.usagelog.model.LastSendResult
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
import com.black.feature.usagelog.R as UsageLogR

/** [UsageLogStatusSource]의 수집 켜짐·마지막 전송·권한별 상태와 켜기·끄기 위임 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogStatusSourceTest : BaseTest() {

    @MockK
    lateinit var settingsRepository: UsageLogSettingsRepository

    @MockK
    lateinit var collectionController: UsageLogCollectionController

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun TestScope.createSource() =
        UsageLogStatusSource(context, settingsRepository, collectionController, UnconfinedTestDispatcher(testScheduler))

    /** 수집 켜짐 여부와 마지막 전송 결과 설정 */
    private fun givenCollection(enabled: Boolean, lastSendResult: LastSendResult? = null) {
        every { settingsRepository.collectionEnabled } returns MutableStateFlow(enabled)
        every { settingsRepository.lastSendResult } returns MutableStateFlow(lastSendResult)
    }

    /**
     * 수집이 꺼져 있으면 꺼짐과 꺼진 스위치인지 검증
     *
     * Given: 수집 꺼짐, 알림 접근 없음
     * When: 상태 수집
     * Then: OFF, Switch(false)
     */
    @Test
    fun test_01_disabledIsOffSwitch() = runTest {
        /** Given **/
        givenCollection(enabled = false)
        mockPermissionDenied(AppPermission.NOTIFICATION_LISTENER)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.USAGE_LOG, ToolState.OFF, trailing = ToolTrailing.Switch(false)), status)
    }

    /**
     * 켜져 있으면 마지막 전송 시각이 보이는지 검증
     *
     * Given: 수집 켜짐, 23:40 전송 성공, 권한 모두 허용
     * When: 상태 수집
     * Then: ON, Switch(true), "마지막 전송 23:40"
     */
    @Test
    fun test_02_enabledShowsLastSend() = runTest {
        /** Given **/
        givenCollection(enabled = true, lastSendResult = LastSendResult(todayAt(23, 40), success = true))
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(
                ToolKey.USAGE_LOG,
                ToolState.ON,
                summary = listOf(ToolText(R.string.main_status_last_send, listOf(ToolClockTime(todayAt(23, 40))))),
                trailing = ToolTrailing.Switch(true),
            ),
            status,
        )
    }

    /**
     * 마지막 전송이 실패면 전송 실패 시각이 보이는지 검증
     *
     * Given: 수집 켜짐, 23:40 전송 실패
     * When: 상태 수집
     * Then: "전송 실패 23:40"
     */
    @Test
    fun test_03_sendFailureShowsFailedTime() = runTest {
        /** Given **/
        givenCollection(enabled = true, lastSendResult = LastSendResult(todayAt(23, 40), success = false))
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(listOf(ToolText(R.string.main_status_send_failed, listOf(ToolClockTime(todayAt(23, 40))))), status.summary)
    }

    /**
     * 켜져 있는데 알림 접근이 없으면 확인 필요인지 검증
     *
     * Given: 수집 켜짐, 알림 접근 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "알림 접근 허용 필요", Allow(NOTIFICATION_LISTENER)
     */
    @Test
    fun test_04_notificationListenerMissingNeedsAction() = runTest {
        /** Given **/
        givenCollection(enabled = true)
        mockPermissionDenied(AppPermission.NOTIFICATION_LISTENER)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.NOTIFICATION_LISTENER), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.NOTIFICATION_LISTENER), status.trailing)
    }

    /**
     * refresh가 오면 권한을 다시 읽는지 검증
     *
     * Given: 수집 켜짐, 처음엔 알림 접근 없음
     * When: 알림 접근을 허용한 뒤 refresh
     * Then: NEEDS_ACTION 다음 ON
     */
    @Test
    fun test_05_refreshRereadsPermission() = runTest {
        /** Given **/
        givenCollection(enabled = true)
        mockPermissionDenied(AppPermission.NOTIFICATION_LISTENER)
        val refresh = MutableSharedFlow<Unit>(replay = 1)
        refresh.emit(Unit)

        /** When **/
        val statuses = collectDuring(createSource().status(refresh)) {
            every { AppPermission.NOTIFICATION_LISTENER.isGranted(any()) } returns true
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(listOf(ToolState.NEEDS_ACTION, ToolState.ON), statuses.map { it.state })
    }

    /**
     * 켜기 실패면 기기 사용 기록 화면과 같은 저장 실패 문구인지 검증
     *
     * Given: enable 실패
     * When: setEnabled(true)
     * Then: Failed(usage_log_save_failed), disable 호출 없음
     */
    @Test
    fun test_06_enableFailureReturnsFailed() = runTest {
        /** Given **/
        coEvery { collectionController.enable() } returns Result.failure(IllegalStateException())

        /** When **/
        val result = createSource().setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Failed(UsageLogR.string.usage_log_save_failed), result)
        coVerify(exactly = 0) { collectionController.disable() }
    }

    /**
     * 끄기는 disable에 위임하는지 검증
     *
     * Given: disable 성공
     * When: setEnabled(false)
     * Then: Done, disable 호출, enable 호출 없음
     */
    @Test
    fun test_07_disableDelegatesToController() = runTest {
        /** Given **/
        coEvery { collectionController.disable() } returns Result.success(Unit)

        /** When **/
        val result = createSource().setEnabled(false)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
        coVerify { collectionController.disable() }
        coVerify(exactly = 0) { collectionController.enable() }
    }

    /**
     * 켜져 있는데 사용 정보 접근이 없으면 확인 필요인지 검증
     *
     * Given: 수집 켜짐, 사용 정보 접근만 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "사용 정보 접근 허용 필요", Allow(USAGE_ACCESS)
     */
    @Test
    fun test_08_usageAccessMissingNeedsAction() = runTest {
        /** Given **/
        givenCollection(enabled = true)
        mockPermissionDenied(AppPermission.USAGE_ACCESS)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.USAGE_ACCESS), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.USAGE_ACCESS), status.trailing)
    }

    /**
     * 켜기 성공이면 Done인지 검증
     *
     * Given: enable 성공
     * When: setEnabled(true)
     * Then: Done, enable 호출, disable 호출 없음
     */
    @Test
    fun test_09_enableSuccessReturnsDone() = runTest {
        /** Given **/
        coEvery { collectionController.enable() } returns Result.success(Unit)

        /** When **/
        val result = createSource().setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
        coVerify { collectionController.enable() }
        coVerify(exactly = 0) { collectionController.disable() }
    }
}
