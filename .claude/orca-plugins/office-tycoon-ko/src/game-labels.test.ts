// 직원 카드와 몬스터 카드 문구 테스트
import { assert, test } from 'orca/testing'
import { SLOT_ICONS } from './battle-art.js'
import { AFFIX_LABEL, ATTRIBUTE_LABEL, KIND_LABEL, MATERIAL_LABEL, RANK_LABEL, SKILL_LABEL, SLOT_LABEL, formatAmount, formatShare, groupDigits, materialsText, monsterCard, staffCard } from './game-labels.js'

/** Agent Center 상태(GET /api/state)의 캐릭터를 center.ts staffGame으로 줄인 모양 */
const healer = {
  class: 'support',
  level: 15,
  levelProgress: 0.994,
  attributes: { strength: 1, arcane: 1, agility: 11, precision: 8, resilience: 5, medicine: 16, luck: 10 },
  equipment: { weapon: null, outfit: { name: '깎아 만든 곤봉', tier: 1, level: 3, legendary: false }, tool: { name: '서리 심장', tier: 5, level: 0, legendary: true } },
  trade: 'woodcutting',
  traits: ['땜장이']
}

test('라벨 표는 Agent Center labels.js와 같음', () => {
  assert.deepEqual(ATTRIBUTE_LABEL, { strength: '힘', arcane: '마력', agility: '민첩', precision: '정밀', resilience: '강인', medicine: '의술', luck: '행운' })
  assert.deepEqual(Object.keys(ATTRIBUTE_LABEL), ['strength', 'arcane', 'agility', 'precision', 'resilience', 'medicine', 'luck'])
  assert.deepEqual(SLOT_LABEL, { weapon: '무기', outfit: '복장', tool: '도구' })
  assert.deepEqual(SKILL_LABEL, { forge: '단조', lore: '학식', engineering: '공학', arcana: '비전', command: '지휘', mining: '채광', fishing: '낚시', farming: '농사', woodcutting: '벌목', hunting: '사냥', runecraft: '룬 제작' })
  assert.deepEqual(RANK_LABEL, { normal: '일반', veteran: '노련', elite: '정예', champion: '투사', boss: '보스', legendary: '전설' })
  assert.deepEqual(KIND_LABEL, { common: '보통', armored: '중갑', ethereal: '영체', boss: '보스' })
  assert.deepEqual(AFFIX_LABEL, { regenerating: '재생', enraged: '격노', thorny: '가시', swift: '신속', armored: '중갑', ethereal: '영체' })
  assert.deepEqual(MATERIAL_LABEL, { bars: '주괴', pages: '문서', gears: '톱니', crystals: '수정', seals: '인장', ore: '광석', fish: '생선', crops: '작물', logs: '통나무', hides: '가죽', runes: '룬' })
})

test('숫자는 천 단위 쉼표, 10,000부터 단위를 붙여 줄이고 내림', () => {
  assert.equal(groupDigits(1152), '1,152')
  assert.equal(groupDigits(1234567), '1,234,567')
  assert.equal(groupDigits(12), '12')
  assert.equal(formatAmount(1204), '1,204')
  assert.equal(formatAmount(12_999), '12 k')
  assert.equal(formatAmount(2_560_000), '2.5 M')
  assert.equal(formatAmount(-3), '0')
})

test('비율은 Agent Center formatShare처럼 10% 아래는 소수 한 자리', () => {
  assert.equal(formatShare(0.852), '85%')
  assert.equal(formatShare(0.045), '4.5%')
  assert.equal(formatShare(0), '0%')
  assert.equal(formatShare(1), '100%')
})

test('재료 문구: 재료 이름과 수를 쉼표로 잇고 모르는 재료는 id 그대로', () => {
  assert.equal(materialsText({ pages: 3, seals: 1 }), '문서 3, 인장 1')
  assert.equal(materialsText({ stardust: 2 }), 'stardust 2')
  assert.equal(materialsText({}), '')
})

test('직원 카드: 직업과 레벨, 진행도, 채집, 능력치, 장비, 특성', () => {
  const card = staffCard(healer)
  assert.equal(card.classId, 'support')
  assert.equal(card.facts, '치유사 · Lv 15')
  assert.equal(card.progress, 0.994)
  assert.equal(card.progressText, '99%')
  assert.equal(card.progressLabel, '다음 레벨까지 99%')
  assert.equal(card.trade, '채집: 벌목')
  assert.deepEqual(card.attributes.map((attribute: any) => `${attribute.short} ${attribute.value}`), ['힘 1', '마력 1', '민첩 11', '정밀 8', '강인 5', '의술 16', '행운 10'])
  assert.deepEqual(card.equipment.map((slot: any) => slot.text), ['무기: 없음', '복장: 깎아 만든 곤봉 +3', '도구: 전설 서리 심장 +0'])
  assert.deepEqual(card.equipment.map((slot: any) => [slot.slot, slot.iconId, slot.name, slot.level, slot.empty, slot.legendary]), [
    ['weapon', 'weapon-physical', '없음', '', true, false],
    ['outfit', 'outfit', '깎아 만든 곤봉', '+3', false, false],
    ['tool', 'tool', '서리 심장', '+0', false, true]
  ])
  assert.deepEqual(card.traits, ['땜장이'])
})

