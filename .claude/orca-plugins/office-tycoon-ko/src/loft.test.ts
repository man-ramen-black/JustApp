// The loft's seating rules and its floor plan: seats stay put while others come and go, a
// family sits together, and everyone has room to stand and walk.
import { assert, test } from 'orca/testing'
import { LOFT_MIN_W, drawLoft, hashText, loftGeometry, loftMinW, layoutLoft } from './loft.js'
import { routePlanner, walkGrid } from './walking.js'

type Staff = { id: string; state: string; specialists: unknown[] }
type Desk = { id: string; name: string; label: string; parentId: string | null; staff: Staff[] }

const helpers = {
  families: (desks: Desk[]) => {
    const roots = desks.filter((d) => !d.parentId)
    return roots.map((r) => [r, ...desks.filter((d) => d.parentId === r.id)])
  },
  familySeats: (family: Desk[]) => family.flatMap((desk) => desk.staff.map((staff) => ({ desk, staff }))),
  activeSpecialists: (staff: Staff) => staff.specialists
}

const desk = (repo: string, n: number, parentId: string | null = null, asleep = false): Desk => ({
  id: `${repo}-${n}`,
  name: `${repo}-${n}`,
  label: `${repo}-${n}`,
  parentId,
  staff: asleep ? [] : [{ id: `${repo}-agent-${n}`, state: 'working', specialists: [] }]
})
const office = (floors: Record<string, Desk[]>) => ({ at: 0, error: null, floors: Object.entries(floors).map(([repo, desks]) => ({ repo, desks })) })
const slots = (layout: any, repo: string) => new Map(layout.seats.filter((s: any) => s.room.name === repo).map((s: any) => [s.key, s.slot]))

test('the front row fills first, and a seat stays put when its neighbour leaves', () => {
  const desks = [1, 2, 3, 4].map((n) => desk('keep', n))
  const layout = layoutLoft(office({ keep: desks }), 900, 3, helpers)
  const first = slots(layout, 'keep')
  assert.deepEqual([...first.values()], [0, 1, 2, 3])
  assert.deepEqual(layout.seats.map((s: any) => s.front), [true, true, true, false])
  const later = slots(layoutLoft(office({ keep: [desks[0], desks[2], desks[3]] }), 900, 3, helpers), 'keep')
  for (const [key, slot] of later) assert.equal(slot, first.get(key), `${key} moved`)
  // a newcomer takes the seat that came free
  const back = slots(layoutLoft(office({ keep: [desks[0], desks[2], desks[3], desk('keep', 9)] }), 900, 3, helpers), 'keep')
  assert.equal(back.get('keep-9|keep-agent-9'), 1)
})

test('a child worktree sits beside its parent when that desk is free', () => {
  const parent = desk('fam', 1)
  const other = desk('fam', 2)
  const child = desk('fam', 3, parent.id)
  const placed = slots(layoutLoft(office({ fam: [parent, other, child] }), 900, 3, helpers), 'fam')
  assert.equal(placed.get('fam-3|fam-agent-3'), (placed.get('fam-1|fam-agent-1') as number) + 1)
})

test('a seventh agent opens a second island, and every island has six desks', () => {
  const layout = layoutLoft(office({ big: [1, 2, 3, 4, 5, 6, 7].map((n) => desk('big', n)) }), 900, 3, helpers)
  const room = layout.rooms.find((r: any) => r.name === 'big')
  assert.equal(room.islands.length, 2)
  for (const isl of room.islands) assert.equal(isl.cells.length, 6)
})

test('rooms go two to a row on a wide floor and one on a narrow one, inside the walls', () => {
  const big = (r: string) => [1, 2, 3, 4].map((n) => desk(r, n))
  const floors = { a: big('a'), b: big('b'), c: big('c') }
  const wide = layoutLoft(office(floors), 330 * 3, 3, helpers)
  assert.equal(wide.building.cols, 2)
  assert.equal(wide.lines.length, 2)
  const narrow = layoutLoft(office(floors), LOFT_MIN_W * 3, 3, helpers)
  assert.equal(narrow.building.cols, 1)
  assert.equal(narrow.lines.length, 3)
  for (const layout of [wide, narrow]) {
    for (const room of layout.rooms) assert.ok(room.x >= 4 && room.x + room.w <= layout.artW - 4, `${room.name} pokes through a wall`)
  }
})

test('a team of three or fewer gets half an island, and two such teams share a room', () => {
  const layout = layoutLoft(office({ big: [1, 2, 3, 4, 5].map((n) => desk('big', n)), s1: [desk('s1', 1)], s2: [desk('s2', 1), desk('s2', 2)] }), 330 * 3, 3, helpers)
  assert.equal(layout.teamCount, 3)
  assert.equal(layout.rooms.length, 2)
  const shared = layout.rooms.find((r: any) => r.islands.length === 2)
  assert.ok(shared.islands.every((i: any) => i.half && i.cells.length === 3 && i.team), 'the shared room holds two named half islands')
  assert.ok(layout.seats.filter((s: any) => s.room.name !== 'big').every((s: any) => s.front), 'a half island seats its team facing their screens')
})

test('a sleeping worktree keeps its desk, empty, with its nameplate', () => {
  const layout = layoutLoft(office({ t: [desk('t', 1), desk('t', 2, null, true)] }), 330 * 3, 3, helpers)
  const cells = layout.rooms[0].islands[0].cells
  assert.equal(layout.seats.length, 1)
  const vacant = cells.find((c: any) => c?.vacant)
  assert.equal(vacant.label, 't-2')
})

for (const [width, look] of [[330 * 3, 'wide'], [LOFT_MIN_W * 3, 'narrow']] as const)
test(`everyone stands and every break spot is on open floor, ${look}`, () => {
  const layout = layoutLoft(office({ a: [1, 2, 3, 4, 5, 6].map((n) => desk('a', n)), b: [desk('b', 1)] }), width, 3, helpers)
  const blocks = loftGeometry.obstacles(layout)
  const overlaps = ([ax, ay, aw, ah]: number[], [bx, by, bw, bh]: number[]) => ax < bx + bw && bx < ax + aw && ay < by + bh && by < ay + ah
  const feet = ({ x, y }: { x: number; y: number }) => [x + 1, y + 12, 6, 3]
  const clear = (spot: { x: number; y: number }) => !blocks.some((b: number[]) => overlaps(b, feet(spot)))
  for (const seat of layout.seats) {
    assert.ok(clear(loftGeometry.homeOf(seat)), `${seat.key} has nowhere to stand up`)
    for (const stool of seat.stools) assert.ok(clear(loftGeometry.stoolStops(seat, stool).aisle), `${seat.key} has no aisle by a stool`)
  }
  const c: any = layout.common
  for (const spot of [...c.spots, ...c.foos]) assert.ok(clear(spot), `a ${spot.kind} spot is inside furniture`)
})

test('the leisure area is below every Loft workstation bay', () => {
  const floors = Object.fromEntries(['a', 'b', 'c', 'd'].map((r) => [r, [1, 2, 3, 4].map((n) => desk(r, n))]))
  const layout = layoutLoft(office(floors), LOFT_MIN_W * 3, 3, helpers)
  assert.ok(layout.rooms.every((r: any) => r.y + r.h < layout.common.y), 'the leisure area follows the work deck')
  assert.equal(layout.lines.at(-1), layout.common.y, 'the leisure bulkhead follows the leisure area')
})

test('the fixed-height leisure module can dock to the bottom of a tall panel', () => {
  const layout = layoutLoft(office({ a: [desk('a', 1)] }), LOFT_MIN_W * 3, 3, helpers, 400)
  assert.equal(layout.artH, 400)
  assert.equal(layout.common.y + layout.common.h + 6, 400)
})

