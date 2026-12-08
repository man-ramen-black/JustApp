// JustApp이 다른 저장소·사용자 레벨에서 가져온 스킬·규칙·훅의 원본 변경 추적 (Mac/Windows 공통)
// 원본 목록은 같은 스킬 폴더의 sources.json이며 종류별 검토 기준은 아래와 같음
//   git    원본 저장소 커밋. 검토를 마친 커밋을 sources.json `reviewed`에 기록(커밋 해시는 어느 PC에서나 같은 뜻)
//   file   git 밖 사용자 레벨 파일. 내용 해시와 사본을 이 PC의 ~/.claude/state/justapp-upstream/에 기록
//          (사용자 레벨 파일은 PC마다 달라 저장소에 기준을 두면 다른 PC에서 늘 변경으로 잡힘)
//   mirror 내용이 같아야 하는 사본. 기준 없이 원본과 JustApp 사본이 다르면 변경
// sources.json `watch`는 원본 훅 폴더. 등록한 원본(sources)도 제외 목록(ignore)도 아닌 파일을 새 훅으로 알림
// 원본이 없는 PC(NetmarbleApp이 없는 집 PC 등)에서는 그 항목을 건너뜀
//
// 사용법
//   node upstream.mjs status               검토 뒤 바뀐 원본 목록
//   node upstream.mjs status --hook        SessionStart 훅. 새 변경이면 바로, 같은 변경이면 7일마다 사용자에게 알림
//   node upstream.mjs diff <id>            검토 뒤 바뀐 내용
//   node upstream.mjs mark <id...>|--all   지금 원본을 검토 완료 기준으로 기록

import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const scriptDirectory = path.dirname(fileURLToPath(import.meta.url));
const skillDirectory = path.dirname(scriptDirectory);
const projectRoot = path.resolve(skillDirectory, "../../..");
const sourcesFile = path.join(skillDirectory, "sources.json");
const stateDirectory = path.join(os.homedir(), ".claude", "state", "justapp-upstream");
const stateFile = path.join(stateDirectory, "state.json");
const snapshotDirectory = path.join(stateDirectory, "snapshots");

// 같은 변경을 다시 알리는 간격(일). 미뤄 둔 변경을 잊지 않으면서 세션마다 방해하지 않는 값
const remindIntervalDays = 7;
const dayInMilliseconds = 24 * 60 * 60 * 1000;
// 디렉터리 원본에서 늘 빼는 이름(운영체제·도구 부산물)
const alwaysExcluded = new Set([".DS_Store", ".git", "node_modules", "__pycache__"]);
// 사용자에게 알릴 상태
const pendingStatuses = new Set(["changed", "unreviewed", "error", "new"]);

/** `~`로 시작하는 경로를 홈 디렉터리 기준 절대 경로로 변환 */
export function expandHome(value) {
  if (value === "~" || value.startsWith("~/")) {
    return path.join(os.homedir(), value.slice(1));
  }
  return value;
}

/** `<버전>/release` 브랜치 중 가장 높은 버전의 브랜치(없으면 null) */
export function highestReleaseBranch(branches) {
  const versioned = branches
    .map((branch) => ({ branch, match: /^(\d+(?:\.\d+)*)\/release$/.exec(branch.trim()) }))
    .filter((item) => item.match !== null)
    .map((item) => ({ branch: item.branch.trim(), parts: item.match[1].split(".").map(Number) }));
  versioned.sort((left, right) => compareVersionParts(right.parts, left.parts));
  return versioned.length > 0 ? versioned[0].branch : null;
}

function compareVersionParts(left, right) {
  const length = Math.max(left.length, right.length);
  for (let index = 0; index < length; index++) {
    const difference = (left[index] ?? 0) - (right[index] ?? 0);
    if (difference !== 0) {
      return difference;
    }
  }
  return 0;
}

/**
 * 파일·디렉터리의 상대 경로별 sha256(원본이 없으면 null)
 *
 * 파일 하나면 그 파일 이름이 키이고, 디렉터리면 그 아래 상대 경로(구분자 `/`)가 키.
 * [excluded]는 디렉터리 기준 상대 경로 목록.
 */
