// Every piece of text the engine shows. Kept in one place so wording stays consistent.
import { josa } from './korean.js'
import { monsterRank } from './monster-rank.js'
import { RANDOM_THEME } from './room-themes.js'

export const ACTIVITY_LABEL = {
  write: '코드 작성 중',
  read: '파일 읽는 중',
  run: '명령 실행 중',
  think: '생각 중',
  delegate: '위임 중',
  wait: '응답 대기 중',
  blocked: '막힘',
  done: '끝남, 아직 확인 안 함',
  sleep: '완료'
}

/** The name and tooltip of the header's link to the project's repository. */
export const STAR_LINK_LABEL = 'GitHub에서 Agent Center에 스타 주기'

/** What floats above a character's head for the states that need attention. */
export const BUBBLE = { wait: '?', blocked: '!', done: '✓', sleep: 'zz' }

export function activityLabel(activity) {
  return ACTIVITY_LABEL[activity] ?? activity
}

/** What a subagent is called next to its other facts: "Fix checkout rounding의 서브에이전트". */
export function subagentOf(parentName) {
  return parentName ? `${parentName}의 서브에이전트` : '서브에이전트'
}

/**
 * What a screen reader says for a character: "Explore: 파일 읽는 중", and for a subagent
 * "Explore: 파일 읽는 중, Fix checkout rounding의 서브에이전트".
 *
 * @param {{ name: string, activity: string, parentId: string | null }} agent
 * @param {string} [parentName]
 */
export function actorDescription(agent, parentName) {
  const description = `${agent.name}: ${activityLabel(agent.activity)}`
  return agent.parentId === null ? description : `${description}, ${subagentOf(parentName)}`
}

/**
 * What the note over a finished agent's head says, above its bubble: how long ago it finished,
 * counted from `since` (agoText), and, until the person has looked (activity `done`), the first
 * line of its last answer. Null for an agent that is not finished.
 *
 * @param {{ activity: string, since: number, lastMessage?: string | null }} agent
 * @returns {{ since: number, said: string | null } | null}
 */
export function finishedNote(agent) {
  if (agent.activity !== 'done' && agent.activity !== 'sleep') return null
  return { since: agent.since, said: agent.activity === 'done' ? agent.lastMessage ?? null : null }
}

/** "35초 전", "12분 전", "2시간 전", "3일 전": the time on a finished agent's note. */
export function agoText(timestamp, now) {
  return since(timestamp, now, { seconds: true })
}

/**
 * "방금", "4분 전", "2시간 전", "3일 전". With `seconds`, the first minute is counted in seconds
 * ("35초 전") rather than "방금", for a label redrawn every second.
 */
export function since(timestamp, now = Date.now(), { seconds = false } = {}) {
  const elapsed = Math.max(0, now - timestamp)
  const wholeSeconds = Math.round(elapsed / 1000)
  if (seconds && wholeSeconds < 60) return `${wholeSeconds}초 전`
  const minutes = Math.round(elapsed / 60_000)
  if (minutes < 1) return '방금'
  if (minutes < 60) return `${minutes}분 전`
  const hours = Math.floor(minutes / 60)
  return hours < 24 ? `${hours}시간 전` : `${Math.floor(hours / 24)}일 전`
}

/** 수를 단위와 함께 쓴 말(한국어는 단수·복수 구분 없음): counted(3, '에이전트', '명') → '에이전트 3명' */
const counted = (count, noun, unit) => `${noun} ${count}${unit}`

/** "에이전트 3명 · 서브에이전트 1명", or "비어 있음". */
export function occupancy(agents) {
  if (agents.length === 0) return '비어 있음'
  const mains = agents.filter((agent) => agent.parentId === null).length
  const subs = agents.length - mains
  const agentsText = counted(mains, '에이전트', '명')
  return subs ? `${agentsText} · ${counted(subs, '서브에이전트', '명')}` : agentsText
}

/**
 * The marker for the subagents a crowded agent has no room to show: "+3", spelled out as
 * "서브에이전트 3명 더".
 *
 * @returns {{ short: string, full: string }}
 */
