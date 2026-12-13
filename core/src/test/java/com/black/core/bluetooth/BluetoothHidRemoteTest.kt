package com.black.core.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import java.util.concurrent.Executor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.RuntimeEnvironment

/** [BluetoothHidRemote]의 등록·연결·전송 순서, 연결 대기, 실패 사유와 정리 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BluetoothHidRemoteTest : BaseTest() {
    companion object {
        private const val ADDRESS = "EC:FA:5C:83:AF:C5"
    }

    private val context: Context = RuntimeEnvironment.getApplication()
    private val adapter = mockk<BluetoothAdapter>(relaxed = true)
    private val hidDevice = mockk<BluetoothHidDevice>(relaxed = true)
    private val device = mockk<BluetoothDevice>()
    private val callback = slot<BluetoothHidDevice.Callback>()

    @Before
    fun setupMocks() {
        every { adapter.isEnabled } returns true
        every { adapter.getRemoteDevice(ADDRESS) } returns device
        every { device.address } returns ADDRESS
        every { adapter.getProfileProxy(any(), any(), BluetoothProfile.HID_DEVICE) } answers {
            secondArg<BluetoothProfile.ServiceListener>().onServiceConnected(BluetoothProfile.HID_DEVICE, hidDevice)
            true
        }
        every { hidDevice.registerApp(any(), any(), any(), any(), capture(callback)) } answers {
            callback.captured.onAppStatusChanged(null, true)
            true
        }
        every { hidDevice.getConnectionState(device) } returns BluetoothProfile.STATE_DISCONNECTED
        every { hidDevice.connect(device) } answers {
            callback.captured.onConnectionStateChanged(device, BluetoothProfile.STATE_CONNECTED)
            true
        }
        every { hidDevice.sendReport(device, any(), any()) } returns true
    }

    /** 콜백을 호출한 스레드에서 바로 실행하는 실행기로 생성 */
    private fun createRemote() = BluetoothHidRemote(context, adapter, Executor { it.run() })

    /**
     * 등록·연결 뒤 1초 기다렸다가 눌림·뗌 보고를 보내는지 검증
     *
     * Given: 등록 안 됨, 대상 기기 연결 안 됨
     * When: send(ADDRESS, HOME)
     * Then: registerApp, connect, 1초 뒤 보고 ID 2의 [0x23, 0x02]와 [0, 0] 전송, 상태 CONNECTED
     */
    @Test
    fun test_01_sendRegistersConnectsAndWaitsBeforeReport() = runTest {
        /** Given **/
        val remote = createRemote()
        val sentAt = mutableListOf<Long>()
        every { hidDevice.sendReport(device, any(), any()) } answers {
            sentAt += testScheduler.currentTime
            true
        }

        /** When **/
        val result = remote.send(ADDRESS, HidRemoteKey.HOME)

        /** Then **/
        assertTrue(result.isSuccess)
        verifyOrder {
            hidDevice.registerApp(any(), any(), any(), any(), any())
            hidDevice.connect(device)
            hidDevice.sendReport(device, 2, byteArrayOf(0x23, 0x02))
            hidDevice.sendReport(device, 2, byteArrayOf(0, 0))
        }
        assertEquals(listOf(1_000L, 1_000L), sentAt)
        assertEquals(HidRemoteState.CONNECTED, remote.state.value)
    }

    /**
     * 이미 연결된 기기에는 연결 요청과 대기 없이 바로 보내는지 검증
     *
     * Given: getConnectionState가 STATE_CONNECTED
     * When: send(ADDRESS, WAKE_UP)
     * Then: connect 호출 없음, 가상 시각 0에 보고 ID 1의 [0x04] 전송
     */
    @Test
    fun test_02_connectedDeviceSendsWithoutWaiting() = runTest {
        /** Given **/
        every { hidDevice.getConnectionState(device) } returns BluetoothProfile.STATE_CONNECTED
        val remote = createRemote()

        /** When **/
        val result = remote.send(ADDRESS, HidRemoteKey.WAKE_UP)

        /** Then **/
        assertTrue(result.isSuccess)
        verify(exactly = 0) { hidDevice.connect(any()) }
        verify { hidDevice.sendReport(device, 1, byteArrayOf(0x04)) }
        assertEquals(0L, testScheduler.currentTime)
    }

    /**
     * 연결되지 않으면 10초 뒤 CONNECT_TIMEOUT으로 실패하고 보고를 보내지 않는지 검증
     *
     * Given: connect가 연결 콜백을 부르지 않음
     * When: send(ADDRESS, HOME)
     * Then: 실패 사유 CONNECT_TIMEOUT, 가상 시각 10초, sendReport 호출 없음
     */
    @Test
    fun test_03_connectTimeoutFails() = runTest {
        /** Given **/
        every { hidDevice.connect(device) } returns true
        val remote = createRemote()

        /** When **/
        val result = remote.send(ADDRESS, HidRemoteKey.HOME)

        /** Then **/
        assertEquals(HidRemoteException.Reason.CONNECT_TIMEOUT, (result.exceptionOrNull() as HidRemoteException).reason)
        assertEquals(10_000L, testScheduler.currentTime)
        verify(exactly = 0) { hidDevice.sendReport(any(), any(), any()) }
    }

    /**
     * 블루투스가 꺼져 있으면 프로필 연결 없이 BLUETOOTH_OFF로 실패하는지 검증
     *
     * Given: adapter.isEnabled false
     * When: send(ADDRESS, HOME)
     * Then: 실패 사유 BLUETOOTH_OFF, getProfileProxy 호출 없음
     */
    @Test
    fun test_04_bluetoothOffFails() = runTest {
        /** Given **/
        every { adapter.isEnabled } returns false
        val remote = createRemote()

        /** When **/
        val result = remote.send(ADDRESS, HidRemoteKey.HOME)

        /** Then **/
        assertEquals(HidRemoteException.Reason.BLUETOOTH_OFF, (result.exceptionOrNull() as HidRemoteException).reason)
        verify(exactly = 0) { adapter.getProfileProxy(any(), any(), any()) }
    }

    /**
     * 시스템이 HID 앱 등록을 거부하면 REGISTER_FAILED로 실패하는지 검증
     *
     * Given: registerApp이 false
     * When: register
     * Then: 실패 사유 REGISTER_FAILED, 상태 UNREGISTERED
     */
    @Test
    fun test_05_registerRejectedFails() = runTest {
        /** Given **/
        every { hidDevice.registerApp(any(), any(), any(), any(), any()) } returns false
        val remote = createRemote()

        /** When **/
        val result = remote.register()

        /** Then **/
        assertEquals(HidRemoteException.Reason.REGISTER_FAILED, (result.exceptionOrNull() as HidRemoteException).reason)
        assertEquals(HidRemoteState.UNREGISTERED, remote.state.value)
    }

    /**
     * close가 연결 끊기·등록 해제·프록시 반환을 하고 다음 전송이 처음부터 다시 등록하는지 검증
     *
     * Given: send로 연결된 상태
     * When: close, 다시 send
     * Then: disconnect·unregisterApp·closeProfileProxy 호출, close 뒤 상태 UNREGISTERED, registerApp 두 번
     */
    @Test
    fun test_06_closeReleasesAndNextSendRegistersAgain() = runTest {
        /** Given **/
        val remote = createRemote()
        remote.send(ADDRESS, HidRemoteKey.HOME)

        /** When **/
        remote.close()
        val stateAfterClose = remote.state.value
        remote.send(ADDRESS, HidRemoteKey.BACK)

        /** Then **/
        verify { hidDevice.disconnect(device) }
        verify { hidDevice.unregisterApp() }
        verify { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice) }
        assertEquals(HidRemoteState.UNREGISTERED, stateAfterClose)
        verify(exactly = 2) { hidDevice.registerApp(any(), any(), any(), any(), any()) }
    }

    /**
     * connect가 키 없이 등록·연결만 하고, 이어진 전송은 연결 대기 없이 바로 보내는지 검증
     *
     * Given: 등록 안 됨, 대상 기기 연결 안 됨
     * When: connect(ADDRESS), 연결 상태가 된 뒤 send(ADDRESS, HOME)
     * Then: connect 결과 성공·상태 CONNECTED·보고 전송 없음, send는 connect 완료 시각(1초)에 바로 전송
     */
    @Test
    fun test_07_connectWithoutReportThenSendImmediately() = runTest {
        /** Given **/
        val remote = createRemote()
        val sentAt = mutableListOf<Long>()
        every { hidDevice.sendReport(device, any(), any()) } answers {
            sentAt += testScheduler.currentTime
            true
        }

        /** When **/
        val connectResult = remote.connect(ADDRESS)
        val stateAfterConnect = remote.state.value
        val sentAfterConnect = sentAt.toList()
        every { hidDevice.getConnectionState(device) } returns BluetoothProfile.STATE_CONNECTED
        remote.send(ADDRESS, HidRemoteKey.HOME)

        /** Then **/
        assertTrue(connectResult.isSuccess)
        assertEquals(HidRemoteState.CONNECTED, stateAfterConnect)
        assertEquals(emptyList<Long>(), sentAfterConnect)
        verify(exactly = 1) { hidDevice.connect(device) }
        assertEquals(listOf(1_000L, 1_000L), sentAt)
    }

    /**
     * press가 눌림 보고만 보내고 release가 그 보고의 뗌 보고를 보내는지 검증
     *
     * Given: 등록 안 됨, 대상 기기 연결 안 됨
     * When: press(ADDRESS, RIGHT), 연결 상태가 된 뒤 release(ADDRESS, RIGHT)
     * Then: press 뒤 보고 ID 3의 [0x4F]만 전송, release 뒤 보고 ID 3의 [0] 전송, 둘 다 성공
     */
    @Test
    fun test_08_pressSendsPressedOnlyAndReleaseSendsReleased() = runTest {
        /** Given **/
        val remote = createRemote()
        val sent = mutableListOf<List<Byte>>()
        every { hidDevice.sendReport(device, 3, any()) } answers {
            sent += thirdArg<ByteArray>().toList()
            true
        }

        /** When **/
        val pressResult = remote.press(ADDRESS, HidRemoteKey.RIGHT)
        val sentAfterPress = sent.toList()
        every { hidDevice.getConnectionState(device) } returns BluetoothProfile.STATE_CONNECTED
        val releaseResult = remote.release(ADDRESS, HidRemoteKey.RIGHT)

        /** Then **/
        assertTrue(pressResult.isSuccess)
        assertTrue(releaseResult.isSuccess)
        assertEquals(listOf(listOf(0x4F.toByte())), sentAfterPress)
        assertEquals(listOf(listOf(0x4F.toByte()), listOf(0.toByte())), sent)
    }

    /**
     * 연결돼 있지 않으면 release가 연결하지 않고 보고 없이 성공하는지 검증
     *
     * Given: press로 등록·연결한 뒤 대상 기기 연결이 끊김(getConnectionState가 STATE_DISCONNECTED)
     * When: release(ADDRESS, RIGHT)
     * Then: 성공, connect 호출은 press의 한 번뿐, 뗌 보고 전송 없음
     */
    @Test
    fun test_09_releaseWithoutConnectionSkipsReport() = runTest {
        /** Given **/
        val remote = createRemote()
        remote.press(ADDRESS, HidRemoteKey.RIGHT)

        /** When **/
        val result = remote.release(ADDRESS, HidRemoteKey.RIGHT)

        /** Then **/
        assertTrue(result.isSuccess)
        verify(exactly = 1) { hidDevice.connect(device) }
        verify(exactly = 0) { hidDevice.sendReport(device, 3, byteArrayOf(0)) }
    }
}
