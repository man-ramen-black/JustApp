package com.black.feature.chiikawaplayer.data

import android.content.Context
import com.black.feature.chiikawaplayer.data.datastore.ChiikawaPlayerDataStore
import com.black.feature.chiikawaplayer.model.ChiikawaPlayerSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 치이카와 자동재생 설정 조회·저장 */
class ChiikawaPlayerRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = ChiikawaPlayerDataStore(context)

    val settings: Flow<ChiikawaPlayerSettings> = dataStore.settingsFlow()

    suspend fun saveEnabled(enabled: Boolean): Result<Unit> = dataStore.updateEnabled(enabled)

    suspend fun saveEndingSeconds(seconds: Int): Result<Unit> = dataStore.updateEndingSeconds(seconds)
}
