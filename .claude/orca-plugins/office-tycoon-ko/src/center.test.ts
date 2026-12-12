// Agent Center 상태를 오피스 스냅숏에 붙이는 규칙 테스트
import { createServer, type IncomingMessage, type ServerResponse } from 'node:http'
import type { AddressInfo } from 'node:net'
import { assert, test } from 'orca/testing'
import { attachGame, centerReader, getCenterState, keepCenter, monsterArt, CENTER_PORTS, CENTER_REST_MS } from './center'
import type { OfficeSnapshot } from './protocol'

test('손으로 만든 몬스터는 sprite 모양과 색 그대로', () => {
  assert.deepEqual(monsterArt({ sprite: { body: 'tall', accent: '#123456' } }), { shape: 'tall', color: '#123456' })
})

test('생성형 종족은 rig로 모양을 고르고 피부색을 씀', () => {
  const look = (rig: string) => ({ look: { rig, colours: { skin: '#a0c030' } } })
  assert.deepEqual(monsterArt(look('slime')), { shape: 'blob', color: '#a0c030' })
  assert.equal(monsterArt(look('humanoid-large')).shape, 'wide')
  assert.equal(monsterArt(look('golem')).shape, 'wide')
  assert.equal(monsterArt(look('dragon')).shape, 'wide')
  assert.equal(monsterArt(look('treant')).shape, 'wide')
  assert.equal(monsterArt(look('humanoid-small')).shape, 'tall')
  assert.equal(monsterArt(look('humanoid')).shape, 'tall')
  assert.equal(monsterArt(look('ghost')).shape, 'floating')
  assert.equal(monsterArt(look('elemental')).shape, 'floating')
  assert.equal(monsterArt(look('spider')).shape, 'swarm')
  assert.equal(monsterArt(look('insect')).shape, 'swarm')
  assert.equal(monsterArt(look('unknown-rig')).shape, 'blob')
})

test('모르는 모양과 색은 blob과 기본 색', () => {
  assert.deepEqual(monsterArt({ sprite: { body: 'nope', accent: 'red' } }), { shape: 'blob', color: '#c0504a' })
  assert.deepEqual(monsterArt({}), { shape: 'blob', color: '#c0504a' })
})

test('색은 3, 4, 6, 8자리 16진수만, 5자리 같은 잘못된 길이는 기본 색', () => {
  const colorOf = (accent: string) => monsterArt({ sprite: { body: 'blob', accent } }).color
  assert.equal(colorOf('#abc'), '#abc')
  assert.equal(colorOf('#abcd'), '#abcd')
  assert.equal(colorOf('#aabbcc'), '#aabbcc')
  assert.equal(colorOf('#aabbccdd'), '#aabbccdd')
  assert.equal(colorOf('#abcde'), '#c0504a')
  assert.equal(colorOf('#aabbccd'), '#c0504a')
})

const staff = (id: string) => ({ id, agent: 'claude', name: null, task: null, tool: null, said: null, state: 'working' as const, line: '', label: id, since: 0, specialists: [] })
const deskOf = (id: string, repo: string, staffIds: string[]) => ({
  id, name: id, repo, branch: null, parentId: null, environment: null, host: null, label: id,
  staff: staffIds.map(staff), bot: null, org: null, automation: null
})
const snapshot = (): OfficeSnapshot => ({
  at: 1,
  error: null,
  bots: [],
  floors: [
    { repo: 'JustApp', desks: [deskOf('w1', 'JustApp', ['a1', 'a2']), deskOf('w2', 'JustApp', ['a3'])] },
    { repo: 'home-agent', desks: [deskOf('w3', 'home-agent', ['b1'])] }
  ]
})
const fightingRoom = {
  worldId: 'main', joined: true, wave: 5, waveKills: 1, killsToPass: 4, kills: 7, party: 'fighting', pausedBy: null, stamina: 0.57,
  monster: { name: '산성 점액', kind: 'common', rank: 'veteran', level: 5, hp: 924, maxHp: 1230, look: { rig: 'slime', parts: {}, colours: { skin: '#a0c030' }, extra: 1 } }
}
const center = () => ({
  rooms: [
    { id: 'local:C:/JustApp', agents: [{ id: 'a1' }, { id: 'a2' }, { id: 'a3' }] },
    { id: 'local:C:/other', agents: [{ id: 'a3' }] },
    { id: 'local:C:/home-agent', agents: [{ id: 'b1' }] }
  ],
  game: {
    status: 'running',
    worlds: [{ id: 'main', attackSpeed: 1.3 }],
    rooms: { 'local:C:/JustApp': fightingRoom, 'local:C:/other': fightingRoom, 'local:C:/home-agent': { worldId: 'main', joined: false } },
    characters: { a1: { class: 'magical', level: 7 }, a2: { class: 'support', level: 1 }, b1: { class: 'defense', level: 2 }, a3: { guest: true, level: 1 } }
  }
})

