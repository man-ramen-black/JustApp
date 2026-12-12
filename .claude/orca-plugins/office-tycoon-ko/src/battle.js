// 팀 구역의 Agent Center 전투: 연출 계산과 도트 그리기
//
// Agent Center는 전투를 약 30초마다 몰아서 계산하고 한 대씩의 타격을 보내지 않음
// (agent-center-ko/ui/engine/fight-schedule.js). 그래서 체력 막대는 새 값으로 부드럽게 줄이고,
// 공격 효과는 직업과 공격 속도로 지어낸 일정을 씀.
import { MONSTER_SHAPES, monsterInks, paintGrid, translucentInks } from './battle-art.js'
import { hashText, outlinedAt } from './loft.js'
import { C, glyph } from './sprites.js'

export const CLASS_LABEL = { physical: '전사', magical: '마법사', defense: '수호자', support: '치유사' }
export const HP_EASE_MS = 800
export const KILL_MS = 1000
export const STRIKE_MS = 800
/** 공격 효과 중 직원 자리에서 몬스터까지 날아가는 구간(진행도), 그 뒤는 맞는 구간 */
export const STRIKE_TRAVEL = 0.65
const STRIKE_PERIOD_MS = 2400

/**
 * 머리 위 아랫줄: 몬스터 이름, 보스면 앞에 `보스`
 *
 * 전투 자리 폭이 22\~40 아트 픽셀이라 웨이브와 이름을 한 줄에 두면 이름이 말줄임으로 사라짐. 그래서 웨이브는 윗줄([waveText])로 나눔.
 */
export function headline(game) {
  return `${game.monster?.boss ? '보스 ' : ''}${game.monster?.name ?? ''}`
}

/** 머리 위 윗줄: `웨이브 5`, 전투 중이 아니면 뒤에 상태 글자(`웨이브 5 · 휴식 중`) */
export function waveText(game) {
  const status = statusText(game)
  return status ? `웨이브 ${game.wave} · ${status}` : `웨이브 ${game.wave}`
}

/**
 * 커튼 앞 자리의 머리 위 한 줄: `웨이브 5 · 서리 트롤`, 전투 중이 아니면 이름 대신 상태 글자([waveText])
 *
 * 커튼 앞 자리는 두 줄이 들어갈 높이가 모자라 글자 판이 커튼 위로 넘으므로 한 줄로 합침.
 */
export function bandText(game) {
  return statusText(game) ? waveText(game) : `웨이브 ${game.wave} · ${headline(game)}`
}

/** 전투 중이 아닐 때의 상태 글자, 전투 중이면 null */
export function statusText(game) {
  if (game.party === 'resting') {
    return '휴식 중'
  }
  if (game.party === 'paused') {
    return game.pausedBy === 'blocked' ? '막힘으로 멈춤' : '응답 대기로 멈춤'
  }
  return null
}

const shareOf = (monster) => (monster && monster.maxHp > 0 ? Math.max(0, Math.min(1, monster.hp / monster.maxHp)) : 0)

/** 보간 중인 체력 비율 */
export function shownShare(track, now) {
  if (!track) {
    return 0
  }
  const progress = Math.max(0, Math.min(1, (now - track.at) / HP_EASE_MS))
  return track.from + (track.to - track.from) * progress
}

/**
 * 팀별 전투 상태 기억: 체력 보간 시작점과 처치 시각
 *
 * 처치 판정은 누적 처치 수(kills) 증가. 같은 이름의 몬스터가 연달아 나올 수 있어 이름으로는 못 가림.
 */
export function battleTracker() {
  const teams = new Map()
  return {
    update(repo, game, now) {
      const last = teams.get(repo)
      const share = shareOf(game.monster)
      const killed = Boolean(last && game.kills > last.kills)
      // 처치 없이 몬스터가 바뀐 경우(이름이나 최대 체력이 다름)도 새 몬스터라 보간하지 않음
      const replaced = Boolean(last && (last.monsterName !== game.monster?.name || last.maxHp !== game.monster?.maxHp))
      const hp = !last || killed || replaced || !last.hp
        ? { from: share, to: share, at: now }
        : share === last.hp.to
          ? last.hp
          : { from: shownShare(last.hp, now), to: share, at: now }
      teams.set(repo, { kills: game.kills, monsterName: game.monster?.name, maxHp: game.monster?.maxHp, hp, killedAt: killed ? now : last?.killedAt ?? null })
    },
    hp(repo) {
      return teams.get(repo)?.hp ?? null
    },
    /** 처치 뒤 지난 시간, KILL_MS가 지났거나 처치가 없으면 null */
    killAge(repo, now) {
      const at = teams.get(repo)?.killedAt
      return at === null || at === undefined || now - at >= KILL_MS ? null : now - at
    },
    forget(repos) {
      for (const repo of [...teams.keys()]) {
        if (!repos.has(repo)) {
          teams.delete(repo)
        }
      }
    }
  }
}