test('a tall office centers its workstation row and the spare islands below it vertically', () => {
  const compact = layoutLoft(office({ a: [desk('a', 1)] }), LOFT_MIN_W * 3, 3, helpers)
  const tall = layoutLoft(office({ a: [desk('a', 1)] }), LOFT_MIN_W * 3, 3, helpers, 400)
  const room = tall.rooms[0]
  const island = room.islands[0]
  const slack = room.h - compact.rooms[0].h
  const spare = room.islands.filter((i: any) => i.spare)
  assert.ok(slack > 0)
  assert.ok(spare.length > 0)
  assert.equal(spare.length, Math.floor(slack / 58))
  // 섬 옆 자리가 없는 좁은 방이라 첫 섬 줄 위에 커튼 앞 자리 높이(반쪽 섬 13)를 먼저 비움
  assert.equal(room.arenas[0].side, 'band')
  assert.equal(island.y - room.y, 14 + 13 + Math.floor((slack - spare.length * 58) / 2))
  assert.equal(tall.common.y + tall.common.h + 6, 400)
})

test('on a narrow floor the hangout leaves the walkway by the right wall clear', () => {
  const layout = layoutLoft(office({ a: [desk('a', 1)], b: [desk('b', 1)] }), LOFT_MIN_W * 3, 3, helpers)
  const { spineX } = layout.building
  for (const t of layout.common.things) {
    const size: Record<string, number> = { booth: 20, fridge: 13, cooler: 7, plant: 9, tulip: 7, roundTable: 16, foosball: 28, coffeeTable: 24, barTable: 28, barStool: 7 }
    const right = t.x + (t.w ?? size[t.kind] ?? 0)
    assert.ok(right <= spineX, `the ${t.kind} stands in the walkway`)
  }
})

test('specialists on both sides of neighbouring desks never sit on each other or on a chair', () => {
  const layout = layoutLoft(office({ a: [1, 2, 3, 4, 5, 6].map((n) => desk('a', n)) }), 330 * 3, 3, helpers)
  const front = layout.seats.filter((s: any) => s.front && s.row0 === 0).sort((a: any, b: any) => a.cx - b.cx)
  for (let i = 0; i + 1 < front.length; i++) {
    const right = front[i].stools[0]
    const left = front[i + 1].stools[1]
    assert.ok(right.x + 8 < left.x - 1, `stools of ${front[i].key} and ${front[i + 1].key} overlap`)
    assert.ok(right.x + 8 <= front[i + 1].cx - 6, `a stool runs into the chair of ${front[i + 1].key}`)
    assert.ok(right.x >= front[i].cx + 9, `the specialist of ${front[i].key} sits on its chair`)
  }
})

test('a desk keeps its own key, for its mat and things, when its worktree wakes up', () => {
  const asleep = layoutLoft(office({ k: [desk('k', 1), desk('k', 2, null, true)] }), 330 * 3, 3, helpers)
  const vacant = asleep.rooms[0].islands[0].cells.find((c: any) => c?.vacant)
  const awake = layoutLoft(office({ k: [desk('k', 1), desk('k', 2)] }), 330 * 3, 3, helpers)
  const seat = awake.seats.find((s: any) => s.desk.id === 'k-2')
  assert.equal(seat.unit, vacant.key)
})

test('a big office paints only the rows on screen, the same as before, and each desk mat once', () => {
  const g = globalThis as any
  const offscreen = g.OffscreenCanvas
  let mats = 0
  const anything = () => new Proxy({} as any, { get: (t, k) => (k in t ? t[k] : () => {}) })
  g.OffscreenCanvas = class {
    width: number
    height: number
    constructor(w: number, h: number) {
      mats++
      this.width = w
      this.height = h
    }
    getContext() {
      return anything()
    }
  }
  try {
    // one agent and 500 sleeping worktrees: far more desks than a panel shows, and than the mats kept
    const desks = [desk('huge', 0), ...Array.from({ length: 500 }, (_, n) => desk('huge', n + 1, null, true))]
    const layout = layoutLoft(office({ huge: desks }), 330 * 2, 2, helpers)
    assert.ok(layout.artH > 3000, 'the office should be much taller than the panel')
    let painted: string[] = []
    const ctx: any = anything()
    ctx.fillRect = (x: number, y: number, w: number, h: number) => painted.push(`${x},${y},${w},${h},${ctx.fillStyle}`)
    ctx.drawImage = (img: any, x: number, y: number) => painted.push(`img ${x},${y},${img.width},${img.height}`)
    const frame = (view?: { y0: number; y1: number }) => {
      painted = []
      drawLoft(ctx, layout, {
        tick: 0,
        away: () => false,
        seatedAt: () => [],
        people: [],
        sittersAt: new Set(),
        palu: null,
        bowls: () => {},
        nameplate: () => '',
        drawText: () => {},
        view
      })
      return painted
    }
    const whole = frame()
    // a band of desks, and one across the hangout
    const views = [
      { y0: 1200, y1: 1500 },
      { y0: layout.common.y - 40, y1: layout.common.y + layout.common.h + 40 }
    ]
    for (const view of views) {
      const inView = (op: string) => {
        const [, y, , h] = op.replace('img ', '').split(',').map(Number)
        return y < view.y1 && y + h > view.y0
      }
      const culled = frame(view)
      const made = mats
      assert.deepEqual(frame(view), culled)
      assert.equal(mats, made, 'the next frame painted the desk mats again')
      assert.ok(culled.length * 4 < whole.length, 'the rows off screen were painted too')
      assert.ok(culled.filter(inView).length > 100, `nothing painted in rows ${view.y0} to ${view.y1}`)
      assert.deepEqual(culled.filter(inView), whole.filter(inView), `rows ${view.y0} to ${view.y1} look different`)
    }
  } finally {
    g.OffscreenCanvas = offscreen
  }
})


// ---- bots ----------------------------------------------------------------------------------------

type BotLike = { id: string; name: string; state: string; desks: Desk[]; staff: Staff[] }
const botDesk = (bot: string, repo: string, n: number, asleep = false): Desk & { repo: string; bot: string } => ({ ...desk(repo, n, null, asleep), id: `${bot}-${repo}-${n}`, repo, bot })
const aBot = (name: string, desks: Desk[] = [], state = 'working'): BotLike => ({ id: name, name, state, desks, staff: [{ id: `chat-${name}`, state: 'working', specialists: [] }] })
const overlap = ([ax, ay, aw, ah]: number[], [bx, by, bw, bh]: number[]) => ax < bx + bw && bx < ax + aw && ay < by + bh && by < ay + ah
const feetAt = ({ x, y }: { x: number; y: number }) => [x + 1, y + 12, 6, 3]

/**
 * Whether someone can walk from `from` to `to` over open floor only. (The route search itself
 * may squeeze through furniture into a snug spot, so this walks the grid strictly.)
 */
function reachable(layout: any, from: { x: number; y: number }, to: { x: number; y: number }, extra: number[][] = []) {
  const grid = walkGrid({ w: layout.artW, h: layout.building.h, wall: 4, size: 2, feet: { side: [1, 12, 6, 3], upright: [1, 12, 6, 3] }, blocks: [...loftGeometry.obstacles(layout), ...extra] })
  const open = (c: number) => grid.side[c] && grid.upright[c]
  const cell = (p: { x: number; y: number }) => Math.round(p.y / 2) * grid.W + Math.round(p.x / 2)
  const start = cell(from)
  const goal = cell(to)
  assert.ok(open(start) && open(goal), `${JSON.stringify(from)} or ${JSON.stringify(to)} is not on open floor`)
  const seen = new Uint8Array(grid.W * grid.H)
  const queue = [start]
  seen[start] = 1
  while (queue.length) {
    const c = queue.pop()!
    if (c === goal) return true
    const x = c % grid.W
    for (const n of [x > 0 ? c - 1 : -1, x < grid.W - 1 ? c + 1 : -1, c - grid.W, c + grid.W]) {
      if (n < 0 || n >= seen.length || seen[n] || !open(n)) continue
      seen[n] = 1
      queue.push(n)
    }
  }
  return false
}

test('without bots the loft is laid out exactly as before', () => {
  const floors = { a: [1, 2, 3, 4].map((n) => desk('a', n)), b: [desk('b', 1)] }
  for (const width of [330 * 3, LOFT_MIN_W * 3]) {
    const plan = (layout: any) => ({
      size: [layout.artW, layout.artH, layout.building, layout.lines, layout.teamCount, layout.coordinator],
      rooms: layout.rooms.map((r: any) => [r.x, r.y, r.w, r.h, r.name, r.head, r.drawers, r.islands.map((i: any) => [i.x, i.y, i.half, i.team])]),
      seats: layout.seats.map((s: any) => [s.key, s.x, s.y, s.cx, s.front, s.stools]),
      common: { ...layout.common, table: layout.common.table.length }
    })
    const before = layoutLoft(office(floors), width, 3, helpers)
    const after = layoutLoft(office(floors), width, 3, helpers, null, { list: [], coordinator: null })
    assert.deepEqual(plan(after), plan(before))
  }
})

