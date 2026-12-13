package com.black.app.ui.main.tool.source

import android.content.Context
import com.black.app.R
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.firstMissing
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.data.usecase.UsageLogCollectionController
import com.black.feature.usagelog.model.LastSendResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import com.black.feature.usagelog.R as UsageLogR

/**
 * 기기 사용 기록 메인 상태
 *
 * 켜짐은 수집 설정이고 상태 글은 마지막 전송 시각과 결과.
 * 켜져 있는데 사용 정보 접근이나 알림 접근이 없으면 확인 필요.
 * 켜기·끄기는 기기 사용 기록 화면과 같은 [UsageLogCollectionController]에 위임
 *
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class UsageLogStatusSource(
    private val context: Context,
    private val settingsRepository: UsageLogSettingsRepository,
    private val collectionController: UsageLogCollectionController,
    private val ioDispatcher: CoroutineDispatcher,
) : ToggleableToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        settingsRepository: UsageLogSettingsRepository,
        collectionController: UsageLogCollectionController,
    ) : this(context, settingsRepository, collectionController, Dispatchers.IO)

    override val tool = ToolKey.USAGE_LOG

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = combine(
        settingsRepository.collectionEnabled,
        settingsRepository.lastSendResult,
        refresh.map { listOf(AppPermission.USAGE_ACCESS, AppPermission.NOTIFICATION_LISTENER).firstMissing(context) },
    ) { enabled, lastSendResult, missingPermission ->
        // 꺼져 있으면 권한이 없어도 꺼짐
        if (!enabled) {
            return@combine ToolStatus(tool, ToolState.OFF, trailing = ToolTrailing.Switch(false))
        }
        // 켜져 있으면 마지막 전송 결과를 보여 주고 빠진 권한이 있으면 확인 필요
        val summary = listOfNotNull(lastSendResult?.let(::sendText))
        if (missingPermission != null) {
            permissionRequiredStatus(tool, missingPermission, summary)
        } else {
            ToolStatus(tool, ToolState.ON, summary = summary, trailing = ToolTrailing.Switch(true))
        }
    }.flowOn(ioDispatcher)

    /** 실패하면 기기 사용 기록 화면과 같은 저장 실패 문구 */
    override suspend fun setEnabled(enabled: Boolean): ToolToggleResult {
        val result = if (enabled) collectionController.enable() else collectionController.disable()
        return result.fold(
            onSuccess = { ToolToggleResult.Done },
            onFailure = { ToolToggleResult.Failed(UsageLogR.string.usage_log_save_failed) },
        )
    }

    /** 마지막 전송 시각 문구(실패면 전송 실패) */
    private fun sendText(result: LastSendResult): ToolText {
        val resId = if (result.success) R.string.main_status_last_send else R.string.main_status_send_failed
        return ToolText(resId, listOf(ToolClockTime(result.time)))
    }
}
