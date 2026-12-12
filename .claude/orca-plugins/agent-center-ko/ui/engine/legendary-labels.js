// The words of legendary loot: what each effect does, worded from the effect itself (the same
// data the engine plays by, so the two cannot drift apart), and the labels of the Relics card, a
// legendary item's details, the agent card and the room. Never touches the DOM.
import { josa } from './korean.js'
import { CLASS_LABEL, materialLabel, SKILL_LABEL } from './labels.js'

const percent = (amount) => `${Math.round(amount * 1000) / 10}%`
/** Hours as a person says them: "15분" under an hour, "2시간" from one. */
export const hoursText = (hours) => (hours < 1 ? `${Math.round(hours * 60)}분` : `${hours}시간`)

/** "광석", "작물과 생선", "통나무, 가죽과 룬". */
export function listText(words) {
  if (words.length <= 1) return words.join('')
  return `${[...words.slice(0, -2), josa(words.at(-2), '과/와')].join(', ')} ${words.at(-1)}`
}

/** 효과에 종족 이름이 함께 오지 않으면 쓰는 종족 id별 한국어 이름(game/bestiary.json의 종족 이름과 같음) */
const RACE_WORD = {
  goblin: '고블린', orc: '오크', troll: '트롤', ogre: '오우거', human: '인간', skeleton: '해골', zombie: '좀비',
  vampire: '흡혈귀', werewolf: '늑대인간', demon: '악마', ghost: '유령', golem: '골렘', elemental: '정령', insect: '곤충',
  spider: '거미', dragon: '용', lizardfolk: '리자드맨', minotaur: '미노타우로스', slime: '슬라임', treant: '트렌트'
}
/** 종족 이름: 콘텐츠가 준 이름, 없으면 RACE_WORD, 그것도 없으면 id */
export const raceWord = (id, raceNames = {}) => raceNames[id] ?? RACE_WORD[id] ?? id

/** 피해 유형의 한국어 이름 */
export const DAMAGE_WORD = { physical: '물리', magical: '마법' }
const damageWord = (type) => (type ? `${DAMAGE_WORD[type] ?? type} ` : '')

/** Monster ranks as an effect names them. */
const RANK_WORDS = {
  normal: '일반 몬스터', veteran: '노련', elite: '정예', champion: '투사', boss: '보스',
  legendary: '전설 보스'
}
/** Who a piece of equipment acts for, by slot. */
const HOLDER_WORD = { weapon: '장착자', outfit: '착용자', tool: '소지자' }
/** What a character does to gather a material: "소지자가 채광할 때". */
const GATHER_VERB = { ore: '채광할', fish: '낚시할', crops: '농사지을', logs: '벌목할', hides: '사냥할', runes: '룬을 새길' }

const ranksText = (ranks) => listText(ranks.map((rank) => RANK_WORDS[rank] ?? rank))
const materialsText = (materials) => listText(materials.map(materialLabel))
const skillWord = (skill) => SKILL_LABEL[skill] ?? skill