test("a bot's desks sit in a room of its own, first, with the bot at the head of the island", () => {
  const rel = aBot('Release notes', [botDesk('Release notes', 'web', 1), botDesk('Release notes', 'docs', 2), botDesk('Release notes', 'docs', 3, true)])
  const layout = layoutLoft(office({ web: [1, 2, 3, 4].map((n) => desk('web', n)) }), 330 * 3, 3, helpers, null, { list: [rel], coordinator: null })
  const [first, ...rest] = layout.rooms
  assert.equal(first.name, 'Release notes')
  assert.equal(first.bot, rel)
  assert.ok(rest.every((r: any) => !r.bot), 'only the first room is a bot room')
  assert.equal(layout.teamCount, 1, 'a bot room is not a team')
  const isl = first.islands[0]
  assert.equal(first.islands.length, 1)
  assert.ok(isl.half && isl.bot === rel, 'three desks make a half island in the bot room')
  assert.deepEqual(layout.seats.filter((s: any) => s.room.bot === rel).map((s: any) => s.desk.repo), ['web', 'docs'])
  assert.ok(isl.cells.some((c: any) => c?.vacant && c.desk.repo === 'docs'), 'the sleeping desk keeps its place')
  // the head stands on its podium at the island's left end, inside the room
  const head = first.head
  assert.equal(head.bot, rel)
  assert.ok(head.x + 16 <= isl.x && head.x >= first.x, 'the podium stands beside the island, in the room')
  const blocks = loftGeometry.obstacles(layout)
  assert.ok(!blocks.some((b: number[]) => overlap(b, feetAt(layout.coordinator ? layout.coordinator.stops[0].at : { x: head.x + 2, y: head.y + 6 }))), 'there is room to stand in front of the podium')
})

test('a bot with no desks yet shows its room with only the bot at the head', () => {
  const triage = aBot('Triage')
  const layout = layoutLoft(office({ web: [desk('web', 1)] }), 330 * 3, 3, helpers, null, { list: [triage], coordinator: null })
  const room = layout.rooms[0]
  assert.equal(room.name, 'Triage')
  assert.equal(room.islands.length, 0)
  assert.ok(room.head && room.head.x >= room.x && room.head.y < room.y + room.h)
})

for (const [width, look] of [[330 * 3, 'wide'], [300 * 3, 'a narrower hangout'], [0, 'narrow']] as const)
test(`the coordinator has a room at the hangout's right end, its way in at the back, ${look}`, () => {
  const chief = aBot('Chief of Stack', [botDesk('Chief of Stack', 'web', 1)], 'watching')
  const rel = aBot('Release notes', [botDesk('Release notes', 'docs', 1)])
  const bots = { list: [chief, rel], coordinator: chief.id }
  const floors = { web: [1, 2, 3, 4].map((n) => desk('web', n)), api: [desk('api', 1)] }
  const layout = layoutLoft(office(floors), width || loftMinW({ heads: true, coordinator: true }) * 3, 3, helpers, null, bots)
  const c: any = layout.common
  const k = c.coord
  assert.ok(k, 'the hangout has the coordinator room')
  assert.equal(layout.coordinator.bot, chief)
  // its own desks still form an island in a room named after it, with nobody at the head
  const own = layout.rooms.find((r: any) => r.bot === chief)
  assert.ok(own && !own.head, "the coordinator's desks have a room without a head")
  assert.ok(layout.rooms.find((r: any) => r.bot === rel)?.head, 'another bot stands at its head')
  // it runs from the back curtain to the front, inside the hangout and the walls
  assert.equal(k.y, c.y)
  assert.equal(k.h, c.h)
  assert.ok(k.x >= c.x && k.x + k.w <= c.x + c.w && k.x + k.w <= layout.artW - 4)
  assert.equal(layout.lines.at(-1), c.y, 'its back curtain is the hangout bulkhead')
  // the hangout makes room: nothing of the hangout stands in the room
  const size: Record<string, number> = { booth: 20, fridge: 13, cooler: 7, plant: 9, tulip: 7, roundTable: 16, foosball: 28, coffeeTable: 24, barTable: 28, barStool: 7, tree: 15 }
  for (const t of c.things) assert.ok(t.x + (t.w ?? size[t.kind] ?? 0) <= k.x, `the ${t.kind} stands in the coordinator's room`)
  // its pieces never stand on each other or on the hangout's things
  const pieces = [
    [k.board.x, k.board.y + 16, 32, 7],
    [k.desk.x, k.desk.y + 3, 40, 8],
    ...k.stools.map((s: any) => [s.x, s.y + 2, 7, 4]),
    ...k.plants.map((p: any) => [p.x + 1, p.y + 10, 8, 5])
  ]
  pieces.forEach((a, i) => pieces.forEach((b, j) => i < j && assert.ok(!overlap(a, b), `pieces ${i} and ${j} of the room overlap`)))
  for (const piece of pieces) assert.ok(piece[0] >= k.in0 && piece[0] + piece[2] <= k.in1, 'a piece pokes through a curtain')
  // where it sits down, waits and stops are on open floor
  const blocks = loftGeometry.obstacles(layout)
  for (const spot of [k.home, k.entrance, ...layout.coordinator.stops.map((s: any) => s.at)]) {
    assert.ok(!blocks.some((b: number[]) => overlap(b, feetAt(spot))), `${JSON.stringify(spot)} is inside something`)
  }
  // its only way in is from the office floor above: from its desk out to the floor, never to the lounge
  const above = { x: layout.building.spineX + 12, y: c.y - 24 }
  assert.ok(reachable(layout, k.home, above), 'the coordinator cannot get out of its room')
  for (const spot of [...c.spots, c.foos[0]]) {
    assert.ok(reachable(layout, spot, above), `the ${spot.kind} spot is cut off from the floor`)
  }
  // and everyone on a break still has open floor to stand on
  for (const spot of [...c.spots, ...c.foos]) assert.ok(!blocks.some((b: number[]) => overlap(b, feetAt(spot))), `a ${spot.kind} spot is inside furniture`)
})

for (const [width, look] of [[330 * 3, 'wide'], [0, 'narrow']] as const)
test(`the coordinator's room keeps the lounge out: its only way in is the gap in the back curtain, ${look}`, () => {
  const chief = aBot('Chief of Stack', [], 'working')
  const layout = layoutLoft(office({ web: [desk('web', 1)], api: [desk('api', 1)] }), width || loftMinW({ coordinator: true }) * 3, 3, helpers, null, { list: [chief], coordinator: chief.id })
  const c: any = layout.common
  const k = c.coord
  const lounge = c.foos[0]
  assert.ok(reachable(layout, lounge, k.home), 'through the gap, round by the floor above, it can be reached')
  assert.ok(!reachable(layout, lounge, k.home, [[k.gap.x, c.y - 3, k.gap.w, 3]]), 'the lounge reaches the room some other way')
})

test('the narrowest loft still fits a bot room with its head and the coordinator room', () => {
  const chief = aBot('Chief of Stack', [], 'working')
  const rel = aBot('Release notes', [botDesk('Release notes', 'docs', 1)])
  const minW = loftMinW({ heads: true, coordinator: true })
  assert.ok(minW >= LOFT_MIN_W)
  const layout = layoutLoft(office({ web: [desk('web', 1)] }), minW * 3, 3, helpers, null, { list: [chief, rel], coordinator: chief.id })
  for (const room of layout.rooms) assert.ok(room.x >= 4 && room.x + room.w <= layout.artW - 4, `${room.name} pokes through a wall`)
  const head = layout.rooms[0].head
  assert.ok(head.x >= layout.rooms[0].x, 'the podium pokes out of its room')
  const c: any = layout.common
  const k = c.coord
  // on one column the room takes the walkway by the right wall, its way in the walkway's gap, and
  // the lounge gets a gap of its own beside it
  assert.equal(k.x + k.w, c.x + c.w)
  assert.ok(k.gap.x >= layout.building.spineX + 10, 'its way in is past the column')
  assert.ok(c.loungeGap && c.loungeGap.x + c.loungeGap.w <= k.x, 'the lounge has a gap of its own')
  for (const t of c.things) assert.ok(t.x + (t.w ?? 0) <= c.loungeGap.x, `the ${t.kind} stands under the lounge's gap`)
})

