package com.black.feature.dday.widget

import android.content.Context
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import com.black.feature.dday.model.DdayItem
import com.black.feature.dday.model.DdayStyle
import com.black.feature.dday.model.displayTitle

/** 모든 항목의 남은 날짜 칸과 제목 칸 너비를 맞추는 데 쓰는 가장 넓은 남은 날짜·제목·날짜 문구 */
data class DdayWidestText(val label: String, val title: String, val date: String)

/**
 * 가장 넓은 남은 날짜·제목·날짜 고르기
 *
 * 위젯과 미리보기는 이 문구를 보이지 않게 겹쳐, 항목마다 `D-9`·`D-Day`처럼 글자 수가 달라도 모든 항목의 칸 너비를 맞춤.
 * 칸 너비를 dp로 재어 고정하지 않는 것은, 시스템 글꼴 크기를 바꾸면 런처는 새 배율로 글자를 그리는데 고정 너비는 다음 갱신까지 그대로라 `D-Day`가 잘리기 때문.
 * 글자 폭은 글씨 크기에 비례하므로 어느 문구가 가장 넓은지는 측정 당시 배율로 골라도 같음.
 * 위젯과 같은 글꼴(sans-serif, 남은 날짜만 굵게)로 재고, 제목은 [displayTitle]로 잼. [items]가 비었으면 빈 문구.
 */
fun findWidestText(context: Context, items: List<DdayItem>, style: DdayStyle): DdayWidestText {
    val labelPaint = widgetTextPaint(context, style.labelTextSize, Typeface.BOLD)
    val titlePaint = widgetTextPaint(context, style.titleTextSize, Typeface.NORMAL)
    val datePaint = widgetTextPaint(context, style.dateTextSize, Typeface.NORMAL)
    return DdayWidestText(
        label = items.map { it.label }.maxByOrNull { labelPaint.measureText(it) }.orEmpty(),
        title = items.map { it.displayTitle(context) }.maxByOrNull { titlePaint.measureText(it) }.orEmpty(),
        date = items.map { it.dateText }.maxByOrNull { datePaint.measureText(it) }.orEmpty(),
    )
}

/** 위젯 글꼴(sans-serif [typefaceStyle])과 sp를 현재 화면 배율로 바꾼 글씨 크기의 측정용 [TextPaint] */
private fun widgetTextPaint(context: Context, textSizeSp: Int, typefaceStyle: Int): TextPaint = TextPaint().apply {
    typeface = Typeface.create(Typeface.SANS_SERIF, typefaceStyle)
    textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSizeSp.toFloat(), context.resources.displayMetrics)
}
