#!/usr/bin/env python3
"""플러그인 편집기 탭을 잠깐 열어 Orca 창 전체를 찍고 그 탭을 닫는 도구

`orca plugin open --editor`로 연 탭은 CLI에 닫는 명령이 없어 그대로 남음. 그래서 화면 읽기 도구(`orca computer`)로 탭 막대에서
그 탭을 찾아 가운데 버튼으로 눌러 닫음. 사용자가 열어 둔 탭을 닫지 않도록 파일을 고유한 이름으로 복사해 그 사본만 열고 닫음.
화면이 잠겨 있으면 닫을 수 없으므로 열지 않고 끝냄

사용: shot-editor-tab.py <플러그인 키> <편집기 파일> --out <사진.png> [--wait 3]
"""

import argparse
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path


def orca(*args):
    return subprocess.run(["orca", *args], capture_output=True, text=True, timeout=30)


def tab_index(name):
    """탭 막대에서 이름이 name인 탭의 요소 번호, 없으면 None. 화면을 읽지 못하면 RuntimeError"""
    state = orca("computer", "get-app-state", "--app", "Orca", "--no-screenshot", "--query", name)
    if state.returncode:
        raise RuntimeError((state.stderr or state.stdout).strip().split("\n")[0])
    found = re.search(rf"^\s*(\d+) sortable .*{re.escape(name)}", state.stdout, re.M)
    return found.group(1) if found else None


def close_tab(name):
    """이름이 name인 탭을 닫고, 닫혔는지 반환. 탭 막대가 다시 그려지는 동안 번호가 바뀔 수 있어 세 번까지 시도"""
    for _ in range(3):
        index = tab_index(name)
        if index is None:
            return True
        orca("computer", "click", "--app", "Orca", "--element-index", index, "--mouse-button", "middle", "--no-screenshot")
        time.sleep(1)
    return tab_index(name) is None


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("plugin")
    parser.add_argument("file", type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--wait", type=float, default=3, help="화면이 그려지기를 기다리는 초")
    args = parser.parse_args()

    source = args.file.resolve(strict=True)
    copy = source.with_name(f"{source.stem}-check-{os.getpid()}{source.suffix}")
    try:
        tab_index(copy.name)
    except RuntimeError as error:
        sys.exit(f"탭을 닫을 수 없는 상태라 열지 않음: {error}")

    shutil.copyfile(source, copy)
    try:
        opened = orca("plugin", "open", args.plugin, "--editor", str(copy))
        if opened.returncode:
            sys.exit((opened.stderr or opened.stdout).strip())
        time.sleep(args.wait)
        shown = tab_index(copy.name) is not None
        shot = orca("plugin", "shot", args.plugin, "--window", "--out", str(args.out.resolve()))
        print((shot.stdout or shot.stderr).strip())
        closed = shown and close_tab(copy.name)
    finally:
        copy.unlink(missing_ok=True)
    if not closed:
        sys.exit(f"탭이 닫혔는지 확인하지 못함: {copy.name}")
    print("탭 닫음")
    sys.exit(shot.returncode)


if __name__ == "__main__":
    main()
