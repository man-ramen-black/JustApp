#!/usr/bin/env python3
"""규칙 체계 점검용 자료 묶음 생성. 범위를 스크립트가 정해 회차마다 같은 파일 집합을 보게 함

  python3 collect.py --repo <저장소> --out <묶음> --since <기준 커밋|YYYY-MM-DD> [--extra <경로> ...]
      [--mode full|changed|sentence] [--target <경로> ...]

  full      규칙 체계 전체
  changed   기준 시점 뒤 바뀐 부분만(records/target.diff, records/changed-outside.md)
  sentence  --target 문서의 문장마다 "지우면 무엇이 다시 생기나" 질문(반영 검증)

묶음에 생기는 것
  principles.md        잣대(기본은 이 스킬의 references/principles.md)
  inventory.md         규칙 파일 목록·분량, 세션마다 늘 실리는 글의 분량
  intent.md            의도 초안(리드가 `<리드가 …>` 자리만 채움)
  canaries.txt         격리 탐침이 대조할 줄(늘 실리는 지시 파일의 앞 줄)
  snapshot/            저장소 밖 파일의 사본(user/, memory/, extra/, target/). 리뷰어는 저장소와 묶음만 읽음
  records/             기준 시점 뒤 분량 변화·규칙 커밋·사용자 발화(--since가 있을 때)

저장소 쪽 규칙 파일은 파일 시스템을 걸어서 탐색. git ls-files로 찾으면 커밋하지 않는 로컬 스킬
(중첩 저장소 포함)이 빠지는데, 그것도 세션에 실려 동작을 바꿈
"""
import argparse
import datetime
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

SKILL_DIR = Path(__file__).resolve().parent.parent
HOME_CLAUDE = Path.home() / ".claude"
SKIP_DIRS = {"worktrees", "__pycache__", ".git", "node_modules", ".venv", "plugins", "projects"}
SKIP_FILES = {"settings.local.json", ".DS_Store"}
USER_DIRS = ["commands", "agents", "hooks", "skills", "references", "rules", "output-styles"]
ALWAYS_LOADED = ["CLAUDE.md", "CLAUDE.local.md", ".claude/CLAUDE.md", "AGENTS.md"]
BUNDLE_MARK = ".rule-audit-bundle"
# 세션 기록에서 user 역할로 남지만 사람이 친 말이 아닌 것: 대화 압축 요약, 옆 에이전트가 보낸 메모
NOT_HUMAN = re.compile(r"\s*(<(command-|local-command|task-notification|system-reminder)"
                       r"|This session is being continued|Here is a note offered by a side agent)")
# 발화에 붙여 넣은 키·비밀번호. 묶음은 리뷰어 프로세스에 그대로 넘어가 값을 가림
SECRET = re.compile(r"(?i)((?:api[ _-]?key|password|passwd|pw|token|secret|host|user(?:name)?)\s*[:=]\s*)\S+")
LONG_TOKEN = re.compile(r"\b(?=[A-Za-z0-9_\-]*\d)(?=[A-Za-z0-9_\-]*[A-Za-z])[A-Za-z0-9_\-]{24,}\b")


def sh(args, cwd, check=True):
    return subprocess.run(args, cwd=cwd, capture_output=True, text=True, check=check).stdout


def is_text(path):
    try:
        with open(path, "rb") as f:
            chunk = f.read(4096)
    except OSError:
        return False
    if b"\0" in chunk:
        return False
    try:
        chunk.decode("utf-8")
    except UnicodeDecodeError as e:
        # 4096바이트 경계가 한글 같은 다바이트 문자를 자르면 끝에서만 실패. 그 경우는 텍스트로 판정
        return e.start >= len(chunk) - 3
    return True


def category(rel):
    name = os.path.basename(rel)
    if "testdata" in rel.split(os.sep) or name.startswith("test_") or re.search(r"_test\.\w+$", name):
        return "test"
    if name.endswith(".md"):
        return "doc"
    if re.search(r"\.(py|sh|js|mjs|ts|rb)$", name):
        return "code"
    return "data"