export function hashTree(rootPath, excluded = []) {
  if (!fs.existsSync(rootPath)) {
    return null;
  }
  const hashes = {};
  const visit = (absolutePath, relativePath) => {
    if (fs.statSync(absolutePath).isDirectory()) {
      for (const name of fs.readdirSync(absolutePath).sort()) {
        const childPath = relativePath === "" ? name : `${relativePath}/${name}`;
        if (alwaysExcluded.has(name) || excluded.includes(childPath)) {
          continue;
        }
        visit(path.join(absolutePath, name), childPath);
      }
      return;
    }
    hashes[relativePath] = createHash("sha256").update(fs.readFileSync(absolutePath)).digest("hex");
  };
  // 파일 하나인 원본은 이름을 키로 사용
  if (fs.statSync(rootPath).isDirectory()) {
    visit(rootPath, "");
  } else {
    visit(rootPath, path.basename(rootPath));
  }
  return hashes;
}

/** [before]에서 [after]로 바뀐 경로와 바뀐 방식(추가·삭제·수정) */
export function changedPaths(before, after) {
  const changes = [];
  for (const key of [...new Set([...Object.keys(before), ...Object.keys(after)])].sort()) {
    if (!(key in before)) {
      changes.push({ path: key, change: "추가" });
    } else if (!(key in after)) {
      changes.push({ path: key, change: "삭제" });
    } else if (before[key] !== after[key]) {
      changes.push({ path: key, change: "수정" });
    }
  }
  return changes;
}

/**
 * 감시 폴더의 파일 중 등록한 원본도 제외 목록도 아닌 이름(정렬)
 *
 * [covered]는 sources.json 원본이 가리키는 파일 이름, [ignored]는 watch `ignore`의 키(가져오지 않기로 판정한 파일).
 */
export function untrackedNames(names, covered, ignored) {
  return names.filter((name) => !covered.includes(name) && !ignored.includes(name)).sort();
}

/** 경로별 해시 묶음 전체를 대표하는 해시 */
export function treeDigest(hashes) {
  const lines = Object.keys(hashes)
    .sort()
    .map((key) => `${key} ${hashes[key]}`);
  return createHash("sha256").update(lines.join("\n")).digest("hex").slice(0, 16);
}

/** 직전 알림과 비교해 지금 알릴지 여부(새 변경이면 바로, 같은 변경이면 간격이 지났을 때) */
export function shouldNotify(previous, fingerprint, now) {
  if (!previous || previous.fingerprint !== fingerprint) {
    return true;
  }
  const lastNotified = Date.parse(previous.at);
  return Number.isNaN(lastNotified) || now - lastNotified >= remindIntervalDays * dayInMilliseconds;
}

function readJson(file, fallback) {
  try {
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch {
    return fallback;
  }
}

function writeJson(file, value) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, `${JSON.stringify(value, null, 2)}\n`);
}

/** git 실행 결과(실패하면 null) */
function runGit(repository, args) {
  const result = spawnSync("git", ["-C", repository, ...args], { encoding: "utf8" });
  if (result.status !== 0) {
    return null;
  }
  return result.stdout.trim();
}

/** 저장소 설정의 비교 대상 ref와 그 커밋(저장소가 없으면 null) */
function resolveRepository(config) {
  const repositoryPath = expandHome(config.path);
  if (!fs.existsSync(repositoryPath)) {
    return null;
  }
  let ref = config.ref;
  // 통합 브랜치가 버전마다 바뀌므로 가장 높은 버전의 릴리스 브랜치를 대상으로 삼음
  if (ref === "highest-release") {
    const branches = runGit(repositoryPath, ["for-each-ref", "--format=%(refname:short)", "refs/heads/"]) ?? "";
    ref = highestReleaseBranch(branches.split("\n")) ?? "HEAD";
  }
  const commit = runGit(repositoryPath, ["rev-parse", "--verify", `${ref}^{commit}`]);
  if (commit === null) {
    return null;
  }
  return { path: repositoryPath, ref, commit };
}

function loadSources() {
  return JSON.parse(fs.readFileSync(sourcesFile, "utf8"));
}

function loadState() {
  return readJson(stateFile, { files: {} });
}

function snapshotRoot(source) {
  return path.join(snapshotDirectory, source.id, path.basename(expandHome(source.path)));
}

/** 묶음 루트(파일 또는 디렉터리) 안에서 해시 키가 가리키는 파일 경로 */
function memberPath(rootPath, key) {
  if (fs.existsSync(rootPath) && !fs.statSync(rootPath).isDirectory()) {
    return rootPath;
  }
  return path.join(rootPath, ...key.split("/"));
}

