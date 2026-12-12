package com.black.feature.sleeproutine.data.usecase

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.black.core.system.MediaSessionPlaybackController
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** [SleepRoutineSystemActions]의 Intent 생성과 수면 기록·YouTube 실행 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SleepRoutineSystemActionsTest : BaseTest() {

    private val sleepComponent = ComponentName(
        "com.urbandroid.sleep",
        "com.urbandroid.sleep.SleepTrackStartHelperActivity",
    )

    /**
     * 수면 기록 Intent 컴포넌트 검증
     *
     * Given: 없음
     * When: createSleepTrackingIntent 호출
     * Then: Sleep as Android 시작 Activity 컴포넌트
     */
    @Test
    fun test_01_sleepTrackingIntentComponent() = runTest {
        /** Given / When **/
        val intent = SleepRoutineSystemActions.createSleepTrackingIntent()

        /** Then **/
        assertEquals(sleepComponent, intent.component)
    }

    /**
     * YouTube Intent 구성 검증
     *
     * Given: 앞뒤 공백이 있는 URL
     * When: 패키지 지정·미지정으로 createYoutubeIntent 호출
     * Then: ACTION_VIEW, 공백 제거된 data, 패키지는 지정 여부대로
     */
    @Test
    fun test_02_youtubeIntent() = runTest {
        /** Given / When **/
        val withPackage = SleepRoutineSystemActions.createYoutubeIntent(
            " https://youtu.be/abc ",
            MediaSessionPlaybackController.YOUTUBE_PACKAGE,
        )
        val withoutPackage = SleepRoutineSystemActions.createYoutubeIntent(" https://youtu.be/abc ", null)

        /** Then **/
        assertEquals(Intent.ACTION_VIEW, withPackage.action)
        assertEquals("https://youtu.be/abc", withPackage.dataString)
        assertEquals(MediaSessionPlaybackController.YOUTUBE_PACKAGE, withPackage.`package`)
        assertNull(withoutPackage.`package`)
    }

    /**
     * startSleepTracking이 수면 기록 Activity를 새 태스크로 실행하는지 검증
     *
     * Given: Activity 존재 확인을 켜고 수면 기록 Activity를 등록한 Application Context의 SleepRoutineSystemActions
     * When: startSleepTracking 호출
     * Then: true, 시작된 Intent가 수면 기록 컴포넌트이며 NEW_TASK 포함
     */
    @Test
    fun test_03_startSleepTrackingLaunchesActivity() = runTest {
        /** Given **/
        val application = ApplicationProvider.getApplicationContext<Context>() as Application
        shadowOf(application).checkActivities(true)
        shadowOf(application.packageManager).addActivityIfNotPresent(sleepComponent)
        val actions = SleepRoutineSystemActions(application)

        /** When **/
        val result = actions.startSleepTracking()

        /** Then **/
        val started = shadowOf(application).nextStartedActivity
        assertTrue(result)
        assertEquals(sleepComponent, started.component)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    /**
     * Sleep as Android가 없으면 startSleepTracking이 false인지 검증
     *
     * Given: Activity 존재 확인을 켜고 수면 기록 Activity는 등록하지 않음
     * When: startSleepTracking 호출
     * Then: false, 시작된 Activity 없음
     */
    @Test
    fun test_04_startSleepTrackingFalseWithoutActivity() = runTest {
        /** Given **/
        val application = ApplicationProvider.getApplicationContext<Context>() as Application
        shadowOf(application).checkActivities(true)
        val actions = SleepRoutineSystemActions(application)

        /** When **/
        val result = actions.startSleepTracking()

        /** Then **/
        assertFalse(result)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    /**
     * YouTube 앱이 있으면 YouTube 패키지 지정으로 여는지 검증
     *
     * Given: YouTube 패키지 지정 인텐트가 해석되는 환경
     * When: openYoutube 호출
     * Then: YOUTUBE_APP, 시작된 Intent의 패키지가 YouTube
     */
    @Test
    fun test_05_openYoutubeUsesYoutubeAppWhenAvailable() = runTest {
        /** Given **/
        val application = ApplicationProvider.getApplicationContext<Context>() as Application
        shadowOf(application).checkActivities(true)
        registerResolvable(application, SleepRoutineSystemActions.createYoutubeIntent(YOUTUBE_URL, MediaSessionPlaybackController.YOUTUBE_PACKAGE))
        val actions = SleepRoutineSystemActions(application)

        /** When **/
        val result = actions.openYoutube(YOUTUBE_URL)

        /** Then **/
        assertEquals(YoutubeOpenResult.YOUTUBE_APP, result)
        assertEquals(MediaSessionPlaybackController.YOUTUBE_PACKAGE, shadowOf(application).nextStartedActivity.`package`)
    }

    /**
     * YouTube 앱이 없으면 패키지 없는 인텐트로 다시 여는지 검증
     *
     * Given: 패키지 없는 인텐트만 해석되고 YouTube 패키지 지정 인텐트는 해석되지 않는 환경
     * When: openYoutube 호출
     * Then: OTHER_APP, 시작된 Intent는 패키지 없는 ACTION_VIEW이며 한 번만 시작됨
     */
    @Test
    fun test_06_openYoutubeFallsBackToDefaultApp() = runTest {
        /** Given **/
        val application = ApplicationProvider.getApplicationContext<Context>() as Application
        shadowOf(application).checkActivities(true)
        registerResolvable(application, SleepRoutineSystemActions.createYoutubeIntent(YOUTUBE_URL, null))
        val actions = SleepRoutineSystemActions(application)

        /** When **/
        val result = actions.openYoutube(YOUTUBE_URL)

        /** Then **/
        val started = shadowOf(application).nextStartedActivity
        assertEquals(YoutubeOpenResult.OTHER_APP, result)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertNull(started.`package`)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    /**
     * 열 수 있는 앱이 전혀 없으면 openYoutube가 NOT_OPENED인지 검증
     *
     * Given: 어떤 인텐트도 해석되지 않는 환경
     * When: openYoutube 호출
     * Then: NOT_OPENED, 시작된 Activity 없음
     */
    @Test
    fun test_07_openYoutubeNotOpenedWhenNothingResolves() = runTest {
        /** Given **/
        val application = ApplicationProvider.getApplicationContext<Context>() as Application
        shadowOf(application).checkActivities(true)
        val actions = SleepRoutineSystemActions(application)

        /** When **/
        val result = actions.openYoutube(YOUTUBE_URL)

        /** Then **/
        assertEquals(YoutubeOpenResult.NOT_OPENED, result)
        assertNull(shadowOf(application).nextStartedActivity)
    }

    /**
     * 같은 주소로 만든 YouTube Intent가 매번 다른 인텐트인지 검증
     *
     * 이전 수면 루틴이 같은 주소로 만든 YouTube 태스크가 남아 있으면 같은 인텐트는 전달되지 않고 보던 영상이 재생되므로 서로 달라야 함.
     *
     * Given: 같은 URL·패키지
     * When: createYoutubeIntent를 두 번 호출
     * Then: 두 인텐트의 filterEquals가 false, 식별자가 있음
     */
    @Test
    fun test_08_youtubeIntentDiffersEachTime() = runTest {
        /** Given / When **/
        val first = SleepRoutineSystemActions.createYoutubeIntent(YOUTUBE_URL, MediaSessionPlaybackController.YOUTUBE_PACKAGE)
        val second = SleepRoutineSystemActions.createYoutubeIntent(YOUTUBE_URL, MediaSessionPlaybackController.YOUTUBE_PACKAGE)

        /** Then **/
        assertFalse(first.filterEquals(second))
        assertNotNull(first.identifier)
    }

    /**
     * Android 10 미만에서 YouTube Intent가 새 태스크로 기존 태스크를 비우고 여는지 검증
     *
     * Given: Android 9(API 28)
     * When: YouTube 패키지 지정으로 createYoutubeIntent 호출
     * Then: FLAG_ACTIVITY_NEW_TASK, FLAG_ACTIVITY_CLEAR_TASK 모두 포함
     */
    @Test
    @Config(sdk = [Build.VERSION_CODES.P])
    fun test_09_youtubeIntentClearsTaskBelowQ() = runTest {
        /** Given / When **/
        val intent = SleepRoutineSystemActions.createYoutubeIntent(YOUTUBE_URL, MediaSessionPlaybackController.YOUTUBE_PACKAGE)

        /** Then **/
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    /**
     * Android 10 미만에서 기본 앱으로 여는 Intent는 기존 태스크를 비우지 않는지 검증
     *
     * Given: Android 9(API 28)
     * When: 패키지 없이 createYoutubeIntent 호출
     * Then: FLAG_ACTIVITY_CLEAR_TASK 없음
     */
    @Test
    @Config(sdk = [Build.VERSION_CODES.P])
    fun test_10_defaultAppIntentKeepsTaskBelowQ() = runTest {
        /** Given / When **/
        val intent = SleepRoutineSystemActions.createYoutubeIntent(YOUTUBE_URL, null)

        /** Then **/
        assertEquals(0, intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    /**
     * 수면 기록 Intent가 매번 다른 인텐트인지 검증
     *
     * 이전 수면 루틴이 연 Sleep as Android 태스크에 수면 기록 결과 화면이 남아 있으면 같은 인텐트로는 결과 화면만 앞으로 오고 기록이 시작되지 않으므로 서로 달라야 함.
     *
     * Given: 없음
     * When: createSleepTrackingIntent를 두 번 호출
     * Then: 두 인텐트의 filterEquals가 false, 식별자가 있음
     */
    @Test
    fun test_11_sleepTrackingIntentDiffersEachTime() = runTest {
        /** Given / When **/
        val first = SleepRoutineSystemActions.createSleepTrackingIntent()
        val second = SleepRoutineSystemActions.createSleepTrackingIntent()

        /** Then **/
        assertFalse(first.filterEquals(second))
        assertNotNull(first.identifier)
    }

    /**
     * Android 10 미만에서 수면 기록 Intent가 새 태스크로 기존 태스크를 비우고 여는지 검증
     *
     * Given: Android 9(API 28)
     * When: createSleepTrackingIntent 호출
     * Then: FLAG_ACTIVITY_NEW_TASK, FLAG_ACTIVITY_CLEAR_TASK 모두 포함
     */
    @Test
    @Config(sdk = [Build.VERSION_CODES.P])
    fun test_12_sleepTrackingIntentClearsTaskBelowQ() = runTest {
        /** Given / When **/
        val intent = SleepRoutineSystemActions.createSleepTrackingIntent()

        /** Then **/
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    /** [intent]를 해석 가능한 Activity가 있는 것으로 등록 */
    private fun registerResolvable(application: Application, intent: Intent) {
        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = intent.`package` ?: "com.android.browser"
                name = "ResolvedActivity"
            }
        }
        shadowOf(application.packageManager).addResolveInfoForIntent(intent, resolveInfo)
    }

    private companion object {
        const val YOUTUBE_URL = "https://youtu.be/abc"
    }
}
