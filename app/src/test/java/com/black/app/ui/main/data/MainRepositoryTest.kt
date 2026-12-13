package com.black.app.ui.main.data

import com.black.app.ui.main.tool.ToolKey
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.every
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [MainRepository]의 고정 도구 목록 기본값·필터·최대 개수·해제·저장 실패와 저장 갱신 안의 판정 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class MainRepositoryTest : BaseTest() {

    @MockK
    lateinit var dataStore: MainDataStore

    /** 갱신 함수가 받은 변환을 적용한 저장값(null은 저장한 적 없음) */
    private var storedNames: List<String>? = null

    /** 저장값을 [names]로 두고 갱신 함수가 그 값에 변환을 적용해 저장하도록 목업 */
    private fun givenStoredNames(names: List<String>?) {
        storedNames = names
        every { dataStore.pinnedToolNames() } returns flowOf(names)
        coEvery { dataStore.updatePinnedToolNames(any()) } answers {
            storedNames = firstArg<(List<String>?) -> List<String>?>()(storedNames)
            Result.success(Unit)
        }
    }

    /**
     * 저장한 적 없으면 기본 고정 목록을 쓰는지 검증
     *
     * Given: 저장값 null
     * When: pinnedTools 수집
     * Then: [SLEEP_ROUTINE, USAGE_TIMER, TV_REMOTE]
     */
    @Test
    fun test_01_defaultPinnedWhenNothingSaved() = runTest {
        /** Given **/
        every { dataStore.pinnedToolNames() } returns flowOf(null)

        /** When **/
        val pinned = MainRepository(dataStore).pinnedTools.first()

        /** Then **/
        assertEquals(listOf(ToolKey.SLEEP_ROUTINE, ToolKey.USAGE_TIMER, ToolKey.TV_REMOTE), pinned)
    }

    /**
     * 알 수 없는 이름은 버리는지 검증
     *
     * Given: 저장값 ["TODO", "REMOVED_TOOL"]
     * When: pinnedTools 수집
     * Then: [TODO]
     */
    @Test
    fun test_02_unknownNamesDropped() = runTest {
        /** Given **/
        every { dataStore.pinnedToolNames() } returns flowOf(listOf("TODO", "REMOVED_TOOL"))

        /** When **/
        val pinned = MainRepository(dataStore).pinnedTools.first()

        /** Then **/
        assertEquals(listOf(ToolKey.TODO), pinned)
    }

    /**
     * 4개가 이미 고정돼 있으면 더 고정하지 않는지 검증
     *
     * Given: 4개 고정 상태
     * When: pin(CALCULATOR)
     * Then: 저장값 그대로, LIMIT_REACHED
     */
    @Test
    fun test_03_pinAppendsUpToFour() = runTest {
        /** Given **/
        val saved = listOf("TODO", "DDAY", "USAGE_LOG", "STUDY_POPUP")
        givenStoredNames(saved)

        /** When **/
        val result = MainRepository(dataStore).pin(ToolKey.CALCULATOR)

        /** Then **/
        assertEquals(PinResult.LIMIT_REACHED, result)
        assertEquals(saved, storedNames)
    }

    /**
     * 고정 해제 시 저장값에서 빠지는지 검증
     *
     * Given: 기본 고정 목록(저장값 없음)
     * When: unpin(TV_REMOTE)
     * Then: 성공, 저장값이 [SLEEP_ROUTINE, USAGE_TIMER]
     */
    @Test
    fun test_04_unpinRemoves() = runTest {
        /** Given **/
        givenStoredNames(null)

        /** When **/
        val result = MainRepository(dataStore).unpin(ToolKey.TV_REMOTE)

        /** Then **/
        assertTrue(result)
        assertEquals(listOf("SLEEP_ROUTINE", "USAGE_TIMER"), storedNames)
    }

    /**
     * 고정, 해제 저장에 실패하면 실패를 돌려주는지 검증
     *
     * Given: 기본 고정 목록(저장값 없음), 저장이 실패
     * When: pin(CALCULATOR), unpin(TV_REMOTE)
     * Then: SAVE_FAILED, false
     */
    @Test
    fun test_05_pinSaveFailure() = runTest {
        /** Given **/
        every { dataStore.pinnedToolNames() } returns flowOf(null)
        coEvery { dataStore.updatePinnedToolNames(any()) } returns Result.failure(IllegalStateException("write failed"))

        /** When **/
        val pinResult = MainRepository(dataStore).pin(ToolKey.CALCULATOR)
        val unpinResult = MainRepository(dataStore).unpin(ToolKey.TV_REMOTE)

        /** Then **/
        assertEquals(PinResult.SAVE_FAILED, pinResult)
        assertFalse(unpinResult)
    }

    /**
     * 고정 판정을 저장 갱신 안에서 받은 목록으로 하는지 검증
     *
     * Given: 목록 Flow는 저장값 없음(기본 3개)을 내지만 갱신 안에서 읽은 저장값은 4개(그사이 다른 고정이 저장됨)
     * When: pin(CALCULATOR)
     * Then: 갱신 안의 4개 기준으로 LIMIT_REACHED, 저장값 그대로
     */
    @Test
    fun test_06_pinJudgedInsideUpdate() = runTest {
        /** Given **/
        val saved = listOf("TODO", "DDAY", "USAGE_LOG", "STUDY_POPUP")
        givenStoredNames(saved)
        every { dataStore.pinnedToolNames() } returns flowOf(null)

        /** When **/
        val result = MainRepository(dataStore).pin(ToolKey.CALCULATOR)

        /** Then **/
        assertEquals(PinResult.LIMIT_REACHED, result)
        assertEquals(saved, storedNames)
    }

    /**
     * 저장값이 없을 때 고정하지 않은 도구를 해제하면 저장한 적 없는 상태로 두는지 검증
     *
     * Given: 기본 고정 목록(저장값 없음)
     * When: unpin(CALCULATOR)
     * Then: 성공, 저장값 null(기본 목록을 명시 저장하지 않음)
     */
    @Test
    fun test_07_unpinNotPinnedKeepsUnsaved() = runTest {
        /** Given **/
        givenStoredNames(null)

        /** When **/
        val result = MainRepository(dataStore).unpin(ToolKey.CALCULATOR)

        /** Then **/
        assertTrue(result)
        assertNull(storedNames)
    }
}
