package com.black.feature.usagelog.worker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.black.feature.usagelog.data.usecase.UsageLogUploader
import com.black.feature.usagelog.model.SendReason
import com.black.feature.usagelog.model.UploadResult
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [UsageLogSendWorker]의 전송 계기 해석, 전송 결과별 작업 결과와 정기 전송 재시도 상한 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogSendWorkerTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uploader = mockk<UsageLogUploader>()

    /** 입력 reason이 [reasonValue]이고 Hilt가 넘기는 업로더를 목업으로 넣은 작업 */
    private fun createWorker(reasonValue: String?): UsageLogSendWorker =
        TestListenableWorkerBuilder<UsageLogSendWorker>(context)
            .setInputData(workDataOf(UsageLogSendWorker.KEY_REASON to reasonValue))
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = UsageLogSendWorker(appContext, workerParameters, uploader)
            })
            .build()

    /**
     * 정기 전송이 재시도 대상으로 실패하면 상한 실행 전까지 재시도하고 상한 실행에서 실패로 끝내는지 검증
     *
     * Given: Failed(true), PERIODIC
     * When: runAttemptCount 0(첫 실행)부터 상한까지 toWorkResult 호출
     * Then: 상한 - 1번째 실행까지 retry, 상한번째 실행부터 failure
     */
    @Test
    fun test_01_periodicRetryableFailureStopsAtMaxAttempts() = runTest {
        /** Given **/
        val maxAttempts = UsageLogSendWorker.MAX_PERIODIC_ATTEMPTS

        /** When **/
        val results = (0..maxAttempts).map { runAttemptCount ->
            UsageLogSendWorker.toWorkResult(UploadResult.Failed(true), SendReason.PERIODIC, runAttemptCount)
        }

        /** Then **/
        val expected = List(maxAttempts - 1) { ListenableWorker.Result.retry() } +
            List(2) { ListenableWorker.Result.failure() }
        assertEquals(expected, results)
    }

    /**
     * 즉시 전송은 재시도 대상 실패면 실행 횟수와 관계없이 재시도하는지 검증
     *
     * Given: Failed(true), HOME_ARRIVE·HOME_LEAVE·MANUAL
     * When: 실행 횟수를 정기 전송 상한보다 크게 해 toWorkResult 호출
     * Then: 모두 retry
     */
    @Test
    fun test_02_immediateRetryableFailureKeepsRetrying() = runTest {
        /** Given **/
        val reasons = listOf(SendReason.HOME_ARRIVE, SendReason.HOME_LEAVE, SendReason.MANUAL)

        /** When **/
        val results = reasons.map { reason ->
            UsageLogSendWorker.toWorkResult(UploadResult.Failed(true), reason, UsageLogSendWorker.MAX_PERIODIC_ATTEMPTS + 5)
        }

        /** Then **/
        assertEquals(List(reasons.size) { ListenableWorker.Result.retry() }, results)
    }

    /**
     * 재시도할 가치가 없는 실패는 첫 실행에서 바로 실패로 끝내는지 검증
     *
     * Given: Failed(false)
     * When: 실행 횟수 0으로 PERIODIC과 MANUAL의 toWorkResult 호출
     * Then: 둘 다 failure
     */
    @Test
    fun test_03_nonRetryableFailureFailsImmediately() = runTest {
        /** Given **/
        val failed = UploadResult.Failed(false)

        /** When **/
        val periodic = UsageLogSendWorker.toWorkResult(failed, SendReason.PERIODIC, 0)
        val manual = UsageLogSendWorker.toWorkResult(failed, SendReason.MANUAL, 0)

        /** Then **/
        assertEquals(ListenableWorker.Result.failure(), periodic)
        assertEquals(ListenableWorker.Result.failure(), manual)
    }

    /**
     * 설정 없음, 보낼 기록 없음, 전송 완료는 성공으로 끝내고 보낼 기록 없음만 출력에 남기는지 검증
     *
     * Given: NotConfigured, NothingToSend, Sent(3)
     * When: 실행 횟수를 정기 전송 상한으로 해 PERIODIC의 toWorkResult 호출
     * Then: 모두 success이고 NothingToSend만 출력 KEY_NOTHING_TO_SEND true
     */
    @Test
    fun test_04_nonFailureResultsSucceed() = runTest {
        /** Given **/
        val uploadResults = listOf(UploadResult.NotConfigured, UploadResult.NothingToSend, UploadResult.Sent(3))

        /** When **/
        val results = uploadResults.map {
            UsageLogSendWorker.toWorkResult(it, SendReason.PERIODIC, UsageLogSendWorker.MAX_PERIODIC_ATTEMPTS)
        }

        /** Then **/
        val expected = listOf(
            ListenableWorker.Result.success(),
            ListenableWorker.Result.success(workDataOf(UsageLogSendWorker.KEY_NOTHING_TO_SEND to true)),
            ListenableWorker.Result.success(),
        )
        assertEquals(expected, results)
    }

    /**
     * 입력 reason으로 전송 계기를 정하고, 없거나 알 수 없으면 정기 전송으로 보내는지 검증
     *
     * Given: 보낼 기록 3건을 보냈다고 답하는 업로더
     * When: reason "home_arrive", 알 수 없는 값, 없음으로 각각 doWork 호출
     * Then: 모두 success, upload(HOME_ARRIVE) 1회와 upload(PERIODIC) 2회 호출
     */
    @Test
    fun test_05_doWorkUploadsWithInputReason() = runTest {
        /** Given **/
        coEvery { uploader.upload(any()) } returns UploadResult.Sent(3)

        /** When **/
        val results = listOf("home_arrive", "unknown", null).map { createWorker(it).doWork() }

        /** Then **/
        assertEquals(List(3) { ListenableWorker.Result.success() }, results)
        coVerify(exactly = 1) { uploader.upload(SendReason.HOME_ARRIVE) }
        coVerify(exactly = 2) { uploader.upload(SendReason.PERIODIC) }
    }

    /**
     * 업로더가 예외를 던지면 재시도 대상 실패로 보고 재시도하는지 검증
     *
     * Given: upload가 예외
     * When: reason "manual"로 doWork 호출
     * Then: retry
     */
    @Test
    fun test_06_doWorkRetriesWhenUploaderThrows() = runTest {
        /** Given **/
        coEvery { uploader.upload(any()) } throws IllegalStateException("upload failed")

        /** When **/
        val result = createWorker("manual").doWork()

        /** Then **/
        assertEquals(ListenableWorker.Result.retry(), result)
    }
}
