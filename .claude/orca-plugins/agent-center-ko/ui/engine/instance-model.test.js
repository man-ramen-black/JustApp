import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { bestiaryContentView } from '../../src/game/bestiary-view.mjs'
import { instancesContentView, runView, worldInstancesView } from '../../src/game/instance-view.mjs'
import { legendaryView } from '../../src/game/legendary-view.mjs'
import { legendaryIndexOf } from '../../src/game/legendary-effects.mjs'
import { emptyProject } from '../../src/game/worlds.mjs'
import {
  cooldownLines,
  enterPick,
  instanceNews,
  instanceBand,
  roadmapModel,
  runCardModel,
  tierModifier,
  worldViewOrDefault
} from './instance-model.js'

const readJson = (name) => JSON.parse(readFileSync(new URL(`../../game/${name}`, import.meta.url), 'utf8'))
const content = {
  races: readJson('races.json'),
  bosses: readJson('bosses.json'),
  legendary: readJson('legendary.json'),
  bestiary: readJson('bestiary.json'),
  instances: readJson('instances.json')
}
const ROOM = 'local:/work/rumble-banana'
const OTHER = 'local:/work/turbo-waffle'
const SKILL = { level: 12, xp: 0, banked: 0, stars: 0 }
const names = (id) => id.split('/').at(-1)

/** A world at level 12 with the Sunken Crypt cleared and one room in Emberdeep Foundry's vault. */
function game({ run = true } = {}) {
  const skills = Object.fromEntries(['forge', 'lore', 'engineering', 'arcana', 'command'].map((id) => [id, { ...SKILL }]))
  const runner = {
    ...emptyProject({ wave: 14 }),
    characters: { s1: { sessionId: 's1' } },
    ...(run ? {
      run: {
        instance: 'emberdeep-foundry', tier: 2, attempt: 0, room: 4, fight: 0, tries: 1, tryTicks: 0, waitTicks: 6, ticks: 240,
        boon: null, offered: ['second-wind', 'whetted-blades'],
        found: { materials: {}, coins: 120, legendary: [], kills: 5 },
        frozen: { wave: 14, waveKills: 0, monster: null, fightTicks: 0, fightRested: false }
      }
    } : {})
  }
  const other = { ...emptyProject({ wave: 12 }), characters: {}, instanceCooldowns: { 'sunken-crypt': 3_600_000 } }
  const world = {
    skills, materials: {}, upgrades: {}, coins: 0,
    projects: { [ROOM]: runner, [OTHER]: other },
    instances: { 'sunken-crypt': { runs: 2, clears: 1, bestTier: 1 }, 'emberdeep-foundry': { runs: 1, clears: 0, bestTier: 0 } }
  }
  const legendary = legendaryView(legendaryIndexOf(content), content.bosses, content.instances)
  return {
    instances: instancesContentView(content),
    bestiary: bestiaryContentView(content),
    legendary,
    worlds: [{ id: 'main', instances: worldInstancesView('main', world, content), roomIds: [ROOM, OTHER] }],
    rooms: {
      [ROOM]: { run: runView('main', ROOM, runner, world, content), instanceCooldowns: null },
      [OTHER]: { run: null, instanceCooldowns: { 'sunken-crypt': 3_600_000 } }
    }
  }
}
const context = (state) => ({ base: '/', roomIds: [ROOM, OTHER], roomId: OTHER, names })

test('the roadmap picks the picture for the world\'s progress and places a marker on every site', () => {
  const state = game()
  const model = roadmapModel(state, state.worlds[0], context(state))
  assert.equal(model.map.src, '/ui/instances/roadmap-1.png')
  assert.equal(model.markers.length, 6)
  const crypt = model.markers[0]
  assert.equal(crypt.state, 'cleared')
  assert.ok(Math.abs(crypt.left - (100 * 82) / 256) < 1e-9 && Math.abs(crypt.top - (100 * 94) / 144) < 1e-9)
  assert.equal(model.markers[1].state, 'inside')
  assert.ok(model.markers.slice(2).every((marker) => marker.state === 'hidden'))
  assert.equal(model.summary, '던전 6곳 중 1곳 클리어')
})

test('a hidden instance shows no name, a locked one its level, a cleared one its count', () => {
  const state = game()
  const cards = roadmapModel(state, state.worlds[0], context(state)).cards
  assert.equal(cards[2].name, '???')
  assert.equal(cards[2].relic, null)
  assert.equal(cards[2].enter, null)
  assert.match(cards[0].stateText, /클리어 ×1/)
  assert.match(cards[1].stateText, /rumble-banana 파티 탐험 중: 구역 5\/6/)
  assert.match(cards[0].racesText, /^종족: 해골/)
  assert.match(cards[0].bossText, /^보스: 오스릭, 납골당 군주\. 정예: /)
  assert.equal(cards[0].relic.name, '물결깨움 종')
  assert.match(cards[0].relic.text, /해골/)
})

