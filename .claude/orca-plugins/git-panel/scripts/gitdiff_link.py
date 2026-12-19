#!/usr/bin/env python3
"""Hay Git 사본이 여는 diff 링크(.gitpanel 링크 파일)를 만든다.

Orca에서 `.gitpanel` 파일을 열면 Hay Git 편집기가 그 내용을 읽는다. 내용이 `{"view":"diff","opener":{…}}`이면
`hosts/orca/panel.js`·`editor.js`가 그 opener(`ui/orca-bundle.js` openers.js의 `diff`·`texts`)로 해당 파일의 diff만 연다.
이 스크립트는 커밋(또는 범위)의 파일마다 링크 파일을 쓰고 절대 경로를 한 줄에 하나씩 출력한다.
`.claude/orca-plugins/install.mjs`가 플러그인과 함께 `~/.orca/local-plugins/git-panel/scripts/`에 설치한다.

사용 예
    python3 ~/.orca/local-plugins/git-panel/scripts/gitdiff_link.py <커밋|base..tip> [파일 이름…]
    gitdiff_link.py d584428fe                          # 그 커밋이 바꾼 파일 전부
    gitdiff_link.py d584428fe SignInViewModelTest.kt   # 이름(또는 경로 끝)이 맞는 파일만
    gitdiff_link.py 6dce436a2..d584428fe BaseTest.kt   # 여러 커밋 범위(base..tip)

- 링크는 메인 체크아웃(`git worktree list` 첫 줄)의 `.git-panel/links/`에 둔다. 워크트리의 커밋도 객체를 공유해 그대로 열린다.
  다른 작업 공간에 두려면 --root를 준다
- 최근 40개만 남기고, `/.git-panel/`을 `info/exclude`에 넣어 미추적 파일로 뜨지 않게 한다(Hay Git이 워크트리 노트에 쓰는 줄과 같음)
- 한 커밋은 그 커밋의 diff 탭(머지 커밋은 첫 부모와 비교), 범위는 두 리비전의 파일을 비교하는 탭으로 열린다
"""
import argparse
import json
import os
import re
import subprocess
import sys

LINK_DIR = os.path.join(".git-panel", "links")
EXCLUDE_LINE = "/.git-panel/"
KEEP = 40


# gitlog_link.py가 만드는 Git 로그 링크 이름, diff 링크 정리 개수에서 뺌
LOG_LINK = re.compile(r"^log-[0-9a-f]{8,}\.gitpanel$")


def prune(directory, written, kind, keep=KEEP):
    """kind(파일 이름)가 참인 링크 파일 가운데 최근 keep개와 이번에 쓴 것만 남김"""
    links = sorted((os.path.join(directory, n) for n in os.listdir(directory) if n.endswith(".gitpanel") and kind(n)),
                   key=os.path.getmtime, reverse=True)
    for old in links[keep:]:
        if old not in written:
            os.remove(old)


def exclude_links(root):
    """링크 폴더가 미추적 파일로 뜨지 않게 저장소 info/exclude에 추가"""
    exclude = os.path.join(git(root, "rev-parse", "--path-format=absolute", "--git-common-dir").strip(), "info", "exclude")
    lines = open(exclude, encoding="utf-8", errors="replace").read().splitlines() if os.path.exists(exclude) else []
    if not any(line.strip() in (EXCLUDE_LINE, EXCLUDE_LINE.strip("/"), EXCLUDE_LINE.lstrip("/")) for line in lines):
        os.makedirs(os.path.dirname(exclude), exist_ok=True)
        with open(exclude, "a", encoding="utf-8") as handle:
            handle.write(f"\n{EXCLUDE_LINE}\n")


def utf8_stdio():
    """파이프로 받는 출력도 UTF-8로 씀(Windows 파이프 기본 cp949에서 한글 경로·오류 문구가 깨지거나 인코딩 오류가 남)"""
    for stream in (sys.stdout, sys.stderr):
        stream.reconfigure(encoding="utf-8")


def main_root(here):
    """메인 체크아웃(`git worktree list` 첫 줄)"""
    return git(here, "worktree", "list", "--porcelain").splitlines()[0].removeprefix("worktree ")


def git(root, *args):
    # 파일 경로를 8진수 이스케이프 없이 UTF-8 그대로 받음(core.quotepath 끔)
    return subprocess.run(["git", "-C", root, "-c", "core.quotepath=off", *args],
                          capture_output=True, text=True, encoding="utf-8", check=True).stdout


