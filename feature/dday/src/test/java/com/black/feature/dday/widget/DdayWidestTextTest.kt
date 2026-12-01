package com.black.feature.dday.widget

import android.content.Context
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import androidx.test.core.app.ApplicationProvider
import com.black.feature.dday.R
import com.black.feature.dday.model.DdayItem
import com.black.feature.dday.model.DdayStyle
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.annotation.GraphicsMode

/**
 * [findWidestText]의 가장 넓은 남은 날짜·제목·날짜 고르기 검증
 *
 * 기본(레거시) 그래픽 모드의 `measureText`는 글꼴 폭이 아닌 상수에 가까운 값을 줘서, 네이티브 그래픽 모드로 실제 글꼴 폭을 씀.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DdayWidestTextTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun regularWidth(text: String, textSizeSp: Int): Float {
        val paint = TextPaint().apply {
            typeface = Typeface.DEFAULT
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSizeSp.toFloat(), context.resources.displayMetrics)
        }
        return paint.measureText(text)
    }

    private fun itemOf(title: String?, dateText: String, label: String = "D-1") =
        DdayItem(eventId = 1L, title = title, label = label, dateText = dateText, begin = 1L, end = 2L)

    /**
     * 항목이 없으면 빈 문구를 고르는지 검증
     *
     * Given: 빈 항목 목록
     * When: findWidestText 호출
     * Then: 남은 날짜·제목·날짜 모두 빈 문구
     */
    @Test
    fun test_01_emptyItemsReturnEmptyText() = runTest {
        /** Given / When **/
        val widest = findWidestText(context, emptyList(), DdayStyle())

        /** Then **/
        assertEquals(DdayWidestText(label = "", title = "", date = ""), widest)
    }

    /**
     * 가장 넓은 남은 날짜 라벨을 고르는지 검증
     *
     * Given: D-9와 D-Day 라벨의 항목
     * When: findWidestText 호출
     * Then: 라벨은 D-Day
     */
    @Test
    fun test_02_widestLabelIsPicked() = runTest {
        /** Given **/
        val items = listOf(itemOf("a", "1", label = "D-9"), itemOf("a", "1", label = "D-Day"))

        /** When **/
        val widest = findWidestText(context, items, DdayStyle())

        /** Then **/
        assertEquals("D-Day", widest.label)
    }

    /**
     * 제목과 날짜를 각각 가장 넓은 것으로 고르는지 검증
     *
     * Given: 짧은 제목에 긴 날짜인 항목과 긴 제목에 짧은 날짜인 항목
     * When: findWidestText 호출
     * Then: 제목은 긴 제목, 날짜는 긴 날짜
     */
    @Test
    fun test_03_widestTitleAndDateArePickedSeparately() = runTest {
        /** Given **/
        val items = listOf(itemOf("제모", "11/23 Mon AM 10:00"), itemOf("SDK개발팀 업무 티켓팅", "11/22 Sun"))

        /** When **/
        val widest = findWidestText(context, items, DdayStyle())

        /** Then **/
        assertEquals(DdayWidestText(label = "D-1", title = "SDK개발팀 업무 티켓팅", date = "11/23 Mon AM 10:00"), widest)
    }

    /**
     * 글자 수가 아니라 그려지는 너비로 고르는지 검증
     *
     * Given: 글자 수는 적지만 넓은 한글 제목 "가나다라"와 글자 수는 많지만 좁은 제목 "iiiiii"
     * When: findWidestText 호출
     * Then: 제목은 "가나다라"
     */
    @Test
    fun test_04_widestIsDecidedByRenderedWidth() = runTest {
        /** Given **/
        val items = listOf(itemOf("iiiiii", "1"), itemOf("가나다라", "1"))

        /** When **/
        val widest = findWidestText(context, items, DdayStyle())

        /** Then **/
        assertEquals("가나다라", widest.title)
        assertTrue(regularWidth("가나다라", 16) > regularWidth("iiiiii", 16))
    }

    /**
     * 제목이 없는 항목은 제목 없음 문구로 재는지 검증
     *
     * Given: 제목이 null인 항목과 제목이 "a"인 항목
     * When: findWidestText 호출
     * Then: 제목은 제목 없음 문구
     */
    @Test
    fun test_05_untitledUsesPlaceholder() = runTest {
        /** Given **/
        val items = listOf(itemOf(null, "1"), itemOf("a", "1"))

        /** When **/
        val widest = findWidestText(context, items, DdayStyle())

        /** Then **/
        assertEquals(context.getString(R.string.dday_untitled), widest.title)
    }
}
