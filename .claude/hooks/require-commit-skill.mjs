// Claude Code PreToolUse(Bash·PowerShell) hook (Mac/Windows 공통)
// 이 저장소에 커밋하기 전에 commit 스킬을 이 세션에서 불렀는지와 커밋 제목 길이를 확인해 거부함.
// commit 스킬 description은 사용자의 커밋 요청에만 걸려, 작업 절차로 커밋하는 워커는 스킬 없이 `git commit -m`을 직접 냄
// (2026-12-19·20 Orca 워커가 커밋한 세션 13개 가운데 10개가 스킬 없이 커밋, 제목에 세부를 몰아 쓴 본문 없는 커밋 e3a86f08)
// 서브에이전트가 프롬프트로 받은 SKILL.md 경로를 Read로 읽은 것도 호출로 침

import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { skillLoaded, transcriptText } from "./require-test-skill.mjs";

/** 제목 최대 글자 수(카테고리 포함), commit 스킬 메시지 형식 절과 같은 값 */
export const MAX_TITLE_LENGTH = 50;

/**
 * heredoc 본문을 떼어 내고 자리에 `__HD<n>__` 표식을 남김
 *
 * 본문 안의 `&&`·따옴표가 명령 조각 나누기를 흐트러뜨리지 않게 먼저 떼어 냄
 */
export function extractHeredocs(command) {
  const bodies = [];
  const lines = command.split(/\r?\n/);
  const out = [];
  for (let i = 0; i < lines.length; i++) {
    const tags = [];
    const line = lines[i].replace(/<<(-?)\s*(['"]?)([A-Za-z_][A-Za-z0-9_]*)\2/g, (match, dash, quote, tag) => {
      tags.push({ tag, stripTabs: dash === "-" });
      return `<<__HD${bodies.length + tags.length - 1}__`;
    });
    out.push(line);
    for (const { tag, stripTabs } of tags) {
      const body = [];
      i++;
      while (i < lines.length && (stripTabs ? lines[i].replace(/^\t+/, "") : lines[i]) !== tag) {
        body.push(lines[i]);
        i++;
      }
      bodies.push(body.join("\n"));
    }
  }
  return { stripped: out.join("\n"), bodies };
}

/** 셸 명령을 연산자(`&&`·`||`·`;`·`|`·줄바꿈) 기준 조각으로 나누고 조각마다 따옴표를 푼 단어 목록으로 돌려줌 */
export function splitSegments(text) {
  const segments = [];
  let words = [];
  let word = null;
  let quote = null;
  const endWord = () => {
    if (word !== null) words.push(word);
    word = null;
  };
  const endSegment = () => {
    endWord();
    if (words.length > 0) segments.push(words);
    words = [];
  };
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quote) {
      if (c === quote) quote = null;
      else if (c === "\\" && quote === '"' && i + 1 < text.length) word += text[++i];
      else word += c;
      continue;
    }
    if (c === "#" && word === null) {
      // 단어 첫머리의 #부터 줄 끝까지는 주석(merge 스킬의 `# fold-into-release-tip` 같은 표시)
      while (i + 1 < text.length && text[i + 1] !== "\n") i++;
    } else if (c === "'" || c === '"') {
      quote = c;
      word = word ?? "";
    } else if (c === "\\" && i + 1 < text.length && text[i + 1] !== "\n") {
      word = (word ?? "") + text[++i];
    } else if (c === "\n" || c === ";") {
      endSegment();
    } else if (c === "&" || c === "|") {
      if (text[i + 1] === c) i++;
      endSegment();
    } else if (/\s/.test(c)) {
      endWord();
    } else {
      word = (word ?? "") + c;
    }
  }
  endSegment();
  return segments;
}

/** Git Bash 경로(`/c/...`)·`~`를 node가 여는 경로로 바꿈(require-followup-fold-into-release-tip.mjs도 사용) */
export function toLocalPath(value, baseDirectory) {
  let result = value;
  if (result === "~" || result.startsWith("~/")) result = path.join(os.homedir(), result.slice(1));
  const drive = /^\/([a-zA-Z])(\/.*)?$/.exec(result);
  if (process.platform === "win32" && drive) result = `${drive[1].toUpperCase()}:${drive[2] ?? "/"}`;
  return path.resolve(baseDirectory, result);
}

/** 단어 목록에서 git 하위 명령과 그 인자, `-C` 경로를 뽑음, git 명령이 아니면 null */
export function parseGit(words) {
  let index = 0;
  while (index < words.length && /^[A-Za-z_][A-Za-z0-9_]*=/.test(words[index])) index++;
  if (words[index] === "command" || words[index] === "&") index++;
  if (!/(?:^|[\\/])git(?:\.exe)?$/.test(words[index] ?? "")) return null;
  index++;
  let directory = null;
  while (index < words.length && words[index].startsWith("-")) {
    const option = words[index];
    if (option === "-C") directory = words[++index];
    else if (option === "-c" || option === "--git-dir" || option === "--work-tree") index++;
    index++;
  }
  return { subcommand: words[index], args: words.slice(index + 1), directory };
}

/**
 * `git commit` 인자에서 메시지 원문을 찾음, 알 수 없으면 null
 *
 * `-m`·`--message`(여러 개면 첫 번째), `-F`·`--file`(`-`면 같은 조각의 heredoc), `-m "$(cat <<'EOF' … EOF)"` 꼴을 읽음
 */
