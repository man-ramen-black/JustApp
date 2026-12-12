import assert from 'node:assert/strict'
import { test } from 'node:test'
import { cityRankModel } from './city-rank-model.js'

const charter = (name, perk, effect) => ({ name, perk, effect })
/** A city as the view state gives it, at rank II on its way to III. */
const city = (rank = {}) => ({
  id: 'goldmill',
  name: 'Goldmill',
  rank: {
    rank: 2,
    max: 5,
    title: '읍',
    standing: 1_500,
    fee: 0.095,
    perks: [charter("Millers' Charter", "Millers' Bread", { effect: 'gatherHours', scope: 'world', amount: 0.15 })],
    legendary: [{ id: 'blightmoon-sickle', name: 'Blightmoon Sickle' }],
    next: {
      rank: 3,
      title: '도시',
      standing: 3_000,
      coins: 900,
      materials: { ore: 180, bars: 180 },
      charter: charter('Harvest Guild Charter', 'Harvest Lore', { effect: 'gatherXp', scope: 'world', amount: 0.005 }),
      feeCut: 0.005,
      extraOffer: false,
      tierBonus: true,
      relicMoreOften: false,
      legendary: false,
      block: 'standing'
    },
    ...rank
  }
})

test('a city without ranks has no rank card', () => {
  assert.equal(cityRankModel({ id: 'goldmill' }, { coins: 0 }), null)
})

test('the card names the rank, the standing towards the next and why the charter waits', () => {
  const model = cityRankModel(city(), { coins: 5_000 })
  assert.equal(model.heading, '등급 II · 읍')
  assert.equal(model.progress.share, 0.5)
  assert.equal(model.progress.text, '등급 III까지 1,500 / 3,000')
  assert.equal(model.feeText, '이곳 수수료: 9.5%')
  assert.match(model.perks[0].text, /^Millers' Bread: 한가한 캐릭터가 마지막 토큰 뒤에도 9분 더 채집/)
  assert.equal(model.next.heading, '다음: 등급 III · 도시')
  assert.equal(model.next.charter, 'Harvest Guild Charter')
  assert.match(model.next.gains[0], /^Harvest Lore: 채집 기술 경험치 \+0.5%/)
  assert.ok(model.next.gains.includes('노점이 한 단계 높은 장비를 팝니다'))
  assert.equal(model.next.blockText, '먼저 이곳에서 거래해 평판을 1,500 더 쌓아야 합니다')
})

test('with the standing reached, the bar is full and a missing price says what is short', () => {
  const ready = city({ standing: 3_200, next: { ...city().rank.next, block: 'coins' } })
  const model = cityRankModel(ready, { coins: 100 })
  assert.equal(model.progress.share, 1)
  assert.equal(model.progress.text, '3,000 달성: 등급 III 준비 완료')
  assert.equal(model.next.blockText, '코인 800 부족')
  assert.equal(cityRankModel(city({ next: { ...city().rank.next, block: null } }), { coins: 1e6 }).next.blockText, '')
})

test('at the last rank the card says so and names the legendary pieces the stall may sell', () => {
  const model = cityRankModel(city({ rank: 5, title: '황금기', next: null }), { coins: 0 })
  assert.equal(model.next, null)
  assert.equal(model.progress.share, 1)
  assert.match(model.topText, /Blightmoon Sickle/)
})

test('a city holding its festival says so on its card', () => {
  assert.match(cityRankModel(city({ festival: true }), { coins: 0 }).festivalText, /^이번 주 축제/)
  assert.equal(cityRankModel(city(), { coins: 0 }).festivalText, '')
})
