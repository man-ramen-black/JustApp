import { test } from 'node:test'
import assert from 'node:assert/strict'
import { SEND, nameList } from './send-labels.js'
import {
  chosenItems,
  holdersOf,
  itemSending,
  relicSending,
  repickedNames,
  sendTargets,
  sendableRelics
} from './send-model.js'

const STOREFRONT = 'local:/work/storefront'
const SEARCH = 'local:/work/search'
const LEDGER = 'build-box:/srv/ledger'
const OTHER_WORLD = 'local:/work/archive'
const WAITING = 'local:/work/waiting'

const state = {
  rooms: [
    { id: STOREFRONT, name: 'storefront', host: 'local' },
    { id: LEDGER, name: 'ledger', host: 'build-box' },
    { id: OTHER_WORLD, name: 'archive', host: 'local' },
    { id: WAITING, name: 'waiting', host: 'local' },
    { id: SEARCH, name: 'search', host: 'local' }
  ],
  game: {
    rooms: {
      [STOREFRONT]: { joined: true, worldId: 'main', relics: { owned: ['rimeheart', 'tidecall-conch'], active: 'rimeheart' } },
      [LEDGER]: { joined: true, worldId: 'main' },
      [OTHER_WORLD]: { joined: true, worldId: 'side' },
      [WAITING]: { joined: false, worldId: 'main' },
      [SEARCH]: { joined: true, worldId: 'main' }
    }
  }
}

test('an item can go to every other room that plays in the same world, in the order listed', () => {
  assert.deepEqual(sendTargets(state, STOREFRONT), [
    { id: LEDGER, name: 'ledger · build-box' },
    { id: SEARCH, name: 'search' }
  ])
})

test('a room alone in its world, or out of the game, has nowhere to send', () => {
  assert.deepEqual(sendTargets(state, OTHER_WORLD), [])
  assert.deepEqual(sendTargets(state, 'local:/work/unknown'), [])
})


test('every relic the room owns can be sent, the active one included', () => {
  assert.deepEqual(sendableRelics(state.game, STOREFRONT), ['rimeheart', 'tidecall-conch'])
  assert.deepEqual(sendableRelics(state.game, LEDGER), [])
})

test('the message after sending the active relic says the room has none active now', () => {
  assert.equal(SEND.relicSent('Rimeheart', 'search'), 'Rimeheart를 search에 보냈습니다.')
  assert.match(SEND.relicSent('Rimeheart', 'search', true), /^Rimeheart를 search에 보냈습니다\. 이 방의 활성 유물이었으므로/)
  assert.match(SEND.activeRelicQuestion('Rimeheart', 'search'), /활성 유물이라, 새로 고르기 전까지 이 방에는 활성 유물이 없게 됩니다/)
})

test('the message says where the item went and when a copy was salvaged, the sent one included', () => {
  assert.equal(SEND.itemSent('Brass Multitool', 'search'), 'Brass Multitool을 search에 보냈습니다.')
  assert.match(SEND.itemSent('Brass Multitool', 'search', { salvaged: 1, sentSalvaged: 0 }), /가장 낮은 사본을 세계의 재료로 분해했습니다/)
  assert.match(SEND.itemSent('Brass Multitool', 'search', { salvaged: 1, sentSalvaged: 1 }), /더 좋은 사본이 이미 보관 한도만큼 있어 세계의 재료로 분해했습니다/)
})

/** The same rooms, with characters, a legendary item in the ledger's chest and the agents named. */
function withPeople() {
  return {
    ...state,
    rooms: state.rooms.map((room) => (room.id === STOREFRONT
      ? { ...room, agents: [{ id: 'pane-1', name: 'Search filters' }, { id: 'pane-2', name: 'Cart drawer' }] }
      : { ...room, agents: [] })),
    game: {
      ...state.game,
      rooms: {
        ...state.game.rooms,
        [LEDGER]: { ...state.game.rooms[LEDGER], chest: [{ id: 'labyrinth-cleaver', legendary: true, entryId: 'labyrinth-cleaver' }] }
      },
      characters: { 'pane-1': { sessionId: 's1' }, 'pane-2': { sessionId: 's2' } }
    }
  }
}

test('the send control of an item lists the rooms it can go to and who holds it', () => {
  const sending = itemSending(withPeople(), STOREFRONT, { id: 'whittled-cudgel', heldBy: 's1' }, { canSend: true, words: SEND })
  assert.equal(sending.reason, null)
  assert.deepEqual(sending.targets.map((room) => room.id), [LEDGER, SEARCH])
  assert.deepEqual([sending.isHeld, sending.holder], [true, 'Search filters'])
})

test('the send control is there but says why on a page that only watches', () => {
  const sending = itemSending(withPeople(), STOREFRONT, { id: 'whittled-cudgel' }, { canSend: false, words: SEND })
  assert.equal(sending.reason, SEND.viewOnly)
})

test('a room alone in its world says no other room plays yet', () => {
  const sending = itemSending(withPeople(), OTHER_WORLD, { id: 'whittled-cudgel' }, { canSend: true, words: SEND })
  assert.equal(sending.reason, SEND.noRoom)
})

test('a room that owns a legendary item already is offered but cannot be picked', () => {
  const cleaver = { id: 'labyrinth-cleaver', legendary: true, entryId: 'labyrinth-cleaver' }
  const sending = itemSending(withPeople(), STOREFRONT, cleaver, { canSend: true, words: SEND })
  assert.deepEqual(sending.targets.map((room) => [room.id, room.owns]), [[LEDGER, true], [SEARCH, false]])
  assert.equal(sending.reason, null)
})

