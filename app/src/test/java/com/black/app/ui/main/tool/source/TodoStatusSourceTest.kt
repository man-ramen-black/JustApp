package com.black.app.ui.main.tool.source

import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.util.AppPermission
import com.black.feature.todo.data.TodoRepository
import com.black.feature.todo.data.TodoSettingsRepository
import com.black.feature.todo.model.Todo
import com.black.feature.todo.model.TodoConnection
import com.black.feature.todo.model.TodoReminder
import com.black.feature.todo.model.TodoSyncState
import com.black.feature.todo.model.TodoSyncStatus
import com.black.feature.todo.notification.TodoPermissionStatus
import com.black.test.BaseTest
import com.black.test.collectDuring
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.time.Instant

/** [TodoStatusSource]의 연결·완료 개수·동기화 결과·권한별 상태 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TodoStatusSourceTest : BaseTest() {

    @MockK
    lateinit var todoRepository: TodoRepository

    @MockK
    lateinit var settingsRepository: TodoSettingsRepository

    @MockK
    lateinit var permissionStatus: TodoPermissionStatus

    private val nowMillis = todayAt(12, 0)

    private val connected = TodoConnection(token = "token", dataSourceId = "source")

    /** 5개 중 2개 완료 */
    private val fiveTasksTwoDone = List(5) { index -> todo(pageId = "page-$index", done = index < 2) }

    private fun TestScope.createSource() =
        TodoStatusSource(todoRepository, settingsRepository, permissionStatus, { nowMillis }, UnconfinedTestDispatcher(testScheduler))

    private fun todo(pageId: String, done: Boolean) = Todo(
        pageId = pageId,
        title = pageId,
        done = done,
        due = null,
        reminder = TodoReminder.NONE,
        content = "",
        lastEditedTime = Instant.EPOCH,
        url = "",
    )

    /** 연결, 5개 중 2개 완료, 마지막 동기화 [lastSync], Todo 알림·정확한 알람 허용 여부 설정 */
    private fun givenTodo(
        connection: TodoConnection = connected,
        lastSync: TodoSyncState? = TodoSyncState(nowMillis - 3 * 60_000L, TodoSyncStatus.SUCCESS),
        canShowNotifications: Boolean = true,
        canScheduleExactAlarms: Boolean = true,
    ) {
        every { settingsRepository.connection } returns MutableStateFlow(connection)
        every { settingsRepository.lastSync } returns MutableStateFlow(lastSync)
        every { todoRepository.tasks } returns MutableStateFlow(fiveTasksTwoDone)
        every { permissionStatus.canShowTodoNotifications() } returns canShowNotifications
        every { permissionStatus.canScheduleExactAlarms() } returns canScheduleExactAlarms
    }

    /**
     * 노션 연결이 없으면 꺼짐인지 검증
     *
     * Given: 연결 정보 없음
     * When: 상태 수집
     * Then: OFF, "Notion 연결 안 됨"
     */
    @Test
    fun test_01_notConnectedIsOff() = runTest {
        /** Given **/
        givenTodo(connection = TodoConnection(token = "", dataSourceId = ""))

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(ToolKey.TODO, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_todo_not_connected))),
            status,
        )
    }

    /**
     * 연결됐으면 완료 개수와 마지막 동기화 상대 시각이 보이는지 검증
     *
     * Given: 연결됨, 5개 중 2개 완료, 3분 전 동기화 성공, 권한 모두 허용
     * When: 상태 수집
     * Then: ON, ["5개 중 2개 완료", "3분 전 동기화"]
     */
    @Test
    fun test_02_connectedShowsProgressAndSync() = runTest {
        /** Given **/
        givenTodo()

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(
                ToolKey.TODO,
                ToolState.ON,
                summary = listOf(
                    ToolText(R.string.main_status_todo_progress, listOf(5, 2)),
                    ToolText(R.string.main_status_synced, listOf(ToolText(R.string.main_time_minutes_ago, listOf(3)))),
                ),
            ),
            status,
        )
    }

    /**
     * 마지막 동기화가 실패면 동기화 실패가 보이는지 검증
     *
     * Given: 연결됨, 마지막 동기화 네트워크 오류
     * When: 상태 수집
     * Then: summary에 "동기화 실패"
     */
    @Test
    fun test_03_syncFailureShowsFailed() = runTest {
        /** Given **/
        givenTodo(lastSync = TodoSyncState(nowMillis - 60_000L, TodoSyncStatus.NETWORK_ERROR))

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            listOf(ToolText(R.string.main_status_todo_progress, listOf(5, 2)), ToolText(R.string.main_status_sync_failed)),
            status.summary,
        )
    }

    /**
     * 연결됐는데 정확한 알람이 없으면 확인 필요인지 검증
     *
     * Given: 연결됨, 정확한 알람 없음
     * When: 상태 수집
     * Then: NEEDS_ACTION, 이유 "정확한 알람 허용 필요", Allow(EXACT_ALARM), 상태 글 유지
     */
    @Test
    fun test_04_exactAlarmMissingNeedsAction() = runTest {
        /** Given **/
        givenTodo(canScheduleExactAlarms = false)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(permissionReason(AppPermission.EXACT_ALARM), status.needsActionReason)
        assertEquals(ToolTrailing.Allow(AppPermission.EXACT_ALARM), status.trailing)
        assertEquals(2, status.summary.size)
    }

    /**
     * 연결됐는데 Todo 알림을 표시할 수 없으면 알림 표시 확인 필요인지 검증
     *
     * Given: 연결됨, Todo 알림 표시 불가
     * When: 상태 수집
     * Then: NEEDS_ACTION, Allow(NOTIFICATION)
     */
    @Test
    fun test_05_notificationBlockedNeedsAction() = runTest {
        /** Given **/
        givenTodo(canShowNotifications = false)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.NEEDS_ACTION, status.state)
        assertEquals(ToolTrailing.Allow(AppPermission.NOTIFICATION), status.trailing)
    }

    /**
     * 연결 안 된 Todo는 권한이 없어도 확인 필요가 아닌지 검증
     *
     * Given: 연결 정보 없음, 정확한 알람 없음
     * When: 상태 수집
     * Then: OFF
     */
    @Test
    fun test_06_notConnectedIgnoresMissingPermission() = runTest {
        /** Given **/
        givenTodo(connection = TodoConnection(token = "", dataSourceId = ""), canScheduleExactAlarms = false)

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(ToolState.OFF, status.state)
    }

    /**
     * refresh가 올 때마다 권한을 다시 읽는지 검증
     *
     * Given: 연결됨, 정확한 알람 없음
     * When: 정확한 알람 허용 후 refresh를 한 번 더 보냄
     * Then: NEEDS_ACTION 다음 ON
     */
    @Test
    fun test_07_refreshRereadsPermission() = runTest {
        /** Given **/
        givenTodo(canScheduleExactAlarms = false)
        val refresh = MutableSharedFlow<Unit>(replay = 1)
        refresh.emit(Unit)

        /** When **/
        val statuses = collectDuring(createSource().status(refresh)) {
            every { permissionStatus.canScheduleExactAlarms() } returns true
            refresh.emit(Unit)
        }

        /** Then **/
        assertEquals(listOf(ToolState.NEEDS_ACTION, ToolState.ON), statuses.map { it.state })
    }

    /**
     * Todo 목록 조회에서 예외가 나면 완료 개수만 빼고 상태를 내는지 검증
     *
     * Given: 연결됨, 3분 전 동기화 성공, Todo 목록 Flow가 IllegalStateException
     * When: 상태 수집
     * Then: ON, ["3분 전 동기화"]
     */
    @Test
    fun test_08_tasksFailureOmitsProgress() = runTest {
        /** Given **/
        givenTodo()
        every { todoRepository.tasks } returns flow { throw IllegalStateException() }

        /** When **/
        val status = createSource().status(flowOf(Unit)).first()

        /** Then **/
        assertEquals(
            ToolStatus(
                ToolKey.TODO,
                ToolState.ON,
                summary = listOf(ToolText(R.string.main_status_synced, listOf(ToolText(R.string.main_time_minutes_ago, listOf(3))))),
            ),
            status,
        )
    }
}
