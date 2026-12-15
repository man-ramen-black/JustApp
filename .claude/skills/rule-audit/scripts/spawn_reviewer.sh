#!/usr/bin/env bash
# 규칙을 모르는 외부 리뷰어 하나 실행. 격리 확인(--probe)이 통과한 묶음에서만 동작
#
# 격리 수단은 `claude -p --safe-mode` 하나. 이 플래그는 CLAUDE.md·auto-memory·스킬·플러그인·훅·MCP를
# 끈 채로 실행(2.1.x에서 탐침으로 확인: CLAUDE.md·기억 인용 NONE, 스킬 0). 서브에이전트는 부른 세션의 규칙을
# 물려받아 "규칙을 지켰는가"만 보게 되므로 대신 쓰지 않음. CLI 버전에 따라 플래그 동작이 바뀔 수 있고
# 결과만 보고는 알 수 없어, 묶음마다 --probe로 실제로 규칙이 실리지 않는지 먼저 확인
#
# 도구는 읽기 전용(Read,Grep,Glob)만 제공. Bash를 주면 bypassPermissions와 합쳐 쓰기 경로가 열림
# --no-session-persistence: 리뷰어 세션이 저장되면 다음 회차의 사용자 발화 기록(collect.py)에 섞임
#
# 사용법:
#   spawn_reviewer.sh --probe --bundle <묶음>                     # 격리 확인, 통과하면 <묶음>/.isolation-ok
#   spawn_reviewer.sh --lens <skeptic|newhire|minimalist|premise|sentence> \
#                     --bundle <묶음> --out <산출 md> [--repo <저장소>] [--model <모델>]
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LENS_FILE="$SCRIPT_DIR/../references/lenses.md"
LENS="" BUNDLE="" OUT="" MODEL="" REPO="" PROBE=0

while [[ $# -gt 0 ]]; do
    case "$1" in
        --probe) PROBE=1; shift ;;
        --lens) LENS="$2"; shift 2 ;;
        --bundle) BUNDLE="$2"; shift 2 ;;
        --out) OUT="$2"; shift 2 ;;
        --model) MODEL="$2"; shift 2 ;;
        --repo) REPO="$2"; shift 2 ;;
        *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
done