def walk(root, skip_self=False, external=None):
    """심볼릭 링크 디렉터리·숨김 디렉터리·`skills/synced`(claude.ai 동기화)는 따라가지 않음

    링크로 깔린 스킬과 동기화된 스킬은 외부 도구가 제공한 것이라 이 사용자의 규칙이 아님. 다만 description은
    세션마다 실리므로 `external`에 모아 인벤토리에 이름과 description 길이만 기록
    """
    for dirpath, dirnames, filenames in os.walk(root):
        keep = []
        for d in sorted(dirnames):
            full = Path(dirpath) / d
            if d in SKIP_DIRS or d.startswith("."):
                continue
            if full.is_symlink() or (d == "synced" and full.parent.name == "skills"):
                if external is not None:
                    external.extend(sorted(full.rglob("SKILL.md")) if not full.is_symlink() else
                                    [full / "SKILL.md"] if (full / "SKILL.md").is_file() else [])
                continue
            keep.append(d)
        dirnames[:] = keep
        for fn in sorted(filenames):
            p = Path(dirpath) / fn
            if fn in SKIP_FILES or ".bak" in fn or fn.endswith(".pyc"):
                continue
            if skip_self and SKILL_DIR in p.parents:
                continue
            if is_text(p):
                yield p


def measure(path):
    text = path.read_text(encoding="utf-8", errors="replace")
    return len(text), text.count("\n") + (0 if text.endswith("\n") or not text else 1)


def memory_dir(repo, override):
    if override:
        return Path(override).expanduser()
    return HOME_CLAUDE / "projects" / re.sub(r"[^A-Za-z0-9]", "-", str(repo)) / "memory"


def description_chars(path):
    """SKILL.md·커맨드·에이전트 앞머리의 description 길이. 세션마다 목록으로 실리는 몫

    앞머리가 없는 커맨드는 Claude Code가 첫 줄을 description으로 써서 그 길이를 셈
    """
    text = path.read_text(encoding="utf-8", errors="replace")
    m = re.match(r"---\n(.*?)\n---", text, re.S)
    if not m:
        first = next((l for l in text.splitlines() if l.strip()), "")
        return len(first.strip()) if path.name != "SKILL.md" else 0
    d = re.search(r"^description:\s*(.*(?:\n[ \t]+.*)*)", m.group(1), re.M)
    return len(d.group(1).strip()) if d else 0


def canary_lines(path, n=3):
    out = []
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        s = re.sub(r"[*`_]", "", line)
        s = re.sub(r"^\s*(#+|[-+>]|\d+\.)\s*", "", s).strip()
        if len(s) >= 15:
            out.append(s)
        if len(out) == n:
            break
    return out


def resolve_base(repo, since):
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", since):
        rev = sh(["git", "rev-list", "-1", f"--before={since} 00:00", "HEAD"], repo).strip()
        return rev, since
    rev = sh(["git", "rev-parse", "--verify", since + "^{commit}"], repo).strip()
    date = sh(["git", "show", "-s", "--format=%cs", rev], repo).strip()
    return rev, date


def tree_lines(repo, rev, paths):
    names = [n for n in sh(["git", "ls-tree", "-r", "--name-only", rev, "--", *paths], repo).splitlines()
             if not any(part in SKIP_DIRS for part in n.split("/"))]
    totals = {}
    for n in names:
        blob = subprocess.run(["git", "show", f"{rev}:{n}"], cwd=repo, capture_output=True).stdout
        if b"\0" in blob[:4096]:
            continue
        c = category(n)
        f, l = totals.get(c, (0, 0))
        totals[c] = (f + 1, l + blob.count(b"\n"))
    return totals


