#!/usr/bin/env node
// Orca 플러그인 한국어 사본과 자체 플러그인 설치기 (macOS·Windows 공통)
//
// 처리 항목
//   1) 사본·자체 플러그인 폴더를 ~/.orca/local-plugins/<폴더>로 복사 (내용이 다른 기존 폴더는 백업)
//   2) 그 폴더에서 Orca에 설치, 이미 설치됐는데 내용이 바뀌었으면 다시 복사해 갱신
//   3) 사본이 대체하는 원본 플러그인 제거 (자체 플러그인은 대체하는 원본 없음)
//
// 실행: node .claude/orca-plugins/install.mjs [폴더 …] (폴더를 주면 그 폴더만, 여러 번 실행해도 같은 결과)
// orca CLI(orca plugin …)로 설치하므로 orca 명령이 PATH에 있고 Orca 앱이 실행 중이어야 함
// 코드가 도는 플러그인은 Orca가 승인 지문을 요구하며, 이 설치기는 출력된 권한을 보여 준 뒤 그 지문으로 승인함
// (저장소에 커밋된 폴더만 설치하므로 설치기 실행을 승인으로 봄)

import { execFileSync } from "node:child_process";
import { cpSync, existsSync, mkdirSync, readFileSync, readdirSync, renameSync, rmSync } from "node:fs";
import { homedir } from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
// Orca가 폴더 설치의 출처 경로를 기억하고 갱신 때 그 경로에서 다시 복사하므로, 사라질 수 있는 워크트리 대신 고정 경로에 둠
const LOCAL_PLUGINS_DIR = path.join(homedir(), ".orca", "local-plugins");
const BACKUP_DIR = path.join(homedir(), ".orca", "local-plugins.bak");
const MANIFEST = "orca-plugin.json";

// orca plugin types·check·test가 만드는 파일은 비교·복사 대상에서 제외
const GENERATED = new Set([".orca", "node_modules", ".DS_Store"]);

// 사본이 대체하는 원본 플러그인 키(사본 manifest id 기준, 둘 다 켜지면 같은 패널·알림이 두 번 뜸)
const REPLACES = {
  "agent-center-ko": ["klausbegnis.agent-center"],
  "office-tycoon-ko": ["palulabs.office-tycoon"],
  "git-panel": ["omerfarukgzr.git-panel"],
  "flightdeck-ko": ["asterysk.flightdeck"],
};

const ok = (message) => console.log(`  \x1b[32m✓\x1b[0m ${message}`);
const warn = (message) => console.log(`  \x1b[33m!\x1b[0m ${message}`);
const info = (message) => console.log(`      ${message}`);

function fail(message) {
  console.error(`\n\x1b[31m✗ ${message}\x1b[0m`);
  process.exit(1);
}

function readJson(filePath) {
  try {
    return JSON.parse(readFileSync(filePath, "utf8"));
  } catch {
    return null;
  }
}

const isGenerated = (relativePath) =>
  relativePath.split(path.sep).some((part) => GENERATED.has(part));

// 생성 파일을 뺀 상대 경로 목록
function listFiles(root, relative = "") {
  const files = [];
  for (const entry of readdirSync(path.join(root, relative), { withFileTypes: true })) {
    const entryRelative = path.join(relative, entry.name);
    if (isGenerated(entryRelative)) {
      continue;
    }
    if (entry.isDirectory()) {
      files.push(...listFiles(root, entryRelative));
    } else {
      files.push(entryRelative);
    }
  }
  return files.sort();
}

function sameTree(left, right) {
  if (!existsSync(left) || !existsSync(right)) {
    return false;
  }
  const leftFiles = listFiles(left);
  const rightFiles = listFiles(right);
  return (
    leftFiles.length === rightFiles.length &&
    leftFiles.every(
      (file, index) =>
        file === rightFiles[index] && readFileSync(path.join(left, file)).equals(readFileSync(path.join(right, file))),
    )
  );
}

