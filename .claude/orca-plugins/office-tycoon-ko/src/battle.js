// 팀 구역의 Agent Center 전투: 연출 계산과 도트 그리기
//
// Agent Center는 전투를 약 30초마다 몰아서 계산하고 한 대씩의 타격을 보내지 않음
// (agent-center-ko/ui/engine/fight-schedule.js). 그래서 체력 막대는 새 값으로 부드럽게 줄이고,
// 공격 효과는 직업과 공격 속도로 지어낸 일정을 씀.
import { MONSTER_SHAPES, doubledRows, monsterInks, outsideRing, paintGrid, translucentInks } from './battle-art.js'
import { hashText, outlinedAt } from './loft.js'
import { composeLook } from './monster-art/monster-compose.js'
import { MONSTER_GRID, MONSTER_VIEW_BOX } from './monster-art/monster-rigs.js'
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
 * 전투 자리 폭이 34\~48 아트 픽셀이라 웨이브와 이름을 한 줄에 두면 이름이 말줄임으로 사라짐. 그래서 웨이브는 윗줄([waveText])로 나눔.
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

/**
 * 몬스터 그림 한 변(아트 픽셀): Agent Center 조립 격자 24, 보스도 같은 크기
 *
 * loft.js의 전투 자리 폭(ARENA_MIN)과 커튼 앞 자리 발 위치(bandBase)가 이 크기와 막대 폭에 맞춰져 있음.
 */
export const MONSTER_SIZE = MONSTER_GRID
/** 조립 그림에서 몬스터 네모로 보이는 범위(monster-rigs.js MONSTER_VIEW_BOX): 왼쪽 1, 위 2, 폭과 높이 22 */
const [VIEW_X, VIEW_Y, VIEW_W, VIEW_H] = MONSTER_VIEW_BOX.split(' ').map(Number)
/** 막대가 몬스터 그림보다 양옆으로 더 나온 폭 합계 */
const BAR_MARGIN = 8
/** 체력 막대 위 끝, 막대 배경은 그보다 1 위에서 시작 */
const barTopOf = (arena) => arena.base - MONSTER_SIZE - 7
/** 머리 위 아랫줄 글자 가운데(CSS 픽셀): 글자 판 아래 끝(cssY + 크기 / 2 + 1)이 막대 배경 위 끝보다 1 위 */
const lineYOf = (arena, scale) => (barTopOf(arena) - 1) * scale - TEXT_SIZE / 2 - 2
/** 바닥 자리 윗줄(웨이브와 상태 글자)은 아랫줄보다 이만큼 위(CSS 픽셀) */
const LINE_STEP = TEXT_SIZE + 4

/**
 * 게임 소식 자리(CSS 픽셀): 가운데 x, 소식 줄을 쌓기 시작하는 아래 끝 bottom, 글자 최대 폭 maxWidth
 *
 * 머리 위 글자 판 맨 윗줄(커튼 앞 자리는 한 줄, 바닥 자리는 웨이브 줄)의 위 끝보다 1 위에서 위로 쌓음.
 * 폭은 머리 위 글자와 같이 전투 자리 폭 안.
 */
export function newsAnchor(arena, scale) {
  const topLine = arena.side === 'band' ? lineYOf(arena, scale) : lineYOf(arena, scale) - LINE_STEP
  return { x: arena.x * scale, bottom: topLine - TEXT_SIZE / 2 - 2 - 1, maxWidth: Math.max(0, arena.w * scale - CHIP_PAD) }
}

/**
 * 몬스터 그림 격자의 왼쪽 위
 *
 * viewBox 범위의 아래 가운데가 발밑(arena.x, base)에 오게 격자를 놓음. viewBox 밖(뿔, 무기, 왕관)도 Agent Center처럼 그대로 그림.
 * 12 × 12 모양을 두 배로 늘린 대체 그림도 같은 24 격자라 같은 자리.
 */
const artOrigin = (arena) => ({ x: arena.x - VIEW_W / 2 - VIEW_X, y: arena.base - VIEW_H - VIEW_Y })

/** affix별 빛 색(agent-center-ko/ui/game.css의 --ac-foe-glow) */
export const AFFIX_GLOW = { regenerating: '#6fe07a', enraged: '#ff5a4a', thorny: '#c8d84a', swift: '#5ad8f5', armored: '#c9d3e3', ethereal: '#b98bff' }
/** affix 없는 elite의 빛 색 */
const ELITE_GLOW = '#b98bff'
/** rank별 몸 바깥 테두리 색(elite는 affix 색), legendary는 flash와 번갈아 번쩍임 */
export const RANK_GLOW = { veteran: '#bcb8ae', champion: '#ffd75e', boss: '#e0362c', legendary: '#ffd75e', flash: '#fff3c4' }
/** legendary가 한 색을 유지하는 tick 수(tick은 panel.js FRAME_MS 125ms마다 1) */
const LEGENDARY_FLASH_TICKS = 4

