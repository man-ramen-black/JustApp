package com.black.feature.tvremote.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.black.core.util.Log
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.service.TvRemoteController

/**
 * 홈 화면 바로가기와 다른 앱이 여는 공개 투명 Activity
 *
 * 브로드캐스트를 보낼 수 없는 앱(빅스비 루틴의 앱 실행 등)과 백그라운드 서비스 시작이 막힌 경우를 위함.
 * 화면 앞에 뜬 Activity라 서비스 시작과 HID 앱 등록이 허용됨.
 * 엑스트라는 [TvRemoteButton.EXTRA_BUTTON], 버튼을 넘기고 바로 끝남.
 */
class TvRemoteShortcutActivity : Activity() {
    companion object {
        /** [button]을 누르는 홈 화면 바로가기 고정 요청, 런처가 지원하지 않으면 false */
        fun requestPinShortcut(context: Context, button: TvRemoteButton): Boolean {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                return false
            }
            val label = context.getString(R.string.tv_remote_shortcut_label, context.getString(button.labelResId))
            val intent = Intent(context, TvRemoteShortcutActivity::class.java)
                .setAction(TvRemoteButton.ACTION)
                .putExtra(TvRemoteButton.EXTRA_BUTTON, button.broadcastName)
            val shortcut = ShortcutInfoCompat.Builder(context, "tv_remote_${button.broadcastName}")
                .setShortLabel(label)
                // 기능 모듈은 앱 아이콘 리소스를 직접 참조할 수 없어 설치 정보의 아이콘 사용
                .setIcon(IconCompat.createWithResource(context, context.applicationInfo.icon))
                .setIntent(intent)
                .build()
            // 사용자 잠김 상태에서는 바로가기 관리자가 예외를 던짐
            return try {
                ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            } catch (failure: IllegalStateException) {
                Log.w("[TvRemoteShortcutActivity] 바로가기 고정 실패: ${failure::class.java.simpleName}")
                false
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = intent.getStringExtra(TvRemoteButton.EXTRA_BUTTON)
        val button = TvRemoteButton.fromBroadcastName(name)
        if (button == null) {
            Log.w("[TvRemoteShortcutActivity] 모르는 버튼: $name")
        } else if (!TvRemoteController.send(this, button)) {
            Toast.makeText(this, R.string.tv_remote_start_denied, Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
