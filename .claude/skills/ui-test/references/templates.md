# 호스팅 템플릿

Fragment를 `HiltTestActivity`에 띄우는 헬퍼. 기본은 **패턴 B**이고, 화면 이동 결과를 검증하는 테스트만 아래 "화면 이동 검증"처럼 NavHost에 호스팅한다.

## 패턴 B: 컨테이너에 Fragment 추가

```kotlin
import android.view.View
import android.widget.FrameLayout
import com.black.app.R
import com.black.app.testutil.BaseUiTest
import com.black.app.testutil.assertDisplayed
import com.black.app.testutil.assertText
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

@HiltAndroidTest
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class XxxFragmentTest : BaseUiTest() {

    // ... @Test 함수들 ...

    /** XxxFragment를 HiltTestActivity에 호스팅 */
    private fun hostXxxFragment() {
        onHostActivity { activity ->
            val container = FrameLayout(activity).apply { id = View.generateViewId() }
            activity.setContentView(container)

            activity.supportFragmentManager.beginTransaction()
                .add(container.id, XxxFragment(), "xxx")
                .commitNow()
        }
    }
}
```

## 화면 이동 검증

앱의 `AppNavHost`와 같이 `setContent` 안의 `NavHost`에 `AndroidFragment<XxxFragment>`를 등록해 호스팅하고, `rememberNavController()`로 받은 `navController`의 `currentDestination?.route`를 JUnit `assertEquals`로 확인한다. 실물은 `PokeRogueFragmentTest`의 `hostPokeRogueInNavHost`·`navigateToPokeRogue`다.

## 헬퍼 확장 (EspressoExtensions)

필요한 헬퍼가 없으면 raw `onView` 대신 `EspressoExtensions.kt`에 기존 패턴대로 추가한다(실패 메시지에 뷰 이름+한국어 사유 포함).

```kotlin
/** [viewId] 뷰의 hint가 [hint]와 일치하는지 검증 */
fun assertHint(@IdRes viewId: Int, hint: String): ViewInteraction =
    checkView(viewId, "hint가 \"$hint\"와 일치하지 않습니다", matches(withHint(hint)))

/** [viewId] 뷰의 텍스트를 모두 지움 */
fun clearText(@IdRes viewId: Int): ViewInteraction =
    performOnView(viewId, "텍스트 삭제에 실패했습니다", ViewActions.clearText())
```

`matches(...)` matcher(`withHint` 등)·`ViewActions.*`는 사용 시 import 추가.
