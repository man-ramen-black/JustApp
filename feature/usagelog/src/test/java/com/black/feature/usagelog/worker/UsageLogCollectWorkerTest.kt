package com.black.feature.usagelog.worker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.usecase.SmsCollector
import com.black.feature.usagelog.data.usecase.UsageStatsCollector
import com.black.feature.usagelog.model.SendReason
import com.black.test.BaseTest
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.IOException
import java.util.UUID

/**
 * [UsageLogCollectWorker]의 보관 기간 정리와 수집 순서, 실패 분리, 전송 예약 검증
 *
 * Hilt가 넘기는 의존을 목업으로 넣는 [WorkerFactory]로 작업을 만듦.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsageLogCollectWorkerTest : BaseTest() {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = mockk<UsageLogRepository>(relaxed = true)
    private val collector = mockk<UsageStatsCollector>(relaxed = true)
    private val smsCollector = mockk<SmsCollector>(relaxed = true)
    private val scheduler = mockk<UsageLogScheduler> {
        every { enqueueSend(any()) } returns UUID.randomUUID()
    }

    /** 목업 의존으로 만든 작업 */
    private fun createWorker(): UsageLogCollectWorker =
        TestListenableWorkerBuilder<UsageLogCollectWorker>(context)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = UsageLogCollectWorker(appContext, workerParameters, repository, collector, smsCollector, scheduler)
            })
            .build()

    /**
     * 정리가 실패해도 수집하고 전송을 예약하는지 검증
     *
     * Given: purgeExpired가 예외
     * When: doWork 호출
     * Then: success, purgeExpired 뒤 앱 사용 collect, 문자 collect, 정기 전송 예약 순으로 호출
     */
    @Test
    fun test_01_purgeFailureStillCollects() = runTest {
        /** Given **/
        coEvery { repository.purgeExpired(any()) } throws IOException("purge failed")

        /** When **/
        val result = createWorker().doWork()

        /** Then **/
        assertEquals(ListenableWorker.Result.success(), result)
        coVerifyOrder {
            repository.purgeExpired(any())
            collector.collect()
            smsCollector.collect()
            scheduler.enqueueSend(SendReason.PERIODIC)
        }
    }

    /**
     * 앱 사용 수집이 실패해도 문자 수집과 전송 예약을 하는지 검증
     *
     * Given: 앱 사용 collect가 예외
     * When: doWork 호출
     * Then: success, 앱 사용 collect 뒤 문자 collect와 정기 전송 예약 호출
     */
    @Test
    fun test_02_usageCollectFailureStillCollectsSms() = runTest {
        /** Given **/
        coEvery { collector.collect() } throws IOException("collect failed")

        /** When **/
        val result = createWorker().doWork()

        /** Then **/
        assertEquals(ListenableWorker.Result.success(), result)
        coVerifyOrder {
            collector.collect()
            smsCollector.collect()
            scheduler.enqueueSend(SendReason.PERIODIC)
        }
    }

    /**
     * 문자 수집이 실패해도 저장된 기록의 전송을 예약하는지 검증
     *
     * Given: 문자 collect가 예외
     * When: doWork 호출
     * Then: success, 문자 collect 뒤 정기 전송 예약 호출
     */
    @Test
    fun test_03_smsCollectFailureStillEnqueuesSend() = runTest {
        /** Given **/
        coEvery { smsCollector.collect() } throws IOException("sms collect failed")

        /** When **/
        val result = createWorker().doWork()

        /** Then **/
        assertEquals(ListenableWorker.Result.success(), result)
        coVerifyOrder {
            smsCollector.collect()
            scheduler.enqueueSend(SendReason.PERIODIC)
        }
    }

    /**
     * 전송 예약이 실패해도 작업은 성공으로 끝나는지 검증
     *
     * Given: enqueueSend가 예외
     * When: doWork 호출
     * Then: success, enqueueSend(PERIODIC) 1회 호출
     */
    @Test
    fun test_04_enqueueFailureStillSucceeds() = runTest {
        /** Given **/
        every { scheduler.enqueueSend(any()) } throws IllegalStateException("enqueue failed")

        /** When **/
        val result = createWorker().doWork()

        /** Then **/
        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 1) { scheduler.enqueueSend(SendReason.PERIODIC) }
    }
}
