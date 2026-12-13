package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.ui.main.tool.ToolClockTime
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolProgress
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.feature.sleeproutine.data.SleepRoutineRepository
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.ui.SleepRoutineProgress
import com.black.feature.sleeproutine.ui.SleepRoutineSystemControl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import com.black.feature.sleeproutine.R as SleepRoutineR

/**
 * 수면 루틴 메인 상태
 *
 * 서비스가 돌거나 세션이 남아 있으면(수면 루틴 화면의 진행 중 판단과 같음) 진행 중이고, 종료 시각·남은 분과
 * 메인 고정 타일의 진행 막대 정보를 채움. 진행 중이 아니면 꺼짐과 저장된 정지 시간.
 * 남은 분은 수면 루틴 화면과 같은 [SleepRoutineProgress.minuteTicks]로 표시가 바뀌는 때마다 다시 냄.
 * 진행 막대 길이는 세션의 시작·종료 시각에서 구해 진행 중에 정지 시간을 바꿔 저장해도 그대로임.
 * 정지 시간은 suspend 조회라 `refresh`마다 다시 읽음.
 * 시작 때 단계별 실패 안내가 이미 있어 확인 필요는 없음
 *
 * @param clock 남은 분·경과 계산용 현재 시각
 * @param ioDispatcher 정지 시간 설정 조회와 상태 계산을 실행할 디스패처(메인 스레드 밖)
 */
class SleepRoutineStatusSource(
    private val repository: SleepRoutineRepository,
    private val systemControl: SleepRoutineSystemControl,
    private val clock: () -> Long,
    private val ioDispatcher: CoroutineDispatcher,
) : ToolStatusSource {
    @Inject
    constructor(
        repository: SleepRoutineRepository,
        systemControl: SleepRoutineSystemControl,
    ) : this(repository, systemControl, System::currentTimeMillis, Dispatchers.IO)

    override val tool = ToolKey.SLEEP_ROUTINE

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = channelFlow {
        combine(
            systemControl.running,
            repository.session,
            refresh.map { repository.getSettings().durationMinutes },
        ) { running, session, durationMinutes -> statusFlow(running, session, durationMinutes) }
            // 실행 여부·세션·정지 시간이 바뀌면 이전 세션의 남은 분 갱신을 멈추고 새 상태로 바꿈
            .collectLatest { statuses -> statuses.collect { send(it) } }
    }.flowOn(ioDispatcher)

    /** 실행 여부·세션·정지 시간에 따른 상태, 진행 중 세션이면 남은 분 표시가 바뀔 때마다 다시 냄 */
    private fun statusFlow(running: Boolean, session: SleepRoutineSession?, durationMinutes: Int): Flow<ToolStatus> = when {
        !running && session == null -> flowOf(
            ToolStatus(tool, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_duration_minutes, listOf(durationMinutes)))),
        )
        // 서비스 시작 직후 세션이 기록되기 전
        session == null -> flowOf(ToolStatus(tool, ToolState.RUNNING, summary = listOf(ToolText(R.string.main_status_in_progress))))
        else -> SleepRoutineProgress.minuteTicks(session.endTimeMillis, clock).map { nowMillis -> runningStatus(session, nowMillis) }
    }

    /** 세션이 기록된 진행 중 상태, 종료 시각이 지났으면 남은 분과 진행 막대 없이 종료 시각만 */
    private fun runningStatus(session: SleepRoutineSession, nowMillis: Long): ToolStatus {
        val endTimeMillis = session.endTimeMillis
        val inProgressText = ToolText(R.string.main_status_in_progress)
        val endText = ToolText(SleepRoutineR.string.sleep_routine_end_time_label, listOf(ToolClockTime(endTimeMillis)))
        val progress = SleepRoutineProgress.of(session.startTimeMillis, endTimeMillis, nowMillis)
            ?: return ToolStatus(tool, ToolState.RUNNING, summary = listOf(inProgressText, endText))
        return ToolStatus(
            tool = tool,
            state = ToolState.RUNNING,
            summary = listOf(
                inProgressText,
                endText,
                // 진행 중 타일이 진행 막대 옆 남은 시간과 같은 글을 상태 글에서 빼도록 타일과 같은 문구 리소스를 씀
                ToolText(R.string.main_remain_minutes, listOf(progress.remainingMinutes)),
            ),
            progress = ToolProgress(
                fraction = progress.fraction,
                remainMinutes = progress.remainingMinutes,
                startTime = ToolClockTime(session.startTimeMillis),
                endTime = ToolClockTime(endTimeMillis),
            ),
        )
    }
}
