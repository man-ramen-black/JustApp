package com.black.feature.chiikawaplayer.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import com.black.core.data.BaseDataStore
import com.black.core.data.blackDataStore
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/** 치이카와 자동재생 설정 저장소 */
class ChiikawaPlayerDataStore @Inject constructor(
    @ApplicationContext context: Context,
) : BaseDataStore(context) {

    companion object {
        private val Context.chiikawaPlayerDataStore: DataStore<Preferences> by blackDataStore(name = "chiikawaPlayer")

        private val KEY_ENABLED = booleanPreferencesKey("enabled")
        private val KEY_ENDING_SECONDS = intPreferencesKey("endingSeconds")
    }

    override fun getDataStore(context: Context): DataStore<Preferences> = context.chiikawaPlayerDataStore

    /** 저장된 설정 Flow, 없는 항목은 [ChiikawaPlayerSettings]의 기본값 */
    fun settingsFlow(): Flow<ChiikawaPlayerSettings> {
        val defaults = ChiikawaPlayerSettings()
        return combine(
            flow(KEY_ENABLED, defaults.enabled),
            flow(KEY_ENDING_SECONDS, defaults.endingSeconds),
        ) { enabled, endingSeconds -> ChiikawaPlayerSettings(enabled, endingSeconds) }
    }

    suspend fun updateEnabled(enabled: Boolean): Result<Unit> = update(KEY_ENABLED, enabled)

    suspend fun updateEndingSeconds(seconds: Int): Result<Unit> = update(KEY_ENDING_SECONDS, seconds)
}
