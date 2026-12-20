// 한국어 사본: 네트워크 보기 자료(network.mjs의 handle 맞추기·연결 계산, fleet의 도구 호출 노드, worker의 mc.net 조회) 테스트
// - CLI 자료 모양은 `orca terminal list`, `orca orchestration inbox|worker-list|run-list --full --json` 실제 출력의 필드 이름을 따르고 값은 지어냄
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { mapHandles, buildNet, MSG_WORD } from '../src/network.mjs';
import { createFleet, toolNode, backgroundTask } from '../src/fleet.mjs';
import { startWorker } from '../src/worker.mjs';
import { DEFAULT_DECK_VRX } from '../src/deckconfig.mjs';

// 덱 연결 파일은 임시 폴더에, CLI 경로는 가짜 경로로 고정(설치 경로·로그인 셸 찾기를 건너뜀)
const tmpFile = (name) => join(mkdtempSync(join(tmpdir(), 'mcnet-')), name);
process.env.FLIGHTDECK_DECK_FILE = tmpFile('deck.json');
process.env.FLIGHTDECK_DECK_CONFIG = tmpFile('deck.vrx');
writeFileSync(process.env.FLIGHTDECK_DECK_CONFIG, DEFAULT_DECK_VRX.replace('@deck mini pages', '@deck mini orca-cli = "/fake/orca"\n@deck mini pages'), { mode: 0o600 });

const NOW = Date.UTC(2026, 11, 17, 3, 0, 0);
const iso = (msAgo) => new Date(NOW - msAgo).toISOString().replace(/\.\d{3}Z$/, 'Z');
const HOUR = 60 * 60 * 1000;

// `orca terminal list` 한 줄
const term = (handle, extra = {}) => ({ handle, ptyId: `pty-${handle}`, tabId: `tab-${handle}`, leafId: `leaf-${handle}`, title: `제목 ${handle}`, agentIdentity: 'claude', lastOutputAt: NOW, ...extra });
// 패널 카드(fleet.snapshot().consoles 한 줄)
const card = (key, extra = {}) => ({ key, terminalId: key, paneKey: null, title: `카드 ${key}`, ...extra });
// `orca orchestration inbox` 메일 한 건
const mail = (sequence, from_handle, to_handle, extra = {}) => ({
  id: `msg_${sequence}`, run_id: 'run_a', from_handle, to_handle, subject: `제목 ${sequence}`, body: '', type: 'status',
  payload: null, sequence, created_at: iso(10 * 60 * 1000), sender_pane_key: null, ...extra
});
// `orca orchestration worker-list --full` 한 줄
const worker = (dispatchId, agentTerminalHandle, dispatchStatus = 'dispatched', runId = 'run_a') => ({ dispatchId, taskId: `task_${dispatchId}`, runId, workerState: 'ready', dispatchStatus, agentTerminalHandle, terminalState: 'retained' });
// `orca orchestration run-list --full` 한 줄
const run = (id, coordinator_handle = null) => ({ id, objective: '연습 목표', coordinator_handle, created_at: iso(HOUR), updated_at: iso(HOUR) });

// ---- mapHandles ----------------------------------------------------------------------------

test('mapHandles matches a card by terminal id, card key, pty id and tab:leaf pane', () => {
  const terminals = [term('term_a'), term('term_b'), term('term_c'), term('term_d'), term('term_e')];
  const consoles = [
    card('term_a'),
    { key: 'term_b', terminalId: null, paneKey: null, title: 'x1' },
    card('plugin-c', { terminalId: 'pty-term_c' }),
    { key: 'tab-term_d:leaf-term_d', terminalId: null, paneKey: null, title: 'x2' },
    card('plugin-e', { terminalId: 'other-e', paneKey: 'tab-term_e:leaf-term_e' })
  ];
  const m = mapHandles(terminals, consoles);
  assert.equal(m.get('term_a'), 'term_a', 'terminalId is the handle');
  assert.equal(m.get('term_b'), 'term_b', 'card key is the handle');
  assert.equal(m.get('term_c'), 'plugin-c', 'terminalId is the pty id');
  assert.equal(m.get('term_d'), 'tab-term_d:leaf-term_d', 'card key is tab:leaf');
  assert.equal(m.get('term_e'), 'plugin-e', 'card paneKey is tab:leaf');
});

test('mapHandles falls back to the tab title only when that title is unique', () => {
  const unique = mapHandles([term('term_a', { title: '빌드 세션' })], [card('plugin-1', { terminalId: 'p1', title: '빌드 세션' })]);
  assert.equal(unique.get('term_a'), 'plugin-1');

  const twoCards = mapHandles([term('term_a', { title: '같은 제목' })], [card('plugin-1', { terminalId: 'p1', title: '같은 제목' }), card('plugin-2', { terminalId: 'p2', title: '같은 제목' })]);
  assert.equal(twoCards.has('term_a'), false, 'two cards share the title');

  const twoTerminals = mapHandles([term('term_a', { title: '같은 제목' }), term('term_b', { title: '같은 제목' })], [card('plugin-1', { terminalId: 'p1', title: '같은 제목' })]);
  assert.equal(twoTerminals.has('term_a'), false, 'two terminals share the title');
  assert.equal(twoTerminals.has('term_b'), false, 'two terminals share the title');
});