test('when every other room owns the legendary item, the control says so', () => {
  const cleaver = { id: 'labyrinth-cleaver', legendary: true, entryId: 'labyrinth-cleaver' }
  const only = { ...withPeople(), rooms: withPeople().rooms.filter((room) => room.id !== SEARCH) }
  assert.equal(itemSending(only, STOREFRONT, cleaver, { canSend: true, words: SEND }).reason, SEND.legendaryEverywhere)
})

test('the relic row says why it cannot be used: no relic, no other room', () => {
  const words = SEND
  assert.equal(relicSending(withPeople(), STOREFRONT, { canSend: true, words }).reason, null)
  assert.equal(relicSending(withPeople(), LEDGER, { canSend: true, words }).reason, SEND.noRelics)
  const alone = { ...state, game: { ...state.game, rooms: { ...state.game.rooms, [OTHER_WORLD]: { joined: true, worldId: 'side', relics: { owned: ['a', 'b'], active: 'a' } } } } }
  assert.equal(relicSending(alone, OTHER_WORLD, { canSend: true, words }).reason, SEND.noRoom)
  assert.equal(relicSending(withPeople(), STOREFRONT, { canSend: false, words }).reason, SEND.viewOnly)
})

test('a room whose only relic is active can send it, and the row says which one is active', () => {
  const onlyActive = { ...state, game: { ...state.game, rooms: { ...state.game.rooms, [STOREFRONT]: { ...state.game.rooms[STOREFRONT], relics: { owned: ['rimeheart'], active: 'rimeheart' } } } } }
  const sending = relicSending(onlyActive, STOREFRONT, { canSend: true, words: SEND })
  assert.equal(sending.reason, null)
  assert.deepEqual(sending.relicIds, ['rimeheart'])
  assert.equal(sending.activeId, 'rimeheart')
})

test('the holders of chosen items are named once each, in chest order', () => {
  const items = [{ heldBy: 's2' }, { heldBy: null }, { heldBy: 's1' }, { heldBy: 's2' }]
  assert.deepEqual(holdersOf(withPeople(), items), ['Cart drawer', 'Search filters'])
  assert.equal(SEND.moveQuestion(3, 'search', ['Cart drawer', 'Search filters']),
    '아이템 3개를 search에 보낼까요? Cart drawer와 Search filters는 잃은 자리에 다음으로 좋은 것을 장착합니다.')
})

test('what a holder took instead is said by its agent\'s name', () => {
  const said = repickedNames(withPeople(), [{ sessionId: 's1', slot: 'weapon', itemName: 'Whittled Cudgel' }, { sessionId: 'gone', slot: 'tool', itemName: null }])
  assert.deepEqual(said, [{ name: 'Search filters', slot: 'weapon', itemName: 'Whittled Cudgel' }])
  assert.equal(SEND.repicked('Search filters', 'Whittled Cudgel'), 'Search filters가 이제 Whittled Cudgel을 장착합니다.')
  assert.equal(SEND.repicked('Search filters', null, 'outfit'), 'Search filters는 이제 복장이 없습니다.')
})

test('a held item asks before it goes, naming its holder and what it will take', () => {
  assert.equal(SEND.heldQuestion('Oathbreaker', 'cosmic-llama', 'Search filters', 'weapon'),
    'Oathbreaker를 cosmic-llama에 보낼까요? Search filters는 다음으로 좋은 무기를 장착합니다.')
})

test('the chosen items are the ones still in the chest, in its order', () => {
  const chest = [{ id: 'a' }, { id: 'b' }, { id: 'c' }]
  assert.deepEqual(chosenItems(chest, new Set(['c', 'gone', 'a'])).map((item) => item.id), ['a', 'c'])
  assert.equal(nameList(['고블린', '오크', '트롤']), '고블린, 오크와 트롤')
})

test('the salvage question names a sent item the target would salvage, and the materials', () => {
  const question = SEND.salvageQuestion('turbo-waffle', [{ name: 'Whittled Cudgel', level: 0, isSent: true }], 12)
  assert.equal(question, 'turbo-waffle에는 Whittled Cudgel +0의 더 좋은 사본이 이미 보관 한도만큼 있어 ' +
    '도착하자마자 분해됩니다. 얻는 재료는 모두 12개입니다. 그래도 보낼까요?')
})

test('the salvage question names the lower copies the target keeps that would make room', () => {
  const question = SEND.salvageQuestion('turbo-waffle', [{ name: 'Whittled Cudgel', level: 1, isSent: false }], 1)
  assert.match(question, /^자리를 만들기 위해 turbo-waffle에 보관된 낮은 사본 1개\(Whittled Cudgel \+1\)를 분해합니다\. 얻는 재료는 모두 1개입니다/)
})

test('after a sending, the notice names what was salvaged and a refusal is said with its reason', () => {
  assert.equal(SEND.salvagedAfter([]), '')
  assert.equal(SEND.salvagedAfter([{ name: 'Whittled Cudgel', level: 0, isSent: true }, { name: 'Ashwood Wand', level: 2, isSent: false }]),
    '세계의 재료로 분해함: Whittled Cudgel +0과 Ashwood Wand +2 (보관하던 사본).')
  assert.equal(SEND.refused('that room already owns this legendary item'),
    '보낼 수 없습니다: that room already owns this legendary item.')
})
