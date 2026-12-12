import assert from 'node:assert/strict'
import { test } from 'node:test'
import { withTitle } from './achievement-labels.js'
import {
  achievementEffects,
  achievementGroups,
  achievementRow,
  highlightText,
  partyTitleOf,
  stripBars,
  summaryLines,
  titleOptions
} from './achievement-model.js'

const ROOM = 'local:/work/rumble-banana'
const OTHER = 'local:/work/sneaky-pancake'

test('a party\'s title is the one its room wears, and none for another room', () => {
  const game = { achievements: { partyTitles: { [ROOM]: { id: 'monsters-4', title: 'the Relentless' } } } }
  assert.equal(partyTitleOf(game, ROOM), 'the Relentless')
  assert.equal(partyTitleOf(game, OTHER), null)
  assert.equal(partyTitleOf(undefined, ROOM), null)
})

test('칭호는 이름 앞에 붙음', () => {
  assert.equal(withTitle('Pip', '불굴의'), '불굴의 Pip')
  assert.equal(withTitle('Pip', '트롤의 재앙'), '트롤의 재앙 Pip')
  assert.equal(withTitle('Pip', null), 'Pip')
})

test('an achievement in progress shows its value of its target, an earned one its date', () => {
  const going = achievementRow({ id: 'a', points: 10, name: 'Warming Up', description: 'd', share: 0.5, value: 50, target: 100 })
  assert.equal(going.progressText, '50 / 100')
  assert.equal(going.isEarned, false)
  const done = achievementRow({ id: 'b', points: 5, name: 'First Blood', description: 'd', share: 1, earnedAt: Date.UTC(2026, 0, 5) })
  assert.equal(done.isEarned, true)
  assert.match(done.progressText, / 달성$/)
})

test('a hidden achievement not earned yet is shown as a secret', () => {
  const secret = achievementRow({ id: 'c', points: 100, hidden: true, share: 0 })
  assert.equal(secret.isSecret, true)
  assert.equal(secret.name, '숨겨진 업적')
})

test('a group counts its earned achievements and keeps the catalogue\'s order', () => {
  const [group] = achievementGroups({ groups: [{ id: 'battle', name: 'Battle', earned: 1, list: [
    { id: 'a', points: 5, name: 'A', description: 'd', share: 1, earnedAt: 1 },
    { id: 'b', points: 10, name: 'B', description: 'd', share: 0, value: 0, target: 100 }
  ] }] })
  assert.equal(group.count, '1/2')
  assert.equal(group.share, 0.5)
  assert.deepEqual(group.rows.map((row) => row.id), ['a', 'b'])
})

test('the title picker offers no title, then every title earned', () => {
  assert.deepEqual(titleOptions({ titles: [{ id: 'monsters-4', title: 'the Relentless' }] }),
    [['', '칭호 없음'], ['monsters-4', 'the Relentless']])
})

test('the summary says only what happened, with a singular for one', () => {
  const lines = summaryLines({ kills: 1, bosses: 0, coins: 12_500, cleared: 2 })
  assert.deepEqual(lines.map((line) => line.text), ['몬스터 1마리 처치', '코인 12 k 획득', '던전 2곳 클리어'])
})

test('a highlight is a line with its name, or its id when the content lost it', () => {
  assert.equal(highlightText({ kind: 'instance', ref: 'sunken-crypt', name: 'The Sunken Crypt', value: 2 }),
    'The Sunken Crypt 2단계 클리어')
  assert.equal(highlightText({ kind: 'boss', ref: 'skrix', name: null }), '첫 승리: skrix')
})

test('the strip\'s bars are shares of the busiest day, an empty day at zero', () => {
  const bars = stripBars([{ day: 20_000, kills: 0 }, { day: 20_001, kills: 50 }, { day: 20_002, kills: 100 }])
  assert.deepEqual(bars.map((bar) => bar.share), [0, 0.5, 1])
})

test('an achievement is celebrated in every room that plays; the back-fill once', () => {
  const game = { rooms: { [ROOM]: { joined: true }, [OTHER]: { joined: true }, 'gpu-rig:/data/quantum-pickle': { joined: false } } }
  const earned = achievementEffects([{ type: 'achievement', kind: 'earned', name: 'First Blood', title: null }], game)
  assert.deepEqual(earned.map((effect) => effect.roomId), [ROOM, OTHER])
  assert.equal(earned[0].tone, 'achievement')
  const backfill = achievementEffects([{ type: 'achievement', kind: 'backfill', count: 8 }], game)
  assert.equal(backfill.length, 1)
  assert.match(backfill[0].text, /^이미 달성한 업적 8개/)
})
