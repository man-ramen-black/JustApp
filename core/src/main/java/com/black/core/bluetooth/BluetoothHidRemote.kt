package com.black.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/** [BluetoothHidRemote]의 HID 앱 등록과 대상 기기 연결 상태 */
enum class HidRemoteState { UNREGISTERED, REGISTERED, CONNECTING, CONNECTED }

/** [BluetoothHidRemote]의 등록·연결·전송 실패 */
class HidRemoteException(val reason: Reason) : Exception(reason.name) {
    enum class Reason {
        BLUETOOTH_OFF,

        /** HID 기기 프로필 서비스에 연결되지 않음(기기가 프로필을 지원하지 않는 경우 포함) */
        PROFILE_UNAVAILABLE,
        REGISTER_FAILED,
        CONNECT_TIMEOUT,
        SEND_FAILED,
    }
}

/**
 * 이 기기를 블루투스 HID 리모컨으로 등록해 페어링된 기기에 [HidRemoteKey] 입력을 보내는 처리
 *
 * 순서: HID 기기 프로필 연결, HID 앱 등록(SDP 기록 게시), 대상 기기 연결, 눌림·뗌 보고 전송(누르고 있기는 [press]·[release]로 나눠 보냄).
 * Android 12 이상에서 HID 앱 등록은 앱이 포그라운드일 때만 허용되고, 화면이 꺼지면 시스템이 등록을 풀 수 있음.
 * 연결 직후 보낸 입력은 받는 기기가 입력 장치를 만들기 전이라 빠지므로(미박스 실측) 새로 연결하면 [INPUT_READY_DELAY_MILLIS] 뒤에 보냄.
 * 받는 기기는 페어링할 때 보고 설명자를 저장해 두므로, 설명자를 바꾸면 다시 페어링해야 새 보고를 받음.
 * 호출하는 쪽이 Android 12 이상의 BLUETOOTH_CONNECT 허용을 확인함.
 * 요청은 [mutex]로 하나씩 처리함.
 */
