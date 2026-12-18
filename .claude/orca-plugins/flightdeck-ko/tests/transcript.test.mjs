// 한국어 사본: Claude Code 대화 기록 읽기(transcript.mjs)와 그 결과를 카드에 반영하는 동작
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, writeFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { parseTranscript, createHistory, scanLaunches, lastLocation } from '../src/transcript.mjs';
import { createFleet } from '../src/fleet.mjs';
import { startWorker } from '../src/worker.mjs';

const SID = '0f3b2c1d-1111-4222-8333-944455556666';
const iso = (ms) => new Date(ms).toISOString();
const use = (t, id, name, input) => JSON.stringify({ type: 'assistant', timestamp: iso(t), message: { role: 'assistant', content: [{ type: 'tool_use', id, name, input }] } });
const result = (t, id, toolUseResult) => JSON.stringify({ type: 'user', timestamp: iso(t), message: { role: 'user', content: [{ type: 'tool_result', tool_use_id: id, content: 'ok' }] }, ...(toolUseResult ? { toolUseResult } : {}) });
const notify = (t, taskId) => JSON.stringify({ type: 'user', timestamp: iso(t), message: { role: 'user', content: `<task-notification>\n<task-id>${taskId}</task-id>\n<status>completed</status>\n</task-notification>` } });

const LINES = [
  use(1_000, 'u1', 'Bash', { description: '알림 집계', command: 'python3 x.py', run_in_background: true }),
  result(1_100, 'u1', { stdout: '', backgroundTaskId: 'b1' }),
  use(2_000, 'u2', 'Bash', { description: '두 번째 집계', run_in_background: true }),
  result(2_100, 'u2', { stdout: '', backgroundTaskId: 'b2' }),
  use(3_000, 'u3', 'Read', { file_path: '/a/b/worker.mjs' }),
  result(3_100, 'u3', { type: 'text' }),
  notify(4_000, 'b2'),
  use(5_000, 'u4', 'Agent', { description: '문서 대조', run_in_background: true }),
  result(5_100, 'u4', { isAsync: true, agentId: 'ag1' }),
  use(6_000, 'u5', 'TaskStop', { task_id: 'ag1' }),
  result(6_100, 'u5', { success: true }),
  JSON.stringify({ type: 'api-request-blob', message: { content: [{ type: 'tool_use', id: 'x', name: 'Bash', input: {} }] } }),
  use(7_000, 'u6', 'Bash', { description: '지금 도는 명령' })
];

test('parseTranscript reads tool calls, background launches, and the tasks that ended or were stopped', () => {
  const r = parseTranscript('{"type":"assistant","timestamp":"잘린 줄\n' + LINES.join('\n') + '\n');
  assert.deepEqual(r.calls.map((c) => [c.callId, c.tool, c.t, c.end, c.bgId ?? null]), [
    ['u1', 'Bash', 1_000, 1_100, 'b1'],
    ['u2', 'Bash', 2_000, 2_100, 'b2'],
    ['u3', 'Read', 3_000, 3_100, null],
    ['u4', 'Agent', 5_000, 5_100, 'ag1'],
    ['u5', 'TaskStop', 6_000, 6_100, null],
    ['u6', 'Bash', 7_000, null, null]
  ]);
  assert.deepEqual(r.launched.map((x) => [x.id, x.kind, x.t]), [['b1', 'shell', 1_000], ['b2', 'shell', 2_000], ['ag1', 'agent', 5_000]]);
  assert.deepEqual([...r.ended].sort(), ['ag1', 'b2']);
});

