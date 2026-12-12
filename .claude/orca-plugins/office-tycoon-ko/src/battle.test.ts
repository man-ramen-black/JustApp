// 전투 그리기와 연출 계산 테스트
import { assert, test } from 'orca/testing'
import { CLASS_ICONS, MONSTER_SHAPES, monsterInks, paintGrid, translucentInks } from './battle-art.js'
import { CLASS_LABEL, HP_EASE_MS, SHADOW, STRIKE_MS, battleLayer, battleTracker, bandText, headline, shownShare, STRIKE_TRAVEL, statusText, strikesAt, waveText } from './battle.js'
import { drawLoft, layoutLoft } from './loft.js'
import { C } from './sprites.js'

const monster = (hp: number, extra: object = {}) => ({ name: '산성 점액', kind: 'common', rank: 'veteran', level: 5, hp, maxHp: 1000, boss: false, shape: 'blob', color: '#a0c030', ...extra })
const game = (hp: number, kills = 7, extra: object = {}) => ({ wave: 5, waveKills: 1, killsToPass: 4, kills, party: 'fighting', pausedBy: null, stamina: 0.5, attackSpeed: 1, monster: monster(hp), ...extra })

test('몬스터 몸체 다섯 가지는 12 × 12', () => {
  assert.deepEqual(Object.keys(MONSTER_SHAPES).sort(), ['blob', 'floating', 'swarm', 'tall', 'wide'])
  for (const rows of Object.values(MONSTER_SHAPES) as string[][]) {
    assert.equal(rows.length, 12)
    for (const row of rows) {
      assert.equal(row.length, 12)
    }
  }
})

test('직업 아이콘 네 가지는 10 × 10', () => {
  assert.deepEqual(Object.keys(CLASS_ICONS).sort(), ['defense', 'magical', 'physical', 'support'])
  for (const icon of Object.values(CLASS_ICONS) as any[]) {
    assert.equal(icon.rows.length, 10)
    for (const row of icon.rows) {
      assert.equal(row.length, 10)
    }
  }
})

test('paintGrid는 점 하나마다 배율 크기 사각형, 빈 칸은 건너뜀', () => {
  const rects: number[][] = []
  paintGrid((x: number, y: number, w: number, h: number) => rects.push([x, y, w, h]), ['a.', '.a'], { a: '#fff' }, 10, 20, 2)
  assert.deepEqual(rects, [[10, 20, 2, 2], [12, 22, 2, 2]])
})

test('몬스터 잉크 색은 Agent Center game.css의 ac-ink 규칙과 같음', () => {
  const inks = monsterInks('#a0c030')
  assert.equal(inks.b, '#a0c030')
  // h: 몸 색 55%와 흰색 45%, s: 몸 색 60%와 검정 40%(color-mix in srgb)
  assert.equal(inks.h, '#cbdc8d')
  assert.equal(inks.s, '#60731d')
  assert.equal(inks.o, '#0b0e13')
  assert.equal(inks.p, '#0b0e13')
  assert.equal(inks.e, '#f4f1e8')
})

test('몬스터 잉크 색: 세 자리 색은 여섯 자리로 펼쳐 섞고, 색이 없거나 5자리 같은 잘못된 길이면 center.ts와 같은 기본 색', () => {
  assert.equal(monsterInks('#fff').h, '#ffffff')
  assert.equal(monsterInks('#fff').s, '#999999')
  assert.equal(monsterInks(undefined as any).b, '#c0504a')
  assert.equal(monsterInks('#12345').b, '#c0504a')
})

test('직업 이름', () => {
  assert.deepEqual(CLASS_LABEL, { physical: '전사', magical: '마법사', defense: '수호자', support: '치유사' })
})

test('머리 위 글자와 상태 글자', () => {
  assert.equal(headline(game(500) as any), '산성 점액')
  assert.equal(headline({ ...game(500), monster: monster(500, { boss: true }) } as any), '보스 산성 점액')
  assert.equal(waveText(game(500) as any), '웨이브 5')
  assert.equal(waveText(game(500, 7, { party: 'resting' }) as any), '웨이브 5 · 휴식 중')
  assert.equal(waveText(game(500, 7, { party: 'paused', pausedBy: 'blocked' }) as any), '웨이브 5 · 막힘으로 멈춤')
  assert.equal(bandText(game(500) as any), '웨이브 5 · 산성 점액')
  assert.equal(bandText({ ...game(500), monster: monster(500, { boss: true }) } as any), '웨이브 5 · 보스 산성 점액')
  assert.equal(bandText(game(500, 7, { party: 'resting' }) as any), '웨이브 5 · 휴식 중')
  assert.equal(statusText(game(500) as any), null)
  assert.equal(statusText(game(500, 7, { party: 'resting' }) as any), '휴식 중')
  assert.equal(statusText(game(500, 7, { party: 'paused', pausedBy: 'waiting' }) as any), '응답 대기로 멈춤')
  assert.equal(statusText(game(500, 7, { party: 'paused', pausedBy: 'blocked' }) as any), '막힘으로 멈춤')
})

