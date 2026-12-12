// Agent Center(같은 PC의 다른 Orca 플러그인) 게임 상태를 읽어 오피스 스냅숏에 붙이는 부분.
// Agent Center 응답 구조: agent-center-ko/src/domain/game-view.mjs buildGameView
import { get as httpGet } from 'node:http'
import type { CharacterClass, Desk, EquipmentItem, FloorGame, FloorGameEvent, MonsterLookData, MonsterShape, OfficeSnapshot, Staff, StaffGame } from './protocol'

const SHAPES: MonsterShape[] = ['blob', 'tall', 'wide', 'floating', 'swarm']
const DEFAULT_MONSTER_COLOR = '#c0504a'
const HEX = /^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/

type MonsterLook = { sprite?: { body?: unknown; accent?: unknown }; look?: { rig?: unknown; colours?: { skin?: unknown } } }

/** 몬스터 응답의 sprite 또는 look.rig에서 몸체 모양과 색 고르기 */
export function monsterArt(monster: MonsterLook): { shape: MonsterShape; color: string } {
  const color = (value: unknown) => (typeof value === 'string' && HEX.test(value) ? value : DEFAULT_MONSTER_COLOR)
  const body = monster.sprite?.body
  if (monster.sprite) {
    return { shape: SHAPES.includes(body as MonsterShape) ? (body as MonsterShape) : 'blob', color: color(monster.sprite?.accent) }
  }
  const rig = typeof monster.look?.rig === 'string' ? monster.look.rig : ''
  return { shape: shapeOfRig(rig), color: color(monster.look?.colours?.skin) }
}

function shapeOfRig(rig: string): MonsterShape {
  if (rig === 'slime') {
    return 'blob'
  }
  if ((rig.startsWith('humanoid') && rig.endsWith('-large')) || rig === 'golem' || rig === 'dragon' || rig === 'treant') {
    return 'wide'
  }
  if (rig.startsWith('humanoid')) {
    return 'tall'
  }
  if (rig === 'ghost' || rig === 'elemental') {
    return 'floating'
  }
  if (rig === 'spider' || rig === 'insect') {
    return 'swarm'
  }
  return 'blob'
}

/** Agent Center 기본 포트와, 쓰이고 있을 때 차례로 쓰는 다음 포트들(agent-center-ko http-server.mjs PORT_ATTEMPTS) */
export const CENTER_PORTS = [47600, 47601, 47602, 47603, 47604, 47605, 47606, 47607, 47608, 47609]
/** 포트를 찾지 못한 뒤 다시 찾지 않는 시간 */
export const CENTER_REST_MS = 30_000
const CLASSES: CharacterClass[] = ['physical', 'magical', 'defense', 'support']

/** /api/state 응답 중 이 플러그인이 읽는 부분 */
export type CenterState = {
  rooms: { id: string; agents?: { id: string }[] }[]
  game: {
    status: string
    worlds?: { id: string; attackSpeed?: number }[]
    rooms?: Record<string, any>
    characters?: Record<string, any>
    recent?: any[]
    bestiary?: { races?: { id: string; name: string }[] }
    traits?: { entries?: { id: string; name: string }[] }
  }
}

function isCenterState(body: unknown): body is CenterState {
  const value = body as CenterState | null
  return Boolean(value) && Array.isArray(value!.rooms) && typeof value!.game === 'object' && value!.game !== null
}

/**
 * Agent Center 상태 읽기 함수 생성
 *
 * 마지막으로 성공한 포트를 먼저 묻고, 실패하면 나머지 포트를 동시에 물어 가장 낮은 성공 포트를 씀.
 * 같은 호출에서 방금 실패한 포트는 다시 묻지 않고(시간 제한만큼 더 기다리지 않게), 다음 호출에서는 다시 먼저 물음.
 * 더 낮은 번호가 모두 끝나면 높은 번호의 응답을 기다리지 않고 확정함.
 * 알던 포트가 없는 상태에서 찾기가 실패했거나, 알던 포트가 있었는데 연속 두 번 찾기가 실패하면
 * CENTER_REST_MS 동안 묻지 않음(3초 주기마다 포트 10개를 두드리지 않게).
 * 겹친 호출(패널 둘, 앞 호출이 끝나기 전 다음 주기)은 진행 중인 읽기 하나를 함께 기다려 실패를 한 번만 셈.
 */