// orca CLI를 --json으로 실행해 종료 코드와 JSON 응답을 돌려줌 (종료 코드 3은 승인 필요)
function orca(args) {
  try {
    const stdout = execFileSync("orca", [...args, "--json"], { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] });
    return { code: 0, json: parseJson(stdout), detail: "" };
  } catch (error) {
    if (error.code === "ENOENT") {
      fail("orca 명령을 찾지 못함, Orca를 설치하고 orca CLI가 PATH에 있는지 확인 후 다시 실행");
    }
    const detail = `${error.stderr ?? ""}${error.stdout ?? ""}`.trim() || error.message;
    return { code: error.status ?? 1, json: parseJson(error.stdout), detail };
  }
}

function parseJson(text) {
  try {
    return JSON.parse(text ?? "");
  } catch {
    return null;
  }
}

const errorText = (result) => result.json?.error?.message?.split("\n")[0] ?? result.detail;

// 승인 지문을 요구하면 받은 권한을 보여 준 뒤 그 지문으로 한 번 더 실행
function runApproved(args) {
  let result = orca(args);
  const data = result.json?.error?.data;
  if (result.code === 3 && data?.approvalFingerprint) {
    const grants = data.grants ?? {};
    info(`승인: ${grants.executionDescription ?? grants.execution ?? "권한 정보 없음"}`);
    for (const capability of grants.capabilities ?? []) {
      info(`  - ${capability.description ?? capability.kind}`);
    }
    result = orca([...args, "--approve", data.approvalFingerprint]);
  }
  return result;
}

function installedPlugins() {
  const result = orca(["plugin", "list"]);
  if (result.code !== 0 || !Array.isArray(result.json?.result?.plugins)) {
    fail(`orca plugin list 실패, Orca 앱이 실행 중인지 확인 후 다시 실행: ${errorText(result)}`);
  }
  return result.json.result.plugins;
}

function contentHash(folder) {
  const result = orca(["plugin", "inspect", folder]);
  if (result.code !== 0 && result.code !== 3) {
    fail(`orca plugin inspect 실패: ${folder}\n${errorText(result)}`);
  }
  return result.json?.result?.contentHash ?? null;
}

const samePath = (left, right) => path.resolve(left ?? "").toLowerCase() === path.resolve(right ?? "").toLowerCase();

// 설치 대상: 이 폴더 바로 아래에서 orca-plugin.json이 있는 폴더(사본·자체 플러그인), 인자로 폴더 이름을 주면 그 폴더만
// (같은 브랜치에서 작업 중인 다른 사본을 함께 설치하지 않도록 하나만 설치할 때 사용)
const onlyFolders = process.argv.slice(2);
for (const folder of onlyFolders) {
  if (!existsSync(path.join(HERE, folder, MANIFEST))) {
    fail(`사본 폴더 없음: ${path.join(HERE, folder)}`);
  }
}
const copies = readdirSync(HERE, { withFileTypes: true })
  .filter((entry) => entry.isDirectory() && existsSync(path.join(HERE, entry.name, MANIFEST)))
  .filter((entry) => onlyFolders.length === 0 || onlyFolders.includes(entry.name))
  .map((entry) => {
    const manifest = readJson(path.join(HERE, entry.name, MANIFEST));
    if (!manifest?.id) {
      fail(`manifest 파싱 실패 또는 id 없음: ${path.join(HERE, entry.name, MANIFEST)}`);
    }
    return {
      id: manifest.id,
      key: `local.${manifest.id}`,
      version: manifest.version,
      sourceDir: path.join(HERE, entry.name),
      targetDir: path.join(LOCAL_PLUGINS_DIR, entry.name),
    };
  });
if (!copies.length) {
  fail(`사본 폴더 없음: ${HERE}`);
}

