// cswap·Codex 조회 결과를 패널과 상태 표시줄이 그대로 그리는 행으로 바꾸는 순수 함수 모음
// (프로세스 실행은 sources.ts, 주기·저장은 worker.ts)
import type { LimitRow, Risk, SourceError, StatusSnapshot } from './protocol'

const MINUTE_MS = 60_000
const HOUR_MS = 60 * MINUTE_MS
const DAY_MS = 24 * HOUR_MS
const FIVE_HOUR_MINUTES = 300
const WEEK_MINUTES = 10_080
/** 창 길이의 이 비율보다 덜 지났으면 표본이 적어 소진 예상 보류 */
const MIN_ELAPSED_RATIO = 0.05
/** 이 사용률 이상이면 초기화까지 버텨도 노랑 */
const WARN_PERCENT = 80

/** 한 한도 창의 입력값(사용률과 창 정보, cswap이 계산해 준 예상치는 있으면 사용) */
export type WindowInput = {
  source: 'claude' | 'codex'
  account: string
  active: boolean
  limit: string
  percent: number
  resetsAt: number | null
  minutes: number
  expectedPercent?: number | null
  exhaustAt?: number | null
  willLast?: boolean | null
}

/** `cswap list --json`의 계정 하나에서 쓰는 필드 */
type CswapWindow = {
  pct?: number
  resetsAt?: string
  expectedPct?: number
  projectedExhaustionAt?: string
  willLastToReset?: boolean
  name?: string
}
type CswapAccount = {
  number?: number
  email?: string
  active?: boolean
  usageStatus?: string
  usage?: { fiveHour?: CswapWindow; sevenDay?: CswapWindow; scoped?: CswapWindow[] }
}

/** readCodexLimits 결과 */
export type CodexLimits = {
  windows: { label: string; percent: number; resetsAt: number; minutes: number }[]
  resetCredits?: number[]
}

const parseTime = (value: string | undefined): number | null => {
  const ms = value ? Date.parse(value) : NaN
  return Number.isFinite(ms) ? ms : null
}

/** 이메일 앞부분(회사 계정 둘을 구분하는 이름) */
export function accountName(account: CswapAccount): string {
  const local = account.email?.split('@')[0]
  return local || `계정 ${account.number ?? '?'}`
}

/** cswap 계정 목록을 창 입력과 계정별 조회 실패로 변환 */
export function cswapWindows(json: unknown): { windows: WindowInput[]; errors: SourceError[] } {
  const accounts = (json as { accounts?: CswapAccount[] })?.accounts
  if (!Array.isArray(accounts)) {
    throw new Error('cswap 응답에 accounts 없음')
  }
  const windows: WindowInput[] = []
  const errors: SourceError[] = []
  for (const account of accounts) {
    const name = accountName(account)
    const usage = account.usage
    if (account.usageStatus !== 'ok' || !usage) {
      errors.push({ source: `Claude ${name}`, message: `사용량 상태 ${account.usageStatus ?? '없음'}` })
      continue
    }
    const base = { source: 'claude' as const, account: name, active: account.active === true }
    const entries: [string, number, CswapWindow | undefined][] = [
      ['5시간', FIVE_HOUR_MINUTES, usage.fiveHour],
      ['주간', WEEK_MINUTES, usage.sevenDay],
      ...(usage.scoped ?? []).map((scoped): [string, number, CswapWindow] => [`${scoped.name ?? '모델'} 주간`, WEEK_MINUTES, scoped])
    ]
    for (const [limit, minutes, window] of entries) {
      if (!window || typeof window.pct !== 'number') {
        continue
      }
      windows.push({
        ...base,
        limit,
        minutes,
        percent: Math.round(window.pct),
        resetsAt: parseTime(window.resetsAt),
        expectedPercent: typeof window.expectedPct === 'number' ? window.expectedPct : null,
        exhaustAt: parseTime(window.projectedExhaustionAt),
        willLast: typeof window.willLastToReset === 'boolean' ? window.willLastToReset : null
      })
    }
  }
  return { windows, errors }
}

/** Codex 한도를 창 입력으로 변환 */
export function codexWindows(limits: CodexLimits): WindowInput[] {
  return limits.windows.map((window) => ({
    source: 'codex',
    account: 'Codex',
    active: true,
    limit: window.label,
    percent: Math.round(window.percent),
    resetsAt: window.resetsAt,
    minutes: window.minutes
  }))
}

const KST = 'Asia/Seoul'