/** rank 빛 색, normal이거나 rank를 모르면 null */
export function rankGlow(monster, tick) {
  const rank = monster.rank ?? (monster.boss ? 'boss' : null)
  if (rank === 'elite') {
    return AFFIX_GLOW[monster.affix] ?? ELITE_GLOW
  }
  if (rank === 'legendary') {
    return Math.floor(tick / LEGENDARY_FLASH_TICKS) % 2 === 0 ? RANK_GLOW.legendary : RANK_GLOW.flash
  }
  return rank === 'veteran' || rank === 'champion' || rank === 'boss' ? RANK_GLOW[rank] : null
}

/** 조립 그림 캐시 상한: 넘으면 비우고 다시 채움(팀 수만큼만 쓰여 거의 넘지 않음) */
const ART_CACHE_LIMIT = 64
const artCache = new Map()

/**
 * 몬스터 그림: `{ rows: 24줄 × 24글자, fills: 잉크 → 색, ring: 몸 바깥 1픽셀 테두리 칸 [x, y] }`
 *
 * look이 있으면 Agent Center 조립기(composeLook) 그림, 없거나 조립하지 못하거나 조립기가 던지면 12 × 12 모양(MONSTER_SHAPES)을 두 배로.
 * look 문자열(없으면 모양과 색)을 키로 캐시해 매 프레임 다시 조립하지 않음. 던진 look도 대체 그림으로 캐시해 다시 조립하지 않음.
 */
export function monsterArt(monster) {
  const key = monster.look ? `look:${JSON.stringify(monster.look)}` : `shape:${monster.shape}|${monster.color}`
  const cached = artCache.get(key)
  if (cached) {
    return cached
  }
  const drawing = monster.look ? composedOrNull(monster.look) : null
  const rows = drawing?.rows ?? doubledRows(MONSTER_SHAPES[monster.shape] ?? MONSTER_SHAPES.blob)
  const art = { rows, fills: drawing?.fills ?? monsterInks(monster.color), ring: outsideRing(rows) }
  if (artCache.size >= ART_CACHE_LIMIT) {
    artCache.clear()
  }
  artCache.set(key, art)
  return art
}

/** 조립 그림, 조립기가 던지면(look 부품 모양이 이상함) null이라 대체 그림을 씀 */
function composedOrNull(look) {
  try {
    return composeLook(look)
  } catch {
    return null
  }
}

/** 그리는 팀 전투: 게임 정보가 있고 idle이 아닌 전투 자리 */
const fightsOf = (layout, games) =>
  (layout.arenas ?? [])
    .map((arena) => ({ arena, game: games.get(arena.repo) }))
    // idle 방에도 monster 값이 남아 있어 설계대로 idle은 그리지 않음
    .filter(({ game }) => game?.monster && game.party !== 'idle')

/**
 * 그려지는 몬스터 몸 상자(아트 픽셀): `[{ repo, x, y, w, h }]`
 *
 * 24 × 24 그림 격자 자리, 숨 쉬기(1)와 맞아 밀림(1)은 빼고 늘 같은 상자. panel.js의 마우스 판정이 씀.
 */
export function monsterBoxes(layout, games) {
  return fightsOf(layout, games).map(({ arena }) => ({ repo: arena.repo, ...artOrigin(arena), w: MONSTER_SIZE, h: MONSTER_SIZE }))
}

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
  const fights = fightsOf(layout, games).map((fight) => ({ ...fight, strikes: fight.game.party === 'fighting' ? strikesOf(fight) : [] }))
  return {
    scene(p) {
      return fights.map((fight) => ({ base: fight.arena.base, paint: () => drawMonster(p, fight, tick) }))
    },
    overlay(p) {
      for (const fight of fights) {
        drawBars(p, fight, shownShare(tracker.hp(fight.arena.repo), now))
        // 처치 점은 처치 뒤 파티가 쉬거나 멈춰도 처치 글자와 함께 나옴
        const age = tracker.killAge(fight.arena.repo, now)
        if (age !== null) {
          drawKillSparks(p, fight.arena, age / KILL_MS)
        }
        for (const strike of fight.strikes) {
          drawStrike(p, strike, fight)
        }
      }
    },
    text(drawText, scale) {
      for (const fight of fights) {
        const { arena, game } = fight
        // 글자 판(글자 폭 + CHIP_PAD)이 전투 자리 폭 안에 들게 말줄임: 커튼 앞 자리는 명패, 이웃 팀 자리와 겹치지 않음
        const maxWidth = Math.max(0, arena.w * scale - CHIP_PAD)
        const lineY = lineYOf(arena, scale)
        const waveColor = game.party === 'paused' ? '#f6b23c' : game.party === 'resting' ? '#c9c4d6' : '#f4f1ea'
        if (arena.side === 'band') {
          // 커튼 앞 자리는 두 줄이 들어갈 높이가 없어 웨이브와 이름(또는 상태)을 한 줄로 합침
          drawText(bandText(game), arena.x * scale, lineY, maxWidth, waveColor, { align: 'center', size: TEXT_SIZE, chip: '#23212b' })
        } else {
          drawText(headline(game), arena.x * scale, lineY, maxWidth, '#f4f1ea', { align: 'center', size: TEXT_SIZE, chip: '#23212b' })
          // 웨이브와 상태 글자는 이름 한 줄 위에 따로
          drawText(waveText(game), arena.x * scale, lineY - LINE_STEP, maxWidth, waveColor, { align: 'center', size: TEXT_SIZE, chip: '#23212b' })
        }
        const age = tracker.killAge(arena.repo, now)
        if (age !== null) {
          drawText('처치!', arena.x * scale, (arena.base - 14 - (age / KILL_MS) * 6) * scale, maxWidth, '#f0b43a', { align: 'center', size: 10, weight: 800 })
        }
      }
    }
  }
}