test('mapHandles prefers an id match over the title', () => {
  const m = mapHandles([term('term_a', { title: '제목 A' })], [card('term_a', { title: '제목 B' }), card('plugin-2', { terminalId: 'p2', title: '제목 A' })]);
  assert.equal(m.get('term_a'), 'term_a');
});

test('mapHandles keeps a card terminal id that the terminal list does not have', () => {
  const m = mapHandles([], [card('term_gone')]);
  assert.equal(m.get('term_gone'), 'term_gone');
  assert.equal(mapHandles([{ title: 'handle 없음' }], [card('k', { terminalId: null })]).size, 0, 'rows without a handle or terminal id are skipped');
});

// ---- buildNet ------------------------------------------------------------------------------

test('buildNet with nothing gives empty lists', () => {
  assert.deepEqual(buildNet(), { links: [], msgs: [], dispatches: [], coordinators: [] });
});

test('coordinator: the newest dispatch: sender wins over run-list coordinator_handle', () => {
  const consoles = [card('term_old'), card('term_new'), card('term_newer'), card('term_w')];
  const workers = [worker('ctx_1', 'term_w')];
  const runs = [run('run_a', 'term_old')];

  const byRunList = buildNet({ consoles, workers, runs, now: NOW });
  assert.deepEqual(byRunList.links.map((l) => [l.from, l.to]), [['term_old', 'term_w']], 'no dispatch: mail, so run-list names the coordinator');

  // 배열 순서가 아니라 sequence가 큰 메일이 가장 최근
  const messages = [mail(12, 'term_newer', 'dispatch:ctx_1'), mail(11, 'term_new', 'dispatch:ctx_1')];
  const byMail = buildNet({ messages, consoles, workers, runs, now: NOW });
  assert.deepEqual(byMail.links.map((l) => [l.from, l.to, l.run]), [['term_newer', 'term_w', 'run_a']]);
  assert.deepEqual(byMail.coordinators, ['term_newer']);
});

test('coordinator: a worker mail sent to dispatch: does not make that worker the coordinator', () => {
  const consoles = [card('term_c'), card('term_w'), card('term_probe')];
  const workers = [worker('ctx_1', 'term_w'), worker('ctx_2', 'term_probe', 'completed')];
  const messages = [
    mail(10, 'term_c', 'dispatch:ctx_1', { type: 'status' }),
    // 완료 보고를 run: 대신 dispatch: 앞으로 보낸 워커
    mail(11, 'term_probe', 'dispatch:ctx_2', { type: 'worker_done' }),
    // 그 Run의 워커가 보낸 다른 종류의 메일도 세지 않음
    mail(12, 'term_w', 'dispatch:ctx_1', { type: 'status' })
  ];
  const net = buildNet({ messages, consoles, workers, runs: [run('run_a')], now: NOW });
  assert.deepEqual(net.coordinators, ['term_c']);
  assert.deepEqual(net.links.map((l) => [l.from, l.to]), [['term_c', 'term_w'], ['term_c', 'term_probe']]);
});

test('coordinator: a reply sent from run:<id> to dispatch: does not replace the coordinator terminal', () => {
  const consoles = [card('term_c'), card('term_w')];
  const workers = [worker('ctx_1', 'term_w')];
  const messages = [
    mail(10, 'term_c', 'dispatch:ctx_1', { type: 'status' }),
    // `orchestration reply`로 워커 질문에 답하면 보낸 쪽이 터미널이 아니라 Run 주소로 남음
    mail(11, 'run:run_a', 'dispatch:ctx_1', { type: 'status', subject: 'Re: Question' })
  ];
  const net = buildNet({ messages, consoles, workers, runs: [run('run_a', 'term_gone')], now: NOW });
  assert.deepEqual(net.coordinators, ['term_c']);
  assert.deepEqual(net.links.map((l) => [l.from, l.to]), [['term_c', 'term_w']]);
});

test('coordinator: after a restart, a run-list handle with a card wins over newer-looking mail from a closed handle', () => {
  // Orca 재시작 뒤 코디네이터 탭이 새 handle로 되살아나 run-use만 하고 아직 메일을 보내지 않은 상태
  const consoles = [card('term_now'), card('term_w')];
  const workers = [worker('ctx_1', 'term_w')];
  const messages = [mail(10, 'term_closed', 'dispatch:ctx_1', { type: 'status', created_at: iso(2 * HOUR) })];
  const runs = [{ ...run('run_a', 'term_now'), updated_at: iso(HOUR) }];
  const net = buildNet({ messages, consoles, workers, runs, now: NOW });
  assert.deepEqual(net.coordinators, ['term_now']);
  assert.deepEqual(net.links.map((l) => [l.from, l.to]), [['term_now', 'term_w']]);

  // 옛 handle 메일이 Run 갱신보다 뒤여도 카드가 없으면 카드가 있는 run-list handle로 묶음
  const later = [mail(10, 'term_closed', 'dispatch:ctx_1', { type: 'status', created_at: iso(10 * 60 * 1000) })];
  assert.deepEqual(buildNet({ messages: later, consoles, workers, runs, now: NOW }).coordinators, ['term_now']);

  // 새 handle이 메일을 보내기 시작하면 그 메일로 정함
  const mine = [...later, mail(11, 'term_now', 'dispatch:ctx_1', { type: 'status', created_at: iso(5 * 60 * 1000) })];
  assert.deepEqual(buildNet({ messages: mine, consoles, workers, runs, now: NOW }).coordinators, ['term_now']);
});