const boxesOverlap = (a: number[], b: number[]) => a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]
/** 전투 자리 발 상자: 몬스터(24) 아래 4줄 */
const arenaBox = (arena: any) => [arena.x - 12, arena.base - 4, 24, 4]

test('넓은 사무실에서 팀마다 섬 옆 바닥에 전투 자리', () => {
  const layout = layoutLoft(office({ big: [1, 2, 3, 4, 5, 6, 7].map((n) => desk('big', n)), small: [desk('small', 1)] }), 1400, 2, helpers)
  assert.equal(layout.arenas.length, 2)
  for (const arena of layout.arenas) {
    assert.equal(arena.side, 'right')
    const room = layout.rooms.find((r: any) => r.name.split(' · ').includes(arena.repo))
    assert.ok(arena.x - 12 >= room.x && arena.x + 12 <= room.x + room.w)
  }
})

test('전투 자리는 섬 장애물과 겹치지 않고 그 자체가 장애물', () => {
  const layout = layoutLoft(office({ a: [desk('a', 1), desk('a', 2)], b: [desk('b', 1)], c: [1, 2, 3, 4].map((n) => desk('c', n)) }), 1400, 2, helpers)
  const boxes = loftGeometry.obstacles(layout)
  for (const arena of layout.arenas) {
    const islands = layout.rooms.flatMap((r: any) => r.islands).map((i: any) => (i.half ? [i.x - 8, i.y - 6, 108 + 16, 42] : [i.x - 8, i.y - 10, 108 + 16, 18 + 46]))
    for (const island of islands) assert.equal(boxesOverlap(arenaBox(arena), island), false)
    assert.ok(boxes.some((box: number[]) => box.join() === arenaBox(arena).join()))
  }
})

const roomOf = (layout: any, arena: any) => layout.rooms.find((r: any) => r.name.split(' · ').includes(arena.repo))
/** 몬스터(24, 보스도 같은 크기)와 머리 위 막대(폭 32)가 차지하는 상자 */
const monsterBox = (arena: any) => [arena.x - 16, arena.base - 32, 32, 32]
const drawerBox = (drawer: any) => [drawer.x, drawer.base - drawer.h, 12, drawer.h]
const fourTeams = () => office({ alpha: [desk('alpha', 1), desk('alpha', 2)], beta: [desk('beta', 1)], gamma: [desk('gamma', 1)], delta: [desk('delta', 1)] })
const sharedTeams = () => office({ alpha: [desk('alpha', 1)], beta: [desk('beta', 1), desk('beta', 2)], gamma: [desk('gamma', 1)], delta: [desk('delta', 1)] })

/** 패널 높이에 맞춰 늘린 배치(fitLoft처럼 자연 높이 + extra) */
const tallLoft = (snapshot: () => any, width: number, scale: number, extra: number) =>
  layoutLoft(snapshot(), width, scale, helpers, layoutLoft(snapshot(), width, scale, helpers).artH + extra)

test('좁은 사무실에서는 커튼 앞 자리가 커튼보다 뒤에 정렬되고 다른 장애물과 겹치지 않음', () => {
  // 섬 위 여유가 몬스터 발(방 위쪽 선 아래 13)보다 넉넉한 높은 패널
  const layout = tallLoft(() => office({ only: [desk('only', 1), desk('only', 2)] }), 660, 2, 40)
  assert.ok(layout.arenas.length >= 1, '커튼 앞 자리가 하나도 없음')
  const boxes = loftGeometry.obstacles(layout)
  for (const arena of layout.arenas) {
    assert.equal(arena.side, 'band')
    const room = roomOf(layout, arena)
    // 커튼 장면 항목의 base가 room.y이므로, 그보다 커야 커튼 뒤로 가려지지 않음
    assert.ok(arena.base > room.y, `base ${arena.base}가 커튼 base ${room.y}보다 뒤에 있지 않음`)
    assert.ok(boxes.some((box: number[]) => box.join() === arenaBox(arena).join()))
    // 첫 번째 상자는 창 장애물 띠
    const others = boxes.slice(1).filter((box: number[]) => box.join() !== arenaBox(arena).join())
    for (const box of others) assert.equal(boxesOverlap(arenaBox(arena), box), false, `커튼 앞 자리가 ${box} 장애물과 겹침`)
  }
})

/** 몬스터 몸(24, 보스도 같은 크기)이 그려지는 상자: 발밑 줄이 base - 1 */
const monsterBody = (arena: any) => [arena.x - 12, arena.base - 24, 24, 24]
/**
 * 섬 그림 상자(외곽선 1 포함)
 *
 * 위 끝은 큰 섬이 뒤쪽 줄 의자와 보조 의자(isl.y - 18), 반쪽 섬이 팀 이름표(isl.y - 10).
 * 아래 끝은 앞줄 의자 등받이 받침과 보조 의자 그림자(isl.y + row0 + 34).
 */
const islandPicture = (island: any) => {
  const row0 = island.half ? 0 : 18
  const top = island.half ? island.y - 10 : island.y - 19
  return [island.x - 1, top, 108 + 2, island.y + row0 + 35 - top]
}
/** 걷는 격자의 연결 영역 수 */
const walkRegions = (layout: any, withArenas: boolean) => {
  const blocks = loftGeometry.obstacles(withArenas ? layout : { ...layout, arenas: [] })
  const grid = walkGrid({ w: layout.artW, h: layout.building.h, wall: 4, size: 2, feet: { side: [1, 12, 6, 3], upright: [1, 12, 6, 3] }, blocks })
  const seen = new Uint8Array(grid.W * grid.H)
  let count = 0
  for (let start = 0; start < seen.length; start++) {
    if (seen[start] || !(grid.side[start] && grid.upright[start])) {
      continue
    }
    count++
    const stack = [start]
    seen[start] = 1
    while (stack.length) {
      const c = stack.pop()!
      const x = c % grid.W
      for (const n of [x > 0 ? c - 1 : -1, x < grid.W - 1 ? c + 1 : -1, c - grid.W, c + grid.W]) {
        if (n >= 0 && n < seen.length && !seen[n] && grid.side[n] && grid.upright[n]) {
          seen[n] = 1
          stack.push(n)
        }
      }
    }
  }
  return count
}
const twoBigTeams = () => office({ big: [1, 2, 3, 4, 5, 6, 7].map((n) => desk('big', n)), wide: [1, 2, 3, 4].map((n) => desk('wide', n)) })
const bigAndSmall = () => office({ big: [1, 2, 3, 4, 5, 6, 7].map((n) => desk('big', n)), small: [desk('small', 1)] })
const threeTeams = () => office({ big: [1, 2, 3, 4, 5, 6, 7].map((n) => desk('big', n)), wide: [1, 2, 3, 4].map((n) => desk('wide', n)), small: [desk('small', 1)] })

