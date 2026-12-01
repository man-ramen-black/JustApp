package com.black.feature.usagelog.data.usecase

import android.content.Context
import com.black.core.system.SystemUsageEventSource
import com.black.core.system.UsageEventSource
import com.black.core.util.InstalledAppResolver
import com.black.core.util.Log
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.AppUsageRecord
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.GapTarget
import com.black.feature.usagelog.model.UsageLogRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 시스템 사용 기록을 읽어 앱 사용 구간과 화면 기록을 저장
 *
 * 최근 [SETTLE_DELAY_MILLIS]는 시스템이 이벤트를 확정하기 전이라 읽지 않고 다음 수집으로 미룸.
 * 벽시계가 [CLOCK_REVERSAL_TOLERANCE_MILLIS]보다 크게 되돌아가면 커서를 되돌린 시각으로 옮겨 수집을 이어 감([SmsCollector]도 시계가 되돌아가도 수집을 멈추지 않음).
 */
class UsageStatsCollector(
    private val source: UsageEventSource,
    private val settings: UsageLogSettingsRepository,
    private val repository: UsageLogRepository,
    private val appNameOf: (String) -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        settings: UsageLogSettingsRepository,
        repository: UsageLogRepository,
        installedAppResolver: InstalledAppResolver,
    ) : this(SystemUsageEventSource(context), settings, repository, installedAppResolver::cachedLabel)

    /**
     * 커서 이후 확정된 이벤트를 기록으로 저장하고 커서를 옮김
     *
     * 권한이 없어 조회하지 못하면 커서와 열린 구간을 그대로 둠.
     * 기록 추가와 진행 상태(열린 구간·커서) 저장은 취소돼도 끝까지 실행해, 취소로 기록만 남고 커서가 그대로인 일은 없음.
     * 두 저장은 저장소가 달라 원자적이지 않으므로 진행 상태 저장이 실패하면 다음 수집에서 같은 기록이 중복될 수 있음.
     * 시스템 사용 기록 조회와 앱 라벨 조회가 블로킹 호출이라 호출 스레드와 무관하게 IO 디스패처에서 실행함.
     * [UsageLogCollectionLock]을 잡으므로 그 잠금 안에서 부르면 교착됨.
     */
    suspend fun collect() {
        // 잠금을 IO 디스패처 안에서 잡아, 수집이 끝나면 호출자 디스패처로 돌아가기를 기다리지 않고 바로 풂
        withContext(Dispatchers.IO) { UsageLogCollectionLock.withLock { collectLocked() } }
    }

    private suspend fun collectLocked() {
        if (!settings.isCollectionEnabled()) {
            return
        }
        val end = clock() - SETTLE_DELAY_MILLIS
        val cursor = settings.getUsageCursor()
        if (cursor - end > CLOCK_REVERSAL_TOLERANCE_MILLIS) {
            rewindAfterClockReversal(cursor, end)
            return
        }
        if (end <= cursor) {
            return
        }

        val events = source.query(cursor, end) ?: return
        val records = ArrayList<UsageLogRecord>()
        var openSession = settings.getOpenSession()

        // 이벤트 보관 기간이 지나 앞부분이 사라졌는지 확인
        // 이벤트가 하나도 없으면 폰이 꺼져 있었거나 쓰지 않은 것과 구분할 수 없어 만료로 보지 않음
        val firstEventTime = events.firstOrNull()?.time
        if (firstEventTime != null && end - cursor > EXPIRY_CHECK_AGE_MILLIS && firstEventTime > cursor + EXPIRY_GAP_MIN_MILLIS) {
            records.add(GapRecord(cursor, firstEventTime, GapCause.USAGE_EVENTS_EXPIRED, listOf(GapTarget.APP_USAGE)))
            openSession = null
        }

        // 이벤트를 기록으로 변환
        val result = UsageSessionBuilder.build(events, openSession, appNameOf)
        records.addAll(result.records)

        // 기록을 먼저 저장하고 그 뒤에 열린 구간과 커서를 한 번에 저장, 취소돼도 둘 다 끝까지 실행
        val progressSaved = withContext(NonCancellable) {
            repository.add(records)
            settings.setUsageProgress(result.openSession, end)
        }
        progressSaved.onFailure {
            Log.w("[UsageStatsCollector] 열린 구간과 커서 저장 실패, 이전 진행 상태 유지: ${it.javaClass.simpleName}")
            return
        }
        Log.i("[UsageStatsCollector] 이벤트 ${events.size}건에서 기록 ${records.size}건 저장")
    }

    /**
     * 벽시계가 되돌아가 [end]가 [cursor]보다 앞설 때 커서를 [end]로 옮김
     *
     * 그대로 두면 시계가 커서를 따라잡을 때까지 수집이 멈추고, 그 사이 이벤트는 커서 앞이라 끝내 읽지 못함.
     * 열린 구간은 되돌아간 시각 기준의 다음 이벤트로 닫으면 길이가 틀어지므로, 마지막으로 확인한 [cursor]에서 닫아 기록하고 버림.
     * 시스템이 시각 변경 때 저장된 이벤트 시각을 함께 옮기는지는 확인하지 못해, 옮기지 않는 기기에서는 되돌아간 구간의 이전 이벤트가 다시 읽혀 같은 기록이 한 번 더 저장될 수 있음.
     */
    private suspend fun rewindAfterClockReversal(cursor: Long, end: Long) {
        val openSession = settings.getOpenSession()
        val records = listOfNotNull(
            openSession
                ?.takeIf { cursor - it.start >= UsageSessionBuilder.MIN_SESSION_MILLIS }
                ?.let { AppUsageRecord(it.packageName, appNameOf(it.packageName), it.start, cursor) },
        )
        // 기록을 먼저 저장하고 그 뒤에 진행 상태 저장, 취소돼도 둘 다 끝까지 실행
        val progressSaved = withContext(NonCancellable) {
            repository.add(records)
            settings.setUsageProgress(null, end)
        }
        progressSaved.onFailure {
            Log.w("[UsageStatsCollector] 시계 역행 뒤 커서 저장 실패, 이전 진행 상태 유지: ${it.javaClass.simpleName}")
            return
        }
        Log.i("[UsageStatsCollector] 시계 역행으로 커서를 되돌림, 열린 구간 기록 ${records.size}건 저장")
    }

    companion object {
        const val SETTLE_DELAY_MILLIS = 10 * 60 * 1000L

        /**
         * 이벤트 만료를 의심하기 시작하는 커서 나이
         *
         * 주기 수집이 1시간마다 돌아 커서는 보통 1시간 남짓만 묵음.
         * 시스템의 이벤트 보관 기간은 공개 문서에 정확한 값이 없고 기기마다 다를 수 있어 확인하지 못했지만 며칠 단위로 보고,
         * 그보다 짧게 묵은 커서는 만료를 의심하지 않아 쓰지 않은 시간이 만료로 잘못 기록되는 일을 줄임.
         */
        const val EXPIRY_CHECK_AGE_MILLIS = 3L * 24 * 60 * 60 * 1000

        /**
         * 만료로 보는 커서와 첫 이벤트 사이 최소 간격
         *
         * 이보다 짧은 빈 시간은 쓰지 않은 시간과 구분할 수 없어 만료로 보지 않음.
         * 커서가 오래 묵은 채 폰이 이보다 길게 꺼져 있었다가 켜진 경우도 만료로 기록되는 한계가 있음.
         */
        const val EXPIRY_GAP_MIN_MILLIS = 60 * 60 * 1000L

        /**
         * 시계 역행으로 보고 커서를 되돌리는 최소 역행 폭
         *
         * 시각 동기화 같은 작은 조정은 미룸 시간([SETTLE_DELAY_MILLIS]) 안에 시계가 커서를 따라잡아 기다리는 편이 중복 기록 위험이 없음.
         */
        const val CLOCK_REVERSAL_TOLERANCE_MILLIS = SETTLE_DELAY_MILLIS
    }
}
