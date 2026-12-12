// The wording of the trade pickers in the Arsenal's Party section: what a room's idle characters
// gather, and what each one does.
import { josa } from './korean.js'
import { skillLabel } from './labels.js'

export const TRADES_TEXT = {
  roomTrade: '방 전체 채집',
  roomTradeLabel: (room) => `${room}의 한가한 캐릭터가 채집할 것 (각자 고른 것이 있으면 그것을 채집)`,
  roomAuto: '자동: 각자 알아서',
  /** The choice that sends idle characters to the materials the world has least of. */
  scarcest: '자동: 가장 부족한 것',
  followScarcest: '방 설정: 가장 부족한 것',
  /** What a follower of the scarcest gathers now and why: "가죽 채집 중: 지금 세계에서 가장 부족함". */
  scarcestNow: (material) => `${material} 채집 중: 지금 세계에서 가장 부족함`,
  scarcestSoon: '다음 차례에 가장 부족한 것을 고릅니다',
  characterTrade: (name) => `${josa(name, '이/가')} 한가할 때 채집할 것`,
  followRoom: (trade) => `방 설정: ${skillLabel(trade)}`,
  auto: (trade) => (trade ? `자동: ${skillLabel(trade)}` : '자동'),
  note: '한가한 캐릭터는 에이전트가 일을 마친 동안 채집합니다. 캐릭터가 직접 고른 것이 방 설정보다 ' +
    '우선하며, 자동은 게임이 정해 준 채집입니다. "가장 부족한 것"은 다음 건물에 드는 양에 비해 세계에 ' +
    '가장 적은 재료로 캐릭터를 나누고, 매시간 다시 확인합니다.'
}
