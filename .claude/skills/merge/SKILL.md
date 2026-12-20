---
name: merge
description: 작업 브랜치를 release에 머지한다. 머지 방식(`--ff-only`, 리베이스 후 `--ff-only`, `--no-ff`)을 판정해 기본 체크아웃에서 머지하고 작업 워크트리·브랜치와 백업 브랜치를 정리한다. 사용자가 "머지", "머지해줘", "release에 넣어줘"라고 하거나 "마무리해줘"가 머지 단계에 이를 때 사용한다. 지시 없이 작업이 끝났다는 이유로 쓰지 않는다.
---

# 머지 스킬

## 원칙

- 커밋 정리는 머지 전에 `squash` 스킬로 끝낸다. 머지 단계에서 커밋을 합치지 않고 브랜치 히스토리를 그대로 올린다. 예외는 4단계의 "release 최근 커밋에 합치기"다.
- `git log --oneline release..<브랜치> -- docs/superpowers/`에 커밋이 나오면 머지하지 않고 먼저 `squash` 스킬로 그 커밋을 결과에서 뺀다.
- 머지 커밋 메시지는 git 기본 한 줄(`Merge branch '<브랜치>' into release`)에 타입 접두사·본문·`Co-Authored-By`를 붙이지 않는다.
- 머지로 앱이 바뀌었으면 설치 지시가 없어도 6단계대로 S24에 실사용 앱을 설치하고, 조건이 맞지 않으면 설치하지 않고 보고에 적는다.

## 1. 미커밋 변경 커밋

작업 브랜치 워크트리의 `docs/` 밖 미커밋 변경은 묻지 않고 `commit` 스킬로 먼저 커밋한다. 5단계 정리에서야 발견하면 그 변경이 빠진 채 머지된 뒤다. `docs/`는 미추적으로 두고, 이번 작업과 무관한 변경은 커밋하지 않고 보고한다.

## 2. 방식 판정

사용자가 방식을 지정했으면 판정하지 않고 그대로 쓴다(`리베이스 머지`는 3단계 리베이스 뒤 `--ff-only`, `일반 머지`는 리베이스 없이 `--no-ff`). 지정한 방식이 막히면 다른 방식으로 바꾸지 않고 중단·보고한다.

- 금지: `리베이스 머지`를 지정받았는데 `--ff-only`가 거부되자 `--no-ff`로 머지
- 허용: 다시 리베이스해 `--ff-only`를 내고, 두 번 넘게 밀리면 중단·보고

지정이 없으면 아래로 판정한다.

```
git merge-base --is-ancestor release <브랜치> && echo fast-forward-가능
git worktree list                 # 워크트리마다 체크아웃한 브랜치
git branch --no-merged release
git branch -a --contains <release..브랜치의 가장 오래된 커밋>   # 작업 브랜치·backup/* 밖에 나오면 재작성 금지
git diff --shortstat release...<브랜치>   # 갈라진 지점부터의 변경 크기
```

| 판정 | 리베이스 | 머지 |
|:---|:---|:---|
| fast-forward 가능(브랜치가 이미 release 끝 위) | 하지 않음 | `--ff-only` |
| 단독(다른 워크트리가 체크아웃한 release 미머지 브랜치가 없음) | `git rebase release` | `--ff-only` |
| 병행, 작은 변경(파일 2개 이하이고 20줄 이하) | `git rebase release` 한 번 | `--ff-only`, 거부되면 다시 리베이스하지 않고 `--no-ff` |
| 병행(그런 브랜치가 하나라도 있음), 그 밖 | 하지 않음 | `--no-ff` |

- 단독·병행 작은 변경이어도 작업 브랜치의 커밋이 push됐거나(`origin/*`) 다른 브랜치에 들어 있으면 리베이스하지 않고 `--no-ff`로 머지한다. 리베이스하면 같은 내용이 두 해시로 남는다.
- 워크트리 없이 남은 미머지 브랜치(`backup/*` 등)는 release를 움직이지 않으므로 병행 판정에서 뺀다.
- 판정이 애매하면 병행으로 처리한다. 단독으로 잘못 보고 리베이스하면 남의 커밋이 범위에 들지만, `--no-ff`는 머지 커밋 하나가 느는 데서 그친다.
- 병행에서 선형을 지키려 하면 다른 세션이 release를 계속 전진시켜 리베이스·`--ff-only` 재시도가 끝나지 않는다. 그래서 작은 변경도 한 번만 시도한다.
- 작은 변경은 커밋 수가 아니라 크기로 가른다. 커밋 1개라도 파일 수십 개를 바꾼 브랜치는 머지 커밋으로 한 덩어리를 남겨야 한 번에 보고 되돌릴 수 있다. (금지: 파일 19개·3242줄을 바꾼 커밋 1개짜리 브랜치를 리베이스해 이어 붙임)

