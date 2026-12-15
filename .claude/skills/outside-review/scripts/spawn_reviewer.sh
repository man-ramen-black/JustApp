#!/usr/bin/env bash
# 프로젝트 규칙이 실리지 않은 외부 리뷰어 하나 실행
#
# 격리는 두 겹
# - --safe-mode: CLAUDE.md·스킬·플러그인·훅·MCP 자동 로드 차단(실측 대조: safe-mode는
#   RULES=NONE/SKILLS=0, 일반 실행은 RULES=# 규칙). 리뷰어가 직접 찾아 읽는 것은 막지 못함
# - --disallowedTools의 읽기 거부(RULE_PATHS): 리뷰어가 Grep·Read로 규칙 문서를 찾아 읽는 경로 차단.
#   검토 대상 문서와 적용 사례는 이 경로 밖의 자료 묶음에 사본으로 넣음
# 플래그 하나만 빠져도 결과만 보고는 알 수 없어 호출부에서 claude를 직접 부르지 말고 항상 이 스크립트를 경유
#
# 사용법:
#   bash spawn_reviewer.sh --lens <skeptic|newhire|minimalist|premise> \
#                          --bundle <자료 묶음 디렉터리> \
#                          --out <산출 md 경로, 묶음 밖> \
#                          [--repo <검토 대상 저장소>] [--model <모델>]
#                          [--lens-file <렌즈 정의 md>] [--timeout-min <분, 기본 40>]
#
# --repo 생략 시 호출한 셸의 작업 디렉터리에서 저장소 탐색
# 산출 옆에 <out>.err(표준 오류)와 <out>.json(실행 결과 원본) 보관
set -euo pipefail

USAGE="usage: spawn_reviewer.sh --lens <name> --bundle <dir> --out <file> [--repo <dir>] [--model <model>] [--lens-file <md>] [--timeout-min <n>]"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LENS_FILE="$SCRIPT_DIR/../references/reviewer-lenses.md"
LENS=""
BUNDLE=""
OUT=""
MODEL=""
REPO=""
TIMEOUT_MIN=40

while [[ $# -gt 0 ]]; do
    case "$1" in
        --lens) LENS="$2"; shift 2 ;;
        --bundle) BUNDLE="$2"; shift 2 ;;
        --out) OUT="$2"; shift 2 ;;
        --model) MODEL="$2"; shift 2 ;;
        --repo) REPO="$2"; shift 2 ;;
        --lens-file) LENS_FILE="$2"; shift 2 ;;
        --timeout-min) TIMEOUT_MIN="$2"; shift 2 ;;
        *) echo "unknown argument: $1" >&2; echo "$USAGE" >&2; exit 2 ;;
    esac
done

if [[ -z "$LENS" || -z "$BUNDLE" || -z "$OUT" ]]; then
    echo "$USAGE" >&2
    exit 2
fi

if [[ ! -d "$BUNDLE" ]]; then
    echo "bundle directory not found: $BUNDLE" >&2
    exit 2
fi

# 렌즈 정의 추출: <!-- lens:<이름> --> 마커부터 다음 마커 직전까지
extract_lens() {
    awk -v name="$1" '
        $0 ~ "^<!-- lens:" name " -->$" { capture = 1; next }
        capture && /^<!-- lens:/ { exit }
        capture { print }
    ' "$LENS_FILE"
}

COMMON="$(extract_lens common)"
LENS_BODY="$(extract_lens "$LENS")"

# 공통 블록에 "규칙 문서를 읽지 마라·한국어로 써라·고치지 마라"가 있어, 빠진 채 띄우면 산출은 나와도 다른 리뷰가 됨
if [[ -z "${COMMON// /}" ]]; then
    echo "lens:common block not found in $LENS_FILE" >&2
    exit 2
fi
if [[ -z "${LENS_BODY// /}" ]]; then
    echo "lens not found in $LENS_FILE: $LENS" >&2
    exit 2
fi

BUNDLE_ABS="$(cd "$BUNDLE" && pwd)"

# --out은 아래 cd 전에 절대 경로로 변환(상대 경로면 mkdir과 리다이렉트의 기준이 갈림)
mkdir -p "$(dirname "$OUT")"
OUT="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")"

