package com.black.app.ui.main.tool.source

import android.content.Context
import androidx.annotation.StringRes
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.service.ForegroundServiceControl
import com.black.core.tool.ToolToggleResult
import com.black.core.util.AppPermission
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import com.black.feature.studypopup.data.StudyPopupRepository
import com.black.feature.studypopup.data.StudyPopupToggle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 스터디 팝업 메인 상태
 *
 * 켜짐은 화면 켜짐 팝업 표시 설정이고 상태 글은 팝업에 보여 줄 내용 개수.
 * 켜져 있을 때 확인 필요는 다른 앱 위에 표시 없음(허용 버튼), 화면 켜짐을 받는 상시 서비스의 실행 설정(앱 설치 알림) 꺼짐(꺾쇠),
 * 실행 설정은 켜졌지만 배터리 최적화 제외 없음(허용 버튼), 내용 없음(꺾쇠) 순으로 판정.
 * 실행 설정과 배터리 최적화 제외를 갖췄는데 서비스가 아직 뜨지 않은 것은 앱 시작 직후의 일시 상태라 확인 필요로 보지 않음.
 * 내용 개수와 권한은 `refresh`마다 다시 읽고, 켜기·끄기는 스터디 팝업 화면과 같은 [StudyPopupToggle]에 위임
 *
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class StudyPopupStatusSource(
    private val context: Context,
    private val toggle: StudyPopupToggle,
    private val repository: StudyPopupRepository,
    private val foregroundServiceControl: ForegroundServiceControl,
    private val ioDispatcher: CoroutineDispatcher,
) : ToggleableToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        toggle: StudyPopupToggle,
        repository: StudyPopupRepository,
        foregroundServiceControl: ForegroundServiceControl,
    ) : this(context, toggle, repository, foregroundServiceControl, Dispatchers.IO)

    override val tool = ToolKey.STUDY_POPUP

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = combine(
        toggle.enabled,
        foregroundServiceControl.activated,
        refresh.map { readRefreshedValues() },
    ) { enabled, serviceActivated, refreshed ->
        // 내용 개수 조회에 실패하면 개수 글과 내용 없음 판정을 뺌
        val contentCount = refreshed.contentCount
        val summary = listOfNotNull(contentCount?.let { ToolText(R.string.main_status_contents, listOf(it)) })
        when {
            !enabled -> ToolStatus(tool, ToolState.OFF, summary = summary, trailing = ToolTrailing.Switch(false))
            !refreshed.overlayGranted -> permissionRequiredStatus(tool, AppPermission.OVERLAY, summary)
            // 상시 서비스는 앱 설치 알림 실행 설정을 따름
            !serviceActivated -> needsActionStatus(summary, R.string.main_reason_service_off)
            // 실행 설정이 켜져도 배터리 최적화 제외가 없으면 서비스가 시작되지 않음
            !refreshed.batteryOptimizationIgnored -> permissionRequiredStatus(tool, AppPermission.BATTERY_OPTIMIZATION, summary)
            // 내용이 없다는 것은 이유에 드러나므로 개수 글을 뺌
            contentCount == 0 -> needsActionStatus(emptyList(), R.string.main_reason_no_contents)
            else -> ToolStatus(tool, ToolState.ON, summary = summary, trailing = ToolTrailing.Switch(true))
        }
    }.flowOn(ioDispatcher)

    override suspend fun setEnabled(enabled: Boolean): ToolToggleResult = toggle.setEnabled(enabled)

    /** 내용 개수(Room 조회, 실패하면 null)와 권한 */
    private suspend fun readRefreshedValues(): RefreshedValues {
        val contentCount = runSuspendCatching { repository.countContents() }.onFailure { failure ->
            Log.w("[StudyPopupStatusSource] 내용 개수 조회 실패: ${failure::class.java.simpleName}")
        }.getOrNull()
        return RefreshedValues(
            contentCount = contentCount,
            overlayGranted = AppPermission.OVERLAY.isGranted(context),
            batteryOptimizationIgnored = AppPermission.BATTERY_OPTIMIZATION.isGranted(context),
        )
    }

    /** 권한이 아닌 이유의 확인 필요(끝은 도구 화면으로 가는 꺾쇠) */
    private fun needsActionStatus(summary: List<ToolText>, @StringRes reasonResId: Int) = ToolStatus(
        tool = tool,
        state = ToolState.NEEDS_ACTION,
        summary = summary,
        needsActionReason = ToolText(reasonResId),
        trailing = ToolTrailing.Chevron,
    )

    /** `refresh`마다 다시 읽는 값 */
    private data class RefreshedValues(
        val contentCount: Int?,
        val overlayGranted: Boolean,
        val batteryOptimizationIgnored: Boolean,
    )
}
