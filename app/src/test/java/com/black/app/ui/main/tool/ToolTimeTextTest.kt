package com.black.app.ui.main.tool

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.black.app.R
import com.black.test.BaseTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.util.Calendar

/** [relativeTimeText]·[recentRelativeTimeText]의 경과 시간별 문구 선택과 [ToolClockTime]의 기기 12·24시간 설정 형식 변환 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ToolTimeTextTest : BaseTest() {

    /** 오늘 [hour]시 [minute]분 시각 */
    private fun todayAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * 1분 미만 경과는 "방금"인지 검증
     *
     * Given: 기준 시각보다 30초 전 시각
     * When: 상대 시각 문구 생성
     * Then: main_time_just_now
     */
    @Test
    fun test_01_justNowUnderOneMinute() {
        /** Given **/
        val now = todayAt(12, 0)

        /** When **/
        val text = relativeTimeText(now - 30_000L, now)

        /** Then **/
        assertEquals(ToolText(R.string.main_time_just_now), text)
    }

    /**
     * 1시간 미만 경과는 "N분 전"인지 검증
     *
     * Given: 기준 시각보다 3분 전 시각
     * When: 상대 시각 문구 생성
     * Then: main_time_minutes_ago, 인자 3
     */
    @Test
    fun test_02_minutesAgoUnderOneHour() {
        /** Given **/
        val now = todayAt(12, 0)

        /** When **/
        val text = relativeTimeText(now - 3 * 60_000L, now)

        /** Then **/
        assertEquals(ToolText(R.string.main_time_minutes_ago, listOf(3)), text)
    }

    /**
     * 1시간 이상 경과는 시각 문구인지 검증
     *
     * Given: 기준 12:00, 대상 09:05
     * When: 상대 시각 문구 생성
     * Then: main_time_clock, 인자 ToolClockTime(09:05)
     */
    @Test
    fun test_03_clockOverOneHour() {
        /** Given **/
        val now = todayAt(12, 0)

        /** When **/
        val text = relativeTimeText(todayAt(9, 5), now)

        /** Then **/
        assertEquals(ToolText(R.string.main_time_clock, listOf(ToolClockTime(todayAt(9, 5)))), text)
    }

    /**
     * 1시간 미만만 상대 시각을 돌려주는지 검증
     *
     * Given: 기준 12:00, 대상 11:01(59분 전)과 11:00(60분 전)
     * When: 1시간 미만 상대 시각 문구 생성
     * Then: 11:01은 main_time_minutes_ago 인자 59, 11:00은 null
     */
    @Test
    fun test_04_recentRelativeOnlyUnderOneHour() {
        /** Given **/
        val now = todayAt(12, 0)

        /** When **/
        val underHour = recentRelativeTimeText(todayAt(11, 1), now)
        val atHour = recentRelativeTimeText(todayAt(11, 0), now)

        /** Then **/
        assertEquals(ToolText(R.string.main_time_minutes_ago, listOf(59)), underHour)
        assertNull(atHour)
    }

    /**
     * 시각이 기기 24시간 설정을 따르는지 검증
     *
     * Given: 기기 시각 형식 24시간, 21:05 시각
     * When: 시각 문구 변환
     * Then: "21:05"
     */
    @Test
    fun test_05_clockTimeFollows24HourSetting() {
        /** Given **/
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")

        /** When **/
        val text = ToolClockTime(todayAt(21, 5)).format(context)

        /** Then **/
        assertEquals("21:05", text)
    }

    /**
     * 시각이 기기 12시간 설정을 따르는지 검증
     *
     * Given: 기기 시각 형식 12시간, 21:05 시각
     * When: 시각 문구 변환
     * Then: "9:05"가 들고 24시간 표기 "21"은 없음(오전, 오후 표기는 로캘마다 달라 검사하지 않음)
     */
    @Test
    fun test_06_clockTimeFollows12HourSetting() {
        /** Given **/
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")

        /** When **/
        val text = ToolClockTime(todayAt(21, 5)).format(context)

        /** Then **/
        assertTrue(text, text.contains("9:05"))
        assertFalse(text, text.contains("21"))
    }
}
