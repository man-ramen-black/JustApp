// 게임 소식 말풍선 테스트: 새 소식 고르기, 문구, 보이는 시간, 자리와 겹침
import { assert, test } from 'orca/testing'
import { CLASS_ICONS } from './battle-art.js'
import { battleLayer, battleTracker, newsAnchor } from './battle.js'
import { LEGENDARY_NEWS_MS, MAX_NEWS_LINES, NEWS_FADE_MS, NEWS_MS, NEWS_RISE, NEWS_SIZE, newsBoard, newsLines, newsStacks, newsTracker, placeNews } from './game-news.js'
import { drawLoft, layoutLoft, loftGeometry } from './loft.js'

const kill = (id: number, materials: object = {}) => ({ id, type: 'kill', materials, rank: 'normal' })

// ---- 새 소식 고르기 ------------------------------------------------------------------------------

test('처음 받은 상태는 기억만 하고 그다음부터 더 큰 id만 새 소식', () => {
  const tracker = newsTracker()
  assert.deepEqual(tracker.take('team', [kill(4), kill(5)]), [])
  assert.deepEqual(tracker.take('team', [kill(4), kill(5)]), [])
  assert.deepEqual(tracker.take('team', [kill(5), kill(6), kill(7)]).map((event: any) => event.id), [6, 7])
  assert.deepEqual(tracker.take('team', [kill(6), kill(7)]), [])
})

test('최댓값 id가 줄면 Agent Center 재시작으로 보고 기억만 함', () => {
  const tracker = newsTracker()
  tracker.take('team', [kill(40)])
  assert.deepEqual(tracker.take('team', [kill(1), kill(2)]), [])
  assert.deepEqual(tracker.take('team', [kill(2), kill(3)]).map((event: any) => event.id), [3])
})

test('팀마다 따로 기억하고, 이미 아는 팀의 사건이 빈 상태는 기억을 바꾸지 않음', () => {
  const tracker = newsTracker()
  tracker.take('a', [kill(10)])
  tracker.take('b', [kill(3)])
  assert.deepEqual(tracker.take('a', [kill(11)]).map((event: any) => event.id), [11])
  assert.deepEqual(tracker.take('b', []), [])
  assert.deepEqual(tracker.take('b', [kill(4)]).map((event: any) => event.id), [4])
})

test('처음 본 팀이 사건이 빈 상태면 본 것 없음으로 기억해 다음 첫 소식을 띄움', () => {
  const tracker = newsTracker()
  assert.deepEqual(tracker.take('quiet', []), [])
  assert.deepEqual(tracker.take('quiet', [kill(1)]).map((event: any) => event.id), [1])
  assert.deepEqual(tracker.take('missing', undefined), [])
  assert.deepEqual(tracker.take('missing', [kill(7), kill(8)]).map((event: any) => event.id), [7, 8])
})

test('팀이 다른 방과 짝지어지면 새 방의 옛 소식은 기억만 하고 그다음 더 큰 id만 새 소식', () => {
  const tracker = newsTracker()
  tracker.take('team', [kill(10)], 'room-a')
  assert.deepEqual(tracker.take('team', [kill(11)], 'room-a').map((event: any) => event.id), [11])
  assert.deepEqual(tracker.take('team', [kill(20), kill(21)], 'room-b'), [])
  assert.deepEqual(tracker.take('team', [kill(21), kill(22)], 'room-b').map((event: any) => event.id), [22])
  assert.deepEqual(tracker.take('team', [], 'room-c'), [])
  assert.deepEqual(tracker.take('team', [kill(30)], 'room-c').map((event: any) => event.id), [30])
})

test('스냅숏에서 빠진 팀은 잊고, 다시 나타나면 처음처럼 기억만 함', () => {
  const tracker = newsTracker()
  tracker.take('team', [kill(10)])
  tracker.forget(new Set(['other']))
  assert.deepEqual(tracker.take('team', [kill(11)]), [])
  assert.deepEqual(tracker.take('team', [kill(12)]).map((event: any) => event.id), [12])
})

// ---- 문구 ----------------------------------------------------------------------------------------

