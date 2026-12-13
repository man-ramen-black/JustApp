package com.black.feature.usagetimer.data

import android.content.Context
import com.black.core.model.OverlayPosition
import com.black.feature.usagetimer.data.datastore.UsageTimerDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Created by jinhyuk.lee on 2022/05/09
 **/
class UsageTimerRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = UsageTimerDataStore(context)

    suspend fun savePauseDuration(pauseDurationMin: Int): Result<Unit> {
        return dataStore.updatePauseDuration(pauseDurationMin)
    }

    suspend fun pause(pauseDurationMin: Int): Result<Unit> {
        // Int 곱셈은 약 35,792분부터 넘쳐 과거 시각이 저장되므로 Long으로 계산
        return dataStore.updatePauseEndTime(System.currentTimeMillis() + pauseDurationMin * 60_000L)
    }

    suspend fun cancelPause(): Result<Unit> {
        return dataStore.updatePauseEndTime(0)
    }

    suspend fun getPauseDuration() : Int {
        return dataStore.getPauseDuration()
    }

    /**
     * 일시정지 종료 시각(epoch ms), 해제 상태면 0
     *
     * 지난 시각일 수 있으므로 일시정지 중인지는 [isPaused]로 판정하고, 판정과 종료 시각이 함께 필요하면 [getActivePauseEndTime] 사용.
     */
    suspend fun getPauseEndTime(): Long {
        return dataStore.getPauseEndTime()
    }

    /**
     * 일시정지 종료 시각까지 남은 시간(ms), 일시정지 중이 아니면 0
     *
     * 해제 상태(종료 시각 0)와 종료 시각이 지난 경우 모두 0이고, 종료 시각과 같은 시각도 끝난 것으로 보아 0.
     */
    suspend fun getPauseRemainTimeMillis(): Long {
        return (dataStore.getPauseEndTime() - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    /** 일시정지 중 여부([getPauseRemainTimeMillis]가 0보다 크면 true) */
    suspend fun isPaused(): Boolean {
        return getPauseRemainTimeMillis() > 0L
    }

    /**
     * 일시정지 중이면 종료 시각(epoch ms), 아니면 null
     *
     * 판정 기준은 [isPaused]와 같음. 판정과 종료 시각 표시에 같은 값을 쓰도록 종료 시각을 한 번만 읽음
     * ([isPaused]와 [getPauseEndTime]을 따로 부르면 그 사이 해제돼 종료 시각 0을 받을 수 있음).
     */
    suspend fun getActivePauseEndTime(): Long? {
        return dataStore.getPauseEndTime().takeIf { it > System.currentTimeMillis() }
    }

    suspend fun saveSelectedApps(packageNames: List<String>): Result<Unit> {
        return dataStore.updateSelectedApps(packageNames)
    }

    suspend fun getSelectedApps() : List<String> {
        return dataStore.getSelectedApps()
    }

    /**
     * 사용 타이머 표시 위치 Flow
     *
     * 저장값이 없으면 기본 위치.
     */
    fun getPositionFlow(): Flow<OverlayPosition> {
        return dataStore.getPositionFlow()
    }

    suspend fun savePosition(position: OverlayPosition): Result<Unit> {
        return dataStore.updatePosition(position)
    }
}