/** 한국 시간 `12/15(월) 06:00`, 초 단위 오차로 07:59:59.8처럼 오는 값은 가까운 분으로 반올림 */
export function kstLabel(ms: number): string {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('ko-KR', {
      timeZone: KST,
      month: 'numeric',
      day: 'numeric',
      weekday: 'short',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23'
    })
      .formatToParts(new Date(ms + 30_000))
      .map((part) => [part.type, part.value])
  )
  return `${parts.month}/${parts.day}(${parts.weekday}) ${parts.hour}:${parts.minute}`
}

/** 남은 시간 `1일 7시간`·`3시간 20분`·`24분` */
export function durationLabel(ms: number): string {
  const minutes = Math.max(0, Math.round(ms / MINUTE_MS))
  if (minutes >= DAY_MS / MINUTE_MS) {
    const days = Math.floor(minutes / (DAY_MS / MINUTE_MS))
    const hours = Math.floor((minutes % (DAY_MS / MINUTE_MS)) / 60)
    return hours ? `${days}일 ${hours}시간` : `${days}일`
  }
  if (minutes >= 60) {
    const rest = minutes % 60
    return rest ? `${Math.floor(minutes / 60)}시간 ${rest}분` : `${Math.floor(minutes / 60)}시간`
  }
  return `${minutes}분`
}

/**
 * 창 하나를 표시 행으로 변환
 *
 * cswap이 준 균등 기준·소진 예상은 그대로 쓰고, 없으면(Codex, Claude 5시간 창) 지금까지의 평균 속도가
 * 이어진다고 보고 선형으로 계산. 창 시작 직후는 표본이 적어 소진 예상을 보류.
 */
export function toRow(input: WindowInput, now: number): LimitRow {
  const key = `${input.source}:${input.account}:${input.limit}`
  const title = `${input.account} · ${input.limit}`
  // 쓰지 않아 새 창이 시작되지 않았거나 초기화 시각이 이미 지난 창
  if (input.resetsAt === null || input.resetsAt <= now) {
    return {
      key, title, source: input.source, active: input.active, percent: 0, risk: 'neutral',
      trend: '사용 안 함', detail: '창 시작 전', exhaustAt: null, margin: 0
    }
  }
  const length = input.minutes * MINUTE_MS
  const elapsed = Math.min(length, Math.max(0, now - (input.resetsAt - length)))
  const expected = input.expectedPercent ?? Math.round((elapsed / length) * 100)
  const resetText = `초기화 ${kstLabel(input.resetsAt)} (${durationLabel(input.resetsAt - now)} 뒤)`
  const detail = `균등 기준 ${Math.round(expected)}% · ${resetText}`
  const base = { key, title, source: input.source, active: input.active, percent: input.percent, detail, margin: input.percent - expected }

  let exhaustAt: number | null = null
  let projected: number | null = null
  if (input.willLast === false && input.exhaustAt) {
    exhaustAt = input.exhaustAt
  } else if (input.willLast !== true && input.percent > 0 && elapsed >= length * MIN_ELAPSED_RATIO) {
    const linear = input.resetsAt - length + (elapsed * 100) / input.percent
    exhaustAt = linear < input.resetsAt ? linear : null
  }
  if (exhaustAt === null && input.percent > 0 && elapsed >= length * MIN_ELAPSED_RATIO) {
    projected = Math.min(99, Math.round((input.percent * length) / elapsed))
  }

  if (input.percent <= 0) {
    return { ...base, risk: 'neutral', trend: '이번 창에서 아직 사용 안 함', exhaustAt: null }
  }
  if (input.percent >= 100) {
    return { ...base, risk: 'danger', trend: '한도 소진', exhaustAt: now }
  }
  if (exhaustAt !== null && exhaustAt < input.resetsAt) {
    return { ...base, risk: 'danger', trend: `빠름 · ${kstLabel(exhaustAt)}쯤 소진 예상`, exhaustAt }
  }
  if (input.percent > 0 && elapsed < length * MIN_ELAPSED_RATIO && input.willLast !== true) {
    return { ...base, risk: 'neutral', trend: '창 시작 직후라 추정 보류', exhaustAt: null }
  }
  const risk: Risk = input.percent >= WARN_PERCENT ? 'warning' : 'success'
  const trend = projected !== null ? `여유 · 초기화까지 버팀 (예상 ${projected}%)` : '여유 · 초기화까지 버팀'
  return { ...base, risk, trend, exhaustAt: null }
}

const RISK_ORDER: Record<Risk, number> = { danger: 0, warning: 1, success: 2, neutral: 3 }

