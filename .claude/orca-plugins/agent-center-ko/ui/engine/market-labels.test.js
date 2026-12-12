import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  formatCoins,
  formatPrice,
  offerBlockText,
  offerFacts,
  ofHeld,
  priceEach,
  rateText,
  sellButton,
  tradeButton,
  tradeWhy
} from './market-labels.js'

test('a unit price keeps two decimals below ten coins and none above', () => {
  assert.equal(formatPrice(5.4), '5.4')
  assert.equal(formatPrice(2), '2')
  assert.equal(formatPrice(0.054), '0.05')
  assert.equal(formatPrice(0.001), '0.01 미만')
  assert.equal(formatPrice(12.7), '12')
})

test('a price says whether it is above or below the city\'s usual with a sign, not colour alone', () => {
  assert.equal(priceEach(5.4, 'up'), '개당 5.4 ▲')
  assert.equal(priceEach(5.4, 'down'), '개당 5.4 ▼')
  assert.equal(priceEach(5.4, 'usual'), '개당 5.4')
})

test('coins are counted to the coin until they are many', () => {
  assert.equal(formatCoins(70_710), '70,710')
  assert.equal(formatCoins(2.5e9), '2.5 B')
})

test('the Sell and Trade buttons state the whole deal, and say only the action with no deal', () => {
  assert.equal(sellButton(300, 708), '300개를 708 코인에 판매')
  assert.equal(sellButton(1, 1), '1개를 1 코인에 판매')
  assert.equal(sellButton(0, 0), '판매')
  assert.equal(tradeButton({ amount: 555, fromId: 'bars', units: 260, toId: 'crops' }), '주괴 555를 작물 260으로 거래')
  assert.equal(tradeButton({ amount: 3, fromId: 'bars', units: 0, toId: 'crops' }), '거래')
})

test('a trade reads how much of a stock is given, the rate, and why it gives nothing', () => {
  assert.equal(ofHeld(555, 1204, 'bars'), '주괴 1,204 중 555')
  assert.equal(rateText(2.1346, 'crops', 'bars'), '주괴 2.13당 작물 1')
  assert.equal(rateText(2, 'crops', 'bars'), '주괴 2당 작물 1')
  assert.equal(rateText(0.7, 'ore', 'crops'), '작물 1당 광석 1.43')
  assert.equal(tradeWhy('none', { amount: 0, fromId: 'bars', toId: 'crops' }), '낼 주괴 양을 고르세요.')
  assert.equal(tradeWhy('tooLittle', { amount: 1, fromId: 'bars', toId: 'crops' }), '주괴 1로는 작물 1개도 받을 수 없습니다.')
})

test('a stall piece reads its facts and why it cannot be bought', () => {
  assert.equal(offerFacts({ tier: 3, slot: 'weapon', damageType: 'magical', power: 4 }), '3단계 · 무기, 마법 · 장비 레벨 4')
  assert.equal(offerBlockText('coins', { price: 1500, coins: 400 }), '1,100 코인 더 필요합니다.')
  assert.equal(offerBlockText('sold', { price: 1, coins: 0 }), '오늘 팔렸습니다.')
  assert.equal(offerBlockText(null, { price: 1, coins: 9 }), '')
})