test('createHistory finds a session file under projects and reads more of the tail until enough calls are seen', () => {
  const root = mkdtempSync(join(tmpdir(), 'fd-hist-'));
  try {
    mkdirSync(join(root, 'projects', '-Users-x-repo'), { recursive: true });
    const filler = JSON.stringify({ type: 'system', content: 'x'.repeat(200) });
    const body = [...LINES.slice(0, 6), ...Array(20).fill(filler), ...LINES.slice(6)].join('\n') + '\n';
    writeFileSync(join(root, 'projects', '-Users-x-repo', `${SID}.jsonl`), body);
    const h = createHistory({ roots: [root], tailStart: 512, tailMax: 1 << 20 });
    assert.equal(h.read('not-a-session-id'), null, 'only session ids are looked up');
    assert.equal(h.read('0f3b2c1d-0000-4000-8000-000000000000'), null);
    const full = h.read(SID);
    assert.equal(full.total, 6, 'grew the read until the whole file was in');
    const quick = h.read(SID, { minCalls: 0 });
    assert.ok(quick.total < 6, 'minCalls 0 reads only the first tail');
    assert.equal(quick.calls.at(-1).callId, 'u6', 'the newest call is in the first tail');
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test('loadHistory fills past calls before hook calls once, and keeps background tasks the transcript still runs', () => {
  let t = 10_000;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', state: 'working', agent: 'claude', sessionId: SID, mainAgent: { state: 'working', stateStartedAt: 1 } }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '지금 도는 명령' }, callId: 'u6' }, 'before');
  f.toolStep({ terminalId: 'a', tool: 'Grep', input: { pattern: 'foo' }, callId: 'g1' }, 'before');
  assert.deepEqual(f.historyTargets(), [{ key: 'a', sessionId: SID, first: true }]);

  const h = parseTranscript(LINES.join('\n'));
  assert.equal(f.loadHistory('a', h, { first: true }), true);
  let c = f.snapshot().consoles[0];
  assert.deepEqual(c.steps.map((s) => [s.text, s.running, s.bgId ?? null]), [
    ['명령 · 알림 집계', false, 'b1'],
    ['명령 · 두 번째 집계', false, 'b2'],
    ['읽기 · worker.mjs', false, null],
    ['서브에이전트 · 문서 대조', false, 'ag1'],
    ['TaskStop', false, null],
    ['명령 · 지금 도는 명령', true, null],
    ['검색 · foo', true, null]
  ], 'the hook call u6 is not doubled');
  assert.deepEqual(c.bg.map((b) => b.id), ['b1'], 'b2 ended, ag1 was stopped');
  assert.deepEqual(f.historyTargets(), [], 'loaded once while the main agent works');

  // 붙잡힌 턴에서는 갱신마다 대조: 끝 알림이 들어온 작업은 지움
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', stateStartedAt: 9_000 } }, 'w1');
  assert.deepEqual(f.historyTargets(), [{ key: 'a', sessionId: SID, first: false }]);
  assert.deepEqual(f.historyTargets({ deep: true }), [{ key: 'a', sessionId: SID, first: false, deep: true }]);
  f.loadHistory('a', parseTranscript([...LINES, notify(8_000, 'b1')].join('\n')));
  c = f.snapshot().consoles[0];
  assert.deepEqual(c.bg, []);
  assert.equal(c.steps.length, 7, 'a check does not add steps again');
});

test('a background task marked unsure after a wake-up is confirmed again when the transcript still runs it', () => {
  const f = createFleet({ now: () => 10_000 });
  f.upsert({ terminalId: 'a', state: 'working', agent: 'claude', sessionId: SID, mainAgent: { state: 'working', stateStartedAt: 1 } }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '알림 집계' }, callId: 'u1', output: { backgroundTaskId: 'b1' } }, 'after');
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', stateStartedAt: 2 } }, 'w1');
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'working', stateStartedAt: 3 } }, 'w1');
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', stateStartedAt: 4 } }, 'w1');
  assert.equal(f.snapshot().consoles[0].bg[0].unsure, true);
  f.loadHistory('a', parseTranscript(LINES.slice(0, 2).join('\n')), { first: true });
  assert.equal(f.snapshot().consoles[0].bg[0].unsure, undefined);
});