/** 소진 위험이 큰 행부터(소진 예상이 빠른 순, 그다음 균등 기준보다 많이 쓴 순) */
export function sortRows(rows: LimitRow[]): LimitRow[] {
  return [...rows].sort(
    (left, right) =>
      RISK_ORDER[left.risk] - RISK_ORDER[right.risk] ||
      (left.exhaustAt ?? Infinity) - (right.exhaustAt ?? Infinity) ||
      right.margin - left.margin ||
      right.percent - left.percent
  )
}

/** Codex 무료 초기화 크레딧 안내(남은 것이 없으면 null) */
export function creditNote(resetCredits: number[] | undefined, now: number): string | null {
  const credits = (resetCredits ?? []).filter((expiresAt) => expiresAt > now).sort((a, b) => a - b)
  return credits.length ? `Codex 무료 초기화 ${credits.length}회 보유 · 가장 빠른 만료 ${kstLabel(credits[0])}` : null
}

/** 상태 표시줄 항목(사용 중인 Claude 계정과 Codex의 가장 높은 사용률, 색은 가장 위험한 행). Codex를 쓰지 않는 PC는 Claude만 */
export function statusBarItem(snapshot: StatusSnapshot): { text: string; tone: 'neutral' | 'warning' | 'danger'; tooltip: string } {
  const peak = (rows: LimitRow[]) => (rows.length ? `${Math.max(...rows.map((row) => row.percent))}%` : '-')
  const claude = snapshot.rows.filter((row) => row.source === 'claude' && row.active)
  const codex = snapshot.rows.filter((row) => row.source === 'codex')
  if (!snapshot.rows.length) {
    return { text: '토큰 조회 실패', tone: 'warning', tooltip: fitTooltip(snapshot.errors.map((error) => `${error.source}: ${error.message}`)) }
  }
  const top = snapshot.rows[0]
  const tone = top.risk === 'danger' ? 'danger' : top.risk === 'warning' || snapshot.errors.length ? 'warning' : 'neutral'
  const lines = [
    ...snapshot.errors.map((error) => `${error.source} 조회 실패: ${error.message}`),
    ...snapshot.rows.filter((row) => row.percent > 0).map((row) => `${row.title} ${row.percent}% · ${row.trend}`)
  ]
  // Codex 행도 Codex 조회 실패도 없으면 Codex를 쓰지 않는 PC
  const codexUsed = codex.length > 0 || snapshot.errors.some((error) => error.source === 'Codex')
  const text = codexUsed ? `Claude ${peak(claude)} · Codex ${peak(codex)}` : `Claude ${peak(claude)}`
  return { text, tone, tooltip: fitTooltip(lines) }
}

/** Orca 상태 표시줄 tooltip 최대 길이(넘으면 statusBar.update가 거부) */
export const TOOLTIP_MAX = 256

/** 위험한 줄부터 tooltip 길이 안에 들어가는 만큼 담고 나머지는 개수로 표시 */
export function fitTooltip(lines: string[]): string {
  const kept: string[] = []
  for (const [index, line] of lines.entries()) {
    const rest = lines.length - index - 1
    const candidate = [...kept, line].join('\n')
    const suffix = rest ? `\n외 ${rest}개는 패널에서 확인` : ''
    if ((candidate + suffix).length > TOOLTIP_MAX) {
      const more = `외 ${lines.length - kept.length}개는 패널에서 확인`
      return kept.length ? `${kept.join('\n')}\n${more}` : `${line.slice(0, TOOLTIP_MAX - 1)}…`
    }
    kept.push(line)
  }
  return kept.join('\n') || '토큰 현황'
}

/** 두 조회 결과를 합친 스냅숏 */
export function buildSnapshot(
  parts: { claude?: { windows: WindowInput[]; errors: SourceError[] } | { error: string }; codex?: CodexLimits | { error: string } },
  now: number
): StatusSnapshot {
  const windows: WindowInput[] = []
  const errors: SourceError[] = []
  if (parts.claude) {
    if ('error' in parts.claude) {
      errors.push({ source: 'Claude', message: parts.claude.error })
    } else {
      windows.push(...parts.claude.windows)
      errors.push(...parts.claude.errors)
    }
  }
  let note: string | null = null
  if (parts.codex) {
    if ('error' in parts.codex) {
      errors.push({ source: 'Codex', message: parts.codex.error })
    } else {
      windows.push(...codexWindows(parts.codex))
      note = creditNote(parts.codex.resetCredits, now)
    }
  }
  return { rows: sortRows(windows.map((window) => toRow(window, now))), errors, note, fetchedAt: now }
}
