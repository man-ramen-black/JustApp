// Pure fleet logic: no Orca, no Node APIs. The worker feeds it host answers and events;
// the panel renders what snapshot() returns. Kept pure so tests can drive it directly.

export const CALLSIGNS = [
  'FIDO', 'GUIDO', 'EECOM', 'INCO', 'GNC', 'RETRO', 'CAPCOM', 'SURGEON',
  'TELMU', 'BOOSTER', 'FAO', 'PAO', 'EGIL', 'NETWORK', 'PROCEDURES', 'CONTROL'
];

// Plain words for each status (the default). Mission mode shows the codes themselves.
export const PLAIN_STATUS = { GO: '작업 중', HOLD: '응답 필요', 'NO-GO': '실패', DONE: '완료', IDLE: '대기' };
export const statusWord = (status, mission = false) => (mission ? status : PLAIN_STATUS[status] ?? status);

const TRACE_LEN = 24;
const COMMS_LEN = 60;

// Orca agent state (+ outcome when done) → mission status.
export function missionStatus(state, outcome) {
  if (state === 'working') return 'GO';
  if (state === 'blocked' || state === 'waiting') return 'HOLD';
  if (state === 'done' && outcome === 'failure') return 'NO-GO';
  if (state === 'done') return 'DONE';
  return 'IDLE';
}

const ACTIVITY = { GO: 1, HOLD: 0.45, 'NO-GO': 0.1, DONE: 0.05, IDLE: 0 };

// 한국어 사본: 에이전트 도구 호출(agent.tool.before/after 훅)을 카드의 처리 내용 한 줄로 바꿈
const TOOL_STEPS = 30;
const TOOL_WORD = {
  Bash: '명령', Read: '읽기', Edit: '수정', MultiEdit: '수정', Write: '쓰기', NotebookEdit: '노트북 수정',
  Grep: '검색', Glob: '파일 찾기', Agent: '서브에이전트', Task: '서브에이전트', Skill: '스킬',
  WebFetch: '웹 읽기', WebSearch: '웹 검색', ToolSearch: '도구 찾기', TodoWrite: '할 일 정리', Monitor: '모니터'
};
const baseName = (p) => String(p).split(/[\\/]/).filter(Boolean).pop() || String(p);
export function describeTool(tool, input) {
  const name = String(tool || '도구');
  const i = input && typeof input === 'object' ? input : {};
  const word = TOOL_WORD[name] || (name.startsWith('mcp__') ? name.split('__').slice(-1)[0] : name);
  let what = '';
  if (name === 'Bash' || name === 'Monitor') what = i.description || i.command || '';
  else if (i.file_path || i.notebook_path || i.path) what = baseName(i.file_path || i.notebook_path || i.path);
  else if (name === 'Grep' || name === 'Glob') what = i.pattern || '';
  else if (name === 'Agent' || name === 'Task') what = i.description || '';
  else if (name === 'Skill') what = i.skill || '';
  else if (name === 'WebFetch') { try { what = new URL(i.url).host; } catch { what = ''; } }
  else if (name === 'WebSearch') what = i.query || '';
  what = String(what).replace(/\s+/g, ' ').trim().slice(0, 120);
  return what ? `${word} · ${what}` : word;
}

// 한국어 사본: Orca가 오케스트레이션 워커 터미널 탭에 붙이는 자동 제목(worker-task_<작업 id 뒷부분>)의 작업 id
const WORKER_TAB = /^worker-task_([0-9a-f]+)$/i;
export function workerTaskId(title) {
  const m = WORKER_TAB.exec(String(title ?? ''));
  return m ? `task_${m[1]}` : null;
}