test('체력은 HP_EASE_MS 동안 이전 값에서 새 값으로', () => {
  const tracker = battleTracker()
  tracker.update('team', game(1000) as any, 0)
  tracker.update('team', game(500) as any, 1000)
  assert.equal(shownShare(tracker.hp('team'), 1000), 1)
  assert.equal(shownShare(tracker.hp('team'), 1000 + HP_EASE_MS / 2), 0.75)
  assert.equal(shownShare(tracker.hp('team'), 1000 + HP_EASE_MS), 0.5)
})

test('같은 체력이 다시 오면 진행 중인 보간을 처음부터 다시 하지 않음', () => {
  const tracker = battleTracker()
  tracker.update('team', game(1000) as any, 0)
  tracker.update('team', game(500) as any, 1000)
  tracker.update('team', game(500) as any, 1400)
  assert.equal(shownShare(tracker.hp('team'), 1000 + HP_EASE_MS), 0.5)
})

test('maxHp가 0이면 체력 0', () => {
  const tracker = battleTracker()
  tracker.update('team', { ...game(0), monster: { ...monster(0), maxHp: 0 } } as any, 0)
  assert.equal(shownShare(tracker.hp('team'), 0), 0)
})

test('처치 수가 늘면 옛 몬스터 자리에 1초 동안 처치 표시', () => {
  const tracker = battleTracker()
  tracker.update('team', game(100, 7) as any, 0)
  assert.equal(tracker.killAge('team', 0), null)
  tracker.update('team', game(1000, 8) as any, 500)
  assert.equal(tracker.killAge('team', 500), 0)
  assert.equal(tracker.killAge('team', 1400), 900)
  assert.equal(tracker.killAge('team', 1600), null)
})

test('새 몬스터는 보간 없이 바로 가득', () => {
  const tracker = battleTracker()
  tracker.update('team', game(100, 7) as any, 0)
  tracker.update('team', game(1000, 8) as any, 500)
  assert.equal(shownShare(tracker.hp('team'), 500), 1)
})

test('스냅숏에서 빠진 팀의 전투 상태는 잊음', () => {
  const tracker = battleTracker()
  tracker.update('team', game(500) as any, 0)
  tracker.update('other', game(500) as any, 0)
  tracker.forget(new Set(['other']))
  assert.equal(tracker.hp('team'), null)
  assert.notEqual(tracker.hp('other'), null)
})

test('공격 효과: 직업 있는 직원만, 자리를 비운 직원은 빼고, 간격은 2.4초를 공격 속도로 나눔', () => {
  const seat = (id: string, characterClass: string | null) => ({ key: id, staff: { id, game: characterClass ? { class: characterClass, level: 1 } : null } })
  const seats = [seat('a', 'physical'), seat('b', null), seat('c', 'magical')]
  const away = (s: any) => s.key === 'c'
  const all: any[] = []
  for (let now = 0; now < 2400; now += 50) {
    all.push(...strikesAt(seats as any, now, 1, away).map((s: any) => s.seat.key))
  }
  assert.ok(all.includes('a'))
  assert.equal(all.includes('b'), false)
  assert.equal(all.includes('c'), false)
  const cycles = (speed: number) => {
    const seen = new Set<number>()
    for (let now = 0; now < 2400; now += 25) {
      for (const strike of strikesAt(seats as any, now, speed, () => false)) {
        if (strike.seat.key === 'a') {
          seen.add(strike.cycle)
        }
      }
    }
    return seen.size
  }
  // 2.4초 구간: 공격 속도 1이면 1~2번, 2면 2~3번
  assert.ok(cycles(1) >= 1 && cycles(1) <= 2)
  assert.ok(cycles(2) >= 2 && cycles(2) <= 3)
})

