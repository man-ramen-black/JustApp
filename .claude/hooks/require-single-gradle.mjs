// Claude Code PreToolUse(Bash) hook (Mac/Windows 공통)
// 같은 디렉터리에서 Gradle 빌드가 도는 중에 gradlew를 또 실행하면 앞 데몬이 바빠 Gradle 데몬(JVM)이 하나 더 뜸.
// 한 워커가 같은 테스트를 백그라운드로 두 번 띄워 Gradle 데몬 2개와 Kotlin 데몬이 겹쳤고,
// 다른 작업과 합쳐 커밋(가상 메모리)이 고갈돼 PC가 멈춘 적이 있어(2026-12-13) 실행 전에 거부함.
// 실행 중인 Gradle 클라이언트는 명령줄의 `<프로젝트>/gradle/wrapper/gradle-wrapper.jar`로 찾음

import { execFileSync } from "node:child_process";
import path from "node:path";

// 앞 빌드가 돌고 있어도 실행해도 되는 옵션(데몬 상태 확인·중지, 버전 출력)
const harmlessOption = /^--(?:stop|status|version)$/;
// gradlew 실행 토큰(`./gradlew`, `gradlew.bat`, 경로 붙은 형태)
const gradlewToken = /(?:^|[/\\])gradlew(?:\.bat)?$/;
// Git Bash 드라이브 경로(`/c/Users`)
const gitBashDrive = /^\/([a-z])(?=\/|$)/;

/** 경로를 비교용 형태(슬래시 구분, 소문자, Git Bash 드라이브는 `c:`)로 변환 */
export function normalizePath(value) {
  const slashed = value.replace(/\\/g, "/").replace(/\/{2,}/g, "/").toLowerCase();
  return slashed.replace(gitBashDrive, "$1:").replace(/(.)\/$/, "$1");
}

/** 기준 디렉터리에서 본 대상 경로(절대 경로면 그대로) */
function resolveDirectory(base, target) {
  const normalized = normalizePath(target);
  const isAbsolute = normalized.startsWith("/") || /^[a-z]:(?:\/|$)/.test(normalized);
  return path.posix.normalize(isAbsolute ? normalized : `${base}/${normalized}`).replace(/(.)\/$/, "$1");
}

/**
 * 명령이 gradlew를 실행하는 디렉터리 목록
 *
 * 앞 조각의 `cd`와 gradlew 앞에 붙은 경로를 따라가고, 데몬 상태 확인·중지처럼 빌드를 시작하지 않는 실행은 뺌.
 */
export function gradleProjectDirectories(command, cwd) {
  let directory = normalizePath(cwd);
  const directories = new Set();
  for (const segment of command.split(/&&|\|\||;|\||\n/)) {
    const tokens = segment
      .replace(/#.*$/, "")
      .trim()
      .replace(/^\(\s*/, "")
      .split(/\s+/)
      .filter(Boolean)
      .map((token) => token.replace(/^['"]|['"]$/g, ""));
    // 디렉터리 이동
    if (tokens[0] === "cd" && tokens[1]) {
      directory = resolveDirectory(directory, tokens[1]);
      continue;
    }
    // gradlew 실행 조각
    const gradleIndex = tokens.findIndex((token) => gradlewToken.test(token));
    if (gradleIndex < 0 || tokens.slice(gradleIndex + 1).some((token) => harmlessOption.test(token))) {
      continue;
    }
    const gradlew = tokens[gradleIndex].replace(/\\/g, "/");
    const slash = gradlew.lastIndexOf("/");
    directories.add(slash < 0 ? directory : resolveDirectory(directory, gradlew.slice(0, slash) || "/"));
  }
  return [...directories];
}

/** 실행 중인 Gradle 클라이언트의 `PID\t명령줄` 목록(조회 실패 시 null) */
export function runningGradleClients() {
  try {
    const output =
      process.platform === "win32"
        ? execFileSync(
            "powershell.exe",
            [
              "-NoProfile",
              "-NonInteractive",
              "-Command",
              "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | ForEach-Object { \"$($_.ProcessId)`t$($_.CommandLine)\" }",
            ],
            { encoding: "utf8", timeout: 15000, windowsHide: true, stdio: ["ignore", "pipe", "ignore"] }
          )
        : execFileSync("ps", ["-axww", "-o", "pid=,command="], { encoding: "utf8", timeout: 15000, stdio: ["ignore", "pipe", "ignore"] });
    return output
      .split(/\r?\n/)
      .map((line) => line.trim().replace(/^(\d+)\s+/, "$1\t"))
      .filter((line) => line.includes("gradle-wrapper.jar"));
  } catch {
    return null;
  }
}

/** 디렉터리마다 그 디렉터리에서 실행 중인 Gradle 클라이언트 PID 목록 */
export function busyDirectories(directories, clients) {
  const busy = [];
  for (const directory of directories) {
    const jar = `${directory}/gradle/wrapper/gradle-wrapper.jar`;
    const pids = clients.filter((line) => normalizePath(line).includes(jar)).map((line) => line.split("\t")[0]);
    if (pids.length) {
      busy.push({ directory, pids });
    }
  }
  return busy;
}

// 직접 실행(훅 호출)일 때만 stdin 처리, import(검증 스크립트)일 때는 함수만 노출
if (process.argv[1]?.endsWith("require-single-gradle.mjs")) {
  let raw = "";
  process.stdin.setEncoding("utf8");
  process.stdin.on("data", (chunk) => {
    raw += chunk;
  });
  process.stdin.on("end", () => {
    try {
      const input = JSON.parse(raw);
      const directories = gradleProjectDirectories(input?.tool_input?.command ?? "", input?.cwd ?? process.cwd());
      const clients = directories.length ? runningGradleClients() : null;
      const busy = clients ? busyDirectories(directories, clients) : [];
      if (busy.length) {
        const where = busy.map(({ directory, pids }) => `${directory}(PID ${pids.join(", ")})`).join(", ");
        process.stdout.write(
          JSON.stringify({
            hookSpecificOutput: {
              hookEventName: "PreToolUse",
              permissionDecision: "deny",
              permissionDecisionReason:
                `같은 디렉터리에서 Gradle 빌드가 아직 실행 중이라 gradlew를 또 실행할 수 없음: ${where}. ` +
                "앞 빌드가 도는 동안 새로 실행하면 Gradle 데몬이 하나 더 떠 메모리를 크게 늘림. " +
                "백그라운드로 띄운 앞 실행이면 그 결과를 기다리고, 필요 없는 실행이면 그 작업을 멈춘 뒤 다시 실행.",
            },
          })
        );
      }
    } catch {
      // 훅 실패가 도구 실행을 막지 않도록 통과
    }
    process.exit(0);
  });
}
