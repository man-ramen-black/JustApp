package com.black.feature.dday.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.black.feature.dday.data.datastore.DdayDataStore
import com.black.feature.dday.data.datastore.ddayDataStore
import com.black.feature.dday.model.DdayStyle
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [DdayRepository]의 스타일 저장·조회와 제외 캘린더 토글·정리 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DdayRepositoryTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = DdayRepository(context)

    /** 각 테스트 전 저장소 초기화(테스트 간 격리) */
    @Before
    fun clearStore() {
        runTest { DdayDataStore(context).clear() }
    }

    /**
     * 저장값이 없으면 기본 스타일을 돌려주는지 검증
     *
     * Given: 빈 저장소
     * When: 스타일 조회
     * Then: 기본값 [DdayStyle]
     */
    @Test
    fun test_01_styleDefaultsWhenEmpty() = runTest {
        /** Given / When / Then **/
        assertEquals(DdayStyle(), repository.getStyle())
    }

    /**
     * 저장한 스타일 7개 값이 그대로 읽히는지 검증
     *
     * Given: 7개 값을 모두 기본값과 다르게 바꾼 스타일
     * When: 저장
     * Then: getStyle이 같은 값
     */
    @Test
    fun test_02_saveStyleRoundTrips() = runTest {
        /** Given **/
        val style = DdayStyle(
            labelTextSize = 30,
            titleTextSize = 22,
            dateTextSize = 14,
            labelGap = 4,
            titleDateGap = 6,
            itemGap = 10,
            padding = 20,
        )

        /** When **/
        val result = repository.saveStyle(style)

        /** Then **/
        assertEquals(true, result.isSuccess)
        assertEquals(style, repository.getStyle())
    }

    /**
     * 저장소에 범위 밖 값이 있어도 읽을 때 범위로 맞춰지는지 검증
     *
     * Given: 제목 글씨 크기 키에 500을 직접 저장
     * When: 스타일 조회
     * Then: 제목 글씨 크기 48
     */
    @Test
    fun test_03_storedOutOfRangeIsClamped() = runTest {
        /** Given **/
        context.ddayDataStore.edit { it[intPreferencesKey("title_text_size")] = 500 }

        /** When / Then **/
        assertEquals(48, repository.getStyle().titleTextSize)
    }

    /**
     * 제외 캘린더 추가·해제가 집합에 반영되는지 검증
     *
     * Given: 빈 저장소
     * When: 3 제외, 5 제외, 3 다시 포함
     * Then: 모두 성공하고 조회가 `setOf(5L)`
     */
    @Test
    fun test_04_setCalendarExcludedTogglesSet() = runTest {
        /** Given / When **/
        val results = listOf(
            repository.setCalendarExcluded(3L, true),
            repository.setCalendarExcluded(5L, true),
            repository.setCalendarExcluded(3L, false),
        )

        /** Then **/
        assertTrue(results.all { it.isSuccess })
        assertEquals(setOf(5L), repository.getExcludedCalendarIds())
    }

    /**
     * 기기에 없는 캘린더 id만 제외 목록에서 지워지는지 검증
     *
     * Given: 3·5·9 제외
     * When: 기기 캘린더 1·3·5로 retainExcludedCalendarIds 호출
     * Then: 성공하고 조회가 `setOf(3L, 5L)`
     */
    @Test
    fun test_05_retainExcludedCalendarIdsRemovesMissing() = runTest {
        /** Given **/
        listOf(3L, 5L, 9L).forEach { repository.setCalendarExcluded(it, true) }

        /** When **/
        val result = repository.retainExcludedCalendarIds(setOf(1L, 3L, 5L))

        /** Then **/
        assertTrue(result.isSuccess)
        assertEquals(setOf(3L, 5L), repository.getExcludedCalendarIds())
    }
}