test('공격 효과 진행도는 0 이상 1 미만, 길이는 STRIKE_MS', () => {
  const seats = [{ key: 'a', staff: { id: 'a', game: { class: 'support', level: 1 } } }]
  for (let now = 0; now < 5000; now += 37) {
    for (const strike of strikesAt(seats as any, now, 1, () => false)) {
      assert.ok(strike.progress >= 0 && strike.progress < 1)
      assert.equal(strike.characterClass, 'support')
    }
  }
  assert.equal(STRIKE_MS, 800)
})

test('쉬는 몬스터용 반투명 잉크 색', () => {
  assert.deepEqual(translucentInks({ b: '#a0c030', o: '#0b0e13' }, 0.5), { b: 'rgba(160,192,48,0.5)', o: 'rgba(11,14,19,0.5)' })
})

// ---- 전투 그리기 ----------------------------------------------------------------------------------

const recorder = () => {
  const rects: any[] = []
  return { rects, p: (x: number, y: number, w: number, h: number, color: string) => rects.push({ x, y, w, h, c: color }) }
}
const arena = { repo: 'team', roomName: 'team', x: 100, base: 80, w: 30, boss: false, side: 'right' }
const layoutWith = (gameValue: any) => ({ arenas: [arena], seats: [{ key: 's', cx: 60, front: true, row0: 18, island: { y: 50 }, room: { name: 'team' }, staff: { id: 's', game: { class: 'magical', level: 3 } } }], floors: new Map([['team', gameValue]]) })
const layerOf = (gameValue: any, options: any = {}) => {
  const tracker = options.tracker ?? battleTracker()
  if (!options.tracker && gameValue) {
    tracker.update('team', gameValue, 0)
  }
  return battleLayer({ layout: options.layout ?? layoutWith(gameValue), games: new Map(gameValue ? [['team', gameValue]] : []), tracker, now: options.now ?? 0, tick: 0, away: options.away ?? (() => false) })
}
const paintAll = (layer: any) => {
  const { rects, p } = recorder()
  for (const item of layer.scene(p)) {
    item.paint()
  }
  layer.overlay(p)
  return rects
}
const textsOf = (layer: any, scale = 3) => {
  const calls: any[] = []
  layer.text((...args: any[]) => calls.push(args), scale)
  return calls
}

test('전투 중 팀은 몬스터, 체력·기력 막대를 전투 자리 안에 그림', () => {
  // 공격 효과(자리에서 날아오므로 전투 자리 밖)를 빼려고 모든 직원을 자리 비움으로
  const rects = paintAll(layerOf(game(500), { away: () => true }))
  assert.ok(rects.length > 0)
  for (const r of rects) {
    assert.ok(r.x >= arena.x - 20 && r.x + r.w <= arena.x + 20, `x ${r.x}`)
    assert.ok(r.y + r.h <= arena.base + 1, `y ${r.y}`)
  }
  // 몬스터 몸 색과 체력 막대(절반)
  assert.ok(rects.some((r: any) => r.c === '#a0c030'))
  const hpBar = rects.find((r: any) => r.c === '#e0505a')
  assert.equal(hpBar.w, 10)
})

test('전투 중이면 어느 시점엔가 공격 효과를 그림', () => {
  const tracker = battleTracker()
  tracker.update('team', game(500) as any, 0)
  const counts = new Set<number>()
  for (let now = 0; now < 2400; now += 50) {
    const { rects, p } = recorder()
    layerOf(game(500), { tracker, now }).overlay(p)
    counts.add(rects.length)
  }
  assert.ok(counts.size > 1)
})

test('쉬는 중에는 공격 효과 없음', () => {
  const resting = game(500, 7, { party: 'resting' })
  const tracker = battleTracker()
  tracker.update('team', resting as any, 0)
  const counts = new Set<number>()
  for (let now = 0; now < 2400; now += 50) {
    const { rects, p } = recorder()
    layerOf(resting, { tracker, now }).overlay(p)
    counts.add(rects.length)
  }
  assert.equal(counts.size, 1)
})

test('idle 팀은 monster 값이 있어도 그리지 않음', () => {
  const layer = layerOf(game(500, 7, { party: 'idle' }))
  assert.equal(paintAll(layer).length, 0)
  assert.equal(textsOf(layer).length, 0)
})

