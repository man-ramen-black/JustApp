# 버그로 보고됐지만 원인이 외부인 증상

## 치지직 PIP 화면이 검게 나옴

- **증상**: 갤럭시 S24(Android 16)에서 치지직 시청 중 제스처로 홈 이동 시 PIP 화면만 검고 소리는 계속 나온다.
- **결론**: JustApp(UsageTimer 오버레이·접근성 서비스)과 무관하다. JustApp 프로세스를 강제 종료하고 접근성 서비스를 모두 끈 상태에서도 재현된다.
- **원인**: 기본 런처가 서드파티(Smart Launcher)이고 제스처 내비게이션일 때, One UI 제스처 처리기가 서드파티 홈 액티비티를 먼저 시작해 치지직이 PIP 전환보다 약 0.75초 먼저 `onPause`를 받는다. 치지직이 그 시점에 백그라운드(오디오 전용) 모드로 바꿔 영상 Surface를 숨긴 뒤 PIP로 들어가 검은 화면이 된다.
    - 기본 런처가 One UI 홈이거나, 홈 키·3버튼 내비게이션이면 정상이다.
- **회피**: 치지직 설정 > 시청 환경 설정 > `백그라운드 재생`을 끄면 같은 조합에서도 정상이다(OFF 3/3 정상, ON 2/2 검은 화면).
- **확인 순서**: 기본 런처와 내비게이션 방식부터 확인한다. 근본 수정은 치지직 쪽 몫이다(`onPause`가 아닌 `onStop`에서 영상 해제, 또는 `PictureInPictureUiState.isTransitioningToPip` 확인).

## 런처 바로가기 목록에 JustApp 바로가기가 없음

- **증상**: Smart Launcher의 위젯 목록과 `아이콘 추가 > 빠른 실행` 목록 어디에도 JustApp 바로가기(메모·수면 루틴·플로팅 On/Off)가 보이지 않는다.
- **원인**: Smart Launcher 위젯 목록은 AppWidget만 보여 준다. 빠른 실행 목록은 ShortcutManager 바로가기(정적·동적)가 있는 앱만 보여 주고, `CREATE_SHORTCUT` 바로가기는 그런 앱의 것만 함께 나온다(Tasker의 `Task 바로가기`). `CREATE_SHORTCUT`만 있는 앱(정적 바로가기 추가 전 JustApp, Unified Remote)은 목록에 아예 없다.
- **대응**: 바로가기는 `res/xml/shortcuts.xml` 정적 바로가기로 제공한다. 세부 사항은 그 파일 주석과 `StaticShortcutsTest`에 있다.

## Orca에서 파일을 열 때 에이전트 세션 탭이 함께 열림

- **증상**: Claude·Codex 터미널 응답 속 파일 경로나 Git Log 링크를 눌러 파일을 열면, 예전에 닫은 Claude·Codex 세션이 새 탭으로 함께 열린다.
- **원인**: Orca가 링크로 파일을 열 때 그 작업 공간을 다시 활성화하고, 활성화할 때 남아 있는 에이전트 세션 기록을 `claude --resume`·`codex resume`으로 되살린다. 에이전트가 턴 도중일 때 `orca terminal close`·`worker-release`로 닫힌 탭과, Claude 백그라운드 작업으로 자기 탭을 닫은 세션은 그 기록이 남는다. 턴이 끝난 뒤 닫은 탭은 되살아나지 않는다.
    - 시험: 턴 도중에 닫은 Claude·Codex 탭과 백그라운드 작업으로 자기 탭을 닫은 Claude 탭 3개가 모두 `orca worktree activate`로 되살아났다. 되살아난 탭을 턴이 끝난 뒤 닫았을 때와, 별도 프로세스에서 턴 종료를 기다려 자기 탭을 닫았을 때는 다시 활성화해도 열리지 않았다.
- **대응**: 근본 수정은 Orca 쪽 몫이다. 이쪽에서는 `~/.claude/hooks/require-agent-idle-before-tab-close.mjs`가 턴 종료 대기 없이 에이전트 탭을 닫는 명령을 막는다. 이미 열린 탭은 `orca terminal wait --terminal <핸들> --for tui-idle && orca terminal close --terminal <핸들>`로 닫는다.
