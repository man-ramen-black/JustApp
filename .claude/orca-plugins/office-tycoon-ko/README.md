# 오피스 타이쿤 (Office Tycoon for Orca 한국어 사본)

Orca 커뮤니티 플러그인 Office Tycoon for Orca 0.2.14의 화면을 한국어로 바꾼 사본입니다.
원본에 없는 기능으로 완료 상태 캐릭터의 머리 위에 완료 후 경과 시간(`12분 전`)을, 작업 중 캐릭터의 머리 위에 작업 경과 시간(`12분째`)을, 백그라운드 작업 대기·응답 대기·막힘 캐릭터의 머리 위에 상태 기호와 경과 시간(`?3분째`)을 늘 표시합니다.
폴더에서 설치하면 설치 키가 `local.office-tycoon-ko`가 되며 원본 `palulabs.office-tycoon`을 대체합니다.

## 원본

- 이름: Office Tycoon for Orca (`palulabs.office-tycoon`)
- 원본 버전: 0.2.14
- 사본 버전: `0.2.14-ko.5`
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
- 마우스를 올리면 카드, 직원이나 전문가를 누르면 그 에이전트 탭으로 바로 이동(봇과 몬스터는 상세 패널)
- 봇은 자기 방에 앉고, 코디네이터로 고른 봇은 사무실을 순회
- 머리글 컨트롤
    - 배치: `로프트`(기본)와 `벽돌`
    - 어두운 화면 전환(장면 바깥 패널 UI 색만 바꿈, 사무실 장면과 창밖은 영향 없음)
    - ⏱ 완료 후 책상에 머무는 시간
    - 잠든 책상 숨김(로프트만)
    - 11월 15일\~1월 1일 크리스마스 장식
- 워커가 `orca worktree ps --json`을 읽고 패널이 3초마다 받아 캔버스 하나에 초당 8프레임으로 그림
- 실행 프로필은 `trusted-worker`이며 다른 권한(capabilities)은 요청하지 않음

## 추가 기능: 편집기 탭으로 열기

- Orca 플러그인 패널은 오른쪽 사이드바에만 들어가고 한 번에 하나만 보여, 다른 패널(토큰 현황 등)을 열면 사무실이 가려짐
    - manifest 패널 항목에 위치를 정하는 값이 없고 `sidebarCards`는 비어 있어야 하는 예약 항목이라 왼쪽 사이드바에는 둘 수 없음(Orca 1.4.308, `orca-plugin.v2.schema.json` 기준)
- 그래서 `.officetycoon` 파일을 여는 편집기(`customEditors`의 `office-tab`)를 더해 가운데 편집기 탭으로도 사무실을 띄움
    - 탭 막대의 `+` 메뉴나 명령 팔레트의 `오피스 타이쿤`이 새 `.officetycoon` 파일을 만들어 이 편집기로 엶(`newFiles`)
    - 탭을 왼쪽 분할 칸으로 옮기면 오른쪽 사이드바에 다른 패널을 연 채 사무실을 함께 봄
- 탭은 사이드바 패널과 같은 `src/panel.html`을 쓰며 파일 내용은 읽지 않음(Agent Center 탭과 같은 방식)

## 추가 기능: 상태별 경과 시간 표시

- 완료(done) 상태인 에이전트와 봇의 머리 위에 완료 후 경과 시간을 초록 작은 표로 늘 표시(`35초 전`, `12분 전`, `2시간 전`)
- 작업 중(working) 상태인 에이전트와 봇의 머리 위에 이번 작업 차례가 시작된 뒤 경과 시간을 파란 작은 표로 늘 표시(`45초째`, `12분째`, `2시간째`)
    - 기준은 워커가 주는 상태 시작 시각(`stateStartedAt`)이며, 없으면 표시하지 않음