test('게임 정보 없는 팀은 아무것도 그리지 않음', () => {
  const layer = layerOf(null)
  assert.equal(paintAll(layer).length, 0)
  assert.equal(textsOf(layer).length, 0)
})

test('보스는 두 배 크기, 자리가 좁으면 일반 크기', () => {
  const bossGame = { ...game(500), monster: monster(500, { boss: true }) }
  const widths = (boss: boolean) => {
    const layer = layerOf(bossGame, { layout: { ...layoutWith(bossGame), arenas: [{ ...arena, boss }] } })
    const { rects, p } = recorder()
    for (const item of layer.scene(p)) {
      item.paint()
    }
    return Math.max(...rects.filter((r: any) => r.c !== SHADOW).map((r: any) => r.w))
  }
  assert.equal(widths(true), 2)
  assert.equal(widths(false), 1)
})

test('쉬는 몬스터는 반투명으로 그리고 머리 위에 z', () => {
  const rects = paintAll(layerOf(game(500, 7, { party: 'resting' }), { away: () => true }))
  assert.ok(rects.some((r: any) => r.c === 'rgba(160,192,48,0.5)'))
  assert.equal(rects.some((r: any) => r.c === '#a0c030'), false)
  assert.ok(rects.some((r: any) => r.c === C.white))
})

test('멈춘 몬스터는 머리 위에 !, 응답 대기는 주황, 막힘은 빨강', () => {
  const waiting = paintAll(layerOf(game(500, 7, { party: 'paused', pausedBy: 'waiting' })))
  assert.ok(waiting.some((r: any) => r.c === C.amber))
  const blocked = paintAll(layerOf(game(500, 7, { party: 'paused', pausedBy: 'blocked' })))
  assert.ok(blocked.some((r: any) => r.c === C.red))
  const fighting = paintAll(layerOf(game(500), { away: () => true }))
  assert.equal(fighting.some((r: any) => r.c === C.amber || r.c === C.red || r.c === C.white), false)
})

test('머리 위 이름 줄은 막대 위, 웨이브와 상태 글자는 그 위 줄', () => {
  const scale = 3
  const fighting = textsOf(layerOf(game(500)), scale)
  assert.deepEqual(fighting.map((call) => call[0]), ['산성 점액', '웨이브 5'])
  const [, cssX, cssY, , , options] = fighting[0]
  assert.equal(cssX, arena.x * scale)
  // 글자 판 아래 끝(drawText: cssY + size / 2 + 1)이 막대 배경 위 끝(base - 12 - 8)보다 위
  assert.ok(cssY + options.size / 2 + 1 <= (arena.base - 12 - 8) * scale)
  const resting = textsOf(layerOf(game(500, 7, { party: 'resting' })), scale)
  assert.deepEqual(resting.map((call) => call[0]), ['산성 점액', '웨이브 5 · 휴식 중'])
  assert.ok(resting[1][2] < resting[0][2])
})

test('처치 뒤 1초 동안 처치! 글자', () => {
  const tracker = battleTracker()
  tracker.update('team', game(100, 7) as any, 0)
  tracker.update('team', game(1000, 8) as any, 500)
  const texts = (now: number) => textsOf(layerOf(game(1000, 8), { tracker, now })).map((call) => call[0])
  assert.ok(texts(600).includes('처치!'))
  assert.equal(texts(1600).includes('처치!'), false)
})

// ---- drawLoft 연결 ---------------------------------------------------------------------------------

const loftHelpers = {
  families: (desks: any[]) => desks.map((d) => [d]),
  familySeats: (family: any[]) => family.flatMap((desk) => desk.staff.map((staff: any) => ({ desk, staff }))),
  activeSpecialists: () => []
}
const teamDesks = (repo: string, count: number, characterClass = 'magical') =>
  Array.from({ length: count }, (_, index) => ({
    id: `${repo}-${index + 1}`,
    name: `${repo}-${index + 1}`,
    label: `${repo}-${index + 1}`,
    parentId: null,
    staff: [{ id: `${repo}-agent-${index + 1}`, state: 'working', specialists: [], game: { class: characterClass, level: 7 } }]
  }))
const officeOf = (teams: Record<string, number>, gameValue: any, characterClass = 'magical') => ({
  at: 0,
  error: null,
  floors: Object.entries(teams).map(([repo, count]) => ({ repo, desks: teamDesks(repo, count, characterClass), game: gameValue }))
})