/** 사용자 레벨 원본의 지금 내용을 이 PC의 검토 기준(해시와 사본)으로 기록 */
function recordFileBaseline(source, state, hashes) {
  const sourcePath = expandHome(source.path);
  const destination = snapshotRoot(source);
  fs.rmSync(path.join(snapshotDirectory, source.id), { recursive: true, force: true });
  fs.mkdirSync(path.dirname(destination), { recursive: true });
  fs.cpSync(sourcePath, destination, {
    recursive: true,
    filter: (entry) => !alwaysExcluded.has(path.basename(entry)),
  });
  state.files ??= {};
  state.files[source.id] = { hashes, reviewedAt: new Date().toISOString() };
}

function inspectGit(source, repository) {
  if (repository === null) {
    return { status: "missing" };
  }
  if (!source.reviewed) {
    return { status: "unreviewed", fingerprint: `${source.id}:${repository.commit}`, detail: ["검토 기준 커밋 미기록"] };
  }
  const log = runGit(repository.path, [
    "log",
    "--format=%h %ad %s",
    "--date=short",
    `${source.reviewed}..${repository.commit}`,
    "--",
    ...source.path,
  ]);
  if (log === null) {
    return { status: "error", fingerprint: `${source.id}:error`, detail: [`기준 커밋 ${source.reviewed}를 찾지 못함`] };
  }
  if (log === "") {
    return { status: "clean" };
  }
  const commits = log.split("\n");
  return { status: "changed", fingerprint: `${source.id}:${commits[0].split(" ")[0]}`, detail: commits };
}

function inspectFile(source, state) {
  const current = hashTree(expandHome(source.path), source.exclude ?? []);
  if (current === null) {
    return { status: "missing" };
  }
  const reviewed = state.files?.[source.id];
  // 이 PC에서 처음 보는 원본은 지금 내용을 검토 기준으로 기록
  if (!reviewed) {
    recordFileBaseline(source, state, current);
    return { status: "clean", detail: ["이 PC의 검토 기준 새로 기록"] };
  }
  const changes = changedPaths(reviewed.hashes, current);
  if (changes.length === 0) {
    return { status: "clean" };
  }
  return {
    status: "changed",
    fingerprint: `${source.id}:${treeDigest(current)}`,
    detail: changes.map((item) => `${item.change} ${item.path}`),
  };
}

function inspectMirror(source) {
  const sourceHashes = hashTree(expandHome(source.path), source.exclude ?? []);
  if (sourceHashes === null) {
    return { status: "missing" };
  }
  const targetHashes = hashTree(path.join(projectRoot, source.target), source.exclude ?? []) ?? {};
  const changes = changedPaths(targetHashes, sourceHashes);
  if (changes.length === 0) {
    return { status: "clean" };
  }
  return {
    status: "changed",
    fingerprint: `${source.id}:${treeDigest(sourceHashes)}:${treeDigest(targetHashes)}`,
    detail: changes.map((item) => `원본 기준 ${item.change} ${item.path}`),
  };
}

/** 감시 폴더의 파일 이름 목록(폴더나 저장소가 없으면 null) */
function listWatched(watch, repositories) {
  if (watch.repo) {
    const repository = repositories[watch.repo] ?? null;
    if (repository === null) {
      return null;
    }
    const output = runGit(repository.path, ["ls-tree", "--name-only", repository.commit, `${watch.path}/`]);
    if (output === null) {
      return null;
    }
    return output === "" ? [] : output.split("\n").map((entry) => path.posix.basename(entry));
  }
  const directory = expandHome(watch.path);
  if (!fs.existsSync(directory)) {
    return null;
  }
  return fs
    .readdirSync(directory, { withFileTypes: true })
    .filter((entry) => entry.isFile() && !alwaysExcluded.has(entry.name))
    .map((entry) => entry.name);
}

/** 감시 폴더 안에서 sources.json 원본이 이미 가리키는 파일 이름 */
function coveredNames(watch, sources) {
  const names = [];
  for (const source of sources) {
    if (watch.repo) {
      if (source.kind !== "git" || source.repo !== watch.repo) {
        continue;
      }
      for (const sourcePath of source.path) {
        if (path.posix.dirname(sourcePath) === watch.path) {
          names.push(path.posix.basename(sourcePath));
        }
      }
    } else if (source.kind !== "git" && path.dirname(expandHome(source.path)) === expandHome(watch.path)) {
      names.push(path.basename(expandHome(source.path)));
    }
  }
  return names;
}