## 3. 리베이스 (단독, 병행 작은 변경, 리베이스 머지를 지정받았을 때)

`git rev-parse release`를 적어 둔 뒤 작업 브랜치 워크트리에서 `git rebase release`로 올린다. 충돌은 "충돌 해소"대로 가른다.

- 리베이스 뒤 `git log --oneline HEAD..release`가 비어 있지 않으면 한 번 더 올린다(병행 작은 변경은 더 올리지 않고 `--no-ff`로 바꾼다). 두 번 넘게 밀리면 판정으로 고른 방식은 `--no-ff`로 바꾸고, 지정받은 방식이면 중단·보고한다.

## 4. 머지 (기본 체크아웃)

release는 기본 체크아웃(`git worktree list` 첫 줄)에 있다. 워크트리 세션의 격리 가드가 기본 체크아웃을 대상으로 한 git 명령(`git -C`)을 거부하면 `ExitWorktree(keep)`로 나와 머지한다. 작업 워크트리는 5단계에서 지우므로 다시 들어가지 않는다.

- 기본 체크아웃이 release가 아니면 바꾸지 않는다(다른 세션의 작업 트리). release로 임시 워크트리(`.claude/worktrees/merge-release`)를 만들어 거기서 머지하고 지운다.

기본 체크아웃은 세션 공용이다. 머지 전에 아래를 보고, 다른 세션의 상태를 치우지 않는다.

- `.git/MERGE_HEAD`가 있으면 다른 세션의 머지가 진행 중이다. `--abort`하거나 대신 해소하지 않고, `Monitor`로 `until [ ! -f .git/MERGE_HEAD ]; do sleep 20; done`을 걸어 끝나기를 기다린다.
- `git status --short`의 미커밋 변경 가운데 이번 머지가 건드리는 파일(`git diff --name-only HEAD...<브랜치>`)이 있으면 막는 파일을 적어 보고하고 멈춘다. 겹치지 않으면 진행한다.
    - 금지: 막는 파일을 `git stash`·`git reset`으로 치우고 머지(그 세션이 그 상태로 돌고 있을 수 있음)
    - 허용: 막는 파일 목록을 보고하고 멈춤
- `--no-ff`면 `git diff --cached --name-only`도 본다. staged 파일은 머지 커밋에 함께 실리므로 있으면 내리지 말고 멈춰 보고한다. `--ff-only`는 커밋을 만들지 않으므로 보지 않는다.

머지 전에 `git symbolic-ref --short HEAD | grep -qx release && git pull --ff-only origin release`로 release를 원격과 맞춘다. 다른 PC가 push한 커밋이 빠진 release에 머지하면 사용자의 push가 거부된다. release가 앞당겨져 `--ff-only`가 거부되면 아래 거부 처리를 따르고, 오프라인이거나 push하지 않은 로컬 커밋과 갈라져 받기가 실패하면 로컬 release에 그대로 머지하고 보고에 적는다.

머지 직전에 `git rev-parse release`를 적어 둔다. 6단계 앱 변경 판정, 7단계 "이번에 올라간 커밋"과 충돌 해소 뒤 확인의 기준이다. 브랜치 확인과 머지는 한 체인으로 낸다. 따로 확인하면 그 사이 다른 세션이 바꾼 브랜치에 머지가 올라간다(체인이 출력 없이 1로 끝나면 release가 아닌 것이다).

```
git symbolic-ref --short HEAD | grep -qx release && git merge --ff-only <브랜치>
git symbolic-ref --short HEAD | grep -qx release && git merge --no-ff --no-edit <브랜치>
```

- `--ff-only`가 거부되면 그 사이 release가 움직인 것이다. 판정으로 고른 방식이면 다시 리베이스하지 않고 `--no-ff`로 바꾸고, 리베이스 머지를 지정받았으면 3단계를 다시 밟는다(밀림 상한은 3단계와 같다). 세션이 이미 워크트리 밖이면 다시 들어가지 않고 `git -C <작업 워크트리> rebase release`로 낸다.
- `--no-ff` 충돌은 "충돌 해소"대로 해소한 뒤 머지 커밋을 만든다. 커밋 직전 `git diff --cached --name-only`에 `git diff --name-only HEAD...<브랜치>` 밖의 파일이 있으면 해소하는 사이 다른 세션이 staged 한 것이므로 멈춰 보고한다. 충돌을 해소하며 컴파일을 맞추려고 고친 파일은 예외다.

### release 최근 커밋에 합치기

