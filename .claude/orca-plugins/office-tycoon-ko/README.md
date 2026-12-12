# 오피스 타이쿤 (Office Tycoon for Orca 한국어 사본)

Orca 커뮤니티 플러그인 Office Tycoon for Orca 0.2.14의 화면을 한국어로 바꾼 사본입니다.
원본에 없는 기능으로 완료 상태 캐릭터의 머리 위에 완료 후 경과 시간(`12분 전`)을 늘 표시합니다.
폴더에서 설치하면 설치 키가 `local.office-tycoon-ko`가 되며 원본 `palulabs.office-tycoon`을 대체합니다.

## 원본

- 이름: Office Tycoon for Orca (`palulabs.office-tycoon`)
- 원본 버전: 0.2.14
- 사본 버전: `0.2.14-ko.2`
- 원본 커밋: `410e6d4ba7328f5779c03a157616f947d53d5da6`
- 원본 저장소: [palulabs/orca-tycoon](https://github.com/palulabs/orca-tycoon)
- 미러 태그: `palulabs/orca-tycoon/0.2.14`
- 만든 곳: Palu Labs
- 라이선스: MIT (`LICENSE`, 원본 그대로)

## 기능 요약

- Orca 호스트의 모든 에이전트를 사무실의 작은 픽셀 직원으로 그림(SSH 대상과 페어링한 Orca 서버 포함)
    - 프로젝트는 팀, 워크트리의 에이전트는 책상
    - 서브에이전트는 책상 옆 스툴에 앉는 전문가
- 에이전트 상태 표시
    - 작업 중: 타이핑, 화면에 코드가 흐름
    - 응답 대기: 화면과 머리 위에 노란 `?`
    - 막힘: 빨갛게 깜박이는 화면과 `!`
    - 완료·쉬는 중: 휴게 공간에서 휴식, 자리가 꽉 차면 책상에서 `z`
- 완료한 에이전트는 마지막 답 첫 줄을 말풍선으로 보여 줌
- 마우스를 올리면 카드, 누르면 상세 패널과 `Orca에서 열기` 버튼
- 봇은 자기 방에 앉고, 코디네이터로 고른 봇은 사무실을 순회
- 머리글 컨트롤
    - 배치: `로프트`(기본)와 `벽돌`
    - 어두운 화면 전환
    - ⏱ 완료 후 책상에 머무는 시간
    - 잠든 책상 숨김(로프트만)
    - 11월 15일\~1월 1일 크리스마스 장식
- 워커가 `orca worktree ps --json`을 읽고 패널이 3초마다 받아 캔버스 하나에 초당 8프레임으로 그림
- 실행 프로필은 `trusted-worker`이며 다른 권한(capabilities)은 요청하지 않음

## 추가 기능: 완료 경과 시간 표시

- 완료(done) 상태인 에이전트와 봇의 머리 위에 완료 후 경과 시간을 작은 표로 늘 표시(`35초 전`, `12분 전`, `2시간 전`)
- 기준 시각
    - 워커가 주는 상태 시작 시각(`orca worktree ps`의 `stateStartedAt`)
    - 그 값이 없으면 패널이 완료를 본 시각
    - 둘 다 없으면 표시하지 않음
- 위치
    - 말풍선과 같은 기준점이라 휴게 공간으로 걷거나 쉬거나 책상에서 졸 때도 캐릭터를 따라감
    - 머리 중심에서 왼쪽으로 치우쳐 졸 때 오른쪽 위로 올라가는 `z`를 가리지 않음
    - 자기 말풍선이 있으면 말풍선 위, 위에 자리가 없으면 말풍선 옆
    - 붙어 앉은 캐릭터끼리 표가 겹치면 최대 두 줄까지 위로 올림
    - 다른 캐릭터의 말풍선이 이 표를 덮음
- 문구는 초가 바뀔 때와 새 스냅숏을 받을 때만 다시 계산

## 개발 명령

```sh
orca plugin validate .claude/orca-plugins/office-tycoon-ko
orca plugin check .claude/orca-plugins/office-tycoon-ko
orca plugin test .claude/orca-plugins/office-tycoon-ko
orca plugin dev load .claude/orca-plugins/office-tycoon-ko   # 출력된 --approve 값으로 다시 실행
orca plugin shot local.office-tycoon-ko --panel office --out shot.png
```

## 바꾼 범위

### 한국어로 바꾼 것

- `orca-plugin.json`
    - `id`(`office-tycoon-ko`), `version`(`0.2.14-ko.2`)
    - `name`, `description`, 패널 `title`, 표지와 스크린숏의 `alt`
- `src/panel.html`
    - 제목, 배치·화면 모드·머무는 시간·잠든 책상·코디네이터·크리스마스 컨트롤의 라벨과 툴팁
    - `lang="ko"`, 빈 화면 문구 줄바꿈용 `white-space: pre-line`
- `src/panel.js`
    - 경과 시간 표기(`12초`, `5분`, `2시간`)와 상태 조합(`완료 12분째`)
    - 상단 통계 줄, 상세 패널, 마우스 카드, 버튼 툴팁
    - 말풍선 고정 문구(`끝났습니다!`, `응답이 필요합니다!`, `막혔습니다!`)와 코디네이터 순회 말풍선
    - 빈 화면 문구, 오류 문구
- `src/sprites.js`: 상태 이름(`STATE_LABEL`)
- `src/walking.js`: 머무는 시간 버튼 표기(`deskStayLabel`, `0초`, `1분`)
- `src/loft.js`: 로프트 코디네이터 순회 말풍선
- `src/worker.ts`
    - 에이전트를 누르면 하는 말(`lineOf`, `toolLine`, `COMMAND_LINES`, `WAIT_LINES`)과 봇의 말(`botLook`)
    - 이름 없는 워크스페이스와 프로젝트의 대체 이름
    - `Orca에서 열기` 실패 사유, Orca CLI 거부 오류
- `src/walking.test.ts`, `src/worker.test.ts`: 바뀐 문구를 기대하는 assert만 맞춤

### 원문으로 둔 것

- 코드 주석(원본과 비교하기 쉽게), 저장 키(`office-tycoon.*`), 요청 이름(`office.snapshot`, `office.switch`)
- `orca.log` 줄(패널에 보이지 않는 개발용 기록)
- 데이터: 에이전트·봇·브랜치·워크스페이스 이름, 세션 제목, 에이전트 답 본문, 강아지 이름 `Palú`
- 테스트 픽스처 데이터
- 기술 용어와 제품 이름: `Orca`, `GitHub`, `PR`, `CI`

### 추가한 것

- `src/elapsed.js`: 경과 시간 문구(`elapsedLabel`), 완료 기준 시각(`doneBase`), 머리 위 문구(`doneAgo`)
- `src/elapsed.test.ts`: 위 함수들의 테스트
- `src/panel.js`
    - `since`가 `elapsedLabel`을 사용
    - 말풍선 자리 계산을 `bubbleBox`로 분리
    - `drawSelection`이 말풍선을 모아 경과 시간 표(`drawDoneTimes`)를 먼저 그리고 말풍선을 그 위에 그림

#### Agent Center 전투 표시

같은 PC에서 Agent Center 사본(`.claude/orca-plugins/agent-center-ko`)이 게임 모드로 돌고 있으면, 로프트 배치의 팀 구역에 그 전투 상황을 그립니다. 게임 진행과 게임 탭은 Agent Center가 맡고, 이 플러그인은 상태를 읽기만 합니다.

- 읽는 곳: 워커가 `GET http://127.0.0.1:<포트>/api/state`를 Node `http`로 읽음(`src/center.ts`)
    - 포트는 47600\~47609(Agent Center 기본 포트와, 쓰이고 있을 때 차례로 쓰는 다음 포트)
    - Agent Center 설정 `port`를 이 범위 밖으로 바꾸거나 0(외부 보기 끔)으로 두면 전투를 그리지 않음
    - 패널에서 직접 읽지 않는 이유: Agent Center가 다른 출처 요청을 403으로 거절하고 CORS 허용 헤더가 없음
    - 요청 전체 1.5초 제한, 응답 4MB 상한, 알던 포트가 없을 때 찾지 못하거나 알던 포트로 연속 두 번 찾지 못하면 30초 동안 다시 찾지 않음, 읽기 실패 한 번은 직전 상태 유지(두 번 연속이면 뺌)
- 팀 짝짓기: 팀 직원 id(Orca `paneKey`)가 가장 많이 들어 있는 Agent Center 방
    - 게임이 꺼져 있거나, 방이 게임에 참여하지 않았거나, 파티가 `idle`이면 그리지 않음
- 그리는 것(`src/battle.js`, 도트는 `src/battle-art.js`)
    - 팀 섬 옆 바닥의 몬스터(Agent Center의 12 × 12 몸체 다섯 가지, 보스는 자리가 되면 두 배)
    - 몬스터 머리 위 체력 막대(0.8초 동안 줄어듦, 보스는 금색), 팀 공용 기력 막대, 몬스터 이름 줄, 웨이브와 상태 줄(커튼 앞 자리는 `웨이브 9 · 서리 트롤`처럼 한 줄로 합치고, 쉬거나 멈추면 이름 대신 상태)
    - 쉼은 반투명과 `z`, 멈춤은 `!`(응답 대기 주황, 막힘 빨강), 둘 다 몬스터 머리 오른쪽 위 모서리, 처치는 1초 동안 `처치!`와 흩어지는 점
    - 전투 중 직원 자리에서 몬스터로 날아가는 직업별 공격(전사 칼날 파동과 X자 베기, 마법사 구슬, 수호자 방패, 치유사 빛 화살과 자기 자리 위 `+`), 맞는 순간 몬스터 몸 번쩍임과 밀림
    - 직원 이름표의 직업 아이콘과 `Lv`(`Lv`은 벽돌 배치에도), 마우스 카드의 `전사 Lv7`
- 전투 자리(`src/loft.js` `layoutLoft`의 `arenas`)
    - 팀 섬 줄 오른쪽 바닥, 폭이 모자라면 섬 줄을 왼쪽으로 옮겨 자리를 만듦
    - 그래도 모자라면 방 위쪽 커튼(첫 줄은 창) 앞, 명패 오른쪽
    - 그마저 없으면 몬스터 없이 직업과 레벨만
- 라이선스: 몬스터 몸체, 직업 아이콘, 잉크 색은 Agent Center(MIT)에서 옮김, 전문은 `licenses/agent-center-LICENSE`

### 그 밖의 차이

- README용 이미지(`docs/*.png`, `docs/*.gif`)는 사본에서 빼고 manifest가 쓰는 `docs/catalog`만 남김
- 원본 README를 이 문서로 바꿈

## 원본을 따라갈 때 주의점

- 이 사본의 원본 형상은 JustApp 커밋 `기타: agent-wrap-up, office-tycoon Orca 플러그인 원본 사본 추가`에 그대로 있음
    - 새 원본 버전을 받으면 원본 두 버전의 차이를 떠서 이 사본에 다시 적용
- 화면 문구가 있는 자리: `src/panel.js`(대부분), `src/worker.ts`(에이전트 말), `src/sprites.js`의 `STATE_LABEL`, `src/walking.js`의 `deskStayLabel`, `src/loft.js` 순회 말풍선, `src/panel.html`
- 새 영어 문구 찾기: `grep -nE "I'm|'[A-Z][a-z]+ " src/*.ts src/*.js`
- 원본 주석은 원문이라 주석 안의 예시 표기(`0s`, `1m` 등)는 영어 그대로임
- 원본이 `src/panel.js`의 `drawBubble`, `drawSelection`을 바꾸면 경과 시간 표시가 쓰는 `bubbleBox`와 말풍선 모으기를 함께 맞춤
- manifest의 `id`와 `version`은 원본 값으로 되돌리지 않음(`-ko` id라야 원본과 따로 설치됨)
- `src/loft.js`의 `layoutLoft`는 전투 자리를 계산하고, 자리가 모자란 팀의 섬 줄을 왼쪽으로 옮기며, 전투 자리 쪽(오른쪽) 모서리 서랍장을 세우지 않음
    - 원본이 섬 배치나 서랍장(`drawerBlocks`)을 바꾸면 전투 자리 계산과 `loft.test.ts`의 전투 자리 테스트를 함께 맞춤
- `src/loft.js`의 `drawLoft`는 `world.battle`(장면, 덮개, 글자 층)과 이름표의 `world.classIcon`을 받고, `hashText`를 내보냄
- `src/panel.js`의 `drawText`는 `icon` 선택값을, `nameplate`는 `Lv`을 붙이고, 코디네이터 말과 전문가 카드는 `Lv` 없는 `seatName`을 씀
- `src/walking.test.ts`의 `four hundred new routes asked for in one frame on a big floor never hold up a frame`는 프레임 시간을 재는 테스트라 PC 부하에 따라 실패할 수 있음(번역과 무관)
