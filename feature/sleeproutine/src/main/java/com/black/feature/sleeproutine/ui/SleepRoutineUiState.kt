package com.black.feature.sleeproutine.ui

import com.black.feature.sleeproutine.model.SleepRoutineSession
import com.black.feature.sleeproutine.model.SleepRoutineSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** 수면 루틴 화면 상태 */
data class SleepRoutineUiState(
    /** 저장된 설정 불러오기 완료 여부, 불러오기 전에는 기본값이 저장 설정을 덮어쓰지 않도록 입력·저장·시작 비활성 */
    val settingsLoaded: Boolean = false,
    val youtubeUrlInput: String = "",
    /** 분 단위 */
    val durationInput: String = SleepRoutineSettings.DEFAULT_DURATION_MINUTES.toString(),
    val volumeEnabled: Boolean = true,
    val volumeLevel: Int = SleepRoutineSettings.DEFAULT_VOLUME_LEVEL,
    val maxVolumeLevel: Int = 15,
    val youtubeUrlError: Boolean = false,
    val durationError: Boolean = false,
    /** 서비스 실행 여부, 서비스 없이 세션만 남은 경우까지 포함한 진행 여부는 [inProgress] */
    val running: Boolean = false,
    /** 진행 중 세션, 진행 중이 아니면 null */
    val session: SleepRoutineSession? = null,
    val doNotDisturbAccessGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val accessibilityServiceEnabled: Boolean = false,
) {
    /**
     * 수면 루틴 진행 중 여부
     *
     * 앱 업데이트·강제 중지로 서비스가 멈추면 [running]은 false여도 세션과 켜진 방해 금지가 남을 수 있음.
     * 그 경우도 종료로 마무리하도록 세션이 남아 있으면 진행 중으로 판단
     */
    val inProgress: Boolean
        get() = running || session != null
}

/**
 * 진행 상태 카드의 남은 시간과 경과
 *
 * @property remainingMinutes 남은 분, 1분 미만이 남아도 0분으로 보이지 않도록 올림
 * @property elapsedMinutes 세션 길이에서 남은 분을 뺀 경과 분, 기기 시각이 시작 시각보다 앞서 음수가 되면 0
 * @property durationMinutes 세션 길이(분), 세션의 시작·종료 시각에서 구해 진행 중에 정지 시간을 바꿔 저장해도 그대로임
 */
data class SleepRoutineProgress(
    val remainingMinutes: Int,
    val elapsedMinutes: Int,
    val durationMinutes: Int,
) {
    /** 경과 막대 채움 비율 */
    val fraction: Float
        get() = elapsedMinutes.toFloat() / durationMinutes

    companion object {
        private const val MINUTE_MILLIS = 60_000L

        /** [nowMillis] 기준 진행 상태, 종료 시각이 지났거나 세션 길이가 1분 미만이면 null */
        fun of(startTimeMillis: Long, endTimeMillis: Long, nowMillis: Long): SleepRoutineProgress? {
            val durationMinutes = ((endTimeMillis - startTimeMillis) / MINUTE_MILLIS).toInt()
            val remainingMillis = endTimeMillis - nowMillis
            if (durationMinutes <= 0 || remainingMillis <= 0L) {
                return null
            }
            val remainingMinutes = ((remainingMillis + MINUTE_MILLIS - 1) / MINUTE_MILLIS).toInt()
            return SleepRoutineProgress(
                remainingMinutes = remainingMinutes,
                elapsedMinutes = (durationMinutes - remainingMinutes).coerceAtLeast(0),
                durationMinutes = durationMinutes,
            )
        }

        /**
         * 지금 시각(epoch ms)을 내고 남은 분 표시가 바뀔 때마다 다시 내는 Flow
         *
         * 수면 루틴 화면과 메인 화면 상태가 같은 때에 갱신되도록 함께 씀.
         * [endTimeMillis] 이후 시각을 낸 뒤 끝남
         *
         * @param clock 현재 시각, 테스트가 가상 시간을 넣는 데 사용
         */
        fun minuteTicks(endTimeMillis: Long, clock: () -> Long = System::currentTimeMillis): Flow<Long> = flow {
            while (true) {
                val nowMillis = clock()
                emit(nowMillis)
                if (nowMillis >= endTimeMillis) {
                    break
                }
                delay(millisUntilNextChange(endTimeMillis, nowMillis))
            }
        }

        /**
         * [nowMillis]부터 남은 분 표시가 바뀔 때까지의 시간(ms)
         *
         * 남은 분을 올림하므로 남은 시간이 분 단위로 나누어떨어지는 때 표시가 바뀜
         */
        internal fun millisUntilNextChange(endTimeMillis: Long, nowMillis: Long): Long {
            val remainder = (endTimeMillis - nowMillis) % MINUTE_MILLIS
            return if (remainder > 0L) remainder else MINUTE_MILLIS
        }
    }
}
