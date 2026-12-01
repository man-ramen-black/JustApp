package com.black.core.system

/**
 * 시스템 사용 통계 이벤트를 시간 순서대로 받아 앱이 화면에 보이던 구간으로 계산
 *
 * 작은 창(PiP)으로 줄인 앱은 일시 정지(PAUSED)만 남기고 정지(STOPPED)가 올 때까지 화면에 떠 있어,
 * 포그라운드 구간([AppUsageIntervalTracker])으로는 잡히지 않는 이 시간을 세기 위한 계산.
 * 액티비티 인스턴스 ID가 공개 API가 아니라 액티비티는 패키지와 클래스 이름 한 쌍으로 구분함.
 * - RESUMED·PAUSED: 그 액티비티 보임
 * - STOPPED: 그 액티비티 안 보임
 * - SCREEN_OFF·기기 종료·기기 시작: 모든 액티비티 안 보임. 기기 시작도 화면 꺼짐처럼 다뤄, 부팅 뒤 SCREEN_ON·UNLOCK 전까지는
 *   꺼진 상태로 봄
 * - SCREEN_OFF 뒤 SCREEN_ON·UNLOCK 전의 PAUSED: 무시. 화면이 꺼지며 앞 앱이 남기는 일시 정지라 보이는 구간을 다시 열면
 *   꺼진 시간이 보인 시간으로 잡힘. 잠금 해제 뒤 작은 창이 다시 남기는 PAUSED는 보임으로 셈.
 *
 * 패키지는 보이는 액티비티가 하나라도 있는 동안 보이는 것으로 보고, 0개에서 1개가 된 시각부터 1개에서 0개가 된 시각까지를
 * 구간으로 돌려줌. 같은 클래스 화면을 하나 더 열면 앞 화면의 STOPPED로 클래스 단위 보임이 끊겨 구간에 틈이 생기므로,
 * 호출자는 포그라운드 구간과 합쳐서 써야 함.
 * API 29 미만은 STOPPED 이벤트가 남지 않아 화면 꺼짐까지 보이는 것으로 계산됨.
 */
class AppVisibleIntervalTracker {

    /**
     * 보이는 중인 패키지의 보이기 시작한 시각과 보이는 액티비티
     *
     * @property pausedAtByClassName 보이는 액티비티 클래스 이름별 일시 정지 시각, 재개 상태면 null.
     */
    private class VisiblePackage(val start: Long, val pausedAtByClassName: MutableMap<String?, Long?>) {

        /** 보이는 액티비티가 모두 일시 정지 상태면 마지막 일시 정지 시각, 재개 상태가 하나라도 있으면 null */
        fun lastPausedAtIfAllPaused(): Long? {
            val pausedTimes = pausedAtByClassName.values
            if (pausedTimes.any { it == null }) {
                return null
            }
            return pausedTimes.filterNotNull().maxOrNull()
        }
    }

    /** 보이는 중인 패키지, 보이기 시작한 순서 유지 */
    private val visiblePackages = LinkedHashMap<String, VisiblePackage>()

    /** SCREEN_OFF 뒤 아직 SCREEN_ON·UNLOCK이 오지 않았는지 */
    private var screenOff = false

    /**
     * 이벤트 하나 반영
     *
     * @return 이 이벤트로 닫힌 패키지 보이는 구간, 없으면 빈 목록.
     */
    fun accept(event: RawUsageEvent): List<AppUsageInterval> {
        when (event.kind) {
            RawUsageEventKind.RESUMED, RawUsageEventKind.PAUSED -> {
                // 패키지 이름이 없는 이벤트와 화면이 꺼진 동안의 일시 정지 무시
                val packageName = event.packageName ?: return emptyList()
                if (event.kind == RawUsageEventKind.PAUSED && screenOff) {
                    return emptyList()
                }
                val visible = visiblePackages.getOrPut(packageName) { VisiblePackage(event.time, HashMap()) }
                visible.pausedAtByClassName[event.className] =
                    if (event.kind == RawUsageEventKind.PAUSED) event.time else null
            }
            RawUsageEventKind.STOPPED -> {
                // 마지막으로 보이던 액티비티가 정지하면 패키지 구간을 닫음
                val packageName = event.packageName ?: return emptyList()
                val visible = visiblePackages[packageName] ?: return emptyList()
                visible.pausedAtByClassName.remove(event.className)
                if (visible.pausedAtByClassName.isEmpty()) {
                    visiblePackages.remove(packageName)
                    return listOf(AppUsageInterval(packageName, visible.start, event.time))
                }
            }
            RawUsageEventKind.SCREEN_OFF, RawUsageEventKind.DEVICE_SHUTDOWN, RawUsageEventKind.DEVICE_STARTUP -> {
                screenOff = true
                return closeAll(event.time)
            }
            RawUsageEventKind.SCREEN_ON, RawUsageEventKind.UNLOCK -> screenOff = false
        }
        return emptyList()
    }

    /**
     * 아직 보이는 패키지를 모두 [end]에 닫고 비움
     *
     * @return 닫힌 구간, 보이는 순서대로.
     */
    fun closeAll(end: Long): List<AppUsageInterval> {
        val closed = visiblePackages.map { (packageName, visible) -> AppUsageInterval(packageName, visible.start, end) }
        visiblePackages.clear()
        return closed
    }

    /**
     * 조회 끝까지 보이는 패키지를 닫고 비움
     *
     * 보이는 액티비티가 모두 일시 정지 상태이고 마지막 일시 정지가 [end]보다 [LEAVING_STOP_DELAY_MILLIS] 이내면, 작은 창이 아니라
     * 조회 직전에 떠나 정지가 아직 기록되지 않은 앱으로 보고 그 일시 정지 시각에 닫음. 그 밖에는 [end]에 닫음.
     *
     * @return 닫힌 구간, 보이는 순서대로.
     */
    fun closeAtQueryEnd(end: Long): List<AppUsageInterval> {
        val closed = visiblePackages.map { (packageName, visible) ->
            val lastPausedAt = visible.lastPausedAtIfAllPaused()
            val closeTime = if (lastPausedAt != null && end - lastPausedAt <= LEAVING_STOP_DELAY_MILLIS) lastPausedAt else end
            AppUsageInterval(packageName, visible.start, closeTime)
        }
        visiblePackages.clear()
        return closed
    }

    companion object {
        /**
         * 떠난 앱의 일시 정지 뒤 정지가 기록되기까지 기다리는 최대 시간
         *
         * S24 실측(설계 문서 7.1)에서 앱을 떠나면 일시 정지 뒤 1초 안에 정지가 오고, 작은 창은 정지 없이 일시 정지로 남음.
         * 앱을 떠나 바로 이 조회를 하는 경우 사이에 이 앱의 실행 시간이 끼므로 실측보다 넉넉하게 잡고, 대신 작은 창으로 줄인 지
         * 이 시간이 안 된 앱은 조회 시점에 진행 중으로 표시되지 않음.
         */
        const val LEAVING_STOP_DELAY_MILLIS = 5000L
    }
}