export function hiddenSubagents(count) {
  return { short: `+${count}`, full: `${counted(count, '서브에이전트', '명')} 더` }
}

/** "turbo-waffle · build-box"; the host is left out for this machine. */
export function roomTitle(room) {
  return room.host && room.host !== 'local' ? `${room.name} · ${room.host}` : room.name
}

/** What the choice that gives each room a theme of its own is called. */
export const RANDOM_THEME_LABEL = '무작위'

const themeOptions = (themes) => themes.map((theme) => [theme.id, theme.name])

/** What the default theme is called: "무작위", a theme's name, or the id of one that is gone. */
export function defaultThemeName(state) {
  if (state.theme === RANDOM_THEME) return RANDOM_THEME_LABEL
  return state.themes.find((theme) => theme.id === state.theme)?.name ?? state.theme
}

/**
 * The choices for the default theme: Random first, then every theme.
 *
 * @returns {[value: string, label: string][]}
 */
export function defaultThemeOptions(state) {
  return [[RANDOM_THEME, RANDOM_THEME_LABEL], ...themeOptions(state.themes)]
}

/**
 * The choices for one room: "기본(무작위)" or "기본(<theme name>)" under the empty value, then
 * every theme.
 *
 * @returns {[value: string, label: string][]}
 */
export function roomThemeOptions(state) {
  return [['', `기본(${defaultThemeName(state)})`], ...themeOptions(state.themes)]
}

/** What is shown instead of the rooms when no theme loaded for the default. */
export function themeLoadFailure(state) {
  if (state.theme === RANDOM_THEME) return '테마를 하나도 불러오지 못했습니다.'
  return `"${state.theme}" 테마를 불러오지 못했습니다.`
}

// The game. Its wording is kept here with the rest; the game's own facts come from the view state.

/** The game's tabs. */
export const GAME_TAB_LABEL = {
  rooms: '방',
  party: '파티',
  chest: '상자',
  camp: '정착지',
  skills: '기술',
  market: '시장',
  world: '세계',
  roadmap: '지도'
}
/** The icon beside each tab's name, from game-icons.js. */
export const GAME_TAB_ICON = {
  rooms: 'tab-rooms',
  party: 'tab-party',
  chest: 'tab-chest',
  camp: 'campfire',
  skills: 'star',
  market: 'coin',
  world: 'tab-bestiary',
  roadmap: 'tab-dungeon'
}
export const GAME_TABS_NAME = '게임 화면'

/** The small marker by the tabs, and what it means, when token totals are not reported. */
export const ESTIMATED_MARKER = '추정'
export const ESTIMATED_NOTE =
  '이 Orca는 아직 토큰 합계를 알려 주지 않아 진행도를 작업 시간으로 추정합니다.'

/**
 * What the Arsenal and Skills tabs say when the game cannot run.
 *
 * @param {string} status the view state's `game.status`
 * @returns {{ title: string, lines: string[] }}
 */
export function gameUnavailable(status) {
  const rooms = '방은 평소대로 동작합니다.'
  if (status === 'needs-permission') {
    return {
      title: '게임이 토큰을 세야 합니다',
      lines: [
        '게임 모드는 세션이 쓴 토큰을 진행도로 바꿉니다. 토큰을 세려면 플러그인이 이 컴퓨터의 ' +
          '세션 기록을 읽는 Orca 권한이 필요합니다. 각 세션의 토큰 합계만 읽고, 대화나 파일은 ' +
          '읽지 않습니다.',
        '권한은 Orca 플러그인 설정에서 줄 수 있고, 게임 모드도 그곳에서 끌 수 있습니다.',
        rooms
      ]
    }
  }
  if (status === 'unsupported') {
    return {
      title: '게임을 시작하지 못했습니다',
      lines: ['콘텐츠 파일을 불러오지 못했습니다. 플러그인을 다시 설치하면 돌아옵니다.', rooms]
    }
  }
  if (status === 'loading-save') {
    return { title: '저장된 게임 여는 중', lines: ['곧 진행 상황이 나타납니다.', rooms] }
  }
  if (status === 'newer-save') {
    return {
      title: '더 새 버전에서 저장한 게임입니다',
      lines: ['계속하려면 Agent Center를 업데이트하세요. 저장 파일은 바뀌지 않았습니다.', rooms]
    }
  }
  return { title: '게임이 실행되고 있지 않습니다', lines: ['게임 모드는 켜져 있지만 지금은 게임을 실행할 수 없습니다.', rooms] }
}

