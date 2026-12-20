# Flightdeck (Flightdeck for Orca 한국어 사본)

Orca 커뮤니티 플러그인 Flightdeck 0.6.0의 화면을 한국어로 바꾸고, 업무용 현황판으로 쓰도록 색과 움직임을 고친 사본입니다.
폴더에서 설치하면 설치 키가 `local.flightdeck-ko`가 되며 원본 `asterysk.flightdeck`을 대체합니다.

## 원본

- 이름: Flightdeck for Orca (`asterysk.flightdeck`)
- 원본 버전: 0.6.0
- 사본 버전: `0.6.0-ko.1`
- 원본 저장소: [asterysk/Orca-Flightdeck](https://github.com/asterysk/Orca-Flightdeck)
- 미러 태그: `asterysk/orca-flightdeck/0.6.0` (커밋 `654c2be`)
- 라이선스: MIT (`LICENSE`, 원본 그대로)
- 원본 설명서: 이 폴더를 처음 추가한 커밋의 `README.md`

## 원본과 다른 점

- 화면 문구, 상태 이름, 시간 단위, 알림, 상태 표시줄, 설정 제목을 한국어로 바꿈. 미션 모드(설정에서 켬)는 원본 영어 용어 그대로 둠
- 카드 제목을 워크스페이스 이름 대신 탭 제목으로 씀. 한 워크스페이스에 세션이 여럿이면 원본은 카드 이름이 모두 같아짐
- 색을 Orca 어두운 테마(Sidebar Contrast)에 맞춘 무채색으로 바꾸고, 상태 색은 채도를 낮춤. 작업 중은 흰빛
- 상태별 움직임 추가
    - 작업 중: 카드 위쪽을 훑는 빛줄기, 상태 배지의 회전 표시, `처리 중` 점 세 개
    - 응답 필요: 카드 테두리가 주황빛으로 숨 쉬듯 밝아짐
    - 방금 완료(3분 이내): 4초마다 카드가 흔들리며 초록빛이 번짐
    - 개수 타일: 숫자가 바뀌면 튀어 오름
    - 자리 이동: 상태가 바뀌어 카드 순서가 달라지면 카드가 옛 자리에서 새 자리로 0.4초 동안 옮겨 감(카드 보기와 네트워크 보기 모두, 네트워크 보기는 도구 칸 묶음과 선도 함께 따라감). 상태가 바뀐 카드가 비켜 주는 카드 위로 지나감
    - macOS의 동작 줄이기를 켜면 모두 멈춤
- 카드에 처리 내용(최근 도구 호출 4건) 추가. `agent.tool.before`·`agent.tool.after` 훅으로 받으며, 훅에서 결과를 돌려주지 않아 도구 호출을 바꾸거나 막지 않음
    - 워커가 다시 시작하면(재설치, Orca 재시작) Claude 세션은 대화 기록(`~/.claude/projects/<프로젝트>/<세션 id>.jsonl`, `CLAUDE_CONFIG_DIR`이 있으면 그 폴더도)의 끝부분에서 최근 도구 호출 30건을 읽어 채움(`src/transcript.mjs`). 끝에서 1MB부터 호출이 모일 때까지 8MB까지 읽고, 훅으로 받은 호출과 겹치는 것은 한 번만 둠. Codex 세션은 대상 아님
- 본 에이전트는 답을 마쳤는데 백그라운드 작업(셸, 모니터, 비동기 서브에이전트)이 턴을 붙잡아 Orca가 작업 중으로 두는 세션을 구분해 보여 줌
    - 상태 표지는 `백그라운드 작업`과 본 에이전트가 끝난 뒤 지난 시간, 처리 중 줄은 `백그라운드 작업이 끝나기를 기다리는 중`
    - 처리 내용 끝과 네트워크 보기 도구 칸에 그 작업을 진행 중으로 붙임(`백그라운드 명령 · <설명>`). 작업은 띄운 도구 호출의 결과(`backgroundTaskId`, Monitor의 `taskId`, 비동기 서브에이전트의 `agentId`)로 알고, 멈추는 호출(`TaskStop`·`KillShell`)이나 전체 상태가 완료로 바뀌면 지움
    - 판정은 상태 이벤트의 본 에이전트 상태(`mainAgent.state`)가 완료인데 전체 상태가 작업 중인 경우. `agents.list`에는 본 에이전트 상태가 없어, 상태 이벤트를 아직 못 받은 Claude 세션은 대화 기록의 턴 끝 표시(`system` `turn_duration`)가 마지막 입력보다 뒤인지로 짐작함
    - 어느 작업이 끝났는지는 플러그인 API로 오지 않아, Claude 세션의 붙잡힌 턴은 갱신(15초)마다 대화 기록 끝 1MB의 작업 끝 알림(`<task-notification>`)과 대조해 끝난 작업을 지움. 붙잡힌 턴을 처음 대조할 때 한 번은 파일 전체에서 아직 도는 백그라운드 명령을 찾음(끝부분 밖에서 띄운 오래 도는 명령용)
    - 대화 기록을 못 읽는 세션(Codex 등)에서 띄운 뒤 본 에이전트가 다시 깨어난 작업은 끝났는지 알 수 없어 진행 중으로 세지 않고 `?`로 표시
- Stream Deck 덱 구역을 화면에서 숨김(코드와 설정은 남음). 원본 덱의 동작 키(RACE, ABORT 등)는 워크스페이스를 만들거나 에이전트를 멈춤
- 오케스트레이션 워커 카드의 제목을 Orca 자동 탭 제목(`worker-task_…`) 대신 작업 제목으로 씀. `agents.list`의 작업 제목이 없으면 `orca orchestration worker-list`로 Run을 찾아 `task-list --run`에서 읽음
- 네트워크 보기 추가(머리글의 `카드 | 네트워크`, 편집기 탭은 네트워크가 기본)
    - 카드 보기와 같은 카드(처리 중 줄, 처리 내용 여러 줄, 토큰 그래프, 토큰과 경과 시간)를 코디네이터 → 워커 → 도구 칸(셸은 명령 요약별, 파일은 `읽기 · worker.mjs`처럼 파일 작업별로 나누고, 스킬·서브에이전트·MCP 등은 종류별로 묶은 최근 15분 호출) 순서로 고정 배치하고 선으로 이음. 카드와 칸은 떠다니지 않고, 상태가 바뀌어 순서가 달라질 때만 새 자리로 옮겨 감
    - 카드와 도구 칸이 창 높이를 채우도록 늘어나고, 처리 내용 줄 수와 도구 칸 수는 그려진 카드 높이에 맞춤
        - 세션이 많아 카드가 낮아지면 처리 중 줄과 토큰 숫자를 빼고 그래프를 처리 내용 오른쪽으로 옮김. 더 낮아지면 브랜치 줄도 빼고 저장소 이름을 제목 앞에 붙임. 어느 밀도에서도 그래프는 남김
        - 오케스트레이션 밖 세션은 카드가 온전히 들어가는 열 수를 골라 여러 열로 둠
    - 도구 호출 시작은 카드 → 도구 칸, 끝은 도구 칸 → 카드로 빛 입자가 지나감. 진행 중 호출과 작업 중 워커의 선은 데이터가 계속 오가고, 오케스트레이션 메일과 지시는 종류 표지(`완료 보고`, `도움 요청` 등)를 단 큰 입자로 지나감
    - 넓은 화면은 오케스트레이션 밖 세션을 오른쪽 빈자리에 두고, 통신 기록을 오른쪽 열에 둠. 좁은 폭은 카드 아래로 워커와 도구 칸을 들여 씀
    - 통신 기록은 기본으로 숨기고, 통계 줄 오른쪽 버튼으로 표시함(마지막 선택 저장). 숨기면 오른쪽 열을 접어 세션 그림이 그 폭을 씀
    - Run의 코디네이터는 `dispatch:` 앞으로 메일을 보낸 터미널(메일 시각)과 `run-list`의 `coordinator_handle`(Run 갱신 시각) 가운데 가장 최근이면서 화면에 카드가 있는 터미널. Orca 재시작으로 코디네이터 탭 handle이 바뀌면 옛 handle의 메일만 남아, 메일만 보면 카드가 없는 옛 handle을 골라 그 Run의 선이 모두 빠졌음
    - 오케스트레이션 정보는 플러그인 API에 없어, 네트워크 보기가 열려 있을 때만 워커가 Orca CLI(`terminal list`, `orchestration inbox`·`worker-list`·`run-list`)를 읽음. 실패는 알림 없이 플러그인 로그에만 남김
    - 화면을 새로 열면 워커가 읽어 둔 연결 자료를 먼저 받아 그리고, 새 조회는 뒤에서 진행함(`mc.net`의 `{ cached: true }`). 읽어 둔 자료가 없으면 2.5초까지 기다린 뒤 그림. 연결 자료 없이 먼저 그리면 오케스트레이션 묶음이 풀렸다가 다시 묶이기 때문
- 카드의 브랜치 줄 앞에 저장소 이름 표지를 붙임. 저장소 이름은 Orca 프로젝트 이름이고, 폴더 작업 공간은 작업 공간 이름
- 카드의 브랜치를 세션이 실제로 일하는 폴더의 브랜치로 바꾸고, 한 줄 보기에도 브랜치 표지를 붙임. 한 줄 보기 표지는 앞의 버전 묶음(`1.10.1/`)을 떼고, 마우스를 올리면 전체 브랜치와 그 폴더 경로가 보임
    - Orca가 주는 브랜치는 작업 공간(기본 체크아웃) 것이라, 기본 체크아웃에서 띄운 뒤 `EnterWorktree`로 워크트리에 옮겨 간 세션도 기본 체크아웃 브랜치로 보였음
    - Claude 세션은 대화 기록이 줄마다 적는 작업 폴더(`cwd`)와 브랜치(`gitBranch`) 가운데 마지막 값을 갱신(15초)마다 읽음(`src/transcript.mjs`의 `lastLocation`, 파일 크기가 그대로면 다시 읽지 않음). 대화 기록이 없는 세션(Codex 등)은 작업 공간 브랜치 그대로
    - Bash에서 `cd`만 하거나 절대 경로로 다른 워크트리를 다루는 세션은 세션 작업 폴더가 바뀌지 않아 시작 폴더 브랜치로 보임
- 응답 필요 목록(답 입력 칸과 `보내기` 버튼이 있던 상자)을 뺌. 목록 내용만으로는 답할 수 없어 그 세션에서 직접 답하므로 자리만 차지함. 응답 필요 세션은 개수 타일과 카드 상태로 보이고, 카드를 누르면 그 터미널로 옮겨 감. 화면에서 답을 보내던 워커의 `mc.reply` 처리기도 뺌(덱의 ANSWER 키가 쓰는 스냅숏의 `queue`는 남김)
- 카드에서 응답 필요·실패·완료 세션은 같은 상태 안에서 그 상태로 오래 있었던 것부터 위에 둠(원본은 호출 부호순). 상태 묶음 순서(응답 필요 → 실패 → 작업 중 → 완료 → 대기)는 원본 그대로이고, 작업 중·대기는 턴마다 시작 시각이 바뀌어 순서가 흔들리므로 호출 부호순으로 둠
- 탭이 가려진 동안(`document.hidden`)은 스냅숏과 연결 자료를 받아도 카드를 다시 그리지 않고, 다시 보일 때 한 번에 그림(이때는 자리 이동을 보여 주지 않음). 편집기 탭은 가려진 동안 3초 주기 스냅숏 요청도 멈추고 다시 보일 때 새로 읽음
    - 가려진 탭은 브라우저가 그리기를 멈춰 상태별 움직임과 선 그리기 비용은 없지만, 스냅숏마다 카드 HTML을 다시 만드는 비용이 남았음
    - Orca 문서상 유지한 페이지는 가려졌다는 신호를 받지 못할 수도 있어, 그때는 이전처럼 바로 그림
- Windows에서 Orca CLI를 찾지 못하던 문제 수정
    - 원본은 macOS 설치 경로와 `/bin/zsh -lc 'command -v orca'`로만 CLI를 찾아, Windows에서는 네트워크 보기의 CLI 조회가 모두 `orca command line not found`로 실패함(코디네이터와 워커가 한 묶음으로 이어지지 않고, 워커 카드 제목도 작업 제목으로 바뀌지 않음)
    - Windows면 Orca.exe 옆의 `resources/bin/orca.exe`를 찾고, 없는 `/bin/zsh`는 부르지 않음. PATH의 `orca.cmd`는 셸 없이 실행할 수 없어 쓰지 않음. macOS 찾는 순서는 원본 그대로
    - `scripts/build-editor.mjs`가 CRLF로 체크아웃된 `panel/index.html`에서도 편집기 탭을 만들게 함
- 사이드바 패널에 `whenHidden: "keep"`을 둬 다른 사이드바 패널로 바꿨다가 돌아와도 패널을 다시 로드하지 않음(Orca 1.4.291 이상이라 `engines.orca`도 올림). Orca는 숨긴 패널을 가장 최근 것 하나만 30분까지 유지함

## 파일별로 바꾼 곳

| 파일 | 바꾼 곳 |
|---|---|
| `orca-plugin.json` | id `flightdeck-ko`, 버전, 설명·명령·설정 제목 한국어화, `contributes.hooks` 추가, 패널 `whenHidden`, `engines.orca` |
| `panel/index.html` | 색 변수, 글꼴, 애니메이션 CSS, 카드 그리기(`conHtml`: 제목·저장소 표지·처리 내용·흔들림, 두 보기가 함께 씀), 문구, 네트워크 보기(`NET` 모듈), 응답 필요 목록 뺌, 브랜치 표지(한 줄 보기 `br-c`, 폴더 경로 풍선 도움말) |
| `editor/index.html` | `scripts/build-editor.mjs`로 `panel/index.html`에서 생성 |
| `scripts/build-editor.mjs` | 편집기 탭 제목, CRLF 줄 끝과 Windows 경로 대응 |
| `src/orcacli.mjs` | Windows CLI 후보(`windowsCandidates`) |
| `src/fleet.mjs` | 상태 이름, 활동 기록 문구, 탭 제목 우선 이름, 워커 작업 제목, `describeTool`·`toolNode`·`toolStep`, 스냅숏의 `steps`·`tabTitle`, 백그라운드 작업(`backgroundTask`, 스냅숏의 `held`·`heldMs`·`bg`), 스냅숏 정렬(오래 기다린 세션 먼저), 스냅숏의 `branch`·`cwd`(세션 작업 폴더 우선, `locationTargets`·`setLocation`) |
| `src/transcript.mjs` | 새 파일. Claude Code 대화 기록에서 최근 도구 호출, 백그라운드 작업과 그 끝 알림, 턴 끝 표시, 마지막 작업 폴더와 브랜치를 읽음 |
| `src/network.mjs` | 새 파일. CLI 터미널 handle을 카드에 맞추고 코디네이터·워커 선과 메일을 계산(`mapHandles`·`buildNet`) |
| `src/worker.mjs` | 알림·상태 표시줄 문구, 도구 호출 훅 등록, `mc.net` 핸들러(읽어 둔 자료 먼저 주기 포함), 워커 작업 제목 조회, 갱신마다 대화 기록 반영(`syncHistory`, 세션 작업 폴더와 브랜치 포함), `mc.reply` 핸들러 뺌 |
| `scripts/net-preview-init.js` | 새 파일. 브라우저에서 네트워크 보기를 미리 볼 때 넣는 가짜 자료. 주소 해시로 세션 구성을 바꾸고, 세션을 워커처럼 상태순으로 놓음. `__MC_PREVIEW_SET__(key, 상태)`로 상태를 바꿔 자리 이동을 볼 수 있음 |
| `tests/*.test.mjs` | 한국어 문구 기대값, 처리 내용 테스트, `network.test.mjs`(네트워크 자료·`mc.net`·워커 작업 제목), `transcript.test.mjs`(대화 기록 읽기와 반영), `orcacli.test.mjs`(Windows·macOS CLI 찾기) |

## 권한

- 실행 프로필(`trusted-worker`)과 `capabilities`는 원본과 같음
- 원본에 없는 `contributes.hooks`(`agent.tool.before`·`agent.tool.after`)를 더함. 설치할 때 Orca가 승인 지문을 다시 요구함

## 원본을 따라갈 때

- 원본이 `src/orcacli.mjs`의 CLI 찾기를 고치면 Windows `orca.exe` 후보가 남아 있는지 확인한다.
- `panel/index.html`을 고친 뒤 `node scripts/build-editor.mjs`로 `editor/index.html`을 다시 만든다. 테스트가 두 파일이 같은지 확인한다.
- 반복 애니메이션은 카드의 `--ph`(현재 시각 기준 음수 지연)로 위상을 맞춘다. 화면이 3초마다 카드를 다시 그려도 움직임이 처음부터 다시 시작하지 않는다.
- Orca 플러그인 API의 `agents.list`는 에이전트의 마지막 응답을 주지 않는다(1.4.312 기준). 처리 내용은 도구 호출 훅으로만 채운다.
- Orca 내부 상태에는 턴을 붙잡은 백그라운드 명령 목록(`backgroundCommands`, 최대 4개)이 있지만 플러그인 API로는 오지 않는다(1.4.312 기준). 백그라운드 작업 목록은 도구 호출 결과로 따로 모으고, `src/fleet.mjs`의 `backgroundTask`가 Orca와 같은 필드로 작업 id를 고른다.
- 대화 기록 읽기는 Claude Code의 기록 형식(`tool_use`·`tool_result`·`toolUseResult.backgroundTaskId`·`<task-notification>`·`system` `turn_duration`)에 기댄다. Claude Code가 형식을 바꾸면 `src/transcript.mjs`와 `tests/transcript.test.mjs`를 맞춘다.
- `orca orchestration task-list`는 터미널 환경 변수가 없는 플러그인 워커에서 `--run` 없이 부르면 실패한다(1.4.312에서 직접 돌려 봄). 워커 작업 제목은 `--run <id>`로 읽는다.
- 네트워크 보기를 브라우저에서 고칠 때는 `editor/index.html`을 열기 전에 `scripts/net-preview-init.js`를 넣는다(Playwright `page.addInitScript`).
    - 주소 해시로 세션 구성을 바꾼다. `#g=4,3&s=2`는 오케스트레이션 두 개(워커 4명, 3명)와 묶음 밖 세션 2개이고, 해시가 없으면 `g=4&s=2`다.
    - 카드나 도구 칸 CSS를 바꾸면 세션 수가 다른 해시 여러 개와 창 크기 여러 개에서 세로 스크롤이 생기지 않는지 본다. 행 높이는 CSS 격자(`grid-auto-rows:1fr`)가 나누고, 카드 밀도와 처리 내용 줄 수, 도구 칸 수는 `NET.measure`가 그린 뒤 재서 정한다.
