// 워커의 주기 조회, 저장, 상태 표시줄 갱신, 패널 요청 응답(가짜 조회·시계·타이머로 실행)
import { assert, mockHost, mountWorker, test } from 'orca/testing'
import type { CodexLimits } from './limits'
import type { OverlayResult } from './overlay'
import type { StatusState } from './protocol'
import type { SourceSettings } from './sources'
import { start, type WorkerDeps } from './worker'

const NOW = Date.parse('2026-12-13T13:05:31Z')
const HOUR = 3_600_000

/** 걸어 둔 타이머를 테스트가 직접 실행 */
function fakeTimers() {
  const pending = new Map<number, { handler: () => void; ms: number }>()
  let next = 1
  return {
    pending,
    timers: {
      setTimeout(handler: () => void, ms: number) {
        pending.set(next, { handler, ms })
        return next++
      },
      clearTimeout(handle: unknown) {
        pending.delete(handle as number)
      }
    },
    /** 걸린 타이머 하나를 실행하고 그 조회가 끝날 때까지 대기 */
    async fire(): Promise<number> {
      const [id, entry] = [...pending.entries()][0]
      pending.delete(id)
      entry.handler()
      await new Promise((resolve) => setTimeout(resolve, 0))
      await new Promise((resolve) => setTimeout(resolve, 0))
      return entry.ms
    }
  }
}

const CODEX: CodexLimits = { windows: [{ label: '주간', percent: 20, resetsAt: NOW + 84 * HOUR, minutes: 10_080 }] }

function setup(
  options: {
    settings?: Record<string, number | string>
    storage?: Record<string, unknown>
    results?: Record<string, unknown>
    overlay?: () => Promise<OverlayResult>
    codex?: CodexLimits | null
  } = {}
) {
  const clock = fakeTimers()
  const seen: SourceSettings[] = []
  let codexCalls = 0
  const deps: WorkerDeps = {
    overlay: { toggle: options.overlay ?? (async () => 'shown') },
    now: () => NOW,
    timers: clock.timers,
    sources: {
      async readClaude(settings) {
        seen.push(settings)
        return {
          windows: [{ source: 'claude', account: 'second.user', active: true, limit: '주간', percent: 62, resetsAt: NOW + 32 * HOUR, minutes: 10_080 }],
          errors: []
        }
      },
      async readCodex() {
        codexCalls += 1
        return options.codex === undefined ? CODEX : options.codex
      }
    }
  }
  let stop: (() => void) | null = null
  const host = mockHost({ settings: options.settings, storage: options.storage as never, results: options.results })
  const module = {
    default: async (orca: Parameters<typeof start>[0]) => {
      stop = await start(orca, deps)
    },
    deactivate: () => stop?.()
  }
  return { clock, seen, host, module, codexCalls: () => codexCalls }
}

test('시작 15초 뒤 첫 조회, 그 뒤로 설정한 간격마다 조회하고 결과를 저장', async () => {
  const { clock, host, module, codexCalls } = setup()
  const worker = await mountWorker(module, { host })
  assert.equal([...clock.pending.values()][0].ms, 15_000)
  assert.equal(codexCalls(), 0)

  await clock.fire()
  assert.equal(codexCalls(), 1)
  assert.equal([...clock.pending.values()][0].ms, 5 * 60_000)
  const state = (await worker.request('status.get')) as StatusState
  assert.deepEqual(state.snapshot?.rows.map((row) => row.title), ['second.user · 주간', 'Codex · 주간'])
  assert.equal(state.refreshing, false)
  assert.ok((host.data().storage.snapshot as { rows: unknown[] }).rows.length === 2)
  assert.deepEqual(worker.refusals, [])
  await worker.deactivate()
  assert.equal(clock.pending.size, 0)
})

test('조회가 끝나면 상태 표시줄에 사용률과 가장 위험한 행의 색을 보냄', async () => {
  const { clock, host, module } = setup()
  const worker = await mountWorker(module, { host })
  await clock.fire()
  const calls = host.callsOf('statusBar.update') as { id: string; text: string; tone: string }[]
  assert.equal(calls.at(-1)?.id, 'summary')
  assert.equal(calls.at(-1)?.text, 'Claude 62% · Codex 20%')
  assert.equal(calls.at(-1)?.tone, 'neutral')
  await worker.deactivate()
})

test('Codex 한도 조회 모듈이 없는 PC는 Codex를 조회 실패 없이 빼고 상태 표시줄에 Claude만 보냄', async () => {
  const { clock, host, module } = setup({ codex: null })
  const worker = await mountWorker(module, { host })
  await clock.fire()
  const state = (await worker.request('status.get')) as StatusState
  assert.deepEqual(state.snapshot?.rows.map((row) => row.title), ['second.user · 주간'])
  assert.deepEqual(state.snapshot?.errors, [])
  assert.equal((host.callsOf('statusBar.update').at(-1) as { text: string }).text, 'Claude 62%')
  await worker.deactivate()
})

