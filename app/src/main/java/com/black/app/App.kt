package com.black.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.black.core.network.Network
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * 앱 Application
 *
 * WorkManager는 매니페스트에서 기본 초기화(`androidx.work.WorkManagerInitializer`)를 빼고 처음 쓰일 때 [workManagerConfiguration]으로 초기화함.
 * [HiltWorkerFactory]가 `@HiltWorker` 작업(기기 사용 기록)을 주입해 만들고, 모르는 작업은 null을 돌려 기본 생성(생성자 (Context, WorkerParameters))으로 넘김.
 */
@HiltAndroidApp
class App: Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // 실사용 앱(stable)도 core의 debug 변형을 써서 core만으로는 빌드 타입을 가릴 수 없어 앱의 빌드 타입으로 결정
        Network.setLoggingEnabled(BuildConfig.BUILD_TYPE == "debug")
    }
}
