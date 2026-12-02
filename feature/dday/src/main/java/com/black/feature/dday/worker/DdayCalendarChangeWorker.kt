package com.black.feature.dday.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.black.core.util.Log
import com.black.core.util.runSuspendCatching
import com.black.feature.dday.widget.DdayWidgetRefresher

/**
 * 캘린더 변경 뒤 D-Day 위젯을 갱신하고 다음 변경 감시와 자정 알람을 거는 작업
 *
 * 콘텐츠 URI 트리거 작업은 한 번 실행되면 끝나므로 직접 다시 걸어야 하며, 자신과 다른 이름으로 걸어 갱신 도중 생긴 변경도 관찰함
 * ([DdayWidgetRefresher.continueCalendarWatch]).
 * 자신의 이름은 예약 때 붙인 태그로 알며, 이름 태그가 없는 작업(앱 업데이트 전에 걸린 감시)은 첫 이름으로 걸린 것으로 봄.
 * `TodoSyncWorker`처럼 `@HiltWorker`가 아니어서 앱의 `HiltWorkerFactory`가 기본 팩토리 생성자로 넘김.
 */
class DdayCalendarChangeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val workNames = DdayWidgetRefresher.CALENDAR_CHANGE_WORK_NAMES
        val runningWorkName = workNames.firstOrNull { it in tags } ?: workNames.first()
        runSuspendCatching { DdayWidgetRefresher(applicationContext).refreshAndReschedule(runningWorkName) }.onFailure {
            Log.w("[DdayCalendarChangeWorker] 위젯 갱신 실패: ${it::class.java.simpleName}")
        }
        return Result.success()
    }
}
