# Hay Git (Orca Hay Git 수정 사본)

Orca 커뮤니티 플러그인 Hay Git 0.1.14를 고친 사본입니다. 화면 문구는 번역하지 않고 원본 영어 그대로 둡니다.
폴더에서 설치하면 설치 키가 `local.git-panel`이 되며 원본 `omerfarukgzr.git-panel`을 대체합니다.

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
| 이름을 `Hay Git (local)`로, 버전을 `0.1.14-local.1`로 바꿔 원본과 구분 | `orca-plugin.json` |

원본에도 다시 여는 수단은 있습니다(오른쪽 세로 막대 맨 아래의 아이콘, ⌘9). 다만 글자 없는 아이콘이 오른쪽 아래 구석에 있어, Git 도구 창 오른쪽 위의 `—`(Hide)로 숨긴 뒤 다시 열 곳을 찾기 어렵습니다.
숨김 상태는 `localStorage`의 `git-panel:wb.git`에 남아 탭을 다시 열어도 유지됩니다.

## 원본을 따라갈 때 주의점

- 원본 저장소는 `ui/git/*.js`를 나눠 두고 `tools/orca-paket.mjs`로 `ui/orca-bundle.js` 하나로 묶어 배포합니다. 이 사본은 배포본만 있으므로 묶인 파일을 직접 고쳤습니다. 원본 새 버전을 따라갈 때는 새 배포본을 복사한 뒤 위 표의 두 곳을 다시 고칩니다(`/* ==== git/workbench.js ==== */` 아래).
- 사본 버전에 `-local`이 붙어 있으면 플러그인의 업데이트 확인(`hosts/orca/update.mjs` `stateOf`)이 버전을 읽지 못해 업데이트 알림과 Update Now를 띄우지 않습니다. 버전을 `0.1.15`처럼 숫자만으로 바꾸면 원본 업데이트 알림이 다시 뜨고, Update Now가 원본 플러그인을 설치하려 합니다.
- 화면 설정(`localStorage`)은 플러그인 설치 키마다 따로 저장됩니다. 원본에서 사본으로 바꾸면 마지막 저장소, Log 보기 설정, 숨김 상태가 기본값으로 돌아갑니다.
- 원본과 사본이 같은 `.gitpanel` 편집기와 패널을 내놓으므로 둘 중 하나만 켜 둡니다. 설치기는 사본을 설치한 뒤 원본을 제거합니다.
