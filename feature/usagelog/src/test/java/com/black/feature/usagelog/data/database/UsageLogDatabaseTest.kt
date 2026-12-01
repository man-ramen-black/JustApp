package com.black.feature.usagelog.data.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [UsageLogDatabase]의 버전 1 파일 마이그레이션 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogDatabaseTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun deleteDatabaseFile() {
        context.deleteDatabase(TEST_DATABASE_NAME)
    }

    @After
    fun cleanUpDatabaseFile() {
        context.deleteDatabase(TEST_DATABASE_NAME)
    }

    /**
     * 버전 1 DB 파일에 기록 한 건을 넣어 만듦
     *
     * 표와 색인은 버전 1에서 Room이 만들던 SQL 그대로이고, Room이 버전을 읽는 `user_version`을 1로 둠.
     */
    private fun createVersion1Database() {
        val path = context.getDatabasePath(TEST_DATABASE_NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `usage_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`json` TEXT NOT NULL, `time` INTEGER NOT NULL, `sent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_usage_log_sent` ON `usage_log` (`sent`)")
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_usage_log_time` ON `usage_log` (`time`)")
            database.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            database.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '85298b08747ba9a7534cd61613a4ffbb')")
            database.execSQL(
                "INSERT INTO usage_log (json, time, sent, createdAt) VALUES ('{\"type\":\"screen_on\",\"t\":100}', 100, 0, 1000)",
            )
            database.version = 1
        }
    }

    /**
     * 버전 1 파일을 열면 기존 기록을 지키며 DB 식별자 표가 생기는지 검증
     *
     * Given: 미전송 기록 1건이 있는 버전 1 DB 파일
     * When: MIGRATION_1_2를 넣은 Room으로 열어 미전송 조회와 getDatabaseId 호출
     * Then: Room의 스키마 확인을 통과하고 기존 기록 1건이 그대로이며 식별자가 비어 있지 않음
     */
    @Test
    fun test_01_migratesVersion1KeepingRecords() = runTest {
        /** Given **/
        createVersion1Database()

        /** When **/
        val database = Room.databaseBuilder(context, UsageLogDatabase::class.java, TEST_DATABASE_NAME)
            .addMigrations(UsageLogDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        val unsent = database.dao().getUnsent(10)
        val databaseId = UsageLogRepository(database.dao()).getDatabaseId()
        database.close()

        /** Then **/
        assertEquals(listOf(100L), unsent.map { it.time })
        assertTrue(databaseId.isNotEmpty())
    }

    private companion object {
        const val TEST_DATABASE_NAME = "usage-log-migration-test.db"
    }
}
