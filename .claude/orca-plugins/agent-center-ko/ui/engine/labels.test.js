import { test } from 'node:test'
import assert from 'node:assert/strict'
import { ICONS } from './game-icons.js'
import { GAME_TABS } from './game-model.js'
import {
  ARSENAL,
  GAME_TAB_ICON,
  GAME_TAB_LABEL,
  activityLabel,
  actorDescription,
  agoText,
  defaultThemeOptions,
  finishedNote,
  hiddenSubagents,
  noMonsterLabel,
  occupancy,
  partyLabel,
  partyReason,
  roomThemeOptions,
  roomTitle,
  since,
  subagentOf,
  themeLoadFailure
} from './labels.js'
import { RANDOM_THEME } from './room-themes.js'

const themes = [
  { id: 'meadow', name: 'Meadow' },
  { id: 'harbour', name: 'Harbour' }
]

test('since rounds to minutes, then hours', () => {
  const now = 10 * 60 * 60_000
  assert.equal(since(now - 20_000, now), '방금')
  assert.equal(since(now - 4 * 60_000, now), '4분 전')
  assert.equal(since(now - 150 * 60_000, now), '2시간 전')
})

test('since never goes negative for a timestamp in the future', () => {
  assert.equal(since(5_000, 0), '방금')
  assert.equal(agoText(5_000, 0), '0초 전')
})

test('since counts whole days after a day', () => {
  const now = 10 * 24 * 60 * 60_000
  assert.equal(since(now - 23 * 60 * 60_000, now), '23시간 전')
  assert.equal(since(now - 24 * 60 * 60_000, now), '1일 전')
  assert.equal(since(now - 80 * 60 * 60_000, now), '3일 전')
})

test('the time on a finished agent counts the first minute in seconds, then as since does', () => {
  const now = 10 * 24 * 60 * 60_000
  assert.equal(agoText(now - 35_000, now), '35초 전')
  assert.equal(agoText(now - 59_000, now), '59초 전')
  assert.equal(agoText(now - 60_000, now), '1분 전')
  assert.equal(agoText(now - 12 * 60_000, now), '12분 전')
  assert.equal(agoText(now - 150 * 60_000, now), '2시간 전')
  assert.equal(agoText(now - 3 * 24 * 60 * 60_000, now), '3일 전')
})

test('a finished agent not looked at yet has a note with its finish time and the first line of its last answer', () => {
  assert.deepEqual(finishedNote({ activity: 'done', since: 500, lastMessage: 'PR을 올렸습니다.' }), { since: 500, said: 'PR을 올렸습니다.' })
  assert.deepEqual(finishedNote({ activity: 'done', since: 500, lastMessage: null }), { since: 500, said: null })
})

test('a finished agent already looked at has a note with only its finish time', () => {
  assert.deepEqual(finishedNote({ activity: 'sleep', since: 500, lastMessage: 'PR을 올렸습니다.' }), { since: 500, said: null })
})

test('an agent that is not finished has no note', () => {
  for (const activity of ['write', 'read', 'run', 'think', 'delegate', 'wait', 'blocked']) {
    assert.equal(finishedNote({ activity, since: 500, lastMessage: '이전 답' }), null)
  }
})

test('occupancy counts agents and subagents separately', () => {
  const agent = { parentId: null }
  const sub = { parentId: 'a' }
  assert.equal(occupancy([]), '비어 있음')
  assert.equal(occupancy([agent]), '에이전트 1명')
  assert.equal(occupancy([agent, agent, sub]), '에이전트 2명 · 서브에이전트 1명')
})

test('the room title leaves the host out for this machine', () => {
  assert.equal(roomTitle({ name: 'storefront', host: 'local' }), 'storefront')
  assert.equal(roomTitle({ name: 'storefront', host: null }), 'storefront')
  assert.equal(roomTitle({ name: 'turbo-waffle', host: 'build-box' }), 'turbo-waffle · build-box')
})