test('직원 카드: 마법사 무기 아이콘은 마법 무기, 채집과 특성이 없으면 빈 값, 빠진 능력치는 뺌', () => {
  const card = staffCard({ ...healer, class: 'magical', trade: null, traits: [], attributes: { strength: 2, luck: 4 } })
  assert.equal(card.facts, '마법사 · Lv 15')
  assert.equal(card.equipment[0].iconId, 'weapon-magical')
  assert.equal(card.trade, null)
  assert.deepEqual(card.traits, [])
  assert.deepEqual(card.attributes.map((attribute: any) => attribute.id), ['strength', 'luck'])
  assert.equal(staffCard({ ...healer, trade: 'stargazing' }).trade, '채집: stargazing')
})

test('직원 카드: 게임 정보가 없으면 null', () => {
  assert.equal(staffCard(null), null)
  assert.equal(staffCard(undefined), null)
})

/** center.ts floorGame 모양의 팀 전투 */
const fight = (monster: object = {}, extra: object = {}) => ({
  wave: 9,
  waveKills: 3,
  killsToPass: 10,
  kills: 40,
  party: 'fighting',
  pausedBy: null,
  stamina: 0.5,
  attackSpeed: 1,
  monster: { name: '가시 해골', kind: 'common', rank: 'elite', level: 9, hp: 1152, maxHp: 1352, boss: false, shape: 'tall', color: '#ccc', look: null, affix: 'thorny', race: 'skeleton', raceName: '해골', ...monster },
  events: [],
  ...extra
})

test('몬스터 카드: 이름, 레벨과 rank와 affix, 종족, 체력, 웨이브, 전투 상태', () => {
  const card = monsterCard(fight())
  assert.equal(card.name, '가시 해골')
  assert.equal(card.tag, 'Lv 9 · 정예 · 가시')
  assert.equal(card.race, '종족: 해골')
  assert.equal(card.health.share, 1152 / 1352)
  assert.equal(card.health.text, '1,152 / 1,352 (85%)')
  assert.equal(card.healthLine, '체력 1,152 / 1,352 (85%)')
  assert.equal(card.wave, '웨이브 9 · 처치 3 / 10')
  assert.equal(card.status, '전투 중')
  assert.equal(card.rank, 'elite')
})

test('몬스터 카드: normal은 rank 없이, common이 아닌 kind는 kind 이름, 보스 kind와 rank는 한 번만', () => {
  assert.equal(monsterCard(fight({ rank: 'normal', affix: null })).tag, 'Lv 9')
  assert.equal(monsterCard(fight({ rank: null, affix: null })).tag, 'Lv 9')
  assert.equal(monsterCard(fight({ rank: 'veteran', affix: null, kind: 'armored' })).tag, 'Lv 9 · 노련 · 중갑')
  assert.equal(monsterCard(fight({ rank: 'boss', affix: null, kind: 'boss', boss: true })).tag, 'Lv 9 · 보스')
  assert.equal(monsterCard(fight({ rank: null, affix: null, kind: 'boss', boss: true })).tag, 'Lv 9 · 보스')
  assert.equal(monsterCard(fight({ rank: 'champion', affix: 'swift', kind: 'ethereal' })).tag, 'Lv 9 · 투사 · 신속 · 영체')
})

test('몬스터 카드: 종족 이름이 없으면 종족 줄 없음, 최대 체력이 0이면 비율 0', () => {
  assert.equal(monsterCard(fight({ raceName: null })).race, null)
  const empty = monsterCard(fight({ hp: 0, maxHp: 0 }))
  assert.equal(empty.health.share, 0)
  assert.equal(empty.health.text, '0 / 0 (0%)')
})

test('몬스터 카드 상태: 휴식, 응답 대기, 막힘', () => {
  assert.equal(monsterCard(fight({}, { party: 'resting' })).status, '파티 휴식 중')
  assert.equal(monsterCard(fight({}, { party: 'paused', pausedBy: 'waiting' })).status, '응답 대기로 멈춤')
  assert.equal(monsterCard(fight({}, { party: 'paused', pausedBy: 'blocked' })).status, '막힘으로 멈춤')
})

test('몬스터 카드: 몬스터가 없거나 게임 정보가 없으면 null', () => {
  assert.equal(monsterCard(fight({}, { monster: null })), null)
  assert.equal(monsterCard(null), null)
})

test('직원 카드 장비 칸 아이콘 id는 battle-art.js SLOT_ICONS에 있는 10 × 10 아이콘', () => {
  for (const characterClass of ['physical', 'magical', 'defense', 'support']) {
    for (const slot of staffCard({ ...healer, class: characterClass }).equipment) {
      const icon = (SLOT_ICONS as any)[slot.iconId]
      assert.ok(icon, `${characterClass} ${slot.slot}: ${slot.iconId}`)
      assert.equal(icon.rows.length, 10)
      assert.ok(icon.rows.every((row: string) => row.length === 10))
    }
  }
})