/**
 * 지금 보이는 공격 효과 목록
 *
 * 직원마다 STRIKE_PERIOD_MS / attackSpeed 간격으로 STRIKE_MS 동안 효과 하나, 시작 시점은 직원 id(paneKey) 해시로 엇갈림.
 */
export function strikesAt(seats, now, attackSpeed, away) {
  const period = STRIKE_PERIOD_MS / Math.max(0.25, attackSpeed)
  const strikes = []
  for (const seat of seats) {
    const characterClass = seat.staff?.game?.class
    if (!characterClass || away(seat)) {
      continue
    }
    const shifted = now + (hashText(seat.staff.id) % period)
    const phase = shifted % period
    if (phase < STRIKE_MS) {
      strikes.push({ seat, characterClass, progress: phase / STRIKE_MS, cycle: Math.floor(shifted / period) })
    }
  }
  return strikes
}

// ---- 그리기 ---------------------------------------------------------------------------------------

export const SHADOW = 'rgba(20,18,30,0.28)'
const HP_FILL = '#e0505a'
const BOSS_FILL = '#f0b43a'
const STAMINA_FILL = '#4be08f'
const BAR_BACK = '#1d1b26'
const TEXT_SIZE = 9
/** panel.js drawText가 글자 판을 글자 폭보다 넓히는 값(CSS 픽셀) */
const CHIP_PAD = 6

/** 몬스터 그림 한 변(아트 픽셀): 12 × 배율 */
const cellOf = (size) => 12 * size
/** 막대가 몬스터 그림보다 양옆으로 더 나온 폭 합계 */
const BAR_MARGIN = 8
/** 체력 막대 위 끝, 막대 배경은 그보다 1 위에서 시작 */
const barTopOf = (arena, size) => arena.base - cellOf(size) - 7

/**
 * drawLoft에 넘기는 전투 층
 *
 * scene(p): 몬스터를 바닥 장면 정렬에 넣을 항목들, overlay(p): 막대와 공격 효과(장면 위),
 * text(drawText, scale): 머리 위 글자와 처치 글자(CSS 좌표).
 * layout.arenas의 repo로 games(팀 repo → FloorGame)를 찾음.
 */
