---
paths:
  - "**/*.kt"
  - "**/*.kts"
  - "**/res/values*/*.xml"
---

# Kotlin 코드 작성

- 변수명은 언더바(`_`)로 시작하지 않습니다.
- 변수명·함수명에 `btn`, `tv`, `img` 같은 줄임말을 사용하지 않고 전체 단어로 작성합니다.
- 코드에서 타입은 FQCN 대신 `import` 후 단순 이름으로 작성합니다.
- 문(statement)으로 쓰는 `if`는 본문이 한 줄이어도 중괄호를 쓰고 본문을 다음 줄에 씁니다. 한 줄 `if`는 조건과 본문의 경계를 잘못 읽기 쉽습니다. 값으로 쓰는 `if` 식(`val color = if (active) on else off`)은 대상이 아닙니다. (금지: `if (endTime == null) return false`, 허용: `if (endTime == null) {` 다음 줄에 `return false`, 그다음 줄에 `}`)
- 작은 데이터 클래스·enum·sealed 타입은 타입마다 파일을 나누지 않고, 같은 기능에서 함께 쓰는 것끼리 한 파일에 묶습니다. 파일이 잘게 흩어지면 찾기 어렵습니다. (금지: `SendReason.kt`와 `LastSendResult.kt`를 따로 둠, 허용: 전송 관련 모델을 한 파일에 함께 둠)
- KDoc은 Kotlin 표준 형식을 따릅니다. 요약만 있으면 한 줄(`/** select_app_button 클릭 */`)로 쓰고, 세부 사항은 요약 줄에 괄호로 나열하지 않고 빈 줄 뒤 문단으로 씁니다. 링크(`[Name]`)는 관계가 드러나게 문장 안에 쓰거나(`[PackageInstallReceiver]에서 호출`) `@see`로 달며, 요약 끝에 설명 없이 붙이지 않습니다. (금지: `/** 알림 표시(제목 앱 이름, 터치 시 그 앱 실행) [PackageInstallReceiver] */`)
- 화면 문구는 한국어로 쓰고 `strings.xml` 리소스로 둡니다. 기술 용어(`ForegroundService` 등)는 원문 그대로 두고, 영문 대문자 캡션(`TOOL`·`SETTINGS`)과 "할 일"이라는 말은 쓰지 않습니다(필요하면 `Todo`). 설명 문구에는 화면만 보고 알 수 없는 사실(기능이 하는 일, 동작 조건)만 쓰고 조작 방법·다른 화면의 위치·자명한 결과는 쓰지 않습니다. (금지: `꺼짐을 누르면 접근성 설정으로 이동합니다`, 허용: `뒤로 가기 버튼은 접근성 서비스를 켜야 동작합니다.`)
- 화면 문구(`strings.xml`·토스트·알림)는 한 문자열에 문장이 둘 이상이면 마침표 뒤에 공백 대신 `\n`을 넣어 문장마다 줄을 바꿉니다. (금지: `저장된 내용이 없습니다. 내용을 추가한 뒤 저장해주세요.`, 허용: `저장된 내용이 없습니다.\n내용을 추가한 뒤 저장해주세요.`)
- 스레드 전환·비동기·대기는 코루틴으로 작성합니다. `CountDownLatch`·`Thread` 직접 생성·`AsyncTask`를 새로 쓰지 않고, 기존 코드가 옛 방식이어도 본보기로 삼지 않습니다. 다만 옛 방식 코드의 결함은 최소 수정으로 고치고 코루틴으로 옮기지 않으며(테스트 코드도 같음), 그 코드를 통째로 다시 쓸 때나 결함 자체가 옛 방식(`CountDownLatch` 교착 등)일 때만 옮깁니다. 프레임워크가 `Handler`·`Looper`를 직접 요구하는 자리는 예외이며 사유를 주석에 적습니다. `runBlocking`에 메인 디스패처를 넘길 때는 교착을 피하도록 `Dispatchers.Main.immediate`를 사용합니다. suspend 코드에서 예외를 잡을 때는 core `runSuspendCatching`(차례대로 처리하는 대기열은 `SerialEventQueue`)을 쓰고, `catch (e: CancellationException) { throw e }`나 표준 `runCatching`을 직접 쓰지 않습니다(표준 `runCatching`은 취소를 삼키고, 직접 다시 던지면 안쪽 시간 초과가 바깥 코루틴을 조용히 끝냄).
