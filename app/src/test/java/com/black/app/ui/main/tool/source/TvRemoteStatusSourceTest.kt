package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.bluetooth.HidRemoteState
import com.black.core.util.AppPermission
import com.black.feature.tvremote.data.TvRemoteRepository
import com.black.feature.tvremote.model.TvRemoteSettings
import com.black.feature.tvremote.service.TvRemoteController
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.mockkObject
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
import com.black.feature.tvremote.R as TvRemoteR

/** [TvRemoteStatusSource]의 대상 기기·연결 상태·근처 기기 권한별 상태 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TvRemoteStatusSourceTest : BaseTest() {

    @MockK
    lateinit var repository: TvRemoteRepository

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val livingRoomTv = TvRemoteSettings(targetAddress = "00:11:22:33:44:55", targetName = "거실 TV")

    private fun TestScope.createSource() = TvRemoteStatusSource(context, repository, UnconfinedTestDispatcher(testScheduler))

    /** 서비스의 HID 연결 상태와 저장된 대상 기기 설정 */
    private fun givenTvRemote(connectionState: HidRemoteState, settings: TvRemoteSettings) {
        mockkObject(TvRemoteController)
        every { TvRemoteController.connectionState } returns MutableStateFlow(connectionState)
        every { repository.settings } returns flowOf(settings)
    }

    /**
     * 연결됐으면 켜짐과 대상 기기 이름인지 검증
     *
     * Given: CONNECTED, 대상 기기 "거실 TV", 권한 모두 허용
     * When: 상태 수집
     * Then: ON, "연결됨 · 거실 TV"
     */
    @Test
    fun test_01_connectedShowsTargetName() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.CONNECTED, livingRoomTv)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.TV_REMOTE, ToolState.ON, summary = listOf(ToolText(R.string.main_status_connected_to, listOf("거실 TV")))),
            status,
        )
    }

    /**
     * 대상 기기가 있는데 연결되지 않았으면 꺼짐과 연결 안 됨인지 검증
     *
     * Given: REGISTERED, 대상 기기 있음, 권한 모두 허용
     * When: 상태 수집
     * Then: OFF, "연결 안 됨"
     */
    @Test
    fun test_02_targetNotConnectedIsOff() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.REGISTERED, livingRoomTv)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.TV_REMOTE, ToolState.OFF, summary = listOf(ToolText(TvRemoteR.string.tv_remote_connection_disconnected))),
            status,
        )
    }

    /**
     * 대상 기기가 없으면 근처 기기 권한이 없어도 꺼짐과 대상 기기 없음인지 검증
     *
     * Given: 대상 기기 없음, 근처 기기 권한 없음
     * When: 상태 수집
     * Then: OFF, "대상 기기 없음"
     */
    @Test
    fun test_03_noTargetIsOff() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.UNREGISTERED, TvRemoteSettings())
        mockPermissionDenied(AppPermission.NEARBY_DEVICES)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.TV_REMOTE, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_target_device))),
            status,
        )
    }

    /**
     * 대상 기기가 있는데 근처 기기 권한이 없으면 확인 필요인지 검증
     *
     * Given: 대상 기기 있음, 근처 기기 권한 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "근처 기기 허용 필요", Allow(NEARBY_DEVICES)
     */
    @Test
    fun test_04_nearbyDevicesMissingNeedsAction() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.UNREGISTERED, livingRoomTv)
        mockPermissionDenied(AppPermission.NEARBY_DEVICES)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.NEARBY_DEVICES), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.NEARBY_DEVICES), status.trailing)
    }

    /**
     * 연결 중이면 꺼짐과 연결 중 문구인지 검증
     *
     * Given: CONNECTING, 대상 기기 "거실 TV", 권한 모두 허용
     * When: 상태 수집
     * Then: OFF, "연결 중"
     */
    @Test
    fun test_05_connectingShowsConnecting() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.CONNECTING, livingRoomTv)
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.TV_REMOTE, ToolState.OFF, summary = listOf(ToolText(TvRemoteR.string.tv_remote_connection_connecting))),
            status,
        )
    }

    /**
     * 대상 기기 이름 없이 연결됐으면 켜짐과 연결됨 문구만인지 검증
     *
     * Given: CONNECTED, 대상 기기 주소만 있고 이름 없음, 권한 모두 허용
     * When: 상태 수집
     * Then: ON, "연결됨"
     */
    @Test
    fun test_06_connectedWithoutNameShowsConnected() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.CONNECTED, TvRemoteSettings(targetAddress = "00:11:22:33:44:55", targetName = null))
        mockAllPermissionsGranted()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.TV_REMOTE, ToolState.ON, summary = listOf(ToolText(TvRemoteR.string.tv_remote_connection_connected))),
            status,
        )
    }

    /**
     * refresh가 올 때마다 근처 기기 권한을 다시 읽는지 검증
     *
     * Given: 대상 기기 있음, 연결 안 됨, 근처 기기 권한 없음
     * When: 근처 기기 권한 허용 후 refresh를 한 번 더 보냄
     * Then: NEEDS_ACTION 다음 OFF
     */
    @Test
    fun test_07_refreshRereadsNearbyDevices() = runTest {
        /** Given **/
        givenTvRemote(HidRemoteState.UNREGISTERED, livingRoomTv)
        mockPermissionDenied(AppPermission.NEARBY_DEVICES)
        val refresh = MutableSharedFlow<Unit>(replay = 1)
        refresh.emit(Unit)

        /** When **/
        val statuses = collectDuring(createSource().status(refresh)) {
            every { AppPermission.NEARBY_DEVICES.isGranted(any()) } returns true
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(listOf(ToolState.NEEDS_ACTION, ToolState.OFF), statuses.map { it.state })
    }
}
