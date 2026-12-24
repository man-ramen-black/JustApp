package com.black.feature.studypopup.overlay

import android.app.Activity
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.viewpager2.widget.ViewPager2
import com.black.feature.studypopup.R
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** [StudyPopupView] 창 부착 시 바인딩 동작과 닫기 터치 영역 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class StudyPopupViewTest : BaseTest() {

    /**
     * 창에 부착될 때 크래시 없이 pager에 어댑터가 연결되는지 검증(화면 켜짐 시 오버레이 부착 경로)
     *
     * Given: 화면에 표시 중인 Activity, 앱 테마의 부모 테마로 생성한 StudyPopupView
     * When: StudyPopupView를 Activity 화면에 부착
     * Then: lifecycle RESUMED + pager 어댑터가 StudyPopupPagerAdapter
     */
    @Test
    fun test_01_attachToWindowBindsPagerAdapter() = runTest {
        /** Given **/
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        // 앱 테마(Theme.Black)는 앱 모듈 리소스라 이 모듈에서 참조할 수 없어 그 부모 테마 사용
        val view = StudyPopupView(ContextThemeWrapper(activity, R.style.Theme_MaterialComponents_NoActionBar))

        /** When **/
        activity.setContentView(view)

        /** Then **/
        assertEquals(Lifecycle.State.RESUMED, view.lifecycle.currentState)
        assertTrue(view.findViewById<ViewPager2>(R.id.pager).adapter is StudyPopupPagerAdapter)
    }

    /**
     * 팝업 상자 밖을 눌러야 닫기가 불리고 상자 안 빈 자리(버튼 둘레 여백)는 닫기로 이어지지 않는지 검증
     *
     * Given: Activity 화면에 부착한 StudyPopupView, 닫기를 받는 최상위 레이아웃의 클릭 리스너를 횟수 기록으로 교체
     * When: 상자 아래쪽 가장자리에서 3px 안쪽, 3px 바깥을 차례로 탭
     * Then: 안쪽을 누른 뒤 0번, 바깥을 누른 뒤 1번
     */
    @Test
    fun test_02_tapInsidePopupBoxDoesNotClose() = runTest {
        /** Given **/
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = StudyPopupView(ContextThemeWrapper(activity, R.style.Theme_MaterialComponents_NoActionBar))
        activity.setContentView(view)
        shadowOf(Looper.getMainLooper()).idle()
        val box = view.findViewById<View>(R.id.background)
        val root = box.parent as View
        var closeCount = 0
        root.setOnClickListener { closeCount++ }
        val centerX = (box.left + box.right) / 2f

        /** When **/
        tap(root, centerX, box.bottom - 3f)
        val insideCount = closeCount
        tap(root, centerX, box.bottom + 3f)

        /** Then **/
        assertTrue("상자 높이 ${box.height}", box.height > 0)
        assertEquals(0, insideCount)
        assertEquals(1, closeCount)
    }

    /** [view] 기준 ([x], [y]) 자리를 눌렀다 뗌 */
    private fun tap(view: View, x: Float, y: Float) {
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val event = MotionEvent.obtain(0L, 0L, action, x, y, 0)
            view.dispatchTouchEvent(event)
            event.recycle()
        }
        shadowOf(Looper.getMainLooper()).idle()
    }
}
