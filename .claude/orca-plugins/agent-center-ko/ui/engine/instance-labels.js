// The words of instances: what a boon and a tier modifier do, worded from their data (the same data
// the engine plays by), and the labels of the World tab's Roadmap, a run's card and a room inside
// an instance. Never touches the DOM.
import { josa } from './korean.js'
import { listText } from './legendary-labels.js'

const percent = (amount) => `${Math.round(amount * 1000) / 10}%`

/** An affix as a modifier says it: "격노", "중갑". */
const AFFIX_WORD = {
  regenerating: '재생', enraged: '격노', thorny: '가시', swift: '신속', armored: '중갑',
  ethereal: '영체'
}
/** Who an affix modifier names, by the rooms it lists. */
const ROOM_MONSTERS = { entrance: '입구 몬스터', hall: '홀 몬스터', elite: '정예', boss: '보스' }
const FIGHT_ROOMS = ['entrance', 'hall', 'elite', 'boss']

/** Each boon type's words, given its amount. */
const BOON_TEXT = {
  bossDamage: (amount) => `보스에게 주는 피해 +${percent(amount)}`,
  bossAttack: (amount) => `보스 공격 ${percent(amount)} 약화`,
  staminaNow: (amount) => (amount >= 1 ? '즉시 기력 전부 회복' : `즉시 기력 +${percent(amount)}`),
  restShort: (amount) => `휴식 시간 ${percent(amount)} 단축`,
  tries: (amount) => `남은 모든 구역의 시도 ${amount}회 추가`,
  timeLimit: (amount) => `남은 모든 구역의 제한 시간 ${percent(amount)} 증가`,
  purse: (amount) => `보스 보상 주머니 ${percent(amount)} 증가`,
  bossItem: (amount) => `보스 고유 아이템이 나올 확률 ${percent(amount)} 증가`,
  rewardRoll: (amount) => `보스 고유 아이템 추첨 ${amount}회 추가`,
  noBossAffix: () => '보스에게 접사 없음'
}

/** Each modifier type's words. */
const MODIFIER_TEXT = {
  affix: (effect) => {
    const word = AFFIX_WORD[effect.affix] ?? effect.affix
    if (FIGHT_ROOMS.every((room) => effect.rooms.includes(room))) return `모든 몬스터에게 ${word} 접사`
    const who = listText(effect.rooms.map((room) => ROOM_MONSTERS[room] ?? room))
    return `${who}에게 ${word} 접사`
  },
  noCampfire: () => '전투 사이 모닥불 기력 회복 없음',
  restLonger: (effect) => `휴식 시간 ${percent(effect.amount)} 증가`,
  checkHarder: (effect) => `함정이나 퍼즐 난도 ${percent(effect.amount)} 상승`,
  hallFights: (effect) => `홀 전투 ${effect.amount}회`
}

/**
 * What a boon does, in words; '' for one this version cannot word.
 *
 * @param {{ effect: string, amount: number } | undefined} effect
 */
export const boonText = (effect) => BOON_TEXT[effect?.effect]?.(effect.amount) ?? ''

/**
 * What a tier modifier does, in words; '' for one this version cannot word.
 *
 * @param {{ effect: string } | undefined} effect
 */
export const modifierText = (effect) => MODIFIER_TEXT[effect?.effect]?.(effect) ?? ''

/** The types this module can word, for a test to compare with the engine's. */
export const WORDED_BOONS = Object.keys(BOON_TEXT)
export const WORDED_MODIFIERS = Object.keys(MODIFIER_TEXT)

/** A duration of working time as a person says it: "40초", "12분", "2시간 5분". */
export function workTimeText(ms) {
  const minutes = Math.floor(Math.max(0, ms) / 60_000)
  if (minutes < 1) return `${Math.round(Math.max(0, ms) / 1000)}초`
  if (minutes < 60) return `${minutes}분`
  const rest = minutes % 60
  return rest ? `${Math.floor(minutes / 60)}시간 ${rest}분` : `${Math.floor(minutes / 60)}시간`
}