export function centerReader(get: (port: number) => Promise<unknown>, now: () => number): () => Promise<CenterState | null> {
  let port: number | null = null
  let restUntil = 0
  let searchFailures = 0
  let pending: Promise<CenterState | null> | null = null
  const ask = async (candidate: number) => {
    try {
      const body = await get(candidate)
      return isCenterState(body) ? body : null
    } catch {
      return null
    }
  }
  const read = async () => {
    if (now() < restUntil) {
      return null
    }
    const known = port
    if (known !== null) {
      const body = await ask(known)
      if (body) {
        searchFailures = 0
        return body
      }
    }
    // 나머지 포트를 동시에 묻고 낮은 번호부터 끝나는 대로 확인
    const candidates = CENTER_PORTS.filter((candidate) => candidate !== known)
    const asked = candidates.map((candidate) => ask(candidate))
    for (let index = 0; index < asked.length; index++) {
      const body = await asked[index]
      if (body) {
        port = candidates[index]
        searchFailures = 0
        return body
      }
    }
    searchFailures++
    if (port === null || searchFailures >= 2) {
      port = null
      searchFailures = 0
      restUntil = now() + CENTER_REST_MS
    }
    return null
  }
  return () => {
    if (!pending) {
      pending = read().finally(() => {
        pending = null
      })
    }
    return pending
  }
}

/**
 * 읽기 함수에 유지 규칙 입히기: 연속 실패 한 번은 직전 상태를 유지(일시적 실패로 몬스터가 깜빡이지 않게), 두 번째부터 뺌
 *
 * [centerReader]는 겹친 호출에 같은 Promise를 돌려주므로, 같은 Promise에는 규칙을 한 번만 적용함.
 * 호출마다 적용하면 겹친 두 호출이 실패 하나를 두 번 세어 직전 상태가 바로 빠짐.
 */
export function keepCenter(read: () => Promise<CenterState | null>): () => Promise<CenterState | null> {
  let kept: CenterState | null = null
  let misses = 0
  let appliedTo: Promise<CenterState | null> | null = null
  let applied: Promise<CenterState | null> = Promise.resolve(null)
  return () => {
    const fresh = read()
    if (fresh !== appliedTo) {
      appliedTo = fresh
      applied = fresh.catch(() => null).then((state) => {
        if (state) {
          kept = state
          misses = 0
        } else {
          misses++
          if (misses > 1) {
            kept = null
          }
        }
        return kept
      })
    }
    return applied
  }
}

const numberOr = (value: unknown, fallback = 0) => (typeof value === 'number' && Number.isFinite(value) ? value : fallback)
const PARTIES = ['fighting', 'resting', 'paused', 'idle']

const isRecord = (value: unknown): value is Record<string, any> => typeof value === 'object' && value !== null && !Array.isArray(value)
const textOr = (value: unknown): string | null => (typeof value === 'string' ? value : null)
const finiteOrNull = (value: unknown): number | null => (typeof value === 'number' && Number.isFinite(value) ? value : null)
/** 배열이면 그중 객체 항목만, 아니면 빈 배열 */
const recordsOf = (value: unknown): Record<string, any>[] => (Array.isArray(value) ? value.filter(isRecord) : [])

/** 몬스터 look 중 패널이 그리는 rig, parts, colours만 고르기. 모양이 이상하면 null */
function monsterLook(look: unknown): MonsterLookData | null {
  if (!isRecord(look) || typeof look.rig !== 'string' || !isRecord(look.parts) || !isRecord(look.colours)) {
    return null
  }
  return { rig: look.rig, parts: look.parts, colours: look.colours }
}

