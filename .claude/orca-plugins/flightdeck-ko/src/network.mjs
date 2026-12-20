// 한국어 사본: 네트워크 보기의 자료. Orca CLI의 터미널 목록, 오케스트레이션 메일·워커·Run 기록을 카드 key로 옮김
// - 플러그인 API에는 오케스트레이션 정보가 없어 워커가 CLI로 읽음
//   (`orca terminal list`, `orca orchestration inbox --full`, `worker-list --full`, `run-list --full`)
// - 디스패치 지시문은 메일이 아니라 터미널 입력으로 전달되어 inbox에 없음. 지시는 worker-list의 Dispatch로 대신 셈
// - 순수 함수만 두어 테스트가 직접 부름

const MSG_KEEP = 80;
const MSG_MAX_AGE_MS = 24 * 60 * 60 * 1000;

export const MSG_WORD = {
  dispatch: '지시', worker_done: '완료 보고', status: '상태', question: '질문', escalation: '도움 요청',
  handoff: '인계', merge_ready: '머지 준비', reply: '답'
};

// handle(term_…) → 카드 key. 플러그인 terminalId, pty id, 패널 key(tab:leaf), 탭 제목 순서로 맞춤
export function mapHandles(terminals, consoles) {
  const out = new Map();
  const byTitle = new Map();
  // 카드 제목은 작업 제목으로 바뀔 수 있어 원래 탭 제목(tabTitle)으로 맞춤
  for (const c of consoles) {
    const title = c.tabTitle ?? c.title;
    if (!title) continue;
    byTitle.set(title, byTitle.has(title) ? null : c.key);
  }
  // 제목은 카드 쪽과 터미널 쪽 모두에서 하나뿐일 때만 씀. 같은 제목 터미널이 여럿이면 모두 한 카드로 몰림
  const termTitles = new Map();
  for (const t of terminals) if (t?.title) termTitles.set(t.title, (termTitles.get(t.title) ?? 0) + 1);
  for (const t of terminals) {
    if (!t?.handle) continue;
    const pane = t.tabId && t.leafId ? `${t.tabId}:${t.leafId}` : null;
    const hit = consoles.find((c) => c.terminalId === t.handle || c.key === t.handle || (t.ptyId && (c.terminalId === t.ptyId || c.key === t.ptyId)) || (pane && (c.key === pane || c.paneKey === pane)));
    const key = hit?.key ?? (t.title && termTitles.get(t.title) === 1 ? byTitle.get(t.title) : null);
    if (key) out.set(t.handle, key);
  }
  // 터미널 목록에 없어도 카드의 terminalId가 handle이면 그대로 맞춤
  for (const c of consoles) if (c.terminalId && !out.has(c.terminalId)) out.set(c.terminalId, c.key);
  return out;
}

const parsePayload = (p) => {
  if (p && typeof p === 'object') return p;
  try { return JSON.parse(p) ?? {}; } catch { return {}; }
};
const runOf = (m, to) => m.run_id ?? (to.startsWith('run:') ? to.slice(4) : null);
const ACTIVE_DISPATCH = new Set(['dispatched', 'pending', 'running', 'accepted']);
// 워커가 코디네이터에게 보내는 메일 종류
const WORKER_MAIL = new Set(['worker_done', 'escalation', 'question', 'merge_ready']);
// 터미널 handle(term_…)이 아닌 메일 주소(run:<id>, dispatch:<id>)
const isAddress = (h) => /^[a-z]+:/.test(String(h));

