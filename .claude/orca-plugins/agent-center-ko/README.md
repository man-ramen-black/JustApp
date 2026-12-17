# 에이전트 센터 (Agent Center: Tavern & Auto-Battler 한국어 사본)

Orca 커뮤니티 플러그인 Agent Center 0.4.1의 화면과 게임 모드를 한국어로 바꾸고, Windows에서 Orca CLI를 찾지 못하던 문제를 고친 사본입니다.
오피스 타이쿤(Office Tycoon for Orca)의 사무실 그림과 완료 말풍선, 완료 경과 시간, 한 사무실 배치를 더했습니다.
폴더에서 설치하면 설치 키가 `local.agent-center-ko`가 되며 원본 `klausbegnis.agent-center`를 대체합니다.

## 원본

- 이름: Agent Center: Tavern & Auto-Battler (`klausbegnis.agent-center`)
- 원본 버전: 0.4.1
- 사본 버전: `0.4.1-ko.2`
- 원본 저장소: [klausbegnis/agent-center](https://github.com/klausbegnis/agent-center)
- 미러 태그: `klausbegnis/agent-center/0.4.1`
- 라이선스: MIT (`LICENSE`, 원본 그대로)
- 오피스 테마 그림 출처: Office Tycoon for Orca 0.2.14 (`palulabs.office-tycoon`, MIT, Copyright (c) 2026 Palú Labs, 전문은 `themes/office-loft/LICENSE`)

## 기능 요약

- 프로젝트마다 방 하나, 에이전트는 하는 일을 몸짓으로 보여 주는 캐릭터
    - 코드 작성, 파일 읽기, 명령 실행, 생각, 위임, 응답 대기, 막힘, 완료
    - 서브에이전트는 사역마로 옆에 붙음
- 테마 4개(오피스, 픽셀 다크, 길드 홀, 고딕 던전), 보기 3개(목록, 갤러리, 사무실), 새 창으로(외부 보기)
- 완료한 캐릭터 머리 위에 완료 경과 시간(`12분 전`), 확인 전이면 마지막 답 첫 줄 말풍선
- 게임 모드(설정에서 켬, 기본 꺼짐): 에이전트가 일한 양으로 진행되는 방치형 자동 전투
    - 에이전트는 전사, 마법사, 수호자, 치유사 중 하나가 되고 같은 방의 에이전트끼리 파티를 이뤄 몬스터 웨이브와 싸움(10웨이브마다 보스)
    - 하는 일에 따라 단조, 학식, 공학, 비전, 지휘 기술이 오름
    - 일을 마친 캐릭터는 채광, 낚시, 농사, 벌목, 사냥, 룬 제작으로 재료를 모음
    - 상자와 장비, 시장과 도시 5곳, 정착지 건설, 던전, 업적, 도감, 특성, 주간 이벤트, 일일 퀘스트
    - 진행은 작업 시간과 도구 호출 수로 어림함(현재 Orca가 플러그인에 세션 토큰 수를 주지 않음)
- 실행 프로필은 `trusted-worker`, 권한은 원본과 같음(`orca plugin inspect`로 확인)

## 오피스 타이쿤에서 가져온 것

- 오피스 테마(`themes/office-loft/`, 이름 `오피스`, 심볼 접두사 `of-`)
    - 오피스 타이쿤의 도트 그림: 도시가 보이는 창 띠, 콘크리트 바닥, 모니터 책상 2줄 × 3석, 러그 위 소파, 커피 카운터와 냉장고, 사람 직원
    - 방 배경 3장(`room.svg`, `room-b.svg`, `room-c.svg`)은 창밖 거리만 다름
    - 좌우 끝이 반쪽 기둥이라 사무실 보기에서 방을 붙이면 창 띠와 바닥이 이어짐
    - 생성 스크립트 `scripts/office-theme/generate.mjs`가 옆 폴더 `office-tycoon-ko/src`의 그리기 함수로 SVG를 만듦(theme.json은 손으로 씀)
- 사무실 보기(머리글 보기 선택의 `사무실`)
    - 모든 방을 틈과 테두리 없이 붙여 한 층처럼 보여 줌, 방 이름과 인원은 장면 왼쪽 위 명패
    - 명패에 마우스를 올리거나 포커스하면 고정, 테마 고르기, 숨기기 버튼이 나옴
    - 방마다 고른 테마를 그대로 쓰므로 한 사무실처럼 보이려면 테마를 `오피스`로 맞춤
    - 배치 계산은 `ui/engine/gallery.js`의 `evenGrid`, `pinnedGrid`에 간격 인자를 더해 갤러리와 함께 씀
- 완료 표시
    - 완료 상태 캐릭터(확인 전 완료와 잠든 캐릭터) 머리 위에 완료 경과 시간(`35초 전`, `12분 전`, `2시간 전`, `3일 전`)
    - 확인 전 완료 캐릭터는 `orca worktree ps`의 `lastAssistantMessage` 첫 줄을 경과 시간 뒤에 붙여 말풍선으로 보여 줌, 전체 문장은 마우스를 올리면 보임
    - 마지막 답 첫 줄은 상태 스냅숏에 실리므로 외부 보기와 로컬 네트워크 보기에도 보임
    - 상세 카드의 경과 시간도 24시간이 넘으면 `1일 전`

## 지운 워크트리의 방 배정

- 머지 후 지운 워크트리는 Orca 워크스페이스 목록에서 빠지므로, 그 워크트리에서 돌던 에이전트의 `workspaceId`(`<repoId>::<path>`)를 찾지 못해 원본은 `프로젝트 없음` 방에 넣음
- 이 사본은 같은 `repoId`이거나 그 경로를 품은 알려진 워크스페이스의 방에 넣음(`src/domain/agent-store.mjs`), 저장소도 모르면 지금처럼 `프로젝트 없음`
- 호스트 판정은 그대로라 이런 에이전트는 마지막 신호 후 30분이 지나면 사라짐

## Windows CLI 수정

- 원본의 `findCli`(`src/orca/cli.mjs`)는 macOS 경로와 확장자 없는 `resources/bin/orca`만 찾아, Windows 설치본의 `resources/bin/orca.exe`를 찾지 못함
- 그때 넘기는 `orca`가 워커 안에서 Node 모드의 Orca.exe로 실행되어 `orca worktree ps`, `orca environment list`가 `Cannot find module '…\orca\worktree'`로 실패함
- 원본에서 이 실패로 빠지던 것
    - 워크스페이스 정보(플러그인 이벤트로 들어온 에이전트만 `프로젝트 없음` 방에 모이고 프로젝트 방은 빔)
    - 이벤트 없이 이미 실행 중이던 에이전트
    - 다른 PC의 에이전트, 알림 종, 터미널의 워크스페이스 열기
- 수정: Windows면 `resources/bin/orca.exe`를 후보에 넣음, `findCli`가 실행 파일 경로와 플랫폼을 인자로 받아 테스트 가능

## 개발 명령

```sh
orca plugin validate .claude/orca-plugins/agent-center-ko
orca plugin check .claude/orca-plugins/agent-center-ko
cd .claude/orca-plugins/agent-center-ko && npm run verify
orca plugin shot local.agent-center-ko --panel rooms --width 900 --out shot.png
```

- 원본 기준선: `npm test` 1751개 중 `src/server/http-server.test.mjs` 9개가 Windows에서 `ECONNRESET`으로 실패(번역 전부터, 번역과 무관)

## 바꾼 범위

### 한국어로 바꾼 것

- `orca-plugin.json`
    - `id`(`agent-center-ko`), `version`(`0.4.1-ko.1`, `package.json`도 같음)
    - 이름, 설명, 패널·명령·설정·상태 표시줄 문구, 표지와 스크린숏의 `alt`
- 방 화면과 공통 화면
    - `ui/engine/labels.js`(게임 절 포함), `context-labels.js`, `settings-labels.js`, `portrait-labels.js`
    - 뷰 파일 안에 직접 쓴 문구(머리글, 방 버튼, 빈 화면, 확인 버튼, 워크스페이스 열기)
    - `ui/boot/*` 버튼, HTML 3개(`lang="ko"`)
- 테마 이름: `themes/*/theme.json`(픽셀 다크, 길드 홀, 고딕 던전, 새로 추가한 오피스)
- 워커: `src/worker.mjs`, `controller.mjs`, `orca/*`, `domain/`의 방 관련 파일(프로젝트 없음, 기본 이름, 상태 표시줄, 외부 보기 주소 명령)
- 게임 화면: `ui/engine/`의 게임 `*-labels.js` 14개(업적, 도감, 도시 등급, 장비, 이벤트, 던전, 전설, 시장, 퀘스트, 보내기, 정착지, 기술 배합, 거래, 특성)
- 게임 데이터: `game/*.json` 13개의 표시 필드(이름, 설명, 별칭, 대사, `alt`, 이름 조립 단어)
- 게임 엔진: `src/game/**`, `src/game-*.mjs`의 거부 사유, 하루 일지 문구, 저장 파일 가져오기 거부 사유
- 테스트: 바뀐 문구를 기대하는 값만 맞춤

### 원문으로 둔 것

- 코드 주석(원본과 비교하기 쉽게), id, 저장 키, CSS 클래스, 요청 이름, `log`·`console` 기록
- 개발자만 보는 검사 문구(`*-check.mjs`, `content-*.mjs`, `*-save.mjs`, `save-layout.mjs`)
    - 손상된 저장 파일을 가져올 때 `저장 파일이 손상되었습니다: …` 뒤의 상세는 영어로 나옴
- 화면이 잘못된 요청을 보낼 때만 나오는 입력 검증 오류(`controller.mjs`의 `invalid …`), HTTP 본문 `not found`·`forbidden`
- 제품·기술 표기: `Agent Center`, `Orca`, `GitHub`, `Lv`, 로마 숫자 등급(`등급 III`, `재대결 V`), 수 단위 `k`·`M`
- 테스트 제목과 테스트 자체 픽스처 데이터

### 추가한 것

- `ui/engine/korean.js`, `src/support/korean.mjs`: 이름·수치 뒤 조사 선택(`josa`)과 테스트
    - 영문 단어는 끝이 l·m·n일 때만 받침, 대문자 약어는 글자 이름(`PR` 피알)으로 읽음
- `ui/engine/legendary-labels.js`의 `RACE_WORD`: 종족 이름을 넘기지 않는 호출부용 종족 이름(값은 `game/bestiary.json`과 같음)
- `src/game/equip.mjs`의 `SLOT_NAMES`: 장비 거부 사유에 화면과 같은 칸 이름(무기, 복장, 도구)
- `src/orca/cli.test.mjs`: Windows CLI 경로 테스트

### 주요 용어

- 탭: 방, 파티, 상자, 정착지, 기술, 시장, 세계, 지도
- 직업: 전사, 마법사, 수호자, 치유사
- 작업 기술: 단조, 학식, 공학, 비전, 지휘
- 채집 기술: 채광, 낚시, 농사, 벌목, 사냥, 룬 제작
- 몬스터 등급: 일반, 노련, 정예, 투사, 보스, 전설
- 그 밖: 던전(instance), 원정(run), 구역(던전 안 방), 유물(relic), 도감(bestiary), 특성(trait), 헌장(charter), 노점(stall), 개축 별(renovation star), 사역마(게임 속 서브에이전트)
- 몬스터 이름은 `표식 수식어 종족 역할` 순서(`교활한 누런 고블린 창병`), 보스는 `이름, 별칭`(`스크릭스, 등불 도둑`)

## 그 밖의 차이

- 원본 README와 README 이미지(`docs/`), 기여 문서, 저장소 규칙(`rules/`, `.claude/`, `.github/`), 도트 그림 생성용 Python 스크립트(`scripts/*-art/`)는 빼고, 이 문서로 원본 README를 대신함
- `docs/GAME.md`(게임 규칙 전문, 영어)도 뺌. 코드 주석이 가리키는 게임 규칙 원문은 원본 저장소에 있음
- 사이드바 패널에 `whenHidden: "keep"`을 둬 다른 사이드바 패널로 바꿨다가 돌아와도 패널을 다시 로드하지 않음(Orca 1.4.291 이상이라 `engines.orca`도 올림). Orca는 숨긴 패널을 가장 최근 것 하나만 30분까지 유지함

## 원본을 따라갈 때 주의점

- 이 사본의 원본 형상은 JustApp 커밋 `기타: agent-center Orca 플러그인 원본 사본 추가`에 그대로 있음
    - 새 원본 버전을 받으면 원본 두 버전의 차이를 떠서 이 사본에 다시 적용
- 원본이 `findCli`를 고치면 Windows `orca.exe` 후보가 남아 있는지 확인
- 화면 문구가 있는 자리: `ui/engine/labels.js`와 `*-labels.js`, 뷰 파일 일부, `game/*.json`, `src/game/`의 거부 사유 상수, `orca-plugin.json`, `themes/*/theme.json`
- 새 영어 문구 찾기: `grep -rnE "'[A-Z][a-z]+ [a-z]" ui/engine src game`(주석 줄 제외)
- 거부 사유 문장은 마침표 없이 씀(`labels.js`가 뒤에 붙임)
- `legendary-labels.js`의 `RACE_WORD`는 `game/bestiary.json`의 종족 이름과 같게 유지
- manifest의 `id`와 `version`은 원본 값으로 되돌리지 않음(`-ko` id라야 원본과 따로 설치됨)
- `ui/`에 import를 더하거나 빼면 `npm run sync-panel-modules`로 `ui/boot/panel-modules.js`를 맞춤
- 오피스 테마 그림을 다시 만들 때는 `node scripts/office-theme/generate.mjs`(옆 폴더 `office-tycoon-ko`가 있어야 함), 생성기는 theme.json의 크기나 책상과 소파 자리가 그림과 어긋나면 멈춤