// 둘째 줄 방의 커튼 앞 자리: 큰 섬·반쪽 섬, 1열·2열
// 섬 옆 폭이 없는 방이라 섬 줄 위에 섬: 자연 높이는 섬 위 여유(contentOffset)가 몬스터 발 경계(큰 섬 11, 반쪽 섬 13) 그대로,
// 늘린 높이는 그 경계에 남는 높이의 절반이 더해짐
for (const [label, snapshot, width, extra, roomName, half, offset] of [
  ['1열 큰 섬 자연 높이 여유 11', twoBigTeams, 340, 0, 'wide', false, 11],
  ['1열 큰 섬 늘린 높이 여유 13', twoBigTeams, 340, 8, 'wide', false, 13],
  ['1열 반쪽 섬 자연 높이 여유 13', bigAndSmall, 340, 0, 'small', true, 13],
  ['1열 반쪽 섬 늘린 높이 여유 15', bigAndSmall, 340, 8, 'small', true, 15],
  ['2열 반쪽 섬 자연 높이 여유 13', threeTeams, 640, 0, 'small', true, 13],
  ['2열 반쪽 섬 늘린 높이 여유 15', threeTeams, 640, 8, 'small', true, 15]
] as const)
test(`둘째 줄 커튼 앞 자리는 커튼 뒤에 정렬되고 섬 그림, 일어서는 자리, 걷는 길과 겹치지 않음, ${label}`, () => {
  const natural = layoutLoft(snapshot(), width, 2, helpers)
  const layout = extra ? layoutLoft(snapshot(), width, 2, helpers, natural.artH + extra) : natural
  const room = layout.rooms.find((r: any) => r.name === roomName)
  assert.equal(room.first, false, '둘째 줄 방이 아님')
  const island = room.islands[0]
  assert.equal(island.half, half)
  assert.equal(island.y - room.y - (half ? 14 : 22), offset, '섬 위 여유가 기대와 다름')
  const [arena] = room.arenas
  assert.equal(arena.side, 'band')
  // 커튼 장면 항목의 base가 room.y이므로, 그보다 커야 커튼 뒤로 가려지지 않음
  assert.ok(arena.base > room.y, `base ${arena.base}가 커튼 base ${room.y}보다 뒤에 있지 않음`)
  for (const other of layout.rooms.flatMap((r: any) => r.islands)) {
    assert.equal(boxesOverlap(monsterBody(arena), islandPicture(other)), false, `몬스터 몸 ${monsterBody(arena)}이 섬 그림 ${islandPicture(other)}과 겹침`)
  }
  for (const seat of layout.seats) {
    const spots = [loftGeometry.homeOf(seat), ...seat.stools.map((stool: any) => loftGeometry.stoolStops(seat, stool).aisle)]
    for (const spot of spots) assert.equal(boxesOverlap(arenaBox(arena), feetAt(spot)), false, `${seat.key}의 일어서는 자리나 통로 ${spot.x},${spot.y}를 막음`)
  }
  assert.equal(walkRegions(layout, true), walkRegions(layout, false), '전투 자리가 걷는 길을 끊음')
})

// 남는 높이를 빈 섬 줄이 거의 다 써도 첫 섬 줄은 몬스터 발 경계보다 위로 올라가지 않음
// 폭 388은 배율 2에서 방 폭 158이라 섬 옆도, 섬을 옮길 자리도 없는 패널(세로로 긴 Orca 오른쪽 패널)
for (const [label, snapshot, width] of [
  ['1열 큰 섬 한 팀', () => office({ only: [1, 2, 3, 4].map((n) => desk('only', n)) }), 388],
  ['1열 반쪽 섬 한 팀', () => office({ only: [1, 2, 3].map((n) => desk('only', n)) }), 388],
  ['1열 큰 섬과 반쪽 섬', bigAndSmall, 340],
  ['2열 큰 섬 둘과 반쪽 섬', threeTeams, 640]
] as const)
test(`섬 옆 자리가 없는 팀은 어느 높이에서도 커튼 앞 자리가 있음, ${label}`, () => {
  const natural = layoutLoft(snapshot(), width, 2, helpers).artH
  let spareSeen = 0
  for (let extra = 0; extra <= 600; extra++) {
    const layout = layoutLoft(snapshot(), width, 2, helpers, natural + extra)
    spareSeen += layout.rooms.some((room: any) => room.islands.some((i: any) => i.spare)) ? 1 : 0
    for (const room of layout.rooms) {
      const [arena] = room.arenas ?? []
      assert.ok(arena, `${room.name} 방 늘린 높이 ${extra}에서 전투 자리가 없음`)
      if (arena.side === 'band') {
        const island = room.islands[0]
        assert.ok(island.y - room.y - (island.half ? 14 : 22) >= (island.half ? 13 : 11), `늘린 높이 ${extra}에서 섬 줄이 몬스터 발보다 위`)
      }
    }
  }
  assert.ok(spareSeen > 100, '빈 섬 줄이 놓이는 높이를 거의 확인하지 못함')
})

test('커튼 앞에도 자리가 없는 팀은 전투 자리가 없음', () => {
  const layout = tallLoft(fourTeams, 600, 2, 40)
  const repos = layout.arenas.map((a: any) => a.repo)
  assert.ok(repos.length >= 1 && repos.length < 4, `자리가 있는 팀 ${repos.length}개`)
  assert.equal(new Set(repos).size, repos.length, '한 팀에 자리가 둘')
  for (const arena of layout.arenas) {
    const room = roomOf(layout, arena)
    assert.ok(arena.x - arena.w / 2 >= room.x && arena.x + arena.w / 2 <= room.x + room.w)
  }
})

for (const [width, extra, look] of [[1400, 0, '섬 옆 자리'], [660, 40, '커튼 앞 자리']] as const)
test(`나눠 쓰는 방의 두 팀은 서로 겹치지 않는 전투 자리, ${look}`, () => {
  const layout = tallLoft(() => office({ a: [desk('a', 1)], b: [desk('b', 1)] }), width, 2, extra)
  const [first, second] = layout.arenas
  assert.ok(first && second)
  assert.equal(first.roomName, second.roomName)
  assert.equal(look === '섬 옆 자리' ? first.side !== 'band' : first.side === 'band', true)
  assert.notEqual(`${first.x},${first.base}`, `${second.x},${second.base}`)
  assert.equal(boxesOverlap(monsterBox(first), monsterBox(second)), false, '몬스터와 막대가 겹침')
  assert.equal(boxesOverlap(arenaBox(first), arenaBox(second)), false)
})

test('몬스터가 선 오른쪽 모서리에는 서랍장이 없고 왼쪽 서랍장은 해시 인덱스 그대로', () => {
  // 서랍장 해시: 방 이름|drawer|모서리 인덱스, 60% 확률로 세움(두 모서리가 다 비면 왼쪽 0, 오른쪽 1)
  const rolls = (name: string, index: number) => hashText(`${name}|drawer|${index}`) % 100 < 60
  let rightExcluded = 0
  for (const name of ['p', 'q', 'r', 's', 't', 'u', 'v', 'w']) {
    const layout = layoutLoft(office({ [name]: [desk(name, 1), desk(name, 2)] }), 1400, 2, helpers)
    const [room] = layout.rooms
    const island = room.islands[0]
    assert.ok(island.x - room.x >= 14 && room.x + room.w - (island.x + 108) >= 14, '두 모서리 모두 서랍장 자리가 있어야 함')
    assert.equal(room.arenas[0].side, 'right')
    assert.equal(room.drawers.some((d: any) => d.x > room.x + room.w / 2), false, '몬스터가 선 오른쪽 모서리에 서랍장')
    assert.equal(room.drawers.some((d: any) => d.x === room.x + 1), rolls(name, 0), '왼쪽 서랍장이 해시와 다름')
    rightExcluded += rolls(name, 1) ? 1 : 0
  }
  assert.ok(rightExcluded > 0, '해시로는 오른쪽 서랍장이 서는 방이 하나도 없어 빼는 동작을 확인하지 못함')
})

test('전투 자리가 없는 쪽 서랍장은 자리가 생기기 전과 같은 위치와 모양', () => {
  const layout = layoutLoft(fourTeams(), 1000, 2, helpers)
  const room = layout.rooms.find((r: any) => r.name === 'alpha · beta')
  assert.ok(room.arenas.every((a: any) => a.side === 'right'))
  assert.deepEqual(room.drawers, [{ x: room.x + 1, base: room.y + 24, h: 30, top: null }])
})

