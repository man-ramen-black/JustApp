// 한국어 사본: 네트워크 보기 미리보기용 가짜 자료(개발용)
// - 브라우저에서 editor/index.html을 열기 전에 넣으면(Playwright page.addInitScript 등) __MC_PREVIEW__가
//   가짜 세션과 계속 생기는 도구 호출·오케스트레이션 메일을 돌려줌
// - 주소 해시로 세션 구성을 바꿈. #g=4,3&s=2는 워커 4명·3명인 오케스트레이션 둘과 묶음 밖 세션 둘(기본 #g=4&s=2).
//   t는 총 진행 시간(분, 기본 72). #g=4&t=754는 모든 카드가 12시간 34분
//   #g=&s=7은 오케스트레이션 없이 세션 일곱. 묶음 밖 마지막 세션은 도구 호출 없이 마지막 응답만 있는 세션,
//   묶음 밖 세션이 둘 이상이면 첫 세션은 본 에이전트가 끝나고 백그라운드 작업이 턴을 붙잡은 세션(셸 하나는 끝났는지 모르는 작업)
(() => {
  const T0 = Date.now()
  const q = new URLSearchParams(location.hash.slice(1))
  const groupSizes = (q.get('g') ?? '4').split(',').filter(Boolean).map(Number)
  const soloCount = Number(q.get('s') ?? 2)
  const totalMin = Number(q.get('t') ?? 72)
  const TITLES = ['qa-test-flow 시작', '클로드 설정 검토 문서', '노션을 옵시디언으로 이전', 'dev-test-flow 실행', '반복 요청 검토 문서 작성', '빌드 실패 조사',
    'Orca 세션 현황 보드 플러그인', '앱 설치 알림 수정', '기기 사용 기록 화면', '리뷰 지적 반영', '규칙 문서 정리', '토큰 사용량 표시', '위젯 새로 고침 오류', '설정 화면 Compose 전환']
  const STATUS = ['GO', 'HOLD', 'DONE', 'GO', 'NO-GO', 'GO', 'DONE', 'GO']
  const REPOS = ['NetmarbleApp', 'JustApp', 'remoteplay-sdk-android']
  const mk = (key, title, agent, status, branch, project = REPOS[0]) => ({ key, callsign: key, status, state: status === 'GO' ? 'working' : 'done', terminalId: key, title, agent, branch, workspace: 'ws', project, tokens: 120000, inStateMs: 60000, totalMs: totalMin * 60000, trace: [0.2, 0.6, 0.4, 0.9, 0.5, 0.7], steps: [] })
  const cons = []
  const links = []
  const coordinators = []
  let k = 0
  groupSizes.forEach((n, gi) => {
    const c = mk('c' + gi, gi ? `오케스트레이션 ${gi + 1}` : 'Orca 워커 오케스트레이션', 'claude', 'GO', '1.10.1/release')
    cons.push(c)
    coordinators.push(c.key)
    for (let i = 0; i < n; i++, k++) {
      const w = mk(`w${gi}_${i}`, TITLES[k % TITLES.length], i % 4 === 3 ? 'codex' : 'claude', STATUS[k % STATUS.length], `feature/task-${k}`)
      cons.push(w)
      links.push({ from: c.key, to: w.key, active: w.status !== 'DONE' })
    }
  })
  for (let i = 0; i < soloCount; i++, k++) cons.push(mk('s' + i, TITLES[k % TITLES.length], 'claude', STATUS[k % STATUS.length], `fix/solo-${i}`, REPOS[(i + 1) % REPOS.length]))
  const quiet = soloCount ? cons[cons.length - 1] : null
  if (quiet) { quiet.status = 'DONE'; quiet.last = '빌드는 통과했고 계측 테스트 3건이 남았습니다.\n다음 차례에 S24로 돌리겠습니다.' }
  // 완료 세션은 첫 하나만 방금 완료(3분 이내, 흔들림)로 두고 나머지는 끝난 지 오래된 완료로 둠
  cons.filter((c) => c.status === 'DONE').slice(1).forEach((c) => { c.inStateMs = 25 * 60000 })

  const TOOLS = [
    ['shell', '셸', '명령 · gradle 컴파일'], ['file', '파일', '읽기 · worker.mjs'], ['search', '코드 검색', '검색 · buildNet'],
    ['skill', '스킬 · commit', '스킬 · commit'], ['agent', '서브에이전트 · 코드 탐색', '서브에이전트 · 코드 탐색'],
    ['web', '웹', '웹 읽기 · docs.orca.dev'], ['mcp', 'MCP · playwright', 'browser_navigate'], ['file', '파일', '수정 · index.html'],
    ['shell', '셸', '명령 · git status --short'], ['shell', '셸', '명령 · node --test tests/network.test.mjs'], ['file', '파일', '읽기 · orca-host.d.ts']
  ]
  const add = (c, running, t = Date.now()) => {
    const [cat, node, text] = TOOLS[Math.floor(Math.random() * TOOLS.length)]
    c.steps.push({ t, text, running, cat, node, end: running ? null : t })
    if (c.steps.length > 30) c.steps.shift()
  }
  for (const c of cons) if (c !== quiet) for (let i = 0; i < 24; i++) add(c, false, Date.now() - (24 - i) * 40000)
  const held = soloCount > 1 ? cons[cons.length - soloCount] : null
  if (held) {
    const t1 = Date.now() - 7 * 60000, t2 = Date.now() - 5 * 60000
    Object.assign(held, { status: 'GO', state: 'working', held: true, heldMs: 4 * 60000, inStateMs: 3 * 3600000, bg: [
      { id: 'b1', t: t1, kind: 'shell', text: '백그라운드 명령 · 훅 건너뜀 알림 집계', cat: 'shell', node: '셸', unsure: true },
      { id: 'a1', t: t2, kind: 'agent', text: '백그라운드 에이전트 · 규칙 문서 대조', cat: 'agent', node: '서브에이전트 · 규칙 문서 대조' }] })
    held.steps.push({ t: t1, text: '명령 · 훅 건너뜀 알림 집계', running: false, cat: 'shell', node: '셸', end: t1, bgId: 'b1' })
    held.steps.sort((x, y) => x.t - y.t)
  }
  setInterval(() => {
    for (const c of cons) {
      if (c.status !== 'GO' || c.held) continue
      for (const s of c.steps.filter((x) => x.running)) if (Math.random() < 0.5) { s.running = false; s.end = Date.now() }
      if (Math.random() < 0.6) add(c, true)
    }
  }, 1500)

  let seq = 100
  const msgs = []
  setInterval(() => {
    if (!links.length) return
    const l = links[Math.floor(Math.random() * links.length)]
    const kinds = [[l.to, l.from, 'escalation', '도움 요청'], [l.to, l.from, 'status', '상태'], [l.from, l.to, 'status', '상태'], [l.to, l.from, 'worker_done', '완료 보고']]
    const [from, to, type, word] = kinds[Math.floor(Math.random() * kinds.length)]
    msgs.push({ seq: ++seq, t: Date.now(), from, to, type, word, subject: '테스트 메일 ' + seq })
  }, 4000)

  // 세션 순서는 워커(fleet.mjs)처럼 상태순. __MC_PREVIEW_SET__('s1', 'DONE')으로 상태를 바꿔 카드 자리 이동을 볼 수 있음
  const ORDER = { HOLD: 0, 'NO-GO': 1, GO: 2, DONE: 3, IDLE: 4 }
  globalThis.__MC_PREVIEW_SET__ = (key, status) => {
    const c = cons.find((x) => x.key === key)
    if (c) Object.assign(c, { status, state: status === 'GO' ? 'working' : 'done', inStateMs: 0 })
  }
  // __MC_PREVIEW_ADD__('새 세션', 'c0')는 세션을 더하고(둘째 값은 코디네이터 key, 없으면 묶음 밖) key를 돌려줌. __MC_PREVIEW_REMOVE__(key)는 뺌
  let added = 0
  globalThis.__MC_PREVIEW_ADD__ = (title, coord) => {
    const c = mk('n' + added, title, 'claude', 'GO', `feature/new-${added++}`)
    add(c, true)
    cons.push(c)
    if (coord) links.push({ from: coord, to: c.key, active: true })
    return c.key
  }
  globalThis.__MC_PREVIEW_REMOVE__ = (key) => {
    const i = cons.findIndex((x) => x.key === key)
    if (i >= 0) cons.splice(i, 1)
    for (let j = links.length - 1; j >= 0; j--) if (links[j].from === key || links[j].to === key) links.splice(j, 1)
  }
  const snap = () => {
    const counts = { GO: 0, HOLD: 0, 'NO-GO': 0, DONE: 0, IDLE: 0 }
    for (const c of cons) counts[c.status]++
    const consoles = cons.map((c, i) => [c, i]).sort((x, y) => ORDER[x[0].status] - ORDER[y[0].status] || x[1] - y[1]).map(([c]) => c)
    return { mode: 'plain', at: Date.now(), elapsedMs: Date.now() - T0 + 3600000, counts, consoles: JSON.parse(JSON.stringify(consoles)), queue: cons.filter((c) => c.status === 'HOLD' || c.status === 'NO-GO'), comms: [], fuel: [] }
  }
  globalThis.__MC_PREVIEW__ = async (name) => name === 'mc.net'
    ? { links, msgs: msgs.slice(-80), dispatches: [], coordinators }
    : snap()
})()
