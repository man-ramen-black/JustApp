# Git Log (Orca Git Log 수정 사본)

Orca 커뮤니티 플러그인 Git Log 0.3.1을 고친 사본입니다. 화면 문구는 번역하지 않고 원본 영어 그대로 둡니다.
폴더에서 설치하면 설치 키가 `local.git-log`가 되며 원본 `emamalet.git-log`를 대체합니다.
diff 링크 파일을 만드는 `scripts/gitdiff_link.py`도 이 폴더에 함께 둡니다.

## 원본

- 이름: Git Log (`emamalet.git-log`)
- 원본 버전: 0.3.1
- 사본 버전: `0.3.1-local.4`
- 원본 커밋: `ca9c02c2aadd597a77f2598aa9613d0ae33765d1`
- 원본 저장소: [emamalet/orca-git-log-panel](https://github.com/emamalet/orca-git-log-panel)
- 미러 태그: `emamalet/orca-git-log-panel/0.3.1`
- 라이선스: MIT (`LICENSE`, 원본 그대로)
- 원본 저장소용 CI(`.github`)와 기여 안내(`AGENTS.md`·`CLAUDE.md`·`CONTRIBUTING.md`)는 복사하지 않았습니다. 원본 README는 이 문서로 바꿨습니다.

## 기능 요약

- Android Studio Log 탭과 비슷한 커밋 기록 화면: 왼쪽 브랜치 트리, 가운데 커밋 그래프와 작성자·날짜·해시 열, 오른쪽 커밋 상세와 바뀐 파일
- 필터 막대: 텍스트·해시, Branch, User, Date, Paths
- 바뀐 파일을 두 번 누르면 diff 탭(`.gitdiff`)이 열림
- 여러 커밋을 골라 오른쪽 클릭 메뉴로 squash·fixup·drop·reword, 대화형 rebase, cherry-pick, revert, reset
- 사이드바 패널과 편집기 탭(`.gitlog`) 두 가지로 열 수 있음

## 사본에서 바꾼 것

| 바꾼 것 | 파일 |
|---|---|
| 커밋 상세의 바뀐 파일 목록을 기본 260px 높이로 고정하고, 아래 분할선을 끌어 높이를 바꾸게 함(정한 높이는 화면 설정에 저장). 파일 목록과 커밋 메시지는 따로 스크롤되고 파일 수 제목 줄은 위에 고정됨 | `src/ui/details.ts`, `src/ui/app.ts`, `src/ui/styles.css` |
| 그래프 행의 브랜치·태그 라벨이 줄어들지 않고 커밋 제목이 먼저 줄어들게 함. 라벨이 제목 칸보다 길면 그 행에서만 옆 칸 위로 이어 그리고 덮인 칸은 숨김 | `src/ui/app.ts`(`spillRefs`), `src/ui/styles.css` |
| 편집기 탭 막대 + 메뉴와 명령 팔레트에 Git Log 항목 추가(`newFiles`). 빈 `.gitlog` 탭은 그 순간의 작업 공간 저장소를 보여 줌 | `orca-plugin.json` |
| 이름을 `Git Log (local)`로 바꿔 원본과 구분 | `orca-plugin.json` |
| diff 링크 파일을 만드는 스크립트 추가 | `scripts/gitdiff_link.py` |

## diff 링크 스크립트

`scripts/gitdiff_link.py`는 이 플러그인 diff 탭이 여는 앵커 파일(`.orca-git-log/<파일 이름> @<해시 8자>.gitdiff`)을 커밋이나 범위에 대해 만들고 그 절대 경로를 출력합니다.
Orca에서 그 경로를 누르면 diff 탭이 바로 열립니다. 설치기가 플러그인과 함께 복사하므로 설치한 PC에서는 아래처럼 부릅니다.

```
python3 ~/.orca/local-plugins/git-log/scripts/gitdiff_link.py <커밋|base..tip> [파일 이름…]
```

앵커의 이름·내용은 `src/worker/difftab.ts`의 `diffAnchorName`·`writeDiffAnchor`와 같아야 합니다. 원본이 그 형식을 바꾸면 스크립트도 함께 고칩니다.

## 원본을 따라갈 때 주의점

- 원본 파일은 CRLF와 LF가 섞여 있습니다(`styles.css`는 한 파일 안에서도 섞임). 폴더의 `.gitattributes`(`* -text`)가 줄바꿈을 그대로 두므로, 고칠 때 편집기가 줄바꿈을 한쪽으로 바꾸지 않게 합니다. 바뀌면 diff가 파일 전체로 커집니다.
- 화면 배치 설정(`localStorage`)은 플러그인 설치 키마다 따로 저장됩니다. 원본에서 사본으로 바꾸면 브랜치 트리 표시와 상세 폭 같은 배치가 기본값으로 돌아갑니다.
- 원본과 사본이 같은 `.gitlog`·`.gitdiff` 편집기를 내놓으므로 둘 중 하나만 켜 둡니다. 설치기는 사본을 설치한 뒤 원본을 제거합니다.