- 아래 상태는 머리 위에 상태 기호 한 글자와 경과 시간을 상태별 색의 작은 표로 늘 표시(`src/elapsed.js`의 `pendingFor`)
    - 백그라운드 작업 대기(monitoring, 셸·서브에이전트가 뒤에서 도는 중): 보라 `⋯12분째`
        - 휴게 공간에서 쉬는 모습이라 표가 없으면 완료·유휴 캐릭터와 구분되지 않음
    - 응답 대기(waiting, 질문·권한 확인): 모니터 `?`와 같은 기호와 주황 `?3분째`
        - 기준은 Orca가 대기를 판정한 시각(`agentWait.since`, `src/worker.ts`의 `sinceOf`)이며, 없으면 상태 시작 시각
    - 막힘(blocked): 모니터 `!`와 같은 기호와 빨강 `!1분째`
    - 유휴(idle)와 봇의 지켜보는 중(watching)·쉬는 중(asleep)은 표시하지 않음
- 완료 기준 시각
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
    - `id`(`office-tycoon-ko`), `version`(`0.2.14-ko.5`)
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

- `src/elapsed.js`: 경과 시간 문구(`elapsedLabel`), 완료 기준 시각(`doneBase`), 머리 위 문구(완료 `doneAgo`, 작업 중 `workingFor`, 백그라운드 작업 대기·응답 대기·막힘 `pendingFor`, 셋을 고르는 `headTime`)
- `src/elapsed.test.ts`: 위 함수들의 테스트
- `src/panel.js`
    - `since`가 `elapsedLabel`을 사용
    - 말풍선 자리 계산을 `bubbleBox`로 분리
    - `drawSelection`이 말풍선을 모아 경과 시간 표(`drawDoneTimes`, 완료는 초록, 작업 중은 파랑, 백그라운드 작업 대기는 보라, 응답 대기는 주황, 막힘은 빨강 `HEAD_TIME_COLORS`)를 먼저 그리고 말풍선을 그 위에 그림
- `src/worker.ts`: 응답 대기 캐릭터의 상태 시작 시각을 Orca 대기 판정 시각으로 넣는 `sinceOf`

#### Agent Center 전투 표시

같은 PC에서 Agent Center 사본(`.claude/orca-plugins/agent-center-ko`)이 게임 모드로 돌고 있으면, 로프트 배치의 팀 구역에 그 전투 상황을 그립니다. 게임 진행과 게임 탭은 Agent Center가 맡고, 이 플러그인은 상태를 읽기만 합니다.

- 읽는 곳: 워커가 `GET http://127.0.0.1:<포트>/api/state`를 Node `http`로 읽음(`src/center.ts`)
    - 포트는 47600\~47609(Agent Center 기본 포트와, 쓰이고 있을 때 차례로 쓰는 다음 포트)
    - Agent Center 설정 `port`를 이 범위 밖으로 바꾸거나 0(외부 보기 끔)으로 두면 전투를 그리지 않음
    - 패널에서 직접 읽지 않는 이유: Agent Center가 다른 출처 요청을 403으로 거절하고 CORS 허용 헤더가 없음
    - 요청 전체 1.5초 제한, 응답 4MB 상한, 알던 포트가 없을 때 찾지 못하거나 알던 포트로 연속 두 번 찾지 못하면 30초 동안 다시 찾지 않음, 읽기 실패 한 번은 직전 상태 유지(두 번 연속이면 뺌)
- 팀 짝짓기: 팀 직원 id(Orca `paneKey`)가 가장 많이 들어 있는 Agent Center 방
    - 게임이 꺼져 있거나, 방이 게임에 참여하지 않았거나, 파티가 `idle`이면 그리지 않음
