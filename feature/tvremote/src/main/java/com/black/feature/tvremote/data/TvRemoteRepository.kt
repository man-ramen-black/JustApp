package com.black.feature.tvremote.data

import android.content.Context
import com.black.feature.tvremote.data.datastore.TvRemoteDataStore
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * TV 리모컨 설정 조회·저장
 *
 * Hilt 주입이 없는 서비스는 직접 생성해 사용.
 */
class TvRemoteRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = TvRemoteDataStore(context)

    val settings: Flow<TvRemoteSettings> = dataStore.settingsFlow()

    suspend fun saveTarget(device: PairedDevice): Result<Unit> = dataStore.updateTarget(device)
}
