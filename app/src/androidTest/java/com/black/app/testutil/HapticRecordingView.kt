package com.black.app.testutil

import android.content.Context
import android.view.View

/**
 * performHapticFeedback 호출을 기록하는 View
 *
 * 진동 모터가 없는 기기(태블릿)에서도 어떤 진동을 요청했는지 검증하기 위함.
 * 호출은 메인 스레드에서 기록하므로 composeRule.waitForIdle 뒤에 [feedbacks]를 읽음.
 */
class HapticRecordingView(context: Context) : View(context) {
    /** 요청받은 HapticFeedbackConstants 값, 요청 순서대로 */
    val feedbacks = mutableListOf<Int>()

    override fun performHapticFeedback(feedbackConstant: Int): Boolean {
        feedbacks += feedbackConstant
        return true
    }
}