test('the Enter control lists the world\'s rooms with why each cannot enter, and its tiers with their modifier', () => {
  const state = game()
  const enter = roadmapModel(state, state.worlds[0], context(state)).cards[0].enter
  assert.deepEqual(enter.rooms.map((room) => room.id), [ROOM, OTHER])
  assert.match(enter.rooms[0].reason, /이미 던전 안/)
  assert.match(enter.rooms[1].reason, /캐릭터가 없습니다/)
  assert.equal(enter.canEnter, false)
  assert.deepEqual(enter.tiers.map((tier) => tier.tier), [2, 1])
  assert.match(enter.tiers[0].text, /^2단계: /)
})

test('a tier above the first gets its instance\'s modifiers in turn', () => {
  const state = game()
  const crypt = state.instances.instances[0]
  assert.equal(tierModifier(state, crypt, 1), null)
  assert.equal(tierModifier(state, crypt, 2).id, crypt.rotation[0])
  assert.equal(tierModifier(state, crypt, 2 + crypt.rotation.length).id, crypt.rotation[0])
  assert.ok(tierModifier(state, crypt, 3).text)
})

test('a run\'s card checks the rooms behind, marks the current one and dims the ones ahead', () => {
  const state = game()
  const card = runCardModel(state, ROOM, { base: '/' })
  assert.deepEqual(card.icons.map((icon) => icon.stage), ['cleared', 'cleared', 'cleared', 'cleared', 'current', 'ahead'])
  assert.match(card.icons[4].label, /구역 5, 보물고: 주괴 창고, 파티 위치/)
  assert.equal(card.route, null, 'only the Sunken Crypt has a route picture')
  assert.equal(card.offered.length, 2)
  assert.match(card.offered[0].text, /즉시 기력 전부 회복/)
  assert.match(card.triesText, /남은 시도 2회/)
  assert.match(card.modifierText, /^단계 변수: /)
  assert.match(card.vaultWaitText, /4분/)
  assert.equal(runCardModel(game({ run: false }), ROOM, { base: '/' }), null)
})

test('a room inside an instance has a band with the instance, its room and its room-size scene', () => {
  const state = game()
  const band = instanceBand(state, ROOM, '/')
  assert.match(band.text, /불씨심연 주조소 · 구역 5\/6 · 주괴 창고/)
  assert.equal(band.scene, '/ui/instances/emberdeep-foundry-scene.png')
  assert.equal(band.fullScene, true)
  assert.equal(instanceBand(state, OTHER, '/'), null)
})

test('a room\'s cooldowns are worded with the working time left', () => {
  assert.deepEqual(cooldownLines(game(), OTHER), ['가라앉은 묘실: 파티가 회복하려면 웨이브에서 작업 시간이 1시간 더 필요합니다.'])
})

test('the World tab opens on a known view, the creatures otherwise', () => {
  assert.equal(worldViewOrDefault('bosses'), 'bosses')
  assert.equal(worldViewOrDefault('roadmap'), 'creatures', 'the Roadmap is a tab of its own')
  assert.equal(worldViewOrDefault('gallery'), 'creatures')
})

test('a run\'s news is told in its room: entering and the clear celebrated, with the relic on a first clear', () => {
  const state = game()
  const at = (event) => instanceNews({ instance: 'sunken-crypt', room: 2, roomId: ROOM, ...event }, state)
  assert.deepEqual(at({ kind: 'enter' }), { text: '가라앉은 묘실 진입!', tone: 'legendary' })
  assert.equal(at({ kind: 'room' }).text, '무너지는 납골당 클리어')
  assert.equal(at({ kind: 'check', passed: false }).text, '무너지는 납골당: 실패')
  assert.deepEqual(at({ kind: 'cleared', drops: [{ id: 'tidewake-bell', kind: 'instance-relic' }] }),
    { text: '가라앉은 묘실 클리어!', tone: 'legendary', artId: 'tidewake-bell' })
  assert.equal(at({ kind: 'retry' }), null)
})

test('a beaten instance offers its next rematch beside Enter, and shows its best one as a badge', () => {
  const state = game()
  const model = roadmapModel(state, state.worlds[0], context(state))
  const crypt = model.cards[0]
  assert.equal(crypt.rematchBadge, null, 'no badge before a rematch is cleared')
  assert.equal(crypt.rematch.next, 1)
  assert.equal(crypt.rematch.buttonText, '재대결 I')
  assert.match(crypt.rematch.nextText, /재대결 I, 3단계/)
  assert.equal(model.cards[1].rematch, null, 'no rematch before the boss is beaten')
  assert.equal(model.markers[0].badge, null)
})