/** Each effect type's words: `party` for a relic, `holder` for equipment, given its amount and who. */
const EFFECT_TEXT = {
  attackSpeed: {
    party: (effect) => `파티 공격 속도 +${percent(effect.amount)}, 공학 한도 초과 적용`,
    holder: (effect, who) => `${who} 공격 속도 +${percent(effect.amount)}`
  },
  damage: {
    party: (effect) => {
      if (effect.ranks) return `${ranksText(effect.ranks)}에게 주는 피해 +${percent(effect.amount)}`
      return `파티 전체 ${damageWord(effect.damageType)}피해 +${percent(effect.amount)}`
    },
    holder: (effect, who) => `${who}의 ${damageWord(effect.damageType)}피해 +${percent(effect.amount)}`
  },
  critChance: { holder: (effect, who) => `${who} 치명타 확률 +${percent(effect.amount)}` },
  critDamage: { party: (effect) => `치명타 피해 +${percent(effect.amount)}` },
  staminaDrain: {
    party: (effect) => `몬스터가 빼앗는 기력 ${percent(effect.amount)} 감소`,
    holder: (effect, who) => `${josa(who, '이/가')} 싸우는 동안 몬스터가 빼앗는 기력 ${percent(effect.amount)} 감소`
  },
  staminaPool: { party: (effect) => `파티 기력 총량 +${percent(effect.amount)}` },
  outfitStamina: {
    holder: (effect, who) => `${who}의 복장이 더하는 파티 기력 +${percent(effect.amount)}`
  },
  restTime: { party: (effect) => `파티 휴식 시간 ${effect.amount}초 단축` },
  staminaPerKill: { party: (effect) => `처치할 때마다 파티 기력 ${percent(effect.amount)} 회복` },
  healing: { holder: (effect, who) => `${who} 치유량 +${percent(effect.amount)}` },
  supportAura: { holder: (effect, who) => `${who} 지원 오라 ${percent(effect.amount)} 강화` },
  affixWeakening: {
    party: (effect) => `정예, 투사, 전설 보스의 접사 ${percent(effect.amount)} 약화`
  },
  thorns: { party: (effect) => `가시: 몬스터가 빼앗은 기력의 ${percent(effect.amount)}만큼 몬스터에게 피해` },
  runeCircle: { party: (effect) => `새 몬스터마다 룬 원이 깎는 체력 ${percent(effect.amount)} 증가` },
  itemDrop: { party: (effect) => `처치 시 아이템 획득 확률 +${percent(effect.amount)}` },
  killMaterials: {
    party: (effect) => (effect.materials
      ? `처치로 얻는 ${materialsText(effect.materials)} +${percent(effect.amount)}`
      : `처치로 얻는 재료 +${percent(effect.amount)}`)
  },
  gatherYield: {
    party: (effect) => (effect.materials
      ? `채집으로 얻는 ${materialsText(effect.materials)} +${percent(effect.amount)}`
      : `한가한 캐릭터가 채집하는 모든 재료 +${percent(effect.amount)}`),
    holder: (effect, who) => (effect.materials
      ? `${josa(who, '이/가')} ${GATHER_VERB[effect.materials[0]] ?? '채집할'} 때 ${materialsText(effect.materials)} +${percent(effect.amount)}`
      : `${josa(who, '이/가')} 채집하는 양 +${percent(effect.amount)}`)
  },
  gatherHours: { party: (effect) => `한가한 캐릭터가 마지막 토큰 뒤에도 ${hoursText(effect.amount)} 더 채집` },
  gatherXp: { party: (effect) => `채집 기술 경험치 +${percent(effect.amount)}` },
  characterXp: { party: (effect) => `방의 모든 캐릭터 경험치 +${percent(effect.amount)}` },
  skillXp: {
    party: (effect) => `모든 캐릭터의 토큰이 주는 ${skillWord(effect.skill)} 경험치 +${percent(effect.amount)}`,
    holder: (effect, who) => `${who}의 토큰이 주는 ${skillWord(effect.skill)} 경험치 +${percent(effect.amount)}`
  },
  upgradeCost: { party: (effect) => `아이템 강화에 드는 재료 ${percent(effect.amount)} 감소` },
  raceDamage: {
    party: (effect, who, { raceNames = {} } = {}) =>
      `${listText((effect.races ?? []).map((id) => raceWord(id, raceNames)))}에게 주는 피해 +${percent(effect.amount)}`,
    world: (effect, who, { raceNames = {} } = {}) =>
      `${listText((effect.races ?? []).map((id) => raceWord(id, raceNames)))}에게 주는 피해 +${percent(effect.amount)}`
  },
  legendaryPity: {
    world: (effect) => `보스가 전설을 떨어뜨리지 않을 때마다 쌓이는 추가 전설 확률 +${percent(effect.amount)}`
  },
  marketFee: { world: (effect) => `시장 수수료 ${percent(effect.amount)} 인하` }
}
/**
 * The party effects the bestiary gives a whole world (scope `world`) read as a relic's do: they act
 * on every party of the world the way a relic acts on its room's.
 */
const WORLD_AS_PARTY = [
  'damage', 'critDamage', 'staminaDrain', 'staminaPool', 'restTime', 'staminaPerKill', 'affixWeakening', 'thorns',
  'runeCircle', 'itemDrop', 'killMaterials', 'gatherHours', 'gatherXp', 'characterXp', 'upgradeCost'
]
for (const type of WORLD_AS_PARTY) EFFECT_TEXT[type].world = EFFECT_TEXT[type].party

/**
 * What an effect does, in words: "몬스터가 빼앗는 기력 5% 감소", "장착자 치명타 확률 +4%",
 * "오크에게 주는 피해 +3%". '' for an effect this version cannot word.
 *
 * @param {{ effect: string, scope: string, amount: number }} effect
 * @param {string} [slot] the equipment's slot, for who a holder effect acts for
 * @param {{ raceNames?: Record<string, string> }} [context] the names of the races a bestiary
 *   effect names, by id
 */
