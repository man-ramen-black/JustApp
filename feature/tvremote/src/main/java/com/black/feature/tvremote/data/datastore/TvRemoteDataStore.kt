package com.black.feature.tvremote.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.black.core.data.BaseDataStore
import com.black.core.data.PreferenceUpdate
import com.black.core.data.blackDataStore
import com.black.feature.tvremote.model.PairedDevice
import com.black.feature.tvremote.model.TvRemoteSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** TV 리모컨 설정 저장소 */
class TvRemoteDataStore(context: Context) : BaseDataStore(context) {

    companion object {
        private val Context.tvRemoteDataStore: DataStore<Preferences> by blackDataStore(name = "tvRemote")

        private val KEY_TARGET_ADDRESS = stringPreferencesKey("targetAddress")
        private val KEY_TARGET_NAME = stringPreferencesKey("targetName")
    }

    override fun getDataStore(context: Context): DataStore<Preferences> = context.tvRemoteDataStore

    fun settingsFlow(): Flow<TvRemoteSettings> = combine(
        flow(KEY_TARGET_ADDRESS),
        flow(KEY_TARGET_NAME),
    ) { address, name -> TvRemoteSettings(address, name) }

    /** 주소와 이름이 어긋나지 않도록 함께 저장 */
    suspend fun updateTarget(device: PairedDevice): Result<Unit> = updateAll(
        PreferenceUpdate(KEY_TARGET_ADDRESS, device.address),
        PreferenceUpdate(KEY_TARGET_NAME, device.name),
    )
}
