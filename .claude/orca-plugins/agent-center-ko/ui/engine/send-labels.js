// The wording of sending an item or a relic to another room of the same world.
import { josa } from './korean.js'
import { SLOT_LABEL } from './labels.js'

/** 칸 id의 한국어 이름, 모르는 칸은 "아이템" */
const slotWord = (slot) => SLOT_LABEL[slot] ?? '아이템'

/** "A", "A와 B", "A, B와 C". */
export function nameList(names) {
  if (names.length <= 1) return names[0] ?? ''
  return `${[...names.slice(0, -2), josa(names.at(-2), '과/와')].join(', ')} ${names.at(-1)}`
}

export const SEND = {
  to: '보낼 곳',
  send: '보내기',
  sendHeld: '보내기…',
  relic: '유물 보내기',
  relicPicker: '보낼 유물',
  itemLabel: (name) => `${josa(name, '을/를')} 보낼 방`,
  relicRoomLabel: '유물을 보낼 방',
  sendItem: (name) => `${josa(name, '을/를')} 고른 방으로 보내기`,
  sendRelic: '고른 유물을 고른 방으로 보내기',
  confirm: '보내기',
  noRoomPick: '다른 방 없음',
  noRelicPick: '보낼 유물 없음',
  /** Why the control cannot be used, said under it. */
  viewOnly: '보기 전용 페이지입니다. 아이템은 Orca를 실행하는 컴퓨터에서 보냅니다.',
  noRoom: '이 세계에서 아직 플레이하는 다른 방이 없습니다. 방은 첫 토큰을 쓰면 참여합니다.',
  legendaryEverywhere: '이 세계의 다른 방이 모두 이 전설 아이템을 이미 가지고 있습니다.',
  ownsIt: (roomName) => `${roomName} (이미 가짐)`,
  noRelics: '이 방에는 아직 보낼 유물이 없습니다.',
  /** A relic in the picker that is the room's active one. */
  activeRelicOption: (name) => `${name} (활성)`,
  /** Asked once before the active relic leaves. */
  activeRelicQuestion: (name, roomName) =>
    `${josa(name, '을/를')} ${roomName}에 보낼까요? 이 방의 활성 유물이라, 새로 고르기 전까지 이 방에는 활성 유물이 없게 됩니다.`,
  /** Asked once before taking an item from a character. */
  heldQuestion: (itemName, roomName, holder, slot) =>
    `${josa(itemName, '을/를')} ${roomName}에 보낼까요? ${josa(holder || '이 아이템을 지닌 캐릭터', '은/는')} ` +
    `다음으로 좋은 ${josa(slotWord(slot), '을/를')} 장착합니다.`,
  /** Said once the worker took it. */
  itemSent(name, roomName, { salvaged = 0, sentSalvaged = 0 } = {}) {
    if (sentSalvaged > 0) {
      return `${josa(name, '을/를')} ${roomName}에 보냈지만, 그 방 상자에 더 좋은 사본이 이미 보관 한도만큼 있어 ` +
        '세계의 재료로 분해했습니다.'
    }
    if (salvaged > 0) {
      return `${josa(name, '을/를')} ${roomName}에 보냈습니다. 그 방 상자가 사본으로 가득 차 가장 낮은 사본을 ` +
        '세계의 재료로 분해했습니다.'
    }
    return `${josa(name, '을/를')} ${roomName}에 보냈습니다.`
  },
  /**
   * Asked before a sending that the target's copies cap would turn partly into materials: what
   * would be salvaged, sent items first, and for how much.
   *
   * @param {string} roomName
   * @param {{ name: string, level: number, isSent: boolean }[]} salvaged
   * @param {number} materials
   */
  salvageQuestion(roomName, salvaged, materials) {
    const sent = salvaged.filter((item) => item.isSent).map((item) => `${item.name} +${item.level}`)
    const kept = salvaged.filter((item) => !item.isSent)
    const parts = []
    if (sent.length > 0) {
      parts.push(`${roomName}에는 ${nameList(sent)}의 더 좋은 사본이 이미 보관 한도만큼 있어 ` +
        '도착하자마자 분해됩니다')
    }
    if (kept.length > 0) {
      parts.push(`자리를 만들기 위해 ${roomName}에 보관된 낮은 사본 ${kept.length}개` +
        `(${nameList(kept.map((item) => `${item.name} +${item.level}`))})를 분해합니다`)
    }
    return `${parts.join('; ')}. 얻는 재료는 모두 ${materials}개입니다. 그래도 보낼까요?`
  },
  sendAnyway: '그래도 보내기',
  /** Said where the person sent from when the worker would refuse the sending. */
  refused: (reason) => `보낼 수 없습니다: ${reason.replace(/[.\s]+$/, '')}.`,
  /** Said after a sending that salvaged something, naming it. */
  salvagedAfter(salvaged) {
    const names = salvaged.map((item) => `${item.name} +${item.level}${item.isSent ? '' : ' (보관하던 사본)'}`)
    return names.length ? `세계의 재료로 분해함: ${nameList(names)}.` : ''
  },
  /** Said for each character that lost a sent item. */
  repicked: (holder, itemName, slot = 'item') => (itemName
    ? `${josa(holder, '이/가')} 이제 ${josa(itemName, '을/를')} 장착합니다.`
    : `${josa(holder, '은/는')} 이제 ${josa(slotWord(slot), '이/가')} 없습니다.`),
  relicSent: (name, roomName, wasActive = false) => (wasActive
    ? `${josa(name, '을/를')} ${roomName}에 보냈습니다. 이 방의 활성 유물이었으므로 지금은 활성 유물이 없습니다. 위에서 하나를 고르세요.`
    : `${josa(name, '을/를')} ${roomName}에 보냈습니다.`),
  hint: '장비는 자기 방에 남습니다. 보내기는 무료이며, 전력이 어느 방에 있는지만 바뀝니다.',
  /** Moving several items at once. */
  move: '아이템 옮기기',
  moveHint: '보낼 아이템을 고른 뒤 방을 고르세요.',
  moveDone: '완료',
  moveChosen: (count) => `아이템 ${count}개 선택됨`,
  moveSend: (count) => `${count}개 보내기`,
  moveSendLabel: (count) => `고른 아이템 ${count}개를 고른 방으로 보내기`,
  moveRoomLabel: '고른 아이템을 보낼 방',
  /** Who loses an item, when its holder is not on screen. */
  someone: '이 아이템들을 지닌 캐릭터',
  moveQuestion: (count, roomName, holders) =>
    `아이템 ${count}개를 ${roomName}에 보낼까요? ${josa(nameList(holders), '은/는')} 잃은 자리에 다음으로 좋은 것을 장착합니다.`,
  manySent(count, roomName, { salvaged = 0 } = {}) {
    const sent = `아이템 ${count}개를 ${roomName}에 보냈습니다.`
    return salvaged > 0 ? `${sent} 한도를 넘은 사본 ${salvaged}개는 재료가 되었습니다.` : sent
  }
}