test('직원이 가장 많이 겹치는 방의 전투를 팀에 붙임', () => {
  const out = attachGame(snapshot(), center())
  const game = out.floors[0].game!
  assert.equal(game.wave, 5)
  assert.equal(game.kills, 7)
  assert.equal(game.party, 'fighting')
  assert.equal(game.attackSpeed, 1.3)
  assert.equal(game.roomId, 'local:C:/JustApp')
  assert.deepEqual(game.monster, {
    name: '산성 점액', kind: 'common', rank: 'veteran', level: 5, hp: 924, maxHp: 1230, boss: false, shape: 'blob', color: '#a0c030',
    look: { rig: 'slime', parts: {}, colours: { skin: '#a0c030' } }, affix: null, race: null, raceName: null
  })
})

test('참여하지 않은 방과 짝지어진 팀은 게임 정보 없음', () => {
  assert.equal(attachGame(snapshot(), center()).floors[1].game, null)
})

test('직원마다 직업과 레벨, 손님과 모르는 직원은 없음', () => {
  const desks = attachGame(snapshot(), center()).floors[0].desks
  assert.equal(desks[0].staff[0].game!.class, 'magical')
  assert.equal(desks[0].staff[0].game!.level, 7)
  assert.equal(desks[0].staff[1].game!.class, 'support')
  assert.equal(desks[0].staff[1].game!.level, 1)
  assert.equal(desks[1].staff[0].game ?? null, null)
})

test('게임이 꺼져 있거나 상태가 없으면 스냅숏 그대로', () => {
  const before = snapshot()
  assert.deepEqual(attachGame(before, null), before)
  const off = { rooms: [], game: { status: 'off' } }
  assert.deepEqual(attachGame(before, off), before)
})

test('보스 판정: kind boss 또는 rank boss·legendary', () => {
  const withMonster = (kind: string, rank: string) => {
    const state = center()
    state.game.rooms['local:C:/JustApp'] = { ...fightingRoom, monster: { ...fightingRoom.monster, kind, rank } }
    return attachGame(snapshot(), state).floors[0].game!.monster!.boss
  }
  assert.equal(withMonster('boss', 'boss'), true)
  assert.equal(withMonster('common', 'legendary'), true)
  assert.equal(withMonster('armored', 'elite'), false)
})

test('상태 읽기: 처음에는 모든 포트를 한꺼번에 묻고, 찾은 뒤에는 그 포트만 물음', async () => {
  const asked: number[] = []
  const alive = 47603
  const get = async (port: number) => {
    asked.push(port)
    if (port !== alive) {
      throw new Error('refused')
    }
    return { rooms: [], game: { status: 'running' } }
  }
  const read = centerReader(get, () => 0)
  assert.ok(await read())
  assert.deepEqual([...asked].sort(), [...CENTER_PORTS].sort())
  asked.length = 0
  assert.ok(await read())
  assert.deepEqual(asked, [47603])
})

test('상태 읽기: Agent Center가 아닌 응답은 거름, 전부 실패하면 30초 쉼', async () => {
  let now = 0
  let calls = 0
  const read = centerReader(async () => {
    calls++
    return { hello: 'world' }
  }, () => now)
  assert.equal(await read(), null)
  const first = calls
  now = CENTER_REST_MS - 1
  assert.equal(await read(), null)
  assert.equal(calls, first)
  now = CENTER_REST_MS
  await read()
  assert.ok(calls > first)
})

test('알던 포트가 한 번 실패해도 쉬지 않고, 다음에 살아나면 바로 읽음', async () => {
  let now = 0
  let up = true
  const asked: number[] = []
  const read = centerReader(async (port) => {
    asked.push(port)
    if (!up || port !== 47609) {
      throw new Error('refused')
    }
    return { rooms: [], game: { status: 'running' } }
  }, () => now)
  assert.ok(await read())
  up = false
  assert.equal(await read(), null)
  up = true
  asked.length = 0
  assert.ok(await read())
  assert.deepEqual(asked, [47609])
})