@RequiresApi(Build.VERSION_CODES.P)
@SuppressLint("MissingPermission")
class BluetoothHidRemote(
    context: Context,
    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?)?.adapter,
    private val callbackExecutor: Executor = Dispatchers.Default.asExecutor(),
) {
    companion object {
        private const val PROFILE_TIMEOUT_MILLIS = 3_000L
        private const val REGISTER_TIMEOUT_MILLIS = 5_000L
        private const val CONNECT_TIMEOUT_MILLIS = 10_000L
        const val INPUT_READY_DELAY_MILLIS = 1_000L

        private val SDP_SETTINGS = BluetoothHidDeviceAppSdpSettings(
            "JustApp Remote",
            "JustApp TV remote",
            "JustApp",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidRemoteKey.REPORT_DESCRIPTOR,
        )
    }

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(HidRemoteState.UNREGISTERED)
    val state: StateFlow<HidRemoteState> = mutableState.asStateFlow()

    private var hidDevice: BluetoothHidDevice? = null

    /** 연결된 대상 기기 주소, 콜백 스레드가 바꿈 */
    @Volatile
    private var connectedAddress: String? = null

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.d("[BluetoothHidRemote] HID 앱 등록=$registered")
            if (!registered) {
                connectedAddress = null
                mutableState.value = HidRemoteState.UNREGISTERED
                return
            }
            if (mutableState.value == HidRemoteState.UNREGISTERED) {
                mutableState.value = HidRemoteState.REGISTERED
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.d("[BluetoothHidRemote] 연결 상태=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedAddress = device.address
                    mutableState.value = HidRemoteState.CONNECTED
                }
                BluetoothProfile.STATE_CONNECTING -> mutableState.value = HidRemoteState.CONNECTING
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectedAddress = null
                    if (mutableState.value != HidRemoteState.UNREGISTERED) {
                        mutableState.value = HidRemoteState.REGISTERED
                    }
                }
            }
        }
    }

    /** HID 기기 프로필 서비스에 연결되는지(블루투스가 켜져 있을 때만 의미 있음) */
    suspend fun isProfileAvailable(): Boolean = mutex.withLock {
        if (hidDevice != null) {
            return@withLock true
        }
        val bluetoothAdapter = adapter ?: return@withLock false
        val hid = runSuspendCatching { connectProfile(bluetoothAdapter) }.getOrNull()
            ?: return@withLock false
        bluetoothAdapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
        true
    }

    /** HID 앱 등록(이미 등록돼 있으면 그대로 성공) */
    suspend fun register(): Result<Unit> = mutex.withLock {
        runSuspendCatching { ensureRegistered() }.map { }
    }

    /**
     * [address] 기기에 연결(키는 보내지 않음), 등록이 안 돼 있으면 먼저 함
     *
     * 페어링만으로는 받는 기기(미박스 실측)가 HID 연결을 먼저 맺지 않으므로, 입력 전에 이 기기 쪽에서 연결을 맺음.
     */
    suspend fun connect(address: String): Result<Unit> = mutex.withLock {
        runSuspendCatching {
            val hid = ensureRegistered()
            connect(hid, requireNotNull(adapter).getRemoteDevice(address))
        }
    }

    /** [address] 기기에 [key] 눌림·뗌 보고 전송, 등록·연결이 안 돼 있으면 먼저 함 */
    suspend fun send(address: String, key: HidRemoteKey): Result<Unit> = mutex.withLock {
        runSuspendCatching {
            val hid = ensureRegistered()
            val device = requireNotNull(adapter).getRemoteDevice(address)
            connect(hid, device)
            sendReport(hid, device, key.report.id, key.pressedReport())
            sendReport(hid, device, key.report.id, key.report.releasedReport())
        }
    }

    /**
     * [address] 기기에 [key] 눌림 보고만 전송(누르고 있기), 등록·연결이 안 돼 있으면 먼저 함
     *
     * 받는 기기(Android TV)는 뗌 보고가 올 때까지 키를 누른 상태로 보고 스스로 키 반복을 만듦.
     * 반드시 [release]로 떼야 하며, 연결이 끊기면 받는 기기가 키를 뗀 것으로 처리함.
     */
    suspend fun press(address: String, key: HidRemoteKey): Result<Unit> = mutex.withLock {
        runSuspendCatching {
            val hid = ensureRegistered()
            val device = requireNotNull(adapter).getRemoteDevice(address)
            connect(hid, device)
            sendReport(hid, device, key.report.id, key.pressedReport())
        }
    }

    /**
     * [address] 기기에 [key]가 속한 보고의 뗌 보고 전송([press]로 누른 키 떼기)
     *
     * 연결돼 있지 않으면 받는 기기가 이미 키를 뗀 것으로 처리했으므로 연결하지 않고 성공.
     */
    suspend fun release(address: String, key: HidRemoteKey): Result<Unit> = mutex.withLock {
        runSuspendCatching {
            val hid = hidDevice ?: return@runSuspendCatching
            val device = requireNotNull(adapter).getRemoteDevice(address)
            if (hid.getConnectionState(device) != BluetoothProfile.STATE_CONNECTED) {
                return@runSuspendCatching
            }
            sendReport(hid, device, key.report.id, key.report.releasedReport())
        }
    }

    /** 대상 기기 연결 끊기, HID 앱 등록 해제, 프로필 프록시 반환(다음 요청은 처음부터 다시 등록) */
    suspend fun close() {
        mutex.withLock {
            val hid = hidDevice ?: return@withLock
            runSuspendCatching {
                connectedAddress?.let { hid.disconnect(requireNotNull(adapter).getRemoteDevice(it)) }
                hid.unregisterApp()
                adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
            }.onFailure { Log.w("[BluetoothHidRemote] 정리 실패: ${it::class.java.simpleName}") }
            hidDevice = null
            connectedAddress = null
            mutableState.value = HidRemoteState.UNREGISTERED
        }
    }

    private suspend fun ensureRegistered(): BluetoothHidDevice {
        val bluetoothAdapter = adapter?.takeIf { it.isEnabled }
            ?: throw HidRemoteException(HidRemoteException.Reason.BLUETOOTH_OFF)
        val hid = hidDevice ?: connectProfile(bluetoothAdapter).also { hidDevice = it }
        if (mutableState.value != HidRemoteState.UNREGISTERED) {
            return hid
        }

        // 등록 결과는 콜백으로 옴
        if (!hid.registerApp(SDP_SETTINGS, null, null, callbackExecutor, callback)) {
            throw HidRemoteException(HidRemoteException.Reason.REGISTER_FAILED)
        }
        withTimeoutOrNull(REGISTER_TIMEOUT_MILLIS) { state.first { it != HidRemoteState.UNREGISTERED } }
            ?: throw HidRemoteException(HidRemoteException.Reason.REGISTER_FAILED)
        return hid
    }

    private suspend fun connectProfile(bluetoothAdapter: BluetoothAdapter): BluetoothHidDevice =
        withTimeoutOrNull(PROFILE_TIMEOUT_MILLIS) {
            suspendCancellableCoroutine<BluetoothHidDevice?> { continuation ->
                val listener = object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        if (continuation.isActive) {
                            continuation.resume(proxy as BluetoothHidDevice)
                        }
                    }

                    override fun onServiceDisconnected(profile: Int) {
                        hidDevice = null
                        connectedAddress = null
                        mutableState.value = HidRemoteState.UNREGISTERED
                    }
                }
                if (!bluetoothAdapter.getProfileProxy(appContext, listener, BluetoothProfile.HID_DEVICE)) {
                    continuation.resume(null)
                }
            }
        } ?: throw HidRemoteException(HidRemoteException.Reason.PROFILE_UNAVAILABLE)

    private suspend fun connect(hid: BluetoothHidDevice, device: BluetoothDevice) {
        if (hid.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED) {
            connectedAddress = device.address
            mutableState.value = HidRemoteState.CONNECTED
            return
        }

        // connect가 false여도 이미 연결 중일 수 있어 결과는 콜백 상태로 판정
        hid.connect(device)
        withTimeoutOrNull(CONNECT_TIMEOUT_MILLIS) {
            state.first { it == HidRemoteState.CONNECTED && connectedAddress == device.address }
        } ?: throw HidRemoteException(HidRemoteException.Reason.CONNECT_TIMEOUT)

        // 받는 기기가 입력 장치를 만들 때까지 대기
        delay(INPUT_READY_DELAY_MILLIS)
    }

    private fun sendReport(hid: BluetoothHidDevice, device: BluetoothDevice, reportId: Int, data: ByteArray) {
        if (!hid.sendReport(device, reportId, data)) {
            throw HidRemoteException(HidRemoteException.Reason.SEND_FAILED)
        }
    }
}
