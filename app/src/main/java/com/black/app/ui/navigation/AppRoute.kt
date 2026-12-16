package com.black.app.ui.navigation

import kotlinx.serialization.Serializable

/** 루트 Compose Navigation 라우트 */
sealed interface AppRoute {
    @Serializable data object Main : AppRoute
    @Serializable data object Black : AppRoute
    @Serializable data object TextEditor : AppRoute
    @Serializable data object Calculator : AppRoute
    @Serializable data object StudyPopup : AppRoute
    @Serializable data object UsageTimer : AppRoute
    @Serializable data object PokeRogue : AppRoute
    @Serializable data object Floating : AppRoute
    @Serializable data object AppInstallNotification : AppRoute
    @Serializable data object UsageLog : AppRoute
    @Serializable data object SleepRoutine : AppRoute
    @Serializable data object ChiikawaPlayer : AppRoute
    @Serializable data object TvRemote : AppRoute
    @Serializable data object Todo : AppRoute
    @Serializable data object Dday : AppRoute
}

/**
 * 기능 사용 기록에 남기는 화면 이름
 *
 * 내비게이션 목적지 라우트 문자열(직렬화 이름, 라우트 객체의 전체 이름)의 마지막 마디라 [screenNameOf]로 목적지에서 구한 이름과 같음.
 */
val AppRoute.screenName: String get() = screenNameOf(checkNotNull(this::class.qualifiedName))

/** 내비게이션 목적지 라우트 문자열의 화면 이름 */
fun screenNameOf(route: String): String = route.substringAfterLast('.')
