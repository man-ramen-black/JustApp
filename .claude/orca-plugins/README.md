# Orca 플러그인 한국어 사본

Orca 커뮤니티 플러그인을 복사해 화면 문구를 한국어로 바꾼 사본과, 다른 PC에 같은 상태를 만드는 설치기다. 새 PC에서는 저장소 루트에서 아래 한 줄을 실행한다.

```
node .claude/orca-plugins/install.mjs
```

## 사본 목록

| 사본 폴더 | 설치 키 | 원본 | 바꾼 범위 |
|---|---|---|---|
| `agent-center-ko/` | `local.agent-center-ko` | klausbegnis.agent-center 0.4.1 (영어 화면) | 화면 문구와 게임 모드 한국어화, Windows에서 Orca CLI를 찾지 못하던 문제 수정, 오피스 타이쿤 그림의 오피스 테마와 사무실 보기, 완료 말풍선과 경과 시간 추가 |
| `office-tycoon-ko/` | `local.office-tycoon-ko` | palulabs.office-tycoon 0.2.14 (영어 화면) | 화면 문구 한국어화, 완료 캐릭터 머리 위 경과 시간과 작업 중·백그라운드 작업 대기·응답 대기·막힘 캐릭터 머리 위 상태별 경과 시간 표시 추가, 팀 구역에 Agent Center 전투와 직원 직업, 레벨, 게임 소식, 직원과 몬스터 정보 카드 표시 추가, 어두운 화면 전환은 패널 UI 색만 바꾸고 로프트 창밖은 현재 시각을 따르게 변경, 캐릭터 이름표 글자 1px 키움, 세로로 긴 패널에서 로프트 섬 아래에 빈 책상 섬 줄 추가, 남은 빈 바닥과 휴게 공간에 장식 추가, 가운데 편집기 탭으로 여는 `.officetycoon` 편집기 추가 |
| `git-panel/` | `local.git-panel` | omerfarukgzr.git-panel 0.1.14 (영어 화면, 번역 안 함) | 편집기 탭에서 숨긴 Git 도구 창(커밋 그래프)을 다시 여는 버튼을 위쪽 막대와 가운데 빈 영역에 추가 |
| `flightdeck-ko/` | `local.flightdeck-ko` | asterysk.flightdeck 0.6.0 (영어 화면) | 화면 문구 한국어화, 카드 제목을 탭 제목으로 변경, Orca 어두운 테마에 맞춘 무채색, 작업 중·응답 필요·방금 완료 상태별 애니메이션, 도구 호출 훅으로 카드에 처리 내용 표시, 워커 카드 제목을 작업 제목으로 변경, 세션과 코디네이터, 도구 호출을 선으로 잇고 호출과 메일이 오가는 네트워크 보기 추가, 카드에 저장소 이름 표시, 백그라운드 작업이 붙잡은 세션 구분, 네트워크 보기 통신 기록 숨기기(기본 숨김), 다시 시작한 뒤 Claude 대화 기록으로 처리 내용과 백그라운드 작업 채우기, Stream Deck 덱 구역 숨김, 응답 필요 목록 제거, 오래 기다린 응답 필요·완료 세션 위로 정렬 |

## 자체 플러그인 목록

| 폴더 | 설치 키 | 내용 |
|---|---|---|
| `token-status/` | `local.token-status` | cswap에 등록된 Claude 계정과 Codex의 한도별 사용률, 균등 사용 기준, 소진 예상, 초기화 시각을 상태 표시줄과 사이드바 패널에 표시, 상태 표시줄을 누르면 Hammerspoon 사용량 오버레이 여닫기 |

- 자체 플러그인은 원본이 없어 폴더 이름과 id에 `-ko`를 붙이지 않고, 폴더 이름을 id로 쓴다. 자료 출처, 갱신 주기, 권한은 그 폴더의 `README.md`에 있다.

## 사본 공통