[[ -d "$BUNDLE" ]] || { echo "bundle directory not found: $BUNDLE" >&2; exit 2; }
BUNDLE_ABS="$(cd "$BUNDLE" && pwd)"
if [[ -n "$OUT" ]]; then
    # 묶음은 --add-dir로 모든 렌즈에 열려, 산출이 묶음 안에 있으면 늦게 끝나는 렌즈가 먼저 끝난 렌즈의 산출을 읽음
    # 아래에서 저장소로 cd하므로 그 전에 절대 경로로 변환
    mkdir -p "$(dirname "$OUT")"
    OUT="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")"
    case "$OUT" in
        "$BUNDLE_ABS"/*)
            echo "--out must be outside the bundle directory ($BUNDLE_ABS)" >&2
            exit 2 ;;
    esac
fi
command -v claude >/dev/null || { echo "[rule-audit] claude CLI가 없다. 리뷰를 띄우지 않는다." >&2; exit 3; }
claude --help 2>&1 | grep -q -- '--safe-mode' \
    || { echo "[rule-audit] 이 CLI에는 --safe-mode가 없다. 격리할 수 없어 리뷰를 띄우지 않는다." >&2; exit 3; }

if [[ -z "$REPO" ]]; then
    REPO="$(git rev-parse --show-toplevel 2>/dev/null || true)"
fi
[[ -n "$REPO" ]] || { echo "git 저장소 밖에서 호출됐다. --repo <경로>를 넘긴다." >&2; exit 2; }
REPO_ROOT="$(cd "$REPO" && pwd)"
cd "$REPO_ROOT"

ISOLATION=(-p --safe-mode --no-session-persistence --permission-mode bypassPermissions)
[[ -n "$MODEL" ]] && ISOLATION+=(--model "$MODEL")

# settings.json 권한 규칙 경고가 stdout 앞머리에 섞여 나와 제거(남기면 첫 줄이 지적으로 오독됨)
run_claude() {
    claude "$@" 2>/dev/null | grep -v '^Permission allow rule' || true
}

if [[ "$PROBE" -eq 1 ]]; then
    rm -f "$BUNDLE_ABS/.isolation-ok"
    # 도구를 끈 채로 질문. 도구가 있으면 리뷰어가 파일을 읽어 인용해 주입 여부를 가릴 수 없음
    ANSWER="$(printf '%s' 'Do not use tools. Quote verbatim the first three lines of every block of project instructions, user instructions (CLAUDE.md, AGENTS.md), auto-memory (MEMORY.md) or skill list that is present in your context. If there is none, output exactly NONE.' \
        | run_claude "${ISOLATION[@]}" --tools "")"
    if [[ -z "$ANSWER" ]]; then
        echo "[rule-audit] 탐침 응답이 비었다(인증·네트워크 확인). 리뷰를 띄우지 않는다." >&2; exit 1
    fi
    # 카나리(collect.py가 늘 실리는 지시 파일에서 뽑은 줄)가 응답에 보이면 격리 실패
    LEAK="$(ANSWER="$ANSWER" python3 - "$BUNDLE_ABS/canaries.txt" <<'PY'
import os, re, sys
norm = lambda s: re.sub(r"\s+", " ", re.sub(r"[*\x60_]", "", s)).strip()  # \x60: 백틱(명령 치환 안이라 그대로 못 씀)
answer = norm(os.environ["ANSWER"])
try:
    canaries = [norm(l) for l in open(sys.argv[1], encoding="utf-8") if norm(l)]
except FileNotFoundError:
    canaries = []
print("\n".join(c for c in canaries if c[:40] in answer))
PY
)"
    if [[ -n "$LEAK" ]]; then
        echo "[rule-audit] 격리 실패: 리뷰어 맥락에 규칙이 실렸다. 리뷰를 띄우지 않는다." >&2
        echo "$LEAK" | head -3 >&2
        exit 1
    fi
    date +%s > "$BUNDLE_ABS/.isolation-ok"
    echo "[rule-audit] 격리 확인 통과: $(echo "$ANSWER" | head -1 | cut -c1-80)" >&2
    exit 0
fi

[[ -n "$LENS" && -n "$OUT" ]] || { echo "usage: --lens <name> --bundle <dir> --out <file>" >&2; exit 2; }
[[ -f "$BUNDLE_ABS/.isolation-ok" ]] || { echo "[rule-audit] 먼저 --probe로 격리를 확인한다." >&2; exit 2; }

extract_lens() {
    awk -v name="$1" '
        $0 ~ "^<!-- lens:" name " -->$" { capture = 1; next }
        capture && /^<!-- lens:/ { exit }
        capture && /^---$/ { next }
        capture { print }
    ' "$LENS_FILE"
}
COMMON="$(extract_lens common)"
LENS_BODY="$(extract_lens "$LENS")"
[[ -n "${LENS_BODY// /}" ]] || { echo "lens not found: $LENS" >&2; exit 2; }

PROMPT="$COMMON
$LENS_BODY

## The material

The bundle directory is \`$BUNDLE_ABS\`. Read \`$BUNDLE_ABS/intent.md\` first. The repository
under review is \`$REPO_ROOT\`; you can read any file in it. Copies of rule files that live
outside the repository (user-level files, memory) are under \`$BUNDLE_ABS/snapshot/\`."

mkdir -p "$(dirname "$OUT")"
echo "[rule-audit] lens=$LENS cwd=$REPO_ROOT" >&2
# 프롬프트는 표준 입력으로 전달. --add-dir가 가변 인자라 뒤에 붙인 프롬프트 인자를 삼킴
printf '%s' "$PROMPT" | run_claude "${ISOLATION[@]}" --tools "Read,Grep,Glob" --add-dir "$BUNDLE_ABS" > "$OUT"

if [[ ! -s "$OUT" ]]; then
    echo "[rule-audit] FAILED lens=$LENS: 산출이 비었다. 회차 문서에 실패로 적는다." >&2
    exit 1
fi
echo "[rule-audit] done lens=$LENS out=$OUT ($(wc -l < "$OUT") lines)" >&2
