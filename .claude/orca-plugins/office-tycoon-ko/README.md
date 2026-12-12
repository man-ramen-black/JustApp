# 오피스 타이쿤 (Office Tycoon for Orca 한국어 사본)

Orca 커뮤니티 플러그인 Office Tycoon for Orca 0.2.14의 화면을 한국어로 바꾼 사본입니다.
폴더에서 설치하면 설치 키가 `local.office-tycoon-ko`가 되며 원본 `palulabs.office-tycoon`을 대체합니다.

## 원본

- 이름: Office Tycoon for Orca (`palulabs.office-tycoon`)
- 원본 버전: 0.2.14
- 사본 버전: `0.2.14-ko.1`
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
    - `id`(`office-tycoon-ko`), `version`(`0.2.14-ko.1`)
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

### 그 밖의 차이

- README용 이미지(`docs/*.png`, `docs/*.gif`)는 사본에서 빼고 manifest가 쓰는 `docs/catalog`만 남김
- 원본 README를 이 문서로 바꿈

## 원본을 따라갈 때 주의점

- 이 사본의 원본 형상은 JustApp 커밋 `기타: agent-wrap-up, office-tycoon Orca 플러그인 원본 사본 추가`에 그대로 있음
    - 새 원본 버전을 받으면 원본 두 버전의 차이를 떠서 이 사본에 다시 적용
- 화면 문구가 있는 자리: `src/panel.js`(대부분), `src/worker.ts`(에이전트 말), `src/sprites.js`의 `STATE_LABEL`, `src/walking.js`의 `deskStayLabel`, `src/loft.js` 순회 말풍선, `src/panel.html`
- 새 영어 문구 찾기: `grep -nE "I'm|'[A-Z][a-z]+ " src/*.ts src/*.js`
- 원본 주석은 원문이라 주석 안의 예시 표기(`0s`, `1m` 등)는 영어 그대로임
- manifest의 `id`와 `version`은 원본 값으로 되돌리지 않음(`-ko` id라야 원본과 따로 설치됨)
- `src/walking.test.ts`의 `four hundred new routes asked for in one frame on a big floor never hold up a frame`는 프레임 시간을 재는 테스트라 PC 부하에 따라 실패할 수 있음(번역과 무관)
