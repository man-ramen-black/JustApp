import { test } from 'node:test'
import assert from 'node:assert/strict'
import { gameEffects, MAX_ROOM_LINES } from './game-effects.js'

function state() {
  return {
    rooms: [{ id: 'room', agents: [{ id: 'pane-1', name: 'Fix checkout rounding' }] }],
    game: {
      status: 'running',
      worlds: [{ id: 'main', roomIds: ['room'], upgrades: [{ id: 'campfire', level: 4 }] }],
      rooms: { room: { joined: true, chest: [{ id: 'ashwood-wand-2', name: 'Ashwood Wand', level: 3 }] } },
      characters: {
        'pane-1': { guest: false, equipment: { weapon: { name: 'Whittled Cudgel' }, outfit: null } }
      }
    }
  }
}
const none = { events: [], arrivals: [], hits: [] }

test('kills in one state are told once, with everything they paid', () => {
  const kill = (materials) => ({ type: 'kill', roomId: 'room', materials })
  const effects = gameEffects({ ...none, events: [kill({ ore: 14, bars: 5 }), kill({ ore: 2 })] }, state())
  assert.deepEqual(effects.map((effect) => [effect.target, effect.text]), [
    ['monster', '처치 ×2'],
    ['room', '+ 광석 16, 주괴 5']
  ])
})

test('a level up shows on the character, only its highest level', () => {
  const level = (value) => ({ type: 'level', roomId: 'room', agentId: 'pane-1', level: value })
  const effects = gameEffects({ ...none, events: [level(4), level(5)] }, state())
  assert.deepEqual(effects, [
    { roomId: 'room', target: 'agent', agentId: 'pane-1', text: '레벨 5!', tone: 'level' }
  ])
})

test('an arrival says who came and what it took from the chest', () => {
  const [effect] = gameEffects({ ...none, arrivals: ['pane-1'] }, state())
  assert.equal(effect.text, 'Fix checkout rounding 도착, Whittled Cudgel을 가져감')
})

test('a drop is named after the chest item it became, a retiree by its generated name', () => {
  const effects = gameEffects({ ...none, events: [
    { type: 'drop', roomId: 'room', item: 'ashwood-wand' },
    { type: 'retire', roomId: 'room', nameId: 7, level: 10 }
  ] }, state())
  assert.equal(effects[0].text, 'Ashwood Wand 발견')
  assert.match(effects[1].text, /^[가-힣]+ [가-힣]+ 레벨 10에 은퇴$/)
})

test('a group purchase shows in every room of its world', () => {
  const purchase = { type: 'purchase', kind: 'group', worldId: 'main', upgradeId: 'campfire' }
  const [effect] = gameEffects({ ...none, events: [purchase] }, state())
  assert.equal(effect.text, '화덕 레벨 4 건설')
})

test('a settlement\'s new tier and new stage play in every room of its world, the stage with its picture', () => {
  const settlement = {
    buildings: [{ id: 'hearth', tierCount: 3, current: { tier: 2, art: 'ui/settlement/building-hearth-2.png' } }],
    stages: [{ id: 'outpost', art: 'ui/settlement/stage-2-outpost.png' }]
  }
  const game = { ...state(), game: { ...state().game, worlds: [{ ...state().game.worlds[0], settlement }] } }
  const news = (extra) => ({ type: 'settlement', worldId: 'main', ...extra })
  const effects = gameEffects({ ...none, events: [
    news({ kind: 'tier', buildingId: 'hearth', building: '화덕', tier: 2, name: '조리 화덕' }),
    news({ kind: 'stage', stageId: 'outpost', name: '전초기지' }),
    news({ kind: 'tier', buildingId: 'hearth', building: '작업장', tier: 1, name: '작업장' })
  ] }, game)
  assert.deepEqual(effects.map((effect) => [effect.roomId, effect.tone, effect.text]), [
    ['room', 'settlement', '화덕이 조리 화덕으로 성장!'],
    ['room', 'stage', '정착지가 이제 전초기지가 되었습니다!'],
    ['room', 'settlement', '작업장 건설!']
  ])
  assert.equal(effects[0].settlementArt, 'ui/settlement/building-hearth-2.png')
  assert.equal(effects[1].settlementArt, 'ui/settlement/stage-2-outpost.png')
})

