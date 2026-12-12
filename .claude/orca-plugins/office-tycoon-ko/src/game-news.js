// 팀 구역의 게임 소식 말풍선: 처치 재료, 발견, 전설, 도감, 레벨업
//
// 새 소식 고르기와 문구는 Agent Center를 따름
// (agent-center-ko/ui/engine/game-events.js createGameFeed, game-effects.js의 처치·레벨·도감 문구(bestiaryText),
// labels.js EFFECT·nameFromId, bestiary-labels.js BESTIARY_EVENT·romanNumeral·prestigeTitle, legendary-labels.js LEGENDARY_EVENT,
// room-game-view.js의 보이는 시간 EFFECT_MS·LEGENDARY_EFFECT_MS, game-effects.js MAX_ROOM_LINES).
// Copyright (c) 2026 Agent Center contributors, MIT License(licenses/agent-center-LICENSE)
import { newsAnchor } from './battle.js'
import { materialsText } from './game-labels.js'

/** 소식이 보이는 시간 */
export const NEWS_MS = 2600
/** 전설 소식이 보이는 시간 */
export const LEGENDARY_NEWS_MS = 5200
/** 사라지기 전 흐려지는 시간 */
export const NEWS_FADE_MS = 500
/** 자리 하나에 한 번에 보이는 줄 수 */
export const MAX_NEWS_LINES = 3
/** 소식 글자 크기(CSS 픽셀), 전투 머리 위 글자(battle.js TEXT_SIZE)와 같음 */
export const NEWS_SIZE = 9
/** 소식이 보이는 동안 떠오르는 높이(CSS 픽셀) */
export const NEWS_RISE = 6
/** 직원 머리 위 소식의 최대 폭(아트 픽셀): 로프트 책상 이름표 폭(panel.js AWAY_NAME_W)과 같음 */
const AGENT_NEWS_W = 33
/** 겹친 글자를 피해 위로 올리는 최대 횟수 */
const MAX_LIFTS = 4
/** 글자 판이 글자 폭보다 넓은 값(panel.js drawText의 chip 여백 양쪽 3) */
const CHIP_PAD = 6
/** 소식 한 줄이 차지하는 높이: 글자 판(크기 + 3)과 떠오르는 높이 */
const SLOT_H = NEWS_SIZE + 3 + NEWS_RISE

/** 몬스터 자리 키와 몬스터 선택 키의 앞부분: `monster:<팀 repo>` */
export const MONSTER_KEY = 'monster:'
/** 직원 머리 위 소식 자리 키의 앞부분: `agent:<직원 id>` */
export const AGENT_KEY = 'agent:'

/** 소식 종류별 글자 색(글자 판은 전투 글자와 같은 어두운 판) */
export const NEWS_COLOR = { loot: '#f4f1ea', drop: '#8fd3ff', legendary: '#f2c14e', bestiary: '#c9a6ff', level: '#9ff0a8' }

/**
 * 팀별 새 소식 고르기: 팀마다 짝지어진 방 id와 본 가장 큰 id를 기억하고 그보다 큰 id만 새 소식
 *
 * 처음 받은 상태, 짝지어진 방이 바뀐 상태(새 방의 옛 소식), 가장 큰 id가 줄어든 상태(Agent Center 워커가 다시 켜져 1부터 셈)는
 * 기억만 하고 띄우지 않음. 처음 받은 상태나 바뀐 방의 사건이 비어 있으면 본 것 없음(0)으로 기억해 다음 첫 소식을 띄움.
 * 이미 아는 방의 사건이 빈 상태는 다른 방 소식에 밀려 빠진 것이라 기억을 바꾸지 않음.
 */
