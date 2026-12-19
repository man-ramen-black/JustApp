#!/usr/bin/env node
// 상태 표시줄(claude-hud) 사용자 레벨 설치기 (macOS·Windows 공통)
//
// 처리 항목
//   1) 진입 스크립트(statusline.mjs) 복사, ~/.claude/settings.json의 statusLine을 그 스크립트로 설정하고
//      HUD 플러그인과 마켓플레이스 등록 (기존 파일은 백업)
//   2) 예전 Clawd 마스코트 상태 표시줄의 렌더 스크립트 삭제와 마스코트 플러그인 끄기
//   3) HUD 플러그인 설정(config.json) 반영
//   4) HUD 설치 상태 점검과 안내
//
// 실행: node .claude/statusline/install.mjs (여러 번 실행해도 같은 결과)

import { copyFileSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const CLAUDE_DIR = path.join(homedir(), ".claude");
const SETTINGS = path.join(CLAUDE_DIR, "settings.json");
// 상태 표시줄은 Claude 세션마다 이 주기로 bash·node·git 7~8개를 새로 띄움(한 번에 CPU 약 0.3초).
// 대화가 바뀔 때의 갱신은 이 주기와 별개라, 주기는 쉬는 세션의 시간·사용량 표시만 맞추면 되어 30초로 둠.
// 5초일 때 세션 4개에서 분당 약 28~41번 실행되어 Defender 검사와 함께 PC 부하를 늘렸음
const REFRESH_SECONDS = 30;

const HUD = {
  pluginId: "claude-hud@claude-hud",
  marketplace: "claude-hud",
  repo: "jarrodwatts/claude-hud",
  configSource: path.join(HERE, "claude-hud-config.json"),
  configDest: path.join(CLAUDE_DIR, "plugins", "claude-hud", "config.json"),
  entry: path.join(CLAUDE_DIR, "plugins", "marketplaces", "claude-hud", "dist", "index.js"),
};
// claude-hud를 실행하고 로그인 계정 줄을 덧붙이는 진입 스크립트
const ENTRY = {
  source: path.join(HERE, "statusline.mjs"),
  dest: path.join(CLAUDE_DIR, "statusline", "statusline.mjs"),
};
// 예전 상태 표시줄(Clawd 마스코트 렌더 + HUD 병합)과 그 상태 기록용 플러그인
const LEGACY_MASCOT = {
  script: path.join(CLAUDE_DIR, "statusline", "clawd-quadrant.mjs"),
  pluginId: "claude-code-mascot-statusline@claude-code-mascot-statusline",
};

const ok = (message) => console.log(`  \x1b[32m✓\x1b[0m ${message}`);
const warn = (message) => console.log(`  \x1b[33m!\x1b[0m ${message}`);

function fail(message) {
  console.error(`\n\x1b[31m✗ ${message}\x1b[0m`);
  process.exit(1);
}

function readJson(filePath, fallback) {
  if (!existsSync(filePath)) {
    return fallback;
  }
  try {
    return JSON.parse(readFileSync(filePath, "utf8"));
  } catch {
    fail(`JSON 파싱 실패, 파일이 손상되지 않았는지 확인 후 다시 실행: ${filePath}`);
  }
}

function writeJson(filePath, value) {
  mkdirSync(path.dirname(filePath), { recursive: true });
  writeFileSync(filePath, `${JSON.stringify(value, null, 2)}\n`, "utf8");
}

// 객체는 키 단위로 재귀 병합, 그 외 값은 저장소 값으로 교체(사용자가 따로 둔 키는 보존)
function deepMerge(base, override) {
  const result = { ...base };
  for (const [key, value] of Object.entries(override)) {
    const isObject = value && typeof value === "object" && !Array.isArray(value);
    result[key] = isObject ? deepMerge(base?.[key] ?? {}, value) : value;
  }
  return result;
}

console.log("\n\x1b[1m상태 표시줄 설치\x1b[0m\n");

// 1·2. settings.json 갱신 (경로 구분자는 Windows 대비 /로 통일, 공백 대비 따옴표)
const settings = readJson(SETTINGS, {});
if (existsSync(SETTINGS)) {
  copyFileSync(SETTINGS, `${SETTINGS}.bak-statusline`);
  ok(`기존 settings.json 백업: ${SETTINGS}.bak-statusline`);
}
mkdirSync(path.dirname(ENTRY.dest), { recursive: true });
copyFileSync(ENTRY.source, ENTRY.dest);
ok(`진입 스크립트 복사: ${ENTRY.dest}`);
settings.statusLine = {
  type: "command",
  command: `node "${ENTRY.dest.split(path.sep).join("/")}"`,
  refreshInterval: REFRESH_SECONDS,
};
settings.enabledPlugins = settings.enabledPlugins ?? {};
settings.extraKnownMarketplaces = settings.extraKnownMarketplaces ?? {};
settings.enabledPlugins[HUD.pluginId] = true;
settings.extraKnownMarketplaces[HUD.marketplace] =
  settings.extraKnownMarketplaces[HUD.marketplace] ?? { source: { source: "github", repo: HUD.repo } };
// 마스코트 플러그인의 상태 기록 훅은 도구 호출마다 node를 띄우므로 상태 표시줄에서 빠지면 끔
if (settings.enabledPlugins[LEGACY_MASCOT.pluginId]) {
  settings.enabledPlugins[LEGACY_MASCOT.pluginId] = false;
  ok("예전 마스코트 플러그인 끔");
}
writeJson(SETTINGS, settings);
ok(`statusLine 설정(claude-hud와 계정 줄, ${REFRESH_SECONDS}초 주기), HUD 플러그인 등록`);
if (existsSync(LEGACY_MASCOT.script)) {
  rmSync(LEGACY_MASCOT.script);
  ok(`예전 마스코트 렌더 스크립트 삭제: ${LEGACY_MASCOT.script}`);
}

// 3. 플러그인 설정 반영
writeJson(HUD.configDest, deepMerge(readJson(HUD.configDest, {}), readJson(HUD.configSource, {})));
ok(`HUD 설정 반영: ${HUD.configDest}`);

// 4. 설치 상태 점검
console.log("\n\x1b[1m마무리\x1b[0m");
if (existsSync(HUD.entry)) {
  ok("claude-hud 플러그인 설치됨");
} else {
  warn("claude-hud 미설치: 설치 전까지 상태 표시줄이 비어 있음");
  console.log("  • Claude Code를 실행하면 등록한 플러그인 설치를 안내함. 안내가 없으면 Claude Code 안에서 아래를 실행:");
  console.log(`      /plugin marketplace add https://github.com/${HUD.repo}.git`);
  console.log(`      /plugin install ${HUD.pluginId}`);
}
console.log("  • Claude Code를 재시작하거나 새 세션을 열면 상태 표시줄 적용\n");