test('health lost between states adds no line of its own: the fight shows each blow', () => {
  assert.deepEqual(gameEffects({ ...none, hits: [{ roomId: 'room', share: 0.06 }] }, state()), [])
})

test('a busy room shows only its newest lines', () => {
  const retire = (index) => ({ type: 'retire', roomId: 'room', nameId: index, level: index })
  const events = Array.from({ length: 6 }, (_, index) => retire(index))
  const effects = gameEffects({ ...none, events }, state())
  assert.equal(effects.length, MAX_ROOM_LINES)
  assert.match(effects.at(-1).text, /레벨 5에 은퇴$/)
})

test('events of a room that is not on screen are left out', () => {
  const kill = { type: 'kill', roomId: 'elsewhere', materials: {} }
  assert.deepEqual(gameEffects({ ...none, events: [kill] }, state()), [])
})

test('a drop and an upgrade use the names and the level the worker gives them', () => {
  const state = {
    rooms: [{ id: 'room', agents: [] }],
    game: { rooms: { room: { joined: true, chest: [] } }, worlds: [], characters: {} }
  }
  const events = [
    { id: 1, type: 'drop', roomId: 'room', item: 'ashwood-wand', name: 'Ashwood Wand', tier: 2 },
    { id: 2, type: 'purchase', kind: 'weapon', roomId: 'room', projectId: 'room', itemId: 'rod',
      name: 'Spark Rod', level: 4 }
  ]
  const texts = gameEffects({ events, arrivals: [], hits: [] }, state).map((effect) => effect.text)
  assert.ok(texts.includes('Ashwood Wand 발견'))
  assert.ok(texts.includes('Spark Rod 강화: Lv 4'))
})

test('a legendary drop is celebrated in gold with its picture', () => {
  const event = { type: 'legendary', roomId: 'room', item: 'rimeheart', name: 'Rimeheart', kind: 'boss-relic' }
  const [effect] = gameEffects({ ...none, events: [event] }, state())
  assert.deepEqual(effect, { roomId: 'room', target: 'room', text: '전설! Rimeheart', tone: 'legendary', artId: 'rimeheart' })
})

test('a bestiary discovery, level, title, hunter rank and boss hunter level are celebrated over the room', () => {
  const events = [
    { type: 'bestiary', roomId: 'room', kind: 'race', creatureId: 'orc', discovered: true, name: '오크' },
    { type: 'bestiary', roomId: 'room', kind: 'race', creatureId: 'orc', level: 2, name: '오크' },
    { type: 'bestiary', roomId: 'room', kind: 'race', creatureId: 'orc', level: 27, name: '오크', title: 'Orc-bane', prestige: 2 },
    { type: 'bestiary', roomId: 'room', kind: 'rank', level: 4 },
    { type: 'bestiary', roomId: 'room', kind: 'hunter', level: 1 }
  ]
  const effects = gameEffects({ ...none, events }, state())
  assert.deepEqual(effects.map((effect) => [effect.text, effect.tone]), [
    ['오크: Orc-bane II!', 'bestiary'],
    ['사냥꾼 4등급!', 'bestiary'],
    ['보스 사냥꾼 레벨 1!', 'bestiary']
  ])
})

test('the newest bestiary lines win when there are more than a room shows at once', () => {
  const events = [
    { type: 'bestiary', roomId: 'room', kind: 'race', creatureId: 'orc', discovered: true, name: '오크' },
    { type: 'bestiary', roomId: 'room', kind: 'race', creatureId: 'orc', level: 2, name: '오크' }
  ]
  assert.deepEqual(gameEffects({ ...none, events }, state()).map((effect) => effect.text),
    ['도감에 새로 등록: 오크', '오크: 레벨 2!'])
})

test('a city that rose a rank is celebrated in every room of its world, with its new banner', () => {
  const event = { type: 'city', worldId: 'main', cityId: 'goldmill', rank: 3, name: '황금방앗간', title: '도시',
    banner: 'ui/cities/goldmill-3.png' }
  const effects = gameEffects({ ...none, events: [event] }, state())
  assert.deepEqual(effects.map((effect) => [effect.roomId, effect.tone, effect.text, effect.settlementArt]),
    [['room', 'stage', '황금방앗간 등급 III · 도시 달성!', 'ui/cities/goldmill-3.png']])
  assert.deepEqual(gameEffects({ ...none, events: [{ ...event, worldId: 'elsewhere' }] }, state()), [])
})
