// cswap·Codex 결과를 표시 행으로 바꾸는 계산(균등 기준, 소진 예상, 정렬, 상태 표시줄 문구)
import { assert, test } from 'orca/testing'
import { buildSnapshot, cswapWindows, durationLabel, fitTooltip, kstLabel, statusBarItem, TOOLTIP_MAX, toRow, type WindowInput } from './limits'

const NOW = Date.parse('2026-12-13T13:05:31Z')
const HOUR = 3_600_000
const WEEK = 10_080

/** `cswap list --json` 형식(계정 이메일은 가짜) */
const CSWAP = {
  accounts: [
    {
      number: 1,
      email: 'first.user@example.com',
      active: false,
      usageStatus: 'ok',
      usage: {
        fiveHour: { pct: 0.0 },
        sevenDay: {
          pct: 44.0,
          resetsAt: '2026-12-17T22:59:59.666747+00:00',
          expectedPct: 37.0,
          projectedExhaustionAt: '2026-12-16T20:07:07Z',
          willLastToReset: false
        },
        scoped: [{ pct: 0.0, resetsAt: '2026-12-17T23:00:00+00:00', expectedPct: 37.0, willLastToReset: true, name: 'Fable' }]
      }
    },
    {
      number: 2,
      email: 'second.user@example.com',
      active: true,
      usageStatus: 'ok',
      usage: {
        fiveHour: { pct: 44.0, resetsAt: '2026-12-13T13:29:59.857626+00:00' },
        sevenDay: {
          pct: 62.0,
          resetsAt: '2026-12-14T20:59:59.857650+00:00',
          expectedPct: 81.0,
          projectedExhaustionAt: '2026-12-17T00:30:12Z',
          willLastToReset: true
        }
      }
    },
    { number: 3, email: 'third.user@example.com', active: false, usageStatus: 'expired' }
  ]
}

const window = (overrides: Partial<WindowInput>): WindowInput => ({
  source: 'codex',
  account: 'Codex',
  active: true,
  limit: '주간',
  percent: 50,
  resetsAt: NOW + 3.5 * 24 * HOUR,
  minutes: WEEK,
  ...overrides
})

test('cswap 계정마다 5시간, 주간, 모델별 주간 창을 읽고 상태가 ok가 아닌 계정은 조회 실패로 분리', () => {
  const { windows, errors } = cswapWindows(CSWAP)
  assert.deepEqual(
    windows.map((item) => `${item.account} ${item.limit} ${item.percent} ${item.active}`),
    [
      'first.user 5시간 0 false',
      'first.user 주간 44 false',
      'first.user Fable 주간 0 false',
      'second.user 5시간 44 true',
      'second.user 주간 62 true'
    ]
  )
  assert.deepEqual(errors, [{ source: 'Claude third.user', message: '사용량 상태 expired' }])
  assert.equal(windows[1].exhaustAt, Date.parse('2026-12-16T20:07:07Z'))
  assert.equal(windows[1].willLast, false)
})

test('accounts가 없는 cswap 응답은 예외', () => {
  assert.throws(() => cswapWindows({}), /accounts/)
})

test('초기화 시각은 한국 시간과 요일, 초 단위 오차는 가까운 분으로 반올림', () => {
  assert.equal(kstLabel(Date.parse('2026-12-14T20:59:59.857Z')), '12/15(화) 06:00')
  assert.equal(kstLabel(Date.parse('2026-12-13T13:29:00Z')), '12/13(일) 22:29')
})

test('남은 시간은 일과 시간, 시간과 분, 분 단위로 표시', () => {
  assert.equal(durationLabel(31 * HOUR + 54 * 60_000), '1일 7시간')
  assert.equal(durationLabel(48 * HOUR), '2일')
  assert.equal(durationLabel(3 * HOUR + 20 * 60_000), '3시간 20분')
  assert.equal(durationLabel(24 * 60_000), '24분')
})

test('cswap이 초기화 전 소진을 예상하면 빨강 행으로 소진 예상 시각 표시', () => {
  const row = toRow(cswapWindows(CSWAP).windows[1], NOW)
  assert.equal(row.risk, 'danger')
  assert.equal(row.trend, '빠름 · 12/17(목) 05:07쯤 소진 예상')
  assert.match(row.detail, /^균등 기준 37% · 초기화 12\/18\(금\) 08:00 \(4일 9시간 뒤\)$/)
})

test('cswap이 초기화까지 버틴다고 하면 초록 행으로 선형 예상 사용률 표시', () => {
  const row = toRow(cswapWindows(CSWAP).windows[4], NOW)
  assert.equal(row.risk, 'success')
  assert.equal(row.trend, '여유 · 초기화까지 버팀 (예상 77%)')
})

test('Codex 창은 균등 기준과 소진 예상을 선형으로 계산', () => {
  // 7일 창의 절반이 지났는데 60% 사용: 균등 기준 50%, 약 5.8일째 소진
  const fast = toRow(window({ percent: 60 }), NOW)
  assert.equal(fast.risk, 'danger')
  assert.match(fast.detail, /^균등 기준 50% /)
  assert.equal(fast.exhaustAt, NOW - 3.5 * 24 * HOUR + (3.5 * 24 * HOUR * 100) / 60)
  // 절반이 지났는데 40% 사용: 초기화 때 약 80%, 80% 미만 사용률이라 초록
  const slow = toRow(window({ percent: 40 }), NOW)
  assert.equal(slow.risk, 'success')
  assert.equal(slow.trend, '여유 · 초기화까지 버팀 (예상 80%)')
})