같은 세션이 방금 release에 올린 최근 커밋의 파일만 다시 고친 후속 브랜치는 커밋을 따로 올리지 않고 그 커밋과 한 커밋으로 바꾼다. 조건(최근 커밋이 3시간 안, 머지 커밋 아님, push 안 됨, 다른 브랜치에 없음, 이 세션 기록에 그 해시가 있음)은 `.claude/hooks/require-followup-fold-into-release-tip.mjs`가 판정해 위의 일반 머지 명령을 거부하고 알린다. 주제가 다른 변경이면 일반 머지 명령 끝에 `# separate-commit`을 붙여 다시 낸다.

1. 작업 워크트리에서 `git rebase release`로 브랜치를 최근 커밋 위에 올린다.
2. `commit` 스킬로 두 변경을 아우르는 메시지를 새로 써 스크래치패드에 둔다. 앞 커밋 메시지를 이어 붙이지 않는다.
3. 기본 체크아웃에서 아래를 한 체인으로 낸다. `--date`는 앞 커밋의 `git log -1 --format=%aI <앞 커밋>`, 파일은 두 커밋이 고친 파일 전부다. 경로를 지정한 커밋이라 다른 세션이 staged 해 둔 파일은 실리지 않는다.
   ```
   git symbolic-ref --short HEAD | grep -qx release && git rev-parse HEAD | grep -qx <앞 커밋 전체 해시> && git merge --ff-only <브랜치> && git reset --soft <앞 커밋>^ && git commit --date="<앞 커밋 작성 시각>" -F <메시지 파일> -- <파일…> # fold-into-release-tip
   ```
4. `git diff --quiet <브랜치> release && echo 같은-트리`로 합친 커밋의 트리가 브랜치 끝과 같은지 본다. 7단계 보고에 앞 커밋 해시가 합친 커밋으로 바뀐 것을 적는다.

## 충돌 해소 (3·4단계 공통)

| 충돌 | 처리 |
|:---|:---|
| import를 양쪽이 각자 더했다 | 양쪽을 남긴다 |
| 표·목록 문서에 양쪽이 각자 행을 더했다 | 가리키는 대상이 다르면 양쪽을 남긴다. 같은 대상을 다른 표현으로 등록했으면 포괄하는 쪽만 남기고 지운 행을 보고에 적는다 |
| 규칙 문서(`CLAUDE.md`·`.claude/**`)의 같은 문장을 양쪽이 각자 고쳤다 | release 쪽을 채택하고, 버리는 쪽에만 있던 정보를 옮긴다 |
| 같은 로직을 양쪽이 다르게 고쳤다 | `git rebase --abort`(머지면 `git merge --abort`) 후 보고한다 |

해소했으면 커밋(리베이스는 `--continue`) 전에 아래를 모두 본다.

- 양쪽 유지로 해소할 때 마커 세 줄만 지우지 않는다. git은 양쪽 블록의 공통 꼬리(함수를 닫는 괄호, 다음 선언의 첫 줄)를 충돌 밖에 한 번만 두어, 마커만 걷으면 한쪽 블록이 그 꼬리 없이 남는다. 해소 구간의 앞뒤 줄이 이어지는지 본다.
- 컴파일한다(`:app:compileDebugKotlin`, 테스트 코드가 대상이면 `:app:compileDebugAndroidTestKotlin`). 한쪽이 지운 import를 다른 쪽 신규 코드가 쓰는 경우처럼 충돌 없이 자동 병합된 부분은 컴파일에서만 드러난다.
- 지운 것이 되살아났는지 본다. 양쪽 유지로 해소하면 지운 것이 돌아오고, 컴파일은 그것을 잡지 못한다.
    - 이번 작업이 지운 식별자: 상대 블록에 함께 들어 있으면 다시 들어온다. 정의만 남고 호출부가 없는지 `git grep`으로 본다.
    - 상대가 통합한 것: 내 사본으로 덮으면 호출부가 있는 채로 통합이 되돌아가 위 확인과 컴파일을 함께 통과한다. 상대가 지운 식별자를 머지 전 release(3·4단계에서 적은 해시)에서 센다.
      ```
      git diff --name-only <분기점> <머지 전 release 해시>     # 상대가 지운 식별자를 뽑는 범위(분기점은 git merge-base release <브랜치>)
      git grep -c "<그 식별자>" <머지 전 release 해시>         # 0이면 되살린 것, 1 이상이면 파일 간 이동
      ```
    - 양쪽이 같은 동작을 각자 통합했으면 다른 이름으로 충돌 없이 둘 다 남는다. 고치지 않고 두 식별자와 호출부 파일을 보고에 적는다. 통일하면 머지 밖 파일의 호출부가 바뀌는데 머지에는 그 검증이 없다.

## 5. 정리

