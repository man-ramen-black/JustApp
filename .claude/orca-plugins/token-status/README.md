# 토큰 현황

cswap에 등록된 Claude 계정 전부와 Codex의 한도별 사용률을 Orca 아래쪽 상태 표시줄과 오른쪽 사이드바 패널에 늘 보여 주는 자체 플러그인이다. 원본 플러그인은 없다.

## 화면

- 상태 표시줄: `Claude 62% · Codex 20%`
  - Claude는 cswap에서 사용 중인 계정의 가장 높은 사용률, Codex는 가장 높은 사용률이다.
  - Codex 한도 조회 모듈(`codexLimitsModule`) 파일이 없는 PC는 Codex를 쓰지 않는 것으로 보고 `Claude 62%`만 표시한다. 패널에도 Codex 카드와 조회 실패 안내가 나오지 않는다.
  - 색은 가장 위험한 한도를 따른다. 초기화 전에 소진할 것으로 보이면 빨강, 80% 이상이거나 조회에 실패한 원본이 있으면 노랑이다.
  - 마우스를 올리면 조회 실패와 한도별 사용률·추세가 보인다. Orca가 tooltip을 256자로 제한해 넘치는 줄은 개수로 줄인다.
  - 누르면 Hammerspoon 사용량 오버레이(`~/git/token-usage-widget`, 단축키 `⌃⌥⌘U`와 같은 창)를 열거나 닫는다. 오른쪽 사이드바 패널은 사이드바의 `gauge` 아이콘이나 명령 팔레트의 `토큰 현황: 오른쪽 사이드바 보이기 또는 숨기기`로 연다.
  - Hammerspoon이 없는 PC(Windows 등)에서는 누르면 오른쪽 사이드바를 열거나 닫는다.
- 패널: 계정·한도마다 카드 하나
  - 사용률, 지금 시점의 균등 사용 기준, 추세(소진 예상 시각 또는 초기화까지 버팀), 초기화 시각(한국 시간과 요일, 남은 시간)을 보여 준다.
  - 소진 위험이 큰 한도가 맨 위에 온다. 순서는 소진 예상이 빠른 순, 그다음 균등 기준보다 많이 쓴 순이다.
  - 사용률 0%인 한도(쓰지 않은 모델별 주간, 창이 시작되지 않은 5시간)는 `사용하지 않은 한도 N개` 묶음에 접어 두고, 상태 표시줄 tooltip에서도 뺀다.
  - 새로 고침 버튼은 자동 간격과 상관없이 바로 조회한다.

## 원본 자료

| 대상 | 읽는 방법 |
|---|---|
| Claude 계정 | `cswap list --json`의 계정별 `usage.fiveHour`·`sevenDay`·`scoped`(모델별 주간). cswap이 준 `expectedPct`·`projectedExhaustionAt`·`willLastToReset`을 그대로 쓴다. |
| Codex | home-agent `briefing/ai-limits.mjs`의 `readCodexLimits()`(`codex app-server`의 `account/rateLimits/read`). 한도 사용률과 무료 초기화 크레딧만 읽는다. |

- cswap이 예상치를 주지 않는 창(Claude 5시간, Codex 전부)은 지금까지의 평균 속도가 이어진다고 보고 선형으로 계산한다. 창 길이의 5%가 지나기 전에는 표본이 적어 소진 예상을 보류한다.
- `readCodexLimits`의 기본 실행 파일(`process.execPath`)은 플러그인 워커 안에서 Orca 실행 파일일 수 있어, PATH에서 찾은 `node`를 넘긴다. `codexEntry`는 `ai-limits.mjs`와 같은 방식으로 home-agent `codex-exec.mjs`에서 읽는다.

## 사용량 오버레이 여닫기

- 오버레이 위젯이 `~/.hammerspoon/init.lua`에서 불러올 때 만드는 전역 함수 `tokenUsageWidgetToggle()`을 hs CLI(`hs -q -t 10 -c …`)로 부르고, 토글 뒤 보이는지 출력받아 `사용량 오버레이를 열었습니다/닫았습니다`로 알린다. 위젯 저장소는 고치지 않는다.
- hs CLI는 `/Applications/Hammerspoon.app/Contents/Frameworks/hs/hs`, `/opt/homebrew/bin/hs`, `/usr/local/bin/hs` 순으로 찾는다. 하나도 없거나 macOS가 아니면 Hammerspoon이 없는 PC로 보고 사이드바를 토글한다.
- hs는 stdin이 열린 파이프면 `-c` 실행 뒤 stdin 명령을 기다리므로 실행 직후 stdin을 닫는다.
- Hammerspoon이 꺼져 있거나 위젯이 불러와지지 않았으면 hs 오류 첫 줄을 알림으로 보여 주고 플러그인 로그에 남긴다.

## 갱신 주기

- 기본 5분, 설정에서 2\~60분으로 바꾼다. Orca 시작 15초 뒤 첫 조회를 한다.
- 한 번 조회할 때 `cswap` 한 번과 `codex app-server` 프로세스 하나를 띄운다. 2026-12-13 이 PC가 커밋 메모리 고갈로 멈춘 뒤 상태 표시줄 갱신을 5초로 늘린 것과 같은 이유로, 프로세스를 띄우는 조회는 분 단위로만 돌린다.
- 조회가 끝나기 전에 다시 요청하면 새로 띄우지 않고 진행 중인 조회를 기다린다.
- 마지막 결과는 플러그인 저장소에 남겨, Orca를 다시 켜면 첫 조회 전에도 직전 값이 보인다.
- 상태 표시줄 항목이 있는 플러그인은 켜져 있는 동안 Orca가 워커를 계속 띄워 두므로 패널을 닫아도 주기 조회는 이어진다.

## 설정

| 키 | 기본값 | 뜻 |
|---|---|---|
| `refreshMinutes` | 5 | 자동 새로 고침 간격(분) |
| `cswapPath` | 빈 값 | 비우면 `~/.local/bin/cswap.exe`, 없으면 PATH의 `cswap` |
| `codexLimitsModule` | `~/home-agent/briefing/ai-limits.mjs` | Codex 한도 조회 모듈(파일이 없으면 Codex를 빼고 표시) |

## 권한

- `execution: trusted-worker`: cswap, Codex app-server, Hammerspoon hs CLI를 실행한다.
- `workspace:write`: `commands.run`으로 오른쪽 사이드바를 토글하는 데만 쓴다(사이드바 명령, Hammerspoon이 없는 PC의 상태 표시줄 클릭).
- `storage:own`·`settings:own`: 마지막 결과 저장과 설정 읽기.

## 파일

| 파일 | 내용 |
|---|---|
| `src/limits.ts` | 조회 결과를 표시 행으로 바꾸는 순수 함수(균등 기준, 소진 예상, 정렬, 상태 표시줄 문구) |
| `src/sources.ts` | cswap 실행, ai-limits 모듈 불러오기, cswap·node 경로 해석 |
| `src/overlay.ts` | hs CLI로 Hammerspoon 사용량 오버레이 여닫기 |
| `src/worker.ts` | 주기 조회, 저장, 상태 표시줄 갱신, 패널 요청 응답 |
| `src/panel.tsx` | 사이드바 패널(Orca components) |
| `src/protocol.ts` | 패널과 워커가 함께 읽는 형식 |

## 검증

```
orca plugin validate .claude/orca-plugins/token-status
orca plugin check .claude/orca-plugins/token-status
orca plugin test .claude/orca-plugins/token-status
```