test('coordinator: a run updated after the newest dispatch: mail keeps its run-list handle', () => {
  // 메일을 보낸 옛 코디네이터 탭이 아직 열려 있어도, 그 뒤 run-use로 이어받은 터미널이 코디네이터
  const consoles = [card('term_old'), card('term_new'), card('term_w')];
  const workers = [worker('ctx_1', 'term_w')];
  const messages = [mail(10, 'term_old', 'dispatch:ctx_1', { type: 'status', created_at: iso(2 * HOUR) })];
  const runs = [{ ...run('run_a', 'term_new'), updated_at: iso(HOUR) }];
  assert.deepEqual(buildNet({ messages, consoles, workers, runs, now: NOW }).coordinators, ['term_new']);
});

test('worker: worker-list agentTerminalHandle, else the run: sender of that dispatch', () => {
  const consoles = [card('term_c'), card('term_w1'), card('term_w2')];
  const workers = [worker('ctx_1', 'term_w1', 'running'), worker('ctx_2', null, 'running')];
  const messages = [
    mail(1, 'term_w2', 'run:run_a', { type: 'status', payload: JSON.stringify({ taskId: 'task_2', dispatchId: 'ctx_2' }) }),
    mail(2, 'term_c', 'dispatch:ctx_2', { type: 'reply', subject: '답장' })
  ];
  const net = buildNet({ messages, consoles, workers, runs: [run('run_a', 'term_c')], now: NOW });
  assert.deepEqual(net.links.map((l) => [l.from, l.to, l.active]).sort(), [['term_c', 'term_w1', true], ['term_c', 'term_w2', false]]);
  const reply = net.msgs.find((m) => m.seq === 2);
  assert.equal(reply.to, 'term_w2', 'dispatch:ctx_2 goes to the worker found through the payload');
  assert.deepEqual(net.dispatches.map((d) => d.id), ['ctx_1'], 'a Dispatch with no terminal handle has no card to point at');
});

test('links between the same two cards merge, and stay active if any dispatch is in progress', () => {
  const consoles = [card('term_c'), card('term_w'), card('term_x')];
  const workers = [
    worker('ctx_1', 'term_w', 'completed'),
    worker('ctx_2', 'term_w', 'pending'),
    worker('ctx_3', 'term_w', 'failed', 'run_b'),
    worker('ctx_4', 'term_x', 'completed')
  ];
  const net = buildNet({ consoles, workers, runs: [run('run_a', 'term_c'), run('run_b', 'term_c')], now: NOW });
  assert.equal(net.links.length, 2);
  assert.equal(net.links.find((l) => l.to === 'term_w').active, true);
  assert.equal(net.links.find((l) => l.to === 'term_x').active, false);

  for (const status of ['dispatched', 'pending', 'running', 'accepted']) {
    assert.equal(buildNet({ consoles, workers: [worker('ctx_9', 'term_w', status)], runs: [run('run_a', 'term_c')] }).links[0].active, true, status);
  }
  for (const status of ['completed', 'failed', 'cancelled', null]) {
    assert.equal(buildNet({ consoles, workers: [worker('ctx_9', 'term_w', status)], runs: [run('run_a', 'term_c')] }).links[0].active, false, String(status));
  }
});

test('dispatches list each Dispatch between two cards on screen', () => {
  const consoles = [card('term_c'), card('term_w')];
  const workers = [worker('ctx_1', 'term_w', 'dispatched'), worker('ctx_2', 'term_w', 'completed'), worker('ctx_3', 'term_off', 'dispatched'), worker('ctx_4', 'term_c', 'dispatched')];
  const net = buildNet({ consoles, workers, runs: [run('run_a', 'term_c')], now: NOW });
  assert.deepEqual(net.dispatches, [
    { id: 'ctx_1', from: 'term_c', to: 'term_w', status: 'dispatched', active: true },
    { id: 'ctx_2', from: 'term_c', to: 'term_w', status: 'completed', active: false }
  ]);
  assert.deepEqual(net.links.map((l) => [l.from, l.to]), [['term_c', 'term_w']], 'no line from a card to itself');
});