# 묶음은 --add-dir로 모든 렌즈에 열려, 산출이 묶음 안에 있으면 늦게 끝나는 렌즈가 먼저 끝난 렌즈의 산출을 읽음
case "$OUT" in
    "$BUNDLE_ABS"/*)
        echo "--out must be outside the bundle directory ($BUNDLE_ABS)" >&2
        exit 2 ;;
esac

# 검토 대상 저장소는 호출한 셸의 작업 디렉터리 기준. 워크트리에서 부르면 그 워크트리가 잡혀
# 리뷰어가 워크트리의 코드를 읽음. 다른 경로는 --repo로 지정
if [[ -z "$REPO" ]]; then
    REPO="$(git rev-parse --show-toplevel 2>/dev/null || true)"
fi
if [[ -z "$REPO" ]]; then
    echo "git 저장소 밖에서 호출됨. --repo <경로>로 검토 대상 저장소 지정 필요" >&2
    exit 2
fi
REPO_ROOT="$(cd "$REPO" && pwd)"

# 리뷰어가 읽지 못하게 할 규칙 위치. ./는 리뷰어의 작업 디렉터리(REPO_ROOT) 기준
# 판정 기준이 되는 문서(규칙·ADR)와, 리드가 규칙 근거로 분류를 마친 이전 판정문이 대상
RULE_PATHS=(
    "Read(./CLAUDE.md)" "Read(./**/CLAUDE.md)" "Read(./AGENTS*.md)" "Read(./**/AGENTS*.md)"
    "Read(./.claude/**)" "Read(./docs/adr/**)" "Read(./docs/code-review/**)"
    "Read(~/.claude/**)"
)

PROMPT="$COMMON
$LENS_BODY

## The material

The bundle directory is \`$BUNDLE_ABS\`. Read \`$BUNDLE_ABS/intent.md\` first — it states
the intent and the target paths. If \`$BUNDLE_ABS/target.diff\` exists, that diff is the
change under review. The working tree is at \`$REPO_ROOT\` and you can read any file in it
except the blocked locations."

# bypassPermissions: -p 실행에는 권한을 물을 사람이 없어, 이 모드가 아니면 묶음(--add-dir)과 작업 트리
# 읽기가 확인 대기로 멈춤. 이 모드에서는 --tools에 든 도구가 확인 없이 돌아 Bash·Edit·Write를 넣으면
# 쓰기 경로가 열림. 읽기 거부(RULE_PATHS)는 이 모드에서도 적용(2026-12-15 실측)
CLAUDE_ARGS=(
    -p
    --safe-mode
    --tools "Read,Grep,Glob"
    --disallowedTools "${RULE_PATHS[@]}"
    --permission-mode bypassPermissions
    --output-format json
    --add-dir "$BUNDLE_ABS"
)
if [[ -n "$MODEL" ]]; then
    CLAUDE_ARGS+=(--model "$MODEL")
fi

echo "[outside-review] lens=$LENS cwd=$REPO_ROOT out=$OUT" >&2

# 프롬프트는 표준 입력으로 전달. --add-dir·--disallowedTools가 가변 인자라(`<directories...>`) 뒤에
# 붙인 프롬프트 인자를 삼켜 "Input must be provided" 오류로 빈 산출이 나옴(실측)
# 결과는 JSON으로 받아 is_error 확인. 텍스트 모드는 오류 문구도 표준 출력에 찍혀 산출이 비지 않고,
# 종료 코드를 보지 않으면 한 줄짜리 오류가 리뷰로 통과함
cd "$REPO_ROOT"
printf '%s' "$PROMPT" | claude "${CLAUDE_ARGS[@]}" > "$OUT.json" 2> "$OUT.err" &
CLAUDE_PID=$!
# macOS에는 timeout 명령이 없어 감시 프로세스로 종료. 끝나지 않는 렌즈는 완료 알림이 오지 않아 리드가 렌즈를 빼고 종합하게 됨
(
    for ((elapsed = 0; elapsed < TIMEOUT_MIN * 60; elapsed += 5)); do
        kill -0 "$CLAUDE_PID" 2>/dev/null || exit 0
        sleep 5
    done
    kill "$CLAUDE_PID" 2>/dev/null && echo "[outside-review] timeout ${TIMEOUT_MIN}min" >> "$OUT.err"
) &
WATCH_PID=$!
STATUS=0
wait "$CLAUDE_PID" || STATUS=$?
wait "$WATCH_PID" 2>/dev/null || true

# 결과 판정과 본문 추출은 node(jq가 없는 PC에서도 동작)
extract_result() {
    node -e '
        const fs = require("fs");
        let data;
        try { data = JSON.parse(fs.readFileSync(process.argv[1], "utf8")); } catch { process.exit(1); }
        const text = typeof data.result === "string" ? data.result : "";
        if (data.is_error !== false || data.subtype !== "success" || text.length === 0) process.exit(1);
        process.stdout.write(text + "\n");
    ' "$OUT.json"
}

if [[ "$STATUS" -ne 0 ]] || ! extract_result > "$OUT"; then
    : > "$OUT"
    echo "[outside-review] FAILED lens=$LENS exit=$STATUS — $OUT.err·$OUT.json을 판정문 실패 사유로 기록 필요" >&2
    exit 1
fi

echo "[outside-review] done lens=$LENS out=$OUT ($(wc -l < "$OUT") lines)" >&2