const ACTION_NAMES = {
  prestigeSkill: '환생',
  upgradeItem: '강화',
  buyGroupUpgrade: '구매',
  moveRoomToWorld: '방 옮기기',
  resetWorld: '초기화',
  rebalanceSkills: '재분배',
  setActiveRelic: '활성 유물 변경',
  setAutoSpend: '자동 사용 변경',
  setTravel: '장면 설정 변경',
  setKeepTitles: '칭호 설정 변경',
  exportSave: '내보내기',
  importSave: '가져오기',
  moveOrphanItems: '아이템 옮기기',
  sendItem: '아이템 보내기',
  sendRelic: '유물 보내기',
  setEquipment: '장비 변경',
  bestGear: '최적 장비',
  sellMaterial: '판매',
  tradeMaterial: '거래',
  buyStallOffer: '구매',
  setPartyTitle: '칭호 변경',
  enterInstance: '던전 입장',
  chooseBoon: '축복 선택',
  recallParty: '파티 불러오기',
  setRoomTrade: '방의 채집 변경',
  setCharacterTrade: '캐릭터의 채집 변경',
  markSummarySeen: '요약 읽음 표시',
  traitAction: '특성 거래'
}

/**
 * "강화가 처리되지 않았습니다. 잠시 후 다시 시도하세요.", or with the worker's reason when it gave
 * one a person can act on: "가져오기가 처리되지 않았습니다: 저장 파일이 손상됐습니다…".
 *
 * @param {string} action
 * @param {string} [reason]
 */
export function gameActionFailed(action, reason = '') {
  const name = ACTION_NAMES[action] ?? '그 작업'
  if (reason) return `${josa(name, '이/가')} 처리되지 않았습니다: ${reason.replace(/[.\s]+$/, '')}.`
  return `${josa(name, '이/가')} 처리되지 않았습니다. 잠시 후 다시 시도하세요.`
}

/** What is said when the worker took an action but nothing changed, such as an unpaid upgrade. */
export function gameActionUnchanged(action) {
  return `${ACTION_NAMES[action] ?? '그 작업'}: 바뀐 것이 없습니다. 이 화면을 그린 뒤 게임이 이미 진행됐습니다.`
}

/** The four classes, by their id in the game. */
export const CLASS_LABEL = { physical: '전사', magical: '마법사', defense: '수호자', support: '치유사' }

/** Work and gathering skills; a gathering trade is called by its skill. */
export const SKILL_LABEL = {
  forge: '단조',
  lore: '학식',
  engineering: '공학',
  arcana: '비전',
  command: '지휘',
  mining: '채광',
  fishing: '낚시',
  farming: '농사',
  woodcutting: '벌목',
  hunting: '사냥',
  runecraft: '룬 제작'
}

/**
 * What a room's party is doing (see partyStatusOf in game-model.js), and the longer reason given
 * on hover. A paused party says why in its label.
 */
export const PARTY_LABEL = {
  fighting: '전투 중',
  resting: '휴식 중',
  idle: '한가함',
  starting: '준비 중',
  waiting: '응답 대기',
  blocked: '에이전트 막힘'
}
const PARTY_REASON = {
  fighting: '작업 중인 에이전트가 싸우고 있습니다.',
  resting: '파티가 기력을 다 써서 쉬었다가 다시 싸웁니다.',
  idle: '작업 중인 에이전트가 없습니다. 한가한 캐릭터는 재료를 채집합니다.',
  starting: '파티가 막 꾸려졌습니다. 곧 첫 적이 나타납니다.',
  waiting: '에이전트가 응답을 기다리고 있어 이 방의 전투도 기다립니다.',
  blocked: '에이전트가 막혀 도움이 필요하므로 이 방의 전투도 기다립니다.'
}
/** What the band says where the monster would be, when there is none, by the party's status. */
const NO_MONSTER_LABEL = {
  idle: '파티 한가함, 채집 중',
  starting: '적이 다가옵니다',
  waiting: '전투 보류',
  blocked: '전투 보류'
}

