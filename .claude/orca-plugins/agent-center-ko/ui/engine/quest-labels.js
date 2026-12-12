// The words of the daily quests: what each quest asks, worded from its kind, target and what it
// names, the card's labels, the room's lines and the time left until the next day. Never touches the
// DOM.
import { formatAmount } from './game-format.js'
import { materialLabel } from './labels.js'
import { listText, raceWord } from './legendary-labels.js'

const HOUR_MS = 3_600_000

export const QUESTS = {
  open: '일일 퀘스트',
  openNew: '일일 퀘스트: 새로 볼 것 있음',
  title: '일일 퀘스트',
  close: '닫기',
  viewOnly: '다른 컴퓨터에서 이 게임을 보고 있습니다.',
  slots: { easy: '쉬움', medium: '보통', hard: '어려움' },
  done: '완료, 보상 지급됨',
  reward: (text) => `보상: ${text}`,
  bonusTitle: '세 개 모두 완료',
  bonusPaid: (text) => `지급됨: ${text}`,
  bonusOpen: (text) => `보너스: ${text}`,
  streak: (days, best) => (days ? `연속 달성: ${days}일 (최고 ${best}일)` : `아직 연속 달성 없음 (최고 ${best}일)`),
  streakNote: '세 개를 모두 끝낸 날이 이어질수록 보너스가 커지며, 최대 일주일까지 늘어납니다. 작업하지 않은 날은 연속 달성을 끊지 않습니다.',
  nextDay: (left) => `${left} 뒤 새 퀘스트`,
  /** The button's label: "일일 퀘스트: 3개 중 1개 완료, 5시간 뒤 새 퀘스트". */
  button: (doneCount, total, left) => `일일 퀘스트: ${total}개 중 ${doneCount}개 완료, ${left} 뒤 새 퀘스트`,
  roomDone: (text) => `퀘스트 완료: ${text}!`,
  roomDay: (streak) => `일일 퀘스트 모두 완료!${streak > 1 ? ` ${streak}일 연속` : ''}`
}

/**
 * What a quest asks, in words: "고블린 40마리 처치", "광석 1,200 모으기".
 *
 * @param {{ kind: string, target: number, raceName?: string, material?: string }} quest
 */
export function questText(quest) {
  const count = formatAmount(quest.target)
  switch (quest.kind) {
    case 'kills': return `몬스터 ${count}마리 처치`
    case 'race': {
      // 한국어는 단수·복수 구분이 없어 콘텐츠의 종족 이름을 그대로 사용
      const race = quest.raceName ?? (quest.race ? raceWord(quest.race) : '몬스터')
      return `${race} ${count}마리 처치`
    }
    case 'elites': return `정예 또는 투사 ${count}마리 처치`
    case 'boss': return `보스 ${count}마리 처치`
    case 'collect': return `${materialLabel(quest.material)} ${count} 모으기`
    case 'coins': return `코인 ${count} 벌기`
    case 'trade': return '시장 도시에서 판매나 거래'
    case 'instance': return '지도의 던전 하나 클리어'
    case 'rematch': return '보스 재대결 승리'
    case 'weekly': return `주간 목표 ${count} 진행`
    case 'levels': return `캐릭터 레벨 업 ${count}회`
    case 'skills': return `기술 레벨 ${count} 올리기`
    default: return quest.kind
  }
}

/** The game icon of each kind; a supply run shows its material's. */
export const QUEST_ICON = {
  kills: 'weapon-physical', race: 'tab-bestiary', elites: 'star', boss: 'tab-bestiary', coins: 'coin', trade: 'coin',
  instance: 'tab-dungeon', rematch: 'tab-dungeon', weekly: 'star', levels: 'tab-party', skills: 'lore'
}

/** The time left until the next day, short: "5시간 12분", "40분". */
export function nextDayText(ms) {
  if (!(ms > 0)) return '잠시'
  const hours = Math.floor(ms / HOUR_MS)
  const minutes = Math.floor((ms - hours * HOUR_MS) / 60_000)
  if (hours === 0) return `${Math.max(1, minutes)}분`
  return minutes ? `${hours}시간 ${minutes}분` : `${hours}시간`
}

/** A reward's materials: "광석 1,200과 생선 980". */
export function rewardText(reward) {
  return listText(Object.entries(reward ?? {}).filter(([, amount]) => amount > 0)
    .map(([material, amount]) => `${materialLabel(material)} ${formatAmount(amount)}`))
}