test('처치 재료는 한 번에 받은 처치를 합쳐 몬스터 위 한 줄, 재료가 없으면 줄 없음', () => {
  assert.deepEqual(newsLines([kill(1, { pages: 2 }), kill(2, { pages: 1, seals: 1 })]), [{ target: 'monster', text: '+ 문서 3, 인장 1', tone: 'loot' }])
  assert.deepEqual(newsLines([kill(1)]), [])
})

/** 워커(center.ts floorEvents)가 싣는 모양의 도감 사건 */
const bestiary = (id: number, fields: object) => ({ id, type: 'bestiary', kind: 'race', name: null, title: null, level: null, prestige: null, creatureId: null, discovered: false, ...fields })

test('발견, 전설, 도감 문구는 몬스터 위', () => {
  const lines = newsLines([
    { id: 1, type: 'drop', name: '깎아 만든 곤봉' },
    { id: 2, type: 'legendary', name: '서리 심장' },
    bestiary(3, { name: '해골', creatureId: 'skeleton', discovered: true }),
    bestiary(4, { kind: 'boss', name: '리치 왕, 망자의 군주', creatureId: 'lich-king', discovered: true }),
    bestiary(5, { name: '해골', creatureId: 'skeleton', level: 4 }),
    bestiary(6, { name: '해골', title: '뼈 사냥꾼', level: 21, prestige: 1 }),
    bestiary(7, { kind: 'rank', level: 3 }),
    bestiary(8, { kind: 'hunter', level: 2 })
  ])
  assert.deepEqual(lines.map((line: any) => [line.target, line.text, line.tone]), [
    ['monster', '깎아 만든 곤봉 발견', 'drop'],
    ['monster', '전설! 서리 심장', 'legendary'],
    ['monster', '도감에 새로 등록: 해골', 'bestiary'],
    ['monster', '보스 첫 격파: 리치 왕, 망자의 군주', 'bestiary'],
    ['monster', '해골: 레벨 4!', 'bestiary'],
    ['monster', '해골: 뼈 사냥꾼!', 'bestiary'],
    ['monster', '사냥꾼 3등급!', 'bestiary'],
    ['monster', '보스 사냥꾼 레벨 2!', 'bestiary']
  ])
})

test('도감 문구는 Agent Center와 같음: 두 번째 칭호부터 로마 숫자, 칭호는 prestige가 있을 때만, 이름이 없으면 creatureId로 이름 짓기', () => {
  const textOf = (fields: object) => newsLines([bestiary(1, fields)]).map((line: any) => line.text)
  assert.deepEqual(textOf({ name: '해골', title: '뼈 사냥꾼', level: 22, prestige: 2 }), ['해골: 뼈 사냥꾼 II!'])
  assert.deepEqual(textOf({ name: '해골', title: '뼈 사냥꾼', level: 24, prestige: 4 }), ['해골: 뼈 사냥꾼 IV!'])
  assert.deepEqual(textOf({ name: '해골', title: '뼈 사냥꾼', level: 4 }), ['해골: 레벨 4!'])
  assert.deepEqual(textOf({ creatureId: 'cave-troll', discovered: true }), ['도감에 새로 등록: Cave troll'])
  assert.deepEqual(textOf({ kind: 'boss', creatureId: 'frost-giant', discovered: true }), ['보스 첫 격파: Frost giant'])
  assert.deepEqual(textOf({ name: '해골' }), [])
})

test('이름 없는 발견과 전설, 이름도 creatureId도 없는 도감 등록은 줄 없음', () => {
  assert.deepEqual(newsLines([{ id: 1, type: 'drop', name: null }, { id: 2, type: 'legendary', name: null }, bestiary(3, { discovered: true })]), [])
})

test('레벨업은 그 직원 머리 위, 같은 직원이 여러 번 오르면 마지막 레벨만, agentId가 없으면 줄 없음', () => {
  const lines = newsLines([
    { id: 1, type: 'level', agentId: 'pane-a', level: 8 },
    { id: 2, type: 'level', agentId: 'pane-b', level: 3 },
    { id: 3, type: 'level', agentId: 'pane-a', level: 9 },
    { id: 4, type: 'level', agentId: null, level: 5 }
  ])
  assert.deepEqual(lines, [
    { target: 'agent', agentId: 'pane-a', text: '레벨 9!', tone: 'level' },
    { target: 'agent', agentId: 'pane-b', text: '레벨 3!', tone: 'level' }
  ])
})