test('80% 이상이면 초기화까지 버텨도 노랑', () => {
  const row = toRow(window({ percent: 85, resetsAt: NOW + 2 * HOUR }), NOW)
  assert.equal(row.risk, 'warning')
})

test('창 시작 직후는 소진 예상을 보류하고, 미사용과 초기화가 지난 창은 회색', () => {
  const early = toRow(window({ percent: 3, resetsAt: NOW + WEEK * 60_000 - HOUR }), NOW)
  assert.equal(early.risk, 'neutral')
  assert.equal(early.trend, '창 시작 직후라 추정 보류')
  const unused = toRow(window({ percent: 0 }), NOW)
  assert.equal(unused.trend, '이번 창에서 아직 사용 안 함')
  const expired = toRow(window({ percent: 30, resetsAt: NOW - 1 }), NOW)
  assert.deepEqual([expired.percent, expired.trend, expired.risk], [0, '사용 안 함', 'neutral'])
  const noReset = toRow(window({ percent: 0, resetsAt: null, minutes: 300 }), NOW)
  assert.equal(noReset.detail, '창 시작 전')
})

test('100% 사용은 한도 소진으로 맨 위', () => {
  const row = toRow(window({ percent: 100 }), NOW)
  assert.deepEqual([row.risk, row.trend], ['danger', '한도 소진'])
})

test('스냅숏은 소진 위험 순으로 정렬하고 조회 실패와 Codex 크레딧 안내를 담음', () => {
  const snapshot = buildSnapshot(
    {
      claude: cswapWindows(CSWAP),
      codex: {
        windows: [
          { label: '주간', percent: 20, resetsAt: NOW + 3.5 * 24 * HOUR, minutes: WEEK },
          { label: '5시간', percent: 90, resetsAt: NOW + HOUR, minutes: 300 }
        ],
        resetCredits: [NOW - 1, NOW + 48 * HOUR]
      }
    },
    NOW
  )
  assert.deepEqual(
    snapshot.rows.map((row) => row.title),
    [
      'Codex · 5시간',
      'first.user · 주간',
      'second.user · 주간',
      'Codex · 주간',
      'second.user · 5시간',
      'first.user · 5시간',
      'first.user · Fable 주간'
    ]
  )
  assert.equal(snapshot.errors.length, 1)
  assert.equal(snapshot.note, 'Codex 무료 초기화 1회 보유 · 가장 빠른 만료 12/15(화) 22:06')
})

test('원본 하나가 실패하면 그 원본만 조회 실패로 남김', () => {
  const snapshot = buildSnapshot({ claude: { error: 'cswap 실행 파일 없음: cswap' }, codex: { windows: [] } }, NOW)
  assert.deepEqual(snapshot.errors, [{ source: 'Claude', message: 'cswap 실행 파일 없음: cswap' }])
  assert.equal(snapshot.rows.length, 0)
})

test('상태 표시줄은 사용 중인 Claude 계정과 Codex의 최고 사용률, 색은 가장 위험한 행', () => {
  const snapshot = buildSnapshot(
    { claude: cswapWindows(CSWAP), codex: { windows: [{ label: '주간', percent: 20, resetsAt: NOW + 3.5 * 24 * HOUR, minutes: WEEK }] } },
    NOW
  )
  const item = statusBarItem(snapshot)
  assert.equal(item.text, 'Claude 62% · Codex 20%')
  assert.equal(item.tone, 'danger')
  const lines = item.tooltip.split('\n')
  assert.equal(lines[0], 'Claude third.user 조회 실패: 사용량 상태 expired')
  assert.match(lines[1], /^first\.user · 주간 44% · 빠름/)
  // 사용률 0%인 한도는 tooltip에서 뺌
  assert.ok(!item.tooltip.includes('Fable'))
  assert.ok(item.tooltip.length <= TOOLTIP_MAX)
})

test('Codex 행도 Codex 조회 실패도 없으면 상태 표시줄에 Claude만 표시', () => {
  const item = statusBarItem(buildSnapshot({ claude: cswapWindows(CSWAP) }, NOW))
  assert.equal(item.text, 'Claude 62%')
  // Codex 조회가 실패한 PC는 Codex를 쓰는 PC라 실패를 드러냄
  assert.equal(statusBarItem(buildSnapshot({ claude: cswapWindows(CSWAP), codex: { error: '시간 초과' } }, NOW)).text, 'Claude 62% · Codex -')
})

test('tooltip이 길면 위험한 줄부터 담고 나머지는 개수로 표시', () => {
  const lines = Array.from({ length: 8 }, (_, index) => `${index}번 계정 · 주간 50% · ${'가'.repeat(40)}`)
  const tooltip = fitTooltip(lines)
  assert.ok(tooltip.length <= TOOLTIP_MAX, String(tooltip.length))
  assert.ok(tooltip.startsWith('0번 계정'))
  assert.match(tooltip, /\n외 \d개는 패널에서 확인$/)
  assert.equal(fitTooltip(['짧은 줄']), '짧은 줄')
  assert.equal(fitTooltip(['가'.repeat(300)]).length, TOOLTIP_MAX)
})

test('행이 하나도 없으면 상태 표시줄에 조회 실패', () => {
  const item = statusBarItem(buildSnapshot({ claude: { error: 'x' }, codex: { error: 'y' } }, NOW))
  assert.equal(item.text, '토큰 조회 실패')
  assert.equal(item.tooltip, 'Claude: x\nCodex: y')
})