export function commitMessage(args, segmentWords, bodies, directory) {
  const heredoc = (value) => {
    const match = /__HD(\d+)__/.exec(value);
    return match ? bodies[Number(match[1])] ?? null : null;
  };
  const fromFile = (value) => {
    if (value === "-") {
      const marker = segmentWords.find((word) => /__HD\d+__/.test(word));
      return marker ? heredoc(marker) : null;
    }
    try {
      return fs.readFileSync(toLocalPath(value, directory), "utf8");
    } catch {
      return null;
    }
  };
  const fromMessage = (value) => (/__HD\d+__/.test(value) ? heredoc(value) : value);
  for (let i = 0; i < args.length; i++) {
    const arg = args[i];
    if (arg === "--") break;
    if (arg === "--message" || arg === "--file") {
      const value = args[i + 1];
      if (value === undefined) return null;
      return arg === "--message" ? fromMessage(value) : fromFile(value);
    }
    if (arg.startsWith("--message=")) return fromMessage(arg.slice("--message=".length));
    if (arg.startsWith("--file=")) return fromFile(arg.slice("--file=".length));
    if (/^-[A-Za-z]+/.test(arg) && !arg.startsWith("--")) {
      // 묶은 짧은 옵션(-am, -qF)은 m·F 뒤가 값, 끝이면 다음 단어가 값
      const flags = arg.slice(1);
      const position = flags.search(/[mF]/);
      if (position < 0) continue;
      const inline = flags.slice(position + 1);
      const value = inline !== "" ? inline : args[i + 1];
      if (value === undefined) return null;
      return flags[position] === "m" ? fromMessage(value) : fromFile(value);
    }
  }
  return null;
}

/** 명령 안의 `git commit`마다 대상 폴더와 메시지(모르면 null) */
export function findCommits(command, cwd) {
  const { stripped, bodies } = extractHeredocs(command);
  const commits = [];
  let directory = cwd;
  for (const words of splitSegments(stripped)) {
    if (words[0] === "cd" && words[1]) {
      directory = toLocalPath(words[1], directory);
      continue;
    }
    const git = parseGit(words);
    if (!git || git.subcommand !== "commit") continue;
    const target = git.directory ? toLocalPath(git.directory, directory) : directory;
    const message = commitMessage(git.args, words, bodies, target);
    // 머지 충돌 해소 뒤 git이 준비한 메시지로 머지 커밋을 만드는 `git commit --no-edit`은 대상 밖
    if (message === null && git.args.includes("--no-edit")) continue;
    commits.push({ directory: target, message });
  }
  return commits;
}

/** 저장소 공용 git 폴더(워크트리끼리 같음), git 저장소가 아니면 null */
export function commonGitDirectory(directory) {
  try {
    const output = execFileSync("git", ["-C", directory, "rev-parse", "--path-format=absolute", "--git-common-dir"], {
      encoding: "utf8",
      stdio: ["ignore", "pipe", "ignore"],
    });
    return path.resolve(output.trim()).toLowerCase();
  } catch {
    return null;
  }
}

/** 메시지 첫 줄(제목) */
export function titleOf(message) {
  return (message ?? "").split(/\r?\n/).find((line) => line.trim() !== "")?.trim() ?? "";
}

/** 거부 사유, 통과면 null */
export function rejectionReason(commits, text) {
  if (commits.length === 0) return null;
  const reasons = [];
  if (!skillLoaded(text, "commit")) {
    reasons.push("이 세션에서 commit 스킬을 부르지 않았음. Skill 도구로 commit 스킬을 불러 커밋 나누기·메시지 형식을 그 스킬대로 맞춘 뒤 다시 커밋.");
  }
  for (const { message } of commits) {
    const title = titleOf(message);
    const length = [...title].length;
    if (length > MAX_TITLE_LENGTH) {
      reasons.push(
        `커밋 제목이 ${length}자로 ${MAX_TITLE_LENGTH}자를 넘음: "${title}". ` +
          "제목에는 무엇이 바뀌었는지만 남기고, 바뀐 판정·이유·세부는 빈 줄 뒤 `- ` 불릿 본문으로 옮겨 다시 커밋.",
      );
    }
  }
  return reasons.length > 0 ? reasons.join(" ") : null;
}

// 직접 실행(훅 호출)일 때만 stdin 처리, import(검증 스크립트)일 때는 함수만 노출
if (process.argv[1]?.endsWith("require-commit-skill.mjs")) {
  let raw = "";
  process.stdin.setEncoding("utf8");
  process.stdin.on("data", (chunk) => {
    raw += chunk;
  });
  process.stdin.on("end", () => {
    try {
      const payload = JSON.parse(raw);
      const command = payload?.tool_input?.command ?? "";
      if (/\bcommit\b/.test(command)) {
        // 이 훅이 든 저장소에 내는 커밋만 대상(다른 저장소로 cd 한 커밋은 그 저장소 컨벤션을 따름)
        const repository = commonGitDirectory(path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..", ".."));
        const commits = findCommits(command, payload.cwd ?? process.cwd()).filter(
          (commit) => repository && commonGitDirectory(commit.directory) === repository,
        );
        const reason = rejectionReason(commits, transcriptText(payload));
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
