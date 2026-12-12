// The wording of the Party tab's equipment picker, apart from labels.js, which is past the size a
// module should have.
import { josa } from './korean.js'
import { levelPlus, SLOT_LABEL } from './labels.js'
import { madeForText } from './legendary-labels.js'

export const EQUIP = {
  close: '닫기',
  nothing: '없음',
  nothingHint: '칸을 비웁니다. 아이템은 상자로 돌아갑니다.',
  auto: '자동',
  autoHint: '지금, 그리고 장비를 다시 고를 때마다 남는 아이템 중 가장 좋은 것을 가져갑니다.',
  equipped: '장착 중',
  chosenByHand: '직접 고름',
  noChoices: '상자에 이 칸에 맞는 다른 아이템이 없습니다.',
  bestGear: '모두에게 최고 장비',
  bestGearHint: '직접 고르지 않은 모든 칸에 도착 당시처럼 남는 아이템 중 가장 좋은 것을 다시 줍니다.',
  bestGearDone: (count) => (count === 0
    ? '모두 이미 남는 장비 중 가장 좋은 것을 갖고 있습니다.'
    : `최고 장비: 칸 ${count}개를 바꿨습니다.`),
  refusedSwap: '맞바꿀 수 없음: 지금 가진 캐릭터가 이 캐릭터의 아이템을 쓸 수 없습니다'
}

/** "Crash triage의 무기", the picker's name. */
export const pickerTitle = (slot, name) => `${name}의 ${SLOT_LABEL[slot] ?? slot}`

/** What a slot button says: "무기: Whittled Cudgel, 1단계, +2. 다른 것 고르기", or "직접 고름". */
export function slotButtonLabel(slot, item, isPinned) {
  const what = item ? `${item.name}, ${item.tier}단계, ${levelPlus(item.level)}` : '없음'
  return `${SLOT_LABEL[slot] ?? slot}: ${what}${isPinned ? `, ${EQUIP.chosenByHand}` : ''}. 다른 것 고르기`
}

/** The change in power a choice brings: "+2", "−1" or "같음". */
export const powerChange = (change) => (change > 0 ? `+${change}` : change < 0 ? `−${-change}` : '같음')

/** A legendary choice's buff beside its power: "전설: 장착자 치명타 확률 +4%". */
export const legendaryNote = (legendary) => (legendary ? `전설: ${legendary.text}` : '')

/** What taking a choice means, beside it: free, a swap with its holder, or why not. */
export function takeText({ take, holder, legendary }) {
  if (take === 'unfit') return `${madeForText(legendary ?? {})}: 이 캐릭터는 쓸 수 없음`
  if (take === 'equipped') return EQUIP.equipped
  if (take === 'swap') return `${josa(holder || '가진 캐릭터', '과/와')} 맞바꿈`
  if (take === 'refused') return `${holder || '다른 캐릭터'} 보유: ${EQUIP.refusedSwap}`
  return '남는 아이템'
}

/** A choice's name for screen readers: "Tempered Shortsword, 3단계, +0, 전투력 +2, …와 맞바꿈". */
export function choiceLabel(choice) {
  const { item } = choice
  const buff = choice.legendary ? `${legendaryNote(choice.legendary)}, ` : ''
  return `${item.name}, ${item.tier}단계, ${levelPlus(item.level)}, 전투력 ${powerChange(choice.change)}, ` +
    buff + takeText(choice)
}
