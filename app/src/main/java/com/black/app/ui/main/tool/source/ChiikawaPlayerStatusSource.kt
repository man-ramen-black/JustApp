package com.black.app.ui.main.tool.source

import android.content.Context
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.feature.chiikawaplayer.data.ChiikawaPlayerRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import com.black.feature.chiikawaplayer.R as ChiikawaPlayerR

/**
 * 치이카와 자동재생 메인 상태
 *
 * 켜짐은 자동 건너뛰기 설정. 켜져 있는데 알림 접근이 없으면 YouTube 재생 세션을 읽지 못해 확인 필요이고,
 * 알림 접근은 `refresh`마다 다시 읽음. 켜기·끄기는 치이카와 자동재생 화면과 같은 설정 저장
 *
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class ChiikawaPlayerStatusSource(
    private val context: Context,
    private val repository: ChiikawaPlayerRepository,
    private val ioDispatcher: CoroutineDispatcher,
) : ToggleableToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        repository: ChiikawaPlayerRepository,
    ) : this(context, repository, Dispatchers.IO)

    override val tool = ToolKey.CHIIKAWA_PLAYER

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = combine(
        repository.settings,
        refresh.map { AppPermission.NOTIFICATION_LISTENER.isGranted(context) },
    ) { settings, notificationListenerGranted ->
        when {
            // 꺼져 있으면 알림 접근이 없어도 꺼짐
            !settings.enabled -> ToolStatus(tool, ToolState.OFF, trailing = ToolTrailing.Switch(false))
            !notificationListenerGranted -> permissionRequiredStatus(tool, AppPermission.NOTIFICATION_LISTENER)
            else -> ToolStatus(tool, ToolState.ON, trailing = ToolTrailing.Switch(true))
        }
    }.flowOn(ioDispatcher)

    /** 실패하면 치이카와 자동재생 화면과 같은 저장 실패 문구 */
    override suspend fun setEnabled(enabled: Boolean): ToolToggleResult = repository.saveEnabled(enabled).fold(
        onSuccess = { ToolToggleResult.Done },
        onFailure = { ToolToggleResult.Failed(ChiikawaPlayerR.string.chiikawa_player_save_failed) },
    )
}
