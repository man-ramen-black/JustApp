package com.black.feature.tvremote.service

import com.black.core.bluetooth.BluetoothHidRemote
import com.black.core.bluetooth.HidRemoteException
import com.black.core.bluetooth.HidRemoteKey
import com.black.feature.tvremote.R
import com.black.feature.tvremote.model.TvRemoteButton
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [TvRemoteSession]의 요청 순서 처리, 실패 문구, 마지막 요청 3분 뒤 정리 검증 */
@OptIn(ExperimentalCoroutinesApi::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TvRemoteSessionTest : BaseTest() {
    companion object {
        private const val ADDRESS = "EC:FA:5C:83:AF:C5"
    }

    private val remote = mockk<BluetoothHidRemote>()
    private val failures = mutableListOf<Int>()
    private var idleCount = 0
    private var targetAddress: String? = ADDRESS

    @Before
    fun setupMocks() {
        coEvery { remote.send(any(), any()) } returns Result.success(Unit)
        coEvery { remote.register() } returns Result.success(Unit)
        coEvery { remote.connect(any()) } returns Result.success(Unit)
        coEvery { remote.press(any(), any()) } returns Result.success(Unit)
        coEvery { remote.release(any(), any()) } returns Result.success(Unit)
    }

    private fun TestScope.createSession() = TvRemoteSession(
        remote = remote,
        scope = backgroundScope,
        targetAddress = { targetAddress },
        onFailure = { failures += it },
        onIdle = { idleCount++ },
    ).also { it.start() }

    /**
     * 받은 버튼을 받은 순서대로 대상 기기에 보내는지 검증
     *
     * Given: 대상 기기 주소 저장됨
     * When: HOME, BACK 순서로 press
     * Then: send(HOME), send(BACK) 순서, 실패 없음
     */
    @Test
    fun test_01_pressesAreSentInOrder() = runTest {
        /** Given **/
        val session = createSession()

        /** When **/
        session.press(TvRemoteButton.HOME)
        session.press(TvRemoteButton.BACK)
        runCurrent()

        /** Then **/
        coVerifyOrder {
            remote.send(ADDRESS, HidRemoteKey.HOME)
            remote.send(ADDRESS, HidRemoteKey.BACK)
        }
        assertEquals(emptyList<Int>(), failures)
    }

    /**
     * 대상 기기를 고르지 않았으면 보내지 않고 안내 문구를 알리는지 검증
     *
     * Given: 대상 기기 주소 없음
     * When: press(HOME)
     * Then: send 호출 없음, 실패 문구 tv_remote_no_target
     */
    @Test
    fun test_02_noTargetReportsFailureWithoutSending() = runTest {
        /** Given **/
        targetAddress = null
        val session = createSession()

        /** When **/
        session.press(TvRemoteButton.HOME)
        runCurrent()

        /** Then **/
        coVerify(exactly = 0) { remote.send(any(), any()) }
        assertEquals(listOf(R.string.tv_remote_no_target), failures)
    }

    /**
     * 전송 실패 사유가 문구로 바뀌는지 검증
     *
     * Given: send가 CONNECT_TIMEOUT으로 실패
     * When: press(WAKE_UP)
     * Then: 실패 문구 tv_remote_failed_connect
     */
    @Test
    fun test_03_failureReasonMapsToMessage() = runTest {
        /** Given **/
        coEvery { remote.send(any(), any()) } returns
            Result.failure(HidRemoteException(HidRemoteException.Reason.CONNECT_TIMEOUT))
        val session = createSession()

        /** When **/
        session.press(TvRemoteButton.WAKE_UP)
        runCurrent()

        /** Then **/
        assertEquals(listOf(R.string.tv_remote_failed_connect), failures)
    }

    /**
     * 마지막 요청 3분 뒤에만 정리를 알리는지 검증
     *
     * Given: 세션 시작
     * When: 0분에 press, 2분 뒤 press, 다시 2분 진행, 이어서 1분 진행
     * Then: 4분 시점 정리 0회, 5분 시점 정리 1회
     */
    @Test
    fun test_04_idleThreeMinutesAfterLastRequest() = runTest {
        /** Given **/
        val session = createSession()

        /** When **/
        session.press(TvRemoteButton.HOME)
        runCurrent()
        advanceTimeBy(2 * 60_000L)
        session.press(TvRemoteButton.BACK)
        runCurrent()
        advanceTimeBy(2 * 60_000L)
        runCurrent()
        val idleBefore = idleCount
        advanceTimeBy(60_000L + 1)
        runCurrent()

        /** Then **/
        assertEquals(0, idleBefore)
        assertEquals(1, idleCount)
    }

    /**
     * 등록 요청은 HID 앱 등록만 하고 키를 보내지 않는지 검증
     *
     * Given: 세션 시작
     * When: prepare
     * Then: register 호출, send 호출 없음
     */
    @Test
    fun test_05_prepareRegistersOnly() = runTest {
        /** Given **/
        val session = createSession()

        /** When **/
        session.prepare()
        runCurrent()

        /** Then **/
        coVerify { remote.register() }
        coVerify(exactly = 0) { remote.send(any(), any()) }
    }

    /**
     * 연결 요청은 대상 기기에 연결만 하고 키를 보내지 않는지 검증
     *
     * Given: 대상 기기 주소 저장됨
     * When: connect
     * Then: connect(ADDRESS) 호출, send 호출 없음, 실패 없음
     */
    @Test
    fun test_06_connectConnectsTargetOnly() = runTest {
        /** Given **/
        val session = createSession()

        /** When **/
        session.connect()
        runCurrent()

        /** Then **/
        coVerify { remote.connect(ADDRESS) }
        coVerify(exactly = 0) { remote.send(any(), any()) }
        assertEquals(emptyList<Int>(), failures)
    }

    /**
     * 대상 기기를 고르지 않았으면 연결하지 않고 안내 문구를, 연결 시간이 지나면 연결 실패 문구를 알리는지 검증
     *
     * Given: 대상 기기 주소 없음, 이어서 대상 기기 주소 저장·connect가 CONNECT_TIMEOUT 실패
     * When: connect 두 번
     * Then: connect 한 번 호출, 실패 [tv_remote_no_target, tv_remote_failed_connect]
     */
    @Test
    fun test_07_connectFailuresShowMessages() = runTest {
        /** Given **/
        targetAddress = null
        coEvery { remote.connect(any()) } returns
            Result.failure(HidRemoteException(HidRemoteException.Reason.CONNECT_TIMEOUT))
        val session = createSession()

        /** When **/
        session.connect()
        runCurrent()
        targetAddress = ADDRESS
        session.connect()
        runCurrent()

        /** Then **/
        coVerify(exactly = 1) { remote.connect(ADDRESS) }
        assertEquals(listOf(R.string.tv_remote_no_target, R.string.tv_remote_failed_connect), failures)
    }

    /**
     * 누르고 있기와 떼기를 다른 요청과 받은 순서대로 눌림·뗌으로 보내는지 검증
     *
     * Given: 대상 기기 주소 저장됨
     * When: hold(RIGHT), press(HOME), release(RIGHT)
     * Then: press(RIGHT), send(HOME), release(RIGHT) 순서, 실패 없음
     */
    @Test
    fun test_08_holdAndReleaseAreSentInOrder() = runTest {
        /** Given **/
        val session = createSession()

        /** When **/
        session.hold(TvRemoteButton.RIGHT)
        session.press(TvRemoteButton.HOME)
        session.release(TvRemoteButton.RIGHT)
        runCurrent()

        /** Then **/
        coVerifyOrder {
            remote.press(ADDRESS, HidRemoteKey.RIGHT)
            remote.send(ADDRESS, HidRemoteKey.HOME)
            remote.release(ADDRESS, HidRemoteKey.RIGHT)
        }
        assertEquals(emptyList<Int>(), failures)
    }

    /**
     * 대상 기기를 고르지 않았으면 누르고 있기는 안내 문구를 알리고 떼기는 문구 없이 넘기는지 검증
     *
     * Given: 대상 기기 주소 없음
     * When: hold(UP), release(UP)
     * Then: press·release 호출 없음, 실패 [tv_remote_no_target] 한 번
     */
    @Test
    fun test_09_holdWithoutTargetReportsOnce() = runTest {
        /** Given **/
        targetAddress = null
        val session = createSession()

        /** When **/
        session.hold(TvRemoteButton.UP)
        session.release(TvRemoteButton.UP)
        runCurrent()

        /** Then **/
        coVerify(exactly = 0) {
            remote.press(any(), any())
            remote.release(any(), any())
        }
        assertEquals(listOf(R.string.tv_remote_no_target), failures)
    }
}