function inspectWatch(watch, repositories, sources) {
  const names = listWatched(watch, repositories);
  if (names === null) {
    return { status: "missing" };
  }
  const found = untrackedNames(names, coveredNames(watch, sources), Object.keys(watch.ignore ?? {}));
  if (found.length === 0) {
    return { status: "clean" };
  }
  return { status: "new", fingerprint: `${watch.id}:${found.join(",")}`, detail: found };
}

/** 원본 전체의 검토 상태(파일 원본의 첫 기준 기록 때문에 상태 파일을 함께 저장) */
function inspectAll(config) {
  const repositories = {};
  for (const [name, repositoryConfig] of Object.entries(config.repos)) {
    repositories[name] = resolveRepository(repositoryConfig);
  }
  const state = loadState();
  const results = config.sources.map((source) => {
    let result;
    if (source.kind === "git") {
      result = inspectGit(source, repositories[source.repo] ?? null);
    } else if (source.kind === "file") {
      result = inspectFile(source, state);
    } else {
      result = inspectMirror(source);
    }
    return { source, ...result };
  });
  // 감시 폴더는 원본(source)과 같은 모양으로 묶어 출력·알림을 함께 처리
  for (const watch of config.watch ?? []) {
    results.push({ source: { ...watch, kind: "watch" }, ...inspectWatch(watch, repositories, config.sources) });
  }
  writeJson(stateFile, state);
  return { repositories, results };
}

function describeSource(source, config) {
  if (source.kind === "git") {
    const repositoryPath = config.repos[source.repo]?.path ?? source.repo;
    return `${repositoryPath} ${source.path.join(" ")} → ${source.target}`;
  }
  if (source.kind === "watch") {
    const base = source.repo ? `${config.repos[source.repo]?.path ?? source.repo} ` : "";
    return `${base}${source.path}/ (등록하지 않은 훅 감시)`;
  }
  return `${source.path} → ${source.target}`;
}

function runStatus() {
  const config = loadSources();
  const { repositories, results } = inspectAll(config);
  for (const [name, repository] of Object.entries(repositories)) {
    console.log(repository === null ? `저장소 ${name}: 없음(건너뜀)` : `저장소 ${name}: ${repository.ref} ${repository.commit.slice(0, 12)}`);
  }
  const labels = { changed: "변경", unreviewed: "기준 없음", error: "오류", clean: "변경 없음", missing: "원본 없음", new: "새 훅" };
  for (const result of results) {
    console.log(`\n[${labels[result.status]}] ${result.source.id} (${result.source.kind})`);
    console.log(`    ${describeSource(result.source, config)}`);
    for (const line of result.detail ?? []) {
      console.log(`    ${line}`);
    }
  }
}

function runHook() {
  // 대화 재개·압축·초기화로 다시 시작하는 세션에는 알리지 않음
  let input = {};
  try {
    input = JSON.parse(fs.readFileSync(0, "utf8"));
  } catch {
    input = {};
  }
  if (input.source && input.source !== "startup") {
    return;
  }
  const { results } = inspectAll(loadSources());
  const pending = results.filter((result) => pendingStatuses.has(result.status));
  if (pending.length === 0) {
    return;
  }
  // 알림 판정: 미처리 변경 묶음이 바뀌었거나 같은 묶음을 알린 지 오래됐을 때만
  const fingerprint = createHash("sha256")
    .update(pending.map((result) => result.fingerprint).sort().join("\n"))
    .digest("hex");
  const state = loadState();
  if (!shouldNotify(state.notice, fingerprint, Date.now())) {
    return;
  }
  state.notice = { fingerprint, at: new Date().toISOString() };
  writeJson(stateFile, state);
  const names = pending.map((result) => result.source.id).join(", ");
  const message =
    `JustApp이 가져온 스킬·규칙의 원본이 바뀌었거나 가져오지 않은 새 훅이 있습니다(${pending.length}건: ${names}).\n` +
    `"상류 규칙 반영해줘"로 검토를 시작할 수 있습니다.`;
  console.log(JSON.stringify({ systemMessage: message }));
}

/** 두 파일의 차이 출력(한쪽이 없으면 빈 파일과 비교) */
function printFileDiff(oldPath, newPath) {
  const left = fs.existsSync(oldPath) ? oldPath : os.devNull;
  const right = fs.existsSync(newPath) ? newPath : os.devNull;
  spawnSync("git", ["diff", "--no-index", "--", left, right], { stdio: "inherit" });
}

