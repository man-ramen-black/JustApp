package com.black.feature.tvremote.model

import androidx.annotation.StringRes
import com.black.core.bluetooth.HidRemoteKey
import com.black.feature.tvremote.R

/**
 * 리모컨 입력
 *
 * [broadcastName]은 공개 브로드캐스트·Activity의 엑스트라 값이라 이미 만든 바로가기와 다른 앱 설정이 쓰므로 바꾸지 않음.
 * 방향·확인은 터치 패드가 보내는 입력이라 화면 버튼과 바로가기 대상이 아님([pinnable] false).
 */
enum class TvRemoteButton(
    val key: HidRemoteKey,
    val broadcastName: String,
    @StringRes val labelResId: Int,
    val pinnable: Boolean = true,
) {
    POWER(HidRemoteKey.POWER, "power", R.string.tv_remote_button_power),
    WAKE_UP(HidRemoteKey.WAKE_UP, "wake_up", R.string.tv_remote_button_wake_up),
    SLEEP(HidRemoteKey.SLEEP, "sleep", R.string.tv_remote_button_sleep),
    BACK(HidRemoteKey.BACK, "back", R.string.tv_remote_button_back),
    HOME(HidRemoteKey.HOME, "home", R.string.tv_remote_button_home),
    MENU(HidRemoteKey.MENU, "menu", R.string.tv_remote_button_menu),
    VOLUME_DOWN(HidRemoteKey.VOLUME_DOWN, "volume_down", R.string.tv_remote_button_volume_down),
    MUTE(HidRemoteKey.MUTE, "mute", R.string.tv_remote_button_mute),
    VOLUME_UP(HidRemoteKey.VOLUME_UP, "volume_up", R.string.tv_remote_button_volume_up),
    PLAY_PAUSE(HidRemoteKey.PLAY_PAUSE, "play_pause", R.string.tv_remote_button_play_pause),
    UP(HidRemoteKey.UP, "up", R.string.tv_remote_button_up, pinnable = false),
    DOWN(HidRemoteKey.DOWN, "down", R.string.tv_remote_button_down, pinnable = false),
    LEFT(HidRemoteKey.LEFT, "left", R.string.tv_remote_button_left, pinnable = false),
    RIGHT(HidRemoteKey.RIGHT, "right", R.string.tv_remote_button_right, pinnable = false),
    OK(HidRemoteKey.ENTER, "ok", R.string.tv_remote_button_ok, pinnable = false);

    companion object {
        /** 공개 브로드캐스트와 공개 Activity의 액션 */
        const val ACTION = "com.black.app.action.TV_REMOTE"

        /** 버튼 이름([broadcastName]) 엑스트라 */
        const val EXTRA_BUTTON = "button"

        fun fromBroadcastName(name: String?): TvRemoteButton? = entries.firstOrNull { it.broadcastName == name }
    }
}

/** 리모컨 설정(대상 기기를 고르지 않았으면 null) */
data class TvRemoteSettings(
    val targetAddress: String? = null,
    val targetName: String? = null,
)

/** 이 기기와 페어링된 블루투스 기기 */
data class PairedDevice(val address: String, val name: String)

/** 이 기기의 블루투스 HID 기기 프로필 지원 여부 */
enum class TvRemoteSupport { CHECKING, SUPPORTED, UNSUPPORTED }
