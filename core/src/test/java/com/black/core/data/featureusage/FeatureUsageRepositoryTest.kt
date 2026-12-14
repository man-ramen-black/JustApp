package com.black.core.data.featureusage

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.black.test.BaseTest
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runners.MethodSorters

/** [FeatureUsageRepository]의 기록 저장, 횟수 집계, JSON Lines 내보내기 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class FeatureUsageRepositoryTest : BaseTest() {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var database: FeatureUsageDatabase
    private lateinit var repository: FeatureUsageRepository
    private var now = 0L

    /**
     * 각 테스트 전 메모리 DB와 임시 내보내기 폴더로 저장소 생성
     *
     * 테스트 간 격리용. 저장은 테스트 디스패처에 묶어 [waitCoroutine]으로 끝냄.
     */
    @Before
    fun createRepository() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FeatureUsageDatabase::class.java)
            .allowMainThreadQueries()
            // record가 띄운 저장이 Room 실행기 스레드가 아니라 테스트 디스패처에서 돌아 waitCoroutine으로 끝나도록 지정
            .setQueryCoroutineContext(testDispatcherRule.testDispatcher)
            .build()
        repository = FeatureUsageRepository(
            dao = database.dao(),
            scope = TestScope(testDispatcherRule.testDispatcher),
            exportDirectory = { temporaryFolder.root },
            ioDispatcher = testDispatcherRule.testDispatcher,
            clock = { now },
        )
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun recordAt(time: Long, kind: FeatureUsageKind, name: String, target: String? = null, detail: String? = null) {
        now = time
        repository.record(kind, name, target, detail)
        waitCoroutine()
    }

    /**
     * 기간 안 같은 종류 기록을 이름, 대상별로 세어 많은 순으로 돌려주는지 검증
     *
     * Given: 기간 전 화면 1건, 기간 안 화면 A 2건, B 1건, 동작 1건
     * When: 기간 시작 시각부터 화면 횟수 조회
     * Then: A 2회(마지막 300), B 1회만 있고 기간 전 기록과 동작은 빠짐
     */
    @Test
    fun test_01_countsGroupsByNameWithinPeriod() = runTest {
        /** Given **/
        recordAt(50, FeatureUsageKind.SCREEN, "A")
        recordAt(100, FeatureUsageKind.SCREEN, "A")
        recordAt(200, FeatureUsageKind.SCREEN, "B")
        recordAt(300, FeatureUsageKind.SCREEN, "A")
        recordAt(400, FeatureUsageKind.ACTION, "open_tool", target = "TODO")

        /** When **/
        val counts = repository.counts(FeatureUsageKind.SCREEN, since = 100)

        /** Then **/
        assertEquals(
            listOf(
                FeatureUsageCount(name = "A", target = null, count = 2, lastTime = 300),
                FeatureUsageCount(name = "B", target = null, count = 1, lastTime = 200),
            ),
            counts,
        )
    }

    /**
     * 내보내기가 전체 기록을 시각 순 JSON 한 줄씩 쓰고 다시 내보내면 덮어쓰는지 검증
     *
     * Given: 동작 1건, 화면 1건 기록 후 한 번 내보냄
     * When: 화면 1건을 더 기록하고 다시 내보냄
     * Then: 파일이 세 줄이고 null 필드도 null로 기록, 임시 파일은 남지 않음
     */
    @Test
    fun test_02_exportWritesJsonLinesInTimeOrder() = runTest {
        /** Given **/
        recordAt(100, FeatureUsageKind.ACTION, "toggle_tool", target = "USAGE_LOG", detail = "on")
        recordAt(200, FeatureUsageKind.SCREEN, "Todo")
        repository.exportJsonLines()

        /** When **/
        recordAt(300, FeatureUsageKind.SCREEN, "Dday")
        val file = repository.exportJsonLines()

        /** Then **/
        assertEquals(
            listOf(
                """{"time":100,"kind":"ACTION","name":"toggle_tool","target":"USAGE_LOG","detail":"on"}""",
                """{"time":200,"kind":"SCREEN","name":"Todo","target":null,"detail":null}""",
                """{"time":300,"kind":"SCREEN","name":"Dday","target":null,"detail":null}""",
            ),
            file.readLines(),
        )
        assertEquals(listOf(FeatureUsageRepository.EXPORT_FILE_NAME), temporaryFolder.root.list()!!.toList())
    }
}