def user_prompts(repo, since_date, out):
    """세션 기록(jsonl)에서 사람이 입력한 발화만 추출

    걸러 내는 것: 도구 결과(user 역할이지만 list 안 tool_result), isMeta(스킬 본문·명령 출력 주입),
    isSidechain(서브에이전트), entrypoint == "sdk-cli"(claude -p로 돈 프로그램 실행. 리뷰어·훅 분류기 포함)
    """
    slug = re.sub(r"[^A-Za-z0-9]", "-", str(repo))
    rows = []
    for d in sorted((HOME_CLAUDE / "projects").glob(slug + "*")):
        for f in d.glob("*.jsonl"):
            for line in open(f, encoding="utf-8", errors="replace"):
                try:
                    e = json.loads(line)
                except ValueError:
                    continue
                if e.get("type") != "user" or e.get("isMeta") or e.get("isSidechain"):
                    continue
                if e.get("entrypoint") == "sdk-cli" or (e.get("timestamp") or "") < since_date:
                    continue
                c = e.get("message", {}).get("content")
                if isinstance(c, list):
                    c = " ".join(x.get("text", "") for x in c if isinstance(x, dict) and x.get("type") == "text")
                if not isinstance(c, str) or not c.strip() or NOT_HUMAN.match(c):
                    continue
                text = re.sub(r"\s+", " ", c).strip()[:200]
                text = LONG_TOKEN.sub("<가림>", SECRET.sub(r"\1<가림>", text))
                rows.append((e["timestamp"][:16], f.stem[:8], text))
    rows.sort()
    with open(out, "w", encoding="utf-8") as w:
        w.write(f"# 사용자 발화 ({since_date} 이후, {len(rows)}건)\n\n"
                "시각(UTC) · 세션 · 발화 앞 200자. 길면 Grep으로 찾거나 offset으로 나눠 읽는다\n\n")
        prev = None
        for r in rows:
            if r[2] != prev:
                w.write(f"- {r[0]} · {r[1]} · {r[2]}\n")
            prev = r[2]
    return len(rows)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo", default=".")
    ap.add_argument("--out", required=True)
    ap.add_argument("--since", help="재발 기준 시점(커밋 또는 YYYY-MM-DD). 없으면 records/를 만들지 않는다")
    ap.add_argument("--yardstick", default=str(SKILL_DIR / "references" / "principles.md"))
    ap.add_argument("--memory-dir")
    ap.add_argument("--extra", action="append", default=[], help="함께 볼 경로(장부·회고 기록 등). 반복 지정")
    ap.add_argument("--mode", choices=["full", "changed", "sentence"], default="full")
    ap.add_argument("--target", action="append", default=[], help="sentence 모드의 검증 대상 문서. 반복 지정")
    a = ap.parse_args()
    if a.mode == "changed" and not a.since:
        ap.error("--mode changed는 --since가 있어야 한다")
    if a.mode == "sentence" and not a.target:
        ap.error("--mode sentence는 --target이 있어야 한다")

    repo = Path(sh(["git", "rev-parse", "--show-toplevel"], a.repo).strip())
    out = Path(a.out).resolve()
    # 이 스크립트가 만든 묶음만 지운다. 점검 폴더(장부·회차 문서)를 --out으로 잘못 넘겨도 지우지 않음
    if out.exists() and any(out.iterdir()):
        if not (out / BUNDLE_MARK).is_file():
            sys.exit(f"{out}는 비어 있지 않고 이 스크립트가 만든 묶음도 아니다. 다른 경로를 --out으로 준다")
        shutil.rmtree(out)
    (out / "records").mkdir(parents=True, exist_ok=True)
    (out / BUNDLE_MARK).touch()
    shutil.copy(a.yardstick, out / "principles.md")

    files = []  # (group, 표시 경로, 실제 경로)
    for rel in ALWAYS_LOADED:
        p = repo / rel
        if p.is_file():
            files.append(("project", rel, p))
    # 하위 폴더의 CLAUDE.md·AGENTS.md는 그 폴더 파일을 읽을 때 실림. 서브모듈 안도 같음
    nested = set(sh(["git", "ls-files", "--recurse-submodules", "--", "*CLAUDE.md", "*AGENTS.md"], repo).split())
    nested |= set(sh(["git", "ls-files", "--others", "--exclude-standard", "--", "*CLAUDE.md", "*AGENTS.md"], repo).split())
    # 초기화하지 않은 서브모듈처럼 git이 모르는 바로 아래 폴더도 디스크에서 확인
    nested |= {f"{d.name}/{n}" for d in repo.iterdir() if d.is_dir() and not d.name.startswith(".")
               for n in ("CLAUDE.md", "AGENTS.md") if (d / n).is_file()}
    for rel in sorted(nested):
        if rel not in ALWAYS_LOADED and not rel.startswith(".claude/") and (repo / rel).is_file():
            files.append(("project", rel, repo / rel))
    if (repo / ".claude").is_dir():
        for p in walk(repo / ".claude"):
            files.append(("project", str(p.relative_to(repo)), p))

    snap = out / "snapshot"
    user_files = [HOME_CLAUDE / "CLAUDE.md"] if (HOME_CLAUDE / "CLAUDE.md").is_file() else []
    external = []
    for d in USER_DIRS:
        if (HOME_CLAUDE / d).is_dir():
            user_files += list(walk(HOME_CLAUDE / d, skip_self=True, external=external))
    for p in user_files:
        rel = p.relative_to(HOME_CLAUDE)
        dst = snap / "user" / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy(p, dst)
        files.append(("user", f"snapshot/user/{rel}", p))
    settings = HOME_CLAUDE / "settings.json"
    if settings.is_file():
        hooks = json.loads(settings.read_text(encoding="utf-8")).get("hooks", {})
        (snap / "user").mkdir(parents=True, exist_ok=True)
        (snap / "user" / "settings-hooks.json").write_text(json.dumps(hooks, ensure_ascii=False, indent=1))

    mem = memory_dir(repo, a.memory_dir)
    if mem.is_dir():
        for p in sorted(mem.glob("*.md")):
            dst = snap / "memory" / p.name
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy(p, dst)
            files.append(("memory", f"snapshot/memory/{p.name}", p))

    extras = []
    for e in a.extra:
        p = Path(e).expanduser().resolve()
        if repo in p.parents or p == repo:
            extras.append(str(p.relative_to(repo)))
            continue
        dst = snap / "extra" / p.name
        dst.parent.mkdir(parents=True, exist_ok=True)
        (shutil.copytree if p.is_dir() else shutil.copy)(p, dst)
        extras.append(f"snapshot/extra/{p.name}")

    targets = []
    for t in a.target:
        p = Path(t).expanduser().resolve()
        if repo in p.parents:
            targets.append(str(p.relative_to(repo)))
            continue
        dst = snap / "target" / p.name
        dst.parent.mkdir(parents=True, exist_ok=True)
        (shutil.copytree if p.is_dir() else shutil.copy)(p, dst)
        targets.append(f"snapshot/target/{p.name}")

    # 인벤토리
    rows, sums = [], {}
    for group, shown, real in files:
        chars, lines = measure(real)
        cat = category(shown)
        rows.append((group, cat, shown, chars, lines))
        s = sums.setdefault((group, cat), [0, 0, 0])
        s[0] += 1; s[1] += chars; s[2] += lines
    always = [(shown, real) for g, shown, real in files
              if (g == "project" and shown in ALWAYS_LOADED) or shown == "snapshot/user/CLAUDE.md"]
    mem_index = mem / "MEMORY.md"
    desc_total = sum(description_chars(real) for g, shown, real in files
                     if re.search(r"(SKILL\.md$|/commands/[^/]+\.md$|/agents/[^/]+\.md$)", shown))
    with open(out / "inventory.md", "w", encoding="utf-8") as w:
        w.write(f"# 규칙 체계 인벤토리\n\n- 저장소: `{repo}` (HEAD `{sh(['git', 'rev-parse', '--short', 'HEAD'], repo).strip()}`)\n")
        w.write(f"- 만든 때: {datetime.datetime.now().isoformat(timespec='minutes')}\n\n## 세션마다 늘 실리는 글\n\n")
        for shown, real in always:
            w.write(f"- `{shown}`: {measure(real)[0]:,}자\n")
        if mem_index.is_file():
            w.write(f"- 기억 색인 `MEMORY.md`: {measure(mem_index)[0]:,}자\n")
        w.write(f"- 스킬·커맨드·에이전트 description 합: {desc_total:,}자(아래 외부 제공 스킬 제외)\n")
        if external:
            ext = sum(description_chars(p) for p in external)
            w.write(f"- 내용을 싣지 않은 외부 제공 스킬 {len(external)}개(링크·동기화), description 합 {ext:,}자\n")
        w.write("\n## 묶음별 합계\n\n")
        w.write("| 위치 | 종류 | 파일 | 글자 | 줄 |\n|:---|:---|---:|---:|---:|\n")
        for (g, c), (n, ch, ln) in sorted(sums.items()):
            w.write(f"| {g} | {c} | {n} | {ch:,} | {ln:,} |\n")
        w.write("\n## 파일\n\n| 위치 | 종류 | 경로 | 글자 | 줄 |\n|:---|:---|:---|---:|---:|\n")
        for g, c, shown, ch, ln in rows:
            w.write(f"| {g} | {c} | `{shown}` | {ch:,} | {ln:,} |\n")

    with open(out / "canaries.txt", "w", encoding="utf-8") as w:
        for _, real in always + ([("", mem_index)] if mem_index.is_file() else []):
            w.writelines(l + "\n" for l in canary_lines(real))

    # 기록
    base_note = "없음(--since 미지정)"
    if a.since:
        base, date = resolve_base(repo, a.since)
        base_note = f"{date} (커밋 `{base[:9]}`)"
        paths = [shown for g, shown, _ in files if g == "project" and not shown.startswith(".claude/")] + [".claude"]
        with open(out / "records" / "growth.md", "w", encoding="utf-8") as w:
            w.write(f"# 기준 시점 뒤 저장소 규칙 파일 분량 변화\n\n기준 `{base[:9]}`({date}) → HEAD. git이 추적하는 파일만 센다(로컬 전용 파일은 빠진다).\n\n")
            for rev, label in ((base, "기준"), ("HEAD", "지금")):
                t = tree_lines(repo, rev, paths)
                w.write(f"- {label}: " + ", ".join(f"{c} {f}파일 {l:,}줄" for c, (f, l) in sorted(t.items())) + "\n")
            agg = {}
            for line in sh(["git", "diff", "--numstat", base, "HEAD", "--", *paths], repo).splitlines():
                add, dele, name = line.split("\t", 2)
                if add == "-" or any(part in SKIP_DIRS for part in name.split("/")):
                    continue
                key = "/".join(name.split("/")[:3])
                v = agg.setdefault(key, [0, 0])
                v[0] += int(add); v[1] += int(dele)
            w.write("\n| 순증 | 추가 | 삭제 | 경로(앞 3단) |\n|---:|---:|---:|:---|\n")
            for k, (ad, de) in sorted(agg.items(), key=lambda kv: kv[1][1] - kv[1][0]):
                w.write(f"| {ad - de:+,} | {ad:,} | {de:,} | `{k}` |\n")
        log = sh(["git", "log", "--date=short", "--format=@@%h %ad %s", "--numstat", f"{base}..HEAD", "--", *paths], repo)
        with open(out / "records" / "rule-commits.md", "w", encoding="utf-8") as w:
            w.write(f"# 기준 시점 뒤 규칙 파일을 건드린 커밋\n\n커밋 · 날짜 · 제목 · 추가/삭제 줄\n\n")
            for block in log.split("@@")[1:]:
                head, *stats = block.strip().splitlines()
                ad = sum(int(s.split("\t")[0]) for s in stats if s and s.split("\t")[0].isdigit())
                de = sum(int(s.split("\t")[1]) for s in stats if s and s.split("\t")[1:2] and s.split("\t")[1].isdigit())
                w.write(f"- {head} · +{ad}/-{de}\n")
        n = user_prompts(repo, date, out / "records" / "user-prompts.md")
        print(f"records: base {base[:9]} ({date}), user prompts {n}", file=sys.stderr)

        if a.mode == "changed":
            # 추적 파일은 diff로, git 밖 파일(사용자 레벨·기억·커밋하지 않는 로컬 스킬)은 수정 시각으로 선별
            # 긴 줄 데이터 문서가 diff를 키우므로 파일별 요약을 앞에 둔다(리뷰어는 요약을 보고 Grep·offset으로 탐색)
            stat = sh(["git", "diff", "--stat=200", base, "--", *paths], repo)
            diff = sh(["git", "diff", base, "--", *paths], repo)
            (out / "records" / "target.diff").write_text(stat + "\n" + diff, encoding="utf-8")
            tracked = set(sh(["git", "ls-files", "--", *paths], repo).splitlines())
            cutoff = datetime.datetime.fromisoformat(date).timestamp()
            outside = [shown for g, shown, real in files
                       if shown not in tracked and real.stat().st_mtime >= cutoff]
            with open(out / "records" / "changed-outside.md", "w", encoding="utf-8") as w:
                w.write(f"# git 밖 파일 중 {date} 뒤 고친 것\n\n이전 내용은 남아 있지 않다. 지금 내용만 본다\n\n")
                w.writelines(f"- `{s}`\n" for s in outside)
                if not outside:
                    w.write("- 없음\n")

    # 의도 초안
    scope = {
        "full": "- 저장소 규칙: `inventory.md`의 `project` 행(저장소 안 경로 그대로)\n"
                "- 저장소 밖 규칙 사본: `snapshot/user/`(사용자 레벨 지시·스킬·훅), "
                "`snapshot/memory/`(auto-memory, `MEMORY.md`가 색인이고 세션마다 실린다)\n"
                "- 분량: `inventory.md`",
        "changed": "- 이번 회차는 기준 시점 뒤 바뀐 부분만 본다\n"
                   "    - `records/target.diff`: 저장소 추적 파일의 기준 시점 대비 변경\n"
                   "    - `records/changed-outside.md`: git 밖 파일(사용자 레벨·기억·커밋하지 않는 파일) 중 기준 시점 뒤 고친 것\n"
                   "- 바뀐 부분을 이해하려고 다른 파일을 읽어도 되지만, 지적은 바뀐 부분과 그것이 기대는 문장에만 한다\n"
                   "- 분량: `inventory.md`",
        "sentence": "\n".join(f"- `{t}`" for t in targets),
    }[a.mode]
    name = "intent-sentence.md" if a.mode == "sentence" else "intent-template.md"
    tmpl = (SKILL_DIR / "references" / name).read_text(encoding="utf-8")
    tmpl = tmpl.replace("{BASE}", base_note).replace("{TARGETS}", scope).replace(
        "{EXTRA}", "\n".join(f"    - `{e}`" for e in extras) or "    - 없음")
    (out / "intent.md").write_text(tmpl, encoding="utf-8")

    print(f"bundle: {out}  files {len(files)}  (project {sum(1 for f in files if f[0]=='project')}, "
          f"user {sum(1 for f in files if f[0]=='user')}, memory {sum(1 for f in files if f[0]=='memory')})",
          file=sys.stderr)


if __name__ == "__main__":
    main()
