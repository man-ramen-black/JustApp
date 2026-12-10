package com.black.feature.chiikawaplayer.ui

import android.content.Context
import com.black.core.util.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * [ChiikawaPlayerScreen]이 쓰는 기기 기능: 알림 접근 허용 여부 조회
 *
 * ViewModel에 주입하기 위한 얇은 래퍼
 */
class ChiikawaPlayerSystemControl @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** YouTube 재생 위치를 읽는 미디어 세션 접근에 필요한 알림 접근 허용 여부 */
    fun isNotificationListenerEnabled(): Boolean = PermissionHelper.isNotificationListenerEnabled(context)
}
