# 워커 그래프 (Subagent Graph 한국어 사본)

Orca 커뮤니티 플러그인 Subagent Graph 0.4.2의 화면을 한국어로 바꾼 사본입니다.
원본에 없는 기능으로 워커 카드에 그 작업의 한 줄 결과(`worker_done` 제목)를 표시합니다.
오케스트레이션 워커를 탭 종류(터미널·채팅)와 상관없이 보여 주므로, 터미널 탭만 쓰는 환경에서 Claude Trajectory·스레드 카드 대신 씁니다.
폴더에서 설치하면 설치 키가 `local.subagent-graph-ko`가 되며 원본 `chandraliuswanto.subagent-graph`와 Claude Trajectory(`chrisluo5311.claude-trajectory`)를 대체합니다.

## 원본

- 이름: Subagent Graph (`chandraliuswanto.subagent-graph`)
- 원본 버전: 0.4.2
- 사본 버전: `0.4.2-ko.1`
- 미러 커밋: `c8c950fec63f619e2cc923b377918df249722452`
- 미러 태그: `chandraliuswanto/orca-subagent-graph/0.4.2`
- 원본 저장소: [ChandraLiuswanto/orca-subagent-graph](https://github.com/ChandraLiuswanto/orca-subagent-graph)
- 만든 사람: Chandra Liuswanto
- 라이선스: MIT (`LICENSE`, 원본 그대로)
- 복사에서 뺀 파일: README용 `docs/screenshot.png`

## 기능 요약

- 상태 표시줄에 `워커 N개`(작업 중과 탭 열림의 합)를 보여 주고, 누르면 오른쪽 사이드바를 엶
    - 워커가 없으면 숨기고, 응답하는 호스트가 없으면 `워커 ?`
- 패널은 프로젝트별로 묶은 실행(run)마다 코디네이터 아래 워커 트리를 그림
    - 카드 한 장이 워커 하나이며 작업 제목, 상태, 걸린 시간, 에이전트·모델을 표시
    - 같은 워커에 보낸 후속 요청은 한 카드로 합침
    - 카드를 누르면 디스패치·작업·터미널 ID, 시작·끝남 시각, `터미널로 이동` 버튼이 펼쳐짐
- 보기
    - 실시간: 작업 중이거나 탭이 열린 워커가 있는 실행과 최근 1시간 안에 끝난 실행
    - 기록: 24시간, 7일, 30일, 전체 기간
- 상태 칩(작업 중, 탭 열림, 완료, 실패)과 검색으로 거르기
- 데이터는 모두 `orca orchestration worker-list`·`worker-show`·`task-list`·`run-list`로 읽어 Windows·macOS·Linux에서 같게 동작
    - 오케스트레이션 기록을 읽으므로 워커가 터미널 탭이든 채팅 탭이든 상관없음
- 실행 프로필은 `trusted-worker`, 권한은 `settings:own`·`storage:own`(원본과 같음)

## 추가 기능: 카드의 한 줄 결과

- 워커 카드의 작업 제목 아래에 그 작업의 한 줄 결과를 표시
    - 결과는 워커가 `worker_done`으로 보낸 제목(`--subject`), 제목이 비면 본문 첫 줄
    - 넘치면 말줄임하고, 전체 문구는 카드 툴팁과 펼친 상세의 `결과` 줄에 표시
    - 같은 워커에 보낸 후속 요청이 진행 중이면 이전 결과를 지우고, 끝나면 새 결과를 표시
    - 검색어가 결과 문구와도 맞으면 그 카드를 보여 줌
- 읽는 방법
    - 작업 제목을 읽던 `task-list --run <실행>`에 `--full`을 붙여 작업의 `result`(JSON)를 함께 읽음
    - `--full` 출력은 제목 필드가 `task_title`이라 `title`, `task_title`, `display_name` 순으로 읽음
    - 워커가 끝난 뒤 그 실행을 한 번만 다시 읽음(보고 없이 끝난 작업을 매 패스 다시 읽지 않음)
- 바꾼 파일: `src/collect.ts`(`resultSubject`, 결과 읽기), `src/model.ts`(`Row.result`, `Node.result`), `panel/graph.js`, `panel/app.js`, `panel/index.html`, `panel/style.css`, 테스트 `src/collect.test.ts`·`src/model.test.ts`

## 상태 표기

| 원본 값 | 화면 표기 | 뜻 |
|---|---|---|
| `running` | 작업 중 | 디스패치가 아직 끝나지 않음 |
| `idle` | 탭 열림 | 작업은 끝났고 워커 터미널 탭이 열려 있음 |
| `done` | 완료 | 작업이 끝났고 워커 탭이 닫힘 |
| `failed` | 실패 | 디스패치 실패 또는 워커 실패 |

- `idle`은 원본에서 Idle이지만 실제로는 일을 마친 워커이므로 응답 대기로 오해하지 않도록 `탭 열림`으로 씀

## 바꾼 파일

- `orca-plugin.json`: id `subagent-graph-ko`, 이름 `워커 그래프`, 패널 `워커`, 명령·상태 표시줄·설정 문구
- `panel/index.html`: `lang="ko"`, 보기 전환·기간·검색·새로 고침 문구
- `panel/graph.js`: 상대 시각(`5분 전`), 걸린 시간(`2분 10초`), 상태 표기, 카드·상세 문구, 호스트 상태 줄
- `panel/app.js`: 칩·요약·빈 화면·토스트·실행 머리글 문구, 빈 화면 예시 명령의 에이전트를 `pi`에서 `claude`로 변경
- `panel/style.css`: 문장이 둘 이상인 안내를 줄 단위로 보이도록 `white-space: pre-line` 추가
- `src/model.ts`: 상태 표시줄 문구와 툴팁, `메인 에이전트`, `알 수 없는 프로젝트`, `formatDuration`
- `src/worker.ts`, `src/cli.ts`: 화면에 이어지는 오류 문구
- `src/*.test.ts`: 바뀐 문구에 맞춘 기대값(검사 내용은 그대로)

## 원문으로 둔 것

- `Orca`, `CLI`, `orca.exe`, `auto`처럼 제품·명령·설정 값
- 디스패치·작업·터미널 ID, 에이전트·모델 이름, 원본 상태 값(카드 툴팁 괄호 안의 `completed` 등)
- 코드 주석과 식별자, `docs/superpowers/`의 원본 설계 문서

## 개발 명령

```sh
orca plugin validate .claude/orca-plugins/subagent-graph-ko
orca plugin check .claude/orca-plugins/subagent-graph-ko
orca plugin test .claude/orca-plugins/subagent-graph-ko
```

- 저장된 상세 정보와 닫힌 터미널 기록을 지우려면 개발 플러그인에서 `orca plugin dev request . graph.clearCache --json`을 실행
- 0.4.0부터 `storage:own`을 쓰므로 원본에서 넘어올 때 Orca가 승인을 다시 요구함
