package com.black.app.ui.main.tool.source

import android.content.Context
import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolState
import com.black.app.ui.main.tool.ToolStatus
import com.black.app.ui.main.tool.ToolText
import com.black.core.util.AppPermission
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import com.black.feature.dday.data.usecase.DdayLoadResult
import com.black.feature.dday.data.usecase.LoadDdayItemsUseCase
import com.black.feature.dday.model.displayTitle
import com.black.feature.dday.widget.DdayWidgetRefresher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

/**
 * 디데이 위젯 메인 상태
 *
 * 놓인 위젯이 없으면 꺼짐, 있으면 위젯 첫 일정의 남은 날짜와 제목.
 * 위젯 유무(Glance)와 일정(캘린더)이 모두 suspend 조회라 `refresh`마다 다시 읽고, 위젯이 있는데 캘린더 권한이 없으면 확인 필요.
 * 위젯 유무를 읽지 못하면 상태 없음, 일정 조회에서 예외가 나면 조회 실패와 같게 표시.
 * 메인 도구 상태는 모든 도구의 첫 값이 모여야 나오므로, 구독하자마자 직전 상태를 먼저 내 두 조회가 다른 도구 표시를 막지 않게 함.
 * 직전 상태는 이 인스턴스가 마지막으로 읽은 상태이고 처음 구독하면 상태 없음. 화면을 다시 구독할 때 상태 없음을 내면 조회가 끝날 때까지
 * 확인 필요가 사라지고 캘린더 권한이 허용 안 됨으로 분류돼 배지와 확인 필요 개수가 깜빡이므로 직전 상태를 유지함
 *
 * @param ioDispatcher 권한, 설정, 시스템 상태 판정을 실행할 디스패처(메인 스레드 밖)
 */
class DdayStatusSource(
    private val context: Context,
    private val widgetRefresher: DdayWidgetRefresher,
    private val loadDdayItems: LoadDdayItemsUseCase,
    private val ioDispatcher: CoroutineDispatcher,
) : ToolStatusSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        widgetRefresher: DdayWidgetRefresher,
        loadDdayItems: LoadDdayItemsUseCase,
    ) : this(context, widgetRefresher, loadDdayItems, Dispatchers.IO)

    override val tool = ToolKey.DDAY

    /** 마지막으로 읽은 상태(IO 스레드에서 쓰고 다음 구독 시작 때 읽음) */
    @Volatile
    private var lastStatus: ToolStatus? = null

    override fun status(refresh: Flow<Unit>): Flow<ToolStatus> = refresh.map { loadStatus().also { lastStatus = it } }
        .onStart { emit(lastStatus ?: ToolStatus(tool)) }
        .flowOn(ioDispatcher)

    private suspend fun loadStatus(): ToolStatus {
        // 놓인 위젯 확인
        val hasWidgets = runSuspendCatching { widgetRefresher.hasWidgets() }.getOrElse { failure ->
            Log.w("[DdayStatusSource] 위젯 조회 실패: ${failure::class.java.simpleName}")
            return ToolStatus(tool)
        }
        if (!hasWidgets) {
            return ToolStatus(tool, ToolState.OFF, summary = listOf(ToolText(R.string.main_status_no_widget)))
        }
        // 위젯 일정 조회
        val result = runSuspendCatching { loadDdayItems.load() }.getOrElse { failure ->
            Log.w("[DdayStatusSource] 일정 조회 실패: ${failure::class.java.simpleName}")
            DdayLoadResult.Failed
        }
        return when (result) {
            DdayLoadResult.NoPermission -> permissionRequiredStatus(tool, AppPermission.CALENDAR)
            DdayLoadResult.Failed -> ToolStatus(tool, ToolState.ON, summary = listOf(ToolText(R.string.main_status_dday_load_failed)))
            is DdayLoadResult.Loaded -> {
                // 위젯과 같은 제목 없음 문구를 쓰도록 displayTitle 사용
                val firstItem = result.items.firstOrNull()
                val itemText = if (firstItem == null) {
                    ToolText(R.string.main_status_no_upcoming_event)
                } else {
                    ToolText(R.string.main_status_dday_item, listOf(firstItem.label, firstItem.displayTitle(context)))
                }
                ToolStatus(tool, ToolState.ON, summary = listOf(itemText))
            }
        }
    }
}