export function newsTracker() {
  const teams = new Map()
  return {
    take(repo, events, roomId) {
      const list = events ?? []
      const last = teams.get(repo)
      const known = last !== undefined && last.roomId === roomId
      if (list.length === 0) {
        if (!known) {
          teams.set(repo, { roomId, newest: 0 })
        }
        return []
      }
      const newest = list.reduce((highest, event) => Math.max(highest, event.id ?? 0), 0)
      teams.set(repo, { roomId, newest })
      if (!known || newest < last.newest) {
        return []
      }
      return list.filter((event) => event.id > last.newest)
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

/** 로마 숫자: 1은 I, 4는 IV, 12는 XII */
function romanNumeral(value) {
  const numerals = [[1000, 'M'], [900, 'CM'], [500, 'D'], [400, 'CD'], [100, 'C'], [90, 'XC'], [50, 'L'], [40, 'XL'],
    [10, 'X'], [9, 'IX'], [5, 'V'], [4, 'IV'], [1, 'I']]
  let left = Math.max(0, Math.floor(value))
  let text = ''
  for (const [amount, letters] of numerals) {
    while (left >= amount) {
      text += letters
      left -= amount
    }
  }
  return text
}

/** 종족 칭호: 첫 칭호는 그대로, 두 번째부터 로마 숫자(`뼈 사냥꾼 II`) */
const prestigeTitle = (title, prestige) => (prestige > 1 ? `${title} ${romanNumeral(prestige)}` : title)

/** 이름이 없는 생물의 id로 지은 이름: `cave-troll` → `Cave troll` */
function nameFromId(id) {
  const text = String(id ?? '').split('-').filter(Boolean).join(' ')
  return text ? text[0].toUpperCase() + text.slice(1) : ''
}

/** 도감 소식 문구, 띄울 것이 없으면 빈 글자 */
function bestiaryText(event) {
  const name = event.name ?? nameFromId(event.creatureId)
  if (event.kind === 'hunter') {
    return `보스 사냥꾼 레벨 ${event.level}!`
  }
  if (event.kind === 'rank') {
    return `사냥꾼 ${event.level}등급!`
  }
  // Agent Center는 이름이 빈 글자여도 띄우지만 이름 없는 줄은 뜻이 없어 뺌
  if (!name) {
    return ''
  }
  if (event.discovered) {
    return event.kind === 'boss' ? `보스 첫 격파: ${name}` : `도감에 새로 등록: ${name}`
  }
  if (event.prestige > 0 && event.title) {
    return `${name}: ${prestigeTitle(event.title, event.prestige)}!`
  }
  return event.level ? `${name}: 레벨 ${event.level}!` : ''
}

/**
 * 새 소식의 말풍선 줄: `{ target: 'monster' | 'agent', agentId?, text, tone }`
 *
 * 한 번에 받은 처치는 재료를 합쳐 한 줄(`+ 문서 3, 인장 1`), 같은 직원의 여러 레벨업은 마지막 레벨만.
 */
export function newsLines(events) {
  const materials = {}
  const levels = new Map()
  const lines = []
  for (const event of events) {
    if (event.type === 'kill') {
      for (const [id, amount] of Object.entries(event.materials ?? {})) {
        materials[id] = (materials[id] ?? 0) + amount
      }
    } else if (event.type === 'drop' && event.name) {
      lines.push({ target: 'monster', text: `${event.name} 발견`, tone: 'drop' })
    } else if (event.type === 'legendary' && event.name) {
      lines.push({ target: 'monster', text: `전설! ${event.name}`, tone: 'legendary' })
    } else if (event.type === 'bestiary') {
      const text = bestiaryText(event)
      if (text) {
        lines.push({ target: 'monster', text, tone: 'bestiary' })
      }
    } else if (event.type === 'level' && event.agentId) {
      const previous = levels.get(event.agentId)
      if (!previous || event.level > previous) {
        levels.set(event.agentId, event.level)
      }
    }
  }
  const loot = materialsText(materials)
  const killLines = loot ? [{ target: 'monster', text: `+ ${loot}`, tone: 'loot' }] : []
  const levelLines = [...levels].map(([agentId, level]) => ({ target: 'agent', agentId, text: `레벨 ${level}!`, tone: 'level' }))
  return [...killLines, ...lines, ...levelLines]
}

/**
 * 자리별 소식판: 자리 키([MONSTER_KEY] + 팀 repo, [AGENT_KEY] + 직원 id)마다 최근 줄
 *
 * 자리마다 MAX_NEWS_LINES줄까지, 넘치면 오래된 줄부터 뺌. 새 레벨업은 같은 자리의 이전 레벨업 줄을 바꿈.
 */
export function newsBoard() {
  const spots = new Map()
  return {
    add(spot, line, now) {
      const life = line.tone === 'legendary' ? LEGENDARY_NEWS_MS : NEWS_MS
      const kept = (spots.get(spot) ?? []).filter((entry) => entry.until > now && !(line.tone === 'level' && entry.tone === 'level'))
      spots.set(spot, [...kept, { text: line.text, tone: line.tone, at: now, until: now + life }].slice(-MAX_NEWS_LINES))
    },
    /** 지금 보이는 줄: 자리 키 → `[{ text, tone, alpha, rise }]`(오래된 줄 먼저), 끝난 줄과 빈 자리는 지움 */
    visible(now) {
      const shown = new Map()
      for (const [spot, entries] of spots) {
        const live = entries.filter((entry) => entry.until > now)
        if (live.length === 0) {
          spots.delete(spot)
          continue
        }
        spots.set(spot, live)
        shown.set(spot, live.map((entry) => ({
          text: entry.text,
          tone: entry.tone,
          alpha: Math.min(1, (entry.until - now) / NEWS_FADE_MS),
          rise: (NEWS_RISE * (now - entry.at)) / (entry.until - entry.at)
        })))
      }
      return shown
    }
  }
}

/**
 * 소식 자리 목록(CSS 픽셀): `[{ spot, x, bottom, maxWidth, lines }]`
 *
 * 몬스터 소식은 그 팀 전투 글자 위(battle.js newsAnchor), 그 팀 전투를 그리지 않으면(idle, 게임 정보 없음) 뺌.
 * 레벨업은 직원 id가 같은 자리의 agentAnchor(seat) 아트 좌표 위, 사무실에 없는 직원이면 뺌.
 */
export function newsStacks({ layout, games, board, now, scale, agentAnchor }) {
  const stacks = []
  for (const [spot, lines] of board.visible(now)) {
    if (spot.startsWith(MONSTER_KEY)) {
      const repo = spot.slice(MONSTER_KEY.length)
      const arena = (layout.arenas ?? []).find((each) => each.repo === repo)
      const game = games.get(repo)
      if (!arena || !game?.monster || game.party === 'idle') {
        continue
      }
      stacks.push({ spot, ...newsAnchor(arena, scale), lines })
    } else if (spot.startsWith(AGENT_KEY)) {
      const agentId = spot.slice(AGENT_KEY.length)
      const seat = layout.seats.find((each) => each.staff?.id === agentId)
      const anchor = seat && agentAnchor(seat)
      if (!anchor) {
        continue
      }
      stacks.push({ spot, x: anchor.x * scale, bottom: anchor.y * scale - 2, maxWidth: AGENT_NEWS_W * scale - CHIP_PAD, lines })
    }
  }
  return stacks
}

const overlaps = (first, second) =>
  first[0] < second[0] + second[2] && second[0] < first[0] + first[2] && first[1] < second[1] + second[3] && second[1] < first[1] + first[3]

/**
 * 소식 줄 자리 잡기: `[{ spot, text, tone, alpha, x, y, maxWidth, box }]`(drawText에 넘길 가운데 x, 글자 가운데 y)
 *
 * 새 줄을 자리 아래 끝에, 오래된 줄을 그 위에 쌓음. 줄마다 떠오르는 높이를 포함한 상자(box)를 잡고,
 * taken(이미 그린 글자 판 상자, CSS 픽셀)이나 먼저 잡은 소식과 겹치면 겹친 상자 위로 올림(최대 MAX_LIFTS번).
 * 그래도 겹치거나 bounds.top 위로 넘치면 그 줄은 그리지 않음. 좌우는 bounds 안으로 밀어 넣음.
 * measure(text, size)는 글자 폭, 말줄임으로 maxWidth보다 넓게 그리지 않음.
 */
export function placeNews(stacks, taken, measure, bounds) {
  const occupied = [...taken]
  const placed = []
  for (const stack of stacks) {
    let bottom = stack.bottom
    for (const line of [...stack.lines].reverse()) {
      const width = Math.ceil(Math.min(measure(line.text, NEWS_SIZE), stack.maxWidth)) + CHIP_PAD
      const left = Math.max(bounds.left, Math.min(stack.x - width / 2, bounds.right - width))
      let box = null
      for (let lift = 0; lift <= MAX_LIFTS; lift++) {
        const candidate = [left, bottom - SLOT_H, width, SLOT_H]
        if (candidate[1] < bounds.top) {
          break
        }
        const hit = occupied.filter((other) => overlaps(candidate, other))
        if (hit.length === 0) {
          box = candidate
          break
        }
        bottom = Math.min(...hit.map((other) => other[1])) - 1
      }
      if (!box) {
        break
      }
      occupied.push(box)
      bottom = box[1] - 1
      // 글자 판 아래 끝이 상자 아래 끝에서 떠오른 만큼 위
      const y = box[1] + box[3] - line.rise - (NEWS_SIZE + 3) + NEWS_SIZE / 2 + 2
      placed.push({ spot: stack.spot, text: line.text, tone: line.tone, alpha: line.alpha, x: left + width / 2, y, maxWidth: stack.maxWidth, box })
    }
  }
  return placed
}