/** 방의 최근 사건 중 팀 화면이 쓰는 종류만 필요한 필드로 줄이기 */
function floorEvents(recent: any[], roomId: string): FloorGameEvent[] {
  const events: FloorGameEvent[] = []
  for (const event of recent) {
    if (!isRecord(event) || event.roomId !== roomId || typeof event.id !== 'number') {
      continue
    }
    const id = event.id
    if (event.type === 'kill') {
      const materials: Record<string, number> = {}
      for (const [key, value] of Object.entries(isRecord(event.materials) ? event.materials : {})) {
        if (typeof value === 'number' && Number.isFinite(value)) {
          materials[key] = value
        }
      }
      events.push({ id, type: 'kill', materials, rank: textOr(event.rank) })
    } else if (event.type === 'drop' || event.type === 'legendary') {
      events.push({ id, type: event.type, name: textOr(event.name) })
    } else if (event.type === 'bestiary') {
      events.push({
        id,
        type: 'bestiary',
        kind: textOr(event.kind),
        name: textOr(event.name),
        title: textOr(event.title),
        level: finiteOrNull(event.level),
        prestige: finiteOrNull(event.prestige),
        creatureId: textOr(event.creatureId),
        discovered: event.discovered === true
      })
    } else if (event.type === 'level' && typeof event.level === 'number' && Number.isFinite(event.level)) {
      events.push({ id, type: 'level', agentId: textOr(event.agentId), level: event.level })
    }
  }
  return events
}

function equipmentItem(item: unknown): EquipmentItem | null {
  if (!isRecord(item) || typeof item.name !== 'string') {
    return null
  }
  return { name: item.name, tier: numberOr(item.tier, 1), level: numberOr(item.level), legendary: item.legendary === true }
}

/** 캐릭터의 직업, 레벨과 성장 정보. 이상 값은 그 필드만 기본값으로 둠 */
function staffGame(character: any, traitNames: Map<string, string>): StaffGame {
  const attributes: Record<string, number> = {}
  for (const [key, value] of Object.entries(isRecord(character.attributes) ? character.attributes : {})) {
    if (typeof value === 'number' && Number.isFinite(value)) {
      attributes[key] = value
    }
  }
  const equipment = isRecord(character.equipment) ? character.equipment : {}
  const carried = isRecord(character.traits) && Array.isArray(character.traits.carried) ? character.traits.carried : []
  return {
    class: character.class,
    level: numberOr(character.level, 1),
    levelProgress: Math.max(0, Math.min(1, numberOr(character.levelProgress))),
    attributes,
    equipment: { weapon: equipmentItem(equipment.weapon), outfit: equipmentItem(equipment.outfit), tool: equipmentItem(equipment.tool) },
    trade: textOr(character.trade),
    traits: carried.filter((id: unknown): id is string => typeof id === 'string').map((id: string) => traitNames.get(id) ?? id)
  }
}

function floorGame(roomId: string, room: any, attackSpeed: number, events: FloorGameEvent[], raceNames: Map<string, string>): FloorGame {
  const monster = room.monster
  return {
    roomId,
    wave: numberOr(room.wave, 1),
    waveKills: numberOr(room.waveKills),
    killsToPass: numberOr(room.killsToPass),
    kills: numberOr(room.kills),
    party: PARTIES.includes(room.party) ? room.party : 'idle',
    pausedBy: room.pausedBy === 'blocked' || room.pausedBy === 'waiting' ? room.pausedBy : null,
    stamina: Math.max(0, Math.min(1, numberOr(room.stamina))),
    attackSpeed: numberOr(attackSpeed, 1) > 0 ? attackSpeed : 1,
    monster: monster && typeof monster === 'object'
      ? {
          name: typeof monster.name === 'string' ? monster.name : '몬스터',
          kind: typeof monster.kind === 'string' ? monster.kind : 'common',
          rank: typeof monster.rank === 'string' ? monster.rank : null,
          level: numberOr(monster.level, 1),
          hp: Math.max(0, numberOr(monster.hp)),
          maxHp: Math.max(0, numberOr(monster.maxHp)),
          boss: monster.kind === 'boss' || monster.rank === 'boss' || monster.rank === 'legendary',
          look: monsterLook(monster.look),
          affix: textOr(monster.affix),
          race: textOr(monster.race),
          raceName: typeof monster.race === 'string' ? raceNames.get(monster.race) ?? null : null,
          ...monsterArt(monster)
        }
      : null,
    events
  }
}