/** What each room of a run is called, by kind, and the room icon drawn for it. */
export const ROOM_KIND_LABEL = {
  entrance: '입구', hall: '홀', trap: '함정', puzzle: '퍼즐', elite: '정예실', vault: '보물고', boss: '보스'
}

/** What a check is against, as a sentence ends: "민첩", "학식". */
const CHECK_WORD = { strength: '힘', arcane: '마력', agility: '민첩', precision: '정밀', resilience: '강인', medicine: '의술', luck: '행운' }
export const checkText = (check, skillLabel = {}) =>
  (check?.skill ? `세계의 ${skillLabel[check.skill] ?? check.skill}` : `파티 최고 ${CHECK_WORD[check?.attribute] ?? check?.attribute}`)

const ROMAN = ['I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X']
/** A rematch's number as the roadmap writes it: 3 is "III". */
export const romanOf = (rematch) => ROMAN[rematch - 1] ?? String(rematch)

/** The World tab's Roadmap view, an instance's card, a run's card and their controls. */
export const INSTANCES = {
  views: { creatures: '생물', bosses: '보스', achievements: '업적' },
  viewsName: '보기',
  title: (region) => region.name,
  cleared: (cleared, total) => `던전 ${total}곳 중 ${cleared}곳 클리어`,
  complete: (title) => `길 완주: 이 세계는 이제 ${title}입니다.`,
  mapNote: '방의 파티를 던전으로 보냅니다. 던전에 있는 동안 그 방의 웨이브는 멈추고, 작업 시간으로 던전의 구역 여섯 곳을 진행합니다.',
  hidden: '???',
  hiddenNote: '길에서 바로 앞 던전을 클리어하기 전까지 안개에 가려져 있습니다.',
  locked: (level) => `세계 Lv ${level}에 열림`,
  open: '열림',
  inside: (roomName, room) => `${roomName} 파티 탐험 중: 구역 ${room + 1}/6`,
  clearedCount: (clears, bestTier) => `클리어 ×${clears} · 최고 ${bestTier}단계`,
  notCleared: '아직 클리어하지 않음',
  races: (names) => `종족: ${names}`,
  boss: (boss, elite) => `보스: ${boss}. 정예: ${elite}.`,
  relic: '대표 유물',
  relicFound: '찾음',
  relicNotFound: '처음 클리어한 방이 받습니다',
  enter: '입장',
  enterLabel: (name, roomName, tier) => `${roomName} 파티를 ${name} ${tier}단계로 보내기`,
  room: '방',
  tier: '단계',
  tierOption: (tier, modifier) => (modifier ? `${tier}단계: ${modifier}` : `${tier}단계`),
  why: (reason) => `입장 불가: ${reason}.`,
  /** Said under Enter while the worker is asked, and where it was clicked when it refuses. */
  entering: '입장 중…',
  refused: (message) => message,
  /** A run whose party has not worked inside yet, and why it has not set off. */
  setsOff: '입장함: 이 방의 에이전트가 작업하면 파티가 출발합니다.',
  waitsForYou: '입장함: 이 방에서 응답을 기다리는 에이전트가 없어지면 파티가 출발합니다.',
  noRooms: '지금 입장할 수 있는 방이 이 세계에 없습니다.',
  marker: (name, stateText) => `${name}: ${stateText}`,
  partyMarker: (roomName) => `${roomName} 파티`,
  noWorld: '게임에 참여한 방을 고르면 그 세계의 길이 보입니다.',
  noInstances: '이 게임에는 던전이 없습니다.',
  // A run's card.
  runTitle: (name, tier, rematch) => (rematch ? `${name} · 재대결 ${romanOf(rematch)} (${tier}단계)` : `${name} · ${tier}단계`),
  roomLine: (room, name) => `구역 ${room + 1}/6: ${name}`,
  roomsName: '원정 구역',
  roomIcon: (index, label, name, stage) => `구역 ${index + 1}, ${label}: ${name}, ${stage}`,
  stages: { cleared: '클리어', current: '파티 위치', ahead: '남음' },
  progress: '진행',
  fights: (fight, fights) => `전투 ${Math.min(fight + 1, fights)}/${fights}`,
  triesLeft: (count) => `이 구역에서 남은 시도 ${count}회`,
  time: '이 구역의 시간',
  timeUsed: (share) => `이 구역 시간의 ${share} 사용`,
  boonNone: '축복: 아직 없음 (보물고에서 두 가지 중 고름)',
  boon: (name, text) => `축복: ${name}, ${text}`,
  modifierNone: '단계 변수: 1단계에는 없음',
  modifier: (name, text) => `단계 변수: ${name}, ${text}`,
  worked: (text) => `안에서 작업한 시간: ${text}`,
  found: (kills, coins) => `지금까지 찾은 것: 처치 ${kills}회, 코인 ${coins}, 처치마다 얻은 재료`,
  vaultTitle: '보물고: 축복 고르기',
  vaultWait: (text) => `작업 시간이 ${text} 더 지나면 첫 번째 축복을 가져갑니다. 자동을 누르면 바로 가져갑니다.`,
  choose: '고르기',
  chooseLabel: (name) => `${name} 고르기`,
  recall: '파티 귀환',
  recallQuestion: '파티를 귀환시킬까요? 원정이 끝나도 찾은 것은 남지만, 이 방은 한동안 다시 입장할 수 없습니다.',
  recallConfirm: '귀환',
  cooldown: (name, text) => `${name}: 파티가 회복하려면 웨이브에서 작업 시간이 ${text} 더 필요합니다.`,
  // News in a room and in recent.
  news: {
    enter: (name) => `${name} 진입!`,
    room: (name) => `${name} 클리어`,
    checkPassed: (name) => `${name}: 통과`,
    checkFailed: (name) => `${name}: 실패`,
    vault: '보물고!',
    boon: (name) => `축복: ${name}`,
    cleared: (name) => `${name} 클리어!`,
    rematchCleared: (name, rematch) => `${name}: 재대결 ${romanOf(rematch)} 승리!`,
    failed: (name) => `${name}에서 쫓겨남`,
    recalled: (name) => `${name}에서 귀환`
  },
  band: (name, room, roomName) => `${name} · 구역 ${room + 1}/6 · ${roomName}`,
  bandShort: (name, room) => `${name} · ${room + 1}/6`,
  chip: '던전 안',
  // Regions of the road.
  regionsName: '지역',
  regionOpen: (name, cleared, total) => `${name}: ${total}곳 중 ${cleared}곳 클리어`,
  regionLockedLabel: (name) => `${name}: 잠김`,
  regionLockedText: (name) => `${name} (잠김)`,
  regionLocked: (before, cleared, total) => `잠김. ${josa(before, '이/가')} 완료되면 열립니다: 그곳 ${total}곳 중 ${cleared}곳 클리어.`,
  // Rematches of a beaten boss.
  rematch: (rematch) => `재대결 ${romanOf(rematch)}`,
  rematchBadge: (rematch) => romanOf(rematch),
  rematchBest: (rematch) => `클리어한 최고 재대결: ${romanOf(rematch)} / X`,
  rematchNone: '클리어한 재대결 없음',
  rematchNext: (rematch, tier) => `다음: 재대결 ${romanOf(rematch)}, ${tier}단계, 보스가 더 강하고 고유 아이템이 더 잘 나옴`,
  rematchOpens: (level) => `세계 Lv ${level}에 열림`,
  rematchDone: '모든 재대결 클리어: 보스를 완전히 정복했습니다.',
  rematchLabel: (name, roomName, rematch) => `${roomName} 파티를 ${name} 재대결로 보내기: 재대결 ${romanOf(rematch)}`,
  rematchWhy: (reason) => `재대결 불가: ${reason}.`,
  rematchMarker: (rematch) => `최고 재대결 ${romanOf(rematch)}`
}