// ---- 보이는 시간 -----------------------------------------------------------------------------------

const line = (text: string, tone = 'loot') => ({ target: 'monster', text, tone })

test('소식은 2.6초, 전설은 5.2초 동안 보이고 마지막 0.5초에 흐려짐', () => {
  assert.equal(NEWS_MS, 2600)
  assert.equal(LEGENDARY_NEWS_MS, 5200)
  assert.equal(NEWS_FADE_MS, 500)
  const board = newsBoard()
  board.add('monster:team', line('+ 문서 1'), 0)
  board.add('monster:team', line('전설! 서리 심장', 'legendary'), 0)
  const at = (now: number) => (board.visible(now).get('monster:team') ?? []).map((entry: any) => entry.text)
  assert.deepEqual(at(0), ['+ 문서 1', '전설! 서리 심장'])
  assert.deepEqual(at(NEWS_MS - 1), ['+ 문서 1', '전설! 서리 심장'])
  assert.deepEqual(at(NEWS_MS), ['전설! 서리 심장'])
  assert.deepEqual(at(LEGENDARY_NEWS_MS), [])
  const alphaAt = (now: number) => board.visible(now).get('monster:team')[0].alpha
  board.add('monster:team', line('+ 인장 1'), 10_000)
  assert.equal(alphaAt(10_000), 1)
  assert.equal(alphaAt(10_000 + NEWS_MS - NEWS_FADE_MS), 1)
  assert.equal(alphaAt(10_000 + NEWS_MS - NEWS_FADE_MS / 2), 0.5)
})

test('소식은 위로 떠오름: 처음 0, 사라질 때 NEWS_RISE', () => {
  const board = newsBoard()
  board.add('monster:team', line('+ 문서 1'), 0)
  const riseAt = (now: number) => board.visible(now).get('monster:team')[0].rise
  assert.equal(riseAt(0), 0)
  assert.equal(riseAt(NEWS_MS / 2), NEWS_RISE / 2)
  assert.ok(riseAt(NEWS_MS - 1) <= NEWS_RISE)
})

test('자리마다 최대 3줄, 새것이 뒤(아래), 넘치면 오래된 것부터 빠짐', () => {
  assert.equal(MAX_NEWS_LINES, 3)
  const board = newsBoard()
  for (const [index, text] of ['하나', '둘', '셋', '넷'].entries()) {
    board.add('monster:team', line(text), index)
  }
  assert.deepEqual(board.visible(10).get('monster:team').map((entry: any) => entry.text), ['둘', '셋', '넷'])
})

test('같은 직원의 새 레벨업은 이전 레벨업 줄을 바꿈', () => {
  const board = newsBoard()
  board.add('agent:pane-a', { target: 'agent', agentId: 'pane-a', text: '레벨 8!', tone: 'level' }, 0)
  board.add('agent:pane-a', { target: 'agent', agentId: 'pane-a', text: '레벨 9!', tone: 'level' }, 100)
  assert.deepEqual(board.visible(200).get('agent:pane-a').map((entry: any) => entry.text), ['레벨 9!'])
})

// ---- 자리 잡기 ------------------------------------------------------------------------------------

/** drawText 글자 판 상자(CSS 픽셀): 말줄임 최대 폭 기준, battle.test.ts textBox와 같음 */
function textBox([, cssX, cssY, maxW, , options = {}]: any[]) {
  const size = options.size ?? 12
  const width = maxW + (options.chip ? 6 : 0)
  const left = options.align === 'center' ? cssX - width / 2 : cssX - (options.chip ? 3 : 0)
  return [left, cssY - size / 2 - 2, width, size + 3]
}
const overlapping = (a: number[], b: number[]) => a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]
/** 글자 폭을 늘 최대 폭으로 보는 잼(가장 넓은 글자 판) */
const widest = () => Number.POSITIVE_INFINITY

