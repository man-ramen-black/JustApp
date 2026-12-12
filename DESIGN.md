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
  chalk-item: "#F5F5F5"
  chalk-white: "#FFFFFF"
  tool-blue: "#7FB2FF"
  ember-error: "#F2B8B5"
typography:
  main-title:
    fontFamily: "sans-serif"
    fontSize: "48sp"
    fontWeight: 900
    lineHeight: "50sp"
    letterSpacing: "-2sp"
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
  main-item-name:
    fontFamily: "sans-serif"
    fontSize: "23sp"
    fontWeight: 800
    letterSpacing: "-0.8sp"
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
  main-item-row:
    textColor: "{colors.chalk-item}"
    typography: "{typography.main-item-name}"
    padding: "21dp 2dp"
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

JustApp은 손에 익은 공구를 칸마다 정리해 둔 검은 상자입니다. 화면은 완전한 먹색 바탕 위에 흰 글자와 옅은 구분선만으로 칸을 나눕니다. 장식 대신 필요한 도구를 바로 꺼내 쓰는 정리와 단단함을 보여 줍니다. 조용하고 절제되어 있고, 공구처럼 단단하며, 밤에 켜도 눈부시지 않고, 본인 손에 맞춘 도구처럼 보입니다.

위계는 굵기 대비와 무채색 밝기 단계로 세웁니다. 제목은 Black·ExtraBold로 무겁게, 본문과 캡션은 Regular로 가볍게 둡니다. 색은 계산값과 오류처럼 값의 의미를 알려야 할 때만 씁니다. 층은 그림자 대신 배경 밝기 단계와 1dp 테두리로 나눕니다.

이 체계가 거부하는 모습은 배경화면을 따라 바뀌는 색, 둥글고 그림자로 띄운 카드, 그라데이션과 네온 강조색, 일러스트와 이모지 장식입니다.

