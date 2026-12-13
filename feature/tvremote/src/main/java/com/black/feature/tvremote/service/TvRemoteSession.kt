package com.black.feature.tvremote.service

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import com.black.core.bluetooth.BluetoothHidRemote
import com.black.core.bluetooth.HidRemoteException
import com.black.core.util.Log
import com.black.core.util.SerialEventQueue
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * [TvRemoteService]가 받은 요청을 받은 순서대로 HID 입력으로 보내는 처리
 *
 * 마지막 요청 처리 뒤 [IDLE_TIMEOUT_MILLIS]가 지나면 [onIdle]로 정리를 알림(처리 중에는 세지 않음).
 * 실패는 문자열 리소스 ID로 [onFailure]에 넘김.
 */
@RequiresApi(Build.VERSION_CODES.P)
class TvRemoteSession(
    private val remote: BluetoothHidRemote,
    private val scope: CoroutineScope,
    private val targetAddress: suspend () -> String?,
    private val onFailure: (Int) -> Unit,
    private val onIdle: suspend () -> Unit,
) {
    companion object {
        const val IDLE_TIMEOUT_MILLIS = 3 * 60_000L
    }

    private sealed interface Request {
        /** HID 앱 등록만(TV 기기가 페어링 직후 이 기기를 HID 기기로 알아보게 함) */
        data object Prepare : Request

        /** 대상 기기 연결만(키를 보내지 않음) */
        data object Connect : Request

        data class Press(val button: TvRemoteButton) : Request

        /** 눌림만 보냄(누르고 있기), [Release]로 뗌 */
        data class Hold(val button: TvRemoteButton) : Request

        /** [Hold]로 누른 버튼 뗌 */
        data class Release(val button: TvRemoteButton) : Request
    }

    private val queue = SerialEventQueue<Request>()
    private var idleJob: Job? = null

    fun start() {
        scope.launch {
            queue.consume(
                onFailure = {
                    Log.w("[TvRemoteSession] 요청 처리 실패: ${it::class.java.simpleName}")
                    onFailure(R.string.tv_remote_failed_send)
                },
            ) { handle(it) }
        }
        restartIdleTimer()
    }

    fun prepare() {
        queue.offer(Request.Prepare)
    }

    fun connect() {
        queue.offer(Request.Connect)
    }

    fun press(button: TvRemoteButton) {
        queue.offer(Request.Press(button))
    }

    fun hold(button: TvRemoteButton) {
        queue.offer(Request.Hold(button))
    }

    fun release(button: TvRemoteButton) {
        queue.offer(Request.Release(button))
    }

    private suspend fun handle(request: Request) {
        idleJob?.cancel()
        val messageResId = when (request) {
            Request.Prepare -> remote.register().exceptionOrNull()?.let(::failureMessageResId)
            Request.Connect -> connectTarget()
            is Request.Press -> send(request.button)
            is Request.Hold -> sendHold(request.button)
            is Request.Release -> sendRelease(request.button)
        }
        messageResId?.let(onFailure)
        restartIdleTimer()
    }

    /** 실패 문구 리소스 ID, 성공하면 null */
    private suspend fun connectTarget(): Int? {
        val address = targetAddress() ?: return R.string.tv_remote_no_target
        return remote.connect(address).exceptionOrNull()?.let(::failureMessageResId)
    }

    /** 실패 문구 리소스 ID, 성공하면 null */
    private suspend fun send(button: TvRemoteButton): Int? {
        val address = targetAddress() ?: return R.string.tv_remote_no_target
        return remote.send(address, button.key).exceptionOrNull()?.let(::failureMessageResId)
    }

    /** 실패 문구 리소스 ID, 성공하면 null */
    private suspend fun sendHold(button: TvRemoteButton): Int? {
        val address = targetAddress() ?: return R.string.tv_remote_no_target
        return remote.press(address, button.key).exceptionOrNull()?.let(::failureMessageResId)
    }

    /** 실패 문구 리소스 ID, 성공하거나 대상 기기가 없으면 null(누를 때 이미 안내함) */
    private suspend fun sendRelease(button: TvRemoteButton): Int? {
        val address = targetAddress() ?: return null
        return remote.release(address, button.key).exceptionOrNull()?.let(::failureMessageResId)
    }

    private fun restartIdleTimer() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_TIMEOUT_MILLIS)
            onIdle()
        }
    }

    @StringRes
    private fun failureMessageResId(failure: Throwable): Int = when ((failure as? HidRemoteException)?.reason) {
        HidRemoteException.Reason.BLUETOOTH_OFF -> R.string.tv_remote_failed_bluetooth_off
        HidRemoteException.Reason.PROFILE_UNAVAILABLE -> R.string.tv_remote_failed_unsupported
        HidRemoteException.Reason.REGISTER_FAILED -> R.string.tv_remote_failed_register
        HidRemoteException.Reason.CONNECT_TIMEOUT -> R.string.tv_remote_failed_connect
        HidRemoteException.Reason.SEND_FAILED, null -> R.string.tv_remote_failed_send
    }
}