`git branch --merged release`에 작업 브랜치가 있는지 확인한다. 없으면 아무것도 지우지 않고 보고한다. 머지가 확인되면 아래 순서로 지운다. 백업을 먼저 고르는 것은 작업 브랜치를 지우면 그 reflog도 함께 사라져 백업을 가릴 수 없기 때문이다.

1. 이번 작업의 백업 고르기: 해시가 작업 브랜치 reflog에 있는 `backup/*`만 고른다(`squash`는 재작성 직전 HEAD로 백업을 만든다). 이름으로 고르면 어긋난 이름을 놓치고 이름이 비슷한 다른 작업의 백업을 잡는다.
   ```
   git branch --list 'backup/*' --format='%(objectname) %(refname:short)'
   git reflog show --format=%H <작업 브랜치>
   ```
   - 금지: `git branch --list 'backup/feature-login*'`으로 고름(`feature/login-log`의 백업도 잡힘)
   - 허용: 첫 목록에서 해시가 둘째 목록에 있는 것만 고름
2. 작업 워크트리와 브랜치 삭제: 워크트리에 남아 커밋으로 검토받는 것은 머지 전 상태에만 해당하므로, 사용자가 남기라고 했을 때만 남긴다.
   - 워크트리에 `docs/` 밖의 미커밋 변경이 있으면 지우지 않고 보고한다.
   - 커밋하지 않는 `docs/superpowers/` 문서는 기본 체크아웃의 같은 경로로 먼저 옮긴다. `remove --force`가 함께 지운다.
   - `git worktree remove --force <워크트리>` 후 `git branch -D <브랜치>`. 머지는 위에서 확인했고, `-d`는 push한 뒤 스쿼시한 브랜치를 원격 기준으로 거부한다.
3. 1에서 고른 백업을 `git branch -D`로 지운다. 작업 브랜치를 남겼어도 지운다.
4. 이번 작업의 리뷰 브랜치(`review/<주제>`·`<버전>/review/<주제>`와 그 `-old-<n>`, `<주제>`는 작업 브랜치명의 마지막 `/` 뒤)를 `git branch -D`로 지운다. 리뷰 브랜치에는 커밋하지 않으므로 작업 브랜치에 없는 내용이 없다.
5. auto-memory 디렉터리(세션 시스템 프롬프트가 알려 주는 경로)에서 `grep -l "규칙 이동: <브랜치>"`로 찾은 메모리는 지우고, `MEMORY.md`에서 그 파일을 가리키는 줄도 지운다. 그 내용은 이번 머지로 release 규칙에 들어갔다.

## 6. S24 실사용 앱 설치

S24는 사용자가 실제로 쓰는 휴대폰이라 아래 조건이 모두 맞을 때만 기본 체크아웃에서 S24 한 대에 설치한다. 하나라도 맞지 않으면 설치하지 않고 맞지 않은 조건을 보고에 적는다.

- 앱이 바뀌었다: `git diff --name-only <머지 직전 release 해시> release -- app core feature gradle '*.gradle.kts' gradle.properties`가 비어 있지 않다(`test/` 모듈은 테스트 전용이라 뺀다).
- 기본 체크아웃에서 머지했다. 4단계 임시 워크트리로 머지했으면 설치하지 않는다.
- S24(`model:SM_S921N`)가 연결돼 있다. 다른 기기에는 설치하지 않는다.
- 휴대폰을 쓰는 중이 아니다: 입력이 20초 넘게 없고 잠금 화면이 아니다. 빌드가 몇 분 걸려 빌드 전에 본 상태는 설치 시점과 다르므로 빌드를 먼저 끝내고 설치 직전에 본다.

```
S=$(adb devices -l | awk '$2=="device" && /model:SM_S921N/ {print $1}')   # 비면 S24 미연결
./gradlew assembleStable
adb -s $S shell "dumpsys power | grep 'lastUserActivityTime='; dumpsys window | grep 'isKeyguardShowing='"
# lastUserActivityTime=… (<N> ms ago)의 N이 20000 이상이고 isKeyguardShowing=false일 때만 설치
ANDROID_SERIAL=$S ./gradlew installStable
```

## 7. 보고

- 판정 결과와 근거(병행이면 다른 워크트리의 브랜치명) 또는 사용자 지정, 쓴 머지 방식
- release 최신 커밋과 이번에 올라간 커밋(`git log --oneline <머지 직전에 적은 release 해시>..release`)
- 지운 브랜치(작업·백업·리뷰)·메모리, 남긴 브랜치(원격 브랜치 포함)·워크트리
- 해당하면 지운 중복 행, 양쪽이 각자 통합한 같은 동작(두 식별자와 호출부 파일)
- S24 설치 여부(안 했으면 맞지 않은 조건)
- push 여부
- release 최근 커밋에 합쳤으면 바뀐 해시(`<앞 커밋> → <합친 커밋>`)
