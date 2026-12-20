// Claude Code PreToolUse(Bash·PowerShell) hook (Mac/Windows 공통)
// release에 머지하려는 브랜치가 같은 세션이 방금 release에 올린 커밋의 파일만 다시 고친 후속이면 거부하고,
// merge 스킬 "release 최근 커밋에 합치기"로 앞 커밋과 한 커밋으로 올리게 함.
// 요청마다 바로 머지하는 흐름에서 같은 항목의 후속이 커밋 두 개로 남았고(2026-12-19 11f1d352·203fe3c2, 5분 간격),
// 두 번째 머지 때 세션이 merge 스킬을 다시 읽지 않아 스킬 문구만으로는 막지 못함

import { execFileSync } from "node:child_process";
import path from "node:path";
import { extractHeredocs, parseGit, splitSegments, toLocalPath } from "./require-commit-skill.mjs";
import { transcriptText } from "./require-test-skill.mjs";

/** 합칠 대상으로 보는 release 최근 커밋의 최대 나이(초), 지난 2주 같은 파일 후속 13개가 모두 이 안 */
export const MAX_TIP_AGE_SECONDS = 3 * 60 * 60;

/** 합치기 절차의 머지 명령과, 주제가 달라 따로 머지할 때 명령 끝에 붙이는 표시 */
export const FOLD_MARKER = "# fold-into-release-tip";
export const SEPARATE_MARKER = "# separate-commit";

function git(directory, args) {
  try {
    return execFileSync("git", ["-C", directory, ...args], { encoding: "utf8", stdio: ["ignore", "pipe", "ignore"] }).trim();
  } catch {
    return null;
  }
}

/** 명령 안의 `git merge <브랜치>`마다 대상 폴더와 브랜치 */
export function findMerges(command, cwd) {
  const { stripped } = extractHeredocs(command);
  const merges = [];
  let directory = cwd;
  for (const words of splitSegments(stripped)) {
    if (words[0] === "cd" && words[1]) {
      directory = toLocalPath(words[1], directory);
      continue;
    }
    const parsed = parseGit(words);
    if (!parsed || parsed.subcommand !== "merge") continue;
    const target = parsed.directory ? toLocalPath(parsed.directory, directory) : directory;
    // 값을 받는 옵션(-m·-s·-X 등)의 값은 브랜치가 아님
    const branches = [];
    for (let i = 0; i < parsed.args.length; i++) {
      const arg = parsed.args[i];
      if (["-m", "-s", "-X", "-F", "--strategy", "--strategy-option", "--file"].includes(arg)) i++;
      else if (!arg.startsWith("-") && !arg.startsWith("#")) branches.push(arg);
    }
    if (parsed.args.includes("--abort") || parsed.args.includes("--continue") || branches.length !== 1) continue;
    merges.push({ directory: target, branch: branches[0] });
  }
  return merges;
}

/**
 * 합쳐야 하는 후속 머지면 release 최근 커밋 정보, 아니면 null
 *
 * 조건: 대상 폴더가 release를 꺼내 둔 체크아웃, release 최근 커밋이 머지 커밋이 아니고 3시간 안에 만들어졌고
 * push되지 않았고 release·머지할 브랜치·backup/* 밖의 브랜치에 들어 있지 않음, 머지할 브랜치가 고친 파일이 모두
 * 그 커밋이 고친 파일 안에 있음, 그 커밋 해시가 이 세션 기록에 있음(이 세션이 만들거나 머지한 커밋)
 */
export function foldTarget({ directory, branch }, text, now = Date.now() / 1000, run = git) {
  if (run(directory, ["symbolic-ref", "--short", "HEAD"]) !== "release") return null;
  const tip = run(directory, ["rev-parse", "release"]);
  const branchTip = run(directory, ["rev-parse", "--verify", `${branch}^{commit}`]);
  if (!tip || !branchTip || tip === branchTip) return null;
  const parents = (run(directory, ["rev-list", "--parents", "-n", "1", tip]) ?? "").split(" ").length - 1;
  if (parents !== 1) return null;
  const time = Number(run(directory, ["log", "-1", "--format=%ct", tip]));
  if (!(now - time <= MAX_TIP_AGE_SECONDS)) return null;
  if (run(directory, ["merge-base", "--is-ancestor", tip, "origin/release"]) !== null) return null;
  const holders = (run(directory, ["branch", "-a", "--contains", tip, "--format=%(refname:short)"]) ?? "")
    .split("\n")
    .map((line) => line.trim())
    .filter((name) => name && name !== "release" && name !== branch && !name.startsWith("backup/"));
  if (holders.length > 0) return null;
  const tipFiles = new Set((run(directory, ["show", "--name-only", "--format=", tip]) ?? "").split("\n").filter(Boolean));
  const branchFiles = (run(directory, ["diff", "--name-only", `release...${branch}`]) ?? "").split("\n").filter(Boolean);
  if (branchFiles.length === 0 || !branchFiles.every((file) => tipFiles.has(file))) return null;
  if (!text.includes(tip.slice(0, 7))) return null;
  return { tip: tip.slice(0, 8), subject: run(directory, ["log", "-1", "--format=%s", tip]) ?? "" };
}

/** 거부 사유, 통과면 null */
export function rejectionReason(command, cwd, text, now, run) {
  if (command.includes(FOLD_MARKER) || command.includes(SEPARATE_MARKER)) return null;
  for (const merge of findMerges(command, cwd)) {
    const target = foldTarget(merge, text, now, run);
    if (target) {
      return (
        `머지하려는 브랜치(${merge.branch})는 이 세션이 release에 올린 최근 커밋 ${target.tip} "${target.subject}"의 파일만 다시 고친 후속임. ` +
        "merge 스킬의 \"release 최근 커밋에 합치기\" 절차로 두 변경을 커밋 하나로 올림. " +
        `같은 파일이어도 주제가 다른 변경이면 머지 명령 끝에 \`${SEPARATE_MARKER}\`을 붙여 다시 실행.`
      );
    }
  }
  return null;
}

// 직접 실행(훅 호출)일 때만 stdin 처리, import(검증 스크립트)일 때는 함수만 노출
if (process.argv[1]?.endsWith("require-followup-fold-into-release-tip.mjs")) {
  let raw = "";
  process.stdin.setEncoding("utf8");
  process.stdin.on("data", (chunk) => {
    raw += chunk;
  });
  process.stdin.on("end", () => {
    try {
      const payload = JSON.parse(raw);
      const command = payload?.tool_input?.command ?? "";
      if (/\bmerge\b/.test(command)) {
        const reason = rejectionReason(command, payload.cwd ?? process.cwd(), transcriptText(payload));
        if (reason) {
          process.stdout.write(
            JSON.stringify({
              hookSpecificOutput: {
                hookEventName: "PreToolUse",
                permissionDecision: "deny",
                permissionDecisionReason: reason,
              },
            }),
          );
        }
      }
    } catch {
      // 훅 실패가 도구 실행을 막지 않도록 통과
    }
    process.exit(0);
  });
}
