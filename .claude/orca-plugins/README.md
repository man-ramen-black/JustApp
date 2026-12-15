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
| `git-log/` | `local.git-log` | emamalet.git-log 0.3.1 (영어 화면, 번역 안 함) | 커밋 상세의 바뀐 파일 목록 고정 높이와 끌어서 높이 조절, 그래프의 브랜치 이름이 잘리지 않게 변경, 편집기 탭 막대 + 메뉴에 Git Log 추가, diff 링크 파일을 만드는 `scripts/gitdiff_link.py` 추가 |
| `git-panel/` | `local.git-panel` | omerfarukgzr.git-panel 0.1.14 (영어 화면, 번역 안 함) | 편집기 탭에서 숨긴 Git 도구 창(커밋 그래프)을 다시 여는 버튼을 위쪽 막대와 가운데 빈 영역에 추가 |

## 자체 플러그인 목록

| 폴더 | 설치 키 | 내용 |
|---|---|---|
| `token-status/` | `local.token-status` | cswap에 등록된 Claude 계정과 Codex의 한도별 사용률, 균등 사용 기준, 소진 예상, 초기화 시각을 상태 표시줄과 사이드바 패널에 표시 |

- 자체 플러그인은 원본이 없어 폴더 이름과 id에 `-ko`를 붙이지 않고, 폴더 이름을 id로 쓴다. 자료 출처, 갱신 주기, 권한은 그 폴더의 `README.md`에 있다.

## 사본 공통

- 원본 버전·커밋, 파일별로 바꾼 곳, 원본을 따라갈 때 주의점은 각 사본 폴더의 `README.md`에 있다.
- 플러그인 id는 원본 뒤에 `-ko`를 붙여 원본과 겹치지 않는다. 화면 문구를 번역하지 않은 사본(`git-log`·`git-panel`)은 `-ko` 없이 원본 id를 그대로 쓴다. 폴더에서 설치하므로 설치 키의 게시자는 `local`이라 원본 키와 겹치지 않는다.
- 권한(`capabilities`·`execution`)은 원본과 같다. `orca plugin inspect <사본 폴더>`로 확인한다.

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
3. Orca 오른쪽 사이드바에서 패널을 연다. 토큰 현황은 아래쪽 상태 표시줄에도 보인다.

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