test('커튼 앞 자리의 몬스터와 막대는 서랍장과 겹치지 않음', () => {
  // 폭 710, 배율 2, 높은 패널(+40)의 sharedTeams: 둘째 팀의 커튼 앞 자리가 오른쪽 모서리 서랍장 자리까지 닿는 입력
  const reproduction = tallLoft(sharedTeams, 710, 2, 40)
  const shared = reproduction.rooms.find((r: any) => r.name === 'beta · alpha')
  assert.equal(shared.arenas.length, 2, '모서리 서랍장 자리까지 쓰면 둘째 팀도 자리가 있음')
  const second = shared.arenas[1]
  assert.ok(second.x + Math.ceil(second.w / 2) > shared.x + shared.w - 13, '둘째 팀 자리가 모서리 서랍장 자리까지 닿지 않음')
  assert.ok(hashText(`${shared.name}|drawer|1`) % 100 < 60, '해시로는 오른쪽 서랍장이 서는 방이어야 빼는 동작을 확인할 수 있음')
  assert.equal(shared.drawers.some((d: any) => d.x > shared.x + shared.w / 2), false, '커튼 앞 자리가 닿은 오른쪽 모서리에 서랍장')
  const sets = [fourTeams(), sharedTeams(), office({ big: [1, 2, 3, 4, 5, 6, 7].map((n) => desk('big', n)), small: [desk('small', 1)] }), office({ p: [desk('p', 1), desk('p', 2)], q: [desk('q', 1), desk('q', 2)] })]
  let bandSeen = 0
  for (const snapshot of sets) {
    for (const scale of [2, 3]) {
      for (let width = 400; width <= 2400; width += 10) {
        // 자연 높이와 커튼 앞 자리가 섬 줄 위에 서는 높은 패널
        for (const layout of [layoutLoft(snapshot, width, scale, helpers), tallLoft(() => snapshot, width, scale, 40)])
        for (const room of layout.rooms) {
          for (const arena of room.arenas ?? []) {
            bandSeen += arena.side === 'band' ? 1 : 0
            for (const drawer of room.drawers) {
              assert.equal(boxesOverlap(monsterBox(arena), drawerBox(drawer)), false, `${room.name} 배율 ${scale} 폭 ${width}에서 ${arena.side} 자리와 서랍장이 겹침`)
            }
          }
        }
      }
    }
  }
  assert.ok(bandSeen > 100, '커튼 앞 자리를 거의 확인하지 못함')
})

for (const [width, scale, cols] of [[450, 2, 1], [1400, 2, 2]] as const)
test(`${cols}열에서 전투 자리는 섬, 벽, 다른 장애물과 겹치지 않고 방 안에 있음`, () => {
  const layout = layoutLoft(fourTeams(), width, scale, helpers)
  assert.equal(layout.building.cols, cols)
  assert.ok(layout.arenas.length >= 3)
  const boxes = loftGeometry.obstacles(layout)
  for (const arena of layout.arenas) {
    const room = roomOf(layout, arena)
    assert.ok(arena.x - arena.w / 2 >= room.x && arena.x + arena.w / 2 <= room.x + room.w, '방 밖으로 나감')
    const others = boxes.slice(1).filter((box: number[]) => box.join() !== arenaBox(arena).join())
    for (const box of others) assert.equal(boxesOverlap(arenaBox(arena), box), false, `${box} 장애물과 겹침`)
  }
})

test('전투 자리를 넣어도 걷는 격자의 연결 영역 수가 같음', () => {
  const sets = [fourTeams(), bigAndSmall(), twoBigTeams(), office({ only: [desk('only', 1), desk('only', 2)] })]
  for (const snapshot of sets) {
    for (const scale of [2, 3]) {
      for (let width = 400; width <= 2400; width += 50) {
        const layout = layoutLoft(snapshot, width, scale, helpers)
        assert.equal(walkRegions(layout, true), walkRegions(layout, false), `배율 ${scale} 폭 ${width}에서 전투 자리가 길을 끊음`)
      }
    }
  }
})

/** 실제 사무실 구성: 작은 팀 둘(3명, 1명)이 방 하나를 나눠 씀 */
const realOffice = () => office({ JustApp: [1, 2, 3].map((n) => desk('JustApp', n)), 'home-agent': [desk('home-agent', 1)] })
/** 봇이 아닌 방에서 한 줄 반쪽 섬을 가운데 맞춤한 섬 x */
const centeredX = (room: any) => room.x + Math.floor((room.w - 108) / 2)
/** 섬 장애물 상자 왼쪽 띠 안에서만 걸어 섬 위쪽에서 아래쪽으로 지나갈 수 있는지 */
const passesLeftOf = (layout: any, island: any) => {
  const grid = walkGrid({ w: layout.artW, h: layout.building.h, wall: 4, size: 2, feet: { side: [1, 12, 6, 3], upright: [1, 12, 6, 3] }, blocks: loftGeometry.obstacles(layout) })
  const [left, top, , height] = island.half ? [island.x - 8, island.y - 6, 0, 42] : [island.x - 8, island.y - 10, 0, 18 + 46]
  const inStrip = (c: number) => (c % grid.W) * 2 + 7 <= left && grid.side[c] && grid.upright[c]
  const feetTop = (c: number) => Math.floor(c / grid.W) * 2 + 12
  const seen = new Uint8Array(grid.W * grid.H)
  const stack: number[] = []
  for (let c = 0; c < seen.length; c++) {
    // 섬 장애물 상자 바로 위 띠에서 출발
    if (inStrip(c) && feetTop(c) + 3 <= top && feetTop(c) + 3 > top - 8) {
      seen[c] = 1
      stack.push(c)
    }
  }
  while (stack.length) {
    const c = stack.pop()!
    if (feetTop(c) >= top + height) {
      return true
    }
    const x = c % grid.W
    for (const n of [x > 0 ? c - 1 : -1, x < grid.W - 1 ? c + 1 : -1, c - grid.W, c + grid.W]) {
      if (n >= 0 && n < seen.length && !seen[n] && inStrip(n)) {
        seen[n] = 1
        stack.push(n)
      }
    }
  }
  return false
}

// 실제 구성의 폭, 배율, 늘린 높이별 전투 자리(실측 기대값)
// 배율 2 폭 571: 방 폭 124가 섬(108)과 장애물 여유(좌우 8)로 꽉 차 섬 옆도 커튼 앞도 자리가 없음
// 배율 3 폭 986: 방 폭 146이라 섬을 옮겨도 섬 왼쪽 걷는 틈이 남지 않음. 자연 높이에서도 섬 줄을 몬스터 발 아래로 내려
// 섬 줄 위 커튼 앞, 긴 명패 오른쪽부터 오른쪽 벽까지 한 팀 자리만 남음
for (const [scale, width, extra, expected] of [
  [2, 571, 0, 'none'],
  [2, 760, 0, 'moved'],
  [2, 986, 0, 'centered'],
  [3, 640, 0, 'moved'],
  [3, 700, 0, 'centered'],
  [3, 986, 0, 'band'],
  [3, 986, 40, 'band']
] as const)
test(`실제 구성(작은 팀 둘이 나눠 쓰는 방) 배율 ${scale} 폭 ${width} 늘린 높이 ${extra}의 전투 자리: ${expected}`, () => {
  const layout = tallLoft(realOffice, width, scale, extra)
  const [room] = layout.rooms
  assert.equal(room.name, 'JustApp · home-agent')
  const [first, second] = room.islands
  assert.equal(first.x, second.x, '나눠 쓰는 두 팀의 섬 줄이 어긋남')
  const sides = layout.arenas.map((a: any) => `${a.repo}:${a.side}`)
  if (expected === 'none') {
    assert.deepEqual(sides, [])
    assert.equal(first.x, centeredX(room))
    return
  }
  if (expected === 'band') {
    assert.deepEqual(sides, ['JustApp:band'])
    assert.equal(first.x, centeredX(room), '섬 옆 자리를 못 내면 섬을 옮기지 않음')
    return
  }
  assert.deepEqual(sides, ['JustApp:right', 'home-agent:right'])
  if (expected === 'centered') {
    assert.equal(first.x, centeredX(room), '가운데 맞춤으로 자리가 되면 섬을 옮기지 않음')
    return
  }
  assert.ok(first.x < centeredX(room), '섬 줄을 왼쪽으로 옮기지 않음')
  for (const island of room.islands) assert.ok(passesLeftOf(layout, island), '옮긴 섬 왼쪽으로 지나는 길이 없음')
  const centered = { ...layout, rooms: layout.rooms.map((r: any) => ({ ...r, islands: r.islands.map((i: any) => ({ ...i, x: centeredX(r) })) })) }
  assert.equal(walkRegions(layout, false), walkRegions(centered, false), '섬을 옮기며 걷는 길이 끊김')
  assert.equal(walkRegions(layout, true), walkRegions(layout, false), '전투 자리가 걷는 길을 끊음')
})

