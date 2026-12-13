package com.black.app.ui.main.tool

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.black.app.R
import com.black.app.ui.navigation.AppRoute
import com.black.core.util.AppPermission
import com.black.feature.pokerogue.R as PokeRogueR

/** 메인 도구 탭 묶음 */
enum class ToolGroup(@StringRes val titleResId: Int) {
    RECORD_ROUTINE(R.string.main_group_record_routine),
    QUICK_USE(R.string.main_group_quick_use),
    NOTIFICATION_PLAY(R.string.main_group_notification_play),
}

/**
 * 메인 도구 14개
 *
 * 선언 순서가 묶음 안 표시 순서.
 * @property route 행을 누르면 여는 화면
 */
enum class ToolKey(
    @StringRes val nameResId: Int,
    @DrawableRes val iconResId: Int,
    val group: ToolGroup,
    val route: AppRoute,
) {
    USAGE_TIMER(R.string.fragment_name_usage_timer, R.drawable.ic_timer, ToolGroup.RECORD_ROUTINE, AppRoute.UsageTimer),
    TODO(R.string.fragment_name_todo, R.drawable.ic_checklist, ToolGroup.RECORD_ROUTINE, AppRoute.Todo),
    DDAY(R.string.fragment_name_dday, R.drawable.ic_event, ToolGroup.RECORD_ROUTINE, AppRoute.Dday),
    USAGE_LOG(R.string.fragment_name_usage_log, R.drawable.ic_usage_log, ToolGroup.RECORD_ROUTINE, AppRoute.UsageLog),
    SLEEP_ROUTINE(R.string.fragment_name_sleep_routine, R.drawable.ic_bedtime, ToolGroup.RECORD_ROUTINE, AppRoute.SleepRoutine),
    STUDY_POPUP(R.string.fragment_name_study_popup, R.drawable.ic_quiz, ToolGroup.RECORD_ROUTINE, AppRoute.StudyPopup),
    TEXT_EDITOR(R.string.fragment_name_text_editor, R.drawable.ic_editor, ToolGroup.QUICK_USE, AppRoute.TextEditor),
    CALCULATOR(R.string.fragment_name_calculator, R.drawable.ic_calculator, ToolGroup.QUICK_USE, AppRoute.Calculator),
    FLOATING_BUTTON(R.string.fragment_name_floating, R.drawable.ic_floating, ToolGroup.QUICK_USE, AppRoute.Floating),
    TV_REMOTE(R.string.fragment_name_tv_remote, R.drawable.ic_tv_remote, ToolGroup.QUICK_USE, AppRoute.TvRemote),
    BLACKOUT(R.string.fragment_name_black, R.drawable.ic_invisible, ToolGroup.QUICK_USE, AppRoute.Black),
    POKEROGUE(PokeRogueR.string.poke_rogue, PokeRogueR.drawable.ic_poke_rogue, ToolGroup.NOTIFICATION_PLAY, AppRoute.PokeRogue),
    APP_INSTALL_NOTIFICATION(
        R.string.fragment_name_app_install_notification,
        R.drawable.ic_app_install,
        ToolGroup.NOTIFICATION_PLAY,
        AppRoute.AppInstallNotification,
    ),
    CHIIKAWA_PLAYER(R.string.fragment_name_chiikawa_player, R.drawable.ic_play_circle, ToolGroup.NOTIFICATION_PLAY, AppRoute.ChiikawaPlayer),
}

/** 도구 상태 종류 */
enum class ToolState { NONE, OFF, ON, RUNNING, NEEDS_ACTION }

/** 도구 행 오른쪽 끝 */
sealed interface ToolTrailing {
    data class Switch(val checked: Boolean) : ToolTrailing

    /** 확인 필요 이유가 권한일 때 뒤집은 허용 버튼 */
    data class Allow(val permission: AppPermission) : ToolTrailing

    data object Chevron : ToolTrailing

    /**
     * 첫 상태를 받기 전 켜고 끄는 도구의 빈 스위치 자리
     *
     * 상태가 와서 스위치로 바뀌어도 행 끝 폭이 그대로이도록 스위치 크기만큼 비워 두고, 켜짐, 꺼짐 값은 보이지 않음.
     */
    data object SwitchPlaceholder : ToolTrailing
}

/**
 * 화면에서 stringResource로 푸는 문구
 *
 * 인자에 [ToolText]나 [ToolClockTime]을 넣으면 먼저 풀어 넣음.
 */
data class ToolText(@StringRes val resId: Int, val args: List<Any> = emptyList())

/**
 * 화면에서 기기 12·24시간 설정 형식으로 바꾸는 시각
 *
 * 형식이 기기 설정(Context)에 달려 있어 상태를 만드는 쪽은 시각 값만 넣고 문자열은 화면이 만듦.
 */
data class ToolClockTime(val millis: Long)

/** 진행 중 타일의 진행 정보 */
data class ToolProgress(
    val fraction: Float,
    val remainMinutes: Int,
    val startTime: ToolClockTime,
    val endTime: ToolClockTime,
)

/**
 * 도구 한 개의 메인 표시 상태
 *
 * @property summary 상태 글 조각(화면에서 " · "로 이어 붙임)
 * @property needsActionReason 확인 필요 이유(굵게 표시)
 */
data class ToolStatus(
    val tool: ToolKey,
    val state: ToolState = ToolState.NONE,
    val summary: List<ToolText> = emptyList(),
    val needsActionReason: ToolText? = null,
    val trailing: ToolTrailing = ToolTrailing.Chevron,
    val progress: ToolProgress? = null,
)

/** 요약 개수 */
data class MainToolCounts(val onCount: Int, val needsActionCount: Int) {
    companion object {
        fun from(statuses: Collection<ToolStatus>) = MainToolCounts(
            onCount = statuses.count { it.state == ToolState.ON || it.state == ToolState.RUNNING },
            needsActionCount = statuses.count { it.state == ToolState.NEEDS_ACTION },
        )
    }
}