/** 몬스터 몸, 그림자와 rank 빛, 쉬는 중이면 반투명과 z, 멈춤이면 ! */
function drawMonster(p, { arena, game, strikes }, tick) {
  // 맞는 중: 때린 직원 반대쪽으로 1 밀리고 몸이 하얗게 번쩍임
  const hit = strikes.find((strike) => strike.progress >= STRIKE_TRAVEL)
  const push = hit ? (hit.seat.cx < arena.x ? 1 : -1) : 0
  const bob = game.party === 'fighting' && !hit && tick % 2 === 0 ? 1 : 0
  const origin = artOrigin(arena)
  const x = origin.x + push
  const y = origin.y - bob
  p(arena.x - MONSTER_SIZE / 2 + 2, arena.base - 1, MONSTER_SIZE - 4, 2, SHADOW)
  const art = monsterArt(game.monster)
  const resting = game.party === 'resting'
  const inks = resting ? translucentInks(art.fills, 0.5) : hit ? flashInks(art.fills) : art.fills
  // rank 빛: 몸 바깥 1픽셀 테두리
  const glow = rankGlow(game.monster, tick)
  if (glow) {
    const ringColor = resting ? translucentInks({ glow }, 0.5).glow : glow
    for (const [column, row] of art.ring) {
      p(x + column, y + row, 1, 1, ringColor)
    }
  }
  paintGrid(p, art.rows, inks, x, y)
  // 머리 위 표시: 몬스터 머리 오른쪽 위 모서리, 막대 배경 바로 아래라 막대와 글자 판에 겹치지 않고 가장 좁은 전투 자리 폭 안에 듦
  const mark = resting ? ['z', C.white] : game.party === 'paused' ? ['!', game.pausedBy === 'blocked' ? C.red : C.amber] : null
  if (mark) {
    outlinedAt(p, Math.round(arena.x + MONSTER_SIZE / 2) - 4, arena.base - MONSTER_SIZE, (q) => glyph(q, mark[0], 0, 0, mark[1]))
  }
}

function drawBars(p, { arena, game }, share) {
  const width = MONSTER_SIZE + BAR_MARGIN
  const left = Math.round(arena.x - width / 2)
  const top = barTopOf(arena)
  const stamina = Math.max(0, Math.min(1, game.stamina ?? 0))
  p(left - 1, top - 1, width + 2, 7, BAR_BACK)
  p(left, top, Math.round(width * share), 3, game.monster.boss ? BOSS_FILL : HP_FILL)
  p(left, top + 4, Math.round(width * stamina), 2, STAMINA_FILL)
}

/** 맞는 순간의 몬스터 잉크: 테두리만 두고 몸 전체를 흰색 쪽으로 */
function flashInks(inks) {
  return Object.fromEntries(Object.entries(inks).map(([key, color]) => [key, key === 'o' || key === 'p' ? color : '#fff6e0']))
}

/** (x, y)를 가운데로 모든 사각형을 두 배로 그리는 붓: 맞는 순간 모양과 처치 점을 24 몬스터 크기에 맞춤 */
const doubled = (p, x, y) => (left, top, w, h, color) => p(x + (left - x) * 2, y + (top - y) * 2, w * 2, h * 2, color)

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
 * 날아가는 모양은 원래 크기, 맞는 순간 모양은 [doubled]로 두 배(날아가는 모양을 키우면 몬스터보다 눈에 띄어 어색함).
 */
function drawStrike(p, strike, { arena }) {
  const seat = strike.seat
  const from = { x: seat.cx, y: seat.front ? seat.island.y + seat.row0 + 6 : seat.island.y - 12 }
  const to = { x: arena.x, y: arena.base - MONSTER_SIZE / 2 }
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
  IMPACTS[characterClass]?.(doubled(p, to.x, to.y), to.x, to.y, Math.round(2 + impact * 3))
}

/** 처치 점: 몬스터 가운데에서 네 모서리와 위로 퍼지는 금색 점, 공격 효과처럼 두 배 */
function drawKillSparks(p, arena, progress) {
  const center = { x: arena.x, y: arena.base - MONSTER_SIZE / 2 }
  const big = doubled(p, center.x, center.y)
  const spread = Math.round(2 + progress * 8)
  for (const [dx, dy] of [[-1, -1], [1, -1], [-1, 1], [1, 1], [0, -1]]) {
    big(center.x + dx * spread, center.y + dy * spread, 1, 1, '#f0b43a')
  }
}
