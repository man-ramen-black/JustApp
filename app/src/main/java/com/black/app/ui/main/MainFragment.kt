package com.black.app.ui.main

import androidx.compose.ui.platform.ViewCompositionStrategy
import com.black.app.R
import com.black.app.databinding.FragmentMainBinding
import com.black.app.deeplink.DeeplinkManager
import com.black.app.ui.navigation.AppNavigator
import com.black.app.ui.navigation.AppRoute
import com.black.app.ui.navigation.applyDefaultNavOptions
import com.black.core.component.BaseFragment
import com.black.core.ui.theme.BlackTheme
import com.black.feature.pokerogue.ui.PokeRogueScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.black.feature.pokerogue.R as PokeRogueR

@AndroidEntryPoint
class MainFragment : BaseFragment<FragmentMainBinding>() {

    // static list이고, 리소스 디펜던시가 있기 때문에 View에서 관리
    private val itemList by lazy {
        listOf(
            MainItem(
                getString(R.string.fragment_name_usage_timer),
                R.drawable.ic_timer,
            ) { navigateByActivity(AppRoute.UsageTimer) },
            MainItem(
                getString(R.string.fragment_name_text_editor),
                R.drawable.ic_editor,
            ) { navigateByActivity(AppRoute.TextEditor) },
            MainItem(
                getString(R.string.fragment_name_todo),
                R.drawable.ic_checklist,
            ) { navigateByActivity(AppRoute.Todo) },
            MainItem(
                getString(R.string.fragment_name_dday),
                R.drawable.ic_event,
            ) { navigateByActivity(AppRoute.Dday) },
            MainItem(
                getString(R.string.fragment_name_calculator),
                R.drawable.ic_calculator,
            ) { navigateByActivity(AppRoute.Calculator) },
            /** [PokeRogueScreen] */
            MainItem(
                getString(PokeRogueR.string.poke_rogue),
                PokeRogueR.drawable.ic_poke_rogue,
            ) { navigateByActivity(AppRoute.PokeRogue) },
            MainItem(
                getString(R.string.fragment_name_floating),
                R.drawable.ic_floating,
            ) { navigateByActivity(AppRoute.Floating) },
            MainItem(
                getString(R.string.fragment_name_app_install_notification),
                R.drawable.ic_app_install,
            ) { navigateByActivity(AppRoute.AppInstallNotification) },
            MainItem(
                getString(R.string.fragment_name_usage_log),
                R.drawable.ic_usage_log,
            ) { navigateByActivity(AppRoute.UsageLog) },
            MainItem(
                getString(R.string.fragment_name_sleep_routine),
                R.drawable.ic_bedtime,
            ) { navigateByActivity(AppRoute.SleepRoutine) },
            MainItem(
                getString(R.string.fragment_name_chiikawa_player),
                R.drawable.ic_play_circle,
            ) { navigateByActivity(AppRoute.ChiikawaPlayer) },
            MainItem(
                getString(R.string.fragment_name_tv_remote),
                R.drawable.ic_tv_remote,
            ) { navigateByActivity(AppRoute.TvRemote) },
            MainItem(
                getString(R.string.fragment_name_study_popup),
                R.drawable.ic_quiz,
            ) { navigateByActivity(AppRoute.StudyPopup) },
            MainItem(
                getString(R.string.fragment_name_black),
                R.drawable.ic_invisible,
            ) { navigateByActivity(AppRoute.Black) },
        )
    }

    @Inject
    lateinit var deeplinkManager: DeeplinkManager

    @Inject
    lateinit var appNavigator: AppNavigator

    override val layoutResId: Int = R.layout.fragment_main

    override fun onBindVariable(binding: FragmentMainBinding) {
        // ViewModel 생략
        binding.composeView.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                BlackTheme {
                    MainScreen(itemList)
                }
            }
        }
    }

    /** 루트 Compose NavController를 통한 화면 이동 */
    private fun navigateByActivity(route: AppRoute) {
        appNavigator.navigateSafely(route) { applyDefaultNavOptions() }
    }
}