const MONSTER_KIND_LABEL = { common: '보통', armored: '중갑', ethereal: '영체', boss: '보스' }
const AFFIX_LABEL = {
  regenerating: '재생',
  enraged: '격노',
  thorny: '가시',
  swift: '신속',
  armored: '중갑',
  ethereal: '영체'
}

const labelOf = (table, id) => table[id] ?? id ?? ''
export const classLabel = (classId) => labelOf(CLASS_LABEL, classId)
export const skillLabel = (skillId) => labelOf(SKILL_LABEL, skillId)
export const partyLabel = (party) => labelOf(PARTY_LABEL, party)
export const partyReason = (party) => PARTY_REASON[party] ?? ''

/** "웨이브 15". */
export const waveLabel = (wave) => `웨이브 ${wave}`

/** "2/16" kills towards the next wave, spelled out as "웨이브 15 통과에 필요한 처치 16회 중 2회". */
export function waveKillsLabel({ wave, waveKills, killsToPass }) {
  return {
    short: `${waveKills}/${killsToPass}`,
    full: `웨이브 ${wave} 통과에 필요한 처치 ${killsToPass}회 중 ${waveKills}회`
  }
}

/** The word for each rank above a normal monster. */
const RANK_LABEL = {
  veteran: '노련',
  elite: '정예',
  champion: '투사',
  boss: '보스',
  legendary: '전설'
}

/** The rank word with the affix after it when there is one: "투사 · 가시". */
function rankWithAffix(monster, rank) {
  const word = RANK_LABEL[rank]
  return monster.affix ? `${word} · ${labelOf(AFFIX_LABEL, monster.affix)}` : word
}

/** The tag a monster wears above a normal one: "노련", "정예 · 가시", "보스", or null. */
export function monsterTag(monster) {
  const rank = monsterRank(monster)
  if (!monster || rank === 'normal') return null
  return rankWithAffix(monster, rank)
}

/**
 * The word a monster in a room wears over its health bar: its rank, or for an elite its affix
 * alone (the glow already says elite), or null for a normal monster.
 */
export function foeTag(monster) {
  const rank = monsterRank(monster)
  if (!monster || rank === 'normal') return null
  if (rank === 'elite') return labelOf(AFFIX_LABEL, monster.affix)
  return rankWithAffix(monster, rank)
}

/** What a monster in a room says under its health bar when its fight does not go on. */
const FOE_STATE = { resting: '파티 휴식 중', waiting: '보류', blocked: '보류', idle: '파티 자리 비움' }
export const foeState = (party) => FOE_STATE[party] ?? ''

/**
 * A monster's health as written: "412 / 3,430" when the worker sends the points, "12%" when it
 * sends only the share.
 *
 * @param {{ hp: number | null, maxHp: number | null, health: number }} fight
 * @param {(amount: number) => string} formatAmount
 * @param {(share: number) => string} formatShare
 */
export function healthText({ hp, maxHp, health }, formatAmount, formatShare) {
  return hp !== null && maxHp ? `${formatAmount(hp)} / ${formatAmount(maxHp)}` : formatShare(health)
}

/** "Lv 15". */
export const levelShort = (level) => `Lv ${level}`

/** What a screen reader says for a monster: "Iron-Bound Practice Dummy, 레벨 15, 중갑, 체력 12%". */
export function monsterDescription(monster, healthText) {
  const parts = [monster.name, `레벨 ${monster.level}`]
  if (monster.kind && monster.kind !== 'common' && monster.kind !== 'boss') {
    parts.push(labelOf(MONSTER_KIND_LABEL, monster.kind))
  }
  const rank = monsterRank(monster)
  if (rank !== 'normal') parts.push(RANK_LABEL[rank])
  if (monster.affix) parts.push(labelOf(AFFIX_LABEL, monster.affix))
  parts.push(`체력 ${healthText}`)
  return parts.join(', ')
}

