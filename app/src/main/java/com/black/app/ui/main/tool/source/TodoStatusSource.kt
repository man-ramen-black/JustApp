package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.relativeTimeText
import com.black.core.util.AppPermission
import com.black.core.util.Log
import com.black.feature.todo.data.TodoRepository
import com.black.feature.todo.data.TodoSettingsRepository
import com.black.feature.todo.model.Todo
import com.black.feature.todo.model.TodoSyncState
import com.black.feature.todo.model.TodoSyncStatus
import com.black.feature.todo.notification.TodoPermissionStatus
import com.black.feature.todo.ui.todoSyncFailureMessageResId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Todo 메인 상태
 *
 * 노션 연결이 없으면 꺼짐, 연결됐으면 완료 개수와 마지막 동기화 결과.
 * 연결됐는데 Todo 알림을 표시할 수 없거나 정확한 알람이 없으면 확인 필요
 *
 * @param clock 마지막 동기화 상대 시각 계산용 현재 시각
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class TodoStatusSource(
    private val todoRepository: TodoRepository,
    private val settingsRepository: TodoSettingsRepository,
    private val permissionStatus: TodoPermissionStatus,
    private val clock: () -> Long,
    private val ioDispatcher: CoroutineDispatcher,
) : ToolStatusSource {
    @Inject
    constructor(
        todoRepository: TodoRepository,
        settingsRepository: TodoSettingsRepository,
        permissionStatus: TodoPermissionStatus,
    ) : this(todoRepository, settingsRepository, permissionStatus, System::currentTimeMillis, Dispatchers.IO)

    override val tool = ToolKey.TODO

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = combine(
        settingsRepository.connection,
        tasksOrNull(),
        settingsRepository.lastSync,
        refresh.map { missingPermission() },
    ) { connection, tasks, lastSync, missingPermission ->
        // 연결이 없으면 권한이 없어도 꺼짐
        if (!connection.isConfigured) {
            return@combine ToolStatus(tool, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_todo_not_connected)))
        }
        // 완료 개수와 마지막 동기화 결과, 빠진 권한이 있으면 확인 필요
        val summary = listOfNotNull(
            tasks?.let { ToolText(R.string.main_status_todo_progress, listOf(it.size, it.count { task -> task.done })) },
            lastSync?.let(::syncText),
        )
        if (missingPermission != null) {
            permissionRequiredStatus(tool, missingPermission, summary)
        } else {
            ToolStatus(tool, ToolState.ON, summary = summary)
        }
    }.flowOn(ioDispatcher)

    /**
     * Todo 목록(Room), 조회에 실패하면 null 한 번
     *
     * 예외가 combine까지 올라가면 상태 Flow가 끝나므로 완료 개수 글만 빼고 나머지 상태는 이어 받음
     */
    private fun tasksOrNull(): Flow<List<Todo>?> = todoRepository.tasks
        .map<List<Todo>, List<Todo>?> { it }
        .catch { failure ->
            Log.w("[TodoStatusSource] Todo 목록 조회 실패: ${failure::class.java.simpleName}")
            emit(null)
        }

    /** Todo 알림 표시 불가면 알림 표시, 정확한 알람이 없으면 정확한 알람, 모두 갖췄으면 null */
    private fun missingPermission(): AppPermission? = when {
        !permissionStatus.canShowTodoNotifications() -> AppPermission.NOTIFICATION
        !permissionStatus.canScheduleExactAlarms() -> AppPermission.EXACT_ALARM
        else -> null
    }

    /**
     * 마지막 동기화 결과 문구
     *
     * 성공이면 상대 시각, 실패 문구가 있는 결과면 동기화 실패, 미설정(연결 전 시도)은 지금 연결과 무관해 null
     */
    private fun syncText(lastSync: TodoSyncState): ToolText? = when {
        lastSync.status == TodoSyncStatus.SUCCESS ->
            ToolText(R.string.main_status_synced, listOf(relativeTimeText(lastSync.timeMillis, clock())))
        todoSyncFailureMessageResId(lastSync.status) != null -> ToolText(R.string.main_status_sync_failed)
        else -> null
    }
}
