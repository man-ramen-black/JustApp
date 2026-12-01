package com.black.core.system

/** 사용 이벤트를 기간 안 앱별 사용 구간으로 계산 */
object AppUsageTimeCalculator {

    /**
     * 결과에 남기는 사용 구간의 최소 길이
     *
     * 최근 앱 화면·자동화 앱의 중간 화면처럼 다른 앱으로 넘어가는 길에 잠깐 뜨는 화면이 1초 미만 구간을 대량으로 만들어,
     * 사용으로 볼 수 없는 이 구간은 셈에서 뺌.
     */
    const val MIN_SESSION_MILLIS = 1000L

    /**
     * [begin]~[end] 안 [packageNames] 앱별 사용 구간(시작 오름차순)
     *
     * 앞 구간 끝과 다음 구간 시작의 차이가 [mergeGapMillis] 이하이고 그 사이(양 끝 포함)에 화면이 꺼져 있던 때가 없으면
     * 같은 앱의 두 구간을 이탈 시간까지 포함해 하나로 합침. [mergeGapMillis]가 0이면 합치지 않음.
     * 화면이 꺼져 있던 때는 SCREEN_OFF부터 다음 SCREEN_ON·UNLOCK까지라, 앞 구간이 화면이 꺼진 동안 끝났어도 합치지 않음.
     * 기기 종료·시작도 화면 꺼짐처럼 그때를 시작하거나 이어 가고 끝내지 않으므로, 종료 이벤트가 없어도 재부팅을 건너 합치지 않음.
     * 그 사이에 [packageNames]의 다른 앱이 포그라운드였어도 합치지 않음. 요청한 앱 둘을 번갈아 쓸 때 서로의 시간이 이탈로 합쳐져
     * 두 앱 모두 전체 경과 시간이 되는 것을 막기 위함이고, 요청하지 않은 앱(홈 화면 등)에 잠깐 다녀온 시간은 합침.
     * [events]는 [begin]보다 앞서 시작한 구간을 경계부터 세도록 기간보다 앞에서 조회한 이벤트여도 됨.
     * 합친 구간을 기간으로 자른 뒤 [MIN_SESSION_MILLIS]보다 짧은 구간은 뺌.
     * 요청한 앱은 사용 기록이 없어도 빈 목록으로 결과에 포함.
     *
     * [includeVisible]이면 포그라운드 구간에 [AppVisibleIntervalTracker]의 보이는 구간을 더해, 작은 창·분할 화면처럼
     * 앞에 있지 않아도 화면에 떠 있던 시간도 셈. 두 구간을 합집합으로 합치는 이유는 같은 클래스 화면을 하나 더 열면
     * 앞 화면의 정지로 보이는 구간에 틈이 생기고, 그 틈은 포그라운드 구간이 덮기 때문.
     * 겹치거나 맞닿은 구간은 화면 꺼짐과 상관없이 하나로 합침. 조회 직전에 떠나 정지가 아직 없는 앱의 보이는 구간은
     * [AppVisibleIntervalTracker.closeAtQueryEnd]가 일시 정지 시각에 닫아 진행 중으로 표시하지 않음.
     */
    fun usageSessions(
        events: List<RawUsageEvent>,
        begin: Long,
        end: Long,
        packageNames: Collection<String>,
        mergeGapMillis: Long,
        includeVisible: Boolean = false,
    ): Map<String, List<AppUsageSession>> {
        // 이벤트로 포그라운드 구간, 보이는 구간, 화면이 꺼져 있던 때 수집
        val tracker = AppUsageIntervalTracker()
        val visibleTracker = if (includeVisible) AppVisibleIntervalTracker() else null
        val foregroundIntervals = ArrayList<AppUsageInterval>()
        val visibleIntervals = ArrayList<AppUsageInterval>()
        val screenOffPeriods = ArrayList<LongRange>()
        var screenOffStart: Long? = null
        for (event in events) {
            when (event.kind) {
                // 연달아 온 화면 꺼짐은 처음 꺼진 시각부터 셈
                RawUsageEventKind.SCREEN_OFF, RawUsageEventKind.DEVICE_SHUTDOWN, RawUsageEventKind.DEVICE_STARTUP ->
                    screenOffStart = screenOffStart ?: event.time
                RawUsageEventKind.SCREEN_ON, RawUsageEventKind.UNLOCK -> screenOffStart?.let { start ->
                    screenOffPeriods.add(start..event.time)
                    screenOffStart = null
                }
                RawUsageEventKind.RESUMED, RawUsageEventKind.PAUSED, RawUsageEventKind.STOPPED -> Unit
            }
            tracker.accept(event)?.let { foregroundIntervals.add(it) }
            visibleTracker?.let { visibleIntervals.addAll(it.accept(event)) }
        }
        screenOffStart?.let { start -> screenOffPeriods.add(start..Long.MAX_VALUE) }
        tracker.closeOpenSession(end)?.let { foregroundIntervals.add(it) }
        visibleTracker?.let { visibleIntervals.addAll(it.closeAtQueryEnd(end)) }
        val intervals = foregroundIntervals + visibleIntervals

        // 요청한 앱마다 겹친 구간과 짧은 이탈을 합치고 기간으로 잘라 구간으로 변환
        val result = LinkedHashMap<String, List<AppUsageSession>>()
        for (packageName in packageNames) {
            val otherForegroundIntervals = foregroundIntervals.filter {
                it.packageName != packageName && it.packageName in packageNames
            }
            val merged = mergeIntervals(
                intervals.filter { it.packageName == packageName }.sortedBy { it.start },
                GapBlockers(screenOffPeriods, otherForegroundIntervals),
                mergeGapMillis,
            )
            result[packageName] = merged.mapNotNull { it.toSession(begin, end) }
        }
        return result
    }

