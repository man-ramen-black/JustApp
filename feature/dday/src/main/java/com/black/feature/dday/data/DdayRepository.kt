package com.black.feature.dday.data

import android.content.Context
import com.black.feature.dday.data.datastore.DdayDataStore
import com.black.feature.dday.model.DdayStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** D-Day 위젯의 스타일과 제외 캘린더 저장·조회 */
class DdayRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = DdayDataStore(context)

    suspend fun getStyle(): DdayStyle = dataStore.getStyle()

    suspend fun saveStyle(style: DdayStyle): Result<Unit> = dataStore.updateStyle(style)

    suspend fun getExcludedCalendarIds(): Set<Long> = dataStore.getExcludedCalendarIds()

    /** [calendarId]를 제외 목록에 넣거나 뺌 */
    suspend fun setCalendarExcluded(calendarId: Long, excluded: Boolean): Result<Unit> {
        return dataStore.updateCalendarExcluded(calendarId, excluded)
    }

    /** 제외 목록에서 [existingIds]에 없는(기기에서 사라진) 캘린더 id를 지움 */
    suspend fun retainExcludedCalendarIds(existingIds: Set<Long>): Result<Unit> {
        return dataStore.retainExcludedCalendarIds(existingIds)
    }
}
