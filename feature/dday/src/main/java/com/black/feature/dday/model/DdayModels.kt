package com.black.feature.dday.model

import android.content.Context
import androidx.annotation.StringRes
import com.black.feature.dday.R

/**
 * 위젯 스타일 조절 항목 하나
 *
 * [min]·[max]는 허용 범위, [default]는 초기값, [nameResId]는 설정 화면의 항목 이름, [unitResId]는 값 문구.
 * 글씨 크기는 sp, 간격과 여백은 dp, [ITEM_COUNT]는 위젯에 보이는 일정 수.
 * 상수 이름의 소문자가 `DdayDataStore`의 저장 키이므로 이름을 바꾸면 사용자가 저장한 값이 기본값으로 돌아감.
 */
enum class DdayStyleField(
    val min: Int,
    val max: Int,
    val default: Int,
    @StringRes val nameResId: Int,
    @StringRes val unitResId: Int,
) {
    LABEL_TEXT_SIZE(8, 48, 20, R.string.dday_style_label_text_size, R.string.dday_unit_sp),
    TITLE_TEXT_SIZE(8, 48, 16, R.string.dday_style_title_text_size, R.string.dday_unit_sp),
    DATE_TEXT_SIZE(8, 48, 12, R.string.dday_style_date_text_size, R.string.dday_unit_sp),
    LABEL_GAP(0, 40, 12, R.string.dday_style_label_gap, R.string.dday_unit_dp),
    TITLE_DATE_GAP(0, 40, 2, R.string.dday_style_title_date_gap, R.string.dday_unit_dp),
    ITEM_GAP(0, 40, 8, R.string.dday_style_item_gap, R.string.dday_unit_dp),
    PADDING(0, 40, 12, R.string.dday_style_padding, R.string.dday_unit_dp),
    ITEM_COUNT(1, DDAY_MAX_ITEMS, 3, R.string.dday_style_item_count, R.string.dday_unit_count),
}

/** 위젯 스타일과 표시 일정 수 모음, 기본값은 각 [DdayStyleField.default] */
data class DdayStyle(
    val labelTextSize: Int = DdayStyleField.LABEL_TEXT_SIZE.default,
    val titleTextSize: Int = DdayStyleField.TITLE_TEXT_SIZE.default,
    val dateTextSize: Int = DdayStyleField.DATE_TEXT_SIZE.default,
    val labelGap: Int = DdayStyleField.LABEL_GAP.default,
    val titleDateGap: Int = DdayStyleField.TITLE_DATE_GAP.default,
    val itemGap: Int = DdayStyleField.ITEM_GAP.default,
    val padding: Int = DdayStyleField.PADDING.default,
    val itemCount: Int = DdayStyleField.ITEM_COUNT.default,
) {
    operator fun get(field: DdayStyleField): Int = when (field) {
        DdayStyleField.LABEL_TEXT_SIZE -> labelTextSize
        DdayStyleField.TITLE_TEXT_SIZE -> titleTextSize
        DdayStyleField.DATE_TEXT_SIZE -> dateTextSize
        DdayStyleField.LABEL_GAP -> labelGap
        DdayStyleField.TITLE_DATE_GAP -> titleDateGap
        DdayStyleField.ITEM_GAP -> itemGap
        DdayStyleField.PADDING -> padding
        DdayStyleField.ITEM_COUNT -> itemCount
    }

    /** [field]를 [value]로 바꾼 사본, 범위 밖 값은 [DdayStyleField.min]..[DdayStyleField.max]로 맞춤 */
    fun with(field: DdayStyleField, value: Int): DdayStyle {
        val clamped = value.coerceIn(field.min, field.max)
        return when (field) {
            DdayStyleField.LABEL_TEXT_SIZE -> copy(labelTextSize = clamped)
            DdayStyleField.TITLE_TEXT_SIZE -> copy(titleTextSize = clamped)
            DdayStyleField.DATE_TEXT_SIZE -> copy(dateTextSize = clamped)
            DdayStyleField.LABEL_GAP -> copy(labelGap = clamped)
            DdayStyleField.TITLE_DATE_GAP -> copy(titleDateGap = clamped)
            DdayStyleField.ITEM_GAP -> copy(itemGap = clamped)
            DdayStyleField.PADDING -> copy(padding = clamped)
            DdayStyleField.ITEM_COUNT -> copy(itemCount = clamped)
        }
    }
}

/** 위젯에 표시할 D-Day 항목 하나, [label]은 남은 날짜 문구, [dateText]는 날짜·시각 문구, [title]은 비었으면 null */
data class DdayItem(
    val eventId: Long,
    val title: String?,
    val label: String,
    val dateText: String,
    val begin: Long,
    val end: Long,
)

/**
 * 화면에 그리는 제목, 제목이 없으면 제목 없음 문구
 *
 * 위젯·미리보기와 칸 너비 측정([com.black.feature.dday.widget.findWidestText])이 같은 문구를 쓰도록 이 함수로만 바꿈.
 */
fun DdayItem.displayTitle(context: Context): String = title ?: context.getString(R.string.dday_untitled)