test('mail: run: goes to the coordinator, dispatch:<id> to that worker, with the kind in words', () => {
  const consoles = [card('term_c'), card('term_w')];
  const messages = [
    mail(3, 'term_w', 'run:run_a', { type: 'worker_done', subject: '완료했습니다', payload: { dispatchId: 'ctx_1' } }),
    mail(2, 'term_c', 'dispatch:ctx_1', { type: 'status', subject: '진행 상황 알려 주세요' }),
    mail(4, 'term_w', 'run:run_a', { type: 'escalation', subject: 'x'.repeat(200), payload: '{"dispatchId":"ctx_1","stopReason":"finished"}' }),
    mail(5, 'term_w', 'run:run_a', { type: 'new_kind' }),
    mail(6, 'term_w', 'term_c', { type: 'question', subject: '직접 보낸 질문' })
  ];
  const net = buildNet({ messages, consoles, workers: [worker('ctx_1', 'term_w')], runs: [run('run_a', 'term_c')], now: NOW });
  assert.deepEqual(net.msgs.map((m) => [m.seq, m.from, m.to, m.type, m.word]), [
    [2, 'term_c', 'term_w', 'status', '상태'],
    [3, 'term_w', 'term_c', 'worker_done', '완료 보고'],
    [4, 'term_w', 'term_c', 'escalation', '도움 요청'],
    [5, 'term_w', 'term_c', 'new_kind', 'new_kind'],
    [6, 'term_w', 'term_c', 'question', '질문']
  ]);
  assert.equal(net.msgs.find((m) => m.seq === 4).subject.length, 80);
  assert.equal(net.msgs[0].t, NOW - 10 * 60 * 1000);
  assert.equal(MSG_WORD.dispatch, '지시');
});

test('mail older than a day, or with a card missing on screen, is dropped', () => {
  const consoles = [card('term_c'), card('term_w')];
  const messages = [
    mail(1, 'term_w', 'run:run_a', { created_at: iso(25 * HOUR) }),
    mail(2, 'term_w', 'run:run_a', { created_at: iso(23 * HOUR) }),
    mail(3, 'term_gone', 'run:run_a'),
    mail(4, 'term_c', 'dispatch:ctx_unknown'),
    mail(5, 'term_w', 'run:run_b', { run_id: 'run_b' }),
    mail(6, 'term_c', 'run:run_a'),
    mail(7, 'term_w', 'run:run_a', { created_at: undefined })
  ];
  const net = buildNet({ messages, consoles, workers: [worker('ctx_1', 'term_w')], runs: [run('run_a', 'term_c')], now: NOW });
  assert.deepEqual(net.msgs.map((m) => m.seq), [2, 7], '25 h old, unknown sender, unknown dispatch, unknown run, and coordinator to itself are dropped');
  assert.equal(net.msgs[1].t, null, 'no created_at: kept, with no time');
});

test('mail is sorted by sequence and only the newest 80 are kept', () => {
  const consoles = [card('term_c'), card('term_w')];
  const messages = [];
  for (let i = 90; i >= 1; i--) messages.push(mail(i, 'term_w', 'run:run_a', { payload: i % 2 ? null : '{"dispatchId":"ctx_1"}' }));
  messages.push(mail(91, 'term_w', 'run:run_a', { payload: '깨진 JSON {' }));
  const net = buildNet({ messages, consoles, workers: [worker('ctx_1', 'term_w')], runs: [run('run_a', 'term_c')], now: NOW });
  assert.equal(net.msgs.length, 80);
  assert.deepEqual(net.msgs.map((m) => m.seq), Array.from({ length: 80 }, (_, i) => i + 12));
});

// ---- fleet: 도구 호출 노드 ------------------------------------------------------------------

test('toolNode names the node each tool call links to', () => {
  const cases = [
    ['Bash', { command: 'ls' }, { cat: 'shell', label: '셸' }],
    ['BashOutput', {}, { cat: 'shell', label: '셸' }],
    ['KillShell', {}, { cat: 'shell', label: '셸' }],
    ['Read', { file_path: '/a/b.kt' }, { cat: 'file', label: '파일' }],
    ['Edit', {}, { cat: 'file', label: '파일' }],
    ['MultiEdit', {}, { cat: 'file', label: '파일' }],
    ['Write', {}, { cat: 'file', label: '파일' }],
    ['NotebookEdit', {}, { cat: 'file', label: '파일' }],
    ['Glob', { pattern: '*.kt' }, { cat: 'file', label: '파일' }],
    ['Grep', { pattern: 'foo' }, { cat: 'search', label: '코드 검색' }],
    ['Skill', { skill: 'commit' }, { cat: 'skill', label: '스킬 · commit' }],
    ['Agent', { description: '테스트 생성', subagent_type: 'general-purpose' }, { cat: 'agent', label: '서브에이전트 · 테스트 생성' }],
    ['Task', { subagent_type: 'Explore' }, { cat: 'agent', label: '서브에이전트 · Explore' }],
    ['WebFetch', { url: 'https://example.com/x' }, { cat: 'web', label: '웹' }],
    ['WebSearch', { query: 'q' }, { cat: 'web', label: '웹' }],
    ['mcp__playwright__browser_click', {}, { cat: 'mcp', label: 'MCP · playwright' }],
    ['TodoWrite', {}, { cat: 'tool', label: 'TodoWrite' }],
    [undefined, null, { cat: 'tool', label: '도구' }]
  ];
  for (const [tool, input, want] of cases) assert.deepEqual(toolNode(tool, input), want, String(tool));
  assert.equal(toolNode('Skill', { skill: 'x'.repeat(60) }).label, `스킬 · ${'x'.repeat(40)}`, 'long names are cut at 40');
});