export function battleLayer({ layout, games, tracker, now, tick, away }) {
  // seat.room.name은 방 이름이 아니라 그 직원 팀의 repo(layoutLoft의 ref)
  // 봇 방은 방 이름이 봇 이름이라 같은 이름의 프로젝트 몬스터와 섞이지 않게 뺌
  const strikesOf = ({ arena, game }) =>
    strikesAt(layout.seats.filter((seat) => seat.room?.name === arena.repo && !seat.room?.bot), now, game.attackSpeed, away)
  const fights = (layout.arenas ?? [])
    .map((arena) => ({ arena, game: games.get(arena.repo) }))
    // idle 방에도 monster 값이 남아 있어 설계대로 idle은 그리지 않음
    .filter(({ game }) => game?.monster && game.party !== 'idle')
    .map((fight) => ({ ...fight, strikes: fight.game.party === 'fighting' ? strikesOf(fight) : [] }))
  // 커튼 앞 자리는 보스도 일반 크기: 두 배 몸과 막대가 커튼(약 26) 위로 넘어 위 방 이름표와 겹침
  const sizeOf = ({ arena, game }) => (game.monster.boss && arena.boss && arena.side !== 'band' ? 2 : 1)
  return {
    scene(p) {
      return fights.map((fight) => ({ base: fight.arena.base, paint: () => drawMonster(p, fight, sizeOf(fight), tick) }))
    },
    overlay(p) {
      for (const fight of fights) {
        drawBars(p, fight, sizeOf(fight), shownShare(tracker.hp(fight.arena.repo), now))
        // 처치 점은 처치 뒤 파티가 쉬거나 멈춰도 처치 글자와 함께 나옴
        const age = tracker.killAge(fight.arena.repo, now)
        if (age !== null) {
          drawKillSparks(p, fight.arena, age / KILL_MS)
        }
        for (const strike of fight.strikes) {
          drawStrike(p, strike, fight, sizeOf(fight))
        }
      }
    },
    text(drawText, scale) {
      for (const fight of fights) {
        const { arena, game } = fight
        // 글자 판(글자 폭 + CHIP_PAD)이 전투 자리 폭 안에 들게 말줄임: 커튼 앞 자리는 명패, 이웃 팀 자리와 겹치지 않음
        const maxWidth = Math.max(0, arena.w * scale - CHIP_PAD)
        // 글자 판 아래 끝(cssY + 크기 / 2 + 1)이 막대 배경 위 끝보다 1 위에 오게
        const lineY = (barTopOf(arena, sizeOf(fight)) - 1) * scale - TEXT_SIZE / 2 - 2
        const waveColor = game.party === 'paused' ? '#f6b23c' : game.party === 'resting' ? '#c9c4d6' : '#f4f1ea'
        if (arena.side === 'band') {
          // 커튼 앞 자리는 두 줄이 들어갈 높이가 없어 웨이브와 이름(또는 상태)을 한 줄로 합침
          drawText(bandText(game), arena.x * scale, lineY, maxWidth, waveColor, { align: 'center', size: TEXT_SIZE, chip: '#23212b' })
        } else {
          drawText(headline(game), arena.x * scale, lineY, maxWidth, '#f4f1ea', { align: 'center', size: TEXT_SIZE, chip: '#23212b' })
          // 웨이브와 상태 글자는 이름 한 줄 위에 따로
          drawText(waveText(game), arena.x * scale, lineY - TEXT_SIZE - 4, maxWidth, waveColor, { align: 'center', size: TEXT_SIZE, chip: '#23212b' })
        }
        const age = tracker.killAge(arena.repo, now)
        if (age !== null) {
          drawText('처치!', arena.x * scale, (arena.base - 14 - (age / KILL_MS) * 6) * scale, maxWidth, '#f0b43a', { align: 'center', size: 10, weight: 800 })
        }
      }
    }
  }
}

/** 몬스터 몸과 그림자, 쉬는 중이면 반투명과 z, 멈춤이면 ! */
function drawMonster(p, { arena, game, strikes }, size, tick) {
  const cell = cellOf(size)
  // 맞는 중: 때린 직원 반대쪽으로 1 밀리고 몸이 하얗게 번쩍임
  const hit = strikes.find((strike) => strike.progress >= STRIKE_TRAVEL)
  const push = hit ? (hit.seat.cx < arena.x ? 1 : -1) : 0
  const x = arena.x - cell / 2 + push
  const bob = game.party === 'fighting' && !hit && tick % 2 === 0 ? 1 : 0
  const y = arena.base - cell - bob
  p(arena.x - cell / 2 + 1, arena.base - 1, cell - 2, 2, SHADOW)
  const inks = monsterInks(game.monster.color)
  const shown = game.party === 'resting' ? translucentInks(inks, 0.5) : hit ? flashInks(inks) : inks
  paintGrid(p, MONSTER_SHAPES[game.monster.shape] ?? MONSTER_SHAPES.blob, shown, x, y, size)
  // 머리 위 표시: 몬스터 머리 오른쪽 위 모서리, 막대 배경 바로 아래라 막대와 글자 판에 겹치지 않고 가장 좁은 전투 자리(22) 폭 안에 듦
  const mark = game.party === 'resting' ? ['z', C.white] : game.party === 'paused' ? ['!', game.pausedBy === 'blocked' ? C.red : C.amber] : null
  if (mark) {
    outlinedAt(p, Math.round(arena.x + cell / 2) - 4, arena.base - cell, (q) => glyph(q, mark[0], 0, 0, mark[1]))
  }
}

function drawBars(p, { arena, game }, size, share) {
  const width = cellOf(size) + BAR_MARGIN
  const left = Math.round(arena.x - width / 2)
  const top = barTopOf(arena, size)
  const stamina = Math.max(0, Math.min(1, game.stamina ?? 0))
  p(left - 1, top - 1, width + 2, 7, BAR_BACK)
  p(left, top, Math.round(width * share), 3, game.monster.boss ? BOSS_FILL : HP_FILL)
  p(left, top + 4, Math.round(width * stamina), 2, STAMINA_FILL)
}

/** 맞는 순간의 몬스터 잉크: 테두리만 두고 몸 전체를 흰색 쪽으로 */
function flashInks(inks) {
  return Object.fromEntries(Object.entries(inks).map(([key, color]) => [key, key === 'o' || key === 'p' ? color : '#fff6e0']))
}