/** What stands in for the monster's name while there is none: "파티 한가함, 채집 중". */
export const noMonsterLabel = (party) => NO_MONSTER_LABEL[party] ?? NO_MONSTER_LABEL.starting

/** The labels of a room's fight that are not the monster's. */
export const HEALTH_NAME = '체력'
export const STAMINA_NAME = '기력'
export const GUEST_MARK = '손님'

/** "낚시 중", what a character does while its agent is done. */
export const gatheringTrade = (trade) => `${skillLabel(trade)} 중`

/**
 * What a character's mark adds to its description: "레벨 9 치유사", "레벨 9 치유사, 낚시 중", or
 * "손님, 진행이 남지 않음".
 */
export function badgeDescription(badge) {
  if (badge.kind === 'guest') return '손님, 진행이 남지 않음'
  const base = `레벨 ${badge.level} ${classLabel(badge.classId)}`
  return badge.isGathering ? `${base}, ${gatheringTrade(badge.trade)}` : base
}

/** Materials, the work ones first, then the gathering ones. */
export const MATERIAL_LABEL = {
  bars: '주괴',
  pages: '문서',
  gears: '톱니',
  crystals: '수정',
  seals: '인장',
  ore: '광석',
  fish: '생선',
  crops: '작물',
  logs: '통나무',
  hides: '가죽',
  runes: '룬'
}
export const materialLabel = (id) => labelOf(MATERIAL_LABEL, id)

export const SLOT_LABEL = { weapon: '무기', outfit: '복장', tool: '도구' }
/** Attributes as they fit a narrow card; the full name is given with each. */
export const ATTRIBUTE_SHORT = {
  strength: '힘',
  arcane: '마력',
  agility: '민첩',
  precision: '정밀',
  resilience: '강인',
  medicine: '의술',
  luck: '행운'
}
export const ATTRIBUTE_LABEL = {
  strength: '힘',
  arcane: '마력',
  agility: '민첩',
  precision: '정밀',
  resilience: '강인',
  medicine: '의술',
  luck: '행운'
}
const DAMAGE_LABEL = { physical: '물리', magical: '마법' }
/** The group upgrades by the settlement's names for them (game/settlement.json). */
export const UPGRADE_LABEL = {
  campfire: '화덕', workbench: '작업장', runeCircle: '성소', storehouse: '창고', defences: '방어 시설'
}

/**
 * "주괴 120, 통나무 40".
 *
 * @param {{ id: string, amount: number }[]} entries
 * @param {(amount: number) => string} format
 */
export function materialsText(entries, format) {
  return entries.map(({ id, amount }) => `${materialLabel(id)} ${format(amount)}`).join(', ')
}

/** "주괴 115, 가죽 12 더 필요". */
export function missingText(entries, format) {
  return `${materialsText(entries, format)} 더 필요`
}

/** "2단계", an item's tier in words. */
const tierText = (tier) => `${tier}단계`

/** "무기 · 마법 · 2단계 · Lv 3". */
export function itemFacts(item) {
  const slot = labelOf(SLOT_LABEL, item.slot)
  return [slot, DAMAGE_LABEL[item.damageType], tierText(item.tier), levelShort(item.level)]
    .filter(Boolean)
    .join(' · ')
}

/** "2단계 · Lv 3". */
export const tierLevel = (item) => `${tierText(item.tier)} · ${levelShort(item.level)}`

/** "무기, 마법" or "복장": an item's slot as a word beside its icon. */
export function slotText(item) {
  const slot = labelOf(SLOT_LABEL, item.slot)
  return DAMAGE_LABEL[item.damageType] ? `${slot}, ${DAMAGE_LABEL[item.damageType]}` : slot
}

/** Who holds an item: "Fix checkout rounding가 사용 중", "사용 중", or "주인 없음: 다음에 들어오는 캐릭터가 가져감". */
export function holderText(name) {
  if (name === null) return '주인 없음: 다음에 들어오는 캐릭터가 가져감'
  return name ? `${josa(name, '이/가')} 사용 중` : '사용 중'
}

/** "Whittled Cudgel, 1단계 · Lv 0", or "없음" for an empty slot. */
export function equipmentText(item) {
  return item ? `${item.name}, ${tierLevel(item)}` : '없음'
}

