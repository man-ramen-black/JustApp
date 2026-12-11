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