test('an activity without a label shows as its own name', () => {
  assert.equal(activityLabel('write'), '코드 작성 중')
  assert.equal(activityLabel('juggle'), 'juggle')
})

test('the default theme can be Random or any theme, with Random listed first', () => {
  assert.deepEqual(defaultThemeOptions({ theme: 'meadow', themes }), [
    [RANDOM_THEME, '무작위'],
    ['meadow', 'Meadow'],
    ['harbour', 'Harbour']
  ])
})

test("a room's choices start with the default and say which theme that is", () => {
  assert.deepEqual(roomThemeOptions({ theme: 'harbour', themes }), [
    ['', '기본(Harbour)'],
    ['meadow', 'Meadow'],
    ['harbour', 'Harbour']
  ])
})

test("a room's choices say when the default is Random", () => {
  assert.equal(roomThemeOptions({ theme: RANDOM_THEME, themes })[0][1], '기본(무작위)')
})

test('a default theme that is gone shows as its id', () => {
  assert.equal(roomThemeOptions({ theme: 'gone', themes })[0][1], '기본(gone)')
})

test('a failed load names the default theme, or says none loaded under Random', () => {
  assert.equal(themeLoadFailure({ theme: 'meadow', themes }), '"meadow" 테마를 불러오지 못했습니다.')
  assert.equal(themeLoadFailure({ theme: RANDOM_THEME, themes }), '테마를 하나도 불러오지 못했습니다.')
})

test('a subagent is described by the agent it works for', () => {
  assert.equal(subagentOf('Fix checkout rounding'), 'Fix checkout rounding의 서브에이전트')
  assert.equal(subagentOf(undefined), '서브에이전트')
})

test('a character is announced by name and activity, a subagent with its parent as well', () => {
  const main = { name: 'Search filters', activity: 'run', parentId: null }
  const sub = { name: 'Explore', activity: 'read', parentId: 'pane-1' }
  assert.equal(actorDescription(main), 'Search filters: 명령 실행 중')
  assert.equal(actorDescription(sub, 'Search filters'), 'Explore: 파일 읽는 중, Search filters의 서브에이전트')
})

test('the marker for subagents that are not shown counts them', () => {
  assert.deepEqual(hiddenSubagents(1), { short: '+1', full: '서브에이전트 1명 더' })
  assert.deepEqual(hiddenSubagents(4), { short: '+4', full: '서브에이전트 4명 더' })
})

test('kills towards the next wave are short on screen and spelled out for screen readers', async () => {
  const { waveKillsLabel } = await import('./labels.js')
  assert.deepEqual(waveKillsLabel({ wave: 15, waveKills: 2, killsToPass: 16 }), {
    short: '2/16',
    full: '웨이브 15 통과에 필요한 처치 16회 중 2회'
  })
  assert.equal(waveKillsLabel({ wave: 3, waveKills: 0, killsToPass: 1 }).full, '웨이브 3 통과에 필요한 처치 1회 중 0회')
})

test('every rank above normal wears a tag, and an affixed one names its affix', async () => {
  const { monsterTag } = await import('./labels.js')
  assert.equal(monsterTag({ kind: 'common', affix: null }), null)
  assert.equal(monsterTag({ kind: 'boss', affix: null }), '보스')
  assert.equal(monsterTag({ kind: 'armored', affix: 'thorny' }), '정예 · 가시')
  assert.equal(monsterTag({ kind: 'common', rank: 'veteran', affix: null }), '노련')
  assert.equal(monsterTag({ kind: 'common', rank: 'champion', affix: 'swift' }), '투사 · 신속')
  assert.equal(monsterTag({ kind: 'boss', rank: 'legendary', affix: 'enraged' }), '전설 · 격노')
})

test('over its health bar an elite wears its affix, the other ranks their word', async () => {
  const { foeTag } = await import('./labels.js')
  assert.equal(foeTag({ kind: 'common', rank: 'normal', affix: null }), null)
  assert.equal(foeTag({ kind: 'common', rank: 'elite', affix: 'thorny' }), '가시')
  assert.equal(foeTag({ kind: 'common', rank: 'veteran', affix: null }), '노련')
  assert.equal(foeTag({ kind: 'boss', rank: 'boss', affix: null }), '보스')
})

