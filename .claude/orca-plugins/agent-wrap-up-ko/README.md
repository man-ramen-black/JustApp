# 세션 마무리 (agent-wrap-up 한국어 사본)

Orca 커뮤니티 플러그인 `zjarlin.agent-wrap-up` 0.4.9의 화면 문구를 중국어에서 한국어로 바꾼 사본입니다. 코드 동작은 원본과 같습니다.

- macOS 전용인 마무리 창(Swift로 만든 AppKit 창)은 Windows에서 뜨지 않으며, 창 코드는 문구만 바꾸고 원본 그대로 둡니다.
- 폴더에서 설치하면 설치 키가 `local.agent-wrap-up-ko`가 됩니다. 원본(`zjarlin.agent-wrap-up`)과 함께 켜 두면 패널, 상태 표시줄, 알림이 두 벌 생기므로 원본은 지우거나 끕니다.

## 원본

| 항목 | 값 |
|---|---|
| 원본 플러그인 | `zjarlin.agent-wrap-up` 0.4.9 |
| 원본 저장소 | [zjarlin/orca-agent-wrap-up](https://github.com/zjarlin/orca-agent-wrap-up) |
| 원본 커밋 | `8b0c04330cb1291aac4c2d19ce3e54028cb9792f` |
| Orca 미러 태그 | `zjarlin/orca-agent-wrap-up/0.4.9` |
| 라이선스 | MIT (원본 그대로) |
| 사본 버전 | `0.4.9-ko.1` |

## 기능 요약

- 에이전트의 턴이 끝나거나(`done`) 결정이 필요해지면(`blocked`, `waiting`) `agent.status.changed` 이벤트를 받아 카드를 만듭니다.
- `orca agent list`는 답변 앞 200자만 주므로 카드가 생길 당시 `orca agent read`로 마지막 답변 전체를 읽어 플러그인 저장 공간에 둡니다.
- 카드마다 두 가지 동작을 고릅니다.
    - 이어 보내기: 적은 내용을 `orca agent send`로 그 세션에 새 메시지로 보냅니다(채팅 세션만).
    - 보관: 세션은 건드리지 않고 카드만 목록에서 뺍니다. 보관됨 목록에서 되돌릴 수 있습니다.
- 알림 방식
    - 오른쪽 사이드바 패널의 카드
    - 상태 표시줄의 `마무리` 개수(결정이 필요한 세션이 있으면 경고 색)
    - 데스크톱 알림(본문은 답변의 끝부분 900자 이내)
    - macOS 마무리 창(설정으로 끌 수 있음)
- 카드의 이동 버튼은 그 세션의 워크스페이스를 열고 터미널에 포커스를 둡니다.
- Orca가 업데이트되며 CLI 경로가 바뀌어도 20초마다 다시 찾아 스스로 복구합니다.

## 바꾼 범위

| 파일 | 바꾼 내용 |
|---|---|
| `orca-plugin.json` | `id`를 `agent-wrap-up-ko`로, `version`을 `0.4.9-ko.1`로 변경, `name`, `description`, 패널 제목, 명령 제목 3개, 상태 표시줄 문구와 툴팁, 설정 5개의 제목과 설명을 한국어로 변경 |
| `src/panel.tsx` | 패널의 버튼, 배지, 라벨, 툴팁, 입력란 안내 문구, 빈 화면 문구, 설정 항목, 오류 안내를 한국어로 변경 |
| `src/worker.ts` | 상태 표시줄 문구와 툴팁, 알림 제목과 본문, 알림 끝 안내 줄, 명령 반환 문구, 패널 요청 응답 문구, 오류 문구, 중국어 `orca.log` 줄을 한국어로 변경 |
| `src/orcaCli.ts` | orca CLI 호출 실패 문구를 한국어로 변경 |
| `src/nativeForm.ts` | 마무리 창을 띄우지 못한 이유 문구를 한국어로 변경 |
| `native/wrapup-form.swift` | 마무리 창의 라벨, 입력란 안내, 버튼 제목, 기본 제목과 안내, 답변 읽기 실패 문구, 버튼 이름을 가리키는 TRACE 문구와 자체 테스트 문구를 한국어로 변경 |
| `src/*.test.ts`, `src/panel.test.tsx` | 바뀐 화면 문구를 기대하는 assert만 새 문구로 변경(예시 대화문은 원본 그대로) |
| `src/panel.check.ts` | 화면 점검용 예시 데이터를 한국어로 변경 |
| `README.md` | 이 문서로 교체 |

### 바꾸지 않은 것

- 코드 동작, 저장 키(`wrapup-queue-v1`, `wrapup-settings-v1`), 요청 이름, 이벤트 이름
- manifest의 권한(`capabilities`), 실행 방식, 패널 id, 명령 id, 단축키, 설정 key와 기본값
- 주석(원본과 비교하기 쉽게 원문 유지)
- 영어로 된 `orca.log` 줄
- 무시할 워크스페이스 입력의 중국어 쉼표(`，`) 구분 처리

### 문구를 정한 기준

- 알림 끝 안내 줄의 단축키는 원본의 macOS 표기 `⌘⌥U` 대신 manifest 표기 `Mod+Alt+U`로 씁니다.
- Orca의 manifest 검증이 설정 설명에 줄바꿈을 허용하지 않아, 설정 설명은 한 문장으로 줄였습니다.
- 패널 안 문장이 둘 이상인 문구는 문장마다 줄을 바꿉니다.

## 확인된 제약

- 마무리 창은 `process.platform`이 `darwin`일 때만 띄웁니다. Windows에서는 패널, 상태 표시줄, 알림만 동작합니다.
- 원본 테스트 54개 가운데 `src/orcaCli.test.ts`의 2개가 Windows에서 실패합니다. 번역 전 사본에서도 같은 2개가 실패했으며 번역과 무관합니다.
    - `the session CLI is tried before the bundled one`: macOS 경로(`/Applications/Orca.app/...`)가 후보에 있다고 가정합니다.
    - `a CLI that is on disk is not looked for on every call`: `/bin/sh`가 디스크에 있다고 가정합니다.
- orca CLI 후보는 `ORCA_CLI_COMMAND` 환경 변수, Orca의 `resourcesPath` 아래 `bin/orca.exe`, macOS 설치 경로, `/usr/local/bin/orca` 순서입니다. Windows에서 쓸 수 있는 후보는 앞의 두 개뿐입니다.
- 플러그인 저장 공간은 설치 키별 폴더(`%APPDATA%/orca/plugins-data/<설치 키>`)라 원본의 카드 목록과 설정은 이 사본으로 넘어오지 않습니다.

## 원본을 따라갈 때 주의점

- 원본을 새 버전으로 올릴 때는 원본 저장소의 새 커밋과 위 원본 커밋의 차이를 보고, 이 사본의 번역 커밋을 그 위에 다시 적용합니다.
- 새로 생긴 화면 문구는 `grep -nP "[\x{4e00}-\x{9fff}]"`로 찾습니다. 주석에 남은 중국어는 원문 유지 대상이라 결과에 섞여 나옵니다.
- `native/wrapup-form.swift`를 고치면 소스 해시가 바뀌어 macOS에서 처음 한 번 다시 컴파일됩니다.
- 사본 버전은 원본 버전 뒤에 `-ko.N`을 붙입니다.
- 확인 명령

```bash
orca plugin validate .
orca plugin check .
orca plugin test .
```
