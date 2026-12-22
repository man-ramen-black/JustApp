// 한국어 사본: 총 진행 시간. 마지막 사용자 요청부터 지금(완료면 끝난 때)까지이고, 상태가 오가거나 자동 입력으로 턴이 새로 시작돼도 이어짐
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, mkdirSync, readFileSync, writeFileSync, appendFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createHistory, lastRequestAt } from '../src/transcript.mjs';
import { createFleet } from '../src/fleet.mjs';
import { startWorker } from '../src/worker.mjs';

process.env.FLIGHTDECK_DECK_FILE = join(mkdtempSync(join(tmpdir(), 'mc-')), 'deck.json');
process.env.FLIGHTDECK_DECK_CONFIG = join(mkdtempSync(join(tmpdir(), 'mc-')), 'deck.vrx');

const MIN = 60_000;
const T0 = Date.UTC(2026, 11, 22, 1, 0, 0);
const SID = '0f3b2c1d-1111-4222-8333-944455556666';
const line = (min, o) => JSON.stringify({ isSidechain: false, timestamp: new Date(T0 + min * MIN).toISOString(), ...o });
const user = (min, content, o) => line(min, { type: 'user', message: { role: 'user', content }, ...o });
const human = (min, text, o) => user(min, text, { origin: { kind: 'human' }, promptSource: 'typed', ...o });
const MAIL = 'You have 1 orchestration message. Run `orca orchestration check --run run_f51c3da1f0cd --terminal term_1`.';
const mail = (min) => human(min, MAIL);
const notice = (min) => user(min, '<task-notification>\n<task-id>b1</task-id>\n</task-notification>', { origin: { kind: 'task-notification', producer: 'session-task' }, promptSource: 'system' });
const midTurn = (min, text) => line(min, { type: 'attachment', attachment: { type: 'queued_command', prompt: text, commandMode: 'prompt', origin: { kind: 'human' }, humanTurn: true } });
const at = (lines) => { const t = lastRequestAt(lines.join('\n') + '\n'); return t == null ? null : (t - T0) / MIN; };

test('lastRequestAt takes the newest input a user sent and skips inputs that came in by themselves', () => {
  assert.equal(at([human(0, '고쳐줘')]), 0);
  assert.equal(at([human(0, [{ type: 'image' }, { type: 'text', text: '이거 고쳐줘' }])]), 0, 'text with a picture');
  assert.equal(at([human(0, 'Please carry out this task from my Orca coordinator by following the brief')]), 0, 'a worker brief is a request');
  assert.equal(at([human(0, '시작'), user(4, '다음 할 일 진행: 머지', { origin: { kind: 'plugin', name: 'next-todo-ko', asUser: true }, promptSource: 'system' })]), 4, 'a mod button the user pressed');
  assert.equal(at([human(0, '시작'), user(4, '이어서', { promptSource: 'queued' })]), 4, 'a record without origin');
  assert.equal(at([human(0, '시작'), human(3, `이 문구는 뭐야? ${MAIL}`)]), 3, 'a user who quotes the mail text still asks');

  const automatic = {
    'Orca mail wake-up': mail(5),
    'several mails': human(5, MAIL.replace('1 orchestration message', '3 orchestration messages')),
    'background task end': notice(5),
    'another session': user(5, 'Another Claude session sent a message', { isMeta: true, origin: { kind: 'peer' }, promptSource: 'system' }),
    'a plugin on its own': user(5, '알림', { origin: { kind: 'plugin', name: 'x' }, promptSource: 'system' }),
    'compact summary': user(5, 'This session is being continued', { isCompactSummary: true }),
    'local command': user(5, '<command-name>/model</command-name>', { rowSource: 'local' }),
    'tool result': user(5, [{ type: 'tool_result', tool_use_id: 'u1', content: '"origin":{"kind":"human"}' }]),
    'subagent brief': human(5, '찾아봐', { isSidechain: true }),
    'input read inside the running turn': midTurn(5, '그리고 푸시')
  };
  for (const [name, l] of Object.entries(automatic)) assert.equal(at([human(1, '시작'), l]), 1, name);
  assert.equal(at([mail(1), notice(2)]), null, 'no request at all');
});

function historyOf(body, opts = {}) {
  const root = mkdtempSync(join(tmpdir(), 'fd-total-'));
  mkdirSync(join(root, 'projects', 'p'), { recursive: true });
  const file = join(root, 'projects', 'p', `${SID}.jsonl`);
  writeFileSync(file, body);
  return { root, file, open: (o = {}) => createHistory({ roots: [root], ...opts, ...o }), done: () => rmSync(root, { recursive: true, force: true }) };
}