**Key Characteristics:**
- 완전한 검은 바탕(#000000)과 흰 굵은 제목
- 옅은 구분선으로 나눈 목록과 섹션
- 4dp 모서리와 1dp 테두리의 숯색 상자
- 그림자 없음
- 날짜와 개수에만 쓰는 모노스페이스 캡션

## Colors

먹·숯·재·분필 밝기 단계의 무채색 체계에 의미 색 두 가지만 더한 팔레트입니다.

### Primary
- **분필 흰색** (#FFFFFF): 화면 제목, 상단 바 제목과 아이콘, 켜진 스위치 트랙, 조치가 필요한 상태값처럼 가장 강하게 보여야 하는 요소

### Secondary
- **도구 파랑** (#7FB2FF): 입력 칸 안에 보여 주는 계산값. 입력값(분필 #F5F5F5)과 구분되는 유일한 유채색 값 표시

### Tertiary
- **잉걸 분홍** (#F2B8B5): 입력 오류의 테두리, 커서, 오류 문구

### Neutral
- **완전한 먹** (#000000): 모든 화면 바탕, 상단 바 바탕, 켜진 스위치 손잡이
- **그을음 면** (#121212): Material 테마의 primary·secondary·surfaceVariant 값. 검은 바탕과 거의 구분되지 않음
- **숯 상자** (#131316): 버튼, 아이콘 상자, 다이얼로그, 꺼진 스위치 트랙의 배경
- **재 구분선** (#1A1B1E): 목록과 섹션을 나누는 `HorizontalDivider`
- **재 테두리** (#222226): 상자의 1dp 테두리, 포커스 없는 입력 칸 테두리
- **석판 꺾쇠** (#43464D): 메인 목록 꺾쇠, 포커스된 입력 칸 테두리, 누를 수 없는 다이얼로그 확인 버튼 글자
- **잿빛 문구** (#7A7F88): 섹션 캡션, 설명 문단, 빈 목록 안내, 꺼진 스위치 손잡이와 테두리(검은 바탕 대비 5.2:1)
- **잿빛 윤곽** (#888888): Material 테마 outline, 게임 위 오버레이 패널 테두리
- **분필 보조** (#BBBBBB): 날짜·시각 같은 보조 값(위젯과 그 미리보기)
- **분필 아이콘** (#D6D6D8): 아이콘, 상태 행 본문
- **분필 바탕글** (#DDDDDD): Material 테마 onBackground·onSurface
- **분필 항목** (#F5F5F5): 목록·설정 항목 이름, 입력값, 버튼 라벨, 다이얼로그 메시지

### Named Rules

**The 무채색 우선 Rule.** 화면의 위계는 먹·숯·재·분필의 밝기 단계로 만듭니다. 유채색은 계산값(도구 파랑)과 오류(잉걸 분홍)처럼 값의 의미를 알려야 할 때만 씁니다.

**The 토큰 색 직접 지정 Rule.** Material 테마 primary(그을음 면 #121212)는 검은 바탕과 구분되지 않습니다. 스위치처럼 primary를 기본색으로 쓰는 Material 컴포넌트는 기본색에 맡기지 않고 토큰 색을 직접 지정합니다.

## Typography

**Display / Body Fonts:** 기기 기본 sans-serif 하나로 제목부터 캡션까지 씁니다. 굵기(900·800·700·400)와 자간으로 위계를 나눕니다.

**Label-Mono Fonts:** 기기 기본 monospace. 메인 화면의 날짜와 도구 개수 푸터에만 넓은 자간(2.5sp)으로 씁니다.

### Hierarchy
- **Main Title** (900, 48sp, 줄 높이 50sp, 자간 -2sp): 메인 화면의 앱 이름
- **Screen Title** (900, 34sp, 자간 -1sp): 큰 화면 제목
- **Result Value** (700, 32sp): 계산 결과 중 가장 강조하는 값
- **Dialog Title** (400, 24sp, 줄 높이 32sp): 확인 다이얼로그 제목
- **Main Item Name** (800, 23sp, 자간 -0.8sp): 메인 목록의 도구 이름
- **Top Bar Title** (800, 22sp): 도구 화면 상단 바 제목
- **Item Name** (800, 16sp): 설정 항목 이름, 스위치 행 라벨
- **Body** (400, 14sp, 줄 높이 24sp): 상태 행 라벨, 알림 메시지, 입력값
- **Button Label** (800, 13sp): 액션 버튼 라벨
- **Caption** (400, 12sp, 자간 0.5sp): 한글 섹션 머리, 보조 라벨
- **Paragraph Caption** (400, 12sp, 줄 높이 18sp): 스위치·상태 행 아래 여러 줄 설명, 입력 오류 문구
- **Mono Caption** (monospace 400·500, 11sp, 자간 2.5sp): 메인 화면 날짜, 도구 개수 푸터

### Named Rules

**The 한글엔 모노 금지 Rule.** 넓은 자간은 한글 글자 사이를 벌려 보이게 합니다. 한글 문구에는 Mono Caption을 쓰지 않고 Caption·Body를 씁니다. 새 영문 대문자 캡션도 만들지 않습니다.

## Layout

- **화면 좌우 여백:** 메인 화면과 도구 화면 모두 24dp
- **도구 화면 틀:** 64dp 상단 바를 고정하고 그 아래 콘텐츠만 스크롤. 콘텐츠가 스크롤되면 상단 바 아래에 구분선 표시
- **섹션 구분:** 섹션 위로 24dp 띄운 구분선, 그 아래 위아래 12dp 여백의 캡션
- **누르는 행 높이:** 스위치 행과 상태 행 모두 최소 48dp
- **메인 화면 구성:** 날짜와 앱 이름 헤더, 화면 높이 안에서 위아래 남는 공간을 나눠 가운데 둔 도구 목록, 도구 개수 푸터. 높이가 모자라면 전체 스크롤
- **메인 목록 행:** 위아래 21dp, 44dp 아이콘 상자와 이름 사이 18dp

## Elevation & Depth

그림자와 tonal elevation을 쓰지 않습니다(화면 코드의 `shadow`·`elevation` 사용 0건). 층은 바탕(완전한 먹 #000000)보다 한 단계 밝은 숯 상자(#131316)와 1dp 재 테두리(#222226)로만 구분합니다.

**Shadow Vocabulary:** 없음

**The 평평한 상자 Rule.** 떠 보여야 하는 요소도 그림자 대신 숯 상자 배경과 1dp 테두리로 구분합니다.

## Shapes

- **기본 모서리:** 버튼, 아이콘 상자, 상태값 버튼, 다이얼로그 모두 4dp 하나로 통일
- **알림 미리보기 카드:** 시스템 알림창 카드를 흉내 내는 16dp
- **게임 위 오버레이 패널(PokeRogue 상성표):** 5dp, 잿빛 윤곽(#888888) 테두리
- **테두리:** 상자는 모두 1dp 재 테두리(#222226)
- **이동 표시:** 누르면 다른 화면이나 편집이 열리는 행 끝에 꺾쇠(›) 아이콘

## Components

각 컴포넌트 설명 맨 앞 괄호에 구현한 Compose 함수를 적었습니다. 모듈을 따로 적지 않은 함수는 core 모듈 `com.black.core.ui.component`에 있습니다.

### Action Button
(`ActionButton`) 숯 상자 위에 굵은 라벨을 얹은 단단한 버튼입니다. 숯 상자 배경, 1dp 재 테두리, 4dp 모서리, 안쪽 여백 좌우 18dp·위아래 14dp, Button Label 분필 항목색 라벨. 누르면 리플이 상자 모서리 안에만 그려집니다. 비활성 상태는 배경·테두리까지 투명도 0.4로 흐리고 눌리지 않습니다.

### Container Icon Box and Icon Button
(`ContainerIconBox`, `ContainerIconButton`, 상자 수정자 `Modifier.containerBox`) 아이콘을 담는 작은 숯 상자입니다. 기본 상자 40dp에 아이콘 18dp, 메인 목록은 상자 44dp에 아이콘 19dp. 누르는 아이콘 버튼은 보이는 상자를 40dp로 두고 터치 영역만 48dp로 넓히며, 리플은 보이는 상자 안에만 그립니다.

### Switch Row
(`SwitchRow`) 라벨과 스위치를 한 줄에 둔 설정 행입니다. 라벨까지 행 전체를 눌러 토글하고, 최소 높이는 48dp입니다. 켜진 스위치는 분필 흰색 트랙에 완전한 먹 손잡이, 꺼진 스위치는 숯 상자 트랙에 잿빛 문구색 손잡이와 테두리입니다. 비활성 상태는 투명도 0.4입니다. 라벨 아래에 Caption 보조 문구, 라벨 앞에 색 점 같은 장식을 둘 수 있습니다.

### Status Row
(`StatusRow`, `PermissionStatusRow`, `NavigationChevron`) 라벨과 현재 상태값을 보여 주는 행입니다. 조치가 필요 없으면 상태값을 Body 굵게 표시합니다. 조치가 필요하면 상태값을 숯 상자 버튼(분필 흰색 굵은 값과 꺾쇠)으로 그리고, 행 전체를 눌러 조치 화면으로 이동합니다. 권한 상태 행은 허용됨이면 누를 수 없고, 아니면 필요 상태값 버튼을 보여 줍니다.

### Section Header
(`SectionHeader`, `CollapsibleSectionHeader`) 도구 화면의 섹션을 나누는 머리입니다. 24dp 위에 구분선, 그 아래 Caption 제목. 접고 펴는 섹션은 머리 끝에 펼침·접힘 아이콘(20dp, 잿빛 문구색)을 붙이고 머리 전체를 눌러 토글합니다.

### Tool Top Bar
(`ToolScreenScaffold`, `ToolTopBar`, `TopBarIconButton`) 도구 화면 상단 바입니다. 높이 64dp, 왼쪽 뒤로 가기, Top Bar Title 제목 한 줄(넘치면 말줄임), 오른쪽 동작 버튼. 아이콘 버튼은 터치 영역 48dp, 아이콘 24dp, 분필 흰색이며, 아이콘 바깥 끝을 콘텐츠 좌우 여백 24dp에 맞춥니다.

### Main Item Row
(app 모듈 `MainScreen`의 `MainItemRow`) 메인 목록의 도구 행입니다. 44dp 아이콘 상자, Main Item Name 도구 이름, 끝에 석판 꺾쇠색 24dp 꺾쇠. 행 위아래는 재 구분선으로 나눕니다.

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