function runDiff(id) {
  const config = loadSources();
  const source = config.sources.find((item) => item.id === id);
  if (!source) {
    console.error(`sources.json에 없는 id: ${id}`);
    process.exit(1);
  }
  if (source.kind === "git") {
    const repository = resolveRepository(config.repos[source.repo]);
    if (repository === null) {
      console.log("원본 저장소 없음");
      return;
    }
    console.log(`원본: ${repository.path} ${repository.ref} ${repository.commit.slice(0, 12)}, 기준 ${source.reviewed}`);
    spawnSync(
      "git",
      ["-C", repository.path, "log", "--format=%h %ad %s", "--date=short", `${source.reviewed}..${repository.commit}`, "--", ...source.path],
      { stdio: "inherit" },
    );
    spawnSync("git", ["-C", repository.path, "diff", source.reviewed, repository.commit, "--", ...source.path], {
      stdio: "inherit",
    });
    return;
  }
  const sourcePath = expandHome(source.path);
  const current = hashTree(sourcePath, source.exclude ?? []);
  if (current === null) {
    console.log("원본 없음");
    return;
  }
  // 비교 기준: 파일 원본은 이 PC의 검토 기준 사본, 사본(mirror)은 JustApp 사본
  let baseRoot = path.join(projectRoot, source.target);
  if (source.kind === "file") {
    const reviewed = loadState().files?.[source.id];
    if (reviewed && fs.existsSync(snapshotRoot(source))) {
      baseRoot = snapshotRoot(source);
    } else {
      console.log("이 PC의 검토 기준 사본이 없어 JustApp 사본과 비교(가져올 때 고친 차이가 함께 보임)");
    }
  }
  const base = hashTree(baseRoot, source.exclude ?? []) ?? {};
  for (const change of changedPaths(base, current)) {
    printFileDiff(memberPath(baseRoot, change.path), memberPath(sourcePath, change.path));
  }
}

function runMark(ids) {
  const config = loadSources();
  const targets = ids.includes("--all") ? config.sources : ids.map((id) => config.sources.find((item) => item.id === id));
  if (targets.some((item) => item === undefined) || targets.length === 0) {
    console.error(`sources.json에 없는 id가 있음: ${ids.join(" ")}`);
    process.exit(1);
  }
  const state = loadState();
  let sourcesChanged = false;
  for (const source of targets) {
    if (source.kind === "git") {
      const repository = resolveRepository(config.repos[source.repo]);
      if (repository === null) {
        console.log(`${source.id}: 원본 저장소 없음(건너뜀)`);
        continue;
      }
      source.reviewed = repository.commit.slice(0, 12);
      sourcesChanged = true;
      console.log(`${source.id}: 기준 ${source.reviewed}`);
    } else if (source.kind === "file") {
      const hashes = hashTree(expandHome(source.path), source.exclude ?? []);
      if (hashes === null) {
        console.log(`${source.id}: 원본 없음(건너뜀)`);
        continue;
      }
      recordFileBaseline(source, state, hashes);
      console.log(`${source.id}: 이 PC의 검토 기준 기록`);
    } else {
      console.log(`${source.id}: 사본(mirror)은 기준 없이 내용 일치로 판정(원본과 같게 복사해야 해소)`);
    }
  }
  if (sourcesChanged) {
    writeJson(sourcesFile, config);
  }
  writeJson(stateFile, state);
}

function main(args) {
  const [command, ...rest] = args;
  if (command === "status" && rest.includes("--hook")) {
    // 훅 실패가 세션 시작을 막지 않도록 모든 오류를 삼킴
    try {
      runHook();
    } catch {
      // 알림만 생략
    }
    return;
  }
  if (command === "status") {
    runStatus();
  } else if (command === "diff" && rest.length === 1) {
    runDiff(rest[0]);
  } else if (command === "mark" && rest.length > 0) {
    runMark(rest);
  } else {
    console.error("사용법: node upstream.mjs status [--hook] | diff <id> | mark <id...>|--all");
    process.exit(1);
  }
}

const invokedPath = process.argv[1] ? pathToFileURL(path.resolve(process.argv[1])).href : "";
if (import.meta.url === invokedPath) {
  main(process.argv.slice(2));
}