// 한국어 사본: 네트워크 보기에서 도구 호출이 이어질 노드(종류와 이름)
export function toolNode(tool, input) {
  const name = String(tool || '도구');
  const i = input && typeof input === 'object' ? input : {};
  if (['Bash', 'BashOutput', 'KillShell', 'KillBash', 'Monitor'].includes(name)) return { cat: 'shell', label: '셸' };
  if (['Read', 'Edit', 'MultiEdit', 'Write', 'NotebookEdit', 'Glob'].includes(name)) return { cat: 'file', label: '파일' };
  if (name === 'Grep') return { cat: 'search', label: '코드 검색' };
  if (name === 'Skill') return { cat: 'skill', label: `스킬 · ${String(i.skill || '').slice(0, 40)}` };
  if (name === 'Agent' || name === 'Task') return { cat: 'agent', label: `서브에이전트 · ${String(i.description || i.subagent_type || '').slice(0, 40)}` };
  if (name === 'WebFetch' || name === 'WebSearch') return { cat: 'web', label: '웹' };
  if (name.startsWith('mcp__')) return { cat: 'mcp', label: `MCP · ${name.split('__')[1] || ''}` };
  return { cat: 'tool', label: name };
}

// 한국어 사본: 백그라운드로 띄운 작업(끝난 도구 호출의 결과로 앎)의 id와 종류. Orca가 턴을 붙잡는 백그라운드 작업을
// 고르는 방식과 같음(비동기 서브에이전트는 isAsync·agentId, 셸은 backgroundTaskId, Monitor는 taskId)
export function backgroundTask(tool, output) {
  const o = output && typeof output === 'object' && !Array.isArray(output) ? output : null;
  if (!o) return null;
  if (o.isAsync === true && typeof o.agentId === 'string' && o.agentId.trim()) return { id: o.agentId.trim(), kind: 'agent' };
  const id = o.backgroundTaskId ?? (tool === 'Monitor' ? o.taskId : undefined);
  return typeof id === 'string' && id.trim() ? { id: id.trim(), kind: tool === 'Monitor' ? 'monitor' : 'shell' } : null;
}
// Orca 화면의 백그라운드 작업 이름과 같은 낱말
const BG_WORD = { shell: '백그라운드 명령', monitor: '백그라운드 모니터', agent: '백그라운드 에이전트' };
const BG_MAX = 8;
// 백그라운드 작업을 멈추는 도구와 그 입력의 id 필드
const BG_STOP = { TaskStop: ['task_id', 'shell_id'], KillShell: ['shell_id'], KillBash: ['shell_id'] };

