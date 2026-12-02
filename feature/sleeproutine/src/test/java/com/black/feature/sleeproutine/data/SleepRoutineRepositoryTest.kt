package com.black.feature.sleeproutine.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.feature.sleeproutine.data.datastore.SleepRoutineDataStore
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.model.SleepRoutineSettings
import com.black.test.BaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [SleepRoutineRepository]의 설정 저장·조회와 진행 중 세션 저장·삭제 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SleepRoutineRepositoryTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dataStore = SleepRoutineDataStore(context)
    private val repository = SleepRoutineRepository(context)

    /** DataStore가 프로세스 단일 인스턴스라 테스트 간 값이 섞이지 않도록 저장값 전체 삭제 */
    @Before
    fun resetBefore() {
        runTest { reset() }
    }

    @After
    fun resetAfter() {
        runTest { reset() }
    }

    private suspend fun reset() {
        dataStore.clear()
    }

    /**
     * 저장 전 기본 설정 조회 검증
     *
     * Given: 저장값을 전체 삭제해 키가 없는 상태
     * When: 설정 조회
     * Then: 기본값
     */
    @Test
    fun test_01_getSettingsReturnsDefaultsBeforeSave() = runTest {
        /** Given / When / Then **/
        assertEquals(SleepRoutineSettings(), repository.getSettings())
    }

    /**
     * 설정 저장 후 같은 값 조회 검증
     *
     * Given: 기본값과 다른 설정
     * When: 저장 후 조회
     * Then: 저장 성공, 같은 값 반환
     */
    @Test
    fun test_02_saveSettingsRoundTrip() = runTest {
        /** Given **/
        val settings = SleepRoutineSettings("https://youtu.be/abc", 30, false, 9)

        /** When **/
        val result = repository.saveSettings(settings)

        /** Then **/
        assertTrue(result.isSuccess)
        assertEquals(settings, repository.getSettings())
    }

    /**
     * 세션이 없을 때 세션과 종료 시각 검증
     *
     * Given: 시작한 세션 없음
     * When: 세션 조회, 종료 시각 Flow 수집
     * Then: 둘 다 null
     */
    @Test
    fun test_03_sessionIsNullWithoutSession() = runTest {
        /** Given / When / Then **/
        assertNull(repository.getSession())
        assertNull(repository.sessionEndTime.first())
    }

    /**
     * 세션 시작 후 세션과 종료 시각 검증
     *
     * Given: 종료 시각 1_000, 마무리 때 방해 금지를 끄지 않는 세션 시작
     * When: 세션 조회, 종료 시각 Flow 수집
     * Then: 시작한 세션 그대로, 종료 시각 1_000
     */
    @Test
    fun test_04_startSessionStoresSession() = runTest {
        /** Given **/
        val session = SleepRoutineSession(endTimeMillis = 1_000L, disableDoNotDisturbOnFinish = false)
        repository.startSession(session)

        /** When / Then **/
        assertEquals(session, repository.getSession())
        assertEquals(1_000L, repository.sessionEndTime.first())
    }

    /**
     * 세션 삭제 후 세션과 종료 시각 검증
     *
     * Given: 시작한 세션
     * When: 세션 삭제
     * Then: 세션 조회·종료 시각 Flow 모두 null
     */
    @Test
    fun test_05_clearSessionRemovesSession() = runTest {
        /** Given **/
        repository.startSession(SleepRoutineSession(endTimeMillis = 1_000L, disableDoNotDisturbOnFinish = false))

        /** When **/
        repository.clearSession()

        /** Then **/
        assertNull(repository.getSession())
        assertNull(repository.sessionEndTime.first())
    }
}
