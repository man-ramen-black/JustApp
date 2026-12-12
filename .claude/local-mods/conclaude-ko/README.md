# 요청 목록 (conclaude-ko)

한 세션에서 보낸 요청을 대화 옆 창에 모아 보여 주는 모드다. 요청마다 답변 한 줄 요약이 붙고, 요청을 누르면 대화가 그 요청 위치로 스크롤되며, `이어서`를 누르면 그 요청을 붙인 초안이 입력창에 들어간다.

[walangstudio/conclaude](https://github.com/walangstudio/conclaude) 0.2.0(커밋 `d4a740b`, MIT)을 복사해 고친 로컬 사본이다. 플러그인 이름과 `$.state` 키는 `conclaude-ko`로 바꿨고, 명령은 원본과 같은 `/conClaude`다.

```
요청 목록                      요청 3개 · 진행 중 1개
찾기  저장된 세션  지우기  닫기
────────────────────────────────────────
1 로그인 버그 고쳐줘                 이어서
  ✓ 인증의 null 확인을 고침. · 13:41 · 2분 5초
2 테스트 돌려줘                      이어서
  ↳ …요약 중
3 배포 스크립트 정리해줘             이어서
  ↳ …작업 중
```

## 쓰는 법

- `/conClaude`: 창 열기, 열려 있으면 닫기
- `/conClaude 12`: 대화를 12번 요청 위치로 스크롤
- 요청 줄을 누르면(또는 Tab으로 옮겨 Enter) 대화가 그 요청 위치로 스크롤된다. 대화 스크롤은 `"tui": "fullscreen"`에서만 된다.
- `이어서`를 누르면 입력창에 아래 초안이 들어간다. 입력창에 쓰던 내용이 있으면 넣지 않는다.
  ```
  이전 요청에 이어서 진행:
  - 이전 요청: <요청 한 줄, 300자까지>
  - 그때 답변 요약: <끝난 요청일 때만>
  - 추가 요청:
  ```
  - 창이 키보드를 쥐고 있으면 Esc로 입력창에 돌려준 뒤 추가 요청을 쓰고 Enter를 누른다. Esc는 창을 닫지 않는다.
- 창 안의 키(창이 키보드를 쥐었을 때)
  - `f` 찾기: 요청 내용, 번호(`#12`), 보낸 시각(`14:`)
  - `v` 이 세션과 저장된 세션 전환
  - `x` 이 세션 목록 지우기(먼저 묻는다)
  - `q` 창 닫기
  - 저장된 세션 안: `b` 목록으로, `c` `claude --resume` 명령 복사, `d` 세션 지우기

터미널 폭이 110칸 이상이면 창이 대화 오른쪽에 붙고, 좁으면 입력창 위에 놓인다.

## 목록에 오르는 요청과 상태

- 사람이 입력창이나 원격 제어로 보낸 요청만 오른다. 슬래시 명령, `claude -p`, 다른 플러그인이 보낸 요청은 오르지 않는다.
- Orca가 입력창으로 넣는 알림(`You have N orchestration message...`, `Orca restarted, so your previous reply was cut off...`)은 오르지 않는다.
- 상태 표시
  - `대기`: Claude가 아직 시작하지 않음
  - `…작업 중`: Claude가 답하는 중
  - `…요약 중`: 답변이 끝나 한 줄 요약을 만드는 중
  - `✓ <요약>`: 끝남. 뒤의 `· 13:41 · 2분 5초`는 보낸 시각과 답을 기다린 시간(대기열 시간 포함)
  - `(중단됨)`은 노란색, API 오류는 빨간색

## 한 줄 요약과 비용

- 답변에 `TL;DR:` 줄이 있으면 그 줄을 쓰고, 120자 이하 한 줄 답변은 답변 자체를 쓴다. 둘 다 아니면 Claude Haiku(effort low)를 답변마다 한 번 불러 답변과 같은 언어로 한 문장을 받는다. 호출이 실패하면 답변 앞부분을 쓴다.
- 모드가 켜진 모든 세션(워커 세션 포함)에서 요약한다.

## 저장 위치

- 세션마다 `~/.conclaude/sessions/<sessionId>.json`(요청과 요약)과 `<sessionId>.answers.json`(답변 원문)에 저장한다. `claude --resume`으로 세션을 이으면 목록이 돌아온다.
- 세션당 최근 요청 200개를 남긴다. 답변은 하나에 2만 자까지, 세션당 최근 답변을 80만 자까지 남긴다.
- 모드를 설치한 뒤 보낸 요청부터 오른다.

## 원본에서 바꾼 곳

- `.claude-plugin/plugin.json`, `types/index.d.ts`: 이름 `conclaude-ko`, 버전 `0.2.0-ko.N`, 상태 계약 키
- `hooks/register.tsx`
  - 창 제목(`요청 목록`), 버튼, 상태, 토스트, 날짜(`오늘`·`어제`·`10월 2일`), 걸린 시간(`2분 5초`) 문구를 한국어로 바꿈
  - 조작 방법만 알려 주던 안내 줄을 뺌
  - Haiku 요약 지시에 답변과 같은 언어로 쓰라는 조건을 더함
  - `이어서` 버튼(`continueDraft`, `continueFrom`), 데스크톱 상세 화면에도 같은 버튼
  - 터미널 요청 줄을 한글 두 칸 기준으로 자름(`oneLineCells`), 원본은 글자 수로 잘라 한글 요청이 줄을 넘침
  - 창을 열 때 `closeOnEscape`를 빼서 Esc가 키보드만 입력창에 돌려줌
  - Orca 알림을 목록과 대화 행 연결에서 뺌(`isOrcaNotice`)
- `tests/conclaude.test.tsx`: 바뀐 문구에 맞춘 기대값, 더한 기능의 테스트

## 설치와 확인

설치는 상위 폴더의 설치기로 한다(`.claude/local-mods/README.md`).

```
node .claude/local-mods/install.mjs
claude plugin validate .claude/local-mods/conclaude-ko
claude plugin test .claude/local-mods/conclaude-ko
```

설치한 뒤 실행 중인 세션에서는 `/reload-plugins`를 실행해야 창이 뜬다. Claude Code 2.1.346에서 확인했다.

## 라이선스

원본과 같은 MIT, © walangstudio. 원문은 `LICENSE`에 있다.