- 그리는 것(`src/battle.js`, 도트는 `src/battle-art.js`, 몬스터 조립은 `src/monster-art/`)
    - 팀 섬 옆 바닥의 몬스터: Agent Center 게임 화면과 같은 24 × 24 조립 그림(`look`이 없는 옛 몬스터는 12 × 12 몸체 다섯 가지를 두 배로), 보스도 같은 크기
    - 등급별 몸 테두리 빛: 노련 회색, 정예 특수 능력 색, 투사 금색, 보스 붉은색, 전설 깜빡이는 금색
    - 몬스터 머리 위 체력 막대(0.8초 동안 줄어듦, 보스는 금색), 팀 공용 기력 막대, 몬스터 이름 줄, 웨이브와 상태 줄(커튼 앞 자리는 `웨이브 9 · 서리 트롤`처럼 한 줄로 합치고, 쉬거나 멈추면 이름 대신 상태)
    - 쉼은 반투명과 `z`, 멈춤은 `!`(응답 대기 주황, 막힘 빨강), 둘 다 몬스터 머리 오른쪽 위 모서리, 처치는 1초 동안 `처치!`와 흩어지는 점
    - 전투 중 직원 자리에서 몬스터로 날아가는 직업별 공격(전사 칼날 파동과 X자 베기, 마법사 구슬, 수호자 방패, 치유사 빛 화살과 자기 자리 위 `+`), 맞는 순간 몬스터 몸 번쩍임과 밀림
    - 직원 이름표는 직업과 레벨 없이 이름만(좁은 이름표에서 이름이 잘리지 않게 함, 직업과 레벨은 정보 카드)
    - 게임 소식 말풍선(`src/game-news.js`): 처치 재료(`+ 문서 3, 인장 1`), 발견, 전설, 도감은 몬스터 위, 레벨업은 그 직원 머리 위, 2.6초(전설 5.2초), 자리마다 최대 3줄, 다른 글자나 말풍선, 완료 경과 시간 표와 겹치면 위로 올리고 자리가 없으면 그리지 않음
- 마우스 카드와 몬스터 클릭 상세 패널(`src/game-card.js`, 문구는 `src/game-labels.js`, 모양은 Agent Center 캐릭터 상세를 따름)
    - 직원: 직업 아이콘과 `치유사 · Lv 15`, 레벨 진행 막대, 채집 기술, 능력치 7개, 장비 3칸, 특성 배지
    - 몬스터(몸에 마우스를 올리거나 누름, 직원이나 Palú와 겹치면 그쪽 먼저): 이름, 레벨·등급·특수 능력 태그, 체력 막대와 수치, 종족, 웨이브 처치 수, 파티 상태
    - 봇, 전문가, Palú 카드는 같은 틀의 색과 글꼴
- 전투 자리(`src/loft.js` `layoutLoft`의 `arenas`)
    - 팀 섬 줄 오른쪽 바닥, 폭이 모자라면 섬 줄을 왼쪽으로 옮겨 자리를 만듦
    - 그래도 모자라면 방 위쪽 커튼(첫 줄은 창) 앞 바닥, 명패 오른쪽(몸 아래쪽 절반이 커튼 앞 바닥에 서고 막대와 글자 한 줄이 커튼 높이 안)
        - 이 자리를 쓰는 방은 첫 섬 줄을 몬스터 발(방 위 13) 아래로 내림(`bandReserve`, 큰 섬 11, 반쪽 섬 13). 섬이 그 줄보다 위에 걸리면 섬 가로 범위가 막혀 좁은 패널에서 몬스터가 설 자리가 없어짐
        - 이 높이는 자연 높이에 더하고, 남는 높이로 빈 섬 줄을 놓기 전에 먼저 빼 둠. 명패 때문에 커튼 앞 폭이 안 나오는 방은 내리지 않음
    - 그마저 없으면 몬스터 없이 정보 카드의 직업과 레벨만
- 책상을 떠난 캐릭터: 빈 책상 이름표를 숨기고 로프트에서는 캐릭터 발아래(소파·테이블은 앉은 자리 아래)에 같은 모양의 이름표
- 라이선스: Agent Center(MIT)에서 옮긴 것은 파일마다 출처 머리 주석, 전문은 `licenses/agent-center-LICENSE`
    - 몬스터 조립기와 파츠 17개(`src/monster-art/`, `ui/engine/monster-*.js` 그대로)
    - 몬스터 몸체, 직업·장비 칸 아이콘, 잉크 색(`src/battle-art.js`)
    - 라벨 표와 숫자 서식(`src/game-labels.js`), 새 소식 고르기 규칙과 소식 문구(`src/game-news.js`), 카드 CSS(`src/panel.html`)

