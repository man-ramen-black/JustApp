package com.black.app

import android.app.Application
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.hilt.work.HiltWorkerFactory
import androidx.test.runner.AndroidJUnitRunner
import androidx.test.uiautomator.Configurator
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.black.app.service.AppNotificationListenerService
import dagger.hilt.EntryPoint
import dagger.hilt.EntryPoints
import dagger.hilt.InstallIn
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent

/**
 * 계측 테스트에서 Application을 [HiltTestApplication]으로 교체하는 커스텀 러너
 *
 * @AndroidEntryPoint Activity/Fragment를 계측 테스트에서 주입하려면 Application이
 * Hilt 테스트용이어야 하므로, app/build.gradle.kts의 testInstrumentationRunner로 지정한다.
 */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        // UiAutomation 기본 플래그(0)는 연결된 동안 기기의 모든 접근성 서비스를 언바인드해
        // 같은 기기의 실사용 앱·다른 앱의 접근성 서비스까지 계측 내내 끊기므로, UiDevice가 처음 연결하기 전에 억제 해제
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        setNotificationListenerEnabled(false)
        super.onCreate(arguments)
    }

    override fun finish(resultCode: Int, results: Bundle?) {
        setNotificationListenerEnabled(true)
        super.finish(resultCode, results)
    }

    /**
     * 계측 동안 알림 리스너 서비스를 끄고 끝나면 매니페스트 기본 상태로 되돌림
     *
     * 리스너는 `@AndroidEntryPoint`라 생성 때 Hilt 컴포넌트에서 주입받는데, 계측 프로세스의 [HiltTestApplication]은
     * 테스트가 도는 동안에만 컴포넌트가 있음. 알림 접근이 허용된 기기에서 시스템이 테스트 시작 전이나 테스트 사이에
     * 리스너를 바인딩하면 주입 예외로 계측 프로세스가 죽으므로 바인딩 자체를 막음.
     * 계측이 비정상 종료되어 [finish]를 거치지 못하면 꺼진 채 남고, 다음 계측이 정상 종료될 때 되돌아감.
     */
    private fun setNotificationListenerEnabled(enabled: Boolean) {
        val context = targetContext
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, AppNotificationListenerService::class.java),
            state,
            PackageManager.DONT_KILL_APP,
        )
    }

    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application {
        return super.newApplication(cl, HiltTestApplication::class.java.name, context)
    }

    /**
     * Application 생성 뒤 WorkManager 초기화
     *
     * 앱 매니페스트가 WorkManager 기본 초기화를 빼고 [App]이 설정을 넘기는데, [HiltTestApplication]은 설정을 넘기지 않아
     * 그대로 두면 화면이 WorkManager를 처음 쓸 때 초기화되지 않았다는 예외가 남.
     */
    override fun callApplicationOnCreate(app: Application) {
        super.callApplicationOnCreate(app)
        WorkManager.initialize(app, Configuration.Builder().setWorkerFactory(TestHiltWorkerFactory(app)).build())
    }
}

/**
 * 테스트 중이면 Hilt 테스트 컴포넌트의 [HiltWorkerFactory]로 작업을 만드는 생성기
 *
 * 테스트 컴포넌트는 테스트가 도는 동안에만 있어, 테스트 밖에서 실행된 작업은 null을 돌려 기본 생성으로 넘김(`@HiltWorker` 작업은 이때 만들지 못함).
 */
private class TestHiltWorkerFactory(private val application: Application) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        val hiltWorkerFactory = try {
            EntryPoints.get(application, WorkerFactoryEntryPoint::class.java).hiltWorkerFactory()
        } catch (exception: IllegalStateException) {
            return null
        }
        return hiltWorkerFactory.createWorker(appContext, workerClassName, workerParameters)
    }
}

/** 테스트 컴포넌트에서 [HiltWorkerFactory]를 꺼내는 진입점 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkerFactoryEntryPoint {
    fun hiltWorkerFactory(): HiltWorkerFactory
}
