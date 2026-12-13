package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.chiikawaplayer.data.ChiikawaPlayerRepository
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import com.black.feature.chiikawaplayer.R as ChiikawaPlayerR

/** [ChiikawaPlayerStatusSource]의 설정·알림 접근별 상태와 켜기·끄기 저장 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ChiikawaPlayerStatusSourceTest : BaseTest() {

    @MockK
    lateinit var repository: ChiikawaPlayerRepository

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun TestScope.createSource() = ChiikawaPlayerStatusSource(context, repository, UnconfinedTestDispatcher(testScheduler))

    /**
     * 켜져 있고 알림 접근이 있으면 켜짐인지 검증
     *
     * Given: enabled true, 권한 모두 허용
     * When: 상태 수집
     * Then: ON, Switch(true)
     */
    @Test
    fun test_01_enabledWithListenerIsOn() = runTest {
        /** Given **/
        every { repository.settings } returns flowOf(ChiikawaPlayerSettings(enabled = true))
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.CHIIKAWA_PLAYER, ToolState.ON, trailing = ToolTrailing.Switch(true)), status)
    }

    /**
     * 켜져 있는데 알림 접근이 없으면 확인 필요인지 검증
     *
     * Given: enabled true, 알림 접근 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "알림 접근 허용 필요", Allow(NOTIFICATION_LISTENER)
     */
    @Test
    fun test_02_listenerMissingNeedsAction() = runTest {
        /** Given **/
        every { repository.settings } returns flowOf(ChiikawaPlayerSettings(enabled = true))
        mockPermissionDenied(AppPermission.NOTIFICATION_LISTENER)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.NOTIFICATION_LISTENER), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.NOTIFICATION_LISTENER), status.trailing)
    }

    /**
     * 꺼져 있으면 알림 접근이 없어도 꺼짐인지 검증
     *
     * Given: enabled false, 알림 접근 없음
     * When: 상태 수집
     * Then: OFF, Switch(false)
     */
    @Test
    fun test_03_disabledIsOff() = runTest {
        /** Given **/
        every { repository.settings } returns flowOf(ChiikawaPlayerSettings(enabled = false))
        mockPermissionDenied(AppPermission.NOTIFICATION_LISTENER)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolStatus(ToolKey.CHIIKAWA_PLAYER, ToolState.OFF, trailing = ToolTrailing.Switch(false)), status)
    }

    /**
     * 저장 실패면 치이카와 자동재생 화면과 같은 저장 실패 문구인지 검증
     *
     * Given: saveEnabled(false) 실패
     * When: setEnabled(false)
     * Then: Failed(chiikawa_player_save_failed), saveEnabled(false) 호출
     */
    @Test
    fun test_04_saveFailureReturnsFailed() = runTest {
        /** Given **/
        coEvery { repository.saveEnabled(false) } returns Result.failure(IllegalStateException())

        /** When **/
        val result = createSource().setEnabled(false)

        /** Then **/
        assertEquals(ToolToggleResult.Failed(ChiikawaPlayerR.string.chiikawa_player_save_failed), result)
        coVerify { repository.saveEnabled(false) }
    }

    /**
     * 저장에 성공하면 Done인지 검증
     *
     * Given: saveEnabled(true) 성공
     * When: setEnabled(true)
     * Then: Done
     */
    @Test
    fun test_05_saveSuccessReturnsDone() = runTest {
        /** Given **/
        coEvery { repository.saveEnabled(true) } returns Result.success(Unit)

        /** When **/
        val result = createSource().setEnabled(true)

        /** Then **/
        assertEquals(ToolToggleResult.Done, result)
    }

    /**
     * refresh가 올 때마다 알림 접근을 다시 읽는지 검증
     *
     * Given: enabled true, 알림 접근 없음
     * When: 알림 접근 허용 후 refresh를 한 번 더 보냄
     * Then: NEEDS_ACTION 다음 ON
     */
    @Test
    fun test_06_refreshRereadsListener() = runTest {
        /** Given **/
        every { repository.settings } returns flowOf(ChiikawaPlayerSettings(enabled = true))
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
}
