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

    /** 시작 1_000, 종료 시작+60분, 마무리 때 방해 금지를 끄지 않는 세션 */
    private val session = SleepRoutineSession(
        startTimeMillis = 1_000L,
        endTimeMillis = 1_000L + 60 * 60_000L,
        disableDoNotDisturbOnFinish = false,
    )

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
     * 세션이 없을 때 세션 조회와 세션 Flow 검증
     *
     * Given: 시작한 세션 없음
     * When: 세션 조회, 세션 Flow 수집
     * Then: 둘 다 null
     */
    @Test
    fun test_03_sessionIsNullWithoutSession() = runTest {
        /** Given / When / Then **/
        assertNull(repository.getSession())
        assertNull(repository.session.first())
    }

    /**
     * 세션 시작 후 세션 조회와 세션 Flow 검증
     *
     * Given: 시작 1_000, 종료 시작+60분, 마무리 때 방해 금지를 끄지 않는 세션 시작
     * When: 세션 조회, 세션 Flow 수집
     * Then: 둘 다 시작한 세션 그대로(시작 시각 포함)
     */
    @Test
    fun test_04_startSessionStoresSession() = runTest {
        /** Given **/
        repository.startSession(session)

        /** When / Then **/
        assertEquals(session, repository.getSession())
        assertEquals(session, repository.session.first())
    }

    /**
     * 세션 삭제 후 세션 조회와 세션 Flow 검증
     *
     * Given: 시작한 세션
     * When: 세션 삭제
     * Then: 세션 조회·세션 Flow 모두 null
     */
    @Test
    fun test_05_clearSessionRemovesSession() = runTest {
        /** Given **/
        repository.startSession(session)

        /** When **/
        repository.clearSession()

        /** Then **/
        assertNull(repository.getSession())
        assertNull(repository.session.first())
    }

    /**
     * 진행 중에 정지 시간을 바꿔 저장해도 세션 시작 시각이 그대로인지 검증
     *
     * Given: 시작 1_000, 종료 시작+60분 세션 시작
     * When: 정지 시간 30분 설정 저장
     * Then: 세션 조회·세션 Flow 모두 시작한 세션 그대로
     */
    @Test
    fun test_06_savingDurationKeepsSessionStartTime() = runTest {
        /** Given **/
        repository.startSession(session)

        /** When **/
        repository.saveSettings(SleepRoutineSettings(durationMinutes = 30))

        /** Then **/
        assertEquals(session, repository.getSession())
        assertEquals(session, repository.session.first())
    }

    /**
     * 시작 시각·방해 금지 끄기 여부를 저장하기 전 버전이 남긴 세션을 저장된 설정으로 채우는지 검증
     *
     * Given: 정지 시간 30분 설정, 종료 시각 10_000_000만 저장된 세션
     * When: 세션 조회, 세션 Flow 수집
     * Then: 둘 다 시작 시각 종료-30분, 종료 시각 10_000_000, 마무리 때 방해 금지 끄기
     */
    @Test
    fun test_07_legacySessionUsesSavedDuration() = runTest {
        /** Given **/
        repository.saveSettings(SleepRoutineSettings(durationMinutes = 30))
        dataStore.updateLegacySessionEndTime(10_000_000L)

        /** When / Then **/
        val expected = SleepRoutineSession(
            startTimeMillis = 10_000_000L - 30 * 60_000L,
            endTimeMillis = 10_000_000L,
            disableDoNotDisturbOnFinish = true,
        )
        assertEquals(expected, repository.getSession())
        assertEquals(expected, repository.session.first())
    }
}