// CLI 결과 → { links, msgs, dispatches, coordinators }
// - 코디네이터: Run마다 dispatch: 앞으로 메일을 보낸 터미널(메일 시각)과 run-list의 coordinator_handle(Run 갱신 시각)
//   가운데 가장 최근이면서 화면에 카드가 있는 터미널
//   (coordinator_handle이 run-use 뒤에도 옛 터미널로 남는 경우와, Orca 재시작으로 코디네이터 handle이 바뀌어
//   옛 handle의 메일만 남은 경우를 모두 받음).
//   워커가 보내는 종류(완료 보고, 도움 요청, 질문, 머지 준비)와 그 Run의 워커 터미널이 보낸 메일은 세지 않음
//   (워커가 완료 보고를 dispatch: 앞으로 잘못 보내면 그 워커가 코디네이터로 잡혀 묶음이 모두 풀렸음).
//   보낸 쪽이 터미널이 아닌 주소(`orchestration reply`의 답은 `run:<id>`)인 메일도 세지 않음
//   (그 주소는 어느 카드와도 맞지 않아 코디네이터를 잃고 묶음이 모두 풀림)
// - 워커: worker-list의 Dispatch 터미널, 없으면 run: 앞으로 메일을 보낸 터미널
export function buildNet({ messages = [], terminals = [], consoles = [], workers = [], runs = [], now = Date.now() } = {}) {
  const keyOf = mapHandles(terminals, consoles);
  const mail = [...messages].sort((a, b) => (Number(a.sequence) || 0) - (Number(b.sequence) || 0));

  // Run별 워커 터미널(지시를 받은 터미널)
  const runHands = new Map();
  for (const w of workers) {
    const h = w?.agentTerminalHandle ?? w?.terminal ?? null;
    if (!w?.runId || !h) continue;
    if (!runHands.has(w.runId)) runHands.set(w.runId, new Set());
    runHands.get(w.runId).add(h);
  }

  // Run별 코디네이터 후보(run-list의 coordinator_handle과 dispatch: 앞으로 메일을 보낸 터미널)와 그 시각
  const cands = new Map(); // runId → [{ h, t, seq }]
  const addCand = (run, h, t, seq) => {
    if (!cands.has(run)) cands.set(run, []);
    cands.get(run).push({ h, t, seq });
  };
  for (const r of runs) if (r?.id && r.coordinator_handle) addCand(r.id, r.coordinator_handle, Date.parse(r.updated_at ?? '') || 0, -1);
  for (const m of mail) {
    const to = String(m.to_handle ?? m.to ?? '');
    const from = m.from_handle ?? m.from;
    const run = runOf(m, to);
    if (!to.startsWith('dispatch:') || !run || !from || isAddress(from) || WORKER_MAIL.has(m.type) || runHands.get(run)?.has(from)) continue;
    addCand(run, from, Date.parse(m.created_at ?? '') || 0, Number(m.sequence) || 0);
  }
  // 가장 최근 후보 가운데 화면에 카드가 있는 것. 카드가 있는 후보가 없으면 가장 최근 후보
  // (Orca가 다시 시작해 코디네이터 탭 handle이 바뀌면 옛 handle이 보낸 메일이 남아 있어도 카드가 없음.
  //  새 handle이 아직 메일을 보내지 않았으면 run-use가 고친 coordinator_handle로 묶음을 이어 감)
  const coord = new Map();
  for (const [run, list] of cands) {
    list.sort((a, b) => b.t - a.t || b.seq - a.seq);
    coord.set(run, (list.find((c) => keyOf.has(c.h)) ?? list[0]).h);
  }

  // Dispatch → 워커 handle, Run → 워커 handle 목록
  const workerOfDispatch = new Map();
  const runWorkers = new Map(); // runId → Map(handle → active)
  const addWorker = (run, h, active) => {
    if (!run || !h) return;
    if (!runWorkers.has(run)) runWorkers.set(run, new Map());
    const m = runWorkers.get(run);
    m.set(h, (m.get(h) ?? false) || active);
  };
  for (const w of workers) {
    const h = w?.agentTerminalHandle ?? w?.terminal ?? null;
    if (w?.dispatchId && h) workerOfDispatch.set(w.dispatchId, h);
    addWorker(w?.runId, h, ACTIVE_DISPATCH.has(w?.dispatchStatus));
  }
  for (const m of mail) {
    const to = String(m.to_handle ?? m.to ?? '');
    const from = m.from_handle ?? m.from;
    if (!to.startsWith('run:') || !from) continue;
    const pay = parsePayload(m.payload);
    if (pay.dispatchId && !workerOfDispatch.has(pay.dispatchId)) workerOfDispatch.set(pay.dispatchId, from);
    addWorker(runOf(m, to), from, false);
  }

  // 코디네이터 ↔ 워커 선. 같은 두 카드는 한 줄로 합치고 하나라도 진행 중이면 진행 중
  const links = new Map();
  for (const [run, hs] of runWorkers) {
    const c = keyOf.get(coord.get(run));
    if (!c) continue;
    for (const [h, active] of hs) {
      const k = keyOf.get(h);
      if (!k || k === c) continue;
      const id = c + '>' + k;
      const prev = links.get(id);
      links.set(id, { from: c, to: k, run, active: (prev?.active ?? false) || active });
    }
  }

  // 화면에 있는 카드 사이의 Dispatch(지시). 새로 생긴 id를 패널이 지시 움직임으로 보여 줌
  const dispatches = [];
  for (const w of workers) {
    const h = w?.agentTerminalHandle ?? w?.terminal ?? null;
    const from = keyOf.get(coord.get(w?.runId));
    const to = keyOf.get(h);
    if (!w?.dispatchId || !from || !to || from === to) continue;
    dispatches.push({ id: w.dispatchId, from, to, status: w.dispatchStatus ?? null, active: ACTIVE_DISPATCH.has(w.dispatchStatus) });
  }

  const msgs = [];
  for (const m of mail) {
    const t = Date.parse(m.created_at ?? '') || null;
    if (t && now - t > MSG_MAX_AGE_MS) continue;
    const fromH = m.from_handle ?? m.from;
    const toH = String(m.to_handle ?? m.to ?? '');
    let to = null;
    if (toH.startsWith('run:')) to = keyOf.get(coord.get(runOf(m, toH)));
    else if (toH.startsWith('dispatch:')) to = keyOf.get(workerOfDispatch.get(toH.slice(9)));
    else to = keyOf.get(toH);
    const from = keyOf.get(fromH);
    if (!from || !to || from === to) continue;
    msgs.push({ seq: Number(m.sequence) || 0, t, from, to, type: m.type || 'status', word: MSG_WORD[m.type] || m.type || '메일', subject: String(m.subject || '').slice(0, 80) });
  }
  const linkList = [...links.values()];
  return { links: linkList, msgs: msgs.slice(-MSG_KEEP), dispatches, coordinators: [...new Set(linkList.map((l) => l.from))] };
}
