package com.black.feature.tvremote.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.black.core.bluetooth.HidRemoteState
import com.black.core.util.Log
import com.black.core.util.PermissionHelper
import com.black.feature.tvremote.model.TvRemoteButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [TvRemoteService]에 요청을 넘기는 단일 창구
 *
 * 화면·공개 브로드캐스트([com.black.feature.tvremote.receiver.TvRemoteReceiver])·공개 Activity가 모두 이 객체로 서비스를 시작함.
 * Android 9 미만은 HID 기기 프로필 API가 없어 시작하지 않음.
 * Android 14 이상은 BLUETOOTH_CONNECT 없이 connectedDevice 포그라운드 서비스를 시작하면 서비스 안에서 SecurityException이 나므로 미리 확인함.
 */
object TvRemoteController {
    /** 서비스 시작 인텐트의 대상 기기 연결 요청 표시 */
    internal const val EXTRA_CONNECT = "com.black.feature.tvremote.extra.CONNECT"

    /** 버튼 전송 방식 엑스트라([KEY_ACTION_HOLD]·[KEY_ACTION_RELEASE], 없으면 눌렀다 뗌) */
    internal const val EXTRA_KEY_ACTION = "com.black.feature.tvremote.extra.KEY_ACTION"
    internal const val KEY_ACTION_HOLD = "hold"
    internal const val KEY_ACTION_RELEASE = "release"

    internal val mutableConnectionState = MutableStateFlow(HidRemoteState.UNREGISTERED)

    /** 서비스가 쥔 HID 연결 상태(서비스가 없으면 UNREGISTERED), 앱 프로세스 안에서 유효 */
    val connectionState: StateFlow<HidRemoteState> = mutableConnectionState.asStateFlow()

    /** [button] 전송 요청, 서비스를 시작하지 못하면 false */
    fun send(context: Context, button: TvRemoteButton): Boolean =
        start(context) { putExtra(TvRemoteButton.EXTRA_BUTTON, button.broadcastName) }

    /** [button] 누르고 있기 요청([release]로 뗌), 서비스를 시작하지 못하면 false */
    fun hold(context: Context, button: TvRemoteButton): Boolean = start(context) {
        putExtra(TvRemoteButton.EXTRA_BUTTON, button.broadcastName)
        putExtra(EXTRA_KEY_ACTION, KEY_ACTION_HOLD)
    }

    /** [hold]로 누른 [button] 떼기 요청, 서비스를 시작하지 못하면 false */
    fun release(context: Context, button: TvRemoteButton): Boolean = start(context) {
        putExtra(TvRemoteButton.EXTRA_BUTTON, button.broadcastName)
        putExtra(EXTRA_KEY_ACTION, KEY_ACTION_RELEASE)
    }

    /** HID 앱 등록만 요청(이 기기에서 TV 기기와 페어링하기 전), 서비스를 시작하지 못하면 false */
    fun prepare(context: Context): Boolean = start(context) {}

    /** 저장된 대상 기기 연결 요청, 서비스를 시작하지 못하면 false */
    fun connect(context: Context): Boolean = start(context) { putExtra(EXTRA_CONNECT, true) }

    private fun start(context: Context, request: Intent.() -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return false
        }
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !PermissionHelper.isGranted(appContext, Manifest.permission.BLUETOOTH_CONNECT)
        ) {
            Log.w("[TvRemoteController] BLUETOOTH_CONNECT 없음")
            return false
        }
        val intent = Intent(appContext, TvRemoteService::class.java).apply(request)

        // Android 12 이상은 배터리 최적화 예외가 아니면 백그라운드 시작을 거부할 수 있음
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (failure: IllegalStateException) {
            Log.w("[TvRemoteController] 서비스 시작 거부: ${failure::class.java.simpleName}")
            false
        }
    }
}