test('a monster is described with its level, kind, rank, affix and health', async () => {
  const { monsterDescription } = await import('./labels.js')
  const monster = { name: 'Practice Dummy', kind: 'armored', affix: 'swift', level: 15 }
  const expected = 'Practice Dummy, 레벨 15, 중갑, 정예, 신속, 체력 12%'
  assert.equal(monsterDescription(monster, '12%'), expected)
  const boss = { name: 'Morvash, the Bog Tyrant', kind: 'boss', rank: 'legendary', affix: 'thorny', level: 30 }
  assert.equal(monsterDescription(boss, '80%'), 'Morvash, the Bog Tyrant, 레벨 30, 전설, 가시, 체력 80%')
})

test('a character\'s mark adds its level and class, or that it is a guest', async () => {
  const { badgeDescription } = await import('./labels.js')
  const member = { kind: 'member', level: 9, classId: 'support', isGathering: false }
  assert.equal(badgeDescription(member), '레벨 9 치유사')
  assert.equal(
    badgeDescription({ kind: 'member', level: 2, classId: 'magical', trade: 'fishing', isGathering: true }),
    '레벨 2 마법사, 낚시 중'
  )
  assert.equal(badgeDescription({ kind: 'guest' }), '손님, 진행이 남지 않음')
})

test('what is missing for a purchase is said in words', async () => {
  const { missingText, materialsText } = await import('./labels.js')
  const entries = [{ id: 'bars', amount: 115 }, { id: 'hides', amount: 12 }]
  assert.equal(missingText(entries, String), '주괴 115, 가죽 12 더 필요')
  assert.equal(materialsText(entries, String), '주괴 115, 가죽 12')
})

test('an item says its slot, damage type, tier and level, and who holds it', async () => {
  const { holderText, itemFacts } = await import('./labels.js')
  const wand = { slot: 'weapon', damageType: 'magical', tier: 2, level: 3 }
  assert.equal(itemFacts(wand), '무기 · 마법 · 2단계 · Lv 3')
  assert.equal(itemFacts({ slot: 'tool', damageType: null, tier: 1, level: 0 }), '도구 · 1단계 · Lv 0')
  assert.equal(holderText('Search filters'), 'Search filters가 사용 중')
  assert.equal(holderText(null), '주인 없음: 다음에 들어오는 캐릭터가 가져감')
  assert.equal(holderText(''), '사용 중')
})

test('a retiree shows its class, level and main skill', async () => {
  const { retireeFacts } = await import('./labels.js')
  const retiree = { class: 'magical', level: 10, mainSkill: 'command' }
  assert.equal(retireeFacts(retiree), '마법사 · Lv 10 · 주로 지휘')
  assert.equal(retireeFacts({ class: 'defense', level: 2, mainSkill: null }), '수호자 · Lv 2')
})

test('each work skill says what grows it and what it strengthens, Engineering with its factor', async () => {
  const { skillEffect } = await import('./labels.js')
  assert.match(skillEffect('forge', '×1.00'), /코드를 쓰는.*물리 공격/)
  assert.match(skillEffect('arcana', '×1.00'), /마법 공격/)
  assert.match(skillEffect('engineering', '×1.11'), /공격 속도\(현재 ×1\.11\)/)
  assert.match(skillEffect('fishing', '×1.00'), /생선을 모음/)
})

test('stars are drawn one by one, and counted past five', async () => {
  const { starsLabel } = await import('./labels.js')
  assert.deepEqual(starsLabel(0), { short: '', full: '' })
  assert.deepEqual(starsLabel(2), { short: '★★', full: '별 2개' })
  assert.equal(starsLabel(7).short, '★×7')
})