test('알던 포트가 있어도 연속 두 번 찾기가 실패하면 30초 쉼, 처음부터 못 찾으면 바로 쉼', async () => {
  let now = 0
  let up = true
  let calls = 0
  const read = centerReader(async (port) => {
    calls++
    if (!up || port !== 47600) {
      throw new Error('refused')
    }
    return { rooms: [], game: { status: 'running' } }
  }, () => now)
  assert.ok(await read())
  up = false
  assert.equal(await read(), null)
  assert.equal(await read(), null)
  const resting = calls
  assert.equal(await read(), null)
  assert.equal(calls, resting)
  now = CENTER_REST_MS
  await read()
  assert.ok(calls > resting)
})

test('알던 포트가 실패하면 같은 호출의 다시 찾기에서는 그 포트를 빼고, 다음 호출에서는 다시 물음', async () => {
  let alive = 47605
  const asked: number[] = []
  const read = centerReader(async (port) => {
    asked.push(port)
    if (port !== alive) {
      throw new Error('refused')
    }
    return { rooms: [], game: { status: 'running', marker: port } }
  }, () => 0)
  assert.ok(await read())
  // 알던 포트가 죽고 더 높은 포트와 낮은 포트가 함께 살아난 경우에도 낮은 번호부터 확정
  alive = 47602
  asked.length = 0
  const moved = (await read()) as any
  assert.equal(moved.game.marker, 47602)
  assert.equal(asked.filter((port) => port === 47605).length, 1, '실패한 포트를 같은 호출에서 다시 물음')
  assert.deepEqual([...asked].sort(), [...CENTER_PORTS].sort())
  // 모든 포트가 죽은 호출 다음에도 알던 포트는 다음 호출에서 다시 물음
  alive = 0
  asked.length = 0
  assert.equal(await read(), null)
  assert.deepEqual([...asked].sort(), [...CENTER_PORTS].sort())
  alive = 47602
  asked.length = 0
  assert.ok(await read())
  assert.deepEqual(asked, [47602])
})

test('겹친 호출은 진행 중인 읽기 하나를 함께 기다리고 실패도 한 번으로 셈', async () => {
  let up = true
  let calls = 0
  const read = centerReader(async (port) => {
    calls++
    if (!up || port !== 47600) {
      throw new Error('refused')
    }
    return { rooms: [], game: { status: 'running' } }
  }, () => 0)
  assert.ok(await read())
  calls = 0
  const [first, second] = await Promise.all([read(), read()])
  assert.equal(first, second)
  assert.equal(calls, 1, '겹친 호출이 포트를 따로 물음')
  up = false
  assert.deepEqual(await Promise.all([read(), read()]), [null, null])
  // 겹친 두 호출이 실패 두 번으로 세어지면 여기서 30초 쉼에 들어가 아무것도 묻지 않음
  calls = 0
  up = true
  assert.ok(await read(), '겹친 실패가 두 번으로 세어져 쉼에 들어감')
  assert.ok(calls > 0)
})

/** 127.0.0.1의 임의 포트에 테스트 서버를 띄우고 body 실행 뒤 닫기 */
async function withServer(handler: (request: IncomingMessage, response: ServerResponse) => void, body: (port: number) => Promise<void>) {
  const server = createServer(handler)
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve))
  try {
    await body((server.address() as AddressInfo).port)
  } finally {
    server.closeAllConnections()
    await new Promise((resolve) => server.close(resolve))
  }
}

test('Agent Center 요청: 조금씩 계속 오는 응답도 요청 전체 1.5초에서 끊음', async () => {
  const timers: NodeJS.Timeout[] = []
  await withServer(
    (request, response) => {
      response.on('error', () => {})
      response.writeHead(200, { 'content-type': 'application/json' })
      response.write('{"rooms":[')
      // 소켓 유휴 시간 제한이라면 끊기지 않도록 0.2초마다 조금씩 보냄
      timers.push(setInterval(() => response.write(' '), 200))
    },
    async (port) => {
      const started = Date.now()
      await assert.rejects(getCenterState(port), /timeout/)
      const elapsed = Date.now() - started
      assert.ok(elapsed >= 1400 && elapsed < 1900, `${elapsed}ms 만에 끝남`)
    }
  )
  timers.forEach(clearInterval)
})

test('Agent Center 요청: 4MB를 넘는 응답은 중단', async () => {
  await withServer(
    (request, response) => {
      response.on('error', () => {})
      response.writeHead(200, { 'content-type': 'application/json' })
      const chunk = Buffer.alloc(256 * 1024, 0x20)
      let sent = 0
      const pump = () => {
        while (sent < 5 * 1024 * 1024 && !response.destroyed) {
          sent += chunk.length
          if (!response.write(chunk)) {
            response.once('drain', pump)
            return
          }
        }
        response.end()
      }
      pump()
    },
    async (port) => {
      await assert.rejects(getCenterState(port), /too large/)
    }
  )
})

