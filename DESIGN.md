---
name: JustApp
description: 검은 바탕 위에 손에 익은 도구를 칸마다 정리해 둔 개인 도구 앱
colors:
  ink-black: "#000000"
  soot-surface: "#121212"
  charcoal-box: "#131316"
  ash-divider: "#1A1B1E"
  ash-border: "#222226"
  slate-arrow: "#43464D"
  cinder-caption: "#7A7F88"
  cinder-outline: "#888888"
  chalk-sub: "#BBBBBB"
  chalk-icon: "#D6D6D8"
  chalk-on-surface: "#DDDDDD"
  chalk-item: "#DDDDDD"
  chalk-white: "#DDDDDD"
  tool-blue: "#7FB2FF"
  ember-error: "#F2B8B5"
typography:
  screen-title:
    fontFamily: "sans-serif"
    fontSize: "34sp"
    fontWeight: 900
    letterSpacing: "-1sp"
  result-value:
    fontFamily: "sans-serif"
    fontSize: "32sp"
    fontWeight: 700
    letterSpacing: "0sp"
  dialog-title:
    fontFamily: "sans-serif"
    fontSize: "24sp"
    fontWeight: 400
    lineHeight: "32sp"
    letterSpacing: "0sp"
  top-bar-title:
    fontFamily: "sans-serif"
    fontSize: "22sp"
    fontWeight: 800
    letterSpacing: "0sp"
  item-name:
    fontFamily: "sans-serif"
    fontSize: "16sp"
    fontWeight: 800
    letterSpacing: "0sp"
  body:
    fontFamily: "sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "24sp"
    letterSpacing: "0sp"
  button-label:
    fontFamily: "sans-serif"
    fontSize: "13sp"
    fontWeight: 800
    letterSpacing: "0sp"
  caption:
    fontFamily: "sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    letterSpacing: "0.5sp"
  paragraph-caption:
    fontFamily: "sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "18sp"
    letterSpacing: "0.5sp"
  mono-caption:
    fontFamily: "monospace"
    fontSize: "11sp"
    fontWeight: 400
    letterSpacing: "2.5sp"
  mono-header-caption:
    fontFamily: "monospace"
    fontSize: "11sp"
    fontWeight: 500
    letterSpacing: "2.5sp"
rounded:
  container: "4dp"
  overlay-panel: "5dp"
  notification-preview: "16dp"
spacing:
  caption: "12dp"
  gutter: "24dp"
  section: "24dp"
  touch-min: "48dp"
components:
  action-button:
    backgroundColor: "{colors.charcoal-box}"
    textColor: "{colors.chalk-item}"
    typography: "{typography.button-label}"
    rounded: "{rounded.container}"
    padding: "14dp 18dp"
  container-icon-box:
    backgroundColor: "{colors.charcoal-box}"
    textColor: "{colors.chalk-icon}"
    rounded: "{rounded.container}"
    size: "40dp"
  container-icon-button:
    backgroundColor: "{colors.charcoal-box}"
    textColor: "{colors.chalk-icon}"
    rounded: "{rounded.container}"
    size: "40dp"
  status-action-button:
    backgroundColor: "{colors.charcoal-box}"
    textColor: "{colors.chalk-white}"
    typography: "{typography.body}"
    rounded: "{rounded.container}"
    padding: "6dp 6dp 6dp 12dp"
  switch-row:
    textColor: "{colors.chalk-item}"
    typography: "{typography.item-name}"
    height: "48dp"
  tool-top-bar:
    backgroundColor: "{colors.ink-black}"
    textColor: "{colors.chalk-white}"
    typography: "{typography.top-bar-title}"
    height: "64dp"
  main-tab-bar:
    backgroundColor: "{colors.ink-black}"
    textColor: "{colors.cinder-caption}"
    typography: "{typography.caption}"
  tool-row:
    textColor: "{colors.chalk-item}"
    typography: "{typography.item-name}"
    padding: "8dp 0dp"
    height: "64dp"
  allow-button:
    backgroundColor: "{colors.chalk-white}"
    textColor: "{colors.ink-black}"
    typography: "{typography.button-label}"
    rounded: "{rounded.container}"
    padding: "0dp 16dp"
    height: "36dp"
  pinned-tool-tile:
    backgroundColor: "{colors.charcoal-box}"
    textColor: "{colors.chalk-item}"
    typography: "{typography.item-name}"
    rounded: "{rounded.container}"
    padding: "16dp"
    height: "116dp"
  tool-progress-bar:
    backgroundColor: "{colors.slate-arrow}"
    rounded: "{rounded.container}"
    height: "4dp"
  permission-row:
    textColor: "{colors.chalk-item}"
    typography: "{typography.item-name}"
    padding: "12dp 0dp"
    height: "64dp"
  confirm-dialog:
    backgroundColor: "{colors.charcoal-box}"
    textColor: "{colors.chalk-item}"
    typography: "{typography.dialog-title}"
    rounded: "{rounded.container}"
  text-field:
    textColor: "{colors.chalk-item}"
    typography: "{typography.body}"
    rounded: "{rounded.container}"
