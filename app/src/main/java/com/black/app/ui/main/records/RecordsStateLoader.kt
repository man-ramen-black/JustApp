package com.black.app.ui.main.records

import com.black.app.R
import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolText
import com.black.app.ui.main.tool.clockText
import com.black.app.ui.main.tool.recentRelativeTimeText
import com.black.app.ui.navigation.screenName
import com.black.core.data.featureusage.FeatureUsageKind
import com.black.core.data.featureusage.FeatureUsageRepository
import com.black.core.system.AppUsageTimeRepository
import com.black.core.system.RecentAppUsage
import com.black.core.util.InstalledAppResolver
import com.black.core.util.Log
import com.black.core.util.UsageAccessStatus
import com.black.core.util.runSuspendCatching
import com.black.feature.todo.data.TodoSettingsRepository
import com.black.feature.todo.model.TodoConnection
import com.black.feature.todo.model.TodoSyncState
import com.black.feature.todo.model.TodoSyncStatus
import com.black.feature.usagelog.data.UsageLogRepository
import com.black.feature.usagelog.data.UsageLogSettingsRepository
import com.black.feature.usagelog.model.LastSendResult
import com.black.feature.usagelog.model.StoredUsageLogRecord
import com.black.feature.usagelog.ui.UsageLogRecordItem
import com.black.feature.usagelog.ui.UsageLogRecordItemMapper
import com.black.feature.usagetimer.data.UsageTimerRepository
import com.black.feature.usagetimer.overlay.UsageTimerGlobal
import com.black.feature.usagetimer.ui.buildAppUsageDisplay
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.time.Duration.Companion.days

/**
 * 메인 기록 탭 상태 만들기
 *
 * 앱 사용 시간은 사용 정보 접근 판정과 suspend 조회라 [state]의 refresh마다 다시 읽고, 동기화 결과와 최근 기기 기록은
 * 저장소 Flow를 이어서 받음. 상대 시각(N분 전)과 날짜 머리(오늘, 어제)는 값이 바뀔 때마다 그 순간의 [clock]으로 계산하고
 * refresh는 다시 계산하라는 신호로만 씀(refresh 때 읽은 시각을 쓰면 화면을 켠 채 자정을 넘긴 뒤 새 기록이 와도 날짜 머리가 틀림).
 * 섹션마다 조회 실패를 따로 처리해 한 섹션의 실패가 탭 전체를 막지 않음.
 * 주 생성자는 테스트용이고 운영 코드는 [Inject] 보조 생성자를 씀.
 *
 * @param ioDispatcher 앱 사용 시간 섹션 조회(사용 정보 접근 판정, 사용 기록 조회, PackageManager 앱 이름 조회)와 최근 기기 기록 변환을 실행할 디스패처
 * @param clock 상대 시각과 날짜 머리 계산용 현재 시각
 */
