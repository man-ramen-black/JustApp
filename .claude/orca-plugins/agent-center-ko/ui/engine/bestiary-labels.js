// The words of the Bestiary tab and of the bestiary's news in a room. A bonus is worded from its
// effect (legendary-labels.js), the same data the engine plays by. Never touches the DOM.
import { josa } from './korean.js'

/** What a rank's kills are called in a race's details. */
export const RANK_NAMES = {
  normal: '일반', veteran: '노련', elite: '정예', champion: '투사', boss: '보스', legendary: '전설'
}

/** 수와 단위: "1,204점" */
const counted = (count, unit) => `${count.toLocaleString('en')}${unit}`

/** A prestige rank in Roman numerals: 1 is I, 4 is IV, 12 is XII. */
export function romanNumeral(value) {
  const numerals = [[1000, 'M'], [900, 'CM'], [500, 'D'], [400, 'CD'], [100, 'C'], [90, 'XC'], [50, 'L'], [40, 'XL'],
    [10, 'X'], [9, 'IX'], [5, 'V'], [4, 'IV'], [1, 'I']]
  let left = Math.max(0, Math.floor(value))
  let text = ''
  for (const [amount, letters] of numerals) {
    while (left >= amount) {
      text += letters
      left -= amount
    }
  }
  return text
}

/** A race's prestige title: "Goblin-bane", then "Goblin-bane II" from the second rank. */
export const prestigeTitle = (title, prestige) => (prestige > 1 ? `${title} ${romanNumeral(prestige)}` : title)

export const BESTIARY = {
  title: '도감',
  intro: '이 세계가 싸워 본 모든 생물입니다. 처치할 때마다 등급에 따라 점수를 얻고, 점수가 쌓이면 그 ' +
    '종족의 숙련도가 오릅니다. 레벨마다 그 종족에게 주는 피해가 조금씩 늘고, 5레벨마다 작은 혜택이 붙습니다.',
  races: (discovered, total) => `${total}종 중 ${discovered}종`,
  bosses: (beaten, total) => `${total}마리 중 ${beaten}마리`,
  racesName: '발견한 종족',
  bossesName: '물리친 보스',
  rank: '사냥꾼 등급',
  rankValue: (rank) => `${rank.toLocaleString('en')}등급`,
  rankProgress: (points, next) => `${points.toLocaleString('en')} / ${counted(next, '점')}`,
  rankNote: '모든 종족과 방 고유 생물의 점수가 전부 들어갑니다. 끝이 없습니다.',
  hunter: '보스 사냥꾼',
  hunterLevel: (level, max) => `레벨 ${level} / ${max}`,
  hunterProgress: (count, next) => (next === null ? `보스 ${count}마리: 모든 단계 달성` : `보스 ${next}마리 중 ${count}마리`),
  hunterNote: '보스마다 처음 물리친 한 번만 셉니다. 같은 보스를 다시 물리치면 그 보스의 기록에만 들어갑니다.',
  hunterNext: (next) => `보스 ${next}마리 달성 시: `,
  rankNext: '다음 등급: ',
  bonusesTitle: '도감 보너스',
  noBonus: '아직 없습니다. 종족의 첫 레벨은 처음 몇 번 처치하면 오릅니다.',
  raceDamageSummary: (count, lowest, highest) => (lowest === highest
    ? `숙련한 종족 ${counted(count, '종')}에게 주는 피해 +${lowest}`
    : `숙련한 종족 ${counted(count, '종')}에게 주는 피해 +${lowest}~+${highest}`),
  show: '보기',
  creatures: '생물',
  bossesTab: '보스',
  sort: '정렬',
  sortPoints: '점수 높은 순',
  sortNext: '다음 레벨에 가까운 순',
  unknown: '???',
  unknownLabel: '알 수 없는 생물: 처음 처치하면 정체가 드러납니다',
  unknownDetails: '아직 만나지 않았습니다. 처음 처치하면 정체가 드러나고 숙련도가 쌓이기 시작합니다.',
  kills: (count) => `처치 ${counted(count, '회')}`,
  level: (level) => `Lv ${level}`,
  toNext: (points, next) => `${points.toLocaleString('en')} / ${counted(next, '점')}`,
  /** A card's line about now: its damage against the race, or none yet. */
  cardNow: (damage) => (damage ? `피해 +${damage}` : '아직 보너스 없음'),
  /** A card's line about the next level: more damage, a perk with it, or past the powered levels a title. */
  cardNext: ({ damage, perk, title }) => {
    if (title) return `다음: ${title}`
    return perk ? `다음: +${damage}, 혜택 추가` : `다음: +${damage}`
  },
  prestigeNote: (title, levels) => `${levels}레벨을 넘은 종족은 더 주는 것이 없고, 그 뒤 등급은 칭호입니다: ${title}.`,
  now: '현재',
  next: (level, points) => `${level}레벨 달성 시 (${counted(points, '점')})`,
  nextTitle: (title) => `다음: 칭호 ${title}`,
  nothingYet: '아직 없음',
  rankBreakdown: '등급별 처치',
  pointsOf: (rank, points) => `${rank}, 처치당 ${counted(points, '점')}`,
  perks: '보너스',
  firstKill: (day) => `첫 처치: ${day}`,
  eliteKills: (count) => `정예 이상 처치 ${counted(count, '회')}`,
  cardLabel: (name, kills, level, points, title) =>
    `${name}${title ? `, ${title}` : ''}: 레벨 ${level}, ${points}, ${kills}`,
  others: (count) => `그 밖에 방 고유 생물: 처치 ${counted(count, '회')}`,
  bossBeaten: (count) => `×${count.toLocaleString('en')}`,
  bossBeatenLabel: (count) => `격파 ${counted(count, '회')}`,
  bossLegendary: (count) => `전설로 ${counted(count, '회')}`,
  bossUnknownLabel: '아직 물리치지 않은 보스',
  itemFound: (name) => `이 보스의 전설 아이템 ${josa(name, '을/를')} 찾았습니다`,
  itemMissing: '아직 찾지 못한 전설 아이템을 지키고 있습니다',
  noWorld: '이 세계의 방들이 싸우면 도감이 채워집니다.'
}

/** The day of a first kill, from its game day (days since 1 January 1970, UTC). */
export function dayText(gameDay) {
  const date = new Date(gameDay * 86_400_000)
  return date.toLocaleDateString('ko', { year: 'numeric', month: 'short', day: 'numeric', timeZone: 'UTC' })
}

/** What a bestiary event says over the room: a discovery, a mastery level or a hunter level. */
export const BESTIARY_EVENT = {
  prestige: (name, title) => `${name}: ${title}!`,
  rank: (rank) => `사냥꾼 ${rank}등급!`,
  race: (name) => `도감에 새로 등록: ${name}`,
  boss: (name) => `보스 첫 격파: ${name}`,
  mastery: (name, level) => `${name}: 레벨 ${level}!`,
  hunter: (level) => `보스 사냥꾼 레벨 ${level}!`
}