/** 어두운 테두리를 두른 사각형: 밝은 바닥 위에서도 효과가 보이게 */
function framed(p, x, y, w, h, color) {
  p(x - 1, y - 1, w + 2, h + 2, '#23212b')
  p(x, y, w, h, color)
}

/** 직업별 날아가는 모양 */
const PROJECTILES = {
  // 전사: 칼날 파동
  physical: (p, x, y) => {
    framed(p, x - 1, y - 2, 2, 5, '#f4f1ea')
    p(x, y - 1, 1, 3, '#ffffff')
  },
  // 마법사: 꼬리 달린 구슬
  magical: (p, x, y, back) => {
    p(x - back.x * 3, y - back.y * 3, 1, 1, '#c9a6ff')
    framed(p, x - 1, y - 1, 3, 3, '#c9a6ff')
    p(x, y, 1, 1, '#f8d56b')
  },
  // 수호자: 던진 방패
  defense: (p, x, y) => {
    framed(p, x - 2, y - 2, 4, 4, '#7fb2ff')
    p(x - 1, y - 1, 2, 2, '#e8eaf0')
  },
  // 치유사: 빛 화살
  support: (p, x, y) => {
    framed(p, x - 1, y - 1, 2, 2, '#9ff0a8')
  }
}

/** 직업별 맞는 순간 모양(몬스터 가운데 기준) */
const IMPACTS = {
  // 전사: X자 베기
  physical: (p, x, y, reach) => {
    for (let step = -reach; step <= reach; step++) {
      p(x + step, y + step, 1, 1, '#ffffff')
      p(x + step, y - step, 1, 1, '#ffffff')
    }
  },
  // 마법사: 퍼지는 보라 불꽃
  magical: (p, x, y, reach) => {
    for (const [dx, dy] of [[-1, 0], [1, 0], [0, -1], [0, 1], [-1, -1], [1, 1], [-1, 1], [1, -1]]) {
      p(x + dx * reach, y + dy * reach, 2, 2, '#c9a6ff')
    }
  },
  // 수호자: 방패 충격 막대
  defense: (p, x, y, reach) => {
    p(x - reach, y - 1, reach * 2 + 1, 3, '#7fb2ff')
  },
  // 치유사: 초록 반짝임
  support: (p, x, y, reach) => {
    p(x - reach, y, reach * 2 + 1, 1, '#9ff0a8')
    p(x, y - reach, 1, reach * 2 + 1, '#9ff0a8')
  }
}

/**
 * 직업별 공격 효과: 직원 자리에서 몬스터까지 날아가 맞힘
 *
 * 전사 칼날 파동과 X자 베기, 마법사 구슬과 불꽃, 수호자 던진 방패, 치유사 빛 화살.
 * 치유사는 날아가는 동안 자기 자리 위에 + 를 띄움(회복).
 */
function drawStrike(p, strike, { arena }, size) {
  const seat = strike.seat
  const from = { x: seat.cx, y: seat.front ? seat.island.y + seat.row0 + 6 : seat.island.y - 12 }
  const to = { x: arena.x, y: arena.base - 6 * size }
  const characterClass = strike.characterClass
  if (characterClass === 'support' && strike.progress < STRIKE_TRAVEL) {
    const rise = Math.round(strike.progress * 8)
    p(from.x - 1, from.y - 6 - rise, 1, 5, '#6fcf7f')
    p(from.x - 3, from.y - 4 - rise, 5, 1, '#6fcf7f')
  }
  if (strike.progress < STRIKE_TRAVEL) {
    const travel = strike.progress / STRIKE_TRAVEL
    const x = Math.round(from.x + (to.x - from.x) * travel)
    const y = Math.round(from.y + (to.y - from.y) * travel)
    const length = Math.hypot(to.x - from.x, to.y - from.y) || 1
    PROJECTILES[characterClass]?.(p, x, y, { x: Math.round((to.x - from.x) / length), y: Math.round((to.y - from.y) / length) })
    return
  }
  const impact = (strike.progress - STRIKE_TRAVEL) / (1 - STRIKE_TRAVEL)
  IMPACTS[characterClass]?.(p, to.x, to.y, Math.round((2 + impact * 3) * size))
}

function drawKillSparks(p, arena, progress) {
  const spread = Math.round(2 + progress * 8)
  for (const [dx, dy] of [[-1, -1], [1, -1], [-1, 1], [1, 1], [0, -1]]) {
    p(arena.x + dx * spread, arena.base - 6 + dy * spread, 1, 1, '#f0b43a')
  }
}
