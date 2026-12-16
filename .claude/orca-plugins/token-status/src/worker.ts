// 토큰 현황 워커: 정해진 간격으로 cswap·Codex 한도를 읽어 상태 표시줄과 열린 패널에 보냄
//
// 상태 표시줄 항목이 있는 플러그인은 켜져 있는 동안 Orca가 워커를 계속 띄워 두므로 패널을 닫아도 주기 조회가 이어짐.
// Codex 조회는 매번 codex app-server 프로세스를 띄우므로 간격을 2분 아래로 내리지 않음(manifest minimum).
import type { OrcaWorkerApi } from 'orca/worker'
import { buildSnapshot, statusBarItem } from './limits'
import { realOverlay, type Overlay } from './overlay'
import type { StatusSnapshot, StatusState } from './protocol'
import { realSources, type SourceSettings, type Sources } from './sources'

const SNAPSHOT_KEY = 'snapshot'
const STATUS_BAR_ITEM = 'summary'
const DEFAULT_REFRESH_MINUTES = 5
const MIN_REFRESH_MINUTES = 2
/** Orca 시작 직후 다른 플러그인·세션 복원과 겹치지 않도록 첫 조회를 미룸 */
const FIRST_REFRESH_DELAY_MS = 15_000

type Timers = {
  setTimeout(handler: () => void, ms: number): unknown
  clearTimeout(handle: unknown): void
}

export type WorkerDeps = { sources: Sources; overlay: Overlay; now: () => number; timers: Timers }

const realDeps: WorkerDeps = {
  sources: realSources,
  overlay: realOverlay,
  now: () => Date.now(),
  timers: { setTimeout: (handler, ms) => setTimeout(handler, ms), clearTimeout: (handle) => clearTimeout(handle as ReturnType<typeof setTimeout>) }
}

let stop: (() => void) | null = null

const errorMessage = (error: unknown) => (error instanceof Error ? error.message : String(error))

function isSnapshot(value: unknown): value is StatusSnapshot {
  return typeof value === 'object' && value !== null && Array.isArray((value as StatusSnapshot).rows)
}

/** 의존성을 받아 워커를 시작(테스트는 가짜 조회·시계·타이머를 넘김) */
export async function start(orca: OrcaWorkerApi, deps: WorkerDeps): Promise<() => void> {
  const stored = await orca.storage.get(SNAPSHOT_KEY)
  let snapshot: StatusSnapshot | null = isSnapshot(stored) ? stored : null
  let refreshing: Promise<void> | null = null
  let refreshMinutes = DEFAULT_REFRESH_MINUTES
  let settings: SourceSettings = { cswapPath: '', codexLimitsModule: '~/home-agent/briefing/ai-limits.mjs' }
  let timer: unknown = null
  let stopped = false

  const state = (): StatusState => ({ snapshot, refreshing: refreshing !== null, refreshMinutes })
  const publish = () => orca.panels.post('status.changed', state())

  async function updateStatusBar(): Promise<void> {
    if (!snapshot) {
      return
    }
    const item = statusBarItem(snapshot)
    try {
      await orca.host.call('statusBar.update', { id: STATUS_BAR_ITEM, icon: 'gauge', ...item })
    } catch (error) {
      orca.log(`statusBar.update 실패: ${errorMessage(error)}`)
    }
  }

  async function loadSettings(): Promise<void> {
    const values = await orca.settings.get().catch(() => ({}) as Record<string, unknown>)
    const minutes = Number(values.refreshMinutes)
    refreshMinutes = Number.isFinite(minutes) && minutes >= MIN_REFRESH_MINUTES ? Math.round(minutes) : DEFAULT_REFRESH_MINUTES
    settings = {
      cswapPath: typeof values.cswapPath === 'string' ? values.cswapPath : '',
      codexLimitsModule: typeof values.codexLimitsModule === 'string' ? values.codexLimitsModule : settings.codexLimitsModule
    }
  }

  function schedule(ms: number): void {
    if (stopped) {
      return
    }
    if (timer !== null) {
      deps.timers.clearTimeout(timer)
    }
    timer = deps.timers.setTimeout(() => {
      timer = null
      void refresh().finally(() => schedule(refreshMinutes * 60_000))
    }, ms)
  }

  /** 두 원본을 함께 조회(이미 조회 중이면 그 조회를 기다림) */
  function refresh(): Promise<void> {
    if (refreshing) {
      return refreshing
    }
    refreshing = (async () => {
      const [claude, codex] = await Promise.all([
        deps.sources.readClaude(settings).catch((error) => ({ error: errorMessage(error) })),
        deps.sources.readCodex(settings).catch((error) => ({ error: errorMessage(error) }))
      ])
      snapshot = buildSnapshot({ claude, codex: codex ?? undefined }, deps.now())
      for (const error of snapshot.errors) {
        orca.log(`${error.source} 조회 실패: ${error.message}`)
      }
      await orca.storage.set(SNAPSHOT_KEY, snapshot).catch((error) => orca.log(`저장 실패: ${errorMessage(error)}`))
      await updateStatusBar()
    })().finally(() => {
      refreshing = null
      publish()
    })
    // refreshing을 채운 뒤 알려야 패널이 조회 중으로 그림
    publish()
    return refreshing
  }

  await loadSettings()
  const settingsWatch = orca.settings.onDidChange(() => {
    void loadSettings().then(() => {
      publish()
      schedule(refreshMinutes * 60_000)
    })
  })

  orca.panels.handle('status.get', () => state())
  orca.panels.handle('status.refresh', async () => {
    await refresh()
    // 수동 조회 뒤 자동 조회 간격을 다시 셈
    schedule(refreshMinutes * 60_000)
    return state()
  })
  orca.commands.register('tokenStatus.toggle', async () => {
    await orca.host.call('commands.run', { action: 'sidebar.right.toggle' })
  })
  // 상태 표시줄 클릭: Hammerspoon 사용량 오버레이 여닫기, Hammerspoon이 없는 PC(Windows 등)는 사이드바 토글
  orca.commands.register('tokenStatus.overlay', async () => {
    try {
      const result = await deps.overlay.toggle()
      if (result === 'unavailable') {
        await orca.host.call('commands.run', { action: 'sidebar.right.toggle' })
        return 'Hammerspoon이 없어 토큰 현황 사이드바를 여닫았습니다.'
      }
      return result === 'shown' ? '사용량 오버레이를 열었습니다.' : '사용량 오버레이를 닫았습니다.'
    } catch (error) {
      orca.log(`사용량 오버레이 여닫기 실패: ${errorMessage(error)}`)
      return `사용량 오버레이를 여닫지 못했습니다: ${errorMessage(error)}`
    }
  })
  orca.commands.register('tokenStatus.refresh', async () => {
    await refresh()
    schedule(refreshMinutes * 60_000)
    return '토큰 현황을 새로 고쳤습니다.'
  })

  // 저장된 마지막 결과를 먼저 표시하고 첫 조회는 잠시 뒤
  await updateStatusBar()
  schedule(FIRST_REFRESH_DELAY_MS)

  return () => {
    stopped = true
    settingsWatch.dispose()
    if (timer !== null) {
      deps.timers.clearTimeout(timer)
    }
  }
}

export default async function activate(orca: OrcaWorkerApi): Promise<void> {
  stop = await start(orca, realDeps)
}

export function deactivate(): void {
  stop?.()
  stop = null
}