test('Agent Center 요청: 4MB 이하 JSON은 그대로 읽음', async () => {
  await withServer(
    (request, response) => {
      response.writeHead(200, { 'content-type': 'application/json' })
      response.end(JSON.stringify({ rooms: [], game: { status: 'running' } }))
    },
    async (port) => {
      assert.deepEqual(await getCenterState(port), { rooms: [], game: { status: 'running' } })
    }
  )
})

test('상태 읽기: 모든 포트를 동시에 묻고 응답 없는 높은 포트를 기다리지 않음', async () => {
  const asked: number[] = []
  const read = centerReader((port) => {
    asked.push(port)
    if (port === 47602) {
      return Promise.resolve({ rooms: [], game: { status: 'running', marker: 'low' } })
    }
    if (port === 47601 || port === 47600) {
      return Promise.reject(new Error('refused'))
    }
    return new Promise<unknown>(() => {})
  }, () => 0)
  const state = (await read()) as any
  assert.equal(state.game.marker, 'low')
  assert.deepEqual([...asked].sort(), [...CENTER_PORTS].sort())
})

test('상태 읽기: 여러 포트가 성공하면 가장 낮은 포트를 씀', async () => {
  const read = centerReader(async (port) => ({ rooms: [], game: { status: 'running', marker: port } }), () => 0)
  const state = (await read()) as any
  assert.equal(state.game.marker, 47600)
})

test('연속 실패 한 번은 직전 상태 유지, 두 번이면 뺌', async () => {
  const state = { rooms: [], game: { status: 'running' } }
  const results: (typeof state | null)[] = [state, null, null]
  const read = keepCenter(async () => results.shift() ?? null)
  assert.equal(await read(), state)
  assert.equal(await read(), state)
  assert.equal(await read(), null)
})

test('겹친 두 호출이 같은 읽기 하나의 실패를 받아도 실패는 한 번만 셈', async () => {
  const state = { rooms: [], game: { status: 'running' } }
  const reads: Promise<typeof state | null>[] = []
  const read = keepCenter(() => reads[reads.length - 1])
  reads.push(Promise.resolve(state))
  assert.equal(await read(), state)
  const failing = Promise.resolve(null)
  reads.push(failing)
  // 같은 읽기(같은 Promise)를 겹쳐 받는 두 패널
  const [first, second] = await Promise.all([read(), read()])
  assert.equal(first, state)
  assert.equal(second, state)
})

const growthCenter = () => {
  const state = center() as any
  state.game.bestiary = { races: [{ id: 'dragon', name: '용' }] }
  state.game.traits = { entries: [{ id: 'tinkerer', name: '땜장이' }] }
  state.game.rooms['local:C:/JustApp'] = {
    ...fightingRoom,
    monster: { ...fightingRoom.monster, race: 'dragon', affix: 'frenzied', kind: 'armored' }
  }
  state.game.recent = [
    { id: 1, type: 'kill', roomId: 'local:C:/JustApp', materials: { pages: 11 }, rank: 'veteran', wave: 8 },
    { id: 2, type: 'kill', roomId: 'local:C:/other', materials: { pages: 1 }, rank: 'normal' },
    { id: 3, type: 'drop', roomId: 'local:C:/JustApp', name: '곤봉', tier: 'common', item: 'x' },
    { id: 4, type: 'legendary', roomId: 'local:C:/JustApp', name: '성검' },
    { id: 5, type: 'bestiary', roomId: 'local:C:/JustApp', kind: 'race', name: '트롤', title: '트롤 천적', level: 2, creatureId: 'troll' },
    { id: 8, type: 'bestiary', roomId: 'local:C:/JustApp', kind: 'race', name: '트롤', title: '트롤 천적', level: 22, prestige: 2, creatureId: 'troll' },
    { id: 9, type: 'bestiary', roomId: 'local:C:/JustApp', kind: 'boss', creatureId: 'frost-giant', discovered: true },
    { id: 6, type: 'level', roomId: 'local:C:/JustApp', agentId: 'a1', level: 3 },
    { id: 7, type: 'purchase', roomId: 'local:C:/JustApp' }
  ]
  state.game.characters.a1 = {
    class: 'magical', level: 7, levelProgress: 0.4,
    attributes: { strength: 1, arcane: 9, agility: Number.NaN, luck: 'x' },
    equipment: { weapon: { name: '곤봉', tier: 2, level: 3, legendary: true }, outfit: null, tool: { name: '칼' } },
    trade: 'woodcutting', traits: { carried: ['tinkerer', 'mystery'] }
  }
  return state
}