test('tool steps keep tool, kind, node and end; the snapshot sends kind, node, end and the pane key', () => {
  let t = 1_000;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', paneKey: 'tab1:leaf1', state: 'working', title: 'build' }, 'w1');
  f.upsert({ terminalId: 'a', state: 'working' }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Skill', input: { skill: 'commit' }, callId: 'c1' }, 'before');
  t = 1_400;
  f.toolStep({ terminalId: 'a', tool: 'Skill', input: { skill: 'commit' }, callId: 'c1' }, 'after');
  const c = f.snapshot().consoles[0];
  assert.equal(c.paneKey, 'tab1:leaf1', 'kept from the first record');
  assert.deepEqual(c.steps, [{ t: 1_000, text: '스킬 · commit', running: false, cat: 'skill', node: '스킬 · commit', end: 1_400 }]);
});

test('tool steps keep the newest 30 calls', () => {
  let t = 0;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', state: 'working' }, 'w1');
  for (let i = 1; i <= 35; i++) {
    t = i;
    f.toolStep({ terminalId: 'a', tool: 'Read', input: { file_path: `/x/f${i}.kt` }, callId: `c${i}` }, 'before');
  }
  const steps = f.snapshot().consoles[0].steps;
  assert.equal(steps.length, 30);
  assert.equal(steps[0].text, '읽기 · f6.kt');
  assert.equal(steps.at(-1).text, '읽기 · f35.kt');
});

test('a call without callId closes only open calls of the same tool', () => {
  let t = 1_000;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', state: 'working' }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Agent', input: { description: '조사' }, callId: 'sub1' }, 'before');
  t = 1_100;
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '첫 명령' } }, 'before');
  t = 1_200;
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '둘째 명령' } }, 'before');
  let steps = f.snapshot().consoles[0].steps;
  assert.deepEqual(steps.map((s) => [s.text, s.running, s.end]), [
    ['서브에이전트 · 조사', true, null],
    ['명령 · 첫 명령', false, 1_200],
    ['명령 · 둘째 명령', true, null]
  ]);

  // 끝 이벤트는 열린 같은 도구 호출을 닫고 줄을 더하지 않음
  t = 1_300;
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '둘째 명령' } }, 'after');
  steps = f.snapshot().consoles[0].steps;
  assert.deepEqual(steps.map((s) => [s.text, s.running, s.end]), [
    ['서브에이전트 · 조사', true, null],
    ['명령 · 첫 명령', false, 1_200],
    ['명령 · 둘째 명령', false, 1_300]
  ]);

  // 시작을 못 받은 끝 이벤트는 끝난 호출로 한 줄 남김
  t = 1_400;
  f.toolStep({ terminalId: 'a', tool: 'Grep', input: { pattern: 'foo' } }, 'after');
  t = 1_500;
  f.toolStep({ terminalId: 'a', tool: 'Agent', input: { description: '조사' }, callId: 'sub1' }, 'after');
  steps = f.snapshot().consoles[0].steps;
  assert.deepEqual(steps.map((s) => [s.text, s.running, s.end]), [
    ['서브에이전트 · 조사', false, 1_500],
    ['명령 · 첫 명령', false, 1_200],
    ['명령 · 둘째 명령', false, 1_300],
    ['검색 · foo', false, 1_400]
  ]);
});

// ---- worker: mc.net ------------------------------------------------------------------------

const AGENTS = [
  { terminalId: 'term_c', title: '코디네이터 세션', agent: 'claude', state: 'working', stateStartedAt: NOW },
  { terminalId: 'term_w1', title: '워커 하나', agent: 'claude', state: 'working', stateStartedAt: NOW },
  { terminalId: 'term_w2', title: '워커 둘', agent: 'claude', state: 'done', stateStartedAt: NOW }
];

function fakeOrca(agents = AGENTS) {
  const calls = [];
  const handlers = new Map();
  const logs = [];
  const answers = {
    'settings.get': { settings: { deck: false, notify: true } },
    'workspace.list': { workspaces: [{ id: 'w1', name: '연습 작업 공간', branch: 'main', status: { state: 'active', terminalCount: 3 } }], truncated: false },
    'agents.list': { agents },
    'agent.listSessions': { sessions: [], truncated: false },
    'statusBar.update': { ok: true },
    'notifications.show': { delivered: true }
  };
  return {
    calls, handlers, logs,
    api: { major: 1, minor: 10 },
    log: (m) => logs.push(m),
    host: { has: () => true, call: async (name, params) => { calls.push([name, params]); return answers[name] ?? null; } },
    panels: { handle: (n, fn) => handlers.set(n, fn), post: () => {} },
    events: { on: () => ({ dispose() {} }) }
  };
}

// 가짜 `orca … --json`: 명령 앞 두 낱말로 답을 고르고, Error를 넣으면 실제 CLI처럼 ok:false로 실패
function fakeCli(answers) {
  const runs = [];
  const exec = (file, args, opts, cb) => {
    runs.push({ file, args });
    const a = answers[args.slice(0, 2).join(' ')];
    if (a instanceof Error) cb(Object.assign(new Error('Command failed'), { code: 1 }), JSON.stringify({ ok: false, error: { message: a.message } }), '');
    else cb(null, JSON.stringify({ ok: true, result: a ?? {} }), '');
  };
  return { exec, runs };
}

