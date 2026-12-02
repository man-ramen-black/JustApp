package com.black.feature.dday.ui

import androidx.annotation.StringRes
import com.black.core.system.DeviceCalendar
import com.black.core.viewmodel.EventViewModel
import com.black.core.viewmodel.ViewModelEvent
import com.black.feature.dday.R
import com.black.feature.dday.data.DdayRepository
import com.black.feature.dday.data.usecase.LoadDdayItemsUseCase
import com.black.feature.dday.model.DdayStyleField
import com.black.feature.dday.widget.DdayWidgetRefresher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * [DdayScreen]의 상태·이벤트 관리 ViewModel
 *
 * 불러오기와 저장은 [mutex]로 차례대로 처리해, 저장 중에 불러오기가 옛 값을 읽어 화면을 되돌리지 않음.
 * 설정은 값이 바뀌면 바로 저장하고, 놓인 위젯은 화면을 떠날 때 [refreshWidget]으로 한 번 갱신함.
 */
@HiltViewModel
class DdayViewModel @Inject constructor(
    private val repository: DdayRepository,
    private val loadItems: LoadDdayItemsUseCase,
    private val refresher: DdayWidgetRefresher,
) : EventViewModel() {

    /** D-Day 화면 일회성 이벤트 */
    sealed class DdayEvent : ViewModelEvent

    /** 문자열 리소스 토스트 표시 */
    data class EventShowToast(@StringRes val messageResId: Int) : DdayEvent()

    private val mutableUiState = MutableStateFlow(DdayUiState())
    val uiState: StateFlow<DdayUiState> = mutableUiState.asStateFlow()

    /** 불러오기와 저장을 차례대로 처리하는 잠금 */
    private val mutex = Mutex()

    /** 권한·캘린더 목록·스타일·미리보기를 다시 읽음 */
    fun refresh() {
        launch {
            mutex.withLock {
                val settings = loadItems.loadWithCalendars()
                val excludedIds = removeMissingExcludedCalendars(settings.calendars)
                val style = repository.getStyle()
                mutableUiState.update {
                    it.copy(
                        loaded = true,
                        calendars = settings.calendars.orEmpty().map { calendar ->
                            DdayCalendarOption(calendar, calendar.id !in excludedIds)
                        },
                        style = style,
                        preview = settings.preview,
                    )
                }
            }
        }
    }

    /** [calendarId] 캘린더의 일정을 위젯에 올리거나 뺌 */
    fun setCalendarIncluded(calendarId: Long, included: Boolean) {
        launch {
            mutex.withLock {
                val result = repository.setCalendarExcluded(calendarId, !included)
                if (result.isFailure) {
                    sendEvent(EventShowToast(R.string.dday_save_failed))
                    return@withLock
                }
                val preview = loadItems.load()
                mutableUiState.update { state ->
                    state.copy(
                        calendars = state.calendars.map { option ->
                            if (option.calendar.id == calendarId) option.copy(included = included) else option
                        },
                        preview = preview,
                    )
                }
            }
        }
    }

    /** [field] 값을 [delta]만큼 바꿔 저장, 범위 끝이면 아무것도 하지 않음 */
    fun adjustStyle(field: DdayStyleField, delta: Int) {
        launch {
            mutex.withLock {
                val previous = mutableUiState.value.style
                val next = previous.with(field, previous[field] + delta)
                if (next == previous) {
                    return@withLock
                }
                mutableUiState.update { it.copy(style = next) }
                if (repository.saveStyle(next).isFailure) {
                    mutableUiState.update { it.copy(style = previous) }
                    sendEvent(EventShowToast(R.string.dday_save_failed))
                }
            }
        }
    }

    /**
     * 바뀐 설정과 권한을 놓인 위젯에 반영
     *
     * 설정 화면이 보이는 동안 홈 화면 위젯은 보이지 않으므로 값을 바꿀 때마다 갱신하지 않고, 화면을 떠날 때(`ON_STOP`) 한 번 부름.
     * 떠난 직후 ViewModel이 지워져도 갱신이 끝나도록 수신기에 갱신을 요청함.
     */
    fun refreshWidget() {
        refresher.requestRefresh()
    }

    /**
     * 제외 목록에서 기기에 없는 캘린더 id를 지우고 남은 제외 목록을 돌려줌
     *
     * [calendars]가 null(권한 없음·조회 실패)이면 사라진 캘린더를 가릴 수 없어 그대로 둠.
     * 지우기가 실패해도 다음 불러오기에서 다시 지우므로 결과는 보지 않음.
     */
    private suspend fun removeMissingExcludedCalendars(calendars: List<DeviceCalendar>?): Set<Long> {
        val excludedIds = repository.getExcludedCalendarIds()
        if (calendars == null) {
            return excludedIds
        }
        val existingIds = calendars.map { it.id }.toSet()
        if (existingIds.containsAll(excludedIds)) {
            return excludedIds
        }
        repository.retainExcludedCalendarIds(existingIds)
        return excludedIds intersect existingIds
    }
}
