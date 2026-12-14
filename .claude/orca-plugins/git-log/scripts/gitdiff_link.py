#!/usr/bin/env python3
"""Orca git-log 플러그인이 여는 diff 링크(.gitdiff 앵커 파일)를 만든다.

플러그인의 diff 탭은 작업 공간의 `.orca-git-log/<파일 이름> @<해시 8자>.gitdiff`를 연다.
파일 내용은 `{"root", "hash", "files", "index"}` JSON 한 줄이고, Orca에서 그 경로를 열면 해당 커밋(또는 범위)의
`files[index]` diff가 열린다. 이 스크립트는 플러그인(`src/worker/difftab.ts`)과 같은 이름·내용으로 앵커를 쓰고
절대 경로를 한 줄에 하나씩 출력한다. 그 형식에 맞춰야 해서 플러그인 사본 폴더에 함께 두며,
`.claude/orca-plugins/install.mjs`가 플러그인과 함께 `~/.orca/local-plugins/git-log/scripts/`에 설치한다.

사용 예
    python3 ~/.orca/local-plugins/git-log/scripts/gitdiff_link.py <커밋|base..tip> [파일 이름…]
    gitdiff_link.py d584428fe                          # 그 커밋이 바꾼 파일 전부
    gitdiff_link.py d584428fe SignInViewModelTest.kt   # 이름(또는 경로 끝)이 맞는 파일만
    gitdiff_link.py 6dce436a2..d584428fe BaseTest.kt   # 여러 커밋 범위(base..tip)

- 앵커는 메인 체크아웃(`git worktree list` 첫 줄)의 `.orca-git-log/`에 둔다. 워크트리의 커밋도 객체를 공유해 그대로 열린다.
  다른 작업 공간에 두려면 --root를 준다
- 플러그인처럼 가장 최근 40개만 남기고, `.orca-git-log/`를 `info/exclude`에 넣어 미추적 파일로 뜨지 않게 한다
- 머지 커밋은 첫 부모와 비교한다
"""
import argparse
import json
import os
import re
import subprocess
import sys

DIFF_DIR = ".orca-git-log"
KEEP = 40


def git(root, *args):
    return subprocess.run(["git", "-C", root, *args], capture_output=True, text=True, check=True).stdout


def safe(text):
    text = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", text)
    return re.sub(r"[. ]+$", "", text) or "file"


def anchor_name(files, index, hash_):
    path = files[index]["path"]
    name = path.rsplit("/", 1)[-1]
    parts = path.split("/")
    twin = len(parts) > 1 and any(i != index and f["path"].rsplit("/", 1)[-1] == name for i, f in enumerate(files))
    return f"{safe(name)}{f' ({safe(parts[-2])})' if twin else ''} @{hash_[:8]}.gitdiff"


def changed_files(root, base, tip):
    out = git(root, "diff", "--name-status", "-M", base, tip)
    files = []
    for line in out.splitlines():
        cols = line.split("\t")
        status = cols[0][0]
        entry = {"status": status, "path": cols[-1]}
        if status == "R":
            entry["oldPath"] = cols[1]
        files.append(entry)
    return files


def main():
    parser = argparse.ArgumentParser(description="Orca git-log diff 링크 생성")
    parser.add_argument("rev", help="커밋 또는 base..tip 범위")
    parser.add_argument("paths", nargs="*", help="링크를 만들 파일 이름이나 경로 끝(비우면 전부)")
    parser.add_argument("--root", help="앵커를 둘 작업 공간(기본: 메인 체크아웃)")
    args = parser.parse_args()

    here = git(os.getcwd(), "rev-parse", "--show-toplevel").strip()
    root = args.root or git(here, "worktree", "list", "--porcelain").splitlines()[0].removeprefix("worktree ")

    if ".." in args.rev:
        base_rev, tip_rev = args.rev.split("..", 1)
        base = git(here, "rev-parse", "--verify", f"{base_rev}^{{commit}}").strip()
        tip = git(here, "rev-parse", "--verify", f"{tip_rev}^{{commit}}").strip()
        files = [dict(f, base=base, tip=tip) for f in changed_files(root, base, tip)]
        hash_ = tip
    else:
        hash_ = git(here, "rev-parse", "--verify", f"{args.rev}^{{commit}}").strip()
        parents = git(root, "rev-list", "--parents", "-n", "1", hash_).split()[1:]
        files = changed_files(root, parents[0] if parents else git(root, "hash-object", "-t", "tree", "/dev/null").strip(), hash_)
    if not files:
        sys.exit("바뀐 파일이 없다")

    wanted = [i for i, f in enumerate(files)
              if not args.paths or any(f["path"] == p or f["path"].endswith("/" + p.lstrip("/")) for p in args.paths)]
    if not wanted:
        sys.exit("맞는 파일이 없다: " + ", ".join(f["path"] for f in files))

    directory = os.path.join(root, DIFF_DIR)
    os.makedirs(directory, exist_ok=True)
    written = []
    for index in wanted:
        path = os.path.join(directory, anchor_name(files, index, hash_))
        with open(path, "w") as handle:
            handle.write(json.dumps({"root": root, "hash": hash_, "files": files, "index": index},
                                    ensure_ascii=False, separators=(",", ":")) + "\n")
        written.append(path)

    anchors = sorted((os.path.join(directory, n) for n in os.listdir(directory) if n.endswith(".gitdiff")),
                     key=os.path.getmtime, reverse=True)
    for old in anchors[KEEP:]:
        if old not in written:
            os.remove(old)

    exclude = os.path.join(git(root, "rev-parse", "--path-format=absolute", "--git-common-dir").strip(), "info", "exclude")
    lines = open(exclude).read().splitlines() if os.path.exists(exclude) else []
    if not any(line.strip().rstrip("/") == DIFF_DIR for line in lines):
        os.makedirs(os.path.dirname(exclude), exist_ok=True)
        with open(exclude, "a") as handle:
            handle.write(f"\n{DIFF_DIR}/\n")

    print("\n".join(written))


if __name__ == "__main__":
    main()