test('the worker reads the transcript of a claude session on its first poll', async () => {
  const reads = [];
  const history = { read: (id, o) => { reads.push([id, o]); return parseTranscript(LINES.join('\n')); } };
  const posts = [];
  const orca = {
    api: { major: 1, minor: 10 },
    log: () => {},
    host: {
      has: () => true,
      call: async (name) => ({
        'settings.get': { settings: { notify: false } },
        'workspace.list': { workspaces: [{ id: 'w1', name: 'repo', branch: 'main', status: { state: 'active', terminalCount: 1 } }], truncated: false },
        'agents.list': { agents: [{ terminalId: 't1', title: 'x', agent: 'claude', state: 'working', stateStartedAt: Date.now(), sessionId: SID }] },
        'agent.listSessions': { sessions: [], truncated: false }
      })[name] ?? null
    },
    panels: { handle: () => {}, post: (n, p) => posts.push([n, p]) },
    events: { on: () => ({ dispose() {} }) }
  };
  const w = startWorker(orca, { pollMs: 1e9, history });
  try {
    await w.ready;
    assert.deepEqual(reads, [[SID, undefined]]);
    const c = posts.at(-1)[1].consoles[0];
    assert.equal(c.steps.length, 6);
    assert.deepEqual(c.bg.map((b) => b.id), ['b1']);
  } finally {
    w.stop();
  }
});

const turnEnd = (t) => JSON.stringify({ type: 'system', subtype: 'turn_duration', timestamp: iso(t) });
const prompt = (t, text) => JSON.stringify({ type: 'user', timestamp: iso(t), message: { role: 'user', content: text } });

test('parseTranscript tells whether the main agent ended its turn after the last prompt', () => {
  assert.equal(parseTranscript([prompt(1_000, '시작'), turnEnd(2_000)].join('\n')).mainDone, true);
  assert.equal(parseTranscript([prompt(1_000, '시작'), turnEnd(2_000)].join('\n')).turnEndAt, 2_000);
  assert.equal(parseTranscript([turnEnd(2_000), notify(3_000, 'b1')].join('\n')).mainDone, false, 'a task notification starts a new turn');
  assert.equal(parseTranscript([prompt(1_000, '시작')].join('\n')).mainDone, false);
});

test('without a status event the transcript turn end marks a working session held, and an event takes over', () => {
  const f = createFleet({ now: () => 50_000 });
  f.upsert({ terminalId: 'a', state: 'working', agent: 'claude', sessionId: SID }, 'w1');
  f.loadHistory('a', parseTranscript([...LINES.slice(0, 2), prompt(1_500, '집계'), turnEnd(3_000)].join('\n')), { first: true });
  let c = f.snapshot().consoles[0];
  assert.equal(c.held, true);
  assert.equal(c.heldMs, 47_000);
  assert.deepEqual(c.bg.map((b) => b.id), ['b1']);
  // agents.list 기록이 와도 유지
  f.upsert({ terminalId: 'a', state: 'working' }, 'w1');
  assert.equal(f.snapshot().consoles[0].held, true);
  // 상태 이벤트가 오면 그 값이 앞섬
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'working', stateStartedAt: 49_000 } }, 'w1');
  f.loadHistory('a', parseTranscript([prompt(1_000, '시작'), turnEnd(3_000)].join('\n')));
  c = f.snapshot().consoles[0];
  assert.equal(c.held, false);
});

test('scanLaunches finds a background command launched long before the tail, unless it ended or was stopped', () => {
  const text = [
    use(1_000, 'u1', 'Bash', { description: '오래 도는 집계', run_in_background: true }),
    result(1_100, 'u1', { stdout: '', backgroundTaskId: 'old1' }),
    use(1_200, 'u2', 'Bash', { description: '끝난 집계', run_in_background: true }),
    result(1_300, 'u2', { stdout: '', backgroundTaskId: 'old2' }),
    notify(1_400, 'old2'),
    use(1_500, 'u3', 'Bash', { description: '멈춘 집계', run_in_background: true }),
    result(1_600, 'u3', { stdout: '', backgroundTaskId: 'old3' }),
    use(1_700, 'u4', 'TaskStop', { task_id: 'old3' })
  ].join('\n');
  const r = scanLaunches(text);
  assert.deepEqual(r.launched.map((x) => [x.id, x.kind, x.t, x.input.description]), [['old1', 'shell', 1_000, '오래 도는 집계']]);
});

