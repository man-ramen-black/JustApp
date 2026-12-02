package com.black.feature.dday.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.black.core.data.BaseDataStore
import com.black.core.data.PreferenceUpdate
import com.black.core.data.blackDataStore
import com.black.feature.dday.model.DdayStyle
import com.black.feature.dday.model.DdayStyleField

/**
 * 같은 모듈의 테스트가 범위 밖 값을 직접 저장할 수 있도록 internal로 선언한 DataStore delegate
 */
internal val Context.ddayDataStore: DataStore<Preferences> by blackDataStore("dday")

/**
 * D-Day 위젯 로컬 데이터 저장소
 *
 * 스타일 값은 [DdayStyleField]마다 키 하나(필드 이름 소문자), 제외 캘린더는 id 문자열 집합 하나로 저장.
 * 캘린더는 켠 것이 아니라 끈 것을 저장해, 새로 추가된 캘린더는 설정 화면에서 켜지 않아도 위젯에 올라감.
 */
class DdayDataStore(context: Context) : BaseDataStore(context) {

    override fun getDataStore(context: Context): DataStore<Preferences> = context.ddayDataStore

    private fun styleKey(field: DdayStyleField) = intPreferencesKey(field.name.lowercase())

    /** 저장된 스타일, 저장값이 없으면 필드 기본값이고 범위 밖 값은 [DdayStyle.with]로 맞춤 */
    suspend fun getStyle(): DdayStyle {
        return DdayStyleField.entries.fold(DdayStyle()) { style, field ->
            style.with(field, get(styleKey(field), field.default))
        }
    }

    /** [DdayStyleField] 값을 모두 한 번에 저장 */
    suspend fun updateStyle(style: DdayStyle): Result<Unit> {
        val updates = DdayStyleField.entries.map { PreferenceUpdate(styleKey(it), style[it]) }
        return updateAll(*updates.toTypedArray())
    }

    suspend fun getExcludedCalendarIds(): Set<Long> = get(KEY_EXCLUDED_CALENDAR_IDS, emptySet()).toIds()

    /** [calendarId]를 제외 목록에 넣거나([excluded] true) 뺌 */
    suspend fun updateCalendarExcluded(calendarId: Long, excluded: Boolean): Result<Unit> {
        return updateWith(KEY_EXCLUDED_CALENDAR_IDS, emptySet()) { stored ->
            if (excluded) {
                stored + calendarId.toString()
            } else {
                stored - calendarId.toString()
            }
        }.map { }
    }

    /** 제외 목록에서 [existingIds]에 없는(기기에서 사라진) 캘린더 id를 지움 */
    suspend fun retainExcludedCalendarIds(existingIds: Set<Long>): Result<Unit> {
        return updateWith(KEY_EXCLUDED_CALENDAR_IDS, emptySet()) { stored ->
            stored.filter { it.toLongOrNull() in existingIds }.toSet()
        }.map { }
    }

    private fun Set<String>.toIds(): Set<Long> = mapNotNull { it.toLongOrNull() }.toSet()

    private companion object {
        val KEY_EXCLUDED_CALENDAR_IDS = stringSetPreferencesKey("excluded_calendar_ids")
    }
}