/** 가짜 캔버스로 drawLoft를 돌려 칠한 색과 drawText 호출을 기록 */
function drawFrame(layout: any, gameValue: any) {
  const g = globalThis as any
  const offscreen = g.OffscreenCanvas
  const anything = () => new Proxy({} as any, { get: (target, key) => (key in target ? target[key] : () => {}) })
  g.OffscreenCanvas = class {
    width: number
    height: number
    constructor(width: number, height: number) {
      this.width = width
      this.height = height
    }
    getContext() {
      return anything()
    }
  }
  try {
    const games = new Map(layout.arenas.map((arena: any) => [arena.repo, gameValue]))
    const tracker = battleTracker()
    for (const repo of games.keys()) {
      tracker.update(repo as string, gameValue, 0)
    }
    const fills: string[] = []
    const ctx: any = anything()
    ctx.fillRect = () => fills.push(ctx.fillStyle)
    const texts: any[] = []
    drawLoft(ctx, layout, {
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
    return { fills, texts }
  } finally {
    g.OffscreenCanvas = offscreen
  }
}

/**
 * drawText 호출이 차지할 수 있는 가장 큰 상자(CSS 픽셀)
 *
 * panel.js drawText 기준: 글자는 maxW까지 말줄임, 글자 판은 글자 폭 + 6, 높이는 cssY - size / 2 - 2부터 size + 3.
 */
function textBox([, cssX, cssY, maxW, , options = {}]: any[]) {
  const size = options.size ?? 12
  const width = maxW + (options.chip ? 6 : 0)
  const left = options.align === 'center' ? cssX - width / 2 : cssX - (options.chip ? 3 : 0)
  return [left, cssY - size / 2 - 2, width, size + 3]
}
const overlapping = (a: number[], b: number[]) => a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]

test('drawLoft는 전투 층의 몬스터, 막대, 글자와 이름표 직업 아이콘을 그림', () => {
  const fight = game(500)
  const layout = layoutLoft(officeOf({ team: 2 }, fight), 900, 3, loftHelpers)
  assert.ok(layout.arenas.some((a: any) => a.repo === 'team'))
  const { fills, texts } = drawFrame(layout, fight)
  // 그 순간 맞는 중이면 몸이 번쩍임 색
  assert.ok(fills.includes('#a0c030') || fills.includes('#fff6e0'), '몬스터 몸')
  assert.ok(fills.includes('#e0505a'), '체력 막대')
  // 커튼 앞 자리는 웨이브와 이름을 한 줄로, 바닥 자리는 두 줄로 그림
  if (layout.arenas.find((a: any) => a.repo === 'team').side === 'band') {
    assert.ok(texts.some((call) => call[0] === '웨이브 5 · 산성 점액'))
  } else {
    assert.ok(texts.some((call) => call[0] === '산성 점액'))
    assert.ok(texts.some((call) => call[0] === '웨이브 5'))
  }
  const plates = texts.filter((call) => call[0] === 'team-1' || call[0] === 'team-2')
  assert.equal(plates.length, 2)
  for (const call of plates) {
    assert.equal(call[5].icon, CLASS_ICONS.magical)
  }
})

test('전투 글자 상자는 자기 전투 자리 폭 안이고 방 명패, 다른 글자와 겹치지 않음', () => {
  // 바닥 자리는 이름 줄과 웨이브 줄 두 줄, 커튼 앞 자리는 한 줄, 보스는 자리가 넓어도 커튼 앞에서는 일반 크기
  const restingGames = [game(500, 7, { party: 'resting' }), game(500, 7, { party: 'resting', monster: monster(500, { boss: true }) }), game(500), game(500, 7, { monster: monster(500, { boss: true }) })]
  const sets = [{ a: 1, b: 1 }, { alpha: 2, beta: 1, gamma: 1, delta: 1 }, { only: 2 }, { big: 7, small: 1 }, { x: 4, y: 2 }]
  const sides = new Set<string>()
  for (const resting of restingGames) {
    const battleLines = new Set([headline(resting as any), waveText(resting as any), bandText(resting as any)])
    for (const teams of sets) {
      for (const scale of [2, 3]) {
        for (let width = 400; width <= 2000; width += 100) {
          const layout = layoutLoft(officeOf(teams, resting), width, scale, loftHelpers)
          const { texts } = drawFrame(layout, resting)
          const battle = texts.filter((call) => battleLines.has(call[0]))
          // 호출 하나마다 그 호출을 그린 전투 자리: 커튼 앞 자리는 한 줄, 바닥 자리는 두 줄
          const owners = layout.arenas.flatMap((each: any) => (each.side === 'band' ? [each] : [each, each]))
          assert.equal(battle.length, owners.length)
          const others = texts.filter((call) => !battleLines.has(call[0]))
          battle.forEach((call, index) => {
            const arena = owners[index]
            sides.add(arena.side)
            const box = textBox(call)
            const where = `${Object.keys(teams).join(',')} 배율 ${scale} 폭 ${width} ${arena.repo}(${arena.side}) "${call[0]}"`
            assert.ok(box[0] >= (arena.x - arena.w / 2) * scale - 0.5 * scale && box[0] + box[2] <= (arena.x + arena.w / 2) * scale + 0.5 * scale, `${where}: 전투 자리 폭 밖`)
            for (const other of others) {
              assert.equal(overlapping(box, textBox(other)), false, `${where}: "${other[0]}" 글자와 겹침`)
            }
            battle.forEach((another, anotherIndex) => {
              if (owners[anotherIndex] !== owners[index]) {
                assert.equal(overlapping(box, textBox(another)), false, `${where}: 다른 팀 전투 글자와 겹침`)
              }
            })
          })
        }
      }
    }
  }
  assert.ok(sides.has('band') && sides.has('right'), `확인한 자리 종류 ${[...sides]}`)
})

// ---- 설계 검토 보강 ---------------------------------------------------------------------------------

/** layoutLoft 결과로 만든 전투 층(모든 팀이 같은 게임 정보) */
function layerOfLayout(layout: any, gameValue: any, now: number, tracker = battleTracker()) {
  const games = new Map(layout.arenas.map((each: any) => [each.repo, gameValue]))
  for (const repo of games.keys()) {
    tracker.update(repo as string, gameValue, 0)
  }
  return battleLayer({ layout, games, tracker, now, tick: 0, away: () => false })
}

test('커튼 앞 자리의 보스도 일반 크기라 몸이 방 위쪽 커튼 아래에 머묾', () => {
  const bossGame = game(500, 7, { monster: monster(500, { boss: true }) })
  const wideBand = { ...arena, side: 'band', boss: true }
  const layer = layerOf(bossGame, { layout: { ...layoutWith(bossGame), arenas: [wideBand] } })
  const { rects, p } = recorder()
  for (const item of layer.scene(p)) {
    item.paint()
  }
  assert.equal(Math.max(...rects.filter((r: any) => r.c !== SHADOW).map((r: any) => r.w)), 1)
})

test('모든 직업의 공격은 직원 자리에서 몬스터 쪽으로 날아가 몬스터 위에서 맞음', () => {
  const fight = game(500)
  for (const characterClass of ['physical', 'magical', 'defense', 'support']) {
    const layout = { ...layoutWith(fight), seats: [{ ...layoutWith(fight).seats[0], staff: { id: 's', game: { class: characterClass, level: 3 } } }] }
    const tracker = battleTracker()
    tracker.update('team', fight as any, 0)
    // 직원 자리(cx 60)와 몬스터(arena.x 100) 사이를 지나는 효과의 가로 위치를 시간순으로 모음
    const middle: number[] = []
    let hitOnMonster = false
    for (let now = 0; now < 2400; now += 10) {
      const strike = strikesAt(layout.seats as any, now, 1, () => false)[0]
      if (!strike) {
        continue
      }
      const { rects, p } = recorder()
      battleLayer({ layout, games: new Map([['team', fight]]), tracker, now, tick: 0, away: () => false }).overlay(p)
      const effects = rects.filter((r: any) => !['#1d1b26', '#e0505a', '#4be08f', '#23212b'].includes(r.c))
      if (strike.progress < STRIKE_TRAVEL) {
        middle.push(Math.max(...effects.map((r: any) => r.x)))
      } else {
        hitOnMonster ||= effects.some((r: any) => Math.abs(r.x - arena.x) <= 8 && r.y <= arena.base && r.y >= arena.base - 14)
      }
    }
    assert.ok(middle.length > 2, characterClass)
    assert.ok(middle[middle.length - 1] - middle[0] >= 25, `${characterClass}: 몬스터 쪽으로 날아가지 않음 ${middle}`)
    assert.ok(hitOnMonster, `${characterClass}: 몬스터 위에서 맞지 않음`)
  }
})

test('맞는 순간 몬스터 몸이 하얗게 번쩍이고 때린 쪽 반대로 밀림', () => {
  const fight = game(500)
  const tracker = battleTracker()
  tracker.update('team', fight as any, 0)
  const layout = layoutWith(fight)
  const bodyAt = (now: number) => {
    const { rects, p } = recorder()
    for (const item of battleLayer({ layout, games: new Map([['team', fight]]), tracker, now, tick: 1, away: () => false }).scene(p)) {
      item.paint()
    }
    return rects.filter((r: any) => r.c !== SHADOW)
  }
  let flashed = 0
  let calm = 0
  for (let now = 0; now < 2400; now += 10) {
    const strike = strikesAt(layout.seats as any, now, 1, () => false)[0]
    const body = bodyAt(now)
    const left = Math.min(...body.map((r: any) => r.x))
    if (strike && strike.progress >= STRIKE_TRAVEL) {
      assert.ok(body.some((r: any) => r.c === '#fff6e0'), '번쩍임 없음')
      // 직원(cx 60)이 왼쪽이라 오른쪽으로 1 밀림
      assert.equal(left, arena.x - 6 + 1)
      flashed++
    } else {
      assert.equal(body.some((r: any) => r.c === '#fff6e0'), false)
      calm++
    }
  }
  assert.ok(flashed > 0 && calm > 0)
})

test('처치 뒤 파티가 쉬는 중으로 바뀌어도 처치 점은 나옴', () => {
  const tracker = battleTracker()
  tracker.update('team', game(100, 7) as any, 0)
  const resting = game(1000, 8, { party: 'resting' })
  tracker.update('team', resting as any, 500)
  const sparks = (now: number) => {
    const { rects, p } = recorder()
    layerOf(resting, { tracker, now }).overlay(p)
    return rects.filter((r: any) => r.c === '#f0b43a')
  }
  assert.equal(sparks(600).length, 5)
  assert.equal(sparks(1600).length, 0)
})

test('처치 없이 몬스터 이름이나 최대 체력이 바뀌면 체력 막대를 보간 없이 새 값으로', () => {
  for (const next of [{ name: '다른 몬스터' }, { maxHp: 2000 }]) {
    const tracker = battleTracker()
    tracker.update('team', game(100, 7) as any, 0)
    tracker.update('team', { ...game(1000, 7), monster: monster(1000, { ...next, maxHp: (next as any).maxHp ?? 1000 }) } as any, 500)
    assert.equal(shownShare(tracker.hp('team'), 500), (next as any).maxHp ? 0.5 : 1, JSON.stringify(next))
    assert.equal(tracker.killAge('team', 500), null)
  }
})

test('봇 방 직원은 이름이 같은 프로젝트 몬스터를 공격하지 않음', () => {
  const seat = { key: 's', cx: 60, front: true, row0: 18, island: { y: 50 }, room: { name: 'team', bot: { name: 'team' } }, staff: { id: 's', game: { class: 'magical', level: 3 } } }
  const fight = game(500)
  const tracker = battleTracker()
  tracker.update('team', fight as any, 0)
  for (let now = 0; now < 2400; now += 50) {
    const { rects, p } = recorder()
    layerOf(fight, { tracker, now, layout: { ...layoutWith(fight), seats: [seat] } }).overlay(p)
    assert.equal(rects.some((r: any) => r.c === '#c9a6ff'), false, `now ${now}`)
  }
})

const CURTAIN_HEIGHT = 26

test('커튼 앞 자리 글자 판은 한 줄이고 위 끝이 방 위쪽 커튼 위 끝 아래에 머묾', () => {
  const battleGames = [game(500), game(500, 7, { party: 'resting' }), game(500, 7, { party: 'paused', pausedBy: 'blocked' }), game(500, 7, { monster: monster(500, { boss: true }) })]
  let checked = 0
  for (const fight of battleGames) {
    for (const teams of [{ a: 1, b: 1 }, { alpha: 2, beta: 1, gamma: 1, delta: 1 }, { only: 2 }, { big: 7, small: 1 }, { x: 4, y: 2 }]) {
      for (const scale of [2, 3]) {
        for (let width = 400; width <= 2000; width += 100) {
          const layout = layoutLoft(officeOf(teams, fight), width, scale, loftHelpers)
          const { texts } = drawFrame(layout, fight)
          const lines = new Set([headline(fight as any), waveText(fight as any), bandText(fight as any)])
          const battle = texts.filter((call) => lines.has(call[0]))
          const owners = layout.arenas.flatMap((each: any) => (each.side === 'band' ? [each] : [each, each]))
          battle.forEach((call, index) => {
            const arena = owners[index]
            if (arena.side !== 'band') {
              return
            }
            const room = layout.rooms.find((each: any) => each.name === arena.roomName)
            assert.ok(textBox(call)[1] >= (room.y - CURTAIN_HEIGHT) * scale, `배율 ${scale} 폭 ${width} ${arena.repo}: 글자 판이 커튼 위로 넘음`)
            checked++
          })
        }
      }
    }
  }
  assert.ok(checked > 0)
})

test('공격 효과와 처치 점은 자기 방 밖으로 나가지 않음', () => {
  const fight = game(500)
  for (const characterClass of ['physical', 'magical', 'defense', 'support']) {
    for (const [teams, scale, width] of [[{ a: 1, b: 1 }, 2, 350], [{ alpha: 2, beta: 1, gamma: 1, delta: 1 }, 2, 400], [{ only: 2 }, 3, 900], [{ big: 7, small: 1 }, 2, 600]] as const) {
      const layout = layoutLoft(officeOf(teams, fight, characterClass), width, scale, loftHelpers)
      const tracker = battleTracker()
      for (let now = 0; now < 2400; now += 25) {
        const { rects, p } = recorder()
        layerOfLayout(layout, fight, now, tracker).overlay(p)
        // 커튼 앞 자리는 방 위쪽 선 위 커튼(약 26) 앞에 서므로 방 상자를 그만큼 위로 넓혀 봄
        for (const rect of rects) {
          const room = layout.rooms.find((each: any) => rect.x >= each.x && rect.x + rect.w <= each.x + each.w && rect.y >= each.y - CURTAIN_HEIGHT && rect.y + rect.h <= each.y + each.h)
          assert.ok(room, `${characterClass} ${Object.keys(teams)} 폭 ${width}: (${rect.x}, ${rect.y}, ${rect.w}, ${rect.h})가 방 밖`)
        }
      }
    }
  }
})

test('z와 !는 몬스터 머리 위쪽 모서리에 막대 배경, 글자 판과 겹치지 않고 전투 자리 폭 안에 붙음', () => {
  const scale = 3
  const cases: [any, string][] = [[game(500, 7, { party: 'resting' }), C.white], [game(500, 7, { party: 'paused', pausedBy: 'waiting' }), C.amber], [game(500, 7, { party: 'paused', pausedBy: 'blocked' }), C.red]]
  for (const bossArena of [false, true]) {
    for (const [gameValue, color] of cases) {
      const bossGame = { ...gameValue, monster: monster(500, { boss: bossArena }) }
      // 가장 좁은 전투 자리(ARENA_MIN 22, 보스는 ARENA_BOSS 38)에서도 표시가 자리 폭 안에 들어야 함
      const slot = { ...arena, boss: bossArena, side: 'right', w: bossArena ? 38 : 22 }
      const layout = { ...layoutWith(bossGame), arenas: [slot] }
      const layer = layerOf(bossGame, { layout, away: () => true })
      const rects = paintAll(layer)
      const mark = rects.filter((r: any) => r.c === color)
      assert.ok(mark.length > 0)
      const left = Math.min(...mark.map((r: any) => r.x)) - 1
      const top = Math.min(...mark.map((r: any) => r.y)) - 1
      const box = [left, top, Math.max(...mark.map((r: any) => r.x + r.w)) + 1 - left, Math.max(...mark.map((r: any) => r.y + r.h)) + 1 - top]
      const bar = rects.find((r: any) => r.c === '#1d1b26' && r.h === 7)
      assert.equal(overlapping(box, [bar.x, bar.y, bar.w, bar.h]), false, '막대 배경과 겹침')
      const cell = bossArena ? 24 : 12
      assert.ok(box[1] + box[3] <= arena.base - cell / 2, '몬스터 위쪽 절반이 아님')
      for (const call of textsOf(layer, scale)) {
        assert.equal(overlapping(box.map((value) => value * scale), textBox(call)), false, `"${call[0]}" 글자 판과 겹침`)
      }
      assert.ok(box[0] >= slot.x - slot.w / 2 && box[0] + box[2] <= slot.x + slot.w / 2, `표시가 자리 폭 밖: ${box}`)
    }
  }
})
