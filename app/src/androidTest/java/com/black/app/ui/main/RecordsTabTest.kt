package com.black.app.ui.main

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.black.app.R
import com.black.app.testutil.BaseUiTest
import com.black.app.ui.main.records.AppUsageItem
import com.black.app.ui.main.records.DeviceLogDay
import com.black.app.ui.main.records.DeviceLogSection
import com.black.app.ui.main.records.RecordsTab
import com.black.app.ui.main.records.RecordsTabTestTags
import com.black.app.ui.main.records.RecordsUiState
import com.black.app.ui.main.records.SyncItem
import com.black.app.ui.main.records.ToolOpenItem
import com.black.app.ui.main.records.ToolOpenSection
import com.black.app.ui.main.records.UsageSection
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.clockText
import com.black.core.ui.theme.BlackTheme
import com.black.core.util.AppPermission
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.ScreenOnRecord
import com.black.feature.usagelog.model.UnlockRecord
import com.black.feature.usagelog.ui.UsageLogRecordItem
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * [RecordsTab]이 섹션별 상태를 그리는지 검증하는 Compose UI 테스트
 *
 * 앱 사용 시간, 동기화 결과, 기기 기록이 권한과 저장된 기록에 따라 갈려 HiltTestActivity에 setContent로
 * [RecordsUiState]를 주입해 분기마다 검증. 폭은 휴대폰 폭(한 열 배치)으로 고정.
 */
