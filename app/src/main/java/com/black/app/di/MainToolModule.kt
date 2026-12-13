package com.black.app.di

import com.black.app.ui.main.tool.source.AppInstallNotificationStatusSource
import com.black.app.ui.main.tool.source.ChiikawaPlayerStatusSource
import com.black.app.ui.main.tool.source.DdayStatusSource
import com.black.app.ui.main.tool.source.FloatingButtonStatusSource
import com.black.app.ui.main.tool.source.SleepRoutineStatusSource
import com.black.app.ui.main.tool.source.StudyPopupStatusSource
import com.black.app.ui.main.tool.source.TextEditorStatusSource
import com.black.app.ui.main.tool.source.TodoStatusSource
import com.black.app.ui.main.tool.source.ToolStatusSource
import com.black.app.ui.main.tool.source.TvRemoteStatusSource
import com.black.app.ui.main.tool.source.UsageLogStatusSource
import com.black.app.ui.main.tool.source.UsageTimerStatusSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * 메인 도구별 상태 공급 클래스를 [ToolStatusSource] 집합으로 묶음
 *
 * 상태가 없는 도구(계산기, PokeRogue, Blackout)는 공급 클래스 없이 메인이 상태 없음으로 채움
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class MainToolModule {
    @Binds
    @IntoSet
    abstract fun bindUsageTimer(source: UsageTimerStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindTodo(source: TodoStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindDday(source: DdayStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindUsageLog(source: UsageLogStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindSleepRoutine(source: SleepRoutineStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindStudyPopup(source: StudyPopupStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindTextEditor(source: TextEditorStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindFloatingButton(source: FloatingButtonStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindTvRemote(source: TvRemoteStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindAppInstallNotification(source: AppInstallNotificationStatusSource): ToolStatusSource

    @Binds
    @IntoSet
    abstract fun bindChiikawaPlayer(source: ChiikawaPlayerStatusSource): ToolStatusSource
}