/**
 * 오피스 스냅숏에 Agent Center 게임 정보 붙이기
 *
 * 팀은 직원 id(Orca paneKey, Agent Center 에이전트 id와 같은 값)가 가장 많이 들어 있는 방과 짝지음.
 * 오피스 타이쿤 팀은 저장소 이름, Agent Center 방은 repoId·경로 묶음이라 방 id로는 맞출 수 없음.
 */
export function attachGame(snapshot: OfficeSnapshot, center: CenterState | null): OfficeSnapshot {
  const game = center?.game
  if (!center || !game || game.status !== 'running' || !game.rooms || !game.characters) {
    return snapshot
  }
  const characters = game.characters
  const rooms = game.rooms
  const roomOfAgent = new Map<string, string[]>()
  for (const room of center.rooms) {
    for (const agent of room.agents ?? []) {
      roomOfAgent.set(agent.id, [...(roomOfAgent.get(agent.id) ?? []), room.id])
    }
  }
  // 목록이 배열이 아니거나 항목이 객체가 아니면 그 이름만 빠지고 스냅숏은 그대로 붙임
  const speedOf = new Map(recordsOf(game.worlds).map((world) => [world.id, numberOr(world.attackSpeed, 1)]))
  const raceNames = new Map(recordsOf(game.bestiary?.races).map((race) => [race.id, race.name]))
  const traitNames = new Map(recordsOf(game.traits?.entries).map((entry) => [entry.id, entry.name]))
  const recent = Array.isArray(game.recent) ? game.recent : []
  const withStaff = (person: Staff): Staff => {
    const character = characters[person.id]
    const known = character && CLASSES.includes(character.class)
    return { ...person, game: known ? staffGame(character, traitNames) : null }
  }
  const withDesks = (desks: Desk[]) => desks.map((desk) => ({ ...desk, staff: desk.staff.map(withStaff) }))
  const floors = snapshot.floors.map((floor) => {
    const votes = new Map<string, number>()
    for (const desk of floor.desks) {
      for (const person of desk.staff) {
        for (const roomId of roomOfAgent.get(person.id) ?? []) {
          votes.set(roomId, (votes.get(roomId) ?? 0) + 1)
        }
      }
    }
    const best = [...votes].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))[0]?.[0]
    const room = best ? rooms[best] : null
    return { ...floor, desks: withDesks(floor.desks), game: best && room?.joined ? floorGame(best, room, speedOf.get(room.worldId) ?? 1, floorEvents(recent, best), raceNames) : null }
  })
  const bots = snapshot.bots.map((bot) => ({ ...bot, staff: bot.staff.map(withStaff), desks: withDesks(bot.desks) }))
  return { ...snapshot, floors, bots }
}

const CENTER_TIMEOUT_MS = 1500
const CENTER_MAX_BYTES = 4 * 1024 * 1024

/**
 * 같은 PC의 Agent Center 상태 요청
 *
 * Origin 헤더 없이 보내야 Agent Center의 같은 출처 검사(request-guard.mjs isSameOrigin)를 통과함.
 * Host는 Node가 127.0.0.1:<포트>로 채움.
 * 소켓 유휴가 아니라 요청 전체에 시간 제한을 두고, 응답이 CENTER_MAX_BYTES를 넘으면 중단함.
 */
export function getCenterState(port: number): Promise<unknown> {
  return new Promise((resolve, reject) => {
    const request = httpGet({ host: '127.0.0.1', port, path: '/api/state', headers: { accept: 'application/json' } }, (response) => {
      if (response.statusCode !== 200) {
        response.resume()
        reject(new Error(`HTTP ${response.statusCode}`))
        return
      }
      const chunks: Buffer[] = []
      let size = 0
      response.on('data', (chunk: Buffer) => {
        size += chunk.length
        if (size > CENTER_MAX_BYTES) {
          request.destroy(new Error('response too large'))
          return
        }
        chunks.push(chunk)
      })
      response.on('end', () => {
        try {
          resolve(JSON.parse(Buffer.concat(chunks).toString('utf8')))
        } catch (error) {
          reject(error)
        }
      })
      response.on('error', reject)
    })
    const timer = setTimeout(() => request.destroy(new Error('timeout')), CENTER_TIMEOUT_MS)
    request.on('close', () => clearTimeout(timer))
    request.on('error', reject)
  })
}
