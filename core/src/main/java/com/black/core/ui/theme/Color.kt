package com.black.core.ui.theme

import androidx.compose.ui.graphics.Color

/** 기존 colors.xml 다크 색상을 매핑한 Material3 고정 다크 테마 */
object BlackThemeColors {
    val WindowBackground = Color(0xFF000000)
    val Primary = Color(0xFF121212)
    val Accent = Color(0xFFDDDDDD)
    val TextSub = Color(0xFFBBBBBB)
    val TextHint = Color(0xFF888888)
}

/** 메인·도구 화면 공용 색 */
object AppColors {
    val ScreenBackground = Color(0xFF000000)
    /**
     * 제목 글자색
     *
     * 가장 밝은 글자색이며 순백은 쓰지 않음.
     */
    val Title = Color(0xFFDDDDDD)
    /** 보조 문구(섹션 제목·설명), 검은 배경 대비 5.2:1로 본문 권장 대비 4.5:1 이상 */
    val Caption = Color(0xFF7A7F88)
    /**
     * 항목 이름 글자색
     *
     * 가장 밝은 글자색이며 순백은 쓰지 않음.
     */
    val ItemName = Color(0xFFDDDDDD)
    val Icon = Color(0xFFD6D6D8)
    /** 날짜·시각 같은 보조 값 색(위젯과 그 미리보기) */
    val SubText = Color(0xFFBBBBBB)
    val ContainerBackground = Color(0xFF131316)
    val ContainerBorder = Color(0xFF222226)
    /** 누르고 있는 동안의 컨테이너 배경(TV 리모컨 버튼·터치 패드) */
    val ContainerPressed = Color(0xFF26262C)
    /** TV 리모컨 전원 버튼 아이콘 색, 미박스 리모컨 전원 버튼처럼 주황 계열이며 컨테이너 배경 대비 6.7:1 */
    val PowerButton = Color(0xFFFF6E40)
    val Arrow = Color(0xFF43464D)
    /** 꺼진 스위치 손잡이·테두리, 트랙(ContainerBackground) 대비 4.6:1로 UI 요소 권장 대비 3:1 이상 */
    val UncheckedControl = Color(0xFF7A7F88)
    val Divider = Color(0xFF1A1B1E)
    /** 입력 칸 안에 보여 주는 계산값 색, 입력값(ItemName)과 구분되는 푸른 계열이며 검은 배경 대비 9:1 이상 */
    val CalculatedValue = Color(0xFF7FB2FF)
    /**
     * 입력 오류 색
     *
     * 입력 칸의 오류 테두리·커서·오류 문구에 사용.
     * Material3 다크 기본 오류 색(Error80)과 같은 값이며 검은 배경 대비 12:1 이상
     */
    val Error = Color(0xFFF2B8B5)
    /** 밝은 상단바 미리보기 배경 */
    val LightPreviewBackground = Color(0xFFF2F2F4)
    /** 밝은 상단바 미리보기 아이콘 색 */
    val LightPreviewContent = Color(0xFF1A1A1C)
    /** 게임 화면 위에 띄우는 창(PokeRogue 상성표)의 테두리 */
    val OverlayPanelBorder = Color(0xFF888888)
}
