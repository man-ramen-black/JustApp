package com.black.feature.tvremote.ui

import androidx.annotation.StringRes
import com.black.core.bluetooth.HidRemoteState
import com.black.feature.tvremote.R

/** TV 리모컨 화면과 메인 도구 상태가 함께 쓰는 HID 연결 상태 문구 */
@StringRes
fun tvRemoteConnectionLabelResId(state: HidRemoteState): Int = when (state) {
    HidRemoteState.UNREGISTERED, HidRemoteState.REGISTERED -> R.string.tv_remote_connection_disconnected
    HidRemoteState.CONNECTING -> R.string.tv_remote_connection_connecting
    HidRemoteState.CONNECTED -> R.string.tv_remote_connection_connected
}
