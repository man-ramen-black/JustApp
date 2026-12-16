package com.black.app.ui.navigation

import com.black.app.ui.main.tool.ToolKey
import com.black.test.BaseTest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters

/** [AppRoute.screenName]의 화면 이름 검증 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppRouteTest : BaseTest() {

    /**
     * 라우트 객체에서 구한 화면 이름이 내비게이션 목적지 라우트 문자열에서 구한 이름과 같은지 검증
     *
     * Given: 메인과 도구 14개 라우트
     * When: 라우트 객체의 화면 이름과 직렬화 이름(인자 없는 목적지의 라우트 문자열)의 화면 이름을 구함
     * Then: 둘이 같고 라우트 객체 이름과 같음
     */
    @Test
    fun test_01_screenNameMatchesDestinationRoute() = runTest {
        /** Given **/
        val routes = listOf<AppRoute>(AppRoute.Main) + ToolKey.entries.map { it.route }

        routes.forEach { route ->
            /** When **/
            val destinationRoute = serializer(route::class.java).descriptor.serialName

            /** Then **/
            assertEquals(screenNameOf(destinationRoute), route.screenName)
            assertEquals(route::class.java.simpleName, route.screenName)
        }
    }
}
