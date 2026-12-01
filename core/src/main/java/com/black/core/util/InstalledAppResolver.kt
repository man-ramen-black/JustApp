package com.black.core.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * 설치된 앱의 라벨·아이콘
 *
 * 화면 모델과 분리해 알림 같은 화면 밖 코드에서도 사용(화면 모델 변환은 화면 쪽 `selectedAppUiItem`)
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable,
)

/**
 * 설치 앱 라벨·아이콘 조회
 *
 * 화면의 앱 표시와 실제 설치 알림([find])이 같은 조회를 쓰도록 한곳에 둠. util 패키지라 화면 모델을 만들지 않음.
 * 조회는 PackageManager 호출이라 목록처럼 많은 앱을 조회하면 호출부가 IO 스레드에서 실행
 */
class InstalledAppResolver @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** [cachedLabel]이 기억한 설치 앱 라벨 */
    private val labelCache = ConcurrentHashMap<String, String>()

    /** 설치되지 않은 앱을 표시할 때 쓰는 기기 기본 앱 아이콘 */
    fun defaultIcon(): Drawable = context.packageManager.defaultActivityIcon

    /** [packageName] 앱의 라벨·아이콘 조회, 설치되지 않았으면 null */
    fun find(packageName: String): InstalledApp? {
        val applicationInfo = try {
            context.packageManager.getApplicationInfo(packageName, 0)
        } catch (notFound: PackageManager.NameNotFoundException) {
            return null
        }
        return find(applicationInfo)
    }

    /**
     * [packageName] 앱의 라벨만 조회
     *
     * 아이콘을 불러오지 않아 기록 수집처럼 라벨만 필요한 곳에서 사용. 설치되지 않은 앱은 packageName
     */
    fun resolveLabel(packageName: String): String {
        val packageManager = context.packageManager
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (notFound: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    /**
     * [resolveLabel]과 같되 설치된 앱의 라벨을 패키지별로 기억해 두는 조회
     *
     * 기록 수집·알림 기록·기록 목록처럼 같은 패키지를 되풀이해 조회하는 곳에서 사용.
     * 이 인스턴스 수명 동안 기억하므로 앱 이름 변경은 인스턴스를 새로 만들어야 반영됨.
     * 설치되지 않은 앱은 나중에 설치될 수 있어 기억하지 않고 매번 조회함.
     * 여러 스레드에서 불러도 됨.
     */
    fun cachedLabel(packageName: String): String {
        labelCache[packageName]?.let { return it }
        val packageManager = context.packageManager
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
                .also { labelCache[packageName] = it }
        } catch (notFound: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    /**
     * 이미 가진 [applicationInfo]로 라벨·아이콘 조회
     *
     * queryIntentActivities 결과처럼 [ApplicationInfo]가 있으면 패키지 정보를 다시 조회하지 않도록 사용
     */
    fun find(applicationInfo: ApplicationInfo): InstalledApp {
        val packageManager = context.packageManager
        return InstalledApp(
            packageName = applicationInfo.packageName,
            label = packageManager.getApplicationLabel(applicationInfo).toString(),
            icon = packageManager.getApplicationIcon(applicationInfo),
        )
    }
}
