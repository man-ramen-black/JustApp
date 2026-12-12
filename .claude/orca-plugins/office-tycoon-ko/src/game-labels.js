// 게임 정보 카드 문구: 직원 카드(레벨, 채집, 능력치, 장비, 특성), 몬스터 카드, 소식의 재료 이름과 숫자
//
// 출처: Agent Center(agent-center-ko/ui/engine/labels.js의 CLASS_LABEL, SKILL_LABEL, MATERIAL_LABEL, SLOT_LABEL,
// ATTRIBUTE_SHORT, RANK_LABEL, MONSTER_KIND_LABEL, AFFIX_LABEL, characterFacts, levelPlus,
// agent-center-ko/ui/engine/game-format.js의 groupDigits, formatAmount, formatShare,
// agent-center-ko/ui/engine/detail-model.js의 직원 카드 구성)
// Copyright (c) 2026 Agent Center contributors, MIT License(licenses/agent-center-LICENSE)
import { CLASS_LABEL, statusText } from './battle.js'

/** 채집과 작업 기술 */
export const SKILL_LABEL = {
  forge: '단조',
  lore: '학식',
  engineering: '공학',
  arcana: '비전',
  command: '지휘',
  mining: '채광',
  fishing: '낚시',
  farming: '농사',
  woodcutting: '벌목',
  hunting: '사냥',
  runecraft: '룬 제작'
}

/** 재료: 작업 재료 먼저, 그다음 채집 재료 */
export const MATERIAL_LABEL = {
  bars: '주괴',
  pages: '문서',
  gears: '톱니',
  crystals: '수정',
  seals: '인장',
  ore: '광석',
  fish: '생선',
  crops: '작물',
  logs: '통나무',
  hides: '가죽',
  runes: '룬'
}

export const SLOT_LABEL = { weapon: '무기', outfit: '복장', tool: '도구' }

/** 능력치 짧은 이름, 카드에 보이는 순서 */
export const ATTRIBUTE_LABEL = {
  strength: '힘',
  arcane: '마력',
  agility: '민첩',
  precision: '정밀',
  resilience: '강인',
  medicine: '의술',
  luck: '행운'
}

export const RANK_LABEL = { normal: '일반', veteran: '노련', elite: '정예', champion: '투사', boss: '보스', legendary: '전설' }
export const KIND_LABEL = { common: '보통', armored: '중갑', ethereal: '영체', boss: '보스' }
export const AFFIX_LABEL = { regenerating: '재생', enraged: '격노', thorny: '가시', swift: '신속', armored: '중갑', ethereal: '영체' }

/** 표에 있으면 그 이름, 없으면 id 그대로 */
export const labelOf = (table, id) => (Object.hasOwn(table, id) ? table[id] : id ?? '')

/** 줄이기 시작하는 수: 이보다 작으면 쉼표만 */
const SHORTEN_FROM = 10_000
const UNITS = [
  [1e12, 'T'],
  [1e9, 'B'],
  [1e6, 'M'],
  [1e3, 'k']
]
/** 줄인 수가 이보다 작으면 소수 한 자리: `2.5 M`, `29 M` */
const ONE_DECIMAL_BELOW = 10

/** 세 자리마다 쉼표: 1152 → `1,152` */
export function groupDigits(whole) {
  return String(whole).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
}

const trimmed = (text) => text.replace(/\.0$/, '')

/** 재료 수: `86`, `1,204`, `12 k`, `2.5 M`(줄인 수는 내림이라 가진 것보다 크게 보이지 않음) */
export function formatAmount(value) {
  const whole = Math.max(0, Math.floor(Number(value) || 0))
  if (whole < SHORTEN_FROM) {
    return groupDigits(whole)
  }
  const [size, unit] = UNITS.find(([threshold]) => whole >= threshold)
  const scaled = whole / size
  const digits = scaled < ONE_DECIMAL_BELOW ? 1 : 0
  const factor = 10 ** digits
  return `${trimmed((Math.floor(scaled * factor) / factor).toFixed(digits))} ${unit}`
}

/** 비율: `12%`, 10%보다 작으면 소수 한 자리(`4.5%`) */
export function formatShare(share) {
  const percent = Number(share) * 100 || 0
  if (percent !== 0 && Math.abs(percent) < 10) {
    return `${trimmed(percent.toFixed(1))}%`
  }
  return `${Math.round(percent)}%`
}

