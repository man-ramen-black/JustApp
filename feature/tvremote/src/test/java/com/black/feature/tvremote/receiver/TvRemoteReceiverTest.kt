package com.black.feature.tvremote.receiver

import android.content.Context
import android.content.Intent
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.feature.tvremote.service.TvRemoteController
import com.black.test.BaseTest
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowToast

/** [TvRemoteReceiver]의 버튼 이름 해석, 무시 조건, 시작 실패 토스트 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TvRemoteReceiverTest : BaseTest() {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun setupMocks() {
        mockkObject(TvRemoteController)
        every { TvRemoteController.send(any(), any()) } returns true
    }

    private fun receive(action: String, button: String?) {
        val intent = Intent(action).apply { button?.let { putExtra(TvRemoteButton.EXTRA_BUTTON, it) } }
        TvRemoteReceiver().onReceive(context, intent)
    }

    /**
     * 화면 버튼과 터치 패드 입력 이름을 해석해 넘기는지 검증
     *
     * Given: TV_REMOTE 액션
     * When: button=wake_up, button=ok 수신
     * Then: send(WAKE_UP), send(OK)
     */
    @Test
    fun test_01_knownButtonsAreSent() {
        /** Given / When **/
        receive(TvRemoteButton.ACTION, "wake_up")
        receive(TvRemoteButton.ACTION, "ok")

        /** Then **/
        verify { TvRemoteController.send(any(), TvRemoteButton.WAKE_UP) }
        verify { TvRemoteController.send(any(), TvRemoteButton.OK) }
    }

    /**
     * 모르는 버튼 이름과 엑스트라 없음은 무시하는지 검증
     *
     * Given: TV_REMOTE 액션
     * When: button=unknown, 엑스트라 없음 수신
     * Then: send 호출 없음
     */
    @Test
    fun test_02_unknownButtonIsIgnored() {
        /** Given / When **/
        receive(TvRemoteButton.ACTION, "unknown")
        receive(TvRemoteButton.ACTION, null)

        /** Then **/
        verify(exactly = 0) { TvRemoteController.send(any(), any()) }
    }

    /**
     * 다른 액션은 무시하는지 검증
     *
     * Given: 다른 액션
     * When: button=home 수신
     * Then: send 호출 없음
     */
    @Test
    fun test_03_otherActionIsIgnored() {
        /** Given / When **/
        receive("com.black.app.action.OTHER", "home")

        /** Then **/
        verify(exactly = 0) { TvRemoteController.send(any(), any()) }
    }

    /**
     * 서비스를 시작하지 못하면 토스트로 알리는지 검증
     *
     * Given: send가 false
     * When: button=home 수신
     * Then: 마지막 토스트가 tv_remote_start_denied
     */
    @Test
    fun test_04_startDeniedShowsToast() {
        /** Given **/
        every { TvRemoteController.send(any(), any()) } returns false

        /** When **/
        receive(TvRemoteButton.ACTION, "home")

        /** Then **/
        assertEquals(context.getString(R.string.tv_remote_start_denied), ShadowToast.getTextOfLatestToast())
    }
}
