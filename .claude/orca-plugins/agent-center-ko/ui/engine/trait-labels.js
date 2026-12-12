// The words of traits: what each trait's effect does, worded from the effect itself (the same data
// the engine plays by), and the labels of the Party tab's trait slots, the agent card, the Chest
// tab's scrolls and a city's trait broker. Never touches the DOM.
import { josa } from './korean.js'
import { coinsText } from './market-labels.js'
import { materialLabel, SKILL_LABEL } from './labels.js'
import { DAMAGE_WORD, listText, raceWord } from './legendary-labels.js'

const percent = (amount) => `${Math.round(Math.abs(amount) * 1000) / 10}%`
const signed = (amount) => `${amount < 0 ? '−' : '+'}${percent(amount)}`
const RANK_WORDS = { elite: '정예', champion: '투사', boss: '보스', legendary: '전설 보스', veteran: '노련', normal: '일반 몬스터' }
const racesText = (races) => listText(races.map((id) => raceWord(id)))

/** Each effect type's words, for the character carrying the trait (or its party, or its world). */
const EFFECT_WORDS = {
  damage: (effect) => {
    const type = effect.damageType ? `${DAMAGE_WORD[effect.damageType] ?? effect.damageType} ` : ''
    const against = effect.ranks ? `${listText(effect.ranks.map((rank) => RANK_WORDS[rank] ?? rank))}에게 주는 ` : ''
    return `${against}${type}피해 ${signed(effect.amount)}`
  },
  attackSpeed: (effect) => `공격 속도 ${signed(effect.amount)}`,
  critChance: (effect) => `치명타 확률 ${signed(effect.amount)}`,
  staminaDrain: (effect) => `싸우는 동안 몬스터가 빼앗는 기력 ${percent(effect.amount)} ${effect.amount < 0 ? '증가' : '감소'}`,
  outfitStamina: (effect) => `복장이 더하는 파티 기력 +${percent(effect.amount)}`,
  healing: (effect) => `치유량 ${signed(effect.amount)}`,
  supportAura: (effect) => `지원 오라 ${percent(effect.amount)} 강화`,
  gatherYield: (effect) => (effect.materials
    ? `채집하는 ${listText(effect.materials.map(materialLabel))} ${signed(effect.amount)}`
    : `채집하는 모든 것 ${signed(effect.amount)}`),
  skillXp: (effect) => `토큰으로 얻는 ${SKILL_LABEL[effect.skill] ?? effect.skill} 경험치 ${signed(effect.amount)}`,
  characterXp: (effect) => `캐릭터 경험치 ${signed(effect.amount)}`,
  raceDamage: (effect) => `${racesText(effect.races)}에게 주는 피해 ${signed(effect.amount)}`,
  raceDrop: (effect) => `파티가 ${racesText(effect.races)}에게서 아이템을 찾는 빈도 ${percent(effect.amount)} 증가`,
  scrollFind: (effect) => `파티가 특성 두루마리를 찾는 빈도 ${percent(effect.amount)} 증가`,
  brokerDiscount: (effect) => `특성 중개인 가격 ${percent(effect.amount)} 할인`
}

/**
 * What a trait does, in one line: "피해 +1%", "토큰으로 얻는 비전 경험치 +6%, 단 채집하는
 * 모든 것 −3%". '' for an effect this version cannot word.
 *
 * @param {{ effect: object, drawback?: object }} entry a trait of the catalogue
 */
export function traitEffectText(entry) {
  const main = EFFECT_WORDS[entry?.effect?.effect]?.(entry.effect) ?? ''
  if (!main) return ''
  const drawback = entry.drawback ? EFFECT_WORDS[entry.drawback.effect]?.(entry.drawback) : ''
  return drawback ? `${main}, 단 ${drawback}` : main
}

/** The effect types this module can word, for a test to compare with the engine's. */
export const WORDED_TRAIT_EFFECTS = Object.keys(EFFECT_WORDS)

/** "Stout Arm (흔함): 피해 +1%". */
export const traitSummary = (entry, tierName) => `${entry.name} (${tierName}): ${traitEffectText(entry)}`

