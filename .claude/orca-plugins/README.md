# Orca 플러그인 한국어 사본

Orca 커뮤니티 플러그인을 복사해 화면 문구를 한국어로 바꾼 사본과, 다른 PC에 같은 상태를 만드는 설치기다. 새 PC에서는 저장소 루트에서 아래 한 줄을 실행한다.

```
node .claude/orca-plugins/install.mjs
```

## 사본 목록

| 사본 폴더 | 설치 키 | 원본 | 바꾼 범위 |
|---|---|---|---|
| `agent-center-ko/` | `local.agent-center-ko` | klausbegnis.agent-center 0.4.1 (영어 화면) | 화면 문구와 게임 모드 한국어화, Windows에서 Orca CLI를 찾지 못하던 문제 수정 |
| `office-tycoon-ko/` | `local.office-tycoon-ko` | palulabs.office-tycoon 0.2.14 (영어 화면) | 화면 문구 한국어화, 완료 캐릭터 머리 위 경과 시간 표시 추가 |
| `subagent-graph-ko/` | `local.subagent-graph-ko` | chandraliuswanto.subagent-graph 0.4.2 (영어 화면) | 화면 문구 한국어화, 워커 카드에 작업 한 줄 결과 표시 추가 |

- 원본 버전·커밋, 파일별로 바꾼 곳, 원본을 따라갈 때 주의점은 각 사본 폴더의 `README.md`에 있다.
- 플러그인 id는 원본 뒤에 `-ko`를 붙여 원본과 겹치지 않는다. 폴더에서 설치하므로 설치 키의 게시자는 `local`이다.
- 권한(`capabilities`·`execution`)은 원본과 같다. `orca plugin inspect <사본 폴더>`로 확인한다.
- `subagent-graph-ko`는 Claude Trajectory(chrisluo5311.claude-trajectory) 대신 쓰는 플러그인이라, 설치기가 Trajectory도 원본으로 보고 제거한다. 오케스트레이션 기록을 읽어 터미널 탭 워커도 보여 준다.

## 새 PC 설치

1. Orca 앱을 실행해 둔다. `orca` 명령이 PATH에 있어야 한다(Orca 1.4.306에서 확인).
2. 저장소 루트에서 설치기를 실행한다.
   ```
   node .claude/orca-plugins/install.mjs
   ```
   - 사본 폴더를 `~/.orca/local-plugins/<사본 폴더>`로 복사하고 그 폴더에서 설치한다. Orca는 폴더 설치의 출처 경로를 기억해 갱신 때 그 경로에서 다시 복사하므로, 사라질 수 있는 워크트리 경로를 쓰지 않는다.
   - 기존 폴더가 저장소 사본과 다르면 `~/.orca/local-plugins.bak/<사본 폴더>`로 옮긴 뒤 복사한다. 백업은 직전 것 하나만 남는다.
   - 코드가 도는 플러그인은 Orca가 승인 지문을 요구한다. 설치기는 받은 권한을 출력한 뒤 그 지문으로 승인한다.
   - 이미 설치돼 있고 내용이 같으면 건너뛰고, 내용이 바뀌었으면 `orca plugin update`로 다시 복사한다. 다른 폴더에서 설치된 기록이면 제거 후 새로 설치한다.
   - 사본 설치가 끝나면 대체하는 원본 플러그인을 `orca plugin uninstall`로 제거한다. 사본 설치가 실패한 원본은 남긴다.
   - 여러 번 실행해도 결과가 같다.
   - 사본 폴더 이름을 인자로 주면 그 사본만 설치하고 그 사본이 대체하는 원본만 제거한다(`node .claude/orca-plugins/install.mjs agent-center-ko`).
3. Orca 오른쪽 사이드바에서 패널을 연다.

## 수정과 동기화

- 이 폴더가 원본이다. 사본을 고친 뒤 커밋하고 설치기를 다시 실행하면 이 PC의 설치본도 바뀐다.
- 커밋하기 전에 검증과 테스트를 돌린다.
  ```
  orca plugin validate .claude/orca-plugins/<사본 폴더>
  orca plugin check .claude/orca-plugins/<사본 폴더>
  orca plugin test .claude/orca-plugins/<사본 폴더>
  ```
- 사본 파일은 원본과 비교하기 쉽도록 원본의 주석과 이름을 유지한다(JustApp 주석 형식·이름 규칙 적용 대상에서 제외). 새로 더한 코드의 주석만 한국어 명사형으로 쓴다.
- 새 플러그인을 더할 때는 원본을 그대로 복사해 먼저 커밋하고(번역 커밋의 차이가 보이도록), manifest `id`에 `-ko`를 붙인 뒤 문구를 바꾼다. 원본을 대체하면 `install.mjs`의 `REPLACES`에 원본 키를 적는다.
- 원본 새 버전을 따라갈 때는 원본 두 버전의 차이를 사본에 옮기고 문구만 다시 한국어로 맞춘다.
