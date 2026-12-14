package com.black.core.data.featureusage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 기능 사용 기록 한 건의 DB 행
 *
 * @property time 기록 시각(epoch 밀리초)
 * @property kind [FeatureUsageKind] 이름
 * @property name 화면 이름이나 동작 이름
 * @property target 동작 대상(도구, 권한 등), 없으면 null
 * @property detail 대상 밖 덧붙임(켬, 끔, 연 위치 등), 없으면 null
 */
@Entity(tableName = "feature_usage", indices = [Index("time")])
data class FeatureUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val kind: String,
    val name: String,
    val target: String?,
    val detail: String?,
)

/**
 * 같은 이름, 대상끼리 묶은 횟수
 *
 * @property lastTime 묶음 안 가장 최근 기록 시각
 */
data class FeatureUsageCount(
    val name: String,
    val target: String?,
    val count: Int,
    val lastTime: Long,
)

@Dao
interface FeatureUsageDao {
    @Insert
    suspend fun insert(entity: FeatureUsageEntity)

    /** [since] 이후 [kind] 기록을 이름, 대상별로 센 결과(횟수 내림차순, 같으면 최근 기록 순) */
    @Query(
        "SELECT name, target, COUNT(*) AS count, MAX(time) AS lastTime FROM feature_usage " +
            "WHERE kind = :kind AND time >= :since GROUP BY name, target ORDER BY count DESC, lastTime DESC",
    )
    suspend fun counts(kind: String, since: Long): List<FeatureUsageCount>

    @Query("SELECT * FROM feature_usage ORDER BY time ASC, id ASC")
    suspend fun getAll(): List<FeatureUsageEntity>
}

@Database(entities = [FeatureUsageEntity::class], version = 1, exportSchema = false)
abstract class FeatureUsageDatabase : RoomDatabase() {
    abstract fun dao(): FeatureUsageDao

    companion object {
        const val DATABASE_NAME = "FeatureUsage.db"

        @Volatile private var instance: FeatureUsageDatabase? = null

        fun getInstance(context: Context): FeatureUsageDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, FeatureUsageDatabase::class.java, DATABASE_NAME)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