test('저장된 마지막 결과는 시작하자마자 상태 표시줄과 패널에 보임', async () => {
  const stored = { rows: [], errors: [{ source: 'Codex', message: '시간 초과' }], note: null, fetchedAt: NOW - HOUR }
  const { host, module } = setup({ storage: { snapshot: stored } })
  const worker = await mountWorker(module, { host })
  const state = (await worker.request('status.get')) as StatusState
  assert.equal(state.snapshot?.fetchedAt, NOW - HOUR)
  assert.equal((host.callsOf('statusBar.update')[0] as { text: string }).text, '토큰 조회 실패')
  await worker.deactivate()
})

test('수동 새로 고침은 바로 조회하고 열린 패널에 조회 시작과 끝을 알림', async () => {
  const { clock, host, module, codexCalls } = setup()
  const worker = await mountWorker(module, { host })
  const state = (await worker.request('status.refresh')) as StatusState
  assert.equal(codexCalls(), 1)
  assert.equal(state.snapshot?.rows.length, 2)
  assert.deepEqual(
    worker.posts.map((post) => (post.payload as StatusState).refreshing),
    [true, false]
  )
  // 수동 조회 뒤 다음 자동 조회는 간격만큼 뒤
  assert.deepEqual([...clock.pending.values()].map((entry) => entry.ms), [5 * 60_000])
  await worker.deactivate()
})

test('설정의 간격과 경로를 조회에 반영', async () => {
  const { clock, host, module, seen } = setup({ settings: { refreshMinutes: 10, cswapPath: 'D:/bin/cswap.exe' } })
  const worker = await mountWorker(module, { host })
  await clock.fire()
  assert.equal(seen[0].cswapPath, 'D:/bin/cswap.exe')
  assert.equal([...clock.pending.values()][0].ms, 10 * 60_000)
  const state = (await worker.request('status.get')) as StatusState
  assert.equal(state.refreshMinutes, 10)
  await worker.deactivate()
})

test('사이드바 명령은 오른쪽 사이드바를 토글', async () => {
  const { host, module } = setup({ results: { 'commands.run': { ran: true } } })
  const worker = await mountWorker(module, { host })
  await worker.command('tokenStatus.toggle')
  assert.deepEqual(host.callsOf('commands.run'), [{ action: 'sidebar.right.toggle' }])
  assert.deepEqual(worker.refusals, [])
  await worker.deactivate()
})

test('상태 표시줄을 누르면 Hammerspoon 사용량 오버레이를 여닫음', async () => {
  const results: OverlayResult[] = ['shown', 'hidden']
  const { host, module } = setup({ overlay: async () => results.shift() ?? 'hidden', results: { 'commands.run': { ran: true } } })
  const worker = await mountWorker(module, { host })
  assert.equal(await worker.command('tokenStatus.overlay'), '사용량 오버레이를 열었습니다.')
  assert.equal(await worker.command('tokenStatus.overlay'), '사용량 오버레이를 닫았습니다.')
  assert.deepEqual(host.callsOf('commands.run'), [])
  await worker.deactivate()
})

test('Hammerspoon이 없는 PC에서 상태 표시줄을 누르면 오른쪽 사이드바를 토글', async () => {
  const { host, module } = setup({ overlay: async () => 'unavailable', results: { 'commands.run': { ran: true } } })
  const worker = await mountWorker(module, { host })
  assert.equal(await worker.command('tokenStatus.overlay'), 'Hammerspoon이 없어 토큰 현황 사이드바를 여닫았습니다.')
  assert.deepEqual(host.callsOf('commands.run'), [{ action: 'sidebar.right.toggle' }])
  assert.deepEqual(worker.refusals, [])
  await worker.deactivate()
})

test('오버레이 여닫기가 실패하면 실패 이유를 알리고 사이드바는 건드리지 않음', async () => {
  const { host, module } = setup({
    overlay: async () => {
      throw new Error("attempt to call a nil value (global 'tokenUsageWidgetToggle')")
    },
    results: { 'commands.run': { ran: true } }
  })
  const worker = await mountWorker(module, { host })
  assert.equal(
    await worker.command('tokenStatus.overlay'),
    "사용량 오버레이를 여닫지 못했습니다: attempt to call a nil value (global 'tokenUsageWidgetToggle')"
  )
  assert.deepEqual(host.callsOf('commands.run'), [])
  await worker.deactivate()
})