export function effectText(effect, slot, context = {}) {
  const words = EFFECT_TEXT[effect?.effect]?.[effect.scope]
  return words ? words(effect, HOLDER_WORD[slot] ?? '소지자', context) : ''
}

/** The effect types this module can word, for a test to compare with the engine's. */
export const WORDED_EFFECTS = Object.fromEntries(Object.entries(EFFECT_TEXT).map(([type, scopes]) => [type, Object.keys(scopes)]))

/** What each kind of legendary loot is called. */
export const KIND_LABEL = { relic: '유물', 'boss-relic': '보스 유물', equipment: '전설', 'instance-relic': '던전 유물' }

/** Where an entry comes from, for its details: "Gorrath의 고유품, 판매 안 함". */
export function sourceText(entry) {
  if (entry.instance) return `${entry.instance.name} 첫 클리어 보상, 판매 안 함`
  if (entry.boss) return entry.kind === 'equipment' ? `${josa(entry.boss.name, '이/가')} 떨어뜨림` : `${entry.boss.name}의 고유품, 판매 안 함`
  return '전설 보스가 떨어뜨림'
}

/** Who gathers a trade, for a tool made for it. */
const TRADE_WORKER = {
  mining: '광부', fishing: '낚시꾼', farming: '농부', woodcutting: '나무꾼', hunting: '사냥꾼',
  runecraft: '룬 장인'
}

/** Who a piece of legendary equipment is made for: "전사 전용", "광부 전용". */
export function madeForText(entry) {
  if (entry.trade) return `${TRADE_WORKER[entry.trade] ?? `${SKILL_LABEL[entry.trade] ?? entry.trade} 채집 캐릭터`} 전용`
  return entry.class ? `${CLASS_LABEL[entry.class] ?? entry.class} 전용` : ''
}

export const RELICS = {
  title: '유물',
  active: '활성 유물',
  noneActive: '활성 유물이 없습니다. 아래에서 하나를 고르세요.',
  owned: (count, total) => `${total}개 중 ${count}개 찾음`,
  slots: '방이 가진 유물',
  emptySlot: '빈 유물 칸: 전설 보스가 유물을 떨어뜨리고, 일부 보스는 고유 유물을 지킵니다',
  teaser: '아직 유물이 없습니다. 이 방이 처음 물리친 보스가 유물 하나를 남기고, 전설 보스는 더 떨어뜨리며, ' +
    '몇몇 보스는 고유 유물을 지킵니다.',
  hint: '유물은 한 번에 하나만 활성화되며 파티 전체를 돕습니다. 하나를 골라 활성화하거나, ' +
    '"활성 유물 없음"을 고르면 모두 끕니다.',
  slotLabel: (name, text, isActive) => `${name}: ${text}${isActive ? '. 활성' : '. 활성화하기'}`,
  nowActive: (name) => `${josa(name, '이/가')} 이제 활성 유물입니다.`,
  /** The control that leaves the room with no active relic. */
  deactivate: '활성 유물 없음',
  deactivateLabel: (name) => `${name} 넣어 두기: 활성 유물 없음`,
  noneNow: '지금은 활성 유물이 없습니다.',
  pictureAlt: (name) => name
}

export const LEGENDARY_ITEM = {
  buff: '효과',
  source: '출처',
  madeFor: '전용',
  heldOnly: '캐릭터가 지니고 있을 때만 효과가 있습니다.',
  slotNote: '전설'
}

/** A relic on a city's stall. */
export const STALL_RELIC = {
  kicker: '유물',
  ownsAll: '이 도시의 유물이 나와 있지만, 받을 방이 이미 둘 다 가지고 있습니다.',
  soldToday: '오늘의 유물은 팔렸습니다. 가끔 다른 유물이 나옵니다.',
  buyLabel: (name, price) => `유물 ${name}, ${price}에 구매`
}

export const LEGENDARY_EVENT = {
  found: (name) => `전설! ${name}`
}

/** The agent card's line about the room's active relic: "유물: Rimeheart · 몬스터가 빼앗는 기력 5% 감소". */
export const relicLine = (name, text) => `유물: ${name} · ${text}`
/** The band's mark of an active relic, as a tooltip and to a screen reader. */
export const bandRelicLabel = (name, text) => `활성 유물: ${name}. ${text}`