test('가운데 맞춤으로 섬 옆 자리가 되면 섬 x는 그대로, 아니면 왼쪽으로만 옮기고 왼쪽 길을 남김', () => {
  let moved = 0
  let kept = 0
  for (const snapshot of [realOffice(), fourTeams(), sharedTeams()]) {
    for (const scale of [2, 3]) {
      for (let width = 400; width <= 2400; width += 10) {
        const layout = layoutLoft(snapshot, width, scale, helpers)
        for (const room of layout.rooms) {
          const centered = centeredX(room)
          const enough = room.x + room.w - 2 - (centered + 108 + 8) >= 34
          for (const island of room.islands) {
            if (enough) {
              kept++
              assert.equal(island.x, centered, `배율 ${scale} 폭 ${width} ${room.name}에서 자리가 되는데 섬을 옮김`)
            } else if (island.x !== centered) {
              moved++
              assert.ok(island.x < centered, `배율 ${scale} 폭 ${width} ${room.name}에서 섬을 오른쪽으로 옮김`)
              assert.ok(room.arenas?.some((a: any) => a.side === 'right'), `배율 ${scale} 폭 ${width} ${room.name}에서 옮겼는데 섬 옆 자리가 없음`)
              assert.ok(passesLeftOf(layout, island), `배율 ${scale} 폭 ${width} ${room.name}에서 옮긴 섬 왼쪽 길이 없음`)
            }
          }
        }
      }
    }
  }
  assert.ok(moved > 20 && kept > 100, `옮긴 섬 ${moved}개, 그대로인 섬 ${kept}개`)
})

test('봇 방의 섬은 옮기지 않음', () => {
  const rel = aBot('Release notes', [botDesk('Release notes', 'web', 1)])
  const width = 760
  const layout = layoutLoft(realOffice(), width, 2, helpers, null, { list: [rel], coordinator: null })
  const botRoom = layout.rooms.find((r: any) => r.bot === rel)
  const team = layout.rooms.find((r: any) => r.name === 'JustApp · home-agent')
  assert.equal(botRoom.w, team.w)
  // 같은 폭의 팀 방은 옮겼고, 봇 방은 머리 책상 폭(20)을 둔 가운데 맞춤 그대로
  assert.ok(team.islands[0].x < centeredX(team))
  assert.equal(botRoom.islands[0].x, botRoom.x + Math.floor((botRoom.w - 108 - 20) / 2) + 20)
  assert.equal(botRoom.arenas, undefined)
})

/** 방 명패 상자(외곽선 1 포함): 첫 줄 방은 창 위(y 2), 그 밖은 커튼 위(방 위쪽 선 위 25) */
const signBox = (room: any) => {
  const width = Math.min(room.w - 10, room.name.length * 4 + 14)
  return [room.x + 3, (room.first ? 2 : room.y - 25) - 1, width + 2, 11]
}
/** Palú가 서는 상자(panel.js paluBox의 옆모습): 냄새 맡는 자리와 앞줄 의자 앞 낮잠 자리 */
const paluBoxes = (layout: any) => [
  ...loftGeometry.sniffSpots(layout),
  ...layout.seats.filter((seat: any) => seat.front).map((seat: any) => loftGeometry.paluDeskSpot(seat))
].map(({ x, y }: any) => [x, y - 1, 18, 10])

test('몬스터 몸과 막대는 섬 그림, 명패, 서랍장, Palú 자리, 다른 전투 자리와 겹치지 않고 커튼 앞 자리는 커튼 높이 안', () => {
  const sets = [fourTeams, sharedTeams, realOffice, bigAndSmall, twoBigTeams, threeTeams, () => office({ only: [desk('only', 1), desk('only', 2)] })]
  const seen = { band: 0, right: 0 }
  for (const snapshot of sets) {
    for (const scale of [2, 3]) {
      for (let width = 340; width <= 2000; width += 20) {
        for (const extra of [0, 30, 60, 120]) {
          const layout = tallLoft(snapshot, width, scale, extra)
          const islands = layout.rooms.flatMap((r: any) => r.islands)
          const drawers = layout.rooms.flatMap((r: any) => r.drawers ?? [])
          const palu = paluBoxes(layout)
          for (const arena of layout.arenas) {
            seen[arena.side as 'band' | 'right']++
            const room = roomOf(layout, arena)
            const where = `배율 ${scale} 폭 ${width} 늘린 높이 ${extra} ${arena.repo}(${arena.side})`
            const box = monsterBox(arena)
            for (const island of islands) assert.equal(boxesOverlap(box, islandPicture(island)), false, `${where}: 섬 그림 ${islandPicture(island)}과 겹침`)
            for (const other of layout.rooms) assert.equal(boxesOverlap(box, signBox(other)), false, `${where}: ${other.name} 명패와 겹침`)
            for (const drawer of drawers) assert.equal(boxesOverlap(box, drawerBox(drawer)), false, `${where}: 서랍장과 겹침`)
            for (const spot of palu) assert.equal(boxesOverlap(monsterBody(arena), spot), false, `${where}: Palú 자리 ${spot}와 겹침`)
            for (const other of layout.arenas) {
              if (other !== arena) {
                assert.equal(boxesOverlap(box, monsterBox(other)), false, `${where}: ${other.repo} 전투 자리와 겹침`)
              }
            }
            if (arena.side === 'band') {
              // 발은 커튼 앞 바닥(방 위쪽 선 아래 13), 막대 배경 위 끝(발 위 32)은 커튼 높이(26) 안
              assert.equal(arena.base, room.y + 13, where)
              assert.ok(arena.base - 32 >= room.y - 26, `${where}: 막대가 커튼 위로 넘음`)
            }
          }
        }
      }
    }
  }
  assert.ok(seen.band > 100 && seen.right > 100, `확인한 커튼 앞 자리 ${seen.band}개, 섬 옆 자리 ${seen.right}개`)
})

// ---- 남는 바닥의 장식 ------------------------------------------------------------------------

/** 사용자 화면 구성: 팀 하나, 직원 셋(반쪽 섬 한 줄) */
const oneHalfTeam = () => office({ JustApp: [1, 2, 3].map((n) => desk('JustApp', n)) })
const decorOf = (layout: any) => [...layout.rooms.flatMap((r: any) => r.decor ?? []), ...(layout.common.decor ?? [])]
const decorSprite = (d: any) => [d.x, d.base - d.h, d.w, d.h]
const withoutDecor = (layout: any) => ({ ...layout, rooms: layout.rooms.map((r: any) => ({ ...r, decor: [] })), common: { ...layout.common, decor: [] } })
/** 장식 그림이 피해야 하는 다른 그림: 섬, 명패, 서랍장, 몬스터와 막대, Palú 자리 */
const pictures = (layout: any) => [
  ...layout.rooms.flatMap((r: any) => r.islands).map(islandPicture),
  ...layout.rooms.map(signBox),
  ...layout.rooms.flatMap((r: any) => r.drawers ?? []).map(drawerBox),
  ...layout.arenas.map(monsterBox),
  ...paluBoxes(layout)
]

test('패널에 남는 높이가 없으면 장식이 없고 휴게 공간 높이와 배치가 그대로', () => {
  for (const snapshot of [oneHalfTeam, realOffice, fourTeams, twoBigTeams]) {
    for (const [width, scale] of [[456, 2.8], [900, 2], [1400, 3]] as const) {
      const natural = layoutLoft(snapshot(), width, scale, helpers)
      const fitted = layoutLoft(snapshot(), width, scale, helpers, natural.artH)
      assert.deepEqual(decorOf(fitted), [])
      assert.deepEqual(decorOf(natural), [])
      assert.equal(fitted.common.h, natural.common.h)
      const plan = (layout: any) => ({
        size: [layout.artW, layout.artH, layout.building, layout.lines],
        rooms: layout.rooms.map((r: any) => [r.x, r.y, r.w, r.h, r.drawers, r.arenas, r.islands.map((i: any) => [i.x, i.y])]),
        seats: layout.seats.map((s: any) => [s.key, s.x, s.y, s.cx, s.stools]),
        common: { ...layout.common, table: layout.common.table.length, sofa: layout.common.sofa.length }
      })
      assert.deepEqual(plan(fitted), plan(natural))
    }
  }
})

