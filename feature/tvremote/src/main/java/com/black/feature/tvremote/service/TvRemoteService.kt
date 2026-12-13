package com.black.feature.tvremote.service

import android.annotation.SuppressLint
import android.app.Notification
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.black.core.bluetooth.BluetoothHidRemote
import com.black.core.bluetooth.HidRemoteState
import com.black.core.service.BaseForegroundService
import com.black.core.util.Extensions.appLaunchIntent
import com.black.core.util.NotificationUtil
import com.black.feature.tvremote.R
import com.black.feature.tvremote.data.TvRemoteRepository
import com.black.feature.tvremote.model.TvRemoteButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 블루투스 HID 리모컨 연결을 쥐는 포그라운드 서비스
 *
 * Android 12 이상에서 HID 앱 등록은 앱이 포그라운드여야 해서, 화면·브로드캐스트·바로가기 요청 모두 이 서비스가 처리함.
 * 마지막 요청 3분 뒤 연결을 끊고 등록을 풀고 멈추며, 사용자가 버튼을 누를 때만 쓰므로 시스템이 멈춰도 다시 시작하지 않음.
 * 시작은 [TvRemoteController]로만 함.
 */
@RequiresApi(Build.VERSION_CODES.P)
class TvRemoteService : BaseForegroundService() {
    companion object {
        private const val NOTIFICATION_ID = 1212
        private const val NOTIFICATION_CHANNEL_ID = "TvRemote"

        /** onDestroy 뒤에도 HID 정리를 마치도록 서비스 수명과 분리한 범위 */
        private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    override val notificationId: Int = NOTIFICATION_ID

    /** 매니페스트에 선언한 타입(connectedDevice), 기반 클래스가 Android 10 이상에서만 읽음 */
    @SuppressLint("InlinedApi")
    override val type: Int = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val remote by lazy { BluetoothHidRemote(this) }
    private lateinit var session: TvRemoteSession

    /** 마지막 시작 요청 ID, 정리 중 새 요청이 오면 멈추지 않도록 stopSelf에 사용 */
    @Volatile
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        val repository = TvRemoteRepository(applicationContext)
        session = TvRemoteSession(
            remote = remote,
            scope = scope,
            targetAddress = { repository.settings.first().targetAddress },
            onFailure = ::showToast,
            onIdle = {
                remote.close()
                stopSelf(lastStartId)
            },
        )
        scope.launch { remote.state.collect { TvRemoteController.mutableConnectionState.value = it } }
        session.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        if (!isStopping) {
            val name = intent?.getStringExtra(TvRemoteButton.EXTRA_BUTTON)
            when {
                name != null -> TvRemoteButton.fromBroadcastName(name)?.let { button ->
                    when (intent.getStringExtra(TvRemoteController.EXTRA_KEY_ACTION)) {
                        TvRemoteController.KEY_ACTION_HOLD -> session.hold(button)
                        TvRemoteController.KEY_ACTION_RELEASE -> session.release(button)
                        else -> session.press(button)
                    }
                }
                intent?.getBooleanExtra(TvRemoteController.EXTRA_CONNECT, false) == true -> session.connect()
                else -> session.prepare()
            }
        }
        // 시스템이 멈춘 뒤 빈 인텐트로 다시 시작하지 않음
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        TvRemoteController.mutableConnectionState.value = HidRemoteState.UNREGISTERED

        // 3분 정리 전에 멈춘 경우에도 HID 등록이 남지 않도록 정리
        cleanupScope.launch { remote.close() }
        super.onDestroy()
    }

    /** 사용자가 버튼을 누를 때만 실행하므로 다시 시작하지 않음 */
    override fun restartIfNeeded() = Unit

    override fun onCreateNotification(): Notification = NotificationUtil.createOngoingNotification(
        this,
        NOTIFICATION_CHANNEL_ID,
        getString(R.string.tv_remote_notification_channel),
        getString(R.string.tv_remote_notification_title),
        getString(R.string.tv_remote_notification_message),
        appLaunchIntent() ?: Intent(),
        NOTIFICATION_ID,
    )

    private fun showToast(messageResId: Int) {
        cleanupScope.launch(Dispatchers.Main) {
            Toast.makeText(applicationContext, messageResId, Toast.LENGTH_SHORT).show()
        }
    }
}
