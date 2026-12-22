// 한국어 사본: Claude Code 대화 기록(<설정 폴더>/projects/<프로젝트>/<세션 id>.jsonl)에서 최근 도구 호출과 백그라운드 작업을 읽음
// - 워커가 다시 시작한 뒤(재설치, Orca 재시작)에도 그동안의 처리 내용으로 카드를 채우고, 붙잡힌 턴의 백그라운드 작업이
//   끝났는지(작업 끝 알림 `<task-notification>`이 기록에 들어왔는지) 대조하는 데 씀
// - 화면 캡처가 든 기록은 수십 MB라 파일 끝에서부터 1MB를 읽고, 도구 호출이 모자라면 8MB까지 두 배씩 늘려 읽음.
//   그보다 앞의 호출과 작업은 모름
// - 턴 끝 표시(system turn_duration)가 마지막 입력보다 뒤면 본 에이전트가 턴을 마친 것으로 봄(플러그인이 다시 시작해
//   상태 이벤트를 아직 못 받은 세션의 백그라운드 대기 판정용)
// - 카드의 총 진행 시간은 마지막 사용자 요청(isUserRequest) 시각부터 셈. 요청이 파일 끝에서 멀 수 있어 찾을 때까지 거슬러 읽음
// - Codex 등 다른 에이전트의 기록 형식은 읽지 않음
import { closeSync, existsSync, fstatSync, openSync, readdirSync, readFileSync, readSync, statSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { backgroundTask } from './fleet.mjs';

const SESSION_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const CALLS_MAX = 30; // fleet.mjs TOOL_STEPS와 같은 값
const TAIL_START = 1 << 20;
const TAIL_MAX = 8 << 20;
const LOCATION_TAIL = 64 << 10; // 세션 위치는 마지막 기록 줄 하나면 되므로 끝 64KB부터 읽음
const REQUEST_CHUNK = 4 << 20; // 마지막 사용자 요청을 끝에서부터 찾을 때 한 번에 읽는 크기
const MISS_RETRY_MS = 60_000; // 못 찾은 세션은 1분 뒤 다시 찾음(새로 시작한 세션은 첫 응답 뒤에 파일이 생김)
// 백그라운드 작업을 멈추는 도구와 그 입력의 id 필드(fleet.mjs BG_STOP과 같음)
const STOP_FIELDS = { TaskStop: ['task_id', 'shell_id'], KillShell: ['shell_id'], KillBash: ['shell_id'] };

// Claude Code 설정 폴더. CLAUDE_CONFIG_DIR이 있으면 그 폴더부터
export function claudeRoots(env = process.env) {
  return [...new Set([env.CLAUDE_CONFIG_DIR, join(homedir(), '.claude')].filter(Boolean))];
}

// 대화 기록 줄들 → 최근 도구 호출(최대 30건), 띄운 백그라운드 작업, 끝났거나 멈춘 작업 id
export function parseTranscript(text) {
  const calls = new Map();
  const ended = new Set();
  let turnStart = null;
  let turnEnd = null;
  const notes = (s) => {
    if (!s.includes('<task-notification>')) return;
    for (const m of s.matchAll(/<task-id>([^<]+)<\/task-id>/g)) ended.add(m[1].trim());
  };
  for (const line of text.split('\n')) {
    if (!line.startsWith('{')) continue;
    let e;
    try { e = JSON.parse(line); } catch { continue; }
    if (e.type !== 'assistant' && e.type !== 'user' && e.type !== 'system') continue;
    const t = Date.parse(e.timestamp);
    if (!Number.isFinite(t)) continue;
    // 본 에이전트 턴의 끝과 새 입력(사용자 입력이나 백그라운드 작업 끝 알림)
    if (e.type === 'system') { if (e.subtype === 'turn_duration' && !e.isSidechain) turnEnd = t; continue; }
    const content = e.message?.content;
    const prompt = e.type === 'user' && !e.isSidechain && !e.isMeta && (typeof content === 'string' || (Array.isArray(content) && content.some((b) => b?.type === 'text')));
    if (prompt) turnStart = t;
    if (typeof content === 'string') { if (e.type === 'user') notes(content); continue; }
    if (!Array.isArray(content)) continue;
    const results = content.filter((b) => b?.type === 'tool_result');
    for (const b of content) {
      if (e.type === 'assistant' && b?.type === 'tool_use' && b.id) {
        calls.set(b.id, { t, tool: b.name ?? null, input: b.input && typeof b.input === 'object' ? b.input : {}, callId: b.id, end: null, output: null });
      } else if (e.type === 'user' && b?.type === 'tool_result') {
        const c = calls.get(b.tool_use_id);
        if (!c) continue;
        c.end = t;
        // 구조화된 결과(toolUseResult)는 결과가 하나인 줄에만 있음
        if (results.length === 1) c.output = e.toolUseResult ?? null;
      } else if (e.type === 'user' && b?.type === 'text' && typeof b.text === 'string') {
        notes(b.text);
      }
    }
  }
  const list = [...calls.values()];
  const launched = [];
  for (const c of list) {
    if (c.end != null) for (const f of STOP_FIELDS[c.tool] ?? []) if (typeof c.input[f] === 'string') ended.add(c.input[f].trim());
    const task = c.output ? backgroundTask(c.tool, c.output) : null;
    if (task) { c.bgId = task.id; launched.push({ ...task, t: c.t, tool: c.tool, input: c.input }); }
  }
  for (const c of list) delete c.output;
  return { calls: list.slice(-CALLS_MAX), total: list.length, launched, ended, mainDone: turnEnd != null && (turnStart == null || turnEnd >= turnStart), turnEndAt: turnEnd };
}

// 대화 기록 줄들 → 마지막 기록 줄의 세션 작업 폴더(cwd)와 그때의 git 브랜치(gitBranch).
// Claude Code가 줄마다 적는 값이라 EnterWorktree로 워크트리에 옮겨 간 세션은 그 워크트리 브랜치가 나옴.
// Bash에서 cd만 한 경우는 세션 작업 폴더가 바뀌지 않아 시작 폴더 브랜치 그대로임
export function lastLocation(text) {
  for (let end = text.length; end > 0;) {
    const start = text.lastIndexOf('\n', end - 1) + 1;
    const line = text.slice(start, end);
    end = start - 1;
    if (!line.startsWith('{') || !line.includes('"cwd"')) continue;
    let e;
    try { e = JSON.parse(line); } catch { continue; }
    if (typeof e.cwd !== 'string' || !e.cwd) continue;
    return { cwd: e.cwd, branch: typeof e.gitBranch === 'string' && e.gitBranch ? e.gitBranch : null };
  }
  return null;
}

// Orca가 오케스트레이션 메일이 왔다고 터미널에 넣는 글. 사람이 친 글과 같은 origin(human)으로 기록돼 문구로만 가릴 수 있음
const MAIL_WAKE = /^\s*You have \d+ orchestration messages?\. Run `?orca orchestration check\b/;

// 기록 한 줄이 새 턴을 시작한 사용자 요청인지(총 진행 시간을 0부터 다시 세는 기준)
// - 사용자가 친 글과 워커가 받은 지시문은 origin.kind가 human. 사용자가 모드의 버튼을 눌러 보낸 글은 plugin이면서 asUser
// - 백그라운드 작업 끝 알림(task-notification), 다른 세션의 메시지(peer), 압축 요약, 로컬 명령, 도구 결과는 아님
// - 하던 턴 안에서 읽은 끼어든 입력은 user 줄이 아니라 attachment(queued_command) 줄이라 여기에 걸리지 않고, 하던 일에 이어 셈
export function isUserRequest(e) {
  if (e?.type !== 'user' || e.isSidechain || e.isMeta || e.isCompactSummary) return false;
  const o = e.origin;
  // origin을 적지 않는 기록은 입력 방식(typed·queued)으로 봄
  if (!(o ? o.kind === 'human' || (o.kind === 'plugin' && o.asUser === true) : e.promptSource === 'typed' || e.promptSource === 'queued')) return false;
  const content = e.message?.content;
  const text = typeof content === 'string' ? content : Array.isArray(content) ? content.map((b) => (b?.type === 'text' ? b.text : '')).join('') : '';
  return !MAIL_WAKE.test(text);
}

// 대화 기록 줄들 → 마지막 사용자 요청의 시각(ms), 없으면 null
export function lastRequestAt(text) {
  for (let end = text.length; end > 0;) {
    const start = text.lastIndexOf('\n', end - 1) + 1;
    const line = text.slice(start, end);
    end = start - 1;
    // 수 MB짜리 줄까지 JSON을 풀지 않도록 필드 문자열로 먼저 거름
    if (!line.startsWith('{') || !(line.includes('"kind":"human"') || line.includes('"asUser":true') || line.includes('"promptSource":"'))) continue;
    let e;
    try { e = JSON.parse(line); } catch { continue; }
    const t = isUserRequest(e) ? Date.parse(e.timestamp) : NaN;
    if (Number.isFinite(t)) return t;
  }
  return null;
}

// 파일 전체에서 띄운 백그라운드 명령 가운데 끝 알림도 멈춤도 없는 것(끝부분만 읽어서는 보이지 않는 오래 도는 작업용).
// 줄마다 JSON을 풀지 않고 필드 문자열로 찾고, 찾은 작업의 결과 줄과 호출 줄만 풂
export function scanLaunches(text) {
  const ended = new Set();
  for (const m of text.matchAll(/<task-id>([^<]+)<\/task-id>/g)) ended.add(m[1].trim());
  for (const m of text.matchAll(/"(?:task_id|shell_id)":"([^"]+)"/g)) ended.add(m[1]);
  const lineAt = (i) => {
    const a = text.lastIndexOf('\n', i) + 1;
    const b = text.indexOf('\n', i);
    try { return JSON.parse(text.slice(a, b < 0 ? undefined : b)); } catch { return null; }
  };
  const out = [];
  for (const m of text.matchAll(/"backgroundTaskId":"([^"]+)"/g)) {
    const id = m[1];
    if (ended.has(id) || out.some((x) => x.id === id)) continue;
    const res = lineAt(m.index);
    const useId = res?.type === 'user' ? res.message?.content?.find?.((b) => b?.type === 'tool_result')?.tool_use_id : null;
    if (!useId) continue;
    const at = text.indexOf(`"id":"${useId}"`);
    const use = at < 0 ? null : lineAt(at);
    const block = use?.message?.content?.find?.((b) => b?.type === 'tool_use' && b.id === useId);
    if (!block) continue;
    const t = Date.parse(use.timestamp);
    out.push({ id, kind: block.name === 'Monitor' ? 'monitor' : 'shell', t: Number.isFinite(t) ? t : null, tool: block.name, input: block.input ?? {} });
  }
  return { launched: out, ended };
}

// 세션 id로 대화 기록 파일을 찾아 끝부분을 읽는 도구. 찾은 경로는 기억함
export function createHistory({ roots = claudeRoots(), now = () => Date.now(), tailStart = TAIL_START, tailMax = TAIL_MAX, requestChunk = REQUEST_CHUNK } = {}) {
  const paths = new Map(); // sessionId -> 경로
  const misses = new Map(); // sessionId -> 못 찾은 시각

  function pathOf(sessionId) {
    if (typeof sessionId !== 'string' || !SESSION_ID.test(sessionId)) return null;
    const known = paths.get(sessionId);
    if (known && existsSync(known)) return known;
    const missed = misses.get(sessionId);
    if (missed != null && now() - missed < MISS_RETRY_MS) return null;
    for (const root of roots) {
      const dir = join(root, 'projects');
      let names = [];
      try { names = readdirSync(dir); } catch { continue; }
      for (const name of names) {
        const p = join(dir, name, `${sessionId}.jsonl`);
        if (existsSync(p)) { paths.set(sessionId, p); misses.delete(sessionId); return p; }
      }
    }
    misses.set(sessionId, now());
    return null;
  }

  // minCalls: 도구 호출이 이만큼 모일 때까지 읽는 범위를 늘림(0이면 처음 범위만)
  // deep: 파일 전체에서 아직 도는 백그라운드 명령을 더 찾음(붙잡힌 턴을 처음 대조할 때 한 번)
  function read(sessionId, { minCalls = CALLS_MAX, deep = false } = {}) {
    const p = pathOf(sessionId);
    if (!p) return null;
    for (let size = tailStart; ; size *= 2) {
      const { text, whole } = tail(p, size);
      const r = parseTranscript(text);
      if (!(whole || r.total >= minCalls || size >= tailMax)) continue;
      if (deep) {
        const all = whole ? null : scanLaunches(readFileSync(p, 'utf8'));
        if (all) {
          for (const id of all.ended) r.ended.add(id);
          for (const x of all.launched) if (!r.launched.some((y) => y.id === x.id)) r.launched.push(x);
        }
        r.deep = true;
      }
      return r;
    }
  }

  // 세션의 마지막 작업 폴더와 브랜치. 파일 크기가 그대로면 지난 값을 씀
  const locations = new Map(); // sessionId -> { size, loc }
  function location(sessionId) {
    const p = pathOf(sessionId);
    if (!p) return null;
    const size = statSync(p).size;
    const known = locations.get(sessionId);
    if (known && known.size === size) return known.loc;
    let loc = null;
    for (let n = LOCATION_TAIL; ; n *= 4) {
      const { text, whole } = tail(p, n);
      loc = lastLocation(text);
      if (loc || whole || n >= tailMax) break;
    }
    locations.set(sessionId, { size, loc });
    return loc;
  }

  // 세션의 마지막 사용자 요청 시각. 처음에는 끝에서부터 찾을 때까지 거슬러 읽고, 그 뒤로는 늘어난 부분만 읽음
  const requests = new Map(); // sessionId -> { path, end(읽은 마지막 줄 끝), at }
  function requestAt(sessionId) {
    const p = pathOf(sessionId);
    if (!p) return null;
    const size = statSync(p).size;
    const known = requests.get(sessionId);
    const grown = known?.path === p && size >= known.end ? known : null;
    if (grown && size === grown.end) return grown.at;
    const r = findRequest(p, grown?.end ?? 0, size, requestChunk);
    const next = { path: p, end: r.end, at: r.at ?? grown?.at ?? null };
    requests.set(sessionId, next);
    return next.at;
  }

  return { read, pathOf, location, requestAt };
}

// 파일 끝 size 바이트. 처음이 아니면 잘린 첫 줄을 버림
function tail(path, size) {
  const fd = openSync(path, 'r');
  try {
    const total = fstatSync(fd).size;
    const start = Math.max(0, total - size);
    const buf = Buffer.alloc(total - start);
    readSync(fd, buf, 0, buf.length, start);
    let text = buf.toString('utf8');
    if (start > 0) text = text.slice(text.indexOf('\n') + 1);
    return { text, whole: start === 0 };
  } finally {
    closeSync(fd);
  }
}

// 파일의 from~to 바이트에서 마지막 사용자 요청을 뒤에서부터 찾음. end는 다 쓰인 마지막 줄의 끝(쓰는 중인 줄은 다음에 읽음)
function findRequest(path, from, to, chunk) {
  const fd = openSync(path, 'r');
  try {
    let done = null;
    let stop = to;
    let size = chunk;
    while (stop > from) {
      const start = Math.max(from, stop - size);
      const buf = Buffer.alloc(stop - start);
      readSync(fd, buf, 0, buf.length, start);
      // 앞이 잘린 첫 줄은 다음 조각에서 읽음. 조각보다 긴 줄(화면 캡처)이면 조각을 늘려 다시 읽음
      const cut = start > from ? buf.indexOf(10) + 1 : 0;
      const last = done == null ? buf.lastIndexOf(10) + 1 : buf.length;
      if ((start > from && cut === 0) || (last === 0 && start > from)) { size *= 2; continue; }
      done ??= start + last;
      const at = last > cut ? lastRequestAt(buf.toString('utf8', cut, last)) : null;
      if (at != null) return { at, end: done };
      if (start === from) break;
      if (start + cut === stop) { size *= 2; continue; }
      stop = start + cut;
    }
    return { at: null, end: done ?? from };
  } finally {
    closeSync(fd);
  }
}