    /**
     * 합친 구간을 [periodBegin]~[periodEnd]로 잘라 구간 한 건으로 변환, [MIN_SESSION_MILLIS]보다 짧으면 null
     *
     * 조회 끝에 열려 있던 구간은 트래커가 [periodEnd]에 닫으므로 끝이 [periodEnd] 이상이면 진행 중으로 표시.
     */
    private fun AppUsageInterval.toSession(periodBegin: Long, periodEnd: Long): AppUsageSession? {
        val clippedStart = maxOf(periodBegin, start)
        val clippedEnd = minOf(periodEnd, end)
        if (clippedEnd - clippedStart < MIN_SESSION_MILLIS) {
            return null
        }
        return AppUsageSession(
            start = clippedStart,
            end = clippedEnd,
            startsBeforePeriod = start < periodBegin,
            inProgress = end >= periodEnd,
        )
    }

    /**
     * 시작 순으로 정렬된 같은 앱 구간을 겹침과 짧은 이탈 기준으로 합침
     *
     * 겹치거나 맞닿은 구간은 늘 합침. 포그라운드 구간끼리는 겹치지 않아 보이는 구간을 넣었을 때만 생김.
     */
    private fun mergeIntervals(
        sorted: List<AppUsageInterval>,
        gapBlockers: GapBlockers,
        mergeGapMillis: Long,
    ): List<AppUsageInterval> {
        val merged = ArrayList<AppUsageInterval>()
        for (interval in sorted) {
            val previous = merged.lastOrNull()
            if (previous != null &&
                (interval.start <= previous.end || bridgesGap(previous.end, interval.start, gapBlockers, mergeGapMillis))
            ) {
                merged[merged.lastIndex] = previous.copy(end = maxOf(previous.end, interval.end))
            } else {
                merged.add(interval)
            }
        }
        return merged
    }

    /** [gapStart]~[gapEnd] 틈이 [mergeGapMillis] 이하이고 [gapBlockers]와 겹치지 않아 이어 붙일 수 있는지 */
    private fun bridgesGap(gapStart: Long, gapEnd: Long, gapBlockers: GapBlockers, mergeGapMillis: Long): Boolean {
        if (mergeGapMillis <= 0 || gapEnd - gapStart > mergeGapMillis) {
            return false
        }
        if (gapBlockers.screenOffPeriods.any { it.first <= gapEnd && it.last >= gapStart }) {
            return false
        }
        // 다른 앱 구간이 틈 경계에 맞닿기만 한 것은 겹침으로 보지 않음
        return gapBlockers.otherForegroundIntervals.none { it.start < gapEnd && it.end > gapStart }
    }

    /**
     * 짧은 이탈로 합치지 않는 틈의 기준
     *
     * @property screenOffPeriods 화면이 꺼져 있던 때(양 끝 포함), 다시 켜지지 않았으면 끝이 [Long.MAX_VALUE]
     * @property otherForegroundIntervals 요청한 다른 앱의 포그라운드 구간
     */
    private class GapBlockers(
        val screenOffPeriods: List<LongRange>,
        val otherForegroundIntervals: List<AppUsageInterval>,
    )
}
