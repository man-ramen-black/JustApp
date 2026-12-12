// The words of the weekly events: what an event does, worded from its effects (the same data the
// engine plays by), its goal, the time left, a week's dates and the calendar's labels. Never touches
// the DOM.
import { josa } from './korean.js'
import { effectText, listText, WORDED_EFFECTS } from './legendary-labels.js'
import { materialLabel } from './labels.js'
import { formatAmount } from './game-format.js'

const percent = (amount) => `${Math.round(amount * 1000) / 10}%`
const HOUR_MS = 3_600_000
const DAY_MS = 24 * HOUR_MS

export const EVENTS = {
  calendar: '주간 이벤트',
  close: '닫기',
  thisWeek: '이번 주',
  comingWeeks: '다가오는 주',
  viewOnly: '다른 컴퓨터에서 이 게임을 보고 있습니다.',
  /** The calendar button's label: "이번 주: Bone Tide, 목표 2/9, 4일 9시간 남음". */
  button: (name, goal, left) => `이번 주: ${name}, ${goal}, ${left}`,
  buttonGoal: (progress, count, done) => (done ? '목표 달성' : `목표 ${progress}/${count}`),
  goal: '목표',
  reached: '목표 달성, 보상 지급됨',
  reward: (text) => `보상: ${text}`,
  marker: (name, timeLeft) => `이번 주 이벤트: ${name}, ${timeLeft}`,
  /** What a race week does beyond its effects. */
  raceWeek: (raceName) => `${josa(raceName, '이/가')} 두 배 자주 나오고 도감 점수를 1.5배 줍니다`,
  festival: (cityName) => `${josa(cityName, '이/가')} 축제를 엽니다`
}

/** The kinds' names, for the icon's tooltip and the marker. */
export const KIND_LABEL = {
  race: '종족 주간',
  festival: '축제',
  bloom: '만개',
  bosses: '보스 사냥',
  bounty: '현상금',
  training: '훈련 주간',
  gold: '골드 러시',
  season: '계절'
}

/**
 * The time left in a week, as a person says it: "3일 4시간 남음", "5시간 남음", "1시간 미만 남음".
 *
 * @param {number} ms
 */
export function timeLeftText(ms) {
  if (!(ms > 0)) return '곧 끝남'
  if (ms < HOUR_MS) return '1시간 미만 남음'
  const days = Math.floor(ms / DAY_MS)
  const hours = Math.floor((ms - days * DAY_MS) / HOUR_MS)
  if (days === 0) return `${hours}시간 남음`
  return hours ? `${days}일 ${hours}시간 남음` : `${days}일 남음`
}

/**
 * The time left in a week in full words, for a screen reader: "4일 9시간 남음".
 *
 * 한국어는 줄인 단위와 온전한 단위가 같아 timeLeftText와 같은 문구
 *
 * @param {number} ms
 */
export const timeLeftWords = (ms) => timeLeftText(ms)

const dayText = (date) => `${date.getUTCMonth() + 1}월 ${date.getUTCDate()}일`

/**
 * A week's dates, Monday to Sunday in UTC as the calendar counts them: "11월 16일 – 22일",
 * "11월 30일 – 12월 6일".
 *
 * @param {number} startsAt the week's Monday at 00:00 UTC, in milliseconds
 */
export function weekDatesText(startsAt) {
  const first = new Date(startsAt)
  const last = new Date(startsAt + 6 * DAY_MS)
  const end = first.getUTCMonth() === last.getUTCMonth() ? `${last.getUTCDate()}일` : dayText(last)
  return `${dayText(first)} – ${end}`
}

/**
 * What one of an event's effects does, in words. Its scope is the world's; types the legendary
 * words have only for a party read the same, and a character's experience is every character's.
 *
 * @param {{ effect: string, amount: number }} effect
 * @param {Record<string, string>} [raceNames] by race id
 */
export function eventEffectText(effect, raceNames = {}) {
  if (effect.effect === 'characterXp') return `모든 캐릭터 경험치 +${percent(effect.amount)}`
  const scope = WORDED_EFFECTS[effect.effect]?.includes('world') ? 'world' : 'party'
  return effectText({ ...effect, scope }, undefined, { raceNames })
}

/**
 * Every line of what an event does: its kind's own (a race week's race, a festival's city), then
 * its effects.
 *
 * @param {{ kind: string, race?: string | null, raceName?: string | null, cityName?: string | null,
 *   effects: object[] }} event
 * @returns {string[]}
 */
export function eventLines(event) {
  const raceNames = event.race && event.raceName ? { [event.race]: event.raceName } : {}
  const lines = []
  if (event.kind === 'race' && event.raceName) lines.push(EVENTS.raceWeek(event.raceName))
  if (event.kind === 'festival' && event.cityName) lines.push(EVENTS.festival(event.cityName))
  for (const effect of event.effects) {
    const text = eventEffectText(effect, raceNames)
    if (text) lines.push(text)
  }
  return lines
}

/**
 * The week's goal in words: "늑대인간 40마리 처치".
 *
 * @param {{ kind: string, count: number }} goal
 * @param {string | null} [raceName]
 */
export function goalText(goal, raceName = null) {
  if (goal.kind === 'race') return `${raceName ?? '그 종족'} ${goal.count}마리 처치`
  if (goal.kind === 'bosses') return `보스 ${goal.count}마리 처치`
  if (goal.kind === 'elites') return `정예 또는 투사 ${goal.count}마리 처치`
  return `몬스터 ${goal.count}마리 처치`
}

/** A reward's materials: "작물 1,200과 생선 980". */
export const rewardText = (reward) =>
  listText(Object.entries(reward ?? {}).filter(([, amount]) => amount > 0)
    .map(([material, amount]) => `${materialLabel(material)} ${formatAmount(amount)}`))
