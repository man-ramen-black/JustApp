package com.black.feature.sleeproutine.data.datastore

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.black.core.data.BaseDataStore
import com.black.core.data.PreferenceUpdate
import com.black.core.data.blackDataStore
import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.model.SleepRoutineSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

/** 수면 루틴 설정과 진행 중 세션 저장소 */
class SleepRoutineDataStore @Inject constructor(
    @ApplicationContext context: Context,
) : BaseDataStore(context) {

    companion object {
        private val Context.sleepRoutineDataStore: DataStore<Preferences> by blackDataStore(name = "sleepRoutine")

        private val KEY_YOUTUBE_URL = stringPreferencesKey("youtubeUrl")
        private val KEY_DURATION_MINUTES = intPreferencesKey("durationMinutes")
        private val KEY_VOLUME_ENABLED = booleanPreferencesKey("volumeEnabled")
        private val KEY_VOLUME_LEVEL = intPreferencesKey("volumeLevel")

        /** 진행 중 세션 시작 시각(epoch ms), 이 키를 저장하기 전 버전이 시작한 세션은 키 없음 */
        private val KEY_SESSION_START_TIME = longPreferencesKey("sessionStartTime")

        /** 진행 중 세션 종료 시각(epoch ms), 없으면 키 없음 */
        private val KEY_SESSION_END_TIME = longPreferencesKey("sessionEndTime")

        /** 진행 중 세션의 마무리 때 방해 금지 끄기 여부, 이 키를 저장하기 전 버전이 시작한 세션은 키 없음 */
        private val KEY_SESSION_DISABLE_DO_NOT_DISTURB = booleanPreferencesKey("sessionDisableDoNotDisturb")

        private const val MINUTE_MILLIS = 60_000L
    }

    override fun getDataStore(context: Context): DataStore<Preferences> = context.sleepRoutineDataStore

    /** 저장된 설정, 없는 항목은 [SleepRoutineSettings]의 기본값(YouTube 주소는 개인 데이터라 값을 로그에 남기지 않음) */
    suspend fun getSettings(): SleepRoutineSettings {
        val defaults = SleepRoutineSettings()
        return SleepRoutineSettings(
            youtubeUrl = get(KEY_YOUTUBE_URL, defaults.youtubeUrl, logValue = false),
            durationMinutes = get(KEY_DURATION_MINUTES, defaults.durationMinutes),
            volumeEnabled = get(KEY_VOLUME_ENABLED, defaults.volumeEnabled),
            volumeLevel = get(KEY_VOLUME_LEVEL, defaults.volumeLevel),
        )
    }

    /**
     * 설정 항목을 한 번에 저장
     *
     * 일부만 저장된 채 끊기지 않음.
     * YouTube 주소가 함께 저장되므로 값을 로그에 남기지 않음.
     */
    suspend fun updateSettings(settings: SleepRoutineSettings): Result<Unit> = updateAll(
        PreferenceUpdate(KEY_YOUTUBE_URL, settings.youtubeUrl),
        PreferenceUpdate(KEY_DURATION_MINUTES, settings.durationMinutes),
        PreferenceUpdate(KEY_VOLUME_ENABLED, settings.volumeEnabled),
        PreferenceUpdate(KEY_VOLUME_LEVEL, settings.volumeLevel),
        logValue = false,
    )

    /** 진행 중 세션, 없으면 null */
    suspend fun getSession(): SleepRoutineSession? {
        val endTimeMillis = getOrNull(KEY_SESSION_END_TIME) ?: return null
        return createSession(
            startTimeMillis = getOrNull(KEY_SESSION_START_TIME),
            endTimeMillis = endTimeMillis,
            disableDoNotDisturb = getOrNull(KEY_SESSION_DISABLE_DO_NOT_DISTURB),
            durationMinutes = get(KEY_DURATION_MINUTES, SleepRoutineSettings.DEFAULT_DURATION_MINUTES),
        )
    }

    /** 진행 중 세션 Flow, 없으면 null */
    fun sessionFlow(): Flow<SleepRoutineSession?> = combine(
        flow(KEY_SESSION_START_TIME),
        flow(KEY_SESSION_END_TIME),
        flow(KEY_SESSION_DISABLE_DO_NOT_DISTURB),
        flow(KEY_DURATION_MINUTES, SleepRoutineSettings.DEFAULT_DURATION_MINUTES),
    ) { startTimeMillis, endTimeMillis, disableDoNotDisturb, durationMinutes ->
        endTimeMillis?.let { createSession(startTimeMillis, it, disableDoNotDisturb, durationMinutes) }
    }.distinctUntilChanged()

    /**
     * 저장된 세션 항목으로 만든 세션
     *
     * 시작 시각·방해 금지 끄기 여부를 저장하기 전 버전이 시작한 세션은 그 키가 없음.
     * 시작 시각은 종료 시각에서 저장된 정지 시간([durationMinutes])을 빼서 구하고, 방해 금지는 그 버전처럼 끔
     */
    private fun createSession(
        startTimeMillis: Long?,
        endTimeMillis: Long,
        disableDoNotDisturb: Boolean?,
        durationMinutes: Int,
    ) = SleepRoutineSession(
        startTimeMillis = startTimeMillis ?: (endTimeMillis - durationMinutes * MINUTE_MILLIS),
        endTimeMillis = endTimeMillis,
        disableDoNotDisturbOnFinish = disableDoNotDisturb ?: true,
    )

    /** 세션 항목을 한 번에 저장 */
    suspend fun updateSession(session: SleepRoutineSession): Result<Unit> = updateAll(
        PreferenceUpdate(KEY_SESSION_START_TIME, session.startTimeMillis),
        PreferenceUpdate(KEY_SESSION_END_TIME, session.endTimeMillis),
        PreferenceUpdate(KEY_SESSION_DISABLE_DO_NOT_DISTURB, session.disableDoNotDisturbOnFinish),
    )

    /**
     * 시작 시각·방해 금지 끄기 여부를 저장하기 전 버전처럼 세션 종료 시각만 저장
     *
     * 업데이트 전 상태를 만드는 테스트에만 사용.
     */
    @VisibleForTesting
    suspend fun updateLegacySessionEndTime(endTimeMillis: Long): Result<Unit> = update(KEY_SESSION_END_TIME, endTimeMillis)

    /** 세션 항목을 한 번에 삭제 */
    suspend fun removeSession(): Result<Unit> = updateAll(
        PreferenceUpdate(KEY_SESSION_START_TIME, null),
        PreferenceUpdate(KEY_SESSION_END_TIME, null),
        PreferenceUpdate(KEY_SESSION_DISABLE_DO_NOT_DISTURB, null),
    )
}