### 그 밖의 차이

- README용 이미지(`docs/*.png`, `docs/*.gif`)는 사본에서 빼고 manifest가 쓰는 `docs/catalog`만 남김
- 원본 README를 이 문서로 바꿈
- 사이드바 패널에 `whenHidden: "keep"`을 둬 다른 사이드바 패널로 바꿨다가 돌아와도 패널을 다시 로드하지 않음(Orca 1.4.291 이상이라 `engines.orca`도 올림). Orca는 숨긴 패널을 가장 최근 것 하나만 30분까지 유지함
- 어두운 화면 전환은 패널 UI 색만 바꿈
    - 원본은 캔버스 전체에 필터(`brightness(0.68) saturate(0.78) hue-rotate(8deg)`)를 걸고 로프트 창밖을 밤으로 그렸으나, 이 사본의 `src/panel.js` `applyDark`는 필터를 걸지 않고 `layout.dark`도 두지 않음
    - 이유: 장면 전체가 불을 끈 사무실처럼 칙칙해짐
    - 원본이 `applyDark`나 `layout.dark`를 바꾸면 장면에 화면 모드가 다시 닿지 않도록 맞춤
- 로프트 창밖은 이 PC의 현재 시각을 따름(`src/sky.js`의 `skyPhase`, 테스트 `src/sky.test.ts`)
    - 시간대: 낮, 노을(일출 30분 전\~30분 후, 일몰 40분 전\~40분 후), 밤
    - 일출, 일몰은 달마다 15일 기준 서울 시각표(12월은 07:33, 17:15)
    - 패널이 1분마다 시간대를 다시 계산해 `layout.sky`에 넣고, `src/loft.js`의 배경 캐시 키와 `buildingWindow`가 이 값을 사용
    - 노을 풍경: 낮 풍경에 노을 하늘 띠, 해, 노을빛 먼 건물(`skyline`의 `evening`)을 그리고 창밖 아래쪽에 붉은 빛을 덮음
- 캐릭터 이름표 글자를 원본보다 1px 키움
    - 로프트: 책상 이름표와 책상을 떠난 캐릭터 이름표가 `src/loft.js`의 `nameplateSize`(10\~13px)를 함께 사용, 팀 이름, 잠든 책상 이름, 프로젝트 태그는 원본 크기
    - 벽돌: 책상 이름표 13px
    - 코디네이터가 돌아다닐 때 아래 이름(`drawChiefName`) 10\~12px
- 마우스 카드를 커서 그림 아래에 띄움(`src/hover-card.js`의 `hoverCardSpot`, 테스트 `src/hover-card.test.ts`)
    - 원본은 커서 끝에서 오른쪽 아래 14px라 손가락 커서가 카드 왼쪽 위를 가림
    - 커서 끝에서 28px 아래, 패널 아래쪽이 모자라면 커서 끝보다 8px 위, 위도 모자라면 패널 안의 가장 아래 자리
- 직원과 찾아온 전문가를 누르면 상세 패널 없이 그 에이전트 탭으로 바로 이동(`src/panel.js`의 캔버스 `click`과 `openInOrca`)
    - 원본은 마우스 카드와 같은 내용의 상세 패널을 열고 그 안의 `Orca에서 열기` 버튼으로 이동
    - 전문가는 자기가 찾아간 책상 에이전트의 탭으로 이동
    - 이동에 실패하면 그 자리의 상세 패널에 실패 이유와 `Orca에서 열기` 버튼을 띄움
    - 봇은 홈 폴더를 앞으로 가져올 수 없고 몬스터는 이동할 화면이 없어 누르면 상세 패널을 열고 다시 누르면 닫음

