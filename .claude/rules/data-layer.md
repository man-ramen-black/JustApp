---
paths:
  - "**/src/**/data/**/*.kt"
  - "**/src/**/*DataStore.kt"
  - "**/src/**/*Repository.kt"
---

# DataStore·Repository

- 모든 로컬 데이터 저장은 `BaseDataStore`를 상속한 DataStore로 구현하고, delegate는 `preferencesDataStore` 대신 손상 파일 복구 핸들러를 넣는 `blackDataStore(name)`으로 만듭니다(핸들러가 없으면 파일이 손상된 뒤 저장이 계속 실패).
    - 예외: 행 단위로 더하고 조회·삭제하는 기록만 Room을 씁니다(DataStore는 기록 하나를 더할 때마다 목록 전체를 다시 씀). `:feature:usagelog`의 `UsageLogDatabase`와 `:feature:todo`의 `TodoDatabase`가 여기에 해당하고, `:feature:studypopup`의 `StudyPopupDatabase`는 옮기면 기존 내용 이관이 필요해 Room을 유지합니다.
- 데이터 저장·조회 클래스는 `Model`이 아닌 `Repository`로 명명합니다.
- `BaseDataStore` 같은 core 기반 클래스에는 어떤 하위 클래스에서도 의미가 있는 공통 함수만 둡니다. 특정 모델을 아는 함수는 그 모델의 함수나 별도 헬퍼에 두고, 하위 클래스가 자기 `flow(KEY)`·`update(KEY, it)`를 넘겨 씁니다. (금지: `BaseDataStore`에 `overlayPositionFlow` 추가, 허용: `OverlayPosition.fromJsonFlow(flow(KEY), DEFAULT)`)
