package com.black.app.ui.main.tool.source

import android.content.Context
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.core.bluetooth.HidRemoteState
import com.black.core.util.AppPermission
import com.black.feature.tvremote.data.TvRemoteRepository
import com.black.feature.tvremote.service.TvRemoteController
import com.black.feature.tvremote.ui.tvRemoteConnectionLabelResId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * TV 리모컨 메인 상태
 *
 * 대상 기기가 없으면 꺼짐, 연결됐으면 켜짐과 대상 기기 이름, 그 밖에는 꺼짐과 TV 리모컨 화면과 같은 연결 상태 문구.
 * 연결 상태는 서비스가 쥔 [TvRemoteController.connectionState]를 이어서 받고, 근처 기기 권한은 `refresh`마다 다시 읽음.
 * 대상 기기가 있는데 근처 기기 권한이 없으면 확인 필요
 *
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class TvRemoteStatusSource(
    private val context: Context,
    private val repository: TvRemoteRepository,
    private val ioDispatcher: CoroutineDispatcher,
) : ToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        repository: TvRemoteRepository,
    ) : this(context, repository, Dispatchers.IO)

    override val tool = ToolKey.TV_REMOTE

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = combine(
        TvRemoteController.connectionState,
        repository.settings,
        refresh.map { AppPermission.NEARBY_DEVICES.isGranted(context) },
    ) { connectionState, settings, nearbyDevicesGranted ->
        // 대상 기기가 없으면 연결할 기기가 없어 꺼짐
        if (settings.targetAddress == null) {
            return@combine ToolStatus(tool, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_target_device)))
        }
        val connectionText = ToolText(tvRemoteConnectionLabelResId(connectionState))
        // 대상 기기가 있는데 근처 기기 권한이 없으면 연결할 수 없어 확인 필요
        if (!nearbyDevicesGranted) {
            return@combine permissionRequiredStatus(tool, AppPermission.NEARBY_DEVICES, listOf(connectionText))
        }
        if (connectionState != HidRemoteState.CONNECTED) {
            return@combine ToolStatus(tool, ToolState.OFF, summary = listOf(connectionText))
        }
        // 연결됐으면 대상 기기 이름을 붙임(이름이 없으면 연결 상태 문구만)
        val targetName = settings.targetName?.takeIf { it.isNotEmpty() }
        val connectedText = if (targetName == null) connectionText else ToolText(R.string.main_status_connected_to, listOf(targetName))
        ToolStatus(tool, ToolState.ON, summary = listOf(connectedText))
    }.flowOn(ioDispatcher)
}