- 세로로 긴 패널에서 로프트의 빈 바닥을 빈 책상 섬과 장식으로 채움(`src/loft.js`)
    - 원본은 패널이 남긴 높이를 모두 업무 줄에 더해 섬 줄을 가운데 두므로, 좁고 긴 오른쪽 패널에서는 섬 위아래가 넓게 빔
    - 남는 높이 분배(`layoutLoft`): 64까지는 원본처럼 업무 줄에만 더하고, 넘는 만큼의 절반(최대 80)은 휴게 공간에 줌
    - 업무 방의 빈 섬(`layoutLoft`의 `spareRows`): 마지막 팀 섬 줄 아래에 같은 모양의 빈 섬 줄을 같은 간격(반쪽 섬 58, 큰 섬 80)으로 들어가는 만큼 이어 놓음
        - 섬 x는 마지막 팀의 첫 줄 섬을 그대로 따르고, 책상에는 컴퓨터 없이 의자와 깔개만 있음(`spare: true`, 칸은 모두 `null`)
        - 팀 섬 줄과 빈 섬 줄을 묶어 방 높이 가운데에 둠(커튼 앞 전투 자리를 쓰는 방은 그 높이를 위에 비운 나머지의 가운데)
        - 빈 섬 줄은 커튼 앞 전투 자리 높이를 뺀 나머지에 들어가는 만큼만 놓아, 몬스터 자리를 막지 않음
    - 업무 방 장식(`roomDecor`): 빈 섬까지 놓고 남은 섬 위(뒤 커튼 앞)와 섬 아래(다음 커튼 앞) 빈 높이에 장식 줄이 36 간격으로 들어가는 만큼 놓음(한 줄이면 빈 높이 가운데)
        - 장식: 책장, 화분, 복합기, 고무나무, 화이트보드, 정수기(종류와 순서는 방 이름 해시라 같은 방은 같은 모양)
        - 섬, 머리 책상, 전투 자리, 서랍장, Palú 냄새 맡는 자리와 그림이 겹치지 않고, 장식 사이는 18 이상 띄움
    - 휴게 공간(`hangout`의 `grow`): 늘어난 높이로 가구 줄 사이를 벌리고, 벌어진 틈에 화분, 스탠드 조명, 책장, 고무나무, 정수기를 한 줄씩 놓음
        - 좁은 배치: 부엌 줄과 소파 줄 사이, 소파 줄과 맨 아래 줄 사이에 반씩
        - 넓은 배치: 부엌과 깔개 사이에 절반, 맨 아래 줄 앞에 나머지
        - 오른쪽 벽 옆 걷는 길, 휴식 자리와 앉은 사람, 문으로 드나드는 자리, Palú 자리를 피함(`hangKeepOut`)
    - 장식은 걷는 길 장애물(`loftGeometry.obstacles`)에 발 자리만 넣고 장면 정렬로 그림(배경 캐시에 넣지 않음)
    - 패널에 남는 높이가 없으면 빈 섬과 장식이 없고 배치는 원본과 같음
    - 테스트: `src/loft.test.ts`의 `남는 바닥의 장식` 묶음(빈 섬 줄의 모양과 간격, 걷는 길 연결 영역 수, 일어서는 자리와 휴식 자리, 다른 그림과의 겹침)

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
- `src/loft.js`의 `hangout`은 늘어난 높이(`grow`)로 가구 줄의 y를 옮기므로, 원본이 휴게 공간 가구 자리를 바꾸면 `grow` 분배와 `hangKeepOut` 상자를 함께 맞춤
- `src/loft.js`의 `drawLoft`는 `world.battle`(장면, 덮개, 글자 층)을 받고, `hashText`를 내보냄
- `src/monster-art/`는 Agent Center `ui/engine/monster-*.js`를 그대로 복사한 것이라, Agent Center 쪽 파츠가 바뀌면 17개를 다시 복사(races.json id로 참조되어 일부만 고르면 안 됨)
- `src/panel.js`의 `drawText`, `drawChiefName`, `drawSelection`은 그린 상자를 돌려주고(로프트에서 소식을 맨 마지막에 그려 피함)
- `src/walking.test.ts`의 `four hundred new routes asked for in one frame on a big floor never hold up a frame`는 프레임 시간을 재는 테스트라 PC 부하에 따라 실패할 수 있음(번역과 무관)