test('the prestige question says what is kept', async () => {
  const { prestigeQuestion } = await import('./labels.js')
  const question = prestigeQuestion({ id: 'forge', stars: 1, effectiveLevel: 198 })
  assert.match(question, /^단조가 레벨 1로/)
  assert.match(question, /모두 별 2개/)
  assert.match(question, /실효 레벨은 198로 유지/)
})

test('a paused party says why in a few words, and its reason in full', () => {
  assert.equal(partyLabel('waiting'), '응답 대기')
  assert.equal(partyLabel('blocked'), '에이전트 막힘')
  assert.match(partyReason('blocked'), /막혀/)
  assert.match(partyReason('waiting'), /응답을 기다리고/)
})

test('with no monster the band says what the party does instead of a missing foe', () => {
  assert.equal(noMonsterLabel('idle'), '파티 한가함, 채집 중')
  assert.equal(noMonsterLabel('starting'), '적이 다가옵니다')
  assert.equal(noMonsterLabel('waiting'), '전투 보류')
  assert.equal(noMonsterLabel('blocked'), '전투 보류')
  for (const party of ['idle', 'starting', 'waiting', 'blocked', 'fighting', 'resting']) {
    assert.notEqual(partyLabel(party), '일시 정지')
    assert.ok(partyLabel(party))
  }
})

test('a chest slot says its item, slot, tier, level and holder, and when it can be upgraded', async () => {
  const { itemSlotLabel } = await import('./labels.js')
  const wand = { name: 'Ashwood Wand', slot: 'weapon', damageType: 'magical', tier: 2, level: 3 }
  const facts = 'Ashwood Wand: 무기, 마법, 2단계, +3'
  assert.equal(itemSlotLabel(wand, 'Search filters', false), `${facts}, Search filters가 사용 중`)
  assert.equal(itemSlotLabel(wand, null, true), `${facts}, 주인 없음. 지금 강화 가능`)
  assert.equal(itemSlotLabel(wand, '', false), `${facts}, 사용 중`)
})

test("a character's slot names the slot and its item, or says it is empty", async () => {
  const { equipmentSlotLabel } = await import('./labels.js')
  const jerkin = { name: 'Padded Jerkin', tier: 1, level: 0 }
  assert.equal(equipmentSlotLabel('outfit', jerkin), '복장: Padded Jerkin, 1단계, +0')
  assert.equal(equipmentSlotLabel('tool', null), '도구: 없음')
})

test('what an item adds is said for its slot', async () => {
  const { itemEffectText } = await import('./labels.js')
  assert.equal(itemEffectText('weapon', '×1.10'), '타격 ×1.10')
  assert.equal(itemEffectText('tool', '×1.21'), '채집 ×1.21')
})

test('a material tile says its amount, and how short the prices on screen are of it', async () => {
  const { materialTileLabel } = await import('./labels.js')
  assert.equal(materialTileLabel('bars', '60', null), '주괴 60')
  const short = { prices: 1, mostText: '130' }
  assert.equal(materialTileLabel('bars', '60', short), '주괴 60, 부족: 가격 하나에 130 더 필요')
  assert.equal(
    materialTileLabel('logs', '12 k', { prices: 2, mostText: '4,000' }),
    '통나무 12 k, 부족: 가격 2개에 최대 4,000 더 필요'
  )
})

test('a room left behind is described by its items and retirees, and the question names both rooms', () => {
  const orphan = { roomId: 'local:/work/fuzzy-anvil', name: 'fuzzy-anvil', chestSize: 1, retiredCount: 7 }
  assert.equal(ARSENAL.orphanFacts(orphan), '아이템 1개 · 은퇴자 7명')
  assert.match(ARSENAL.moveQuestion(orphan, 'cosmic-llama'), /^fuzzy-anvil의 .* cosmic-llama로 옮길까요\?/)
})

test('every game tab has a name and an icon', () => {
  for (const tab of GAME_TABS) {
    assert.ok(GAME_TAB_LABEL[tab], tab)
    assert.ok(ICONS[GAME_TAB_ICON[tab]], tab)
  }
})