test('requestAt finds a request far from the end of the file, over lines longer than one read, then reads only what was added', () => {
  const big = line(2, { type: 'user', message: { role: 'user', content: [{ type: 'tool_result', content: '한'.repeat(3000) }] } });
  for (const requestChunk of [64, 333, 1000, 1 << 20]) {
    const f = historyOf([human(0, '첫 요청'), human(1, '둘째 요청'), big, ...Array(30).fill(notice(3))].join('\n') + '\n', { requestChunk });
    try {
      const h = f.open();
      assert.equal(h.requestAt('not-a-session-id'), null);
      assert.equal(h.requestAt(SID), T0 + 1 * MIN, `chunk ${requestChunk}`);
      appendFileSync(f.file, mail(4) + '\n');
      assert.equal(h.requestAt(SID), T0 + 1 * MIN, 'an automatic input keeps the request');
      const next = human(9, '새 요청') + '\n';
      appendFileSync(f.file, next.slice(0, 40));
      assert.equal(h.requestAt(SID), T0 + 1 * MIN, 'a line that is still being written waits');
      appendFileSync(f.file, next.slice(40));
      assert.equal(h.requestAt(SID), T0 + 9 * MIN);
      writeFileSync(f.file, human(2, '줄어든 기록') + '\n');
      assert.equal(h.requestAt(SID), T0 + 2 * MIN, 'a shorter file is read again');
    } finally {
      f.done();
    }
  }
});

const one = (f) => f.snapshot().consoles[0];

test('the total goes on while the card moves between working, background wait and needs-you, and stops when done', () => {
  let t = T0;
  const f = createFleet({ now: () => t });
  const go = (min, state, main) => { t = T0 + min * MIN; f.upsert({ terminalId: 'a', agent: 'claude', sessionId: SID, state, receivedAt: t, ...(main ? { mainAgent: { state: main, stateStartedAt: t } } : {}) }, 'w1'); return one(f); };
  go(0, 'working', 'working');
  f.setRequest('a', T0);
  for (const [min, state, main, stateMin] of [[10, 'working', 'done', 0], [15, 'working', 'working', 0], [30, 'working', 'done', 0], [31, 'working', 'working', 0], [40, 'waiting', 'waiting', 0], [55, 'working', 'working', 0]]) {
    const c = go(min, state, main);
    assert.equal(c.totalMs, min * MIN, `total at ${min}`);
    assert.equal((c.held ? c.heldMs : c.inStateMs) / MIN, stateMin, 'the time in the present state starts again');
  }
  t = T0 + 72 * MIN;
  assert.equal(one(f).totalMs, 72 * MIN);
  assert.equal(one(f).inStateMs, 17 * MIN);

  // 본 에이전트가 먼저 끝나고 백그라운드 작업을 8분 더 기다린 뒤 전체가 완료됨
  go(72, 'working', 'done');
  t = T0 + 80 * MIN;
  f.upsert({ terminalId: 'a', state: 'done', receivedAt: t, mainAgent: { state: 'done', outcome: 'success', stateStartedAt: T0 + 72 * MIN } }, 'w1');
  t = T0 + 200 * MIN;
  assert.equal(one(f).totalMs, 80 * MIN, 'the background wait counts, the time after the end does not');
  f.upsert({ terminalId: 'a', state: 'done', stateStartedAt: T0 + 80 * MIN }, 'w1');
  assert.equal(one(f).totalMs, 80 * MIN, 'agents.list says the same end');

  // 메일 깨움으로 새 턴이 시작돼도 요청은 그대로라 이어서 셈
  assert.equal(go(210, 'working', 'working').totalMs, 210 * MIN);
  // 새 요청이면 0부터
  f.setRequest('a', T0 + 215 * MIN);
  assert.equal(go(216, 'working', 'working').totalMs, 1 * MIN);
});

test('a request that came in after the end shows no total until the card starts working', () => {
  let t = T0 + 10 * MIN;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', agent: 'claude', sessionId: SID, state: 'done', stateStartedAt: t }, 'w1');
  assert.equal(one(f).totalMs, null, 'a session first seen done with no transcript has no start');
  f.setRequest('a', T0);
  assert.equal(one(f).totalMs, 10 * MIN);
  t += 5 * MIN;
  f.setRequest('a', t);
  assert.equal(one(f).totalMs, null);
});

test('without a transcript the total counts from the first work seen, and again after done', () => {
  let t = T0;
  const f = createFleet({ now: () => t });
  const go = (min, state) => { t = T0 + min * MIN; f.upsert({ terminalId: 'x', agent: 'codex', state, stateStartedAt: t }, 'w1'); return one(f).totalMs; };
  assert.equal(go(0, 'working'), 0);
  assert.equal(go(5, 'waiting'), 5 * MIN);
  assert.equal(go(8, 'working'), 8 * MIN);
  assert.equal(go(20, 'done'), 20 * MIN);
  t = T0 + 50 * MIN;
  assert.equal(one(f).totalMs, 20 * MIN);
  assert.equal(go(60, 'working'), 0, 'work after done is new work');
});

