package com.black.feature.chiikawaplayer.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.black.feature.chiikawaplayer.data.datastore.ChiikawaPlayerDataStore
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import com.black.test.BaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [ChiikawaPlayerRepository]의 설정 기본값과 저장 반영 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ChiikawaPlayerRepositoryTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dataStore = ChiikawaPlayerDataStore(context)
    private val repository = ChiikawaPlayerRepository(context)

    /** DataStore가 프로세스 단일 인스턴스라 테스트 간 값이 섞이지 않도록 저장값 전체 삭제 */
    @Before
    fun resetBefore() {
        runTest { dataStore.clear() }
    }

    @After
    fun resetAfter() {
        runTest { dataStore.clear() }
    }

    /**
     * 저장 전 기본 설정 조회 검증
     *
     * Given: 저장값을 전체 삭제해 키가 없는 상태
     * When: 설정 Flow 첫 값 조회
     * Then: 켜짐, 엔딩 30초
     */
    @Test
    fun test_01_settingsReturnsDefaultsBeforeSave() = runTest {
        /** Given / When **/
        val settings = repository.settings.first()

        /** Then **/
        assertEquals(ChiikawaPlayerSettings(enabled = true, endingSeconds = 30), settings)
    }

    /**
     * 저장 뒤 설정 Flow 반영 검증
     *
     * Given: 기본값과 다른 꺼짐, 45초
     * When: 두 값을 저장
     * Then: 저장 성공, Flow가 저장한 값을 내보냄
     */
    @Test
    fun test_02_savedValuesAppearInSettings() = runTest {
        /** Given / When **/
        val enabledResult = repository.saveEnabled(false)
        val secondsResult = repository.saveEndingSeconds(45)

        /** Then **/
        assertTrue(enabledResult.isSuccess)
        assertTrue(secondsResult.isSuccess)
        assertEquals(ChiikawaPlayerSettings(enabled = false, endingSeconds = 45), repository.settings.first())
    }
}