export const TRAITS = {
  title: '특성',
  slotsLabel: (name) => `${name}의 특성`,
  freeSlot: '빈 칸',
  freeSlotLabel: (name) => `${name}의 빈 특성 칸: 두루마리로 가르치기`,
  lockedSlot: (level) => `Lv ${level}`,
  lockedSlotLabel: (level) => `레벨 ${level}에 특성 칸이 하나 더 열림`,
  badgeLabel: (summary, canChange) => (canChange ? `${summary}. 두루마리 특성으로 바꾸기` : summary),
  born: '타고남',
  doubleEdged: '양날의 검',
  close: '닫기',
  teachTitle: (name) => `상자의 특성을 ${name}에게 가르치기`,
  teach: (traitName) => `${traitName} 가르치기`,
  teachLabel: (traitName, text) => `${traitName} 가르치기: ${text}`,
  swapTitle: (traitName, fee) => `${josa(traitName, '을/를')} 두루마리 특성으로 바꾸기. ${josa(traitName, '은/는')} ` +
    `두루마리가 되어 상자로 돌아가며, 비용은 ${coinsText(fee)}입니다.`,
  swap: (traitName) => `${traitName} 배우기`,
  swapLabel: (oldName, traitName, text, fee) => `${oldName} 대신 ${traitName} (${text}) 배우기, 비용 ${coinsText(fee)}`,
  noScrolls: '이 방의 상자에 특성 두루마리가 없습니다. 정예와 보스가 떨어뜨리고, 도시 중개인도 팝니다.',
  noNewScrolls: '상자의 두루마리는 모두 이 캐릭터가 이미 가진 특성입니다.',
  cannotPay: (fee) => `바꾸려면 ${josa(coinsText(fee), '이/가')} 필요합니다.`,
  taught: (name, traitName) => `${josa(name, '이/가')} ${josa(traitName, '을/를')} 배웠습니다.`,
  swapped: (name, traitName, oldName) =>
    `${josa(name, '이/가')} ${josa(traitName, '을/를')} 배웠습니다. ${josa(oldName, '은/는')} 두루마리가 되어 상자로 돌아갔습니다.`,
  viewOnly: '보기 전용 페이지입니다. 특성은 Orca를 실행하는 컴퓨터에서 가르칩니다.',
  collection: (known, total) => `수집: 특성 ${total}개 중 ${known}개`
}

export const SCROLLS = {
  title: '특성 두루마리',
  none: '아직 특성 두루마리가 없습니다. 정예와 보스가 가끔 떨어뜨리고, 도시마다 중개인이 하루에 몇 개씩 팝니다.',
  hint: '파티 탭에서 캐릭터에게 두루마리를 가르칩니다.',
  count: (count) => `×${count}`,
  scrollLabel: (summary, count) => `${summary}. 상자에 ${count}개`,
  send: '두루마리 보내기',
  sendButton: '보내기',
  scrollPicker: '보낼 두루마리',
  roomPicker: '두루마리를 보낼 방',
  sendLabel: '고른 두루마리를 고른 방으로 보내기',
  noScrollPick: '보낼 두루마리 없음',
  noRoomPick: '다른 방 없음',
  noRoom: '이 세계에서 아직 플레이하는 다른 방이 없습니다.',
  sent: (traitName, roomName) => `${traitName} 두루마리를 ${roomName}에 보냈습니다.`,
  /** The room's line when a kill drops a scroll. */
  found: (traitName) => `특성 두루마리: ${traitName}!`
}

export const BROKER = {
  title: '특성 중개인',
  intro: '이 도시 특성의 두루마리로, 게임 날짜마다 새로 나옵니다. 두루마리는 고른 방의 상자로 갑니다.',
  discount: (share) => `캐릭터들의 거래 특성으로 ${percent(share)} 할인됩니다.`,
  buy: (price) => `${coinsText(price)}에 구매`,
  buyLabel: (traitName, text, price) => `${traitName} 두루마리 (${text}), ${coinsText(price)}에 구매`,
  sold: '오늘 팔림',
  cannotPay: '코인 부족',
  sellTitle: '두루마리 팔기',
  sellHint: '중개인은 두루마리 가격의 4분의 1을 줍니다.',
  sellPicker: '팔 두루마리',
  noSell: '방 상자에 두루마리 없음',
  sell: (price) => `${coinsText(price)}에 판매`,
  sellLabel: (price) => `고른 두루마리를 ${coinsText(price)}에 판매`,
  swapHint: '캐릭터가 가진 특성을 두루마리와 바꾸려면 파티 탭에서 그 특성을 여세요.',
  bought: (traitName) => `${traitName} 두루마리가 상자에 들어갔습니다.`,
  soldOne: (traitName, price) => `${traitName} 두루마리를 ${coinsText(price)}에 팔았습니다.`
}