test('the total does not change the order of the cards', () => {
  const f = createFleet({ now: () => T0 + 100 * MIN });
  for (const id of ['a', 'b', 'c']) f.upsert({ terminalId: id, agent: 'claude', state: 'working', stateStartedAt: T0 }, 'w1');
  const before = f.snapshot().consoles.map((c) => c.key);
  f.setRequest('a', T0 + 90 * MIN); f.setRequest('b', T0); f.setRequest('c', T0 + 50 * MIN);
  assert.deepEqual(f.snapshot().consoles.map((c) => c.key), before);
});

function fakeOrca(agent) {
  const posts = [];
  let listener = null;
  return {
    posts, fire: (e) => listener(e),
    api: { major: 1, minor: 10 },
    log: () => {},
    host: { has: () => true, call: async (name) => ({
      'settings.get': { settings: { notify: false } },
      'workspace.list': { workspaces: [{ id: 'w1', name: 'repo', branch: 'main', status: { state: 'active', terminalCount: 1 } }], truncated: false },
      'agents.list': { agents: [agent()] },
      'agent.listSessions': { sessions: [], truncated: false }
    })[name] ?? null },
    panels: { handle: () => {}, post: (n, p) => posts.push(p) },
    events: { on: (n, fn) => { listener = fn; return { dispose() {} }; } }
  };
}

test('a restarted worker shows the same total, and a new request shows on the next status event', async () => {
  let t = T0 + 40 * MIN;
  const f = historyOf([human(0, '시작'), notice(20), mail(35)].join('\n') + '\n');
  // agents.list의 상태 시작 시각은 마지막 턴이 시작한 35분
  const orca = fakeOrca(() => ({ terminalId: 't1', title: 'x', agent: 'claude', state: 'working', stateStartedAt: T0 + 35 * MIN, sessionId: SID }));
  const opts = { pollMs: 1e9, now: () => t, startBridge: () => null };
  try {
    for (const run of ['first start', 'restart']) {
      const w = startWorker(orca, { ...opts, history: f.open({ now: () => t }) });
      try {
        await w.ready;
        const c = orca.posts.at(-1).consoles[0];
        assert.equal(c.totalMs, t - T0, run);
        assert.equal(c.inStateMs, t - (T0 + 35 * MIN));
        if (run === 'restart') {
          appendFileSync(f.file, human(70, '새 요청') + '\n');
          t = T0 + 71 * MIN;
          orca.fire({ workspaceId: 'w1', paneKey: 'p', terminalId: 't1', state: 'working', receivedAt: t, mainAgent: { state: 'working', stateStartedAt: T0 + 70 * MIN } });
          await new Promise((r) => setTimeout(r, 300));
          assert.equal(orca.posts.at(-1).consoles[0].totalMs, 1 * MIN);
        }
      } finally {
        w.stop();
      }
      t += 20 * MIN;
    }
  } finally {
    f.done();
  }
});

test('a status event without times starts the state time again', () => {
  let t = T0;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'x', agent: 'codex', state: 'working' }, 'w1');
  t = T0 + 5 * MIN;
  f.upsert({ terminalId: 'x', state: 'waiting' }, 'w1');
  assert.equal(one(f).inStateMs, 0);
  assert.equal(one(f).totalMs, 5 * MIN);
});

// 패널 화면 스크립트에서 카드 그리기 함수만 떼어 그려 봄
const page = readFileSync(new URL('../panel/index.html', import.meta.url), 'utf8');
const conHtml = new Function('document', page.slice(page.indexOf('const esc ='), page.indexOf('function hintItems()')) + '\nreturn conHtml')({});
const card = (o) => ({ key: 'a', status: 'GO', title: '일', agent: 'claude', terminalId: 'a', trace: [], steps: [], tokens: 1, inStateMs: 3 * MIN, totalMs: 45 * MIN, ...o });
const text = (html, cls) => html.match(new RegExp(`<span class="${cls}"[^>]*>(.*?)</span>`))?.[1].replace(/<[^>]+>/g, '');

test('the card names the total in full and says what it counts', () => {
  const go = conHtml(card());
  assert.equal(text(go, 'tot'), '총 진행 45분');
  assert.match(go, /<span>총 진행<\/span><b>45분<\/b>/, 'the card view cell has the same name');
  assert.match(go, /총 진행 45분: 마지막 요청부터 지금까지 걸린 시간, 기다린 시간 포함/);
  const done = conHtml(card({ status: 'DONE', totalMs: 13_000 }), { net: true, cls: 'dense tiny' });
  assert.equal(text(done, 'tot'), '총 진행 13초');
  assert.match(done, /마지막 요청부터 끝날 때까지 걸린 시간, 기다린 시간 포함/);
  assert.equal(text(conHtml(card({ totalMs: null })), 'tot'), undefined, 'no total known, no label');
});