test('placeNews: 새 줄이 맨 아래, 오래된 줄이 위, 상자 안에서 떠오르는 글자 판이 상자를 벗어나지 않음', () => {
  const lines = [{ text: '하나', tone: 'loot', alpha: 1, rise: 0 }, { text: '둘', tone: 'loot', alpha: 1, rise: NEWS_RISE }]
  const placed = placeNews([{ spot: 'monster:team', x: 300, bottom: 200, maxWidth: 90, lines }], [], widest, { top: 2, left: 0, right: 1000 })
  assert.deepEqual(placed.map((entry: any) => entry.text), ['둘', '하나'])
  assert.ok(placed[0].box[1] > placed[1].box[1], '새 줄이 아래')
  assert.equal(placed[0].box[1] + placed[0].box[3], 200)
  for (const entry of placed) {
    assert.equal(entry.box[2], 96)
    assert.equal(entry.x, 300)
    const plateTop = entry.y - NEWS_SIZE / 2 - 2
    const plateBottom = plateTop + NEWS_SIZE + 3
    assert.ok(plateTop >= entry.box[1] && plateBottom <= entry.box[1] + entry.box[3], `${entry.text}: 글자 판이 상자 밖`)
  }
})

test('placeNews: 다른 글자와 겹치면 그 위로 올리고, 위에 자리가 없으면 그 줄을 그리지 않음', () => {
  const lines = [{ text: '하나', tone: 'loot', alpha: 1, rise: 0 }]
  const taken = [[280, 185, 40, 15]]
  const [lifted] = placeNews([{ spot: 'monster:team', x: 300, bottom: 200, maxWidth: 30, lines }], taken, widest, { top: 2, left: 0, right: 1000 })
  assert.equal(overlapping(lifted.box, taken[0]), false)
  assert.ok(lifted.box[1] + lifted.box[3] <= 185)
  assert.deepEqual(placeNews([{ spot: 'monster:team', x: 300, bottom: 20, maxWidth: 30, lines }], [[0, 0, 1000, 21]], widest, { top: 2, left: 0, right: 1000 }), [])
})

test('placeNews: 레벨업 소식은 피할 상자에 든 경과 시간 표와 말풍선 위로 올라감', () => {
  const lines = [{ text: '레벨 9!', tone: 'level', alpha: 1, rise: 0 }]
  // 머리 위(아래 끝 200)에 말풍선(높이 20)과 그 위 경과 시간 표(높이 16)가 있는 자리
  const bubble = [270, 178, 60, 20]
  const doneTime = [285, 160, 30, 16]
  const [placed] = placeNews([{ spot: 'agent:a', x: 300, bottom: 200, maxWidth: 90, lines }], [bubble, doneTime], widest, { top: 2, left: 0, right: 1000 })
  assert.equal(overlapping(placed.box, bubble), false)
  assert.equal(overlapping(placed.box, doneTime), false)
  assert.ok(placed.box[1] + placed.box[3] <= 160)
})

test('placeNews: 패널 왼쪽과 오른쪽 끝 안으로 밀어 넣음', () => {
  const lines = [{ text: '레벨 9!', tone: 'level', alpha: 1, rise: 0 }]
  const [left] = placeNews([{ spot: 'agent:a', x: 5, bottom: 200, maxWidth: 60, lines }], [], widest, { top: 2, left: 2, right: 500 })
  assert.equal(left.box[0], 2)
  assert.equal(left.x, 2 + left.box[2] / 2)
  const [right] = placeNews([{ spot: 'agent:a', x: 498, bottom: 200, maxWidth: 60, lines }], [], widest, { top: 2, left: 2, right: 500 })
  assert.equal(right.box[0] + right.box[2], 500)
})

// ---- 로프트 배치에서 겹침 ------------------------------------------------------------------------------

