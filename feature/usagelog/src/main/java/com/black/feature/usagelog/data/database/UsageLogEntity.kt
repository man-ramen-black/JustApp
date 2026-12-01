package com.black.feature.usagelog.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 기기 사용 기록 한 건의 DB 행
 *
 * [json]은 type을 포함한 기록 JSON 한 줄, [time]은 정렬용 기록 시각,
 * [createdAt]은 저장한 시각이며 보관 기간 계산의 기준.
 */
@Entity(tableName = "usage_log", indices = [Index("sent"), Index("time")])
data class UsageLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val json: String,
    val time: Long,
    val sent: Boolean = false,
    val createdAt: Long,
)

/**
 * 이 DB 파일의 식별자 행(항상 한 행, [id]는 0)
 *
 * DB가 다시 만들어지면(손상된 파일 삭제 등) 새 식별자가 생겨, DataStore에 저장한 식별자와 달라지는 것으로 재생성을 알아챔.
 */
@Entity(tableName = "usage_log_database")
data class UsageLogDatabaseIdentity(
    @PrimaryKey val id: Int = 0,
    val databaseId: String,
)