class RecordsStateLoader(
    private val usageTimerRepository: UsageTimerRepository,
    private val appUsageTimeRepository: AppUsageTimeRepository,
    private val usageAccessStatus: UsageAccessStatus,
    private val installedAppResolver: InstalledAppResolver,
    private val todoSettingsRepository: TodoSettingsRepository,
    private val usageLogSettingsRepository: UsageLogSettingsRepository,
    private val usageLogRepository: UsageLogRepository,
    private val recordItemMapper: UsageLogRecordItemMapper,
    private val featureUsageRepository: FeatureUsageRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
) {
    @Inject
    constructor(
        usageTimerRepository: UsageTimerRepository,
        appUsageTimeRepository: AppUsageTimeRepository,
        usageAccessStatus: UsageAccessStatus,
        installedAppResolver: InstalledAppResolver,
        todoSettingsRepository: TodoSettingsRepository,
        usageLogSettingsRepository: UsageLogSettingsRepository,
        usageLogRepository: UsageLogRepository,
        recordItemMapper: UsageLogRecordItemMapper,
        featureUsageRepository: FeatureUsageRepository,
    ) : this(
        usageTimerRepository,
        appUsageTimeRepository,
        usageAccessStatus,
        installedAppResolver,
        todoSettingsRepository,
        usageLogSettingsRepository,
        usageLogRepository,
        recordItemMapper,
        featureUsageRepository,
        Dispatchers.IO,
        System::currentTimeMillis,
    )

    /**
     * 기록 탭 상태
     *
     * [refresh]는 섹션마다 따로 구독하므로 호출자가 `MutableSharedFlow(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)`를
     * 넘김(마지막 신호를 늦게 구독한 섹션에도 주고, 앱 사용 시간 조회가 느려도 신호를 보내는 쪽을 막지 않음).
     * 앱 사용 시간과 자주 연 도구는 새 refresh가 오면 진행 중인 옛 조회를 취소하고 다시 조회. 네 섹션이 모두 첫 값을 낸 뒤부터 내보냄.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun state(refresh: Flow<Unit>): Flow<RecordsUiState> = combine(
        // 사용 정보 접근 판정(AppOpsManager)과 앱 이름 조회가 블로킹 호출이라 섹션 조회 전체를 IO 디스패처에서 실행
        refresh.mapLatest { loadUsage() }.flowOn(ioDispatcher),
        syncItems(refresh),
        deviceLogSection(refresh),
        refresh.mapLatest { loadToolOpens() },
    ) { usage, syncs, deviceLog, toolOpens ->
        RecordsUiState(usage = usage, syncs = syncs, deviceLog = deviceLog, toolOpens = toolOpens)
    }

    /**
     * 자주 연 도구 섹션 조회
     *
     * 도구 화면 진입 기록(라우트 화면 이름)을 세므로 고정 타일, 도구 행, 기록 탭, 알림 등 어디서 열었든 같이 셈.
     * 메인 화면처럼 도구가 아닌 화면은 뺌.
     */
    private suspend fun loadToolOpens(): ToolOpenSection {
        val since = clock() - TOOL_OPEN_PERIOD_DAYS.days.inWholeMilliseconds
        return runSuspendCatching {
            val toolsByScreen = ToolKey.entries.associateBy { it.route.screenName }
            val items = featureUsageRepository.counts(FeatureUsageKind.SCREEN, since)
                .mapNotNull { count -> toolsByScreen[count.name]?.let { tool -> ToolOpenItem(tool, count.count) } }
                .take(TOOL_OPEN_LIMIT)
            ToolOpenSection.Loaded(items)
        }.getOrElse { failure ->
            Log.w("[RecordsStateLoader] 자주 연 도구 조회 실패: ${failure::class.java.simpleName}")
            ToolOpenSection.Failed
        }
    }

    /**
     * 앱 사용 시간 섹션 조회
     *
     * 대상 앱이 없으면 권한을 허용해도 보여 줄 앱이 없으므로 사용 정보 접근과 상관없이 [UsageSection.NoTargetApps].
     * 조회 기간과 구간 이어 붙이기 간격은 앱 사용 타이머 화면과 같은 값을 씀.
     */
    private suspend fun loadUsage(): UsageSection {
        val packageNames = runSuspendCatching { usageTimerRepository.getSelectedApps() }.getOrElse { failure ->
            Log.w("[RecordsStateLoader] 앱 사용 타이머 대상 앱 조회 실패: ${failure::class.java.simpleName}")
            return UsageSection.Failed(targetAppCount = null)
        }
        if (packageNames.isEmpty()) {
            return UsageSection.NoTargetApps
        }
        return runSuspendCatching {
            if (!usageAccessStatus.isUsageAccessGranted()) {
                UsageSection.NoPermission(packageNames.size)
            } else {
                appUsageTimeRepository.getRecentUsageSessions(
                    packageNames,
                    UsageTimerGlobal.RECENT_USAGE_PERIOD,
                    UsageTimerGlobal.SESSION_GRACE_MILLIS,
                )?.let { usage -> loadedUsage(packageNames, usage) } ?: UsageSection.NoPermission(packageNames.size)
            }
        }.getOrElse { failure ->
            Log.w("[RecordsStateLoader] 앱 사용 시간 조회 실패: ${failure::class.java.simpleName}")
            UsageSection.Failed(packageNames.size)
        }
    }

    /**
     * 대상 앱별 사용 분과 합계
     *
     * 앱별 분은 앱 사용 타이머 화면의 앱 타일과 같은 [buildAppUsageDisplay] 합계(분 단위로 내린 줄 시간의 합)이고,
     * 합계는 화면의 앱별 분과 어긋나지 않도록 앱별 분의 합.
     */
    private fun loadedUsage(packageNames: List<String>, usage: RecentAppUsage): UsageSection.Loaded {
        val apps = packageNames.map { packageName ->
            val display = buildAppUsageDisplay(usage.sessions[packageName].orEmpty(), usage.queriedAtMillis)
            AppUsageItem(
                appName = installedAppResolver.resolveLabel(packageName),
                minutes = display.totalMinutes.toInt(),
                hasSessions = display.hasSessions,
            )
        }.sortedByDescending { it.minutes }
        return UsageSection.Loaded(totalMinutes = apps.sumOf { it.minutes }, apps = apps)
    }

    /** 동기화와 전송 행(Todo, 기기 사용 기록 순) */
    private fun syncItems(refresh: Flow<Unit>): Flow<List<SyncItem>> = combine(
        todoSettingsRepository.connection,
        todoSettingsRepository.lastSync,
        usageLogSettingsRepository.lastSendResult,
        unsentCount(),
        refresh,
    ) { connection, lastSync, lastSend, unsentCount, _ ->
        val nowMillis = clock()
        listOfNotNull(
            todoSyncItem(connection, lastSync, nowMillis),
            usageLogSendItem(lastSend, unsentCount, nowMillis),
        )
    }

    /**
     * Todo 동기화 행
     *
     * 노션 연결이 없거나 동기화 결과가 없으면 null. 미설정 결과는 연결 전 시도라 지금 연결과 무관해 null.
     */
    private fun todoSyncItem(connection: TodoConnection, lastSync: TodoSyncState?, nowMillis: Long): SyncItem? {
        if (!connection.isConfigured || lastSync == null || lastSync.status == TodoSyncStatus.NOT_CONFIGURED) {
            return null
        }
        return SyncItem(
            tool = ToolKey.TODO,
            timeText = ToolText(R.string.main_records_todo_sync, listOf(clockText(lastSync.timeMillis))),
            relativeText = recentRelativeTimeText(lastSync.timeMillis, nowMillis),
            success = lastSync.status == TodoSyncStatus.SUCCESS,
        )
    }

    /** 기기 사용 기록 전송 행(전송한 적이 없으면 null, 미전송이 있을 때만 건수를 덧붙임) */
    private fun usageLogSendItem(lastSend: LastSendResult?, unsentCount: Int?, nowMillis: Long): SyncItem? {
        if (lastSend == null) {
            return null
        }
        return SyncItem(
            tool = ToolKey.USAGE_LOG,
            timeText = ToolText(R.string.main_records_usage_log_send, listOf(clockText(lastSend.time))),
            relativeText = recentRelativeTimeText(lastSend.time, nowMillis),
            success = lastSend.success,
            detail = unsentCount?.takeIf { it > 0 }?.let { ToolText(R.string.main_records_unsent, listOf(it)) },
        )
    }

    /** 미전송 기록 건수(조회에 실패하면 null이라 건수 없이 마지막 전송만 표시) */
    private fun unsentCount(): Flow<Int?> = usageLogRepository.unsentCount()
        .map<Int, Int?> { it }
        .catch { failure ->
            Log.w("[RecordsStateLoader] 미전송 건수 조회 실패: ${failure::class.java.simpleName}")
            emit(null)
        }

    /**
     * 최근 기기 기록 섹션
     *
     * 수집이 꺼져 있어도 기록 조회는 이어 받음(꺼진 동안은 기록이 늘지 않아 다시 변환할 일이 없음).
     * 수집이 켜져 있는데 기록 조회가 실패하면 기록 없음과 구분되도록 [DeviceLogSection.Failed].
     */
    private fun deviceLogSection(refresh: Flow<Unit>): Flow<DeviceLogSection> = combine(
        usageLogSettingsRepository.collectionEnabled,
        recentRecordItems(refresh),
        refresh,
    ) { enabled, items, _ ->
        when {
            !enabled -> DeviceLogSection.Off
            items == null -> DeviceLogSection.Failed
            else -> DeviceLogSection.On(groupByDay(items, clock()))
        }
    }

    /**
     * 최근 기록의 화면용 항목
     *
     * 조회에 실패하면 null을 내고, 예외로 끝난 저장소 Flow는 다시 받지 않으므로 실패 뒤 들어온 [refresh] 신호에서 다시 구독함.
     * 조회가 이어지는 동안의 refresh는 저장소 Flow가 바뀐 기록을 이미 주므로 다시 구독하지 않음.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun recentRecordItems(refresh: Flow<Unit>): Flow<List<UsageLogRecordItem>?> = flow {
        val failed = AtomicBoolean(false)
        // 첫 구독 신호 + 실패 뒤의 refresh 신호
        val subscribeSignals = merge(flowOf(Unit), refresh.filter { failed.get() })
        emitAll(
            subscribeSignals.flatMapLatest {
                failed.set(false)
                usageLogRepository.recentRecords(RECENT_RECORD_LIMIT)
                    .map<List<StoredUsageLogRecord>, List<UsageLogRecordItem>?> { records -> recordItemMapper.map(records) }
                    // 알림 제거 기록의 앱 이름 조회가 블로킹 호출이라 변환을 IO 디스패처에서 실행
                    .flowOn(ioDispatcher)
                    .catch { failure ->
                        Log.w("[RecordsStateLoader] 최근 기기 기록 조회 실패: ${failure::class.java.simpleName}")
                        failed.set(true)
                        emit(null)
                    }
            },
        )
    }

    /**
     * 최신 순 기록을 기기 기본 시간대의 날짜로 묶음
     *
     * 저장소가 최신 순으로 주므로 묶음도 최신 날짜부터, 묶음 안도 최신 순.
     */
    private fun groupByDay(items: List<UsageLogRecordItem>, nowMillis: Long): List<DeviceLogDay> {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return items.groupBy { Instant.ofEpochMilli(it.record.time).atZone(zone).toLocalDate() }
            .map { (date, dayItems) -> DeviceLogDay(label = dayLabel(date, today), items = dayItems) }
    }

    private fun dayLabel(date: LocalDate, today: LocalDate): ToolText = when (date) {
        today -> ToolText(R.string.main_records_today)
        today.minusDays(1) -> ToolText(R.string.main_records_yesterday)
        else -> ToolText(R.string.main_records_month_day, listOf(date.monthValue, date.dayOfMonth))
    }

    companion object {
        /** 기록 탭에 보여 줄 최근 기기 기록 건수 */
        const val RECENT_RECORD_LIMIT = 30
    }
}