/** 재료 묶음 문구: `문서 3, 인장 1` */
export function materialsText(materials) {
  return Object.entries(materials ?? {})
    .map(([id, amount]) => `${labelOf(MATERIAL_LABEL, id)} ${formatAmount(amount)}`)
    .join(', ')
}

const levelShort = (level) => `Lv ${level}`
const levelPlus = (level) => `+${level}`
const clampShare = (value) => (Number.isFinite(value) ? Math.min(1, Math.max(0, value)) : 0)

/** 장비 칸 아이콘 id(battle-art.js SLOT_ICONS 키): 마법사 무기는 마법 무기, 나머지 직업은 물리 무기 */
const slotIconId = (slot, characterClass) => (slot === 'weapon' ? (characterClass === 'magical' ? 'weapon-magical' : 'weapon-physical') : slot)

/**
 * 직원 카드의 게임 정보, 게임 정보가 없으면 null
 *
 * `facts`는 제목 줄(`치유사 · Lv 15`), `progress`는 레벨 진행 막대, `equipment`는 칸마다 하나(빈 칸은 `없음`),
 * `text`는 칸 하나를 한 줄로 쓴 문구(`복장: 전설 서리 심장 +0`, 마우스를 올리면 보이는 설명).
 */
export function staffCard(game) {
  if (!game) {
    return null
  }
  const progress = clampShare(game.levelProgress ?? 0)
  const progressText = formatShare(progress)
  const attributes = Object.entries(ATTRIBUTE_LABEL)
    .filter(([id]) => typeof game.attributes?.[id] === 'number')
    .map(([id, short]) => ({ id, short, value: game.attributes[id] }))
  const equipment = Object.entries(SLOT_LABEL).map(([slot, slotLabel]) => {
    const item = game.equipment?.[slot] ?? null
    const name = item ? item.name : '없음'
    const level = item ? levelPlus(item.level) : ''
    const legendary = Boolean(item?.legendary)
    const text = item ? `${slotLabel}: ${legendary ? '전설 ' : ''}${name} ${level}` : `${slotLabel}: 없음`
    return { slot, slotLabel, iconId: slotIconId(slot, game.class), name, level, empty: !item, legendary, text }
  })
  return {
    classId: game.class,
    facts: `${labelOf(CLASS_LABEL, game.class)} · ${levelShort(game.level)}`,
    progress,
    progressText,
    progressLabel: `다음 레벨까지 ${progressText}`,
    trade: game.trade ? `채집: ${labelOf(SKILL_LABEL, game.trade)}` : null,
    attributes,
    equipment,
    traits: [...(game.traits ?? [])]
  }
}

/** 몬스터 rank: 값이 없으면 보스 표시로 보스, 그 밖에는 normal */
const rankOf = (monster) => monster.rank ?? (monster.boss ? 'boss' : 'normal')

/**
 * 몬스터 카드, 몬스터가 없으면 null
 *
 * `tag`는 레벨, rank 이름(normal은 뺌), affix 이름, common이 아닌 kind 이름(rank와 같은 이름이면 뺌).
 */
export function monsterCard(game) {
  const monster = game?.monster
  if (!monster) {
    return null
  }
  const rank = rankOf(monster)
  const words = [levelShort(monster.level)]
  if (rank !== 'normal') {
    words.push(labelOf(RANK_LABEL, rank))
  }
  if (monster.affix) {
    words.push(labelOf(AFFIX_LABEL, monster.affix))
  }
  if (monster.kind && monster.kind !== 'common') {
    const kind = labelOf(KIND_LABEL, monster.kind)
    if (!words.includes(kind)) {
      words.push(kind)
    }
  }
  const share = monster.maxHp > 0 ? clampShare(monster.hp / monster.maxHp) : 0
  const healthText = `${groupDigits(Math.max(0, Math.floor(monster.hp)))} / ${groupDigits(Math.max(0, Math.floor(monster.maxHp)))} (${formatShare(share)})`
  const status = statusText(game)
  return {
    name: monster.name,
    rank,
    boss: Boolean(monster.boss),
    tag: words.join(' · '),
    race: monster.raceName ? `종족: ${monster.raceName}` : null,
    health: { share, text: healthText },
    healthLine: `체력 ${healthText}`,
    wave: `웨이브 ${game.wave} · 처치 ${game.waveKills} / ${game.killsToPass}`,
    status: status === '휴식 중' ? '파티 휴식 중' : status ?? '전투 중'
  }
}
