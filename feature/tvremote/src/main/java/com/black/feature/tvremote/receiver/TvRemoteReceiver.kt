package com.black.feature.tvremote.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.black.core.util.Log
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.service.TvRemoteController

/**
 * 화면 없이 리모컨 버튼을 누르는 공개 브로드캐스트 수신기
 *
 * adb·Tasker 같은 다른 앱이 보내도록 권한 없이 공개함(다른 앱이 TV 버튼을 누를 수 있는 것까지 받아들임).
 * 매니페스트 수신기라 패키지를 지정한 브로드캐스트만 받음.
 * Android 12 이상 백그라운드에서는 배터리 최적화 예외가 있어야 서비스를 시작할 수 있음.
 *
 * `adb shell am broadcast -a com.black.app.action.TV_REMOTE -p com.black.app --es button wake_up`
 */
class TvRemoteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TvRemoteButton.ACTION) {
            return
        }
        val name = intent.getStringExtra(TvRemoteButton.EXTRA_BUTTON)
        val button = TvRemoteButton.fromBroadcastName(name)
        if (button == null) {
            Log.w("[TvRemoteReceiver] 모르는 버튼: $name")
            return
        }
        if (!TvRemoteController.send(context, button)) {
            Toast.makeText(context, R.string.tv_remote_start_denied, Toast.LENGTH_SHORT).show()
        }
    }
}
