# 상태 표시줄 (claude-hud)

Claude Code 상태 표시줄에 [claude-hud](https://github.com/jarrodwatts/claude-hud) 정보(모델, effort, 프로젝트, 브랜치, 컨텍스트, 사용량, 세션 시간)와 로그인 계정(이메일, Vertex 세션이면 Vertex 프로젝트)을 보여 준다.

상태 표시줄은 사용자 레벨(`~/.claude`) 설정이라 모든 프로젝트에 적용된다. 이 폴더는 그 설정을 다른 PC에 똑같이 옮기기 위한 원본과 설치기다.

## 구성

| 파일 | 역할 |
|---|---|
| `install.mjs` | 사용자 레벨 설치기 |
| `statusline.mjs` | 상태 표시줄 진입 스크립트(`~/.claude/statusline/statusline.mjs`로 복사). claude-hud를 같은 프로세스에서 실행하고 계정 줄을 덧붙임 |
| `claude-hud-config.json` | HUD 표시 항목 설정(`~/.claude/plugins/claude-hud/config.json`) |

## 계정 줄

- claude-hud에는 로그인 계정 표시 항목이 없고 `customLine`은 고정 문자열만 받아, 진입 스크립트가 HUD 출력 뒤에 `~/.claude.json`의 `oauthAccount.emailAddress`를 덧붙인다.
- `CLAUDE_CODE_USE_VERTEX`가 켜진 세션은 구독 계정을 쓰지 않으므로 이메일 대신 Vertex 프로젝트를 보여 준다.

## 갱신 주기와 실행 시간

- `refreshInterval`은 30초다. 상태 표시줄은 Claude 세션마다 이 주기로 `bash`·`node`·`git` 7\~8개를 새로 띄우고, 한 번에 CPU를 약 0.3초 쓴다. 대화가 바뀔 때의 갱신은 이 주기와 별개라, 주기는 쉬는 세션의 시간·사용량 표시만 맞추면 된다.
    - 5초일 때 세션 4개에서 분당 28\~41번 실행됐고, 새 프로세스마다 Defender 검사가 붙어 PC 부하를 늘렸다.
- HUD 실행 전체에 시간 제한을 따로 두지 않는다. Claude Code 상태 표시줄 설정에 시간 제한 항목이 없고, claude-hud가 띄우는 `git` 호출마다 1\~2초 제한이 있다.

## 새 PC 설치

1. 이 저장소를 Claude Code로 열고 신뢰를 허용한다. 프로젝트 설정(`.claude/settings.json`)이 HUD 플러그인 설치를 안내한다.
2. 저장소 루트에서 설치기를 실행한다.
   ```
   node .claude/statusline/install.mjs
   ```
   - 진입 스크립트 복사, `~/.claude/settings.json`의 `statusLine`과 플러그인 등록(기존 파일은 `settings.json.bak-statusline`으로 백업), HUD 설정 반영을 한 번에 한다.
   - 예전 Clawd 마스코트 상태 표시줄이 남아 있으면 렌더 스크립트(`~/.claude/statusline/clawd-quadrant.mjs`)를 지우고 마스코트 플러그인(`claude-code-mascot-statusline`)을 끈다.
   - HUD 플러그인이 아직 없으면 설치할 `/plugin` 명령을 알려 준다. 설치한 뒤 설치기를 한 번 더 실행한다.
   - 여러 번 실행해도 결과가 같다.
3. Claude Code를 재시작한다.

## 수정과 미리 보기

- HUD 표시 항목은 `claude-hud-config.json`, 계정 줄은 `statusline.mjs`를 고치고 설치기를 다시 실행한다.
- 막대 글자와 색은 `colors`(`barFilled`·`barEmpty`는 글자 하나, 색은 이름·256색 번호·`#rrggbb`)로 바꾼다. 빈 칸은 플러그인이 늘 흐리게 칠하고, 막대 길이는 터미널 너비(100칸 이상 10, 60칸 이상 6, 그 밖 4)로 정해져 설정이 없다.
- 미리 보기:
  ```
  echo '{"cwd":".","model":{"display_name":"Opus"},"effort":{"level":"high"}}' | node ~/.claude/statusline/statusline.mjs
  ```
