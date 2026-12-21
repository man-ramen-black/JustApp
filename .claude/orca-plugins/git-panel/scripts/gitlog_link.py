#!/usr/bin/env python3
"""Hay Git 사본의 Log에서 커밋을 선택해 여는 Git 로그 링크(.gitpanel 링크 파일)를 만든다.

링크 파일 내용은 `{"view":"log","commit":<전체 해시>,"repo":<메인 체크아웃>}`이다. Orca에서 이 파일을 열면
`hosts/orca/panel.js`가 터미널이 속한 작업 공간과 상관없이 그 저장소를 가운데 탭에 열고, 커밋 목록을 읽은 뒤
Git 도구 창의 Log 탭에서 그 커밋을 선택한다. 커밋마다 링크 파일을 쓰고 절대 경로를 한 줄에 하나씩 출력한다.
`.claude/orca-plugins/install.mjs`가 플러그인과 함께 `~/.orca/local-plugins/git-panel/scripts/`에 설치한다.

사용 예
    python3 ~/.orca/local-plugins/git-panel/scripts/gitlog_link.py <커밋|브랜치…>
    gitlog_link.py a77d9d2d                 # 커밋 하나
    gitlog_link.py a77d9d2d 3f1c0b2e HEAD   # 여러 커밋, 입력 순서대로 출력
    gitlog_link.py chore/x                  # 브랜치는 그 tip 커밋

- 커밋은 지금 디렉터리의 저장소에서 찾는다. 링크는 메인 체크아웃의 `.git-panel/links/log-<해시 8자>.gitpanel`에 두고
  Log도 메인 체크아웃으로 연다. 메인 체크아웃의 Log는 모든 로컬 브랜치를 걸으므로 머지하지 않은 워크트리 브랜치의 커밋도 보인다
- 파일 이름에 공백이 없어 `Git Log: <경로>`처럼 라벨 뒤에 두어도 터미널이 경로를 링크로 알아본다
- 같은 커밋은 같은 파일을 다시 쓰고, Git 로그 링크는 최근 60개만 남긴다(diff 링크 40개와 따로 셈)
"""
import argparse
import json
import os
import sys

# 설치 폴더에 __pycache__가 생기면 설치기가 내용이 바뀐 것으로 보므로 바이트코드를 쓰지 않음
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gitdiff_link import LINK_DIR, LOG_LINK, exclude_links, git, main_root, prune, utf8_stdio  # noqa: E402

KEEP_LOG = 60


def main():
    utf8_stdio()
    parser = argparse.ArgumentParser(description="Hay Git Log 커밋 링크 생성")
    parser.add_argument("revs", nargs="+", help="커밋(해시·브랜치·HEAD 등)")
    parser.add_argument("--root", help="링크를 두고 Log로 열 작업 공간(기본: 메인 체크아웃)")
    args = parser.parse_args()

    here = git(os.getcwd(), "rev-parse", "--show-toplevel").strip()
    root = args.root or main_root(here)
    directory = os.path.join(root, LINK_DIR)
    os.makedirs(directory, exist_ok=True)

    written = []
    for rev in args.revs:
        try:
            commit = git(here, "rev-parse", "--verify", "--end-of-options", f"{rev}^{{commit}}").strip()
        except Exception:
            sys.exit(f"커밋을 찾지 못함: {rev}")
        path = os.path.join(directory, f"log-{commit[:8]}.gitpanel")
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(json.dumps({"view": "log", "commit": commit, "repo": root}, separators=(",", ":")) + "\n")
        # 이미 있던 파일도 최근 것으로 남도록 수정 시각 갱신
        os.utime(path)
        written.append(path)

    prune(directory, written, LOG_LINK.match, KEEP_LOG)
    exclude_links(root)
    print("\n".join(written))


if __name__ == "__main__":
    main()
