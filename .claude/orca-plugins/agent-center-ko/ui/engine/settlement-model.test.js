import { test } from 'node:test'
import assert from 'node:assert/strict'
import { SETTLEMENT, buildingEffectText } from './settlement-labels.js'
import { TEASER_LEVELS, badgeModel, buildingModel, campCosts, heroModel, settlementArtUrl } from './settlement-model.js'

const stage = (index, id, name, from) =>
  ({ index, number: index + 1, count: 7, id, name, from, art: `ui/settlement/stage-${index + 1}-${id}.png`, alt: `${name} 풍경`, bonus: [] })

function settlement(extra = {}) {
  return {
    total: 31,
    stage: stage(3, 'village', '마을', 30),
    next: { kind: 'stage', ...stage(4, 'town', '읍', 60), have: 1, need: 30 },
    stars: 0,
    bonuses: [],
    buildings: [],
    ...extra
  }
}

const tier = (number, name, from) => ({ tier: number, name, from, art: `ui/settlement/building-hearth-${number}.png` })
function building(extra = {}) {
  return {
    id: 'hearth', upgradeId: 'campfire', name: '화덕', level: 4, tier: 1, tierCount: 3,
    current: tier(1, '화덕', 1), nextTier: tier(2, '조리 화덕', 5),
    open: true, opensAt: null, cost: { fish: 10, crops: 10 }, affordable: true, coinPrice: null,
    effect: { staminaAfterKill: 0.27 }, nextEffect: { staminaAfterKill: 0.3 },
    ...extra
  }
}

test('the hero names the stage, its number and the building levels to the next one', () => {
  const hero = heroModel(settlement())
  assert.equal(hero.name, '마을')
  assert.equal(hero.stageText, '단계 4/7')
  assert.equal(hero.progressText, '읍이 되기까지 건물 레벨 31/60')
  assert.ok(Math.abs(hero.share - 1 / 30) < 1e-9)
  assert.match(hero.alt, /^마을 풍경\. 지금 정착지는 마을, 단계 4\/7입니다\.$/)
})

test('past the last stage the hero counts towards the next renovation star', () => {
  const hero = heroModel(settlement({ stars: 2, next: { kind: 'star', stars: 3, have: 10, need: 50 } }))
  assert.equal(hero.progressText, SETTLEMENT.toStar(10, 50))
  assert.equal(hero.share, 0.2)
  assert.equal(hero.stars, 2)
})

test('단계 이름 뒤 조사가 받침에 맞음', () => {
  assert.equal(SETTLEMENT.toStage(0, 1, '전초기지'), '전초기지가 되기까지 건물 레벨 0/1')
  assert.equal(SETTLEMENT.toStage(0, 1, '읍'), '읍이 되기까지 건물 레벨 0/1')
})

test('a building card says its tier, level and what the next level does', () => {
  const card = buildingModel(building())
  assert.equal(card.tierName, '화덕')
  assert.equal(card.tierText, '단계 1/3')
  assert.equal(card.levelText, 'Lv 4')
  assert.equal(card.nowText, '처치할 때마다 잃은 기력의 27% 회복')
  assert.equal(card.nextText, '처치할 때마다 잃은 기력의 30% 회복')
  assert.equal(card.nextTierText, '조리 화덕까지 1레벨')
})

test('the next tier shows as a teaser only when it is near', () => {
  assert.equal(buildingModel(building()).teaser.name, '조리 화덕')
  assert.equal(buildingModel(building({ level: 5 - TEASER_LEVELS - 1 })).teaser, null)
  assert.equal(buildingModel(building({ level: 20, tier: 3, current: tier(3, '화덕 회관', 15), nextTier: null })).teaser, null)
})

test('an unbuilt building is its first tier, faded, and a locked one says when it opens', () => {
  const unbuilt = buildingModel(building({ level: 0, tier: 0 }))
  assert.equal(unbuilt.isBuilt, false)
  assert.equal(unbuilt.tierName, SETTLEMENT.notBuilt)
  assert.equal(unbuilt.nowText, SETTLEMENT.notBuilt)
  assert.equal(unbuilt.teaser, null)
  const locked = buildingModel(building({ level: 0, tier: 0, open: false, opensAt: { name: '촌락', from: 5 } }))
  assert.equal(locked.lockedText, '촌락 단계에 열림 (건물 레벨 합계 5)')
})

test('every building says what it does', () => {
  const percent = (share) => `${Math.round(share * 1000) / 10}%`
  assert.equal(buildingEffectText('storehouse', { marketFee: 0.091 }, percent), '시장 수수료 9.1%')
  assert.equal(buildingEffectText('defences', { staminaDrainCut: 0.012 }, percent), '몬스터가 빼앗는 기력 1.2% 감소')
  assert.equal(buildingEffectText('workbench', { upgradeCostFactor: 0.8 }, percent), '아이템 강화 비용이 원래 가격의 80%')
  assert.equal(buildingEffectText('runeCircle', { monsterHealthCut: 0.1 }, percent), '몬스터가 체력이 10% 줄어든 채 등장')
})

test('the badge names the stage, and the Camp tab marks the prices of open buildings only', () => {
  const world = { settlement: settlement({ buildings: [building(), building({ open: false, cost: { bars: 9 } })] }) }
  assert.deepEqual(badgeModel(world), { art: world.settlement.stage.art, name: '마을', stars: 0, label: SETTLEMENT.badgeOpen('마을') })
  assert.equal(badgeModel({}), null)
  assert.deepEqual(campCosts(world), [{ fish: 10, crops: 10 }])
  assert.deepEqual(campCosts({ upgrades: [{ cost: { ore: 1 } }] }), [{ ore: 1 }])
  assert.equal(settlementArtUrl('../', 'ui/settlement/stage-1-camp.png'), '../ui/settlement/stage-1-camp.png')
})