// 1. 사본·자체 플러그인 폴더 복사
console.log("\n\x1b[1mOrca 플러그인 폴더 복사\x1b[0m\n");
for (const copy of copies) {
  if (sameTree(copy.sourceDir, copy.targetDir)) {
    ok(`폴더 최신: ${copy.targetDir}`);
    continue;
  }
  if (existsSync(copy.targetDir)) {
    const backup = path.join(BACKUP_DIR, path.basename(copy.targetDir));
    rmSync(backup, { recursive: true, force: true });
    mkdirSync(BACKUP_DIR, { recursive: true });
    renameSync(copy.targetDir, backup);
    ok(`내용이 다른 기존 폴더 백업: ${backup}`);
  }
  mkdirSync(LOCAL_PLUGINS_DIR, { recursive: true });
  cpSync(copy.sourceDir, copy.targetDir, {
    recursive: true,
    filter: (source) => !isGenerated(path.relative(copy.sourceDir, source)),
  });
  ok(`폴더 복사: ${copy.targetDir}`);
}

// 2. 설치 또는 갱신 (설치 기록의 출처 경로·내용 해시를 복사한 폴더와 비교)
console.log("\n\x1b[1m플러그인 설치\x1b[0m");
const failed = [];
let plugins = installedPlugins();
for (const copy of copies) {
  const installed = plugins.find((plugin) => plugin.pluginKey === copy.key);
  if (installed && samePath(installed.source?.reference, copy.targetDir)) {
    if (installed.source?.contentHash === contentHash(copy.targetDir)) {
      ok(`${copy.key} ${installed.version} 설치됨 (${installed.status})`);
      continue;
    }
    const result = runApproved(["plugin", "update", copy.key]);
    if (result.code === 0) {
      ok(`${copy.key} ${installed.version} → ${copy.version} 갱신`);
    } else {
      warn(`orca plugin update ${copy.key} 실패: ${errorText(result)}`);
      failed.push(copy.key);
    }
    continue;
  }
  if (installed) {
    // 다른 폴더에서 설치된 기록은 갱신하면 그 폴더에서 다시 복사하므로 제거 후 새로 설치
    const removed = orca(["plugin", "uninstall", copy.key]);
    if (removed.code !== 0) {
      warn(`다른 폴더에서 설치된 ${copy.key} 제거 실패: ${errorText(removed)}`);
      failed.push(copy.key);
      continue;
    }
    ok(`다른 폴더(${installed.source?.reference})에서 설치된 ${copy.key} 제거`);
  }
  const result = runApproved(["plugin", "install", copy.targetDir]);
  if (result.code === 0) {
    ok(`${copy.key} ${copy.version} 설치`);
  } else {
    warn(`orca plugin install ${copy.targetDir} 실패: ${errorText(result)}`);
    failed.push(copy.key);
  }
}

// 3. 원본 플러그인 제거 (사본 설치가 실패한 것은 원본을 남김)
console.log("\n\x1b[1m원본 플러그인 제거\x1b[0m");
plugins = installedPlugins();
for (const copy of copies) {
  for (const original of REPLACES[copy.id] ?? []) {
    if (!plugins.some((plugin) => plugin.pluginKey === original)) {
      ok(`${original} 설치 안 됨`);
      continue;
    }
    if (failed.includes(copy.key)) {
      warn(`${copy.key} 설치 실패로 ${original} 유지`);
      continue;
    }
    const removed = orca(["plugin", "uninstall", original]);
    if (removed.code === 0) {
      ok(`${original} 제거`);
    } else {
      warn(`orca plugin uninstall ${original} 실패: ${errorText(removed)}`);
      failed.push(original);
    }
  }
}

console.log("\n\x1b[1m마무리\x1b[0m");
if (failed.length) {
  console.log(`  • 실패: ${failed.join(", ")}\n    원인을 고친 뒤 이 설치기를 한 번 더 실행`);
  process.exitCode = 1;
}
console.log("  • 패널은 Orca 오른쪽 사이드바에서 열고, 상태는 orca plugin list로 확인\n");
