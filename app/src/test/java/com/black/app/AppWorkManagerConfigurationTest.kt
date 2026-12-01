package com.black.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.black.feature.dday.worker.DdayCalendarChangeWorker
import com.black.feature.todo.worker.TodoSyncWorker
import com.black.feature.usagelog.worker.UsageLogCollectWorker
import com.black.feature.usagelog.worker.UsageLogSendWorker
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.File
import java.util.Properties

/**
 * [App]이 넘기는 WorkManager 설정 검증
 *
 * 매니페스트에서 기본 초기화를 빼고 [App.workManagerConfiguration]의 HiltWorkerFactory로 작업을 만드므로,
 * `@HiltWorker` 작업은 주입해 만들고 그 밖의 기능 작업은 기본 생성으로 만들어지는지 확인함.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppWorkManagerConfigurationTest : BaseTest() {

    private val application = ApplicationProvider.getApplicationContext<Context>() as App

    /** [App.workManagerConfiguration]의 작업 생성기로 만든 [T] 작업 */
    private inline fun <reified T : ListenableWorker> createWorker(): ListenableWorker =
        TestListenableWorkerBuilder<T>(application)
            .setWorkerFactory(application.workManagerConfiguration.workerFactory)
            .build()

    /**
     * 기기 사용 기록 작업을 HiltWorkerFactory가 의존을 주입해 만드는지 검증
     *
     * Given: Hilt가 주입한 App의 WorkManager 설정
     * When: UsageLogCollectWorker, UsageLogSendWorker 생성
     * Then: 각각 그 클래스의 인스턴스
     */
    @Test
    fun test_01_createsHiltWorkers() = runTest {
        /** Given / When **/
        val collectWorker = createWorker<UsageLogCollectWorker>()
        val sendWorker = createWorker<UsageLogSendWorker>()

        /** Then **/
        assertTrue(collectWorker is UsageLogCollectWorker)
        assertTrue(sendWorker is UsageLogSendWorker)
    }

    /**
     * Hilt 작업이 아닌 다른 기능의 작업도 기본 생성으로 만들어지는지 검증
     *
     * Given: Hilt가 주입한 App의 WorkManager 설정
     * When: 디데이 DdayCalendarChangeWorker, Todo TodoSyncWorker 생성
     * Then: 각각 그 클래스의 인스턴스
     */
    @Test
    fun test_02_createsOtherFeatureWorkersByDefault() = runTest {
        /** Given / When **/
        val ddayWorker = createWorker<DdayCalendarChangeWorker>()
        val todoWorker = createWorker<TodoSyncWorker>()

        /** Then **/
        assertTrue(ddayWorker is DdayCalendarChangeWorker)
        assertTrue(todoWorker is TodoSyncWorker)
    }

    /**
     * 병합 매니페스트에서 WorkManager 기본 초기화가 빠졌는지 검증
     *
     * 남아 있으면 App의 설정보다 먼저 기본 설정으로 초기화돼 HiltWorkerFactory가 쓰이지 않음.
     *
     * Given: AGP가 넘기는 단위 테스트용 병합 매니페스트 파일
     * When: 파일 내용 확인
     * Then: androidx.work.WorkManagerInitializer 이름이 없음
     */
    @Test
    fun test_03_mergedManifestHasNoWorkManagerInitializer() = runTest {
        /** Given **/
        val config = Properties()
        javaClass.classLoader!!.getResourceAsStream("com/android/tools/test_config.properties").use { config.load(it) }

        /** When **/
        val manifest = File(config.getProperty("android_merged_manifest")).readText()

        /** Then **/
        assertFalse(manifest.contains("androidx.work.WorkManagerInitializer"))
    }
}
