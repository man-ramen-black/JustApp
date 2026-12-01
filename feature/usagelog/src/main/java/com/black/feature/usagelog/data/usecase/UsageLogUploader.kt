package com.black.feature.usagelog.data.usecase

import android.content.Context
import android.os.Build
import com.black.core.crypto.AesGcmCipher
import com.black.core.network.NetworkResult
import com.black.core.network.RateLimitRetry
import com.black.core.network.discord.DiscordWebhook
import com.black.core.network.discord.DiscordWebhookService
import com.black.core.network.logSummary
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.GapCause
import com.black.feature.usagelog.model.GapRecord
import com.black.feature.usagelog.model.LastSendResult
import com.black.feature.usagelog.model.SendReason
import com.black.feature.usagelog.model.SentDatabaseState
import com.black.feature.usagelog.model.UploadResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * 미전송 기록을 암호화한 묶음으로 만들어 웹후크로 보내고 전송됨으로 표시
 *
 * 웹후크 주소·암호화 키·기록 내용·응답 본문은 로그에 남기지 않고 건수, 상태 코드, 예외 클래스 이름만 남김.
 */
class UsageLogUploader(
    private val repository: UsageLogRepository,
    private val settings: UsageLogSettingsRepository,
    private val collector: UsageStatsCollector,
    private val smsCollector: SmsCollector,
    private val webhookService: DiscordWebhookService,
    private val deviceInfo: DeviceInfo,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        repository: UsageLogRepository,
        settings: UsageLogSettingsRepository,
        collector: UsageStatsCollector,
        smsCollector: SmsCollector,
    ) : this(
        repository,
        settings,
        collector,
        smsCollector,
        DiscordWebhook.service,
        DeviceInfo(Build.MODEL, context.packageName) { time -> TimeZone.getDefault().getOffset(time) / 60_000 },
    )

    /**
     * 미전송 기록을 모두 보냄
     *
     * 즉시 전송(집 도착·출발, 수동)은 수집이 켜져 있으면 먼저 앱 사용 수집과 문자 수집을 하고 보관 기간 정리를 하며, 무엇이 실패해도 이미 저장된 기록은 보냄.
     * 정기 전송([SendReason.PERIODIC])은 주기 수집 작업(`UsageLogCollectWorker`)이 정리·수집을 마친 뒤 예약하므로 다시 하지 않음.
     * 문자 수집은 24시간을 다시 읽어 MMS 파트·주소·연락처 조회가 무겁기 때문.
     * 한 번에 [MAX_RECORDS_PER_ROUND]건씩 읽어 미전송 기록이 없어질 때까지 반복하고,
     * 묶음마다 전송 성공 직후 전송됨 표시와 순번 저장을 함.
     * 암호화 키는 라운드마다 다시 읽어 화면에서 새로 만든 키를 다음 라운드부터 씀.
     * 일부 묶음을 보낸 뒤 실패해도 [UploadResult.Failed]이며, 이미 보낸 기록은 다시 보내지 않음.
     * 보내기 전에 기록 DB가 다시 만들어졌는지 확인하고([checkDatabaseReset]), 확인하지 못하면 보내지 않고 실패함.
     */
    suspend fun upload(reason: SendReason): UploadResult = mutex.withLock { uploadLocked(reason) }

    private suspend fun uploadLocked(reason: SendReason): UploadResult {
        // 정기 전송은 주기 수집 작업이 이미 정리·수집함
        if (reason != SendReason.PERIODIC) {
            collectThenPurge()
        }

        // 전송 설정 확인
        val webhookUrl = settings.getWebhookUrl().trim()
        if (!DiscordWebhook.isValidUrl(webhookUrl) || readKey() == null) {
            return UploadResult.NotConfigured
        }

        // DB가 다시 만들어졌으면 이전 기록과 id가 겹치지 않게 한 뒤 전송
        val databaseId = checkDatabaseReset() ?: return failed(true)

        // 미전송 기록이 없어질 때까지 한 번에 읽어 묶음으로 전송
        var sentCount = 0
        while (true) {
            val checkedAt = clock()
            val records = repository.getUnsentReplacingCorruptWithGap(MAX_RECORDS_PER_ROUND, checkedAt)
            if (records.isEmpty()) {
                // 다음에 DB가 다시 만들어졌을 때 잃은 구간의 시작, 저장이 실패하면 이전 시각부터 공백이 됨
                settings.setSentDatabase(SentDatabaseState(databaseId, checkedAt)).onFailure {
                    Log.w("[UsageLogUploader] 기록 DB 상태 저장 실패: ${it::class.java.simpleName}")
                }
                break
            }
            val key = readKey() ?: return UploadResult.NotConfigured
            val installId = settings.getInstallId().getOrElse { return failed(true) }
            val batchContext = BatchContext(sentAt = clock(), reason = reason, deviceInfo = deviceInfo, installId = installId)
            val batches = UsageLogBatchEncoder.encode(records, settings.getSendSequence() + 1, batchContext, key)
            for (batch in batches) {
                val result = sendWithRateLimitRetry(webhookUrl, batch)
                if (result !is NetworkResult.Success) {
                    Log.w("[UsageLogUploader] 전송 실패: ${result.logSummary()}")
                    return failed(isRetryable(result))
                }
                if (!saveProgress(batch)) {
                    return failed(true)
                }
                sentCount += batch.recordIds.size
            }
        }

        // 보낸 기록이 있을 때만 결과 저장
        if (sentCount == 0) {
            return UploadResult.NothingToSend
        }
        settings.setLastSendResult(LastSendResult(clock(), true))
        return UploadResult.Sent(sentCount)
    }

    /**
     * 수집이 켜져 있으면 앱 사용·문자를 수집하고 보관 기간 정리
     *
     * 각자 실패를 잡아 클래스 이름만 로그로 남기고, 무엇이 실패해도 저장된 기록 전송은 계속함.
     */
    private suspend fun collectThenPurge() {
        if (settings.isCollectionEnabled()) {
            runSuspendCatching { collector.collect() }.onFailure {
                Log.w("[UsageLogUploader] 수집 실패, 저장된 기록만 전송: ${it::class.java.simpleName}")
            }
            runSuspendCatching { smsCollector.collect() }.onFailure {
                Log.w("[UsageLogUploader] 문자 수집 실패, 저장된 기록만 전송: ${it::class.java.simpleName}")
            }
        }
        runSuspendCatching { repository.purgeExpired(clock()) }.onFailure {
            Log.w("[UsageLogUploader] 보관 기간 정리 실패, 전송 계속: ${it::class.java.simpleName}")
        }
    }

    /**
     * 기록 DB가 다시 만들어졌는지 확인하고, 그랬으면 잃은 구간을 공백으로 남기고 설치 식별자를 새로 만듦
     *
     * 행 id는 DB가 다시 만들어지면(손상된 파일 삭제 등) 1부터 다시 쓰여, 설치 식별자가 그대로면 기록 id(`설치 식별자-행 id`)가 이미 보낸 것과 겹쳐 PC가 새 기록을 중복으로 버림.
     * 그래서 DB 안에 만드는 식별자를 DataStore에도 두고([SentDatabaseState]) 둘이 다르면 다시 만들어진 것으로 봄.
     * DataStore 저장값이 없거나 복원할 수 없으면(처음 전송, 이 확인이 생기기 전 설치) 지금 DB를 기준으로 저장만 함.
     * 공백은 이전 DB의 미전송 기록을 마지막으로 모두 보낸 시각부터 지금까지([GapCause.DATABASE_RESET]).
     * 그보다 이른 시각의 기록(문자 다시 읽기, 긴 앱 사용 구간)도 잃었을 수 있어 시작은 추정.
     * 공백을 넣은 뒤 DataStore 저장이 실패하면 다음 전송에서 같은 시작의 공백이 한 번 더 들어감.
     *
     * @return 지금 DB 식별자이며, 확인이나 저장이 실패하면 null(겹치는 id가 나가지 않도록 보내지 않음)
     */
    private suspend fun checkDatabaseReset(): String? {
        val databaseId = runSuspendCatching { repository.getDatabaseId() }.getOrElse {
            Log.w("[UsageLogUploader] 기록 DB 식별자 확인 실패: ${it::class.java.simpleName}")
            return null
        }
        val saved = settings.getSentDatabase()
        if (saved?.databaseId == databaseId) {
            return databaseId
        }
        val now = clock()
        if (saved == null) {
            return databaseId.takeIf { settings.setSentDatabase(SentDatabaseState(databaseId, now)).isSuccess }
        }
        Log.w("[UsageLogUploader] 기록 DB가 다시 만들어져 공백 기록 추가, 설치 식별자 교체")
        runSuspendCatching { repository.add(listOf(GapRecord(saved.allSentAt, now, GapCause.DATABASE_RESET)), now) }.getOrElse {
            Log.w("[UsageLogUploader] DB 재생성 공백 기록 실패: ${it::class.java.simpleName}")
            return null
        }
        return databaseId.takeIf { settings.replaceDatabase(SentDatabaseState(databaseId, now)).isSuccess }
    }

    /** 저장된 암호화 키이며 없거나 유효하지 않으면 null */
    private suspend fun readKey(): ByteArray? = AesGcmCipher.decodeKey(settings.getEncryptionKey())

    /**
     * 429이면 안내된 시간만큼 기다려 같은 묶음을 최대 [MAX_RATE_LIMIT_RETRIES]번 다시 보냄
     *
     * 안내된 시간이 [MAX_RATE_LIMIT_WAIT]를 넘으면 기다리지 않고 429 결과를 그대로 돌려줌.
     * 작업 실행 시간 제한 안에서 Mutex를 오래 붙잡아 즉시 전송까지 막지 않게 하고 WorkManager 재시도에 맡기기 위함.
     * 안내된 시간은 `Retry-After` 헤더로만 읽고, 헤더가 없으면 [DEFAULT_RATE_LIMIT_WAIT]만큼 기다림.
     */
    private suspend fun sendWithRateLimitRetry(webhookUrl: String, batch: EncodedBatch): NetworkResult<Unit> =
        RateLimitRetry.send(
            maxRetries = MAX_RATE_LIMIT_RETRIES,
            maxWait = MAX_RATE_LIMIT_WAIT,
            defaultWait = DEFAULT_RATE_LIMIT_WAIT,
        ) {
            DiscordWebhook.send(webhookService, webhookUrl, batch.header, batch.fileName, batch.attachment)
        }

    /**
     * 전송된 묶음의 기록을 전송됨으로 표시하고 순번을 저장
     *
     * 표시나 저장이 실패하면 false이며, 전송됨 표시가 먼저라 순번 저장만 실패해도 기록은 다시 보내지 않음.
     */
    private suspend fun saveProgress(batch: EncodedBatch): Boolean {
        runSuspendCatching { repository.markSent(batch.recordIds) }.getOrElse {
            Log.w("[UsageLogUploader] 전송됨 표시 실패: ${it::class.java.simpleName}")
            return false
        }
        return settings.setSendSequence(batch.sequence).isSuccess
    }

    /** 실패 결과를 저장하고 [UploadResult.Failed]를 돌려줌 */
    private suspend fun failed(retryable: Boolean): UploadResult {
        settings.setLastSendResult(LastSendResult(clock(), false))
        return UploadResult.Failed(retryable)
    }

    /** 응답을 받지 못했거나 서버 오류이거나 요청 제한이 반복되면 다시 시도할 가치가 있음 */
    private fun isRetryable(result: NetworkResult<Unit>): Boolean = when (result) {
        is NetworkResult.ConnectionFailure -> true
        is NetworkResult.HttpFailure ->
            result.statusCode == RateLimitRetry.STATUS_TOO_MANY_REQUESTS || result.statusCode >= SERVER_ERROR_STATUS
        // 응답 본문을 Unit으로 받아 생기지 않는 실패
        is NetworkResult.ParseFailure -> false
        is NetworkResult.Success -> false
    }

    companion object {
        const val MAX_RECORDS_PER_ROUND = 5000

        /** 429 뒤 같은 묶음을 다시 보내는 최대 횟수이며, 첫 전송을 더해 한 묶음을 최대 이 값 + 1번 보냄 */
        const val MAX_RATE_LIMIT_RETRIES = 3

        /** 429 뒤 기다릴 수 있는 최대 시간이며, 안내된 시간이 이보다 길면 기다리지 않고 실패 */
        val MAX_RATE_LIMIT_WAIT: Duration = 60.seconds

        /** `Retry-After` 헤더가 없는 429 뒤 기다릴 시간 */
        private val DEFAULT_RATE_LIMIT_WAIT: Duration = 5.seconds

        /** 이 값 이상이면 서버 오류로 보고 재시도 */
        private const val SERVER_ERROR_STATUS = 500

        /**
         * 정기 전송과 즉시 전송이 동시에 보내지 않게 막는 잠금
         *
         * 두 전송은 작업 이름이 달라 WorkManager가 함께 실행할 수 있고 업로더는 작업마다 새로 만들어지므로, 프로세스에 하나인 companion에 둠.
         * 잠금이 없으면 둘이 전송됨 표시 전의 같은 미전송 기록을 읽어 같은 묶음을 두 번 보내고 순번도 겹침.
         * 전송 예약(`UsageLogScheduler.enqueueSend`)이 두 작업을 따로 두는 것도 이 잠금에 기댐.
         */
        private val mutex = Mutex()
    }
}
