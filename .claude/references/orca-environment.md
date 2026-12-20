# Orca 환경 참고

- `orca-cli`·`computer-use`·`orchestration` 스킬은 Orca가 `~/.agents/skills/`에 설치하므로 저장소에 두지 않는다.

## 워크트리

- 기본 체크아웃은 `git worktree list` 첫 줄(`~/AndroidStudioProjects/JustApp`, Orca 사이드바의 JustApp 기본 항목)이며 세션은 여기서 시작한다. Orca 저장소 기준 브랜치(worktreeBaseRef)는 `release`다.
- 새 브랜치를 만들기 전에 기본 체크아웃에서 `git symbolic-ref --short HEAD | grep -qx release && git pull --ff-only origin release`로 release를 원격과 맞춘다. 다른 PC가 push한 커밋이 빠진 release에서 분기하면 옛 코드를 기준으로 작업하게 된다. 오프라인이거나 push하지 않은 로컬 커밋과 갈라져 실패하면 로컬 release에서 분기하고 알린다.
- 새 브랜치는 `git worktree add -b <브랜치> .claude/worktrees/<주제> release` 후 `EnterWorktree(path)`로 세션을 옮긴다. `EnterWorktree(name)`은 origin 기본 브랜치(`master`)에서 분기하므로 쓰지 않는다. 기존 브랜치는 `git -C <기본 체크아웃> worktree add .claude/worktrees/<주제> <브랜치>` 후 같은 방식으로 옮긴다.
- `orca worktree create`로 최상위 워크트리를 만들지 않는다. 브랜치명의 `/`가 `-`로 바뀌고 사이드바 항목이 계속 늘어난다. `.claude/worktrees` 아래는 외부 워크트리 숨김(`externalWorktreeVisibility: hide`)이라 사이드바에 늘어나지 않는다.
- "새 세션에서 워크트리 만들어서 진행"은 위처럼 워크트리를 만들고 커밋하지 않는 `docs/superpowers/`·`local.properties`를 복사한 뒤, `orca agent launch --agent claude --worktree id:<JustApp repoId>::<기본 체크아웃>`으로 기본 체크아웃에 세션을 띄우고 프롬프트 첫 단계에 `EnterWorktree(path)`를 넣는다. 숨김 외부 워크트리라 Orca에서 그 경로를 직접 대상으로 잡지 않는다.
- 워크트리 세션을 다시 열 때(`--resume`)도 같은 이유로 `orca terminal create --worktree id:<JustApp repoId>::<기본 체크아웃> --keep-open --command "cd .claude/worktrees/<주제>; claude --dangerously-skip-permissions --resume <세션 ID>"`로 기본 체크아웃에 탭을 만들고(`--keep-open`이 없으면 워커가 띄운 탭은 그 워커와 함께 닫히고, 시험 탭으로 보고 닫게 하는 `~/.claude/hooks/require-closing-orca-test-tabs.mjs`의 대상이 됨) `orca terminal switch`로 화면을 옮긴다. 세션 기록은 워크트리 경로 기준이라 `cd` 없이는 찾지 못한다.
- 기본 체크아웃에서 시작해 `EnterWorktree`로 옮긴 세션에는 시작할 때 읽은 release의 `CLAUDE.md`와 워크트리의 `CLAUDE.md`가 함께 남고, 스킬도 기본 체크아웃 것과 워크트리 것(`.claude/worktrees/<주제>:<스킬>`)이 두 벌로 보인다. 워크트리 파일을 고칠 때는 워크트리 스킬을 쓴다. 워크트리에서 바로 시작한 세션은 워크트리 것만 읽는다. 그래서 옮겨 갈 브랜치가 release보다 뒤처져 `CLAUDE.md`·`.claude/`가 옛 버전이면 release를 먼저 병합해 두 문서를 같게 맞춘다.
- 워크트리 세션(워크트리에서 시작했거나 `EnterWorktree`로 옮긴 세션)의 격리 가드는 대상 저장소를 확인할 수 없는 git 명령을 거부한다. 기본 체크아웃을 가리키는 `git -C`·작업 디렉터리, 셸 변수·명령 치환(heredoc 치환은 통과)·루프·`xargs`가 든 git 명령, `cd`를 낀 복합 명령이 해당하므로 경로를 그대로 적은 한 줄 명령으로 나눠 쓴다.
- 기본 체크아웃이나 이 세션이 들어 있는 워크트리를 다뤄야 하면(release 머지, 그 워크트리·브랜치 삭제) 할 수 없다고 보고하지 않고 `ExitWorktree(keep)`로 나와서 한다.
- 기본 체크아웃에서 띄운 서브에이전트는 세션이 워크트리로 옮겨 가면 Bash가 모두 거부되므로, 서브에이전트가 끝난 뒤 옮긴다.