test('몬스터에 외형 일부, 종족 이름, 접두사가 붙고 모르는 외형은 null', () => {
  const monster = attachGame(snapshot(), growthCenter()).floors[0].game!.monster!
  assert.deepEqual(monster.look, { rig: 'slime', parts: {}, colours: { skin: '#a0c030' } })
  assert.equal(monster.race, 'dragon')
  assert.equal(monster.raceName, '용')
  assert.equal(monster.affix, 'frenzied')
  assert.equal(monster.kind, 'armored')
  const state = growthCenter()
  state.game.rooms['local:C:/JustApp'].monster.look = { rig: 5 }
  assert.equal(attachGame(snapshot(), state).floors[0].game!.monster!.look, null)
})

test('팀 사건은 짝지어진 방의 kill, drop, legendary, bestiary, level만 필요한 필드로', () => {
  const events = attachGame(snapshot(), growthCenter()).floors[0].game!.events
  assert.deepEqual(events, [
    { id: 1, type: 'kill', materials: { pages: 11 }, rank: 'veteran' },
    { id: 3, type: 'drop', name: '곤봉' },
    { id: 4, type: 'legendary', name: '성검' },
    { id: 5, type: 'bestiary', kind: 'race', name: '트롤', title: '트롤 천적', level: 2, prestige: null, creatureId: 'troll', discovered: false },
    { id: 8, type: 'bestiary', kind: 'race', name: '트롤', title: '트롤 천적', level: 22, prestige: 2, creatureId: 'troll', discovered: false },
    { id: 9, type: 'bestiary', kind: 'boss', name: null, title: null, level: null, prestige: null, creatureId: 'frost-giant', discovered: true },
    { id: 6, type: 'level', agentId: 'a1', level: 3 }
  ])
  assert.deepEqual(attachGame(snapshot(), center()).floors[0].game!.events, [])
})

test('직원 성장 정보: 진행도, 능력치, 장비, 직업 활동, 특성 이름, 이상 값은 그 필드만 뺌', () => {
  const game = attachGame(snapshot(), growthCenter()).floors[0].desks[0].staff[0].game!
  assert.equal(game.levelProgress, 0.4)
  assert.deepEqual(game.attributes, { strength: 1, arcane: 9 })
  assert.deepEqual(game.equipment, {
    weapon: { name: '곤봉', tier: 2, level: 3, legendary: true },
    outfit: null,
    tool: { name: '칼', tier: 1, level: 0, legendary: false }
  })
  assert.equal(game.trade, 'woodcutting')
  assert.deepEqual(game.traits, ['땜장이', 'mystery'])
  const bare = attachGame(snapshot(), center()).floors[0].desks[0].staff[0].game!
  assert.equal(bare.levelProgress, 0)
  assert.deepEqual(bare.attributes, {})
  assert.deepEqual(bare.equipment, { weapon: null, outfit: null, tool: null })
  assert.equal(bare.trade, null)
  assert.deepEqual(bare.traits, [])
})

test('도감 종족, 특성 목록, 월드 목록이 배열이 아니거나 항목이 이상해도 스냅숏 전체가 오류 나지 않고 그 이름만 없음', () => {
  const state = growthCenter()
  state.game.bestiary = { races: { dragon: '용' } }
  state.game.traits = { entries: 'tinkerer' }
  state.game.worlds = { main: { attackSpeed: 2 } }
  const out = attachGame(snapshot(), state)
  assert.equal(out.floors[0].game!.monster!.raceName, null)
  assert.equal(out.floors[0].game!.attackSpeed, 1)
  assert.deepEqual(out.floors[0].desks[0].staff[0].game!.traits, ['tinkerer', 'mystery'])
  const nulls = growthCenter()
  nulls.game.bestiary = { races: [null, { id: 'dragon', name: '용' }] }
  nulls.game.traits = { entries: [5, { id: 'tinkerer', name: '땜장이' }] }
  nulls.game.worlds = [null, { id: 'main', attackSpeed: 1.3 }]
  const kept = attachGame(snapshot(), nulls)
  assert.equal(kept.floors[0].game!.monster!.raceName, '용')
  assert.equal(kept.floors[0].game!.attackSpeed, 1.3)
  assert.deepEqual(kept.floors[0].desks[0].staff[0].game!.traits, ['땜장이', 'mystery'])
})
