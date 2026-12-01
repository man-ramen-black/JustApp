package com.black.feature.usagelog.data.usecase

import android.content.Context
import com.black.core.system.SmsSource
import com.black.core.system.SystemSmsSource
import com.black.core.util.Log
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.GapTarget
import com.black.feature.usagelog.model.SmsProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 폰 문자 저장소의 받은·보낸 문자를 기록으로 저장
 *
 * 문자 행은 늦게 확정되므로(보내는 중에서 보냄, MMS 내려받기) 커서 앞 [LOOKBACK_MILLIS]를 다시 읽고 이미 기록한 문자 키로 거름.
 * 시계가 되돌아가도 커서는 줄이지 않고 이전 문자 키를 유지함.
 * 최근 [SETTLE_DELAY_MILLIS]는 MMS 파트가 아직 저장되지 않았을 수 있어 다음 수집으로 미룸.
 * MMS 파트·주소를 다 읽지 못한 문자는 기록하지도 문자 키에 넣지도 않아 다음 수집이 다시 읽고,
 * 다음 수집의 다시 읽기 범위를 벗어나는 마지막 기회에는 읽은 만큼을 덜 읽음 표시(`incomplete`)와 함께 기록함.
 * 수집 켜기·끄기와 겹치지 않도록 앱 사용 수집과 같은 잠금을 쓰며, 잠금이 재진입되지 않으므로 앱 사용 수집 안에서 부르지 않음.
 * 진행 상태 저장이 실패하면 이미 저장한 기록이 다음 수집에서 한 번 더 저장될 수 있으며, PC는 `messageKey` 유일 색인으로 한 번만 쌓음.
 * 문자 본문·번호·이름은 로그에 남기지 않음.
 */
class SmsCollector(
    private val source: SmsSource,
    private val settings: UsageLogSettingsRepository,
    private val repository: UsageLogRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        settings: UsageLogSettingsRepository,
        repository: UsageLogRepository,
    ) : this(SystemSmsSource(context), settings, repository)

    /**
     * 진행 상태 이후의 문자를 기록으로 저장하고 진행 상태를 옮김
     *
     * 문자를 처음 읽으면 지금부터 모으도록 진행 상태만 저장함.
     * 진행 상태가 손상돼 읽지 못하면 처음 읽는 것으로 넘기지 않고 잃은 구간을 공백 기록으로 남긴 뒤 지금부터 모음([recordLostProgress]).
     * 권한이 없어 조회하지 못하면 진행 상태를 그대로 둠.
     * 기록 추가와 진행 상태 저장은 취소돼도 끝까지 실행하며, 진행 상태 저장이 실패하면 다음 수집이 같은 구간을 다시 읽음.
     * 문자 저장소 조회가 블로킹 호출이라 IO 디스패처에서 실행함.
     */
    suspend fun collect() = UsageLogCollectionLock.withLock { held -> collectWithinLock(held) }

    /**
     * 수집 잠금을 이미 잡은 호출자가 쓰는 [collect]
     *
     * 잠금이 재진입되지 않으므로 [UsageLogCollectionLock.withLock] 안에서는 [collect] 대신 그 잠금이 넘긴 [held]로 이 함수를 부름.
     */
    suspend fun collectWithinLock(held: UsageLogCollectionLock.Held) = withContext(Dispatchers.IO) { collectLocked() }

    private suspend fun collectLocked() {
        if (!settings.isCollectionEnabled()) {
            return
        }
        val now = clock()
        val progress = settings.getSmsProgress()
        if (progress == null && settings.hasSmsProgress()) {
            recordLostProgress(now)
            return
        }
        // 처음 읽는 설치는 지금부터 모음
        if (progress == null) {
            settings.setSmsProgress(SmsProgress(now, now)).onFailure {
                Log.w("[SmsCollector] 문자 수집 시작 시각 저장 실패: ${it.javaClass.simpleName}")
            }
            return
        }
        val begin = maxOf(progress.floor, progress.cursor - LOOKBACK_MILLIS)
        val end = now - SETTLE_DELAY_MILLIS
        if (end <= begin) {
            return
        }

        val read = source.query(begin, end)
            ?.filter { it.time in begin until end }
            ?: return
        // 다음 수집이 다시 읽는 범위의 시작, 덜 읽은 문자가 그 안에 있으면 이번에는 미룸
        val nextBegin = maxOf(progress.floor, maxOf(end, progress.cursor) - LOOKBACK_MILLIS)
        val messages = read
            .filter { it.complete || it.time < nextBegin }
            .map(SmsRecordRules::toRecord)
        val records = messages.filter { it.messageKey !in progress.seenKeys }.distinctBy { it.messageKey }
        // 시계가 되돌아가 구간 끝이 이전 커서보다 앞서면 이전 키를 버리지 않음
        val seenKeys = messages.mapTo(HashSet()) { it.messageKey }.also {
            if (end < progress.cursor) {
                it.addAll(progress.seenKeys)
            }
        }

        // 기록을 먼저 저장하고 진행 상태 저장, 취소돼도 둘 다 끝까지 실행
        val progressSaved = withContext(NonCancellable) {
            repository.add(records)
            settings.setSmsProgress(SmsProgress(progress.floor, maxOf(end, progress.cursor), seenKeys))
        }
        progressSaved.onFailure {
            Log.w("[SmsCollector] 진행 상태 저장 실패, 다음 수집에서 같은 구간을 다시 읽음: ${it.javaClass.simpleName}")
            return
        }
        Log.i("[SmsCollector] 문자 ${read.size}건 중 새 기록 ${records.size}건 저장, 덜 읽어 미룬 문자 ${read.size - messages.size}건")
    }

    /**
     * 손상된 진행 상태 대신 잃은 구간을 공백 기록으로 남기고 [now]부터 다시 모음
     *
     * 마지막으로 읽은 곳을 알 수 없어, 같은 주기 작업이 문자 수집과 함께 옮기는 앱 사용 커서를 공백 시작으로 씀.
     * 앱 사용 커서가 없거나 [now] 이후면 다시 읽기 범위([LOOKBACK_MILLIS])만큼 앞에서 시작함.
     * 공백 추가와 진행 상태 저장은 취소돼도 끝까지 실행하며, 진행 상태 저장이 실패하면 다음 수집에서 같은 공백이 한 번 더 남을 수 있음.
     */
    private suspend fun recordLostProgress(now: Long) {
        val usageCursor = settings.getUsageCursor()
        val gapStart = if (usageCursor in 1 until now) usageCursor else now - LOOKBACK_MILLIS
        val gap = GapRecord(gapStart, now, GapCause.PROGRESS_LOST, listOf(GapTarget.SMS))
        val progressSaved = withContext(NonCancellable) {
            repository.add(listOf(gap))
            settings.setSmsProgress(SmsProgress(now, now))
        }
        progressSaved.onFailure {
            Log.w("[SmsCollector] 손상된 진행 상태 대체 저장 실패: ${it.javaClass.simpleName}")
            return
        }
        Log.w("[SmsCollector] 문자 진행 상태 손상, 공백 기록을 남기고 지금부터 수집")
    }

    companion object {
        const val LOOKBACK_MILLIS = 24 * 60 * 60 * 1000L
        const val SETTLE_DELAY_MILLIS = 2 * 60 * 1000L
    }
}