test('a deep read adds a long-running command from the start of a large file', () => {
  const root = mkdtempSync(join(tmpdir(), 'fd-hist-'));
  try {
    mkdirSync(join(root, 'projects', 'p'), { recursive: true });
    const filler = JSON.stringify({ type: 'system', content: 'x'.repeat(200) });
    const body = [use(1_000, 'u1', 'Bash', { description: '오래 도는 집계', run_in_background: true }), result(1_100, 'u1', { stdout: '', backgroundTaskId: 'old1' }), ...Array(40).fill(filler), prompt(5_000, '다음'), turnEnd(6_000)].join('\n') + '\n';
    writeFileSync(join(root, 'projects', 'p', `${SID}.jsonl`), body);
    const h = createHistory({ roots: [root], tailStart: 1024, tailMax: 2048 });
    assert.deepEqual(h.read(SID, { minCalls: 0 }).launched, [], 'the tail alone does not see it');
    const deep = h.read(SID, { minCalls: 0, deep: true });
    assert.equal(deep.deep, true);
    assert.deepEqual(deep.launched.map((x) => x.id), ['old1']);
    assert.equal(deep.mainDone, true);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

const at = (t, cwd, gitBranch) => JSON.stringify({ type: 'user', timestamp: iso(t), cwd, gitBranch, message: { role: 'user', content: 'x' } });

test('lastLocation takes the working folder and branch of the last line that has them', () => {
  const text = [at(1, '/repo', '1.10.1/release'), at(2, '/repo/.claude/worktrees/home', '1.10.1/test/home'), turnEnd(3), '{broken'].join('\n');
  assert.deepEqual(lastLocation(text), { cwd: '/repo/.claude/worktrees/home', branch: '1.10.1/test/home' });
  assert.equal(lastLocation(turnEnd(1)), null);
});

test('createHistory.location reads the tail again only when the file grew, and the worker shows the session branch', async () => {
  const root = mkdtempSync(join(tmpdir(), 'fd-loc-'));
  try {
    mkdirSync(join(root, 'projects', 'p'), { recursive: true });
    const file = join(root, 'projects', 'p', `${SID}.jsonl`);
    writeFileSync(file, [at(1, '/repo', '1.10.1/release'), 'x'.repeat(3000)].join('\n') + '\n');
    const h = createHistory({ roots: [root], tailStart: 512, tailMax: 1 << 20 });
    assert.deepEqual(h.location(SID), { cwd: '/repo', branch: '1.10.1/release' }, 'first read');
    writeFileSync(file, at(2, '/repo/.claude/worktrees/home', '1.10.1/test/home') + '\n', { flag: 'a' });
    assert.equal(h.location(SID).branch, '1.10.1/test/home');

    const posts = [];
    const orca = {
      api: { major: 1, minor: 10 },
      log: () => {},
      host: {
        has: () => true,
        call: async (name) => ({
          'settings.get': { settings: { notify: false } },
          'workspace.list': { workspaces: [{ id: 'w1', name: 'repo', branch: '1.10.1/release', status: { state: 'active', terminalCount: 2 } }], truncated: false },
          'agents.list': { agents: [
            { terminalId: 't1', title: 'claude', agent: 'claude', state: 'working', stateStartedAt: Date.now(), sessionId: SID },
            { terminalId: 't2', title: 'codex', agent: 'codex', state: 'working', stateStartedAt: Date.now() }
          ] },
          'agent.listSessions': { sessions: [], truncated: false }
        })[name] ?? null
      },
      panels: { handle: () => {}, post: (n, p) => posts.push([n, p]) },
      events: { on: () => ({ dispose() {} }) }
    };
    const w = startWorker(orca, { pollMs: 1e9, history: h });
    try {
      await w.ready;
      const byKey = Object.fromEntries(posts.at(-1)[1].consoles.map((c) => [c.key, c]));
      assert.equal(byKey.t1.branch, '1.10.1/test/home', 'claude session: the branch of the folder it works in');
      assert.equal(byKey.t1.cwd, '/repo/.claude/worktrees/home');
      assert.equal(byKey.t2.branch, '1.10.1/release', 'no transcript: the workspace branch');
    } finally {
      w.stop();
    }
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