- 원본 버전·커밋, 파일별로 바꾼 곳, 원본을 따라갈 때 주의점은 각 사본 폴더의 `README.md`에 있다.
- 플러그인 id는 원본 뒤에 `-ko`를 붙여 원본과 겹치지 않는다. 화면 문구를 번역하지 않은 사본(`git-panel`)은 `-ko` 없이 원본 id를 그대로 쓴다. 폴더에서 설치하므로 설치 키의 게시자는 `local`이라 원본 키와 겹치지 않는다.
- 사이드바의 html 패널(`agent-center-ko`, `flightdeck-ko`, `git-panel`의 커밋과 Log, `office-tycoon-ko`)은 `whenHidden: "keep"`을 둬 다른 사이드바 패널로 바꿨다가 돌아와도 다시 로드하지 않는다. 그래서 네 사본의 최소 Orca 버전은 1.4.291이다.
    - Orca는 숨긴 패널을 가장 최근 것 하나만 30분까지 유지한다(1.4.312의 사이드바 코드에서 읽음). 그보다 오래됐거나 두 개 전에 숨긴 패널은 다시 로드된다.
    - 가운데 편집기 탭(`customEditors`)에는 같은 설정이 없다.
    - `token-status`의 패널은 Orca가 그리는 components 패널이라 이 설정을 받지 않는다.
- 권한(`capabilities`·`execution`)은 원본과 같다. `flightdeck-ko`만 도구 호출 훅(`contributes.hooks`)을 더했다. `orca plugin inspect <사본 폴더>`로 확인한다.

## 새 PC 설치

1. Orca 앱을 실행해 둔다. `orca` 명령이 PATH에 있어야 한다(Orca 1.4.306에서 확인).
2. 저장소 루트에서 설치기를 실행한다.
   ```
   node .claude/orca-plugins/install.mjs
   ```
   - 사본과 자체 플러그인 폴더를 `~/.orca/local-plugins/<폴더>`로 복사하고 그 폴더에서 설치한다. Orca는 폴더 설치의 출처 경로를 기억해 갱신 때 그 경로에서 다시 복사하므로, 사라질 수 있는 워크트리 경로를 쓰지 않는다.
   - 기존 폴더가 저장소 사본과 다르면 `~/.orca/local-plugins.bak/<사본 폴더>`로 옮긴 뒤 복사한다. 백업은 직전 것 하나만 남는다.
   - 코드가 도는 플러그인은 Orca가 승인 지문을 요구한다. 설치기는 받은 권한을 출력한 뒤 그 지문으로 승인한다.
   - 이미 설치돼 있고 내용이 같으면 건너뛰고, 내용이 바뀌었으면 `orca plugin update`로 다시 복사한다. 다른 폴더에서 설치된 기록이면 제거 후 새로 설치한다.
   - 사본 설치가 끝나면 대체하는 원본 플러그인을 `orca plugin uninstall`로 제거한다. 사본 설치가 실패한 원본은 남긴다.
   - 여러 번 실행해도 결과가 같다.
   - 폴더 이름을 인자로 주면 그 폴더만 설치하고 그 사본이 대체하는 원본만 제거한다(`node .claude/orca-plugins/install.mjs agent-center-ko`).
3. Orca 오른쪽 사이드바에서 패널을 연다. 토큰 현황은 아래쪽 상태 표시줄에도 보이고, 누르면 Hammerspoon 사용량 오버레이를 여닫는다.

## 수정과 동기화

- 이 폴더가 원본이다. 사본을 고친 뒤 커밋하고 설치기를 다시 실행하면 이 PC의 설치본도 바뀐다.
- 커밋하기 전에 검증과 테스트를 돌린다.
  ```
  orca plugin validate .claude/orca-plugins/<폴더>
  orca plugin check .claude/orca-plugins/<폴더>
  orca plugin test .claude/orca-plugins/<폴더>
  ```
- 사본 파일은 원본과 비교하기 쉽도록 원본의 주석과 이름을 유지한다(JustApp 주석 형식·이름 규칙 적용 대상에서 제외). 새로 더한 코드의 주석만 한국어 명사형으로 쓴다.
- 새 플러그인을 더할 때는 원본을 그대로 복사해 먼저 커밋하고(번역 커밋의 차이가 보이도록), manifest `id`에 `-ko`를 붙인 뒤 문구를 바꾼다. 원본을 대체하면 `install.mjs`의 `REPLACES`에 원본 키를 적는다.
- 원본 새 버전을 따라갈 때는 원본 두 버전의 차이를 사본에 옮기고 문구만 다시 한국어로 맞춘다.