export function createFleet({ now = () => Date.now() } = {}) {
  const consoles = new Map(); // key -> console
  const callsigns = new Map(); // key -> callsign, stable for the worker's life
  const workspaces = new Map(); // id -> { name, branch, project }
  const tokensBySession = new Map(); // sessionId -> totalTokens
  const sessionsToday = []; // { agent, totalTokens }
  const comms = [];
  const startedAt = now();

  function keyOf(a) {
    return a.terminalId || a.paneKey || a.sessionId || null;
  }

  function callsignFor(key) {
    if (!callsigns.has(key)) {
      const n = callsigns.size;
      const base = CALLSIGNS[n % CALLSIGNS.length];
      callsigns.set(key, n < CALLSIGNS.length ? base : `${base}-${Math.floor(n / CALLSIGNS.length) + 1}`);
    }
    return callsigns.get(key);
  }

  // 한국어 사본: 자동 워커 제목 대신 보일 작업 제목. agents.list의 task, 없으면 워커가 CLI로 찾은 제목
  // 작업 제목을 아직 모르면 null로 두어 이름이 워크스페이스·에이전트 종류로 넘어감
  const taskTitles = new Map(); // 오케스트레이션 작업 id → 작업 제목
  function titleOf(c) {
    const id = workerTaskId(c.title);
    return id ? c.task || taskTitles.get(id) || null : c.title;
  }
  // 제목을 모르는 워커 작업 id 목록
  function unknownTasks() {
    const out = new Set();
    for (const c of consoles.values()) {
      const id = workerTaskId(c.title);
      if (id && !c.task && !taskTitles.has(id)) out.add(id);
    }
    return [...out];
  }
  // CLI task-list의 { id, title } 목록을 보관. 바뀐 제목이 있으면 true
  function setTaskTitles(tasks) {
    let changed = false;
    for (const t of tasks ?? []) {
      if (!t?.id || !t.title || taskTitles.get(t.id) === String(t.title)) continue;
      taskTitles.set(t.id, String(t.title));
      changed = true;
    }
    if (taskTitles.size > 500) for (const k of [...taskTitles.keys()].slice(0, taskTitles.size - 500)) taskTitles.delete(k);
    return changed;
  }

  // Name a person recognises: the workspace, else the agent kind.
  // 한국어 사본: 한 워크스페이스에 세션이 여럿이면 이름이 모두 같아지므로 탭 제목을 먼저 씀
  function nameOf(c) {
    const ws = c.workspaceId ? workspaces.get(c.workspaceId) : null;
    return titleOf(c) || ws?.name || ws?.project || c.agent || 'agent';
  }

  // Each entry carries both wordings; the panel picks one by mode.
  function log(c, from) {
    comms.unshift({ t: now(), who: c.callsign, name: nameOf(c), status: c.status, msg: describe(c, from), text: plainText(c, from) });
    if (comms.length > COMMS_LEN) comms.length = COMMS_LEN;
  }

  // Merge one agent record (from agents.list or an agent.status.changed event).
  // Returns { console, changed, from } so the worker can decide on notifications.
  function upsert(a, workspaceId) {
    const key = keyOf(a);
    if (!key) return null;
    const prev = consoles.get(key);
    const before = prev?.state ?? null; // prev와 아래 c는 같은 객체라 c.state를 바꾸기 전에 따로 둠
    const outcome = a.mainAgent?.outcome ?? a.outcome ?? prev?.outcome ?? null;
    const status = missionStatus(a.state, a.state === 'done' ? outcome : null);
    const c = prev ?? {
      key,
      callsign: callsignFor(key),
      trace: [],
      firstSeenAt: now()
    };
    c.terminalId = a.terminalId ?? c.terminalId ?? null;
    c.paneKey = a.paneKey ?? c.paneKey ?? null;
    // Status events can carry an id that is not a workspace.list id; keep a known one rather than lose the name.
    const candidate = workspaceId ?? a.workspaceListId ?? a.workspaceId ?? null;
    if (candidate && (workspaces.has(candidate) || !c.workspaceId || !workspaces.has(c.workspaceId))) c.workspaceId = candidate;
    c.title = a.title ?? c.title ?? null;
    c.agent = a.agent ?? c.agent ?? null;
    c.sessionId = a.sessionId ?? c.sessionId ?? null;
    c.task = a.task?.title ?? c.task ?? null;
    // 한국어 사본: 카드에 보여 줄 에이전트의 마지막 응답
    c.last = a.lastAssistantMessage ?? a.mainAgent?.lastAssistantMessage ?? c.last ?? null;
    // 한국어 사본: 본 에이전트 상태. 전체 상태가 작업 중인데 본 에이전트가 끝났으면 백그라운드 작업이 턴을 붙잡고 있는 것
    // (agents.list에는 본 에이전트 상태가 없어, 상태 이벤트가 준 값을 전체 상태가 바뀔 때까지 유지)
    const main = a.mainAgent?.state ?? (prev && prev.state === a.state ? prev.mainState : null);
    // 본 에이전트 상태의 출처. 상태 이벤트가 준 값이 있으면 대화 기록으로 짐작한 값보다 앞섬
    c.mainFrom = a.mainAgent?.state ? 'event' : prev && prev.state === a.state ? prev.mainFrom ?? null : null;
    // 붙잡힌 턴에서 본 에이전트가 다시 깨어나면(백그라운드 작업이 끝났다는 알림이나 새 입력) 그 전에 띄운 작업은 끝났는지 알 수 없음
    // (어느 작업이 끝났는지는 플러그인 API로 오지 않음)
    if (prev?.heldSince != null && a.state === 'working' && main && main !== 'done') for (const b of c.bg?.values() ?? []) b.unsure = true;
    c.mainState = main ?? null;
    c.heldSince = a.state === 'working' && main === 'done'
      ? (a.mainAgent?.state === 'done' ? a.mainAgent.stateStartedAt : null) ?? prev?.heldSince ?? now()
      : null;
    // 전체 상태가 끝나면 턴을 붙잡던 백그라운드 작업도 모두 끝난 것
    if (a.state === 'done') c.bg = null;
    c.state = a.state;
    c.outcome = a.state === 'done' ? outcome : null;
    c.stateStartedAt = a.mainAgent?.stateStartedAt ?? a.stateStartedAt ?? (prev && before === a.state ? prev.stateStartedAt : now());
    // 한국어 사본: 총 진행 시간의 끝. 전체 상태가 완료가 된 시각이라 agents.list의 값을 쓰고, 상태 이벤트에는 본 에이전트의 시각만 있어
    // (백그라운드 작업을 기다렸으면 그보다 이름) 완료를 처음 받은 시각을 씀
    c.endedAt = a.state !== 'done' ? null
      : (a.mainAgent ? null : a.stateStartedAt) ?? (before === 'done' ? prev.endedAt : null) ?? a.receivedAt ?? now();
    // 대화 기록에서 사용자 요청을 읽지 못하는 세션(Codex 등)의 총 진행 시간 시작. 완료에서 다시 작업을 시작하면 새로 셈
    if (a.state !== 'done' && (!prev || before === 'done')) c.workAt = a.mainAgent?.stateStartedAt ?? a.stateStartedAt ?? now();
    const from = prev?.status ?? null;
    c.status = status;
    consoles.set(key, c);
    const changed = from !== status;
    if (changed) log(c, from);
    return { console: c, changed, from };
  }

  function describe(c, from) {
    const what = titleOf(c) || c.agent || 'agent';
    switch (c.status) {
      case 'GO': return from ? `back on loop: ${what}` : `on loop: ${what}`;
      case 'HOLD': return `holding, needs Flight: ${what}`;
      case 'NO-GO': return `failed: ${what}`;
      case 'DONE': return `complete: ${what}`;
      default: return `idle: ${what}`;
    }
  }

  // 한국어 사본: 활동 기록의 이름 칸이 이미 탭 제목이라 상태만 씀
  function plainText(c, from) {
    switch (c.status) {
      case 'GO': return from ? '다시 작업 시작' : '작업 시작';
      case 'HOLD': return '응답 필요';
      case 'NO-GO': return '실패';
      case 'DONE': return '완료';
      default: return '대기';
    }
  }

  // Replace the agents of one workspace with a fresh agents.list answer; agents that
  // vanished from it are dropped.
  function syncWorkspace(workspaceId, agents) {
    const seen = new Set();
    for (const a of agents) {
      const r = upsert(a, workspaceId);
      if (r) seen.add(r.console.key);
    }
    for (const [key, c] of consoles) {
      if (c.workspaceId === workspaceId && !seen.has(key)) consoles.delete(key);
    }
    return seen;
  }

  // 한국어 사본: 모든 작업 공간을 다 읽은 갱신에서 agents.list가 돌려주지 않은 세션을 지움(since 뒤에 상태 이벤트로 처음 본 세션은 남김).
  // syncWorkspace는 그 작업 공간 id로 기록된 세션만 지우므로, 마지막 터미널이 닫혀 agents.list를 부르지 않는 작업 공간의 세션과
  // workspace.list에 없는 id로 기록된 세션(상태 이벤트의 workspaceId)은 탭을 닫아도 남음
  function retain(keys, since) {
    for (const [key, c] of consoles) if (!keys.has(key) && c.firstSeenAt < since) consoles.delete(key);
  }

  // New workspace list. Agents in a workspace that has gone (removed, or ABORTed) are dropped.
  function setWorkspaces(list) {
    const next = new Set(list.map((w) => w.id));
    const gone = new Set([...workspaces.keys()].filter((id) => !next.has(id)));
    workspaces.clear();
    for (const w of list) workspaces.set(w.id, { name: w.name, branch: w.branch, project: w.project ?? null });
    for (const [key, c] of consoles) if (c.workspaceId && gone.has(c.workspaceId)) consoles.delete(key);
  }

  // Drop agents by terminal id (ABORT stopped them).
  function forget(terminalIds) {
    const ids = new Set(terminalIds.filter(Boolean));
    for (const [key, c] of consoles) if (ids.has(c.terminalId) || ids.has(key)) consoles.delete(key);
  }

  function setSessions(sessions) {
    tokensBySession.clear();
    sessionsToday.length = 0;
    const midnight = new Date(now());
    midnight.setHours(0, 0, 0, 0);
    for (const s of sessions) {
      tokensBySession.set(s.sessionId, s.totalTokens || 0);
      if (s.updatedAt >= midnight.getTime()) sessionsToday.push({ agent: s.agent, totalTokens: s.totalTokens || 0 });
    }
  }

  // One sample per poll, so every console has a duty trace even with no events.
  function sample() {
    for (const c of consoles.values()) {
      c.trace.push(ACTIVITY[c.status] ?? 0);
      if (c.trace.length > TRACE_LEN) c.trace.shift();
    }
  }

  // 한국어 사본: 총 진행 시간. 마지막 사용자 요청부터 지금(완료·실패면 끝난 때)까지이고, 상태가 오가거나 자동 입력으로 턴이 새로 시작돼도 이어서 셈.
  // 시작을 모르거나 끝난 뒤 들어온 요청이 아직 상태에 반영되지 않았으면 null
  function totalMs(c, t) {
    const start = c.requestAt ?? c.workAt;
    const end = c.state === 'done' ? c.endedAt : t;
    return start == null || end == null || (c.state === 'done' && end < start) ? null : Math.max(0, end - start);
  }

  function snapshot() {
    const t = now();
    const list = [...consoles.values()].map((c) => {
      const ws = c.workspaceId ? workspaces.get(c.workspaceId) : null;
      return {
        key: c.key,
        callsign: c.callsign,
        status: c.status,
        state: c.state,
        terminalId: c.terminalId,
        title: titleOf(c),
        tabTitle: c.title,
        agent: c.agent,
        task: c.task,
        last: c.last ? String(c.last).slice(-600) : null,
        steps: (c.steps ?? []).map(({ t, text, running, cat, node, end, bgId }) => ({ t, text, running, cat, node, end, ...(bgId ? { bgId } : {}) })),
        // 한국어 사본: 백그라운드 작업이 턴을 붙잡고 있는지(held)와 그 시간, 이 워커가 시작부터 본 백그라운드 작업
        held: c.heldSince != null,
        heldMs: c.heldSince != null ? Math.max(0, t - c.heldSince) : null,
        bg: c.bg ? [...c.bg.values()].map(({ id, t, text, kind, cat, node, unsure }) => ({ id, t, text, kind, cat, node, ...(unsure ? { unsure } : {}) })) : [],
        paneKey: c.paneKey ?? null,
        workspace: ws?.name ?? null,
        project: ws?.project ?? null,
        // 한국어 사본: Claude 세션은 대화 기록의 마지막 작업 폴더 브랜치(워크트리로 옮겨 간 세션은 그 브랜치), 없으면 작업 공간 브랜치
        branch: c.location?.branch ?? ws?.branch ?? null,
        cwd: c.location?.cwd ?? null,
        tokens: c.sessionId != null ? tokensBySession.get(c.sessionId) ?? null : null,
        inStateMs: Math.max(0, t - (c.stateStartedAt || t)),
        totalMs: totalMs(c, t),
        trace: c.trace.slice()
      };
    });
    const order = { HOLD: 0, 'NO-GO': 1, GO: 2, DONE: 3, IDLE: 4 };
    // 한국어 사본: 사람을 기다리는 상태(응답 필요·실패·완료)는 그 상태로 오래 있었던 것부터 위에 둠.
    // 작업 중·대기는 상태 시작 시각이 턴마다 바뀌어 순서가 흔들리므로 호출 부호순 그대로 둠.
    const waitsLongest = new Set(['HOLD', 'NO-GO', 'DONE']);
    list.sort((a, b) => order[a.status] - order[b.status]
      || (waitsLongest.has(a.status) ? b.inStateMs - a.inStateMs : 0)
      || a.callsign.localeCompare(b.callsign));
    const counts = { GO: 0, HOLD: 0, 'NO-GO': 0, DONE: 0, IDLE: 0 };
    for (const c of list) counts[c.status]++;
    const fuel = {};
    for (const s of sessionsToday) fuel[s.agent || 'other'] = (fuel[s.agent || 'other'] || 0) + s.totalTokens;
    return {
      at: t,
      elapsedMs: t - startedAt,
      counts,
      consoles: list,
      queue: list.filter((c) => c.status === 'HOLD' || c.status === 'NO-GO'),
      comms: comms.slice(0, 30),
      fuel: Object.entries(fuel).map(([agent, tokens]) => ({ agent, tokens })).sort((a, b) => b.tokens - a.tokens)
    };
  }

  // 한국어 사본: 도구 호출 한 건을 그 터미널 카드의 처리 내용에 더함. 카드가 없으면 false
  function toolStep(ev, phase) {
    if (!ev?.terminalId) return false;
    let c = null;
    for (const x of consoles.values()) if (x.terminalId === ev.terminalId) { c = x; break; }
    if (!c) return false;
    const steps = (c.steps ??= []);
    const open = ev.callId ? steps.find((x) => x.callId === ev.callId) : null;
    const bg = phase === 'after' ? background(c, ev) : null;
    if (phase === 'after' && open) { open.running = false; open.end = now(); if (bg) open.bgId = bg; return true; }
    // callId가 없으면 같은 도구의 열린 호출을 닫음. 서브에이전트처럼 동시에 도는 호출은 callId로만 닫힘
    // 끝 이벤트는 열린 호출을 닫는 것으로 끝내 같은 호출이 두 줄로 남지 않게 함(시작을 못 받은 끝 이벤트만 한 줄 더함)
    if (!ev.callId) {
      let closed = false;
      for (const x of steps) if (x.running && x.tool === ev.tool) { x.running = false; x.end = now(); closed = true; if (bg) x.bgId = bg; }
      if (phase === 'after' && closed) return true;
    }
    const node = toolNode(ev.tool, ev.input);
    steps.push({ t: now(), text: describeTool(ev.tool, ev.input), tool: ev.tool ?? null, cat: node.cat, node: node.label, callId: ev.callId ?? null, running: phase === 'before', end: phase === 'before' ? null : now(), ...(bg ? { bgId: bg } : {}) });
    if (steps.length > TOOL_STEPS) steps.splice(0, steps.length - TOOL_STEPS);
    return true;
  }

  // 한국어 사본: 끝난 도구 호출이 백그라운드 작업을 띄웠으면 기록하고(그 id를 돌려줌), 멈추는 호출이면 그 작업을 지움
  function background(c, ev) {
    const i = ev.input && typeof ev.input === 'object' ? ev.input : {};
    for (const f of BG_STOP[ev.tool] ?? []) if (typeof i[f] === 'string') c.bg?.delete(i[f].trim());
    const task = backgroundTask(ev.tool, ev.output);
    if (!task) return null;
    addBackground(c, task, ev.tool, ev.input, now());
    return task.id;
  }

  function addBackground(c, task, tool, input, t) {
    const what = describeTool(tool, input).split(' · ').slice(1).join(' · ');
    const node = toolNode(tool, input);
    const bg = (c.bg ??= new Map());
    bg.delete(task.id);
    bg.set(task.id, { id: task.id, t, kind: task.kind, text: what ? `${BG_WORD[task.kind]} · ${what}` : BG_WORD[task.kind], cat: node.cat, node: node.label });
    while (bg.size > BG_MAX) bg.delete(bg.keys().next().value);
  }

  // 한국어 사본: 대화 기록을 읽을 세션. 처음 본 세션(또는 같은 터미널에서 새로 시작한 세션)은 처리 내용까지(first),
  // 작업 중인 세션은 붙잡힌 턴이거나, 끝났는지 모르는 작업이 있거나, 상태 이벤트를 아직 못 받았으면 갱신마다 대조.
  // 붙잡힌 턴은 세션마다 한 번 파일 전체에서 오래 도는 백그라운드 명령을 찾음(deep)
  function historyTargets({ deep = false } = {}) {
    const out = [];
    for (const c of consoles.values()) {
      if (c.agent !== 'claude' || !c.sessionId) continue;
      if (deep) { if (c.state === 'working' && c.heldSince != null && c.deepOf !== c.sessionId) out.push({ key: c.key, sessionId: c.sessionId, first: false, deep: true }); continue; }
      const first = c.historyOf !== c.sessionId;
      const check = c.state === 'working' && (c.heldSince != null || c.mainFrom !== 'event' || [...(c.bg?.values() ?? [])].some((b) => b.unsure));
      if (first || check) out.push({ key: c.key, sessionId: c.sessionId, first });
    }
    return out;
  }

  // 한국어 사본: 대화 기록을 읽을 수 있는 Claude 세션 목록(작업 폴더·브랜치와 마지막 사용자 요청을 갱신마다 읽음)
  function locationTargets() {
    return [...consoles.values()].filter((c) => c.agent === 'claude' && c.sessionId).map((c) => ({ key: c.key, sessionId: c.sessionId }));
  }

  function setLocation(key, loc) {
    const c = consoles.get(key);
    if (c) c.location = loc ?? null;
  }

  // 대화 기록에서 읽은 마지막 사용자 요청 시각
  function setRequest(key, at) {
    const c = consoles.get(key);
    if (c) c.requestAt = at ?? null;
  }

  // 한국어 사본: 대화 기록에서 읽은 도구 호출과 백그라운드 작업을 반영. first면 훅으로 받은 줄 앞에 지난 호출을 채움
  // (같은 호출은 callId로 한 번만). 끝 알림이 들어온 작업은 지우고, 기록상 아직 도는 작업은 확인된 진행 중으로 둠
  function loadHistory(key, h, { first = false } = {}) {
    const c = consoles.get(key);
    if (!c) return false;
    // 기록 파일을 아직 못 찾았으면 다음 갱신에 다시 찾음
    if (!h) return false;
    if (first) c.historyOf = c.sessionId;
    if (h.deep) c.deepOf = c.sessionId;
    let changed = false;
    const working = c.state === 'working';
    // 상태 이벤트를 아직 못 받은 세션은 대화 기록의 턴 끝 표시로 본 에이전트가 끝났는지 짐작
    if (working && c.mainFrom !== 'event') {
      const held = h.mainDone ? h.turnEndAt ?? now() : null;
      if ((held != null) !== (c.heldSince != null)) changed = true;
      c.mainState = h.mainDone ? 'done' : 'working';
      c.mainFrom = 'transcript';
      c.heldSince = held != null ? c.heldSince ?? held : null;
    }
    if (first) {
      const steps = (c.steps ??= []);
      const have = new Set(steps.map((x) => x.callId).filter(Boolean));
      for (const x of h.calls) {
        if (have.has(x.callId)) continue;
        const node = toolNode(x.tool, x.input);
        // 결과가 아직 없는 호출은 세션이 작업 중일 때만 진행 중으로 봄
        const running = x.end == null && working;
        steps.push({ t: x.t, text: describeTool(x.tool, x.input), tool: x.tool, cat: node.cat, node: node.label, callId: x.callId, running, end: running ? null : x.end ?? x.t, ...(x.bgId ? { bgId: x.bgId } : {}) });
        changed = true;
      }
      steps.sort((a, b) => a.t - b.t);
      if (steps.length > TOOL_STEPS) steps.splice(0, steps.length - TOOL_STEPS);
    }
    for (const id of h.ended) if (c.bg?.delete(id)) changed = true;
    if (working) {
      for (const task of h.launched) {
        if (h.ended.has(task.id)) continue;
        const b = c.bg?.get(task.id);
        if (b) { if (b.unsure) { b.unsure = false; changed = true; } } else { addBackground(c, task, task.tool, task.input, task.t ?? now()); changed = true; }
      }
    }
    return changed;
  }

  function displayName(key) {
    const c = consoles.get(key);
    return c ? nameOf(c) : 'agent';
  }

  return { upsert, syncWorkspace, retain, setWorkspaces, setSessions, sample, snapshot, forget, displayName, toolStep, titleOf, unknownTasks, setTaskTitles, historyTargets, loadHistory, locationTargets, setLocation, setRequest };
}

export function statusBarText(counts, { mission = false } = {}) {
  const w = (k) => statusWord(k, mission);
  const parts = [`${w('GO')} ${counts.GO}`];
  if (counts.HOLD) parts.push(`${w('HOLD')} ${counts.HOLD}`);
  if (counts['NO-GO']) parts.push(`${w('NO-GO')} ${counts['NO-GO']}`);
  const tone = counts['NO-GO'] ? 'danger' : counts.HOLD ? 'warning' : counts.GO ? 'success' : 'neutral';
  return { text: parts.join(' · '), tone };
}