---

# Design System: JustApp

## Overview

**Creative North Star: "검은 공구함"**

JustApp은 손에 익은 공구를 칸마다 정리해 둔 검은 상자입니다. 화면은 완전한 먹색 바탕 위에 분필색 글자와 옅은 구분선만으로 칸을 나눕니다. 장식 대신 필요한 도구를 바로 꺼내 쓰는 정리와 단단함을 보여 줍니다. 조용하고 절제되어 있고, 공구처럼 단단하며, 밤에 켜도 눈부시지 않고, 본인 손에 맞춘 도구처럼 보입니다.

위계는 굵기 대비와 무채색 밝기 단계로 세웁니다. 제목은 Black·ExtraBold로 무겁게, 본문과 캡션은 Regular로 가볍게 둡니다. 색은 계산값과 오류처럼 값의 의미를 알려야 할 때만 씁니다. 층은 그림자 대신 배경 밝기 단계와 1dp 테두리로 나눕니다.

이 체계가 거부하는 모습은 배경화면을 따라 바뀌는 색, 둥글고 그림자로 띄운 카드, 그라데이션과 네온 강조색, 일러스트와 이모지 장식입니다.

**Key Characteristics:**
- 완전한 검은 바탕(#000000)과 분필색(#DDDDDD) 굵은 제목
- 순백 없이 가장 밝은 색을 #DDDDDD로 둔 무채색 밝기 단계
- 옅은 구분선으로 나눈 목록과 섹션
- 4dp 모서리와 1dp 테두리의 숯색 상자
- 그림자 없음
- 날짜, 개수, 시각 숫자에만 쓰는 모노스페이스

## Colors

먹·숯·재·분필 밝기 단계의 무채색 체계에 의미 색 두 가지만 더한 팔레트입니다.

### Primary
- **분필 흰색** (#DDDDDD): 가장 밝은 색(순백은 쓰지 않음). 화면 제목, 상단 바 제목과 아이콘, 켜진 스위치 트랙, 조치가 필요한 상태값과 확인 필요 이유, 뒤집은 허용 버튼 바탕, 켜진 도구 아이콘 상자와 진행 중 타일의 테두리, 진행 막대의 채운 부분, 고른 탭과 탭 배지처럼 가장 강하게 보여야 하는 요소

### Secondary
- **도구 파랑** (#7FB2FF): 입력 칸 안에 보여 주는 계산값. 입력값(분필 항목 #DDDDDD)과 구분되는 유일한 유채색 값 표시

### Tertiary
- **잉걸 분홍** (#F2B8B5): 입력 오류의 테두리, 커서, 오류 문구

### Neutral
- **완전한 먹** (#000000): 모든 화면 바탕, 상단 바 바탕, 켜진 스위치 손잡이
- **그을음 면** (#121212): Material 테마의 primary·secondary·surfaceVariant 값. 검은 바탕과 거의 구분되지 않음
- **숯 상자** (#131316): 버튼, 아이콘 상자, 다이얼로그, 꺼진 스위치 트랙의 배경
- **재 구분선** (#1A1B1E): 목록과 섹션을 나누는 `HorizontalDivider`
- **재 테두리** (#222226): 상자의 1dp 테두리, 포커스 없는 입력 칸 테두리
- **석판 꺾쇠** (#43464D): 포커스된 입력 칸 테두리, 누를 수 없는 다이얼로그 확인 버튼 글자, 진행 막대의 남은 부분
- **잿빛 문구** (#7A7F88): 섹션 캡션, 설명 문단, 빈 목록 안내, 행 끝 이동 꺾쇠, 고르지 않은 탭, 꺼진 도구 아이콘, 꺼진 스위치 손잡이와 테두리(검은 바탕 대비 5.2:1)
- **잿빛 윤곽** (#888888): Material 테마 outline, 게임 위 오버레이 패널 테두리
- **분필 보조** (#BBBBBB): 날짜·시각 같은 보조 값(위젯과 그 미리보기), 메인 화면의 도구 상태 글과 요약
- **분필 아이콘** (#D6D6D8): 아이콘, 상태 행 본문
- **분필 바탕글** (#DDDDDD): Material 테마 onBackground·onSurface
- **분필 항목** (#DDDDDD): 목록·설정 항목 이름, 입력값, 버튼 라벨, 다이얼로그 메시지

### Named Rules

**The 무채색 우선 Rule.** 화면의 위계는 먹·숯·재·분필의 밝기 단계로 만듭니다. 유채색은 계산값(도구 파랑)과 오류(잉걸 분홍)처럼 값의 의미를 알려야 할 때만 씁니다.

**The 밝기 상한 Rule.** 앱 화면에서 가장 밝은 색은 분필 흰색 #DDDDDD이고 순백 #FFFFFF는 쓰지 않습니다. 다른 앱 위에 뜨는 플로팅 버튼 시계 글자는 바탕을 알 수 없어 대상이 아닙니다.

**The 토큰 색 직접 지정 Rule.** Material 테마 primary(그을음 면 #121212)는 검은 바탕과 구분되지 않습니다. 스위치처럼 primary를 기본색으로 쓰는 Material 컴포넌트는 기본색에 맡기지 않고 토큰 색을 직접 지정합니다.

## Typography

**Display / Body Fonts:** 기기 기본 sans-serif 하나로 제목부터 캡션까지 씁니다. 굵기(900·800·700·400)와 자간으로 위계를 나눕니다.

**Label-Mono Fonts:** 기기 기본 monospace. 숫자에만 자간 0으로 씁니다(도구 탭 날짜와 요약 개수, 탭 배지 숫자, 진행 막대 시작·종료 시각, 기록 탭 기기 기록 시각, 사용 타이머 남은 시간).

### Hierarchy
- **Screen Title** (900, 34sp, 자간 -1sp): 큰 화면 제목. 메인 탭 제목(도구 탭 앱 이름, 기록, 권한)은 줄 높이 40sp, 넓은 배치에서는 40sp(줄 높이 46sp)
- **Result Value** (700, 32sp): 계산 결과 중 가장 강조하는 값
- **Dialog Title** (400, 24sp, 줄 높이 32sp): 확인 다이얼로그 제목
- **Top Bar Title** (800, 22sp): 도구 화면 상단 바 제목
- **Item Name** (800, 16sp): 도구 행과 권한 행의 이름, 설정 항목 이름, 스위치 행 라벨. 고정 타일 이름은 14sp
- **Body** (400, 14sp, 줄 높이 24sp): 상태 행 라벨, 알림 메시지, 입력값
- **Button Label** (800, 13sp): 액션 버튼 라벨
- **Caption** (400, 12sp, 자간 0.5sp): 한글 섹션 머리, 보조 라벨. 메인 화면의 탭 이름과 도구 상태 글은 자간 0
- **Paragraph Caption** (400, 12sp, 줄 높이 18sp): 스위치·상태 행 아래 여러 줄 설명, 입력 오류 문구
- **Mono Caption** (monospace 400·500, 11sp, 자간 2.5sp): 영문 대문자 캡션용 기준 스타일. 메인 화면은 자간을 0으로 바꿔 탭 배지 숫자와 진행 막대 시각에만 씀

### Named Rules

**The 한글엔 모노 금지 Rule.** 넓은 자간은 한글 글자 사이를 벌려 보이게 합니다. 한글 문구에는 Mono Caption을 쓰지 않고 Caption·Body를 씁니다. 새 영문 대문자 캡션도 만들지 않습니다.

## Layout

- **화면 좌우 여백:** 메인 탭과 도구 화면 모두 24dp
- **도구 화면 틀:** 64dp 상단 바를 고정하고 그 아래 콘텐츠만 스크롤. 콘텐츠가 스크롤되면 상단 바 아래에 구분선 표시
- **도구 화면 콘텐츠 최대 640dp:** 태블릿 가로에서 입력 칸과 버튼이 화면 폭 전체로 늘어나지 않도록 콘텐츠를 640dp 안에 가운데 정렬(`toolContentWidth`, `TOOL_CONTENT_MAX_WIDTH`). 화면 폭 전체를 쓰는 스크롤 목록은 목록을 줄이지 않고 640dp를 넘는 폭을 좌우 여백에 더함(`toolContentHorizontalPadding`)
- **섹션 구분:** 섹션 위로 24dp 띄운 구분선(도구 탭 넓은 배치는 고정한 도구 8dp, 묶음 12dp로 줄여 한 화면에 도구 14개를 담음), 그 아래 위아래 12dp 여백의 캡션
- **누르는 행 높이:** 스위치 행과 상태 행 모두 최소 48dp
- **메인 화면 구성:** 도구, 기록, 권한 세 탭. 화면 폭 600dp 미만은 하단 내비게이션 바, 600dp 이상은 왼쪽 내비게이션 레일(폭 80dp)이며 탭 영역과 콘텐츠 사이를 재 구분선으로 나눔. 고른 탭과 탭마다의 스크롤 위치는 도구 화면에서 돌아와도 유지
- **도구 탭 구성:** 위에서부터 앱 이름과 날짜 머리(넓은 배치는 날짜를 앱 이름 옆에 기준선을 맞춰 둠), 켜짐과 확인 필요 요약(넓은 배치는 머리 줄 끝), 고정한 도구 타일, 묶음별(기록과 루틴, 바로 쓰기, 알림과 놀이) 도구 행. 묶음은 콘텐츠 폭에 들어가는 만큼 1\~3열로 나란히 놓음(한 열 최소 280dp, 열 간격 24dp)
- **고정한 도구 배치:** 최대 4개. 묶음이 1\~2열이면 한 줄 2칸, 3열이면 한 줄 4칸. 진행 중 타일은 2칸을 차지하고, 한 줄 4칸 배치에서는 진행 막대를 이름 옆에 둠. 타일 간격은 묶음 1열이면 8dp, 그보다 넓으면 16dp
- **기록 탭 구성:** 제목, 앱 사용 시간, 동기화와 전송(보여 줄 결과가 없으면 숨김), 최근 기기 기록 섹션. 콘텐츠 폭에 280dp 두 열이 들어가면 왼쪽 열에 앱 사용 시간과 동기화와 전송, 오른쪽 열에 최근 기기 기록
- **권한 탭 구성:** 제목, 허용 필요, 허용 안 됨, 허용됨 섹션(섹션 머리에 개수, 빈 섹션은 숨김). 콘텐츠 폭이 848dp 이상(권한 이름 열 184dp, 상태 열 104dp, 도구 열 최소 56dp × 권한을 쓰는 도구 10개)이면 권한 × 도구 대응표로 바꿈
- **도구 행:** 최소 높이 64dp, 위아래 8dp, 40dp 아이콘 상자와 이름 사이 16dp, 행 사이 재 구분선

## Elevation & Depth

그림자와 tonal elevation을 쓰지 않습니다(화면 코드의 `shadow`·`elevation` 사용 0건). 층은 바탕(완전한 먹 #000000)보다 한 단계 밝은 숯 상자(#131316)와 1dp 재 테두리(#222226)로만 구분합니다.

**Shadow Vocabulary:** 없음

**The 평평한 상자 Rule.** 떠 보여야 하는 요소도 그림자 대신 숯 상자 배경과 1dp 테두리로 구분합니다.

## Shapes

- **기본 모서리:** 버튼, 아이콘 상자, 상태값 버튼, 다이얼로그 모두 4dp 하나로 통일
- **알림 미리보기 카드:** 시스템 알림창 카드를 흉내 내는 16dp
- **게임 위 오버레이 패널(PokeRogue 상성표):** 5dp, 잿빛 윤곽(#888888) 테두리
- **테두리:** 상자는 모두 1dp 재 테두리(#222226)
- **이동 표시:** 누르면 다른 화면이나 편집이 열리는 행 끝에 잿빛 문구색 꺾쇠(›) 아이콘

## Components

각 컴포넌트 설명 맨 앞 괄호에 구현한 Compose 함수를 적었습니다. 모듈을 따로 적지 않은 함수는 core 모듈 `com.black.core.ui.component`에 있습니다.

### Action Button
(`ActionButton`) 숯 상자 위에 굵은 라벨을 얹은 단단한 버튼입니다. 숯 상자 배경, 1dp 재 테두리, 4dp 모서리, 안쪽 여백 좌우 18dp·위아래 14dp, Button Label 분필 항목색 라벨. 누르면 리플이 상자 모서리 안에만 그려집니다. 비활성 상태는 배경·테두리까지 투명도 0.4로 흐리고 눌리지 않습니다.

### Container Icon Box and Icon Button
(`ContainerIconBox`, `ContainerIconButton`, 상자 수정자 `Modifier.containerBox`) 아이콘을 담는 작은 숯 상자입니다. 기본 상자 40dp에 아이콘 18dp, 메인 화면 도구 아이콘은 상자 40dp에 아이콘 20dp. 누르는 아이콘 버튼은 보이는 상자를 40dp로 두고 터치 영역만 48dp로 넓히며, 리플은 보이는 상자 안에만 그립니다.

### Switch Row
(`SwitchRow`, 스위치 `AppSwitch`) 라벨과 스위치를 한 줄에 둔 설정 행입니다. 라벨까지 행 전체를 눌러 토글하고, 최소 높이는 48dp입니다. 켜진 스위치는 분필 흰색 트랙에 완전한 먹 손잡이, 꺼진 스위치는 숯 상자 트랙에 잿빛 문구색 손잡이와 테두리입니다. 비활성 상태는 투명도 0.4입니다. 라벨 아래에 Caption 보조 문구, 라벨 앞에 색 점 같은 장식을 둘 수 있습니다.

### Status Row
(`StatusRow`, `PermissionStatusRow`, `NavigationChevron`) 라벨과 현재 상태값을 보여 주는 행입니다. 조치가 필요 없으면 상태값을 Body 굵게 표시합니다. 조치가 필요하면 상태값을 숯 상자 버튼(분필 흰색 굵은 값과 꺾쇠)으로 그리고, 행 전체를 눌러 조치 화면으로 이동합니다. 리플은 행이 아니라 버튼 상자 안에만 그립니다. 권한 상태 행은 허용됨이면 누를 수 없고, 아니면 필요 상태값 버튼을 보여 줍니다.

### Section Header
(`SectionHeader`, `CollapsibleSectionHeader`) 도구 화면의 섹션을 나누는 머리입니다. 24dp 위에 구분선, 그 아래 Caption 제목. 접고 펴는 섹션은 머리 끝에 펼침·접힘 아이콘(20dp, 잿빛 문구색)을 붙이고, 구분선 위 여백을 뺀 머리 전체를 눌러 토글합니다.

### Tool Top Bar
(`ToolScreenScaffold`, `ToolTopBar`, `TopBarIconButton`) 도구 화면 상단 바입니다. 높이 64dp, 왼쪽 뒤로 가기, Top Bar Title 제목 한 줄(넘치면 말줄임), 오른쪽 동작 버튼. 아이콘 버튼은 터치 영역 48dp, 아이콘 24dp, 분필 흰색이며, 아이콘 바깥 끝을 콘텐츠 좌우 여백 24dp에 맞춥니다.

### Main Tabs
(app 모듈 `MainScreen`의 `MainNavigationBar`, `MainNavigationRail`, `MainTabItem`, `MainTabBadge`) 메인 화면의 도구, 기록, 권한 탭입니다. 먹 바탕에 그림자가 없고, 탭마다 24dp 아이콘과 Caption 이름(자간 0)을 세로로 둡니다. 고른 탭은 아이콘 뒤에 56×32dp 숯 상자(4dp 모서리, 1dp 재 테두리)를 두고 아이콘과 이름을 분필 흰색, 이름을 ExtraBold로 바꾸며, 고르지 않은 탭은 잿빛 문구색입니다. 권한 탭 아이콘 오른쪽 위에는 허용 필요 권한 개수를 먹 바탕, 분필 흰색 1dp 테두리와 숫자의 배지로 보여 주고, 0이면 숨깁니다.

### Tool Row
(app 모듈 `ToolsTab`의 `ToolRow`, `ToolRowTrailing`, `AllowButton`, `ToolIconBox`) 도구 탭 묶음 목록의 도구 행입니다. 40dp 아이콘 상자, Item Name 도구 이름, 그 아래 확인 필요 이유(분필 흰색 굵게)와 상태 글(분필 보조, 조각을 ` · `로 이음). 행을 누르면 도구 화면을 열고, 길게 누르면 고정, 고정 해제 메뉴를 엽니다. 아이콘 상자는 켜짐, 진행 중이면 분필 흰색 테두리와 아이콘, 확인 필요면 분필 흰색 아이콘, 그 밖은 잿빛 문구색 아이콘입니다.

행 끝은 다음 셋 중 하나입니다.
- 스위치(`AppSwitch`): 행 끝에만 두고 좁은 칸에 넣지 않습니다. 앞에 32dp 높이 재 테두리색 세로 구분선을 두어 행을 누르는 동작과 나눕니다. 켜고 끄는 중에는 결과가 올 때까지 막습니다.
- 꺾쇠(`NavigationChevron`): 잿빛 문구색 20dp.
- 뒤집은 허용 버튼: 확인 필요 이유가 권한일 때 쓰는, 화면에서 유일하게 분필 흰색 바탕에 먹 글자인 버튼입니다. 보이는 높이 36dp, 터치 영역 48dp, 4dp 모서리, 좌우 16dp, Button Label 라벨.

도구 상태 글의 시각은 기기의 12·24시간 설정 형식으로 보여 줍니다(`ToolClockTime.format`, `DateFormat.getTimeFormat`).

### Tools Summary
(app 모듈 `ToolsTab`의 `ToolsSummary`) 도구 탭 머리의 "켜짐 N", "확인 필요 N" 요약입니다. 누를 수 없는 정보라 상자와 테두리 없이 18dp 아이콘과 글자만 둡니다. 켜짐은 분필 보조, 확인 필요는 분필 흰색 ExtraBold로 강조하고, 확인 필요가 0이면 숨깁니다. 개수 숫자만 모노스페이스입니다.

### Pinned Tool Tile
(app 모듈 `ToolsTab`의 `PinnedTileRow`, `ToolTile`, `RunningToolTile`) 고정한 도구 타일입니다. 숯 상자(4dp 모서리, 1dp 재 테두리), 안쪽 16dp, 최소 높이 116dp에 먹 바탕 아이콘 상자, 14sp 이름, 확인 필요 이유나 상태 글을 둡니다. 타일 안에는 스위치를 두지 않고, 누르면 도구 화면을 엽니다. 한 줄의 타일 높이는 가장 높은 타일에 맞춥니다. 진행 중 타일은 테두리를 분필 흰색으로 바꾸고 진행 막대와 남은 시간을 두며, 수면 루틴만 종료 버튼(먹 바탕 `ActionButton`)을 둡니다.

### Tool Progress Bar
(`ToolProgressBar`) 높이 4dp, 4dp 모서리의 진행 막대입니다. 채운 부분은 분필 흰색, 남은 부분은 석판 꺾쇠색입니다. 진행 중 타일에서 막대 아래 시작, 종료 시각을 모노스페이스 숫자로 둡니다.

### Permission Row
(app 모듈 `PermissionsTab`의 `PermissionRow`, `PermissionStatusTrailing`, `PermissionAllowButton`, 대응표 `PermissionMatrix`) 권한 탭의 권한 행입니다. 최소 높이 64dp, 위아래 12dp에 Item Name 권한 이름, 그 권한을 쓰는 도구 이름들(` · ` 구분, 이름 중간에서 줄을 바꾸지 않음), 허용 필요면 동작 조건 문구(Paragraph Caption)를 둡니다. 행 끝은 허용 필요면 뒤집은 허용 버튼, 허용 안 됨이면 숯 상자 허용 버튼, 허용됨이면 누를 수 없는 분필 보조색 글자입니다. 대응표는 권한 이름, 도구마다 한 열, 상태 열로 그리고 그 권한을 쓰는 도구 칸에 작은 네모를 두며, 허용 필요 행은 숯 상자 바탕에 동작 조건 문구를 표 폭 전체에 둡니다.

### Confirm Dialog
(`ConfirmDialog`) 결정을 묻는 다이얼로그입니다. 숯 상자 배경, 4dp 모서리, Dialog Title 제목, 분필 항목색 메시지. 버튼은 Body Medium 글자만으로 그리며, 확인은 분필 흰색, 누를 수 없는 확인은 석판 꺾쇠색, 취소는 잿빛 문구색입니다.

### Text Field
(Material `OutlinedTextField`에 `AppTextFieldDefaults`의 색과 글자 스타일 적용) 외곽선 입력 칸입니다. 테두리는 평소 재 테두리, 포커스되면 석판 꺾쇠색, 오류면 잉걸 분홍입니다. 입력 글자는 분필 항목색, 커서는 분필 흰색입니다. 오류 상태에서도 글자와 라벨은 평소 색을 유지하고, 테두리·커서·오류 문구만 잉걸 분홍으로 바뀝니다.

## Do's and Don'ts

### Do:
- **Do** 화면 바탕은 완전한 먹(#000000)으로 칠합니다.
- **Do** 상자는 숯 상자 배경(#131316), 1dp 재 테두리(#222226), 4dp 모서리로 그립니다.
- **Do** 목록과 섹션은 재 구분선(#1A1B1E)으로 나눕니다.
- **Do** 누르는 요소에는 48dp 이상의 터치 영역을 둡니다.
- **Do** 다른 화면이나 편집이 열리는 행 끝에는 꺾쇠(›)를 붙입니다.
- **Do** 비활성 버튼과 스위치 행은 투명도 0.4로 흐립니다.

### Don't:
- **Don't** 배경화면에서 색을 뽑는 Dynamic Color를 쓰지 않습니다.
- **Don't** 큰 둥근 모서리와 그림자로 띄운 카드를 쓰지 않습니다.
- **Don't** 그라데이션과 네온·보라 같은 강한 강조색을 쓰지 않습니다.
- **Don't** 빈 화면이나 안내를 일러스트·이모지로 꾸미지 않습니다.
- **Don't** 한글 문구에 모노스페이스나 넓은 자간 캡션을 쓰지 않습니다.
- **Don't** 앱 화면에 순백(#FFFFFF)을 쓰지 않습니다. 가장 밝은 색은 #DDDDDD입니다.
- **Don't** 타일이나 표 칸처럼 좁은 칸에 스위치를 넣지 않습니다. 스위치는 행 끝에만 둡니다.
- **Don't** 누를 수 없는 요약을 상자와 테두리로 버튼처럼 그리지 않습니다.
