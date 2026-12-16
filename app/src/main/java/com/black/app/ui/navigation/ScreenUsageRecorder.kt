package com.black.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import com.black.core.data.featureusage.FeatureUsageKind
import com.black.core.data.featureusage.FeatureUsageRepository

/**
 * 내비게이션 목적지가 바뀔 때마다 화면 진입을 기능 사용 기록에 남김
 *
 * 화면 회전 등으로 이 효과가 다시 시작되면 현재 목적지를 다시 받으므로, 마지막으로 남긴 백 스택 항목 id를 저장해 두고
 * 같은 항목이면 남기지 않음. 도구 화면에서 돌아와 메인 항목이 다시 맨 위가 되면 id가 바뀐 것이라 메인 진입으로 남김.
 */
@Composable
fun RecordScreenViews(
    navController: NavHostController,
    featureUsageRepository: FeatureUsageRepository,
) {
    var lastRecordedEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            val route = entry.destination.route ?: return@collect
            if (entry.id != lastRecordedEntryId) {
                lastRecordedEntryId = entry.id
                featureUsageRepository.record(FeatureUsageKind.SCREEN, screenNameOf(route))
            }
        }
    }
}