const loftHelpers = {
  families: (desks: any[]) => desks.map((desk) => [desk]),
  familySeats: (family: any[]) => family.flatMap((desk) => desk.staff.map((staff: any) => ({ desk, staff }))),
  activeSpecialists: () => []
}
const teamDesks = (repo: string, count: number) =>
  Array.from({ length: count }, (_, index) => ({
    id: `${repo}-${index + 1}`,
    name: `${repo}-${index + 1}`,
    label: `${repo}-${index + 1}`,
    parentId: null,
    staff: [{ id: `${repo}-agent-${index + 1}`, state: 'working', specialists: [], game: { class: 'magical', level: 7 } }]
  }))
const fight = (party = 'fighting') => ({ wave: 5, waveKills: 1, killsToPass: 4, kills: 7, party, pausedBy: null, stamina: 0.5, attackSpeed: 1, monster: { name: '산성 점액', kind: 'common', rank: 'veteran', level: 5, hp: 500, maxHp: 1000, boss: false, shape: 'blob', color: '#a0c030' }, events: [] })
const officeOf = (teams: Record<string, number>, gameValue: any) => ({
  at: 0,
  error: null,
  floors: Object.entries(teams).map(([repo, count]) => ({ repo, desks: teamDesks(repo, count), game: gameValue }))
})

/** 가짜 캔버스로 drawLoft를 돌려 drawText 호출을 기록(battle.test.ts drawFrame과 같은 방식) */
function textsOf(layout: any, games: Map<string, any>) {
  const globalScope = globalThis as any
  const offscreen = globalScope.OffscreenCanvas
  const anything = () => new Proxy({} as any, { get: (target, key) => (key in target ? target[key] : () => {}) })
  globalScope.OffscreenCanvas = class {
    getContext() {
      return anything()
    }
  }
  try {
    const tracker = battleTracker()
    for (const [repo, value] of games) {
      tracker.update(repo, value, 0)
    }
    const texts: any[] = []
    drawLoft(anything(), layout, {
      tick: 0,
      away: () => false,
      seatedAt: () => [],
      people: [],
      sittersAt: new Set(),
      palu: null,
      bowls: () => {},
      nameplate: (seat: any) => seat.desk.name,
      drawText: (...args: any[]) => texts.push(args),
      battle: battleLayer({ layout, games, tracker, now: 0, tick: 0, away: () => false }),
      classIcon: (seat: any) => CLASS_ICONS[seat.staff.game?.class] ?? null
    })
    return texts
  } finally {
    globalScope.OffscreenCanvas = offscreen
  }
}

/** 모든 전투 자리에 3줄, 모든 직원에게 레벨업 한 줄을 띄운 소식판 */
function busyBoard(layout: any) {
  const board = newsBoard()
  for (const arena of layout.arenas) {
    for (const text of ['+ 문서 3, 인장 1, 톱니 2', '전설! 아주 긴 이름의 서리 심장', '도감에 새로 등록: 해골']) {
      board.add(`monster:${arena.repo}`, { target: 'monster', text, tone: 'loot' }, 0)
    }
  }
  for (const seat of layout.seats) {
    board.add(`agent:${seat.staff.id}`, { target: 'agent', agentId: seat.staff.id, text: '레벨 12!', tone: 'level' }, 0)
  }
  return board
}