const CLI_ANSWERS = () => ({
  'terminal list': { terminals: [term('term_c'), term('term_w1'), term('term_w2')], totalCount: 3, truncated: false },
  'orchestration inbox': { messages: [mail(7, 'term_w2', 'run:run_a', { type: 'worker_done', payload: '{"taskId":"task_2","dispatchId":"ctx_2"}' })], count: 1 },
  'orchestration worker-list': { workers: [worker('ctx_1', 'term_w1', 'dispatched'), worker('ctx_2', 'term_w2', 'completed')] },
  'orchestration run-list': { runs: [run('run_a', 'term_c')], nextCursor: null }
});

async function bootNet(answers = CLI_ANSWERS()) {
  let clock = NOW;
  const orca = fakeOrca();
  const cli = fakeCli(answers);
  const w = startWorker(orca, { pollMs: 1e9, exec: cli.exec, now: () => clock });
  await w.ready;
  return { orca, w, cli, answers, net: () => orca.handlers.get('mc.net')(), advance: (ms) => { clock += ms; } };
}

test('mc.net runs the four CLI reads only when asked, and answers from the cache within 5 s', async () => {
  const b = await bootNet();
  try {
    assert.equal(b.cli.runs.length, 0, 'no CLI call until the panel asks');
    const r = await b.net();
    assert.deepEqual(b.cli.runs.map((x) => x.file), Array(4).fill('/fake/orca'));
    assert.deepEqual(b.cli.runs.map((x) => x.args), [
      ['terminal', 'list', '--json'],
      ['orchestration', 'inbox', '--full', '--limit', '80', '--json'],
      ['orchestration', 'worker-list', '--full', '--limit', '100', '--json'],
      ['orchestration', 'run-list', '--full', '--json']
    ]);
    assert.equal(r.at, NOW);
    assert.deepEqual(r.links.map((l) => [l.from, l.to, l.active]), [['term_c', 'term_w1', true], ['term_c', 'term_w2', false]]);
    assert.deepEqual(r.msgs.map((m) => [m.seq, m.from, m.to, m.word]), [[7, 'term_w2', 'term_c', '완료 보고']]);
    assert.deepEqual(r.dispatches.map((d) => [d.id, d.active]), [['ctx_1', true], ['ctx_2', false]]);
    assert.deepEqual(r.coordinators, ['term_c']);

    b.advance(4_999);
    assert.deepEqual(await b.net(), r, 'cached answer');
    assert.equal(b.cli.runs.length, 4, 'no CLI call within 5 s');

    b.advance(1);
    await b.net();
    assert.equal(b.cli.runs.length, 8, 'reads again after 5 s');
  } finally {
    b.w.stop();
  }
});

test('mc.net requests that arrive together share one CLI read', async () => {
  const b = await bootNet();
  try {
    const [x, y] = await Promise.all([b.net(), b.net()]);
    assert.equal(b.cli.runs.length, 4);
    assert.deepEqual(x, y);
  } finally {
    b.w.stop();
  }
});

test('mc.net { cached: true } answers a stale cache at once and reads again in the background', async () => {
  const b = await bootNet();
  const cached = () => b.orca.handlers.get('mc.net')({ cached: true });
  try {
    const first = await cached();
    assert.equal(b.cli.runs.length, 4, 'nothing cached yet, so the first request waits for the read');
    assert.deepEqual(first.coordinators, ['term_c']);

    b.answers['orchestration worker-list'] = { workers: [worker('ctx_1', 'term_w1', 'completed'), worker('ctx_2', 'term_w2', 'completed')] };
    b.advance(60_000);
    const stale = await cached();
    assert.equal(stale.at, NOW, 'the stale value comes back without waiting');
    assert.equal(stale.links.find((l) => l.to === 'term_w1').active, true);
    assert.equal(b.cli.runs.length, 8, 'a new read started');

    const fresh = await b.net();
    assert.equal(fresh.at, NOW + 60_000, 'the plain request gets the new read');
    assert.equal(fresh.links.find((l) => l.to === 'term_w1').active, false);
    assert.equal(b.cli.runs.length, 8, 'the plain request shares the read the cached one started');
  } finally {
    b.w.stop();
  }
});

test('mc.net keeps the last good value of a failed read and only logs the failure', async () => {
  const b = await bootNet();
  try {
    const first = await b.net();
    b.answers['orchestration inbox'] = new Error('inbox unavailable');
    b.answers['orchestration worker-list'] = { workers: [worker('ctx_1', 'term_w1', 'completed'), worker('ctx_2', 'term_w2', 'completed')] };
    b.advance(5_000);
    const second = await b.net();
    assert.deepEqual(second.msgs, first.msgs, 'failed inbox read keeps the previous mail');
    assert.equal(second.links.find((l) => l.to === 'term_w1').active, false, 'the other reads still update');
    assert.equal(second.at, NOW + 5_000);
    assert.ok(b.orca.logs.some((m) => /^Flightdeck: orca orchestration inbox failed: inbox unavailable/.test(m)), b.orca.logs.join('\n'));
    assert.equal(b.orca.calls.filter(([n]) => n === 'notifications.show').length, 0, 'no desktop notification');
  } finally {
    b.w.stop();
  }
});

// ---- 워커 작업 제목 --------------------------------------------------------------------------