@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RecordsTabTest : BaseUiTest() {

    private val clickedTools = mutableListOf<ToolKey>()
    private val allowedPermissions = mutableListOf<AppPermission>()
    private var exportCount = 0

    /**
     * 앱 사용 시간을 읽었으면 합계와 앱별 사용 시간을 보여 주는지 검증
     *
     * Given:
     * - 합계 102분, 앱 3개(YouTube 58분, Chrome 31분, 카카오톡 13분)
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 합계 "1시간 42분", 머리 캡션에 "대상 앱 3개"
     * - 앱 이름 3개와 "58분" 표시
     */
    @Test
    fun test_01_usageLoaded() {
        /** Given **/
        val usage = UsageSection.Loaded(
            totalMinutes = 102,
            apps = listOf(
                AppUsageItem("YouTube", 58, hasSessions = true),
                AppUsageItem("Chrome", 31, hasSessions = true),
                AppUsageItem("카카오톡", 13, hasSessions = true),
            ),
        )
        hostRecordsTab(RecordsUiState(usage = usage, deviceLog = DeviceLogSection.Off))

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTextDisplayed("1시간 42분")
        composeRule.onNodeWithText("대상 앱 3개", substring = true).assertIsDisplayed()
        listOf("YouTube", "Chrome", "카카오톡", "58분").forEach { assertTextDisplayed(it) }
    }

    /**
     * 사용 정보 접근이 없으면 권한 행을 두고 누르면 그 권한 허용을 요청하는지 검증
     *
     * Given:
     * - 대상 앱 3개, 사용 정보 접근 없음
     * When:
     * - "사용 정보 접근" 행 클릭
     * Then:
     * - onAllowPermission(사용 정보 접근) 호출
     */
    @Test
    fun test_02_usageNoPermissionRow() {
        /** Given **/
        hostRecordsTab(RecordsUiState(usage = UsageSection.NoPermission(3), deviceLog = DeviceLogSection.Off))

        /** When **/
        clickText("사용 정보 접근")

        /** Then **/
        composeRule.runOnIdle {
            assertEquals(listOf(AppPermission.USAGE_ACCESS), allowedPermissions)
        }
    }

    /**
     * 동기화와 전송 행이 도구마다 마지막 시각 문구와 결과를 보여 주고 누르면 그 도구 화면 열기를 요청하는지 검증
     *
     * Given:
     * - Todo 동기화 성공(3분 전), 기기 사용 기록 전송 실패(미전송 18건)
     * When:
     * - Todo 동기화 행 클릭
     * Then:
     * - Todo 행에 "마지막 동기화", "3분 전", "성공"
     * - 기기 사용 기록 행에 "마지막 전송", "미전송 18건", "실패"
     * - onClickTool(Todo) 호출
     */
    @Test
    fun test_03_syncItems() {
        /** Given **/
        val syncs = listOf(
            SyncItem(
                ToolKey.TODO,
                ToolText(R.string.main_records_todo_sync, listOf(clockText(SYNC_TIME_MILLIS))),
                ToolText(R.string.main_time_minutes_ago, listOf(3)),
                success = true,
            ),
            SyncItem(
                ToolKey.USAGE_LOG,
                ToolText(R.string.main_records_usage_log_send, listOf(clockText(SYNC_TIME_MILLIS))),
                relativeText = null,
                success = false,
                detail = ToolText(R.string.main_records_unsent, listOf(18)),
            ),
        )
        hostRecordsTab(RecordsUiState(usage = UsageSection.NoTargetApps, syncs = syncs, deviceLog = DeviceLogSection.Off))
        scrollToText("마지막 동기화")

        /** When **/
        composeRule.onNode(hasText("마지막 동기화", substring = true)).performClick()

        /** Then **/
        composeRule.onNode(hasText("마지막 동기화", substring = true))
            .assertTextContains("3분 전", substring = true)
            .assertTextContains("성공")
        composeRule.onNode(hasText("마지막 전송", substring = true))
            .assertTextContains("미전송 18건", substring = true)
            .assertTextContains("실패")
        composeRule.runOnIdle {
            assertEquals(listOf(ToolKey.TODO), clickedTools)
        }
    }

    /**
     * 기기 사용 기록 수집이 꺼져 있으면 안내 행을 두고 누르면 기기 사용 기록 화면 열기를 요청하는지 검증
     *
     * Given:
     * - 최근 기기 기록 섹션이 꺼짐
     * When:
     * - 수집 꺼짐 안내 행 클릭
     * Then:
     * - onClickTool(기기 사용 기록) 호출
     */
    @Test
    fun test_04_deviceLogOff() {
        /** Given **/
        hostRecordsTab(RecordsUiState(usage = UsageSection.NoTargetApps, deviceLog = DeviceLogSection.Off))
        scrollToText(DEVICE_LOG_OFF)

        /** When **/
        clickText(DEVICE_LOG_OFF)

        /** Then **/
        composeRule.runOnIdle {
            assertEquals(listOf(ToolKey.USAGE_LOG), clickedTools)
        }
    }

    /**
     * 최근 기기 기록이 날짜 머리 아래에 시각만 보여 주는지 검증
     *
     * Given:
     * - 오늘 09:05 화면 켜짐, 어제 23:40 잠금 해제 기록
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - "오늘", "어제" 날짜 머리와 "화면 켜짐", "잠금 해제" 기록 표시
     * - 시각 "9:05"(12시간 형식이면 "오전 9:05") 표시
     * - 오늘 날짜의 "MM-dd" 글자는 어디에도 없음
     */
    @Test
    fun test_05_deviceLogDays() {
        /** Given **/
        val today = LocalDate.now()
        val todayMillis = millisOf(today, LocalTime.of(9, 5))
        val yesterdayMillis = millisOf(today.minusDays(1), LocalTime.of(23, 40))
        val deviceLog = DeviceLogSection.On(
            listOf(
                DeviceLogDay(ToolText(R.string.main_records_today), listOf(UsageLogRecordItem(1L, ScreenOnRecord(todayMillis)))),
                DeviceLogDay(ToolText(R.string.main_records_yesterday), listOf(UsageLogRecordItem(2L, UnlockRecord(yesterdayMillis)))),
            ),
        )
        hostRecordsTab(RecordsUiState(usage = UsageSection.NoTargetApps, deviceLog = deviceLog))
        scrollToText("잠금 해제")

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        listOf("오늘", "어제", "화면 켜짐", "잠금 해제").forEach { assertTextDisplayed(it) }
        composeRule.onNodeWithText("9:05", substring = true).assertIsDisplayed()
        assertTextNotExists(String.format("%02d-%02d", today.monthValue, today.dayOfMonth), substring = true)
    }

    /**
     * 최근 기기 기록 조회가 실패하면 기록 없음과 다른 실패 문구를 보여 주는지 검증
     *
     * Given:
     * - 최근 기기 기록 섹션이 조회 실패
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - "최근 기기 기록을 읽지 못했습니다." 표시
     * - 기록 없음 문구 "기록 없음" 없음
     */
    @Test
    fun test_06_deviceLogFailed() {
        /** Given **/
        hostRecordsTab(RecordsUiState(usage = UsageSection.Loading, deviceLog = DeviceLogSection.Failed))
        scrollToText(DEVICE_LOG_FAILED)

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        assertTextDisplayed(DEVICE_LOG_FAILED)
        assertTextNotExists("기록 없음")
    }

    /**
     * 자정을 넘긴 공백 기록은 끝 시각에 날짜를 붙이고 같은 날 끝난 공백 기록은 시각만 보여 주는지 검증
     *
     * Given:
     * - 오늘 08:00부터 09:30까지 공백, 어제 23:00부터 오늘 07:00까지 공백(어제 날짜 머리 아래)
     * When:
     * - 초기 렌더링 상태 유지(별도 조작 없음)
     * Then:
     * - 어제 머리 아래 공백 문구에 오늘 "MM.dd"와 "7:00까지" 표시
     * - 오늘 공백 문구는 "9:30까지"이고 날짜 없음
     */
    @Test
    fun test_07_gapCrossingMidnightShowsEndDate() {
        /** Given **/
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val todayGap = GapRecord(
            start = millisOf(today, LocalTime.of(8, 0)),
            end = millisOf(today, LocalTime.of(9, 30)),
            cause = GapCause.COLLECTION_OFF,
        )
        val crossingGap = GapRecord(
            start = millisOf(yesterday, LocalTime.of(23, 0)),
            end = millisOf(today, LocalTime.of(7, 0)),
            cause = GapCause.COLLECTION_OFF,
        )
        val deviceLog = DeviceLogSection.On(
            listOf(
                DeviceLogDay(ToolText(R.string.main_records_today), listOf(UsageLogRecordItem(2L, todayGap))),
                DeviceLogDay(ToolText(R.string.main_records_yesterday), listOf(UsageLogRecordItem(1L, crossingGap))),
            ),
        )
        hostRecordsTab(RecordsUiState(usage = UsageSection.NoTargetApps, deviceLog = deviceLog))
        val todayMonthDay = String.format("%02d.%02d", today.monthValue, today.dayOfMonth)
        scrollToText("7:00까지")

        /** When **/
        // 초기 렌더링 상태 그대로 검증(별도 조작 없음)

        /** Then **/
        composeRule.onNode(hasText("7:00까지", substring = true) and hasText(todayMonthDay, substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("9:30까지", substring = true) and !hasText(todayMonthDay, substring = true)).assertIsDisplayed()
    }

    /**
     * 자주 연 도구를 횟수 순 막대로 보여 주고 내보내기 버튼으로 내보내기를 요청하는지 검증
     *
     * Given:
     * - 자주 연 도구 Todo 7회, 디데이 위젯 3회
     * When:
     * - 자주 연 도구 섹션까지 스크롤 후 내보내기 버튼 클릭
     * Then:
     * - 머리 캡션 "최근 30일", 도구 이름과 "7회", "3회" 표시
     * - onExportFeatureUsage 한 번 호출
     */
    @Test
    fun test_08_toolOpensLoadedAndExport() {
        /** Given **/
        val toolOpens = ToolOpenSection.Loaded(listOf(ToolOpenItem(ToolKey.TODO, 7), ToolOpenItem(ToolKey.DDAY, 3)))
        hostRecordsTab(RecordsUiState(deviceLog = DeviceLogSection.Off, toolOpens = toolOpens))
        scrollListToTag(RecordsTabTestTags.LIST, RecordsTabTestTags.EXPORT_BUTTON)

        /** When **/
        clickTag(RecordsTabTestTags.EXPORT_BUTTON)

        /** Then **/
        listOf("최근 30일", "Todo", "디데이 위젯", "7회", "3회").forEach { assertTextDisplayed(it) }
        composeRule.runOnIdle {
            assertEquals(1, exportCount)
        }
    }

    /**
     * 연 도구가 없어도 빈 안내와 내보내기 버튼을 두는지 검증
     *
     * Given:
     * - 자주 연 도구 빈 목록
     * When:
     * - 자주 연 도구 섹션까지 스크롤
     * Then:
     * - "최근 30일 동안 연 도구가 없습니다." 표시, 내보내기 버튼 표시
     */
    @Test
    fun test_09_toolOpensEmptyKeepsExport() {
        /** Given **/
        hostRecordsTab(RecordsUiState(deviceLog = DeviceLogSection.Off, toolOpens = ToolOpenSection.Loaded(emptyList())))

        /** When **/
        scrollListToTag(RecordsTabTestTags.LIST, RecordsTabTestTags.EXPORT_BUTTON)

        /** Then **/
        assertTextDisplayed("최근 30일 동안 연 도구가 없습니다.")
        assertTagDisplayed(RecordsTabTestTags.EXPORT_BUTTON)
    }

    /** 기록 목록을 [text]가 있는 항목이 보일 때까지 스크롤(화면 밖 지연 목록 항목은 의미 트리에 없음) */
    private fun scrollToText(text: String) {
        composeRule.onNodeWithTag(RecordsTabTestTags.LIST).performScrollToNode(hasText(text, substring = true))
    }

    /** 기기 기본 시간대의 [date] [time] 시각 */
    private fun millisOf(date: LocalDate, time: LocalTime): Long =
        date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** RecordsTab을 휴대폰 폭, [records] 상태로 HiltTestActivity에 setContent로 호스팅 */
    private fun hostRecordsTab(records: RecordsUiState) {
        onHostActivity { activity ->
            activity.setContent {
                BlackTheme {
                    RecordsTab(
                        records = records,
                        onClickTool = { clickedTools.add(it) },
                        onAllowPermission = { allowedPermissions.add(it) },
                        onExportFeatureUsage = { exportCount++ },
                        modifier = Modifier.requiredWidth(390.dp),
                    )
                }
            }
        }
    }

    private companion object {
        const val DEVICE_LOG_OFF = "기기 사용 기록 수집이 꺼져 있습니다."
        const val DEVICE_LOG_FAILED = "최근 기기 기록을 읽지 못했습니다."

        /** 동기화, 전송 시각(값은 표시 형식과 무관한 임의 시각) */
        const val SYNC_TIME_MILLIS = 1_765_727_100_000L
    }
}
