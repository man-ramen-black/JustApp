package com.black.feature.usagelog.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Database(entities = [UsageLogEntity::class, UsageLogDatabaseIdentity::class], version = 2, exportSchema = false)
abstract class UsageLogDatabase : RoomDatabase() {
    abstract fun dao(): UsageLogDao

    companion object {
        /**
         * DB 파일 이름
         *
         * 기록 원문이라 앱 `res/xml/backup_rules.xml`·`data_extraction_rules.xml`에서 이 이름과 -wal·-shm·-journal 파일을 백업·기기 이전에서 뺌.
         * 이름을 바꾸면 두 규칙 파일도 함께 고쳐야 하며, 앱의 `AppManifestTest`가 이 상수로 규칙을 확인해 어긋나면 실패함.
         */
        const val DATABASE_NAME = "UsageLog.db"

        @Volatile private var instance: UsageLogDatabase? = null

        fun getInstance(context: Context): UsageLogDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context).also { instance = it }
            }
        }

        /**
         * DB 식별자 표 추가
         *
         * 식별자 행은 넣지 않고 처음 확인할 때 만듦([UsageLogDao.ensureDatabaseId]).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `usage_log_database` (`id` INTEGER NOT NULL, `databaseId` TEXT NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        private fun buildDatabase(context: Context) =
            Room.databaseBuilder(context.applicationContext, UsageLogDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
