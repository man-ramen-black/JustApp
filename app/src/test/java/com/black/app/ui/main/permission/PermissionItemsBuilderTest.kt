package com.black.app.ui.main.permission

import android.content.Context
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolTrailing
import com.black.core.util.AppPermission
import com.black.test.BaseTest
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [PermissionItemsBuilder]의 허용 필요, 허용 안 됨, 허용됨 분류와 권한별 도구 대응 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PermissionItemsBuilderTest : BaseTest() {

    /** 권한 판정을 [build]의 인자로 넘기므로 Context는 쓰지 않음 */
    private val builder = PermissionItemsBuilder(mockk<Context>())

    /** [states]의 도구만 담은 도구별 상태 */
    private fun statusesOf(vararg states: Pair<ToolKey, ToolState>): Map<ToolKey, ToolStatus> =
        states.associate { (tool, state) -> tool to ToolStatus(tool, state) }

    /** 결과에서 [permission] 행 */
    private fun List<PermissionItem>.itemOf(permission: AppPermission): PermissionItem = first { it.permission == permission }

    /**
     * 허용되지 않은 권한을 켜진 도구가 쓰면 허용 필요인지 검증
     *
     * Given: 정확한 알람만 허용 안 됨, Todo가 켜짐이고 수면 루틴은 상태 없음
     * When: 행 생성
     * Then: 정확한 알람이 REQUIRED이고 동작 조건 문구는 정확한 알람 문구
     */
    @Test
    fun test_01_requiredWhenInUseToolUsesIt() = runTest {
        /** Given **/
        val statuses = statusesOf(ToolKey.TODO to ToolState.ON)

        /** When **/
        val items = builder.build(statuses) { it != AppPermission.EXACT_ALARM }

        /** Then **/
        val item = items.itemOf(AppPermission.EXACT_ALARM)
        assertEquals(PermissionStatus.REQUIRED, item.status)
        assertEquals(R.string.main_permission_condition_exact_alarm, item.conditionResId)
    }

    /**
     * 확인 필요 도구도 허용 필요로 세는지 검증
     *
     * Given: 배터리 최적화 제외만 허용 안 됨, 쓰는 도구 중 스터디 팝업만 확인 필요이고 나머지는 상태 없음
     * When: 행 생성
     * Then: 배터리 최적화 제외가 REQUIRED
     */
    @Test
    fun test_02_requiredWhenNeedsAction() = runTest {
        /** Given **/
        val statuses = statusesOf(ToolKey.STUDY_POPUP to ToolState.NEEDS_ACTION)

        /** When **/
        val items = builder.build(statuses) { it != AppPermission.BATTERY_OPTIMIZATION }

        /** Then **/
        assertEquals(PermissionStatus.REQUIRED, items.itemOf(AppPermission.BATTERY_OPTIMIZATION).status)
    }

    /**
     * 진행 중 도구도 허용 필요로 세는지 검증
     *
     * Given: 방해 금지 접근만 허용 안 됨, 수면 루틴 진행 중
     * When: 행 생성
     * Then: 방해 금지 접근이 REQUIRED
     */
    @Test
    fun test_03_requiredWhenRunning() = runTest {
        /** Given **/
        val statuses = statusesOf(ToolKey.SLEEP_ROUTINE to ToolState.RUNNING)

        /** When **/
        val items = builder.build(statuses) { it != AppPermission.DO_NOT_DISTURB }

        /** Then **/
        assertEquals(PermissionStatus.REQUIRED, items.itemOf(AppPermission.DO_NOT_DISTURB).status)
    }

    /**
     * 허용되지 않은 권한을 쓰는 도구가 모두 꺼져 있으면 허용 안 됨인지 검증
     *
     * Given: 방해 금지 접근 허용 안 됨, 수면 루틴 꺼짐
     * When: 행 생성
     * Then: 방해 금지 접근이 NOT_GRANTED
     */
    @Test
    fun test_04_notGrantedWhenUsingToolsOff() = runTest {
        /** Given **/
        val statuses = statusesOf(ToolKey.SLEEP_ROUTINE to ToolState.OFF)

        /** When **/
        val items = builder.build(statuses) { it != AppPermission.DO_NOT_DISTURB }

        /** Then **/
        assertEquals(PermissionStatus.NOT_GRANTED, items.itemOf(AppPermission.DO_NOT_DISTURB).status)
    }

    /**
     * 허용된 권한은 쓰는 도구가 켜져 있어도 허용됨인지 검증
     *
     * Given: 모든 권한 허용, Todo 켜짐
     * When: 행 생성
     * Then: 12행 모두 GRANTED
     */
    @Test
    fun test_05_grantedSection() = runTest {
        /** Given **/
        val statuses = statusesOf(ToolKey.TODO to ToolState.ON)

        /** When **/
        val items = builder.build(statuses) { true }

        /** Then **/
        assertEquals(AppPermission.entries.size, items.size)
        assertEquals(List(AppPermission.entries.size) { PermissionStatus.GRANTED }, items.map { it.status })
    }

    /**
     * 도구 탭이 허용 버튼을 보이는 권한은 허용 판정과 상관없이 허용 필요인지 검증
     *
     * Given: 모든 권한 허용, Todo가 확인 필요 + 알림 표시 허용 버튼(Todo 알림 채널만 꺼진 경우)
     * When: 행 생성
     * Then: 알림 표시만 REQUIRED이고 맨 앞, 나머지는 GRANTED
     */
    @Test
    fun test_06_requiredWhenToolShowsAllowButton() = runTest {
        /** Given **/
        val statuses = mapOf(
            ToolKey.TODO to ToolStatus(
                ToolKey.TODO,
                ToolState.NEEDS_ACTION,
                trailing = ToolTrailing.Allow(AppPermission.NOTIFICATION),
            ),
        )

        /** When **/
        val items = builder.build(statuses) { true }

        /** Then **/
        assertEquals(AppPermission.NOTIFICATION, items.first().permission)
        assertEquals(PermissionStatus.REQUIRED, items.first().status)
        assertEquals(List(AppPermission.entries.size - 1) { PermissionStatus.GRANTED }, items.drop(1).map { it.status })
    }

    /**
     * 권한별 쓰는 도구가 스펙 5.6 표 12행과 같은지 검증
     *
     * Given: 모든 권한 허용
     * When: 행 생성
     * Then: 행마다 tools가 표의 도구 목록(순서 포함), 위치는 기기 사용 기록과 Todo(집 도착 알림이 Wi-Fi 이름에 의존)
     */
    @Test
    fun test_07_toolMapping() = runTest {
        /** Given **/
        val expected = mapOf(
            AppPermission.EXACT_ALARM to listOf(ToolKey.TODO, ToolKey.SLEEP_ROUTINE),
            AppPermission.ACCESSIBILITY to listOf(ToolKey.USAGE_TIMER, ToolKey.FLOATING_BUTTON, ToolKey.SLEEP_ROUTINE),
            AppPermission.NOTIFICATION_LISTENER to listOf(ToolKey.USAGE_LOG, ToolKey.TODO, ToolKey.SLEEP_ROUTINE, ToolKey.CHIIKAWA_PLAYER),
            AppPermission.OVERLAY to listOf(ToolKey.USAGE_TIMER, ToolKey.FLOATING_BUTTON, ToolKey.SLEEP_ROUTINE, ToolKey.STUDY_POPUP),
            AppPermission.NOTIFICATION to listOf(
                ToolKey.TODO,
                ToolKey.APP_INSTALL_NOTIFICATION,
                ToolKey.SLEEP_ROUTINE,
                ToolKey.FLOATING_BUTTON,
                ToolKey.TV_REMOTE,
            ),
            AppPermission.USAGE_ACCESS to listOf(ToolKey.USAGE_TIMER, ToolKey.USAGE_LOG),
            AppPermission.BATTERY_OPTIMIZATION to listOf(
                ToolKey.APP_INSTALL_NOTIFICATION,
                ToolKey.STUDY_POPUP,
                ToolKey.USAGE_LOG,
                ToolKey.TV_REMOTE,
            ),
            AppPermission.DO_NOT_DISTURB to listOf(ToolKey.SLEEP_ROUTINE),
            AppPermission.LOCATION to listOf(ToolKey.USAGE_LOG, ToolKey.TODO),
            AppPermission.SMS_CONTACTS to listOf(ToolKey.USAGE_LOG),
            AppPermission.CALENDAR to listOf(ToolKey.DDAY),
            AppPermission.NEARBY_DEVICES to listOf(ToolKey.TV_REMOTE),
        )

        /** When **/
        val items = builder.build(emptyMap()) { true }

        /** Then **/
        assertEquals(expected, items.associate { it.permission to it.tools })
    }

    /**
     * 결과가 허용 필요, 허용 안 됨, 허용됨 순이고 같은 분류 안은 선언 순서인지 검증
     *
     * Given: 알림 접근, 다른 앱 위에 표시, 캘린더, 정확한 알람이 허용 안 됨, 기기 사용 기록과 스터디 팝업만 켜짐
     * When: 행 생성
     * Then: 알림 접근, 다른 앱 위에 표시(REQUIRED) 다음 정확한 알람, 캘린더(NOT_GRANTED) 다음 나머지 8개(GRANTED, 선언 순서)
     */
    @Test
    fun test_08_sortedRequiredFirst() = runTest {
        /** Given **/
        val statuses = statusesOf(
            ToolKey.USAGE_LOG to ToolState.ON,
            ToolKey.STUDY_POPUP to ToolState.ON,
        )
        val deniedPermissions = setOf(
            AppPermission.NOTIFICATION_LISTENER,
            AppPermission.OVERLAY,
            AppPermission.CALENDAR,
            AppPermission.EXACT_ALARM,
        )

        /** When **/
        val items = builder.build(statuses) { it !in deniedPermissions }

        /** Then **/
        val grantedPermissions = AppPermission.entries.filter { it !in deniedPermissions }
        assertEquals(
            listOf(AppPermission.NOTIFICATION_LISTENER, AppPermission.OVERLAY, AppPermission.EXACT_ALARM, AppPermission.CALENDAR) +
                grantedPermissions,
            items.map { it.permission },
        )
        assertEquals(
            List(2) { PermissionStatus.REQUIRED } + List(2) { PermissionStatus.NOT_GRANTED } +
                List(grantedPermissions.size) { PermissionStatus.GRANTED },
            items.map { it.status },
        )
    }

    /**
     * 도구 화면에서 요청하는 권한의 도구 대응이 [AppPermission.requestedInToolScreen]과 맞는지 검증
     *
     * Given: [PERMISSION_REQUEST_TOOL]
     * When: 키와 도구 확인
     * Then: 캘린더는 디데이 위젯, 근처 기기는 TV 리모컨이고 키는 requestedInToolScreen인 권한 전부
     */
    @Test
    fun test_09_requestToolMatchesRequestedInToolScreen() = runTest {
        /** Given / When **/
        val requestedInToolScreen = AppPermission.entries.filter { it.requestedInToolScreen }.toSet()

        /** Then **/
        assertEquals(
            mapOf(AppPermission.CALENDAR to ToolKey.DDAY, AppPermission.NEARBY_DEVICES to ToolKey.TV_REMOTE),
            PERMISSION_REQUEST_TOOL,
        )
        assertEquals(requestedInToolScreen, PERMISSION_REQUEST_TOOL.keys)
    }
}
