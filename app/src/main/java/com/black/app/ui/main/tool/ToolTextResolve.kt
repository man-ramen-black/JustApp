package com.black.app.ui.main.tool

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.util.Date

/**
 * 화면에 보일 문구
 *
 * 인자 안의 [ToolText]를 먼저 풀어 넣고(확인 필요 이유 "%1$s 허용 필요"의 권한 이름 등),
 * [ToolClockTime]은 기기 12·24시간 설정 형식의 시각으로 바꿔 넣음.
 */
@Composable
fun ToolText.resolve(): String {
    val context = LocalContext.current
    val resolvedArgs = args.map { argument ->
        when (argument) {
            is ToolText -> argument.resolve()
            is ToolClockTime -> argument.format(context)
            else -> argument
        }
    }
    return stringResource(resId, *resolvedArgs.toTypedArray())
}

/** 기기 12·24시간 설정 형식의 시각 문구 */
@Composable
fun ToolClockTime.resolve(): String = format(LocalContext.current)

/**
 * 기기 12·24시간 설정 형식의 시각 문구
 *
 * 도구 화면들과 같은 [DateFormat.getTimeFormat]을 쓰고, Compose 밖에서 검증할 수 있도록 [context]를 인자로 받음.
 */
fun ToolClockTime.format(context: Context): String = DateFormat.getTimeFormat(context).format(Date(millis))

/**
 * 상태 글 조각을 " · "로 이은 문구
 *
 * 조각이 없으면 빈 문자열.
 */
@Composable
fun List<ToolText>.resolveJoined(): String = map { it.resolve() }.joinToString(separator = " · ")
