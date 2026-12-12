// Indented tree as nested HTML lists: coordinator -> workers -> nested workers. Any depth fits a
// narrow sidebar, and a node's details expand inline under it.
// Exposes window.SGGraph = { render, ago, duration, toMs, glyph, nodeMs, esc, hostLines, updatedLabel,
// updatedTitle, createLoader, phaseLabel }.
;(function () {
  function toMs(v) {
    if (typeof v === 'number') return v
    if (typeof v !== 'string' || !v) return NaN
    return Date.parse(v.indexOf('T') > 0 ? v : v.replace(' ', 'T') + 'Z')
  }

  function ago(v, now) {
    var t = toMs(v)
    if (!isFinite(t)) return ''
    var s = Math.max(0, ((now === undefined ? Date.now() : now) - t) / 1000)
    if (s < 60) return Math.round(s) + '초 전'
    if (s < 3600) return Math.round(s / 60) + '분 전'
    if (s < 86400) return Math.round(s / 3600) + '시간 전'
    return Math.round(s / 86400) + '일 전'
  }

  // Same output as formatDuration in src/model.ts.
  function duration(ms) {
    if (!isFinite(ms) || ms < 0) return ''
    var s = Math.floor(ms / 1000)
    if (s < 60) return s + '초'
    var m = Math.floor(s / 60)
    if (m < 60) return m + '분 ' + (s % 60) + '초'
    var h = Math.floor(m / 60)
    if (h < 24) return h + '시간 ' + (m % 60 < 10 ? '0' : '') + (m % 60) + '분'
    return Math.floor(h / 24) + '일 ' + (h % 24) + '시간'
  }

  /** Running: elapsed so far. Settled: completed - created. */
  function nodeMs(n, now) {
    var start = toMs(n.createdAt)
    return n.phase === 'running' ? (now === undefined ? Date.now() : now) - start : toMs(n.completedAt) - start
  }

  /** Status lines for hosts that are not ok or only partially loaded. */
  function hostLines(hostStatus, now) {
    var out = []
    ;(hostStatus || []).forEach(function (s) {
      if (s.state === 'stale' || s.state === 'error') {
        var retry = s.retryAt > now ? ', ' + Math.max(1, Math.round((s.retryAt - now) / 1000)) + '초 뒤 다시 시도' : ''
        out.push(s.host + ': ' + (s.reason || '연결 안 됨') + retry)
      } else if (s.state === 'loading') {
        out.push(s.host + ': 불러오는 중…')
      }
      if (s.partial) out.push(s.host + ': 최근 워커 100개만 보여 주며 그 전 워커는 빠졌을 수 있음')
    })
    return out
  }

  function updatedLabel(hostStatus, now) {
    if (!hostStatus || !hostStatus.length) return ''
    var min = Infinity
    for (var i = 0; i < hostStatus.length; i++) {
      var t = hostStatus[i].okAt
      if (typeof t !== 'number') return '아직 불러오지 않음'
      if (t < min) min = t
    }
    return ago(min, now) + ' 갱신'
  }

  function updatedTitle(hostStatus) {
    return (hostStatus || []).map(function (s) {
      return s.host + ': ' + (typeof s.okAt === 'number' ? ago(s.okAt) : '아직 불러오지 않음')
    }).join('\n')
  }

  /**
   * One request at a time. Hidden panels never request (and never force); they remember to refresh when
   * shown again. Calls during a request collapse into one follow-up request.
   */
  function createLoader(o) {
    var busy = false, again = false, againForce = false, skipped = false
    function load(force) {
      if (o.isHidden()) { skipped = true; return }
      if (busy) { again = true; againForce = againForce || !!force; return }
      busy = true
      var p
      try { p = Promise.resolve(o.request({ force: !!force })) } catch (e) { p = Promise.reject(e) }
      p.then(o.onSnap, o.onError).then(function () {}, function () {}).then(function () {
        busy = false
        if (again) {
          var f = againForce
          again = false
          againForce = false
          load(f)
        }
      })
    }
    function visible() {
      if (skipped) { skipped = false; load(false) }
    }
    return { load: load, visible: visible }
  }

  function fmtTime(v) {
    var t = toMs(v)
    return isFinite(t) ? new Date(t).toLocaleString() : '—'
  }

  // One glyph per phase next to the coloured dot, so state never relies on colour alone.
  var GLYPHS = {
    running: '<svg class="gl spin" viewBox="0 0 12 12" aria-hidden="true"><path d="M6 1.5a4.5 4.5 0 1 1-4.5 4.5" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>',
    idle: '<svg class="gl" viewBox="0 0 12 12" aria-hidden="true"><path d="M4 2.5v7M8 2.5v7" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>',
    done: '<svg class="gl" viewBox="0 0 12 12" aria-hidden="true"><path d="M2.2 6.4l2.4 2.4 5.2-5.6" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    failed: '<svg class="gl" viewBox="0 0 12 12" aria-hidden="true"><path d="M3 3l6 6M9 3l-6 6" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'
  }
  // 상태 값(running·idle·done·failed)의 화면 표기, idle은 작업을 마쳤지만 워커 탭이 열려 있는 상태
  var PHASE_LABELS = { running: '작업 중', idle: '탭 열림', done: '완료', failed: '실패' }
  function phaseLabel(phase) {
    return PHASE_LABELS[phase] || phase
  }

  function glyph(phase) {
    return '<span class="st ' + esc(phase) + '"><i class="dot ' + esc(phase) + '"></i>' + (GLYPHS[phase] || '') + '</span>'
  }

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"]/g, function (ch) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[ch] })
  }

  function h(tag, cls, html) {
    var n = document.createElement(tag)
    if (cls) n.className = cls
    if (html != null) n.innerHTML = html
    return n
  }

  function detail(n, opts) {
    var d = h('div', 'detail')
    var rows = [
      ['디스패치', '<code>' + esc(n.id) + '</code><button class="copy" data-copy="' + esc(n.id) + '" title="디스패치 ID 복사">복사</button>'],
      ['작업', n.taskId ? '<code>' + esc(n.taskId) + '</code>' : '—'],
      ['터미널', n.terminal ? '<code>' + esc(n.terminal) + '</code>' : '—'],
      ['에이전트', esc(n.agent || '에이전트') + (n.model ? ' · ' + esc(n.model) : '')],
      ['시작', n.loading ? '불러오는 중…' : esc(fmtTime(n.createdAt))],
      ['끝남', n.loading ? '불러오는 중…' : n.phase === 'running' ? '작업 중' : esc(fmtTime(n.completedAt))],
      ['걸린 시간', n.loading ? '불러오는 중…' : esc(duration(nodeMs(n)) || '—')],
      ['후속 요청', esc(n.followUps || 0)]
    ]
    if (n.result) rows.splice(2, 0, ['결과', esc(n.result)])
    if (n.host && n.host !== 'local') rows.push(['호스트', esc(n.host)])
    var dl = h('dl')
    rows.forEach(function (r) { dl.innerHTML += '<dt>' + r[0] + '</dt><dd>' + r[1] + '</dd>' })
    d.appendChild(dl)
    if (n.terminal && (n.phase === 'running' || n.phase === 'idle')) {
      var b = h('button', 'focus', '터미널로 이동')
      b.addEventListener('click', function (ev) { ev.stopPropagation(); opts.focus(n) })
      d.appendChild(b)
    }
    d.addEventListener('click', function (ev) {
      var c = ev.target.closest('.copy')
      if (c) { ev.stopPropagation(); opts.copy(c.dataset.copy) }
    })
    return d
  }

  function nodeLi(n, opts) {
    var li = h('li', n.phase + (n.ctx ? ' ctx' : '') + (n.loading ? ' loading' : ''))
    var key = (n.host || '') + ':' + n.id
    var open = opts.isOpen(key)
    var card = h('div', 'card ' + n.phase + (n.loading ? ' loading' : ''))
    card.setAttribute('role', 'button')
    card.setAttribute('tabindex', '0')
    card.setAttribute('aria-expanded', open ? 'true' : 'false')
    card.dataset.key = key
    var bits = ['<span class="ph">' + esc(phaseLabel(n.phase)) + '</span>']
    var ms = nodeMs(n)
    if (n.loading) bits.push('불러오는 중…')
    else if (n.phase === 'running') bits.push('<span class="dur" data-start="' + esc(toMs(n.createdAt)) + '">' + esc(duration(ms)) + '</span>')
    else if (duration(ms)) bits.push('<span class="dur">' + esc(duration(ms)) + '</span>')
    if (!n.loading) {
      bits.push(esc(n.agent || '에이전트'))
      if (n.model) bits.push(esc(n.model))
    }
    if (n.followUps) bits.push('후속 요청 ' + esc(n.followUps) + '개')
    var result = n.result ? '<div class="res">' + esc(n.result) + '</div>' : ''
    card.innerHTML = glyph(n.phase) + '<div class="txt"><div class="title">' + esc(n.title) + '</div>' + result + '<div class="sub">' + bits.join(' · ') + '</div></div>'
    card.title = n.title + (n.result ? '\n결과: ' + n.result : '') + '\n' + n.id + '\n상태: ' + phaseLabel(n.phase) + ' (' + n.status + ')\n' +
      (n.phase === 'running' ? ago(n.createdAt) + ' 시작' : (n.completedAt ? ago(n.completedAt) + ' 끝남' : ago(n.createdAt) + ' 시작'))
    function toggle() { opts.toggle(key) }
    card.addEventListener('click', toggle)
    card.addEventListener('keydown', function (ev) { if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); toggle() } })
    li.appendChild(card)
    if (open) li.appendChild(detail(n, opts))
    if (n.children && n.children.length) li.appendChild(list(n.children, opts))
    return li
  }

  function list(nodes, opts) {
    var ul = h('ul')
    nodes.forEach(function (c) { ul.appendChild(nodeLi(c, opts)) })
    return ul
  }

  /** opts: { roots, focus(node), copy(text), isOpen(key), toggle(key) } */
  function render(run, opts) {
    var tree = h('ul', 'tree')
    var li = h('li', 'root')
    var card = h('div', 'card root', '<div class="txt"><div class="title">코디네이터</div><div class="sub">' + esc(run.coordinator || '메인 에이전트') + '</div></div>')
    card.title = '코디네이터 ' + (run.coordinator || '')
    li.appendChild(card)
    var roots = opts.roots || run.roots
    if (roots.length) li.appendChild(list(roots, opts))
    tree.appendChild(li)
    return tree
  }

  window.SGGraph = { render: render, ago: ago, duration: duration, toMs: toMs, glyph: glyph, nodeMs: nodeMs, esc: esc,
    hostLines: hostLines, updatedLabel: updatedLabel, updatedTitle: updatedTitle, createLoader: createLoader, phaseLabel: phaseLabel }
})()
