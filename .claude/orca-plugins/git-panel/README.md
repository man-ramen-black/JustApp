# Hay Git (Orca Hay Git 수정 사본)

Orca 커뮤니티 플러그인 Hay Git 0.1.14를 고친 사본입니다. 화면 문구는 번역하지 않고 원본 영어 그대로 둡니다.
폴더에서 설치하면 설치 키가 `local.git-panel`이 되며 원본 `omerfarukgzr.git-panel`을 대체합니다.
diff 링크와 Git 로그 링크 파일을 만드는 `scripts/gitdiff_link.py`·`scripts/gitlog_link.py`도 이 폴더에 함께 둡니다.

## 원본

- 이름: Hay Git (`omerfarukgzr.git-panel`)
- 원본 버전: 0.1.14
- 사본 버전: `0.1.14-local.1`
- 원본 커밋: `a708e3b310b960c0a2744e03e77bb839d8142a95`
- 원본 저장소: [omerfarukgzr/orca-git-plugin](https://github.com/omerfarukgzr/orca-git-plugin)
- 미러 태그: `omerfarukgzr/orca-git-plugin/0.1.14`
- 라이선스: MIT (`LICENSE`, 원본 그대로)
- Orca가 설치한 폴더를 그대로 복사했습니다(내용 해시 `b6844728`). 원본 README는 이 문서로 바꿨습니다.

## 기능 요약

- IntelliJ IDEA의 Git 화면과 비슷한 커밋·Log 그래프·diff·blame 화면
- 오른쪽 사이드바 패널 두 개(Commit, Git)와, 편집기 탭으로 여는 전체 화면(`.gitpanel`)
- 편집기 탭 전체 화면은 위쪽 막대, 가운데 Git 도구 창(Log·Console), 오른쪽 Commit 열과 세로 막대로 이루어짐

## 사본에서 바꾼 것

| 바꾼 것 | 파일 |
|---|---|
| 편집기 탭에서 Git 도구 창을 숨기면 위쪽 막대 오른쪽(Push 버튼과 설정 버튼 사이)에 `Git Log` 버튼을 보이고, 누르면 Git 도구 창을 다시 엶. 열려 있는 동안에는 숨김 | `ui/orca-bundle.js`(workbench.js 부분의 `buildTop`·`applyLayout`) |
| 열린 diff 탭이 없을 때 가운데에 보이던 안내 문구 `Open the Git tool window (⌘9)`를 같은 글자의 버튼으로 바꿔 누르면 Git 도구 창을 엶 | `ui/orca-bundle.js`(workbench.js 부분의 `buildWorkbench`) |
| `.gitpanel` 파일 내용이 `{"view":"diff","opener":{…}}`이면 그 탭은 적힌 diff(opener `diff`·`texts`)만 보이고, 패널이 연 diff로 바뀌지 않으며 가운데 탭 존재도 보고하지 않음 | `hosts/orca/panel.js`(`documentKind`·`linkOpener`), `hosts/orca/editor.js` |
| `.gitpanel` 파일 내용이 `{"view":"log","commit":…,"repo":…}`이면 그 탭은 터미널이 속한 작업 공간과 상관없이 적힌 저장소에 고정되고, 커밋 목록을 읽은 뒤 Git 도구 창의 Log 탭에서 그 커밋을 선택함 | `hosts/orca/panel.js`(`documentKind`·`linkLog`·`revealLinkCommit`) |
| Orca 어두운 테마에서 기본 스킨의 따뜻한 회색 바탕·글자·선을 Orca가 패널에 넘기는 테마 색(`--orca-card`·`--orca-background` 등)으로 바꿔 Orca 사이드바와 Flightdeck 사본의 무채색 어두운 바탕에 맞춤. 팝업·대화상자는 한 단계 밝은 `--orca-popover`. 밝은 테마와 IntelliJ 스킨, 상태·diff·그래프·강조 색은 원본 그대로 | `hosts/orca/look/look.css` |
| Log의 Changed Files에서 고른 파일, 접은 폴더, 스크롤을 커밋 선택과 함께 기억해, 다시 로드한 패널·탭에서 같은 커밋 선택을 되살릴 때 함께 되살림. 원본은 커밋 선택과 커밋 목록 스크롤만 되살림 | `ui/orca-bundle.js`(`/* ==== git/log-place.js ==== */`의 `read`, `git/log.js`의 `selectionChanged`·`createDetails` 호출, `git/log-details.js`의 `restoreFiles`·`remember`) |
| Git 로그 링크 탭은 Log 자리(커밋 선택, Changed Files)를 링크마다 따로 기억하고, 기억한 자리가 있으면 링크 커밋을 다시 고르지 않음. Orca가 편집기 탭을 다시 보일 때마다 프레임을 새로 만들어 원본 동작으로는 돌아올 때마다 링크 커밋으로 돌아감 | `hosts/orca/panel.js`(`placeScope`·`revealLinkCommit`) |
| 편집기 탭 전체 화면에서 가운데에 연 탭(diff, 파일 보기, 비교 등)을 저장소마다(링크 탭은 링크마다) 기억해, 다시 만든 프레임에서 다시 열고 앞에 있던 탭을 고름 | `hosts/orca/panel.js`(`keepEditorTabs`) |
| 업데이트 확인(6시간마다 GitHub 두 곳 읽기)을 끔 | `hosts/orca/worker.mjs`(`activate`의 `start`) |
| diff 링크·Git 로그 링크 파일을 만드는 스크립트 추가 | `scripts/gitdiff_link.py`, `scripts/gitlog_link.py` |
| 코드 글자 크기와 줄 높이를 Orca 편집기에서 떼어 냄(글꼴 종류는 계속 Orca를 따름). diff 도구 막대의 `−`·크기 숫자·`+` 버튼이나 ⌥⌘-·⌥⌘0·⌥⌘=로 줄이고 기본값으로 되돌리고 키움. diff, 파일 보기, blame, Log의 diff 미리보기가 같은 크기를 씀 | `ui/orca-bundle.js`(look.js 부분의 `Git.codeSize`·`normalise`, diffview-bar.js 부분의 `toolbar`·`SIZE_KEYS`, 줄 높이가 바뀔 때 읽던 줄을 지키는 diffview.js·fileview.js·log-preview.js 부분), `ui/css/orca-bundle.css`(`.gd-size`) |
| 파일 하나의 diff를 그 diff만 보이는 Orca 탭으로 엶(`Show Diff in Its Own Orca Tab`). Log의 Changed Files와 Commit의 변경 목록, Stash는 우클릭 메뉴에, 앞의 두 목록과 diff 도구 막대는 같은 이름의 버튼에도 있음 | `ui/orca-bundle.js`(openers.js 부분의 `Git.ownTab`, log-details.js·commit.js·stash-view.js·diffview-bar.js 부분의 메뉴와 버튼), `hosts/orca/tab.mjs`(`own`), `hosts/orca/worker.mjs`(`tab.own`), `hosts/orca/panel.js`(`openOwnTab`·`linkRepo`), `hosts/orca/editor.js`(`showLink`), `tests/own-link.test.mjs` |
| ⌃W로 앞에 보이는 diff부터 하나씩 닫음. 글 입력칸에 커서가 있거나 대화상자·메뉴가 열려 있으면 닫지 않음. 닫을 diff가 없으면 ⌘W로 탭을 닫으라는 알림을 띄움 | `ui/orca-bundle.js`(pages.js 부분 끝의 `keydown`, workbench.js 부분의 ⌃W 분기 삭제), `hosts/orca/panel.js`(`leaveTab`) |
| 이름을 `Hay Git (local)`로, 버전을 `0.1.14-local.1`로 바꿔 원본과 구분 | `orca-plugin.json` |
| 사이드바 패널(커밋, Log)에 `whenHidden: "keep"`을 둬 다른 사이드바 패널로 바꿨다가 돌아와도 패널을 다시 로드하지 않음(Orca 1.4.291 이상이라 `engines.orca`도 올림). Orca는 숨긴 패널을 가장 최근 것 하나만 30분까지 유지함 | `orca-plugin.json` |

원본에도 다시 여는 수단은 있습니다(오른쪽 세로 막대 맨 아래의 아이콘, ⌘9). 다만 글자 없는 아이콘이 오른쪽 아래 구석에 있어, Git 도구 창 오른쪽 위의 `—`(Hide)로 숨긴 뒤 다시 열 곳을 찾기 어렵습니다.
숨김 상태는 `localStorage`의 `git-panel:wb.git`에 남아 탭을 다시 열어도 유지됩니다.

### 코드 글자 크기를 떼어 낸 이유

원본은 Orca의 `editor.readTypography`가 주는 글자 크기를 그대로 씁니다. 이 값에는 편집기 글자 확대(⌘+·⌘-)가 들어 있고, Orca는 그 확대 값 하나를 코드 편집기와 마크다운 화면에 함께 씁니다. 그래서 마크다운 글자를 키우면 diff도 커졌습니다.

- 기본값은 사본을 처음 연 때 Orca가 준 크기와 줄 높이 비율입니다
- ⌘+·⌘-·⌘0은 Orca가 플러그인 화면보다 먼저 가져가므로 diff 탭에서 눌러도 diff 크기가 아니라 Orca 편집기와 마크다운 크기가 바뀝니다
- Orca 창 전체 확대는 플러그인 화면도 함께 키우며 플러그인이 가를 수 없습니다

## 다시 로드돼도 남는 것

Orca는 편집기 탭(`.gitpanel`)을 다른 탭에 갔다가 다시 보일 때마다 프레임을 새로 만들고(플러그인 로그의 `panel git: boot`가 그때마다 찍힘), 사이드바 패널도 가장 최근에 숨긴 것 하나만 30분까지 유지합니다. 새로 만든 프레임은 `sessionStorage`가 비어 있고 `localStorage`는 남으므로, 아래 상태를 `localStorage`에 12시간까지 남깁니다.

| 상태 | 키(`git-panel:` 뒤) | 되살리는 곳 |
|---|---|---|
| Log 커밋 선택과 커밋 목록 스크롤(원본), Changed Files 선택·접은 폴더·스크롤(사본) | `log.place:<저장소>`, 링크 탭은 `log.place:<저장소>#link:<커밋>` | 사이드바 Git 패널, 편집기 탭의 Log |
| 코드 글자 크기와 기본값(사본). 12시간이 지나도 지우지 않음 | `code.size` | diff, 파일 보기, blame, diff 미리보기 |
| 가운데에 연 탭 목록과 앞에 있던 탭(사본) | `editor.tabs:<저장소>`, 링크 탭은 `editor.tabs:<저장소>#link:<커밋>` | 편집기 탭 전체 화면 |

- 같은 Git 로그 링크를 탭을 닫은 뒤 12시간 안에 다시 누르면 링크 커밋이 아니라 그 탭에서 마지막으로 본 자리가 열립니다. Orca가 편집기 탭을 닫았는지 알려 주지 않아, 다시 보인 탭과 다시 연 탭을 가리지 못합니다.
- 가운데 탭 안에서 옮겨 간 파일(Next File)은 opener를 거치지 않아 처음 연 파일로 되살아납니다.
- 사이드바 패널이 가운데로 넘긴 탭(`{"view":"diff"}` 탭)은 원본대로 워커가 기억한 opener로 다시 엽니다.

## 단독 diff 탭

`Show Diff in Its Own Orca Tab`은 워커가 아래 diff 링크 스크립트와 같은 꼴의 링크 파일을 지금 작업 공간의 `.git-panel/links/`에 쓰고 그 파일을 Orca 탭으로 엽니다. 다른 파일이나 커밋을 골라도 그 탭은 바뀌지 않습니다.
원본에 있던 `Show Diff in a New Tab`은 그대로이며, 전체 화면 Hay Git 안에 탭을 하나 더 만듭니다.

- 탭 제목은 링크 파일 이름입니다. 커밋은 `Foo.kt @1a2b3c4d`, 커밋 전 변경은 `Foo.kt @local`, 스태시는 `Foo.kt @stash-1a2b3c4d`, 두 리비전 비교는 `Foo.kt @<앞>..<뒤>` 꼴입니다. 이름이 같은 다른 파일은 폴더 이름을 괄호로 붙입니다
- 같은 diff를 다시 열면 같은 파일을 쓰므로 Orca가 이미 열린 탭으로 갑니다
- 커밋 전 변경의 탭은 파일이 더 바뀌면 바뀐 내용으로 갱신합니다. 커밋하거나 되돌려 변경이 없어지면 `No local changes` 안내로 바뀌고, 그 파일이 다시 바뀌면 diff를 다시 보입니다
- 링크 파일에 저장소를 적으므로(`repo`) 작업 공간을 옮겨도 처음 연 저장소의 diff를 보입니다
- 링크 정리는 diff 링크 스크립트와 같은 40개 기준을 함께 씁니다. 40개를 넘어 지워진 링크의 탭은 다시 열어야 합니다
- 작업 공간 폴더가 저장소나 워크트리의 루트가 아니면 열지 못하고 알림을 띄웁니다

시험은 저장소 루트에서 `node --test .claude/orca-plugins/git-panel/tests/*.test.mjs`로 돌립니다.

## ⌃W와 ⌘W

| 초점이 있는 곳 | ⌃W |
|---|---|
| 전체 화면 Hay Git | 앞에 보이는 diff 탭 하나를 닫음. 닫을 탭이 없으면 알림 |
| 단독 diff 탭, 사이드바가 가운데로 넘긴 diff 탭 | 그 위에 겹쳐 연 화면(파일 보기 등) 하나를 닫음. 없으면 알림 |
| 사이드바 Commit·Git 패널 | 패널 위에 겹쳐 연 화면 하나를 닫음. 없으면 아무 일도 없음(가운데 탭은 닫지 않음) |

- ⌃W로 Hay Git 탭 자체를 닫지는 못합니다. Orca 1.4.318은 플러그인에 편집기 탭을 닫는 기능을 주지 않고, 화면이 스스로 `window.close()`를 부르면 그 화면을 새로 만들어 되돌립니다
- ⌘W는 Orca가 플러그인 화면보다 먼저 가져가 탭을 바로 닫으므로 안쪽 diff부터 닫게 할 수 없습니다
- 커밋 메시지를 쓰다가 ⌃W로 diff를 닫아도 메시지는 남습니다. ⌘W로 탭을 닫으면 원본과 같이 쓰던 메시지가 사라집니다

## diff 링크 스크립트

원본의 diff 탭은 저장소마다 내용이 고정된 파일 하나(`.git/git-panel/Diff.gitpanel`)를 열고, 무엇을 보일지는 플러그인이 기억하는 마지막 diff가 정합니다. 그래서 링크마다 다른 diff를 열 수 없어 링크 파일이 opener를 직접 싣게 했습니다.
`scripts/gitdiff_link.py`는 커밋이나 범위의 파일마다 링크 파일(메인 체크아웃의 `.git-panel/links/<파일 이름> @<해시 8자>.gitpanel`, 범위는 `@<base>..<tip>`)을 만들고 그 절대 경로를 출력합니다. Orca에서 그 경로를 누르면 그 파일의 diff 탭이 열립니다.

```
python3 ~/.orca/local-plugins/git-panel/scripts/gitdiff_link.py <커밋|base..tip> [파일 이름…]
```

- 한 커밋은 opener `diff`(`kind: 'commit'`, 머지 커밋은 첫 부모를 `parent`로)로, 범위는 opener `texts`(두 리비전의 파일 비교)로 엽니다. 인자 형식은 `ui/orca-bundle.js`의 `/* ==== git/openers.js ==== */` 머리 주석과 같아야 합니다
- 최근 40개만 남기고, `/.git-panel/`을 저장소의 `info/exclude`에 넣습니다(원본이 연결된 워크트리의 노트에 쓰는 줄과 같음)

## Git 로그 링크 스크립트

`scripts/gitlog_link.py`는 커밋마다 링크 파일(메인 체크아웃의 `.git-panel/links/log-<해시 8자>.gitpanel`)을 만들고 그 절대 경로를 출력합니다. Orca에서 그 경로를 누르면 편집기 탭 전체 화면이 그 저장소로 열리고 Log 탭에서 그 커밋이 선택됩니다.

```
python3 ~/.orca/local-plugins/git-panel/scripts/gitlog_link.py <커밋|브랜치…>
```

- 커밋은 지금 디렉터리의 저장소에서 찾고, Log는 메인 체크아웃으로 엽니다. 메인 체크아웃의 Log는 모든 로컬 브랜치를 걸어 머지하지 않은 워크트리 브랜치의 커밋도 선택됩니다
- 다른 저장소 세션의 터미널에서 눌러도 Orca는 작업 공간 밖 파일을 그 세션 쪽에 열기 때문에, 탭이 작업 공간을 따르지 않고 링크에 적힌 저장소를 엽니다
- 파일 이름에 공백이 없어 `Git Log: <경로>`처럼 라벨 뒤에 두어도 터미널이 경로를 링크로 알아봅니다
- 최근 60개만 남깁니다(diff 링크 40개와 따로 셈)
- 커밋 목록 상한을 넘었거나 어느 브랜치에도 없는 커밋은 60초 뒤 찾지 못했다는 알림을 띄웁니다

## 원본을 따라갈 때 주의점

- 원본 저장소는 `ui/git/*.js`를 나눠 두고 `tools/orca-paket.mjs`로 `ui/orca-bundle.js` 하나로 묶어 배포합니다. 이 사본은 배포본만 있으므로 묶인 파일을 직접 고쳤습니다. 원본 새 버전을 따라갈 때는 새 배포본을 복사한 뒤 위 표의 `ui/orca-bundle.js` 부분(`/* ==== git/workbench.js ==== */` 아래 두 곳, `git/log-place.js`·`git/log.js`·`git/log-details.js`, 코드 글자 크기는 `git/look.js`·`git/diffview-bar.js`·`git/diffview.js`·`git/fileview.js`·`git/log-preview.js`)과 `ui/css/orca-bundle.css`의 `.gd-size`, `hosts/orca/`의 `panel.js`·`editor.js`·`tab.mjs`·`worker.mjs`·`look/look.css`를 다시 고치고, `scripts/`와 `tests/`를 옮겨 둡니다. 단독 diff 탭의 메뉴와 버튼은 `Git.ownTab`으로 찾습니다.
- 업데이트 확인은 `worker.mjs`에서 껐고, 사본 버전에 `-local`이 붙어 있어 켜더라도 `update.mjs` `stateOf`가 버전을 읽지 못해 알림과 Update Now를 띄우지 않습니다. 둘 다 되돌리면 Update Now가 원본 플러그인을 설치하려 합니다.
- 화면 설정(`localStorage`)은 플러그인 설치 키마다 따로 저장됩니다. 원본에서 사본으로 바꾸면 마지막 저장소, Log 보기 설정, 숨김 상태가 기본값으로 돌아갑니다.
- 원본과 사본이 같은 `.gitpanel` 편집기와 패널을 내놓으므로 둘 중 하나만 켜 둡니다. 설치기는 사본을 설치한 뒤 원본을 제거합니다.
