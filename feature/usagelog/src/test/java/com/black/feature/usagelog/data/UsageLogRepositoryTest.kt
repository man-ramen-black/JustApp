package com.black.feature.usagelog.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.black.feature.usagelog.data.database.UsageLogDao
import com.black.feature.usagelog.data.database.UsageLogDatabase
import com.black.feature.usagelog.data.database.UsageLogEntity
import com.black.feature.usagelog.model.AppUsageRecord
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.ScreenOnRecord
import com.black.test.BaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [UsageLogRepository]의 기록 저장, 미전송 조회, 전송 표시, 보관 기간 정리 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogRepositoryTest : BaseTest() {

    private lateinit var database: UsageLogDatabase
    private lateinit var dao: UsageLogDao
    private lateinit var repository: UsageLogRepository

    private val day = 24L * 60 * 60 * 1000

    /**
     * 각 테스트 전 메모리 DB로 저장소 생성
     *
     * 테스트 간 격리용.
     */
    @Before
    fun createRepository() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, UsageLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.dao()
        repository = UsageLogRepository(dao)
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun screen(time: Long) = ScreenOnRecord(time)

    /**
     * 추가한 기록이 미전송으로 추가 순서대로 조회되는지 검증
     *
     * Given: 기록 3건
     * When: 추가 후 미전송 조회
     * Then: 추가 순서 그대로 반환
     */
    @Test
    fun test_01_addedRecordsAreUnsentInIdOrder() = runTest {
        /** Given **/
        val records = listOf(
            screen(300),
            AppUsageRecord("com.a", "A", 100, 200),
            GapRecord(1, 2, GapCause.COLLECTION_OFF),
        )

        /** When **/
        repository.add(records, now = 1000)

        /** Then **/
        assertEquals(records, repository.getUnsentReplacingCorruptWithGap(10).map { it.record })
    }

    /**
     * 전송 표시한 기록이 미전송 조회에서 빠지는지 검증
     *
     * Given: 기록 3건 추가
     * When: 첫 건 전송 표시
     * Then: 미전송 2건
     */
    @Test
    fun test_02_markSentExcludesFromUnsent() = runTest {
        /** Given **/
        repository.add(listOf(screen(1), screen(2), screen(3)), now = 1000)

        /** When **/
        repository.markSent(listOf(repository.getUnsentReplacingCorruptWithGap(10).first().id))

        /** Then **/
        assertEquals(2, repository.getUnsentReplacingCorruptWithGap(10).size)
    }

    /**
     * 최근 기록이 시각 내림차순이고 개수 제한을 지키는지 검증
     *
     * Given: time 100, 300, 200 순으로 추가
     * When: recentRecords(2) 조회
     * Then: time 300, 200
     */
    @Test
    fun test_03_recentRecordsNewestFirstLimited() = runTest {
        /** Given **/
        repository.add(listOf(screen(100), screen(300), screen(200)), now = 1000)

        /** When **/
        val recent = repository.recentRecords(2).first()

        /** Then **/
        assertEquals(listOf(300L, 200L), recent.map { it.record.time })
    }

    /**
     * 미전송 건수가 전송 표시를 따라 줄어드는지 검증
     *
     * Given: 기록 3건 추가
     * When: 1건 전송 표시
     * Then: 건수 3에서 2
     */
    @Test
    fun test_04_unsentCountFollowsMarkSent() = runTest {
        /** Given **/
        repository.add(listOf(screen(1), screen(2), screen(3)), now = 1000)
        assertEquals(3, repository.unsentCount().first())

        /** When **/
        repository.markSent(listOf(repository.getUnsentReplacingCorruptWithGap(10).first().id))

        /** Then **/
        assertEquals(2, repository.unsentCount().first())
    }

    /**
     * 보관 기간이 지난 기록을 지우고 지운 미전송 기록의 구간을 공백으로 남기는지 검증
     *
     * Given: 31일 전 저장된 미전송 2건(time 1000, 5000)과 전송됨 2건(time 100, 9000), 현재 저장된 미전송 1건
     * When: purgeExpired
     * Then: 남은 전체 기록이 최근 1건과 GapRecord(1000, 5000, UNSENT_DELETED)뿐
     */
    @Test
    fun test_05_purgeDeletesOldAndAddsGapForUnsent() = runTest {
        /** Given **/
        val now = 40 * day
        val old = now - 31 * day
        repository.add(listOf(screen(100), screen(9000)), now = old)
        repository.markSent(repository.getUnsentReplacingCorruptWithGap(10).map { it.id })
        repository.add(listOf(screen(1000), screen(5000)), now = old)
        val recent = screen(now)
        repository.add(listOf(recent), now = now)

        /** When **/
        repository.purgeExpired(now)

        /** Then **/
        val remaining = repository.recentRecords(10).first().map { it.record }
        assertEquals(listOf(recent, GapRecord(1000, 5000, GapCause.UNSENT_DELETED)), remaining)
    }

    /**
     * 지운 기록이 모두 전송됨이면 공백 없이 지우기만 하는지 검증
     *
     * Given: 31일 전 저장된 전송됨 기록 1건
     * When: purgeExpired
     * Then: 기록이 하나도 남지 않음
     */
    @Test
    fun test_06_purgeWithoutOldUnsentAddsNoGap() = runTest {
        /** Given **/
        val now = 40 * day
        repository.add(listOf(screen(1000)), now = now - 31 * day)
        repository.markSent(repository.getUnsentReplacingCorruptWithGap(10).map { it.id })

        /** When **/
        repository.purgeExpired(now)

        /** Then **/
        assertEquals(emptyList<Any>(), repository.recentRecords(10).first())
    }

    /**
     * 복원할 수 없는 행이 있어도 나머지 기록을 돌려주고 미전송 조회가 손상 행을 공백 기록으로 바꾸는지 검증
     *
     * Given: 정상 기록 2건 사이에 json이 깨진 미전송 행 1건(time 2)
     * When: recentRecords와 getUnsentReplacingCorruptWithGap 조회
     * Then: 둘 다 정상 2건만 반환하고, getUnsentReplacingCorruptWithGap 이후 손상 행 대신 저장 시각이 now인 GapRecord(2, 2, UNSENT_DELETED)가 미전송으로 남음
     */
    @Test
    fun test_07_corruptRowIsSkippedAndReplacedWithGapOnGetUnsent() = runTest {
        /** Given **/
        repository.add(listOf(screen(1)), now = 1000)
        dao.insertAll(listOf(UsageLogEntity(json = "{broken", time = 2, createdAt = 1000)))
        repository.add(listOf(screen(3)), now = 1000)

        /** When **/
        val recent = repository.recentRecords(10).first()
        val unsent = repository.getUnsentReplacingCorruptWithGap(10, now = 5000)

        /** Then **/
        assertEquals(listOf(3L, 1L), recent.map { it.record.time })
        assertEquals(listOf(1L, 3L), unsent.map { it.record.time })
        assertEquals(
            listOf(screen(1), screen(3), GapRecord(2, 2, GapCause.UNSENT_DELETED)),
            repository.getUnsentReplacingCorruptWithGap(10).map { it.record },
        )
        assertEquals(5000L, dao.getUnsent(10).last().createdAt)
    }

    /**
     * 한 문장의 id 상한보다 많은 id도 한 번의 호출로 모두 전송됨 표시되는지 검증
     *
     * Given: 미전송 기록 2000건
     * When: 전체 id로 markSent 한 번 호출
     * Then: 미전송 0건
     */
    @Test
    fun test_08_markSentHandlesMoreIdsThanStatementLimit() = runTest {
        /** Given **/
        repository.add(List(2000) { screen(it.toLong()) }, now = 1000)
        val ids = repository.getUnsentReplacingCorruptWithGap(5000).map { it.id }

        /** When **/
        repository.markSent(ids)

        /** Then **/
        assertEquals(2000, ids.size)
        assertEquals(0, repository.getUnsentReplacingCorruptWithGap(5000).size)
    }

    /**
     * 한 문장의 id 상한보다 많은 손상 행도 한 번의 조회로 모두 지워지는지 검증
     *
     * Given: json이 깨진 미전송 행 2000건(time 0에서 1999)과 정상 1건
     * When: getUnsentReplacingCorruptWithGap 호출
     * Then: 정상 1건만 반환하고, 손상 행은 모두 지워져 정상 기록과 GapRecord(0, 1999, UNSENT_DELETED)만 미전송으로 남음
     */
    @Test
    fun test_09_corruptRowsMoreThanStatementLimitAreAllDeleted() = runTest {
        /** Given **/
        dao.insertAll(List(2000) { UsageLogEntity(json = "{broken", time = it.toLong(), createdAt = 1000) })
        repository.add(listOf(screen(5000)), now = 1000)

        /** When **/
        val unsent = repository.getUnsentReplacingCorruptWithGap(5000)

        /** Then **/
        assertEquals(listOf(screen(5000)), unsent.map { it.record })
        assertEquals(
            listOf(screen(5000), GapRecord(0, 1999, GapCause.UNSENT_DELETED)),
            repository.getUnsentReplacingCorruptWithGap(5000).map { it.record },
        )
    }

    /**
     * 조회한 행이 모두 손상이면 지운 뒤 다시 조회해 빈 목록을 돌려주지 않는지 검증
     *
     * Given: json이 깨진 미전송 행 2건(time 10, 20) 뒤에 정상 기록 1건
     * When: getUnsentReplacingCorruptWithGap(2) 호출
     * Then: 정상 기록과 GapRecord(10, 20, UNSENT_DELETED) 반환
     */
    @Test
    fun test_10_allCorruptPageRequeriesInsteadOfReturningEmpty() = runTest {
        /** Given **/
        dao.insertAll(
            listOf(
                UsageLogEntity(json = "{broken", time = 10, createdAt = 1000),
                UsageLogEntity(json = "{broken", time = 20, createdAt = 1000),
            )
        )
        repository.add(listOf(screen(30)), now = 1000)

        /** When **/
        val unsent = repository.getUnsentReplacingCorruptWithGap(2)

        /** Then **/
        assertEquals(listOf(screen(30), GapRecord(10, 20, GapCause.UNSENT_DELETED)), unsent.map { it.record })
    }

    /**
     * DB 식별자가 같은 DB에서는 그대로이고 다른 DB에서는 달라지는지 검증
     *
     * Given: 메모리 DB 하나와 새로 만든 다른 메모리 DB
     * When: 같은 DB에서 getDatabaseId 두 번, 다른 DB에서 한 번 호출
     * Then: 같은 DB의 두 값은 같고 비어 있지 않으며, 다른 DB의 값과 다름
     */
    @Test
    fun test_11_databaseIdIsStablePerDatabase() = runTest {
        /** Given **/
        val otherDatabase = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), UsageLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        /** When **/
        val first = repository.getDatabaseId()
        val second = repository.getDatabaseId()
        val other = UsageLogRepository(otherDatabase.dao()).getDatabaseId()
        otherDatabase.close()

        /** Then **/
        assertTrue(first.isNotEmpty())
        assertEquals(first, second)
        assertNotEquals(first, other)
    }
}