def safe(text):
    text = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", text)
    return re.sub(r"[. ]+$", "", text) or "file"


def link_name(files, index, label):
    path = files[index]["path"]
    name = path.rsplit("/", 1)[-1]
    dirs = path.split("/")[:-1]
    twins = [f["path"].split("/")[:-1] for i, f in enumerate(files) if i != index and f["path"].rsplit("/", 1)[-1] == name]
    # 같은 이름 파일이 있으면 서로 갈리는 만큼 위 폴더를 이름 뒤에 붙임
    depth = 0
    while twins and depth < len(dirs) and any(t[len(t) - depth - 1:] == dirs[len(dirs) - depth - 1:] for t in twins):
        depth += 1
    where = "/".join(dirs[len(dirs) - depth - 1:]) if twins and dirs else ""
    return f"{safe(name)}{f' ({safe(where)})' if where else ''} @{label}.gitpanel"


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


def commit_opener(files, index, hash_, parent):
    args = {"kind": "commit", "commit": hash_, "path": files[index]["path"], "files": [f["path"] for f in files]}
    if parent:
        args["parent"] = parent
    return {"name": "diff", "args": args}


def range_side(rev, path, title):
    return {"title": title, "at": {"path": path, "rev": rev}, "locked": True, "nullIfMissing": True}


def range_item(entry, base, tip):
    left = None if entry["status"] == "A" else range_side(base, entry.get("oldPath", entry["path"]), base[:8])
    right = None if entry["status"] == "D" else range_side(tip, entry["path"], tip[:8])
    title = f"{entry['path'].rsplit('/', 1)[-1]} ({base[:8]}..{tip[:8]})"
    return {"path": entry["path"], "title": title, "left": left, "right": right}


def range_opener(files, index, base, tip):
    items = [range_item(f, base, tip) for f in files]
    item = items[index]
    return {"name": "texts", "args": dict(item, id="diff:range", items=items)}


def main():
    utf8_stdio()
    parser = argparse.ArgumentParser(description="Hay Git diff 링크 생성")
    parser.add_argument("rev", help="커밋 또는 base..tip 범위")
    parser.add_argument("paths", nargs="*", help="링크를 만들 파일 이름이나 경로 끝(비우면 전부)")
    parser.add_argument("--root", help="링크를 둘 작업 공간(기본: 메인 체크아웃)")
    args = parser.parse_args()

    here = git(os.getcwd(), "rev-parse", "--show-toplevel").strip()
    root = args.root or main_root(here)

    if ".." in args.rev:
        base_rev, tip_rev = args.rev.split("..", 1)
        base = git(here, "rev-parse", "--verify", f"{base_rev}^{{commit}}").strip()
        tip = git(here, "rev-parse", "--verify", f"{tip_rev}^{{commit}}").strip()
        files = changed_files(root, base, tip)
        label = f"{base[:8]}..{tip[:8]}"
        opener = lambda index: range_opener(files, index, base, tip)
    else:
        hash_ = git(here, "rev-parse", "--verify", f"{args.rev}^{{commit}}").strip()
        parents = git(root, "rev-list", "--parents", "-n", "1", hash_).split()[1:]
        files = changed_files(root, parents[0] if parents else git(root, "hash-object", "-t", "tree", "/dev/null").strip(), hash_)
        # 머지 커밋만 첫 부모를 지정, 보통 커밋은 Hay Git이 하나뿐인 부모를 고름
        parent = parents[0] if len(parents) > 1 else None
        label = hash_[:8]
        opener = lambda index: commit_opener(files, index, hash_, parent)
    if not files:
        sys.exit("바뀐 파일이 없다")

    wanted = [i for i, f in enumerate(files)
              if not args.paths or any(f["path"] == p or f["path"].endswith("/" + p.lstrip("/")) for p in args.paths)]
    if not wanted:
        sys.exit("맞는 파일이 없다: " + ", ".join(f["path"] for f in files))

    directory = os.path.join(root, LINK_DIR)
    os.makedirs(directory, exist_ok=True)
    written = []
    for index in wanted:
        path = os.path.join(directory, link_name(files, index, label))
        with open(path, "w", encoding="utf-8") as handle:
            handle.write(json.dumps({"view": "diff", "opener": opener(index)}, ensure_ascii=False, separators=(",", ":")) + "\n")
        written.append(path)

    prune(directory, written, lambda name: not LOG_LINK.match(name))
    exclude_links(root)
    print("\n".join(written))


if __name__ == "__main__":
    main()
