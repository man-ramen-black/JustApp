// Claude Code PreToolUse(Bash) hook (Mac/Windows 공통)
// 테스트 코드를 고친 뒤 그 테스트를 돌리기 전에, 테스트 작성 스킬(유닛 unit-test, 계측 compose·ui-test)을 이 세션에서 불렀는지 확인해 거부함.
// 스킬 description의 "반드시 사용"만으로는 지켜지지 않아(2026-12-12 TV 리모컨 화면 작업에서 compose만 부르고 ViewModel·바로가기 유닛 테스트 추가) 실행 전에 막음.
// 서브에이전트가 프롬프트로 받은 SKILL.md 경로를 Read로 읽은 것도 호출로 침

import { execFileSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { gradleArgumentLists, isConnectedTestTask, isUnitTestTask } from "./require-test-filter.mjs";

/** 바뀐 테스트 소스 종류별로 불렀어야 하는 스킬 */
const requiredSkills = [
  { sourceSet: /(?:^|\/)src\/test\//, isTask: isUnitTestTask, skills: ["unit-test"] },
  { sourceSet: /(?:^|\/)src\/androidTest\//, isTask: isConnectedTestTask, skills: ["compose", "ui-test"] },
];

/** 커밋하지 않은 변경 파일 경로(새 파일 포함), git이 아니면 빈 목록 */
function changedPaths(cwd) {
  try {
    return execFileSync("git", ["status", "--porcelain", "-uall"], { cwd, encoding: "utf8" })
      .split("\n")
      .filter(Boolean)
      .map((line) => line.slice(3).split(" -> ").pop().replace(/^"|"$/g, ""));
  } catch {
    return [];
  }
}

/**
 * 세션(서브에이전트면 그 기록도) 기록 원문
 *
 * 서브에이전트 기록은 메인 기록과 같은 이름의 폴더 아래 subagents/agent-<agent_id>.jsonl(require-commit-skill.mjs도 사용)
 */
export function transcriptText(payload) {
  const files = [];
  if (payload.transcript_path) {
    files.push(payload.transcript_path);
    if (payload.agent_id) {
      files.push(path.join(payload.transcript_path.replace(/\.jsonl$/, ""), "subagents", `agent-${payload.agent_id}.jsonl`));
    }
  }
  return files
    .map((file) => {
      try {
        return fs.readFileSync(file, "utf8");
      } catch {
        return "";
      }
    })
    .join("\n");
}

/** Skill 도구 호출(워크트리 사본 `<경로>:<스킬>` 포함), `/스킬` 명령, SKILL.md 읽기 중 하나라도 기록에 있는지 */
export function skillLoaded(text, skill) {
  const name = skill.replace(/[-]/g, "\\-");
  return [
    new RegExp(`"name":"Skill","input":\\{"skill":"(?:[^"]*:)?${name}"`),
    new RegExp(`<command-name>/${name}</command-name>`),
    new RegExp(`skills(?:\\\\|/)+${name}(?:\\\\|/)+SKILL\\.md`),
  ].some((pattern) => pattern.test(text));
}

/** 거부 사유, 통과면 null */
export function missingSkillReason(command, changed, text) {
  const tasks = gradleArgumentLists(command).flat();
  const missing = requiredSkills.filter(
    (rule) =>
      tasks.some(rule.isTask) &&
      changed.some((file) => rule.sourceSet.test(file)) &&
      !rule.skills.some((skill) => skillLoaded(text, skill)),
  );
  if (missing.length === 0) {
    return null;
  }
  const names = missing.map((rule) => rule.skills.join(" 또는 ")).join(", ");
  return (
    `테스트 코드를 고쳤는데 이 세션에서 ${names} 스킬을 부르지 않았음. ` +
    "Skill 도구로 그 스킬을 불러 고친 테스트가 스킬 규칙에 맞는지 대조해 고친 뒤 다시 실행."
  );
}

// 직접 실행(훅 호출)일 때만 stdin 처리, import(검증 스크립트)일 때는 함수만 노출
if (process.argv[1]?.endsWith("require-test-skill.mjs")) {
  let raw = "";
  process.stdin.setEncoding("utf8");
  process.stdin.on("data", (chunk) => {
    raw += chunk;
  });
  process.stdin.on("end", () => {
    try {
      const payload = JSON.parse(raw);
      const command = payload?.tool_input?.command ?? "";
      if (gradleArgumentLists(command).length > 0) {
        const reason = missingSkillReason(command, changedPaths(payload.cwd), transcriptText(payload));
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
