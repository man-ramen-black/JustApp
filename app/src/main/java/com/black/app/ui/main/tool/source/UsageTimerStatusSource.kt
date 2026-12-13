package com.black.app.ui.main.tool.source

import android.content.Context
import com.black.app.R
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.core.system.AppUsageTimeRepository
import com.black.core.util.AppPermission
import com.black.core.util.Log
import com.black.core.util.firstMissing
import com.black.core.util.runSuspendCatching
import com.black.feature.usagetimer.data.UsageTimerRepository
import com.black.feature.usagetimer.overlay.UsageTimerGlobal
import com.black.feature.usagetimer.ui.buildAppUsageDisplay
import com.black.feature.usagetimer.ui.formatUsageMinutes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

/**
 * 앱 사용 타이머 메인 상태
 *
 * 대상 앱이 없으면 꺼짐, 일시정지 중이면 끝나는 시각, 그 밖에는 대상 앱 수와 최근 사용 시간.
 * 값이 모두 suspend 조회라 `refresh`마다 다시 읽고, 대상 앱이 있는데 접근성 서비스나 다른 앱 위에 표시가 없으면 확인 필요.
 * 최근 사용 시간은 사용 타이머 화면과 같은 기간·구간 이어 붙이기 간격·합계 계산을 쓰고, 사용 정보 접근이 없거나 조회에 실패하면 뺌.
 * 사용 기록 조회가 느릴 수 있어 refresh마다 직전 사용 시간 글(대상 앱이 같을 때만, 구독 후 처음이면 없음)을 붙인 상태를 먼저 내고,
 * 사용 시간을 읽으면 새 글을 붙인 상태를 이어서 냄. 먼저 낼 상태가 직전에 낸 상태와 같으면(바뀐 것이 사용 시간뿐) 조회가 끝날 때까지
 * 직전 상태를 그대로 둠. 권한을 허용하고 돌아온 경우처럼 권한, 대상 앱, 일시정지 판정이 바뀌면 조회를 기다리지 않고 바로 반영됨.
 * 주 생성자는 테스트용이고 운영 코드는 [Inject] 보조 생성자를 씀
 *
 * @param ioDispatcher 권한 판정과 사용 구간 조회, 화면 표시 모델 계산(구간이 많을 수 있음)을 실행할 디스패처(메인 스레드 밖)
 */
class UsageTimerStatusSource(
    private val context: Context,
    private val repository: UsageTimerRepository,
    private val appUsageTimeRepository: AppUsageTimeRepository,
    private val ioDispatcher: CoroutineDispatcher,
) : ToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        repository: UsageTimerRepository,
        appUsageTimeRepository: AppUsageTimeRepository,
    ) : this(context, repository, appUsageTimeRepository, Dispatchers.IO)

    override val tool = ToolKey.USAGE_TIMER

    /** 구독 하나에서 직전에 낸 상태와 마지막으로 읽은 사용 시간 */
    private class StatusHistory {
        var lastStatus: ToolStatus? = null

        /** 마지막으로 사용 시간을 읽은 대상 앱 */
        var usageApps: List<String>? = null

        /** [usageApps]의 사용 시간 글(사용 정보 접근이 없거나 조회에 실패했으면 null) */
        var usageText: ToolText? = null
    }

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = flow {
        val history = StatusHistory()
        refresh.collect {
            emitStatuses(history)
        }
    }.flowOn(ioDispatcher)

    /** refresh 한 번의 상태 */
    private suspend fun FlowCollector<ToolStatus>.emitStatuses(history: StatusHistory) {
        val selectedApps = repository.getSelectedApps()
        if (selectedApps.isEmpty()) {
            emitAndRecord(history, ToolStatus(tool, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_target_apps))))
            return
        }
        // 대상 앱이 있으면 타이머를 띄우는 데 필요한 권한 확인
        val missingPermission = listOf(AppPermission.ACCESSIBILITY, AppPermission.OVERLAY).firstMissing(context)
        // 일시정지 중이면 끝나는 시각만
        val pauseEndTime = repository.getActivePauseEndTime()
        if (pauseEndTime != null) {
            val pausedText = ToolText(R.string.main_status_paused_until, listOf(ToolClockTime(pauseEndTime)))
            emitAndRecord(history, statusOf(listOf(pausedText), missingPermission))
            return
        }
        // 직전 사용 시간 글을 붙인 상태를 먼저 냄(직전에 낸 상태와 같으면 조회가 끝날 때까지 그대로 둠)
        val targetAppsText = ToolText(R.string.main_status_target_apps, listOf(selectedApps.size))
        val carriedUsageText = history.usageText.takeIf { history.usageApps == selectedApps }
        val earlyStatus = statusOf(listOfNotNull(targetAppsText, carriedUsageText), missingPermission)
        val earlyEmitted = earlyStatus != history.lastStatus
        if (earlyEmitted) {
            emitAndRecord(history, earlyStatus)
        }
        // 최근 사용 시간을 읽어 붙인 상태(먼저 낸 상태와 같으면 다시 내지 않음)
        val usageText = recentUsageText(selectedApps)
        history.usageApps = selectedApps
        history.usageText = usageText
        val status = statusOf(listOfNotNull(targetAppsText, usageText), missingPermission)
        if (!earlyEmitted || status != earlyStatus) {
            emitAndRecord(history, status)
        }
    }

    private suspend fun FlowCollector<ToolStatus>.emitAndRecord(history: StatusHistory, status: ToolStatus) {
        emit(status)
        history.lastStatus = status
    }

    /** 대상 앱이 있을 때의 상태(빠진 권한이 있으면 확인 필요) */
    private fun statusOf(summary: List<ToolText>, missingPermission: AppPermission?): ToolStatus =
        if (missingPermission != null) {
            permissionRequiredStatus(tool, missingPermission, summary)
        } else {
            ToolStatus(tool, ToolState.ON, summary = summary)
        }

    /** 대상 앱의 최근 사용 시간 합계 문구, 사용 정보 접근이 없거나 조회에 실패하면 null */
    private suspend fun recentUsageText(selectedApps: List<String>): ToolText? {
        val recentUsage = runSuspendCatching {
            appUsageTimeRepository.getRecentUsageSessions(
                selectedApps,
                UsageTimerGlobal.RECENT_USAGE_PERIOD,
                UsageTimerGlobal.SESSION_GRACE_MILLIS,
            )
        }.onFailure { failure ->
            Log.w("[UsageTimerStatusSource] 최근 사용 구간 조회 실패: ${failure::class.java.simpleName}")
        }.getOrNull() ?: return null
        // 사용 타이머 화면처럼 앱마다 분 단위로 내린 줄 시간의 합을 더함
        val displays = recentUsage.sessions.values.map { buildAppUsageDisplay(it, recentUsage.queriedAtMillis) }
        val usageText = formatUsageMinutes(context.resources, displays.sumOf { it.totalMinutes }, displays.any { it.hasSessions })
        return ToolText(R.string.main_status_recent_usage, listOf(UsageTimerGlobal.RECENT_USAGE_PERIOD.inWholeHours, usageText))
    }
}
