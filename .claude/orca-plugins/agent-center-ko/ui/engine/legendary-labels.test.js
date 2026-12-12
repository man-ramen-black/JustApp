import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { EFFECT_TYPES } from '../../src/game/legendary-content.mjs'
import { materialLabel, SKILL_LABEL } from './labels.js'
import { DAMAGE_WORD, effectText, hoursText, listText, madeForText, sourceText, WORDED_EFFECTS } from './legendary-labels.js'

const shipped = JSON.parse(readFileSync(new URL('../../game/legendary.json', import.meta.url), 'utf8')).legendary

/** The amount as the text must show it: a share as a percentage, seconds and hours as they are. */
function shownAmount(effect) {
  if (effect.effect === 'restTime') return `${effect.amount}초`
  if (effect.effect === 'gatherHours') return hoursText(effect.amount)
  return `${Math.round(effect.amount * 1000) / 10}%`
}

test('every effect type the engine knows has words for each scope it acts in', () => {
  assert.deepEqual(Object.keys(WORDED_EFFECTS).sort(), Object.keys(EFFECT_TYPES).sort())
  for (const [type, { scopes }] of Object.entries(EFFECT_TYPES)) {
    assert.deepEqual([...WORDED_EFFECTS[type]].sort(), [...scopes].sort(), type)
  }
})

test('every shipped item\'s shown text states its effect\'s amount and qualifiers', () => {
  for (const entry of shipped) {
    const text = effectText(entry.effect, entry.slot)
    assert.ok(text.includes(shownAmount(entry.effect)), `${entry.id}: ${text}`)
    for (const material of entry.effect.materials ?? []) assert.ok(text.includes(materialLabel(material)), `${entry.id}: ${text}`)
    if (entry.effect.damageType) assert.ok(text.includes(DAMAGE_WORD[entry.effect.damageType]), `${entry.id}: ${text}`)
    if (entry.effect.skill) assert.ok(text.includes(SKILL_LABEL[entry.effect.skill]), `${entry.id}: ${text}`)
    assert.ok(!/undefined|NaN/.test(text), `${entry.id}: ${text}`)
  }
})

test('a relic\'s text speaks of the party and equipment\'s of who holds it', () => {
  assert.equal(effectText({ effect: 'staminaDrain', scope: 'party', amount: 0.05 }), '몬스터가 빼앗는 기력 5% 감소')
  assert.equal(effectText({ effect: 'staminaDrain', scope: 'holder', amount: 0.04 }, 'weapon'),
    '장착자가 싸우는 동안 몬스터가 빼앗는 기력 4% 감소')
  assert.equal(effectText({ effect: 'attackSpeed', scope: 'holder', amount: 0.04 }, 'outfit'), '착용자 공격 속도 +4%')
  assert.equal(effectText({ effect: 'gatherYield', scope: 'holder', amount: 0.12, materials: ['ore'] }, 'tool'),
    '소지자가 채광할 때 광석 +12%')
  assert.equal(effectText({ effect: 'damage', scope: 'party', amount: 0.06, ranks: ['boss', 'legendary'] }),
    '보스와 전설 보스에게 주는 피해 +6%')
  assert.equal(effectText({ effect: 'teleport', scope: 'party', amount: 1 }), '')
})

test('hours under one read as minutes', () => {
  assert.equal(hoursText(0.25), '15분')
  assert.equal(hoursText(2), '2시간')
})

test('lists read as a sentence', () => {
  assert.equal(listText(['광석']), '광석')
  assert.equal(listText(['작물', '생선']), '작물과 생선')
  assert.equal(listText(['통나무', '가죽', '룬']), '통나무, 가죽과 룬')
})

test('an item says where it comes from and who it is made for', () => {
  assert.equal(sourceText({ kind: 'equipment', boss: { name: 'Gorrath' } }), 'Gorrath가 떨어뜨림')
  assert.equal(sourceText({ kind: 'boss-relic', boss: { name: 'Skrix' } }), 'Skrix의 고유품, 판매 안 함')
  assert.equal(madeForText({ class: 'physical' }), '전사 전용')
  assert.equal(madeForText({ trade: 'mining' }), '광부 전용')
})

const bestiary = JSON.parse(readFileSync(new URL('../../game/bestiary.json', import.meta.url), 'utf8'))

test('every bestiary perk and hunter level is worded with its amount and qualifiers', () => {
  const effects = [...bestiary.races.map((race) => race.perk), ...bestiary.hunter.levels.flat()]
  for (const effect of effects) {
    const text = effectText(effect)
    assert.ok(text.includes(shownAmount(effect)), `${effect.effect}: ${text}`)
    if (effect.damageType) assert.ok(text.includes(DAMAGE_WORD[effect.damageType]), text)
    assert.ok(!/undefined|NaN/.test(text), text)
  }
})

test('damage against a race names the race as the bestiary calls it', () => {
  const effect = { effect: 'raceDamage', scope: 'world', amount: 0.045, races: ['orc'] }
  assert.equal(effectText(effect, undefined, { raceNames: { orc: '오크족' } }), '오크족에게 주는 피해 +4.5%')
  assert.equal(effectText(effect), '오크에게 주는 피해 +4.5%')
})

test('an instance relic is worded for the whole party and says where it is won', () => {
  assert.equal(effectText({ effect: 'raceDamage', scope: 'party', amount: 0.05, races: ['skeleton', 'lizardfolk'] }),
    '해골과 리자드맨에게 주는 피해 +5%')
  assert.equal(effectText({ effect: 'skillXp', scope: 'party', amount: 0.05, skill: 'lore' }),
    '모든 캐릭터의 토큰이 주는 학식 경험치 +5%')
  assert.equal(sourceText({ kind: 'instance-relic', instance: { name: 'The Sunken Crypt' } }),
    'The Sunken Crypt 첫 클리어 보상, 판매 안 함')
})
