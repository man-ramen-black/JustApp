package com.black.feature.tvremote.ui

import com.black.core.bluetooth.HidRemoteState
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteSupport

/** [TvRemoteScreen]의 화면 상태 */
data class TvRemoteUiState(
    /** 저장된 설정 불러오기 완료 여부, 불러오기 전에는 기기 선택을 막음 */
    val settingsLoaded: Boolean = false,
    val permissionGranted: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val support: TvRemoteSupport = TvRemoteSupport.CHECKING,
    val connectionState: HidRemoteState = HidRemoteState.UNREGISTERED,
    val ignoringBatteryOptimizations: Boolean = false,
    val pairedDevices: List<PairedDevice> = emptyList(),
    val targetAddress: String? = null,
    /** 대상 기기 이름(대상 기기 선택 당시 페어링 목록의 이름), 고르지 않았으면 null */
    val targetName: String? = null,
    /** 상태·대상 기기 등 연결 설정 구획 표시 여부, 저장된 대상 기기가 없으면 처음부터 펼침 */
    val settingsExpanded: Boolean = false,
) {
    /** 리모컨 버튼과 터치 패드를 쓸 수 있는지 */
    val remoteEnabled: Boolean
        get() = settingsLoaded && permissionGranted && bluetoothEnabled &&
            support == TvRemoteSupport.SUPPORTED && targetAddress != null

    /** 연결 설정의 연결 행과 리모컨 위 연결 상태 줄을 눌러 대상 기기에 연결할 수 있는지(연결 중·연결됨이 아닐 때) */
    val connectable: Boolean
        get() = remoteEnabled &&
            (connectionState == HidRemoteState.UNREGISTERED || connectionState == HidRemoteState.REGISTERED)
}
