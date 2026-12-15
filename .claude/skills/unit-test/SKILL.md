---
name: unit-test
description: 이 저장소 컨벤션(BaseTest 상속, MockK, test_NN_ + GWT)에 맞춰 JVM 유닛 테스트(`src/test`)를 작성한다. ViewModel·Repository·DataStore·유틸 클래스의 "유닛 테스트", "단위 테스트", "테스트 코드 작성해줘", "테스트 케이스 추가해줘"를 요청하면 반드시 사용한다. 기기에서 화면을 띄우는 계측 테스트(`src/androidTest`)는 `ui-test`(Fragment)·`compose`(Compose 화면) 스킬이 담당한다.
argument-hint: [대상 클래스명 또는 파일 경로]
---

# 유닛 테스트 작성 스킬

`$ARGUMENTS`의 유닛 테스트를 저장소 컨벤션에 맞게 작성한다. 기준 예시: `feature/usagetimer/src/test/java/com/black/feature/usagetimer/ui/UsageTimerViewModelTest.kt`(ViewModel), `feature/usagetimer/src/test/java/com/black/feature/usagetimer/data/UsageTimerRepositoryTest.kt`(Repository).

## 작업 순서

1. **대상 읽기**: 생성자 의존성, public 함수, `uiState` 등 상태 흐름, `sendEvent`로 보내는 이벤트, `init`에서 도는 비동기 로드를 파악한다.
2. **작성**: 아래 규칙.
3. **실행·통과 확인**:
   ```
   ./gradlew :feature:usagetimer:testDebugUnitTest --tests "com.black.feature.usagetimer.ui.UsageTimerViewModelTest"
   ```
   다른 모듈 대상이면 그 모듈의 작업(`:app:testDebugUnitTest`, `:core:testDebugUnitTest` 등)을 쓴다.

## 클래스 구조

- **`com.black.test.BaseTest`를 상속한다**(`:test` 모듈). Robolectric 러너, `MockKRule`(`@MockK` 필드 초기화), `TestDispatcherRule`(`Dispatchers.Main`을 `StandardTestDispatcher`로 교체), `android.util.Log` 정적 목업, `after()`의 `unmockkAll()`을 제공하므로 하위 클래스에서 다시 선언하지 않는다.
- `@FixMethodOrder(MethodSorters.NAME_ASCENDING)`를 달아 `test_01`·`test_02` 순번이 실행 순서가 되게 한다(상속되지 않으므로 클래스마다 단다).
- 생성자로 `CoroutineScope`를 받는 ViewModel(예: `TextEditorViewModel`의 `mainScope`)은 `TestScope(testDispatcherRule.testDispatcher)`를 넘겨 테스트 스케줄러에 묶는다.
- 기다리지 않고 띄우는 코루틴(ViewModel의 `launch`, 모으는 Flow의 `flowOn`)이 `Dispatchers.IO`를 직접 쓰면, 주 생성자에 `ioDispatcher: CoroutineDispatcher`를 받고 `@Inject` 보조 생성자가 `Dispatchers.IO`를 넘기게 바꾼 뒤 테스트에는 `testDispatcherRule.testDispatcher`를 넘긴다(본보기 `MainViewModel`·`MainViewModelTest`). 실제 IO 스레드에서 도는 코루틴은 테스트 스케줄러가 기다리지 못해 검증이 먼저 끝난다. suspend 함수 안의 `withContext`는 `runTest`가 기다리므로 해당하지 않는다.
- `EventViewModel.launch`는 `viewModelScope`(Main)에서 돌므로, 상태 변화를 확인하기 전에 `waitCoroutine()`으로 대기열을 비운다. `init` 로드가 있는 ViewModel은 생성 헬퍼(기준 예시의 `createViewModel`)에서 바로 대기한다.

## 테스트 함수 스타일

- 함수명 `test_{2자리순번}_{camelCase 동작}` (예: `test_02_selectAppsSavesAndUpdates`)
- KDoc: 한 줄 요약 + `Given:`/`When:`/`Then:` 한 줄씩
- 본문: `/** Given **/`, `/** When **/`, `/** Then **/`로 구획한다. 두 단계가 한 줄로 겹치면 `/** Given / When **/`로 합친다.
- 모든 테스트 함수는 suspend 호출 여부와 상관없이 `= runTest { }`로 감싼다. `runTest`는 `Dispatchers.Main`의 테스트 스케줄러를 같이 쓰므로 동기 코드·`waitCoroutine()`·Robolectric 루퍼 `idle()` 결과는 그대로이고, 본문이 끝난 뒤 남은 코루틴을 진행시키는 점만 다르다.
    - 금지: `fun test_01_activeResolvesActiveTile() { ... }`, `fun test_01_activeResolvesActiveTile() = runBlocking { ... }`
    - 허용: `fun test_01_activeResolvesActiveTile() = runTest { ... }`
- 실제 모양은 기준 예시의 `test_17_updatePositionFailureShowsToast`(이벤트 수집)·`test_25_updatePauseDurationSavesValidInput`(상태와 호출 검증)를 본다.

## 검증 패턴

- **이벤트**: `sendEvent`는 구독자가 없으면 이벤트를 쌓아 두고 첫 구독자에게 순서대로 넘긴다. 그래서 동작을 호출한 뒤 `:test` 모듈의 `viewModel.events.collectValues(n)`으로 수집해도 된다. 받을 개수(`n`)는 정확히 맞춘다. 많으면 테스트가 끝나지 않고 대기한다. 이벤트가 0개일 수 있으면 `collectDuring(viewModel.events) { 동작 }`으로 동작 전에 구독해 모두 받는다. 테스트 클래스마다 수집 헬퍼를 따로 만들지 않는다.
- **결과값과 호출을 함께 검증한다.** 상태값만으로 분기 결과를 단정하지 말고, 그 결과가 의존성 호출 인자로 전달되면 `coVerify { repository.save(기대값) }`로 인자까지 확인한다.
- **조기 반환 케이스**는 정상 흐름에서 호출됐어야 할 후속 호출이 없었음을 `coVerify(exactly = 0) { ... }`로 명시한다.
- **같은 조건의 호출 검증은 한 블록으로 묶는다.** `verify`와 `verify(exactly = 0)`처럼 조건이 다를 때만 나눈다.
- **값과 Flow를 함께 노출하는 의존성**을 목업할 때는 하나의 `MutableStateFlow`에서 둘을 파생해 값이 어긋나지 않게 한다(아래 이름은 예시).
  ```kotlin
  val name = MutableStateFlow("")
  every { repository.nameFlow } returns name
  coEvery { repository.getName() } answers { name.value }
  ```
- 선택 변경을 검증할 때는 기본 선택과 구분되도록 두 번째 이상 항목을 쓴다.

## 레이어별 포인트

| 대상 | 방식 |
|---|---|
| Repository·DataStore | 목업하지 않고 `ApplicationProvider.getApplicationContext<Context>()`로 실제 DataStore를 쓴다. 테스트 간 격리를 위해 `@Before`에서 저장소를 초기화한다 |