test('an Orca worker tab title (worker-task_…) shows the task title instead', () => {
  const f = createFleet();
  f.setWorkspaces([{ id: 'w1', name: '연습 작업 공간' }]);
  f.upsert({ terminalId: 'a', state: 'working', title: 'worker-task_0a1b2c', task: { title: '반복 요청 검토' } }, 'w1');
  f.upsert({ terminalId: 'b', state: 'working', title: 'worker-task_ffee00' }, 'w1');
  f.upsert({ terminalId: 'c', state: 'working', title: '보통 탭 제목' }, 'w1');
  const card = (k) => f.snapshot().consoles.find((x) => x.key === k);
  assert.equal(card('a').title, '반복 요청 검토', 'agents.list task title');
  assert.equal(card('a').tabTitle, 'worker-task_0a1b2c', 'the tab title stays for matching CLI terminals');
  assert.equal(card('b').title, null, 'unknown task title: no worker-task_ text');
  assert.equal(f.displayName('b'), '연습 작업 공간', 'name falls through to the workspace');
  assert.equal(card('c').title, '보통 탭 제목');
  assert.deepEqual(f.unknownTasks(), ['task_ffee00']);
  assert.equal(f.setTaskTitles([{ id: 'task_ffee00', title: '릴리스 머지 점검' }, { id: null, title: 'x' }]), true);
  assert.equal(f.setTaskTitles([{ id: 'task_ffee00', title: '릴리스 머지 점검' }]), false, 'same title is no change');
  assert.equal(card('b').title, '릴리스 머지 점검');
  assert.deepEqual(f.unknownTasks(), []);
});

test('mapHandles matches by the original tab title when the card shows a task title', () => {
  const m = mapHandles([term('term_x', { title: 'worker-task_0a1b2c' })], [card('k1', { terminalId: 'other', title: '반복 요청 검토', tabTitle: 'worker-task_0a1b2c' })]);
  assert.equal(m.get('term_x'), 'k1');
});

test('the worker looks up an unknown worker task title through worker-list and task-list --run, once a minute at most', async () => {
  let clock = NOW;
  const orca = fakeOrca([{ terminalId: 'term_w', title: 'worker-task_0a1b2c', agent: 'claude', state: 'working', stateStartedAt: NOW }]);
  const cli = fakeCli({
    'orchestration worker-list': { workers: [{ ...worker('ctx_9', 'term_w', 'dispatched', 'run_b'), taskId: 'task_0a1b2c' }, worker('ctx_8', 'term_z', 'completed', 'run_c')] },
    'orchestration task-list': { tasks: [{ id: 'task_0a1b2c', status: 'dispatched', title: '반복 요청 검토' }] }
  });
  const w = startWorker(orca, { pollMs: 1e9, exec: cli.exec, now: () => clock });
  try {
    await w.ready;
    await new Promise((r) => setTimeout(r, 50));
    assert.deepEqual(cli.runs.map((r) => r.args), [
      ['orchestration', 'worker-list', '--full', '--limit', '100', '--json'],
      ['orchestration', 'task-list', '--run', 'run_b', '--json']
    ], 'only the Run of the unknown task');
    assert.equal((await orca.handlers.get('mc.snapshot')()).consoles[0].title, '반복 요청 검토');
    assert.equal(orca.calls.filter(([n]) => n === 'notifications.show').length, 0);
  } finally {
    w.stop();
  }
});

test('a worker task title that the CLI cannot find leaves the card on the workspace name, without notifications', async () => {
  const orca = fakeOrca([{ terminalId: 'term_w', title: 'worker-task_0a1b2c', agent: 'claude', state: 'working', stateStartedAt: NOW }]);
  const cli = fakeCli({ 'orchestration worker-list': new Error('no runtime') });
  const w = startWorker(orca, { pollMs: 1e9, exec: cli.exec, now: () => NOW });
  try {
    await w.ready;
    await new Promise((r) => setTimeout(r, 50));
    assert.equal(cli.runs.length, 1, 'no task-list without a Run');
    const snap = await orca.handlers.get('mc.snapshot')();
    assert.equal(snap.consoles[0].title, null);
    assert.equal(orca.calls.filter(([n]) => n === 'notifications.show').length, 0);
    assert.ok(orca.logs.some((m) => /worker-list failed/.test(m)), 'failure goes to the log');
  } finally {
    w.stop();
  }
});

test('backgroundTask reads the id of a background shell, monitor or async subagent from the call result', () => {
  assert.deepEqual(backgroundTask('Bash', { stdout: '', backgroundTaskId: ' b5t0 ' }), { id: 'b5t0', kind: 'shell' });
  assert.deepEqual(backgroundTask('Monitor', { taskId: 'm1' }), { id: 'm1', kind: 'monitor' });
  assert.deepEqual(backgroundTask('Agent', { isAsync: true, agentId: 'ag1' }), { id: 'ag1', kind: 'agent' });
  assert.equal(backgroundTask('Bash', { stdout: 'ok' }), null, 'a shell that finished inside the call');
  assert.equal(backgroundTask('Bash', 'text output'), null);
  assert.equal(backgroundTask('Agent', { isAsync: false, agentId: 'ag1' }), null);
});