/** "은퇴자 덕분에 채집 +10% (모두 20명 은퇴)". */
export function retireeBonusText(bonus, count, formatShare) {
  return `은퇴자 덕분에 채집 +${formatShare(bonus)} (모두 ${count}명 은퇴)`
}

/** "마법사 · Lv 10 · 주로 지휘". */
export function retireeFacts(retiree) {
  const skill = retiree.mainSkill ? `주로 ${skillLabel(retiree.mainSkill)}` : null
  return [classLabel(retiree.class), levelShort(retiree.level), skill]
    .filter(Boolean)
    .join(' · ')
}

export const ARSENAL = {
  room: '방',
  noRooms: '아직 게임에 참여한 방이 없습니다. 방은 첫 토큰을 쓰면 참여합니다.',
  autoSpend: '자동 사용',
  autoSpendHint: '세계가 비용을 낼 수 있을 때마다 쓸모 있는 강화 중 가장 싼 것을 삽니다.',
  spending: '지출',
  world: (worldId, level) => `세계 ${worldId} · ${levelShort(level)}`,
  materials: (worldId, level) => `코인과 재료 · 세계 ${worldId}, 레벨 ${level}`,
  characters: '캐릭터',
  noCharacters: '지금 이 방에는 아무도 없습니다. 에이전트가 여기서 작업하면 캐릭터가 들어옵니다.',
  levelProgress: (name) => `${name}의 다음 레벨까지 진행도`,
  guests: (count) => `${counted(count, '손님', '명')}: 전투를 돕지만 아무것도 남기지 않습니다.`,
  chestSlots: '상자 칸',
  noItems: '상자가 비어 있습니다. 파티가 전투에서 이기면 몬스터가 아이템을 떨어뜨립니다.',
  pickItem: '칸을 고르면 그 아이템을 보고, 강화하거나 다른 방으로 보낼 수 있습니다.',
  canUpgrade: '지금 강화 가능',
  chestLegend: 'T 단계 · +N 레벨 · ● 사용 중 · ▲ 지금 강화 가능',
  now: '현재',
  notBuilt: '아직 짓지 않음',
  heldBy: '사용자',
  effect: '효과',
  attributes: '능력치',
  equipment: '장비',
  chest: (shown, size) => (shown < size ? `상자 · 아이템 ${size}개 중 ${shown}개` : `상자 · 아이템 ${size}개`),
  upgrade: '강화',
  upgradeItem: (name) => `${name} 강화`,
  upgradeCost: (text) => `다음 레벨: ${text}`,
  nextLevel: '다음 레벨',
  cost: '비용',
  short: (amount) => `${amount} 부족`,
  attributesShort: (character) => `${character}의 능력치`,
  emptySlot: '없음',
  groupUpgrades: (worldId) => `공동 강화 · 세계 ${worldId}`,
  buy: '짓기',
  buyUpgrade: (name, level) => `${name} 레벨 ${level} 짓기`,
  retirees: '은퇴자',
  noRetirees: '아직 여기서 은퇴한 캐릭터가 없습니다. 캐릭터는 최대 레벨에 이르면 은퇴하고 보너스를 남깁니다.',
  moreRetirees: (count) => `그 밖에 이전 ${counted(count, '은퇴자', '명')}`,
  orphans: '남겨진 상자',
  orphansNote: '화면에서 사라진 방도 이 세계에 상자와 은퇴자를 남겨 둡니다. 이 방으로 옮기면 ' +
    '다시 쓸 수 있습니다.',
  orphanFacts: (orphan) => `${counted(orphan.chestSize, '아이템', '개')} · ${counted(orphan.retiredCount, '은퇴자', '명')}`,
  moveHere: '여기로 옮기기',
  moveHereLabel: (name, room) => `${josa(name, '이/가')} 남긴 것을 ${josa(room, '으로/로')} 옮기기`,
  moveQuestion: (orphan, room) => `${orphan.name}의 ${counted(orphan.chestSize, '아이템', '개')}와 ` +
    `${counted(orphan.retiredCount, '은퇴자', '명')}을 ${josa(room, '으로/로')} 옮길까요? 상자에 담을 수 있는 ` +
    `수를 넘는 같은 아이템은 재료로 분해되고, ${josa(orphan.name, '은/는')} 게임에서 빠집니다. 되돌릴 수 없습니다.`,
  moveConfirm: (room) => `${josa(room, '으로/로')} 옮기기`,
  title: (title) => `옛 제목 "${title}"`
}