test('a rematch cleared shows as a roman tier badge on the card and beside the marker', () => {
  const state = game()
  const entry = state.worlds[0].instances.list[0]
  entry.rematch = 3
  entry.nextRematch = { rematch: 4, tier: 9, opensAt: 11, entry: { [ROOM]: null, [OTHER]: 'the room has no characters' } }
  const model = roadmapModel(state, state.worlds[0], context(state))
  assert.equal(model.cards[0].rematchBadge, 'III')
  assert.equal(model.markers[0].badge, 'III')
  assert.match(model.markers[0].label, /최고 재대결 III/)
  assert.match(model.cards[0].rematch.bestText, /III \/ X/)
  assert.deepEqual(model.cards[0].rematch.rooms.map((room) => room.reason), [null, 'the room has no characters'])
  assert.equal(instanceNews({ kind: 'cleared', instance: 'sunken-crypt', room: 5, rematch: 3 }, state).text,
    '가라앉은 묘실: 재대결 III 승리!')
})

test('the roadmap switches between regions; a locked one says what opens it and shows no markers', () => {
  const state = game()
  const model = roadmapModel(state, state.worlds[0], context(state))
  assert.equal(model.regionId, 'old-road', 'the furthest open region by default')
  assert.deepEqual(model.regions.map((region) => [region.id, region.locked, region.pressed]),
    [['old-road', false, true], ['gloaming-isles', true, false]])
  assert.equal(model.regions[1].text, '황혼 군도 (잠김)')
  assert.equal(model.locked, null)
  const isles = roadmapModel(state, state.worlds[0], { ...context(state), regionId: 'gloaming-isles' })
  assert.equal(isles.title, '황혼 군도')
  assert.equal(isles.map.src, '/ui/instances/isles-map-1.png')
  assert.match(isles.locked, /옛길이 완료되면 열립니다: 그곳 6곳 중 1곳 클리어/)
  assert.deepEqual(isles.markers, [])
  assert.equal(isles.cards.length, 8)
  assert.ok(isles.cards.every((card) => card.hidden))
})

test('an unlocked second region is where the roadmap opens, with its own sites', () => {
  const state = game()
  const road = state.worlds[0].instances
  road.regions[1].unlocked = true
  const model = roadmapModel(state, state.worlds[0], context(state))
  assert.equal(model.regionId, 'gloaming-isles')
  assert.equal(model.markers.length, 8)
  assert.ok(Math.abs(model.markers[0].left - (100 * 58) / 256) < 1e-9)
})

const ENTER = {
  rooms: [{ id: 'a', reason: null }, { id: 'b', reason: 'already inside an instance' }, { id: 'c', reason: null }],
  defaultRoomId: 'a',
  tiers: [{ tier: 2 }, { tier: 1 }],
  defaultTier: 2,
  canEnter: true
}

test('the Enter control keeps the person\'s pick of room and tier while it can still enter', () => {
  assert.deepEqual(enterPick(ENTER, { roomId: 'c', tier: 1 }), { roomId: 'c', tier: 1 })
  assert.deepEqual(enterPick(ENTER, undefined), { roomId: 'a', tier: 2 })
})

test('a picked room that has gone inside another instance gives way to one that can enter', () => {
  assert.deepEqual(enterPick(ENTER, { roomId: 'b', tier: 2 }), { roomId: 'a', tier: 2 })
})

test('a pick of a room or tier no longer offered falls back to the default', () => {
  assert.deepEqual(enterPick(ENTER, { roomId: 'gone', tier: 5 }), { roomId: 'a', tier: 2 })
})

test('when no room can enter, the person\'s pick stays so its reason is shown', () => {
  const blocked = { ...ENTER, rooms: ENTER.rooms.map((room) => ({ ...room, reason: 'cooling down' })), canEnter: false }
  assert.deepEqual(enterPick(blocked, { roomId: 'c', tier: 2 }), { roomId: 'c', tier: 2 })
})

/** The test game with its run just entered: no tick worked inside, the party as given. */
function justEntered(party) {
  const state = game()
  const room = state.rooms[ROOM]
  return { ...state, rooms: { ...state.rooms, [ROOM]: { ...room, party, run: { ...room.run, workedMs: 0 } } } }
}

test('a run just entered says when its party sets off while no agent of the room works', () => {
  assert.match(runCardModel(justEntered('idle'), ROOM, { base: '/' }).startText, /이 방의 에이전트가 작업하면 파티가 출발합니다/)
  assert.match(runCardModel(justEntered('paused'), ROOM, { base: '/' }).startText, /응답을 기다리는 에이전트가 없어지면/)
  assert.equal(runCardModel(justEntered('fighting'), ROOM, { base: '/' }).startText, '')
  assert.equal(runCardModel(game(), ROOM, { base: '/' }).startText, '')
})
