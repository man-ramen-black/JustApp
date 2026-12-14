package com.black.app.ui.main.records

import com.black.app.ui.main.tool.ToolKey
import com.black.app.ui.main.tool.ToolText
import com.black.feature.usagelog.ui.UsageLogRecordItem

/** 메인 기록 탭 상태 */
data class RecordsUiState(
    val usage: UsageSection = UsageSection.Loading,
    val syncs: List<SyncItem> = emptyList(),
    val deviceLog: DeviceLogSection = DeviceLogSection.Loading,
    val toolOpens: ToolOpenSection = ToolOpenSection.Loading,
)

/** 기록 탭 자주 연 도구 섹션의 조회 기간(일) */
const val TOOL_OPEN_PERIOD_DAYS = 30

/** 기록 탭 자주 연 도구 섹션에 보여 줄 최대 도구 수 */
const val TOOL_OPEN_LIMIT = 5

/** 기록 탭의 자주 연 도구 섹션 */
sealed interface ToolOpenSection {
    /** 첫 조회 중 */
    data object Loading : ToolOpenSection

    /** 기능 사용 기록 조회가 예외로 실패(다음 refresh에서 다시 조회) */
    data object Failed : ToolOpenSection

    /**
     * 조회 기간 안 화면 진입 횟수가 많은 도구
     *
     * @property items 횟수 내림차순 최대 [TOOL_OPEN_LIMIT]개, 연 도구가 없으면 빈 목록
     */
    data class Loaded(val items: List<ToolOpenItem>) : ToolOpenSection
}

/** 도구 한 개의 조회 기간 안 화면 진입 횟수 */
data class ToolOpenItem(val tool: ToolKey, val count: Int)

/** 기록 탭의 앱 사용 시간 섹션 */
sealed interface UsageSection {
    /** 첫 조회 중 */
    data object Loading : UsageSection

    /**
     * 사용 정보 접근이 없어 사용 기록을 읽지 못함
     *
     * @property targetAppCount 앱 사용 타이머 대상 앱 수
     */
    data class NoPermission(val targetAppCount: Int) : UsageSection

    /** 앱 사용 타이머 대상 앱이 없음 */
    data object NoTargetApps : UsageSection

    /**
     * 대상 앱 목록 읽기, 사용 기록 조회, 앱 이름 조회 중 예외로 실패
     *
     * 다음 refresh에서 이 섹션만 다시 조회.
     *
     * @property targetAppCount 앱 사용 타이머 대상 앱 수, 대상 앱 목록부터 읽지 못했으면 null
     */
    data class Failed(val targetAppCount: Int?) : UsageSection

    /**
     * 대상 앱별 최근 사용 시간
     *
     * 합계 문구는 `formatUsageMinutes(resources, totalMinutes, hasSessions)`로 만듦.
     *
     * @property totalMinutes 앱별 분의 합
     * @property apps 대상 앱 전부, 사용 시간 내림차순
     */
    data class Loaded(val totalMinutes: Int, val apps: List<AppUsageItem>) : UsageSection {
        /** 앱 사용 타이머 대상 앱 수 */
        val targetAppCount: Int get() = apps.size

        /** 사용 구간이 있는 앱이 하나라도 있는지(합계 0분이 1분 미만 사용인지 사용 없음인지 가름) */
        val hasSessions: Boolean get() = apps.any { it.hasSessions }
    }
}

/**
 * 대상 앱 한 개의 최근 사용 시간
 *
 * 문구는 앱 사용 타이머 화면처럼 `formatUsageMinutes(resources, minutes, hasSessions)`로 만듦.
 *
 * @property minutes 분 단위로 내린 사용 시간
 * @property hasSessions 사용 구간이 있는지(0분이면 1분 미만 사용인지 사용 없음인지 가름)
 */
data class AppUsageItem(val appName: String, val minutes: Int, val hasSessions: Boolean)

/**
 * 동기화, 전송 마지막 결과 한 행
 *
 * @property timeText 마지막 시도 시각 문구(마지막 동기화 시각, 마지막 전송 시각처럼 도구마다 다른 말, 시각은 화면이 기기 12·24시간 설정 형식으로 바꿈)
 * @property relativeText 마지막 시도의 상대 시각(방금, N분 전). 1시간 이상 지났으면 [timeText]의 시각과 겹치므로 null
 * @property detail 미전송 건수 같은 덧붙임
 */
data class SyncItem(
    val tool: ToolKey,
    val timeText: ToolText,
    val relativeText: ToolText?,
    val success: Boolean,
    val detail: ToolText? = null,
)

/** 기록 탭의 최근 기기 기록 섹션 */
sealed interface DeviceLogSection {
    /** 첫 조회 중(수집 꺼짐 문구가 잠깐 보이지 않도록 따로 둠) */
    data object Loading : DeviceLogSection

    /** 기기 사용 기록 수집이 꺼져 있음 */
    data object Off : DeviceLogSection

    /** 최근 기록의 날짜별 묶음(최신 날짜부터) */
    data class On(val days: List<DeviceLogDay>) : DeviceLogSection

    /**
     * 수집은 켜져 있지만 최근 기록 조회가 예외로 실패
     *
     * 조회에 성공했지만 기록이 없는 [On]의 빈 목록과 구분하고, 다음 refresh에서 다시 조회.
     */
    data object Failed : DeviceLogSection
}

/**
 * 같은 날짜의 최근 기기 기록
 *
 * @property label 오늘, 어제 또는 MM.dd
 * @property items 그 날짜의 기록, 최신 순
 */
data class DeviceLogDay(val label: ToolText, val items: List<UsageLogRecordItem>)