/** The Arsenal's sections, as their tabs name them. */

/** "T3", a tier as the corner of a slot shows it. */
export const tierShort = (tier) => `T${tier}`
/** "+4", an upgrade level as the corner of a slot shows it. */
export const levelPlus = (level) => `+${level}`

/**
 * What a chest slot says to a screen reader and in its tooltip: "Whittled Cudgel: 무기, 물리,
 * 1단계, +0, Fix login이 사용 중. 지금 강화 가능".
 *
 * @param {{ name: string, slot: string, damageType?: string | null, tier: number, level: number }} item
 * @param {string | null} holder the holder's name, '' for one not on screen, null for a free item
 * @param {boolean} canUpgrade
 */
export function itemSlotLabel(item, holder, canUpgrade) {
  const who = holder === null ? '주인 없음' : holder ? `${josa(holder, '이/가')} 사용 중` : '사용 중'
  const base = `${item.name}: ${slotText(item)}, ${tierText(item.tier)}, ${levelPlus(item.level)}, ${who}`
  return canUpgrade ? `${base}. 지금 강화 가능` : base
}

/** "무기: Whittled Cudgel, 1단계, +0", or "무기: 없음", for a character's slot. */
export function equipmentSlotLabel(slot, item) {
  const slotName = labelOf(SLOT_LABEL, slot)
  if (!item) return `${slotName}: 없음`
  return `${slotName}: ${item.name}, ${tierText(item.tier)}, ${levelPlus(item.level)}`
}

/** What an item adds, by slot, with its factor filled in: "타격 ×1.33". */
const ITEM_EFFECT = {
  weapon: (factor) => `타격 ${factor}`,
  outfit: (factor) => `복장 위력 ${factor}, 기력이 더 많아짐`,
  tool: (factor) => `채집 ${factor}`
}
export function itemEffectText(slot, factorText) {
  return (ITEM_EFFECT[slot] ?? ((factor) => factor))(factorText)
}

/**
 * A material tile of the strip as a screen reader hears it: "주괴 60", and when a price on
 * screen is short of it, "주괴 60, 부족: 가격 하나에 70 더 필요".
 *
 * @param {string} id
 * @param {string} amountText
 * @param {null | { prices: number, mostText: string }} short
 */
export function materialTileLabel(id, amountText, short) {
  const base = `${materialLabel(id)} ${amountText}`
  if (!short) return base
  const who = short.prices === 1 ? '가격 하나에' : `가격 ${short.prices}개에 최대`
  return `${base}, 부족: ${who} ${short.mostText} 더 필요`
}

/** "전사 · Lv 9", the class and level of a living character. */
export function characterFacts(character) {
  return `${classLabel(character.class)} · ${levelShort(character.level)}`
}

/** What each skill is grown by and what it does, in one line. Engineering's factor is filled in. */
const WORK_SKILL_EFFECT = {
  forge: '에이전트가 코드를 쓰는 동안 성장, 물리 공격 강화',
  arcana: '에이전트가 생각하는 동안 성장, 마법 공격 강화',
  lore: '에이전트가 읽는 동안 성장, 수호자 강화',
  command: '에이전트가 위임하는 동안 성장, 치유사 강화'
}
const TRADE_MATERIAL = {
  mining: 'ore',
  fishing: 'fish',
  farming: 'crops',
  woodcutting: 'logs',
  hunting: 'hides',
  runecraft: 'runes'
}
/** The material a gathering trade yields, or null. */
export const tradeMaterial = (skillId) => (Object.hasOwn(TRADE_MATERIAL, skillId) ? TRADE_MATERIAL[skillId] : null)

/**
 * What a skill does, in one line: "에이전트가 코드를 쓰는 동안 성장, 물리 공격 강화".
 *
 * @param {string} skillId
 * @param {string} attackSpeed the party's attack speed as written, for Engineering: "×1.11"
 */