test('a status event whose main agent is done while the pane still works marks the card held until the pane is done', () => {
  let t = 10_000;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', state: 'working', stateStartedAt: 1_000 }, 'w1');
  assert.equal(f.snapshot().consoles[0].held, false);

  // 본 에이전트는 끝났는데 백그라운드 작업이 턴을 붙잡음
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', outcome: 'success', stateStartedAt: 8_000 } }, 'w1');
  t = 20_000;
  let c = f.snapshot().consoles[0];
  assert.equal(c.status, 'GO');
  assert.equal(c.held, true);
  assert.equal(c.heldMs, 12_000);

  // agents.list 기록에는 본 에이전트 상태가 없어도 전체 상태가 그대로면 유지
  f.upsert({ terminalId: 'a', state: 'working', stateStartedAt: 1_000 }, 'w1');
  c = f.snapshot().consoles[0];
  assert.equal(c.held, true);
  assert.equal(c.heldMs, 12_000);

  // 새 턴이 시작되면 풀림
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'working', stateStartedAt: 20_000 } }, 'w1');
  assert.equal(f.snapshot().consoles[0].held, false);

  // 다시 붙잡혔다가 전체 상태가 끝나면 풀림
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', stateStartedAt: 21_000 } }, 'w1');
  assert.equal(f.snapshot().consoles[0].held, true);
  f.upsert({ terminalId: 'a', state: 'done' }, 'w1');
  c = f.snapshot().consoles[0];
  assert.equal(c.held, false);
  assert.equal(c.heldMs, null);
});

test('a background call is kept as a background task until a stop call or the pane is done', () => {
  let t = 1_000;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', state: 'working' }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '알림 집계', run_in_background: true }, callId: 'c1' }, 'before');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '알림 집계', run_in_background: true }, callId: 'c1', output: { backgroundTaskId: 'b1' } }, 'after');
  t = 2_000;
  f.toolStep({ terminalId: 'a', tool: 'Agent', input: { description: '문서 대조', run_in_background: true }, callId: 'c2' }, 'before');
  f.toolStep({ terminalId: 'a', tool: 'Agent', input: { description: '문서 대조', run_in_background: true }, callId: 'c2', output: { isAsync: true, agentId: 'ag1' } }, 'after');
  let c = f.snapshot().consoles[0];
  assert.deepEqual(c.bg, [
    { id: 'b1', t: 1_000, text: '백그라운드 명령 · 알림 집계', kind: 'shell', cat: 'shell', node: '셸' },
    { id: 'ag1', t: 2_000, text: '백그라운드 에이전트 · 문서 대조', kind: 'agent', cat: 'agent', node: '서브에이전트 · 문서 대조' }
  ]);
  assert.deepEqual(c.steps.map((s) => [s.text, s.running, s.bgId]), [
    ['명령 · 알림 집계', false, 'b1'],
    ['서브에이전트 · 문서 대조', false, 'ag1']
  ], 'the launching calls end at once and name the task they started');

  // 멈추는 호출은 그 작업만 지움
  t = 3_000;
  f.toolStep({ terminalId: 'a', tool: 'TaskStop', input: { task_id: 'b1' }, callId: 'c3' }, 'before');
  f.toolStep({ terminalId: 'a', tool: 'TaskStop', input: { task_id: 'b1' }, callId: 'c3', output: { success: true } }, 'after');
  assert.deepEqual(f.snapshot().consoles[0].bg.map((b) => b.id), ['ag1']);

  // 전체 상태가 끝나면 남은 작업도 지움
  f.upsert({ terminalId: 'a', state: 'done' }, 'w1');
  assert.deepEqual(f.snapshot().consoles[0].bg, []);
});

test('a background task launched before the held main agent woke up again is marked unsure', () => {
  let t = 1_000;
  const f = createFleet({ now: () => t });
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'working', stateStartedAt: 1_000 } }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '첫 작업' }, callId: 'c1', output: { backgroundTaskId: 'b1' } }, 'after');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '둘째 작업' }, callId: 'c2', output: { backgroundTaskId: 'b2' } }, 'after');
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', stateStartedAt: 2_000 } }, 'w1');
  assert.deepEqual(f.snapshot().consoles[0].bg.map((b) => [b.id, b.unsure ?? false]), [['b1', false], ['b2', false]]);

  // 한 작업이 끝나 본 에이전트가 깨어나면, 그 전에 띄운 작업은 어느 것이 끝났는지 모름
  t = 3_000;
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'working', stateStartedAt: 3_000 } }, 'w1');
  f.toolStep({ terminalId: 'a', tool: 'Bash', input: { description: '셋째 작업' }, callId: 'c3', output: { backgroundTaskId: 'b3' } }, 'after');
  f.upsert({ terminalId: 'a', state: 'working', mainAgent: { state: 'done', stateStartedAt: 4_000 } }, 'w1');
  // agents.list 기록이 와도 다시 표시하지 않음
  f.upsert({ terminalId: 'a', state: 'working' }, 'w1');
  const c = f.snapshot().consoles[0];
  assert.equal(c.held, true);
  assert.deepEqual(c.bg.map((b) => [b.id, b.unsure ?? false]), [['b1', true], ['b2', true], ['b3', false]]);
});