test('소식 글자는 전투 글자, 이름표, 방 명패, 다른 소식과 겹치지 않고 몬스터 소식은 전투 자리 폭 안', () => {
  let monsterLines = 0
  let agentLines = 0
  for (const party of ['fighting', 'resting']) {
    for (const teams of [{ a: 1, b: 1 }, { alpha: 2, beta: 1, gamma: 1, delta: 1 }, { only: 2 }, { big: 7, small: 1 }, { x: 4, y: 2 }]) {
      for (const scale of [2, 3]) {
        for (let width = 400; width <= 2000; width += 200) {
          const layout = layoutLoft(officeOf(teams, fight(party)), width, scale, loftHelpers)
          const games = new Map<string, any>(layout.arenas.map((arena: any) => [arena.repo, fight(party)]))
          const texts = textsOf(layout, games)
          const taken = texts.map(textBox)
          const stacks = newsStacks({ layout, games, board: busyBoard(layout), now: 0, scale, agentAnchor: (seat: any) => loftGeometry.seatAnchor(seat) })
          const placed = placeNews(stacks, taken, widest, { top: 2, left: 2, right: layout.artW * scale - 2 })
          const where = `${Object.keys(teams)} ${party} 배율 ${scale} 폭 ${width}`
          placed.forEach((entry: any, index: number) => {
            assert.ok(entry.box[1] >= 2, `${where}: "${entry.text}"가 위로 넘침`)
            for (const call of texts) {
              assert.equal(overlapping(entry.box, textBox(call)), false, `${where}: "${entry.text}"가 "${call[0]}"와 겹침`)
            }
            placed.forEach((other: any, otherIndex: number) => {
              if (otherIndex !== index) {
                assert.equal(overlapping(entry.box, other.box), false, `${where}: "${entry.text}"가 다른 소식 "${other.text}"와 겹침`)
              }
            })
            if (entry.spot.startsWith('monster:')) {
              monsterLines++
              const arena = layout.arenas.find((each: any) => `monster:${each.repo}` === entry.spot)
              assert.ok(entry.box[0] >= (arena.x - arena.w / 2) * scale - 0.5 * scale && entry.box[0] + entry.box[2] <= (arena.x + arena.w / 2) * scale + 0.5 * scale, `${where}: "${entry.text}"가 전투 자리 폭 밖`)
            } else {
              agentLines++
            }
          })
        }
      }
    }
  }
  assert.ok(monsterLines > 0 && agentLines > 0, `몬스터 소식 ${monsterLines}줄, 직원 소식 ${agentLines}줄`)
})

test('넓은 방의 한 팀은 몬스터 소식 3줄을 모두 전투 글자 위에 띄움', () => {
  const scale = 3
  const natural = layoutLoft(officeOf({ team: 2 }, fight()), 900, scale, loftHelpers)
  const layout = layoutLoft(officeOf({ team: 2 }, fight()), 900, scale, loftHelpers, natural.artH + 40)
  const games = new Map<string, any>([['team', fight()]])
  const stacks = newsStacks({ layout, games, board: busyBoard(layout), now: 0, scale, agentAnchor: (seat: any) => loftGeometry.seatAnchor(seat) })
  const placed = placeNews(stacks, textsOf(layout, games).map(textBox), widest, { top: 2, left: 2, right: layout.artW * scale - 2 })
  const monster = placed.filter((entry: any) => entry.spot === 'monster:team')
  assert.equal(monster.length, 3)
  const anchor = newsAnchor(layout.arenas[0], scale)
  assert.ok(monster.every((entry: any) => entry.box[1] + entry.box[3] <= anchor.bottom))
})

test('idle 팀, 게임 정보 없는 팀, 사무실에 없는 직원의 소식은 자리를 만들지 않음', () => {
  const scale = 3
  // 커튼 앞 자리가 섬 줄 위에 서도록 패널 높이에 맞춰 늘린 배치
  const natural = layoutLoft(officeOf({ team: 2 }, fight()), 900, scale, loftHelpers)
  const layout = layoutLoft(officeOf({ team: 2 }, fight()), 900, scale, loftHelpers, natural.artH + 40)
  assert.equal(layout.arenas.length, 1)
  const board = newsBoard()
  board.add('monster:team', { target: 'monster', text: '+ 문서 1', tone: 'loot' }, 0)
  board.add('monster:gone', { target: 'monster', text: '+ 문서 1', tone: 'loot' }, 0)
  board.add('agent:nobody', { target: 'agent', agentId: 'nobody', text: '레벨 2!', tone: 'level' }, 0)
  const anchor = (seat: any) => loftGeometry.seatAnchor(seat)
  assert.deepEqual(newsStacks({ layout, games: new Map([['team', fight('idle')]]), board, now: 0, scale, agentAnchor: anchor }), [])
  assert.deepEqual(newsStacks({ layout, games: new Map(), board, now: 0, scale, agentAnchor: anchor }), [])
  assert.deepEqual(newsStacks({ layout, games: new Map([['team', fight()]]), board, now: 0, scale, agentAnchor: anchor }).map((stack: any) => stack.spot), ['monster:team'])
})