test('남는 높이가 64까지는 업무 줄만 늘고, 넘는 만큼의 절반을 80까지 휴게 공간이 받음', () => {
  const natural = layoutLoft(oneHalfTeam(), 456, 2.8, helpers)
  for (const [extra, grow] of [[30, 0], [64, 0], [66, 1], [124, 30], [224, 80], [400, 80]] as const) {
    const layout = tallLoft(oneHalfTeam, 456, 2.8, extra)
    assert.equal(layout.common.h - natural.common.h, grow, `남는 높이 ${extra}`)
    assert.equal(layout.rooms[0].h - natural.rooms[0].h, extra - grow, `남는 높이 ${extra}`)
    assert.equal(layout.common.y + layout.common.h + 6, natural.artH + extra)
  }
})

const spareOf = (room: any) => room.islands.filter((i: any) => i.spare)
const withoutSpare = (layout: any) => ({ ...layout, rooms: layout.rooms.map((r: any) => ({ ...r, islands: r.islands.filter((i: any) => !i.spare) })) })

test('사용자 화면 구성의 세로로 긴 패널은 섬 아래에 같은 모양의 빈 섬을 같은 간격으로 놓고 높이가 늘수록 더 놓음', () => {
  const counts = [0, 124, 270, 400].map((extra) => {
    const layout = tallLoft(oneHalfTeam, 456, 2.8, extra)
    const [room] = layout.rooms
    const [team, ...spare] = room.islands
    assert.equal(team.spare, undefined)
    spare.forEach((island: any, i: number) => {
      assert.equal(island.spare, true)
      assert.equal(island.half, true)
      assert.equal(island.x, team.x)
      assert.equal(island.y, team.y + (i + 1) * 58)
      assert.deepEqual(island.cells, [null, null, null])
    })
    if (extra >= 124) {
      assert.ok(layout.common.decor.length >= 1, `남는 높이 ${extra}: 휴게 공간 장식 없음`)
    }
    return spare.length
  })
  assert.equal(counts[0], 0)
  for (let i = 1; i < counts.length; i++) assert.ok(counts[i] > counts[i - 1], `빈 섬 수 ${counts}`)
})

test('빈 섬 줄은 마지막 팀의 첫 줄 섬 x를 따라 같은 모양으로 마지막 섬 줄 아래에 이어지고 방 아래 커튼 앞에서 끝남', () => {
  let seen = 0
  for (const snapshot of [realOffice, fourTeams, bigAndSmall, twoBigTeams, threeTeams]) {
    for (const [width, scale] of [[456, 2.8], [900, 2], [1400, 3]] as const) {
      for (const extra of [100, 260, 500]) {
        const layout = tallLoft(snapshot, width, scale, extra)
        for (const room of layout.rooms) {
          const spare = spareOf(room)
          const team = room.islands.filter((i: any) => !i.spare)
          if (!spare.length) {
            continue
          }
          seen += spare.length
          const where = `배율 ${scale} 폭 ${width} 늘린 높이 ${extra} ${room.name}`
          const last = team.at(-1)
          const firstRow = team.filter((i: any) => i.y === team[0].y).map((i: any) => i.x)
          const pitch = last.half ? 58 : 80
          for (const island of spare) {
            assert.equal(island.half, last.half, where)
            assert.ok(firstRow.includes(island.x), `${where}: 첫 줄 섬 x를 벗어남`)
            assert.equal((island.y - last.y) % pitch, 0, `${where}: 섬 줄 간격이 다름`)
            assert.ok(island.y > last.y, where)
            assert.ok(island.cells.every((cell: any) => cell === null), `${where}: 빈 섬에 자리`)
            // 섬 그림 아래 끝(다리와 그림자)이 아래 커튼 그림(커튼 줄 위 26) 위
            assert.ok(island.y + (island.half ? 18 : 36) + 16 <= room.y + room.h - 26, `${where}: 아래 커튼 그림과 겹침`)
          }
          assert.equal(spare.length % firstRow.length, 0, `${where}: 빈 섬 줄이 첫 줄과 개수가 다름`)
        }
      }
    }
  }
  assert.ok(seen > 50, `확인한 빈 섬 ${seen}개`)
})

const coordinatorBots = () => ({ list: [aBot('Chief', [], 'working')], coordinator: 'Chief' })

test('빈 섬과 장식은 걷는 길을 끊지 않고 일어서는 자리, 휴식 자리, 다른 장애물, 다른 그림과 겹치지 않음', () => {
  const sets: [() => any, any][] = [
    [oneHalfTeam, null],
    [realOffice, null],
    [fourTeams, null],
    [bigAndSmall, null],
    [threeTeams, null],
    [realOffice, coordinatorBots()],
    [() => office({ a: [desk('a', 1)] }), { list: [aBot('Release notes', [botDesk('Release notes', 'web', 1)]), aBot('Idle')], coordinator: null }]
  ]
  let checked = 0
  for (const [snapshot, bots] of sets) {
    for (const scale of [2, 2.8]) {
      for (let width = 340; width <= 1800; width += 130) {
        for (const extra of [40, 90, 150, 260]) {
          const natural = layoutLoft(snapshot(), width, scale, helpers, null, bots)
          const layout = layoutLoft(snapshot(), width, scale, helpers, natural.artH + extra, bots)
          const where = `배율 ${scale} 폭 ${width} 늘린 높이 ${extra}`
          const decor = decorOf(layout)
          checked += decor.length
          const others = loftGeometry.obstacles(withoutDecor(layout))
          const sprites = pictures(layout)
          decor.forEach((d: any, i: number) => {
            const box = decorSprite(d)
            const foot = (loftGeometry.obstacles(layout) as number[][]).find((b) => b[0] >= d.x && b[0] + b[2] <= d.x + d.w && b[1] + b[3] === d.base)
            assert.ok(foot, `${where}: ${d.kind}의 바닥 장애물 없음`)
            for (const other of others) assert.equal(boxesOverlap(foot!, other), false, `${where}: ${d.kind} ${d.x},${d.base}가 장애물 ${other}와 겹침`)
            for (const picture of sprites) assert.equal(boxesOverlap(box, picture), false, `${where}: ${d.kind} ${d.x},${d.base}가 ${picture}와 겹침`)
            decor.forEach((e: any, j: number) => {
              if (i !== j) {
                assert.equal(boxesOverlap(box, decorSprite(e)), false, `${where}: 장식끼리 겹침`)
              }
            })
          })
          for (const room of layout.rooms) {
            for (const d of room.decor) {
              assert.ok(d.x >= room.x && d.x + d.w <= room.x + room.w, `${where}: ${room.name} 방 밖 장식`)
              assert.ok(d.base - d.h >= room.y - 6, `${where}: ${room.name} 장식이 뒤 커튼 위로 넘음`)
            }
          }
          // 한 열의 좁은 휴게 공간(전화 부스 하나)은 오른쪽 벽 옆 걷는 길을 비워 둠
          if (layout.building.cols === 1 && layout.common.things.filter((t: any) => t.kind === 'booth').length === 1) {
            for (const d of layout.common.decor) assert.ok(d.x + d.w <= layout.building.spineX, `${where}: 휴게 공간 오른쪽 걷는 길에 장식`)
          }
          const blocks = loftGeometry.obstacles(layout)
          const clear = (spot: { x: number; y: number }) => !blocks.some((b: number[]) => overlap(b, feetAt(spot)))
          for (const seat of layout.seats) {
            assert.ok(clear(loftGeometry.homeOf(seat)), `${where}: ${seat.key} 일어서는 자리`)
            for (const stool of seat.stools) assert.ok(clear(loftGeometry.stoolStops(seat, stool).aisle), `${where}: ${seat.key} 보조 의자 통로`)
          }
          const c: any = layout.common
          for (const spot of [...c.spots, ...c.foos]) assert.ok(clear(spot), `${where}: ${spot.kind} 자리가 가구 안`)
          const walk = (l: any) => walkRegions(l, true)
          assert.equal(walk(layout), walk(withoutDecor(layout)), `${where}: 장식이 걷는 길을 끊음`)
          assert.equal(walk(withoutDecor(layout)), walk(withoutSpare(withoutDecor(layout))), `${where}: 빈 섬이 걷는 길을 끊음`)
        }
      }
    }
  }
  assert.ok(checked > 500, `확인한 장식 ${checked}개`)
})