export function skillEffect(skillId, attackSpeed) {
  if (skillId === 'engineering') return `에이전트가 명령을 실행하는 동안 성장, 공격 속도(현재 ${attackSpeed})`
  if (WORK_SKILL_EFFECT[skillId]) return WORK_SKILL_EFFECT[skillId]
  const material = TRADE_MATERIAL[skillId]
  return material ? `이 채집을 맡은 한가한 캐릭터가 ${josa(materialLabel(material), '을/를')} 모음` : ''
}

/** Stars as shown, "★★", or "★×7" when there are many, with the words for screen readers. */
export function starsLabel(stars) {
  if (!stars) return { short: '', full: '' }
  return { short: stars > 5 ? `★×${stars}` : '★'.repeat(stars), full: counted(stars, '별', '개') }
}

/** "실효 102" for a skill with stars, whose level alone undersells it; '' otherwise. */
export const effectiveText = (skill) => (skill.stars ? `실효 ${skill.effectiveLevel}` : '')

/** "Lv 27", or "Lv 3 · 실효 102" once a skill has stars. */
export function skillLevelText(skill) {
  const level = levelShort(skill.level)
  return skill.stars ? `${level} · 실효 ${skill.effectiveLevel}` : level
}

/** What prestiging a skill does, said before it is done. */
export function prestigeQuestion(skill) {
  const name = skillLabel(skill.id)
  return `${josa(name, '이/가')} 레벨 1로 돌아가고 별을 하나 얻습니다(모두 ${counted(skill.stars + 1, '별', '개')}). ` +
    `약해지는 것은 없습니다. 실효 레벨은 ${josa(String(skill.effectiveLevel), '으로/로')} 유지되고, ` +
    '최대 레벨에서 쌓아 둔 경험치가 다시 들어가며, 별이 늘수록 더 빨리 자랍니다.'
}

export const SKILLS = {
  world: '세계',
  worldLevel: (level) => `세계 레벨 ${level}`,
  worldLevelName: '세계 레벨',
  worldNote: '다섯 작업 기술의 평균입니다. 몬스터와 가격이 이 값을 따릅니다.',
  attackSpeed: (speed) => `공격 속도 ${speed}`,
  work: '작업 기술',
  workNote: '에이전트가 쓰는 토큰으로 자라며, 토큰을 무엇에 썼는지에 따라 자라는 기술이 다릅니다.',
  gathering: '채집 기술',
  gatheringNote: '한가한 캐릭터가 채집하는 동안 자랍니다.',
  progress: (name) => `${name}의 다음 레벨까지 진행도`,
  attackSpeedName: '공격 속도',
  attackSpeedNote: '파티가 공격하는 빈도이며, 공학이 정합니다.',
  atCap: '최대 레벨',
  prestige: '환생',
  prestigeSkill: (skillId) => `${skillLabel(skillId)} 환생`,
  confirmPrestige: (skillId) => `${skillLabel(skillId)} 환생`
}

/** What the game's events say as they play over a room. */
export const EFFECT = {
  damage: (amount) => `−${amount}`,
  mend: '+',
  defeated: (count) => (count > 1 ? `처치 ×${count}` : '처치!'),
  loot: (text) => `+ ${text}`,
  level: (level) => `레벨 ${level}!`,
  retired: (name, level) => `${josa(name, '이/가')} 레벨 ${level}에 은퇴`,
  arrived: (name, items) =>
    (items.length ? `${name} 도착, ${josa(items.join(', '), '을/를')} 가져감` : `${name} 도착`),
  found: (name) => `${name} 발견`,
  upgraded: (name, level) => `${name} 강화: Lv ${level}`,
  built: (name, level) => `${name} 레벨 ${level} 건설`
}

/** A name for an item id the state has no name for: "ashwood-wand" becomes "Ashwood wand". */
export function nameFromId(id) {
  const words = String(id ?? '').split('-').filter(Boolean)
  const text = words.join(' ')
  return text ? text[0].toUpperCase() + text.slice(1) : ''
}
