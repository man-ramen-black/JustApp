package com.black.feature.sleeproutine.data

import android.content.Context
import com.black.feature.sleeproutine.data.datastore.SleepRoutineDataStore
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.model.SleepRoutineSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** 수면 루틴 설정과 진행 중 세션 조회·저장 */
class SleepRoutineRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = SleepRoutineDataStore(context)

    /** 진행 중 세션 종료 시각(epoch ms), 진행 중이 아니면 null */
    val sessionEndTime: Flow<Long?> = dataStore.sessionEndTimeFlow()

    suspend fun getSettings(): SleepRoutineSettings = dataStore.getSettings()

    suspend fun saveSettings(settings: SleepRoutineSettings): Result<Unit> = dataStore.updateSettings(settings)

    /** 진행 중 세션, 진행 중이 아니면 null */
    suspend fun getSession(): SleepRoutineSession? = dataStore.getSession()

    suspend fun startSession(session: SleepRoutineSession): Result<Unit> = dataStore.updateSession(session)

    suspend fun clearSession(): Result<Unit> = dataStore.removeSession()
}
