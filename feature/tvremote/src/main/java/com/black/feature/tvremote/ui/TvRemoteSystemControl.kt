package com.black.feature.tvremote.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import com.black.core.bluetooth.BluetoothHidRemote
import com.black.core.bluetooth.HidRemoteState
import com.black.core.util.PermissionHelper
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.service.TvRemoteController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * [TvRemoteScreen]이 쓰는 기기 기능
 *
 * ViewModel에 주입하기 위한 얇은 래퍼.
 */
class TvRemoteSystemControl @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        /** 화면이 요청하는 런타임 권한(Android 12 이상 근처 기기 권한, 그 미만은 설치 시 허용) */
        val requiredPermissions: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyArray()
        }
    }

    private val adapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?)?.adapter

    val connectionState: StateFlow<HidRemoteState> = TvRemoteController.connectionState

    fun hasBluetoothPermission(): Boolean = requiredPermissions.all { PermissionHelper.isGranted(context, it) }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    /** 페어링된 기기 목록(이름순), [hasBluetoothPermission]이 true일 때만 호출 */
    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<PairedDevice> = adapter?.bondedDevices.orEmpty()
        .map { PairedDevice(it.address, it.name ?: it.address) }
        .sortedBy { it.name }

    /** HID 기기 프로필 지원 여부, 블루투스가 켜져 있을 때만 의미 있음 */
    suspend fun isHidDeviceSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return false
        }
        return BluetoothHidRemote(context).isProfileAvailable()
    }

    fun isIgnoringBatteryOptimizations(): Boolean = PermissionHelper.isIgnoringBatteryOptimizations(context)

    fun send(button: TvRemoteButton): Boolean = TvRemoteController.send(context, button)

    fun hold(button: TvRemoteButton): Boolean = TvRemoteController.hold(context, button)

    fun release(button: TvRemoteButton): Boolean = TvRemoteController.release(context, button)

    fun prepare(): Boolean = TvRemoteController.prepare(context)

    fun connect(): Boolean = TvRemoteController.connect(context)

    fun requestPinShortcut(button: TvRemoteButton): Boolean = TvRemoteShortcutActivity.requestPinShortcut(context, button)
}
