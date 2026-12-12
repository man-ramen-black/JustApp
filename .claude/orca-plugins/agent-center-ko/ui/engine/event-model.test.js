import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { eventEffectText, eventLines, goalText, rewardText, timeLeftText, timeLeftWords, weekDatesText } from './event-labels.js'
import { calendarButtonModel, comingWeeks, eventIconUrl, markerModel, thisWeekModel } from './event-model.js'

const events = JSON.parse(readFileSync(new URL('../../game/events.json', import.meta.url), 'utf8')).events
const HOUR = 3_600_000

/** A world's weekly event as the view state gives it. */
function weekly(extra = {}) {
  return {
    week: '2026-W47',
    startsAt: Date.UTC(2026, 10, 16),
    endsAt: 0,
    msLeft: 3 * 24 * HOUR + 4 * HOUR,
    id: 'howling-moon',
    name: 'The Howling Moon',
    kind: 'race',
    flavour: 'The moon hangs low.',
    race: 'werewolf',
    raceName: '늑대인간',
    city: null,
    cityName: null,
    effects: [{ effect: 'raceDamage', scope: 'world', amount: 0.03, races: ['werewolf'] }],
    goal: { kind: 'race', count: 40, progress: 12, done: false },
    reward: { hides: 1200, seals: 980 },
    next: {
      week: '2026-W48', id: 'clear-skies', name: 'Clear Skies', kind: 'season', flavour: 'Dry roads.', race: null,
      raceName: null, city: null, cityName: null, effects: [{ effect: 'restTime', scope: 'world', amount: 3 }],
      goal: { kind: 'kills', count: 250 }
    },
    upcoming: [
      { week: '2026-W48', startsAt: Date.UTC(2026, 10, 23), id: 'clear-skies', name: 'Clear Skies', kind: 'season' },
      { week: '2026-W49', startsAt: Date.UTC(2026, 10, 30), id: 'bone-tide', name: 'Bone Tide', kind: 'race' }
    ],
    ...extra
  }
}

test('time left reads as a person says it', () => {
  assert.equal(timeLeftText(3 * 24 * HOUR + 4 * HOUR), '3일 4시간 남음')
  assert.equal(timeLeftText(2 * 24 * HOUR), '2일 남음')
  assert.equal(timeLeftText(5 * HOUR + 10), '5시간 남음')
  assert.equal(timeLeftText(20 * 60_000), '1시간 미만 남음')
  assert.equal(timeLeftText(0), '곧 끝남')
})

test('every shipped event says what each of its effects does', () => {
  for (const event of events) {
    for (const effect of event.effects) assert.notEqual(eventEffectText(effect, { werewolf: '늑대인간' }), '', event.id)
  }
  assert.equal(eventEffectText({ effect: 'characterXp', amount: 0.025 }), '모든 캐릭터 경험치 +2.5%')
  assert.equal(eventEffectText({ effect: 'gatherYield', amount: 0.075, materials: ['logs'] }), '채집으로 얻는 통나무 +7.5%')
})

test('a race week says its race comes twice as often, and a festival names its city', () => {
  const lines = eventLines(weekly())
  assert.equal(lines[0], '늑대인간이 두 배 자주 나오고 도감 점수를 1.5배 줍니다')
  assert.equal(lines[1], '늑대인간에게 주는 피해 +3%')
  const fair = eventLines({ kind: 'festival', cityName: '황금방앗간', effects: [] })
  assert.deepEqual(fair, ['황금방앗간이 축제를 엽니다'])
})

test('goals and rewards in words', () => {
  assert.equal(goalText({ kind: 'race', count: 40 }, '늑대인간'), '늑대인간 40마리 처치')
  assert.equal(goalText({ kind: 'bosses', count: 1 }), '보스 1마리 처치')
  assert.equal(goalText({ kind: 'bosses', count: 2 }), '보스 2마리 처치')
  assert.equal(goalText({ kind: 'elites', count: 20 }), '정예 또는 투사 20마리 처치')
  assert.equal(goalText({ kind: 'kills', count: 300 }), '몬스터 300마리 처치')
  assert.equal(rewardText({ hides: 1200, seals: 980 }), '가죽 1,200과 인장 980')
})

test('the calendar\'s current week shows the event, its dates, its goal\'s share and next week\'s, and nothing before the first round', () => {
  const banner = thisWeekModel({ weekly: weekly() })
  assert.equal(banner.name, 'The Howling Moon')
  assert.equal(banner.kindLabel, '종족 주간')
  assert.equal(banner.timeLeft, '3일 4시간 남음')
  assert.equal(banner.dates, '11월 16일 – 22일')
  assert.equal(banner.goal.share, 0.3)
  assert.equal(banner.reward, '보상: 가죽 1,200과 인장 980')
  assert.equal(banner.next.name, 'Clear Skies')
  assert.equal(banner.next.goal, '몬스터 250마리 처치')
  assert.equal(thisWeekModel({ weekly: null }), null)
  assert.equal(thisWeekModel(null), null)
  const done = thisWeekModel({ weekly: weekly({ goal: { kind: 'race', count: 40, progress: 40, done: true } }) })
  assert.equal(done.goal.done, true)
  assert.equal(done.reward, '목표 달성, 보상 지급됨')
})

test('the room\'s marker names the event, the time left and the goal', () => {
  const marker = markerModel({ weekly: weekly() })
  assert.equal(marker.kind, 'race')
  assert.equal(marker.label, '이번 주 이벤트: The Howling Moon, 3일 4시간 남음; 목표 12/40')
  assert.equal(markerModel({}), null)
  assert.equal(eventIconUrl('/base/', 'race'), '/base/ui/art/events/race.png')
})

test('time left and a week\'s dates in words', () => {
  assert.equal(timeLeftWords(4 * 24 * HOUR + 9 * HOUR), '4일 9시간 남음')
  assert.equal(timeLeftWords(24 * HOUR + HOUR), '1일 1시간 남음')
  assert.equal(timeLeftWords(5 * HOUR), '5시간 남음')
  assert.equal(weekDatesText(Date.UTC(2026, 10, 30)), '11월 30일 – 12월 6일')
  assert.equal(weekDatesText(Date.UTC(2026, 11, 28)), '12월 28일 – 1월 3일')
})

test('the calendar button says the event, the goal and the time left, and its bar the goal\'s share', () => {
  const model = calendarButtonModel({ weekly: weekly() })
  assert.equal(model.label, '이번 주: The Howling Moon, 목표 12/40, 3일 4시간 남음')
  assert.equal(model.name, 'The Howling Moon')
  assert.equal(model.kind, 'race')
  assert.equal(model.share, 0.3)
  assert.equal(model.done, false)
  const done = calendarButtonModel({ weekly: weekly({ goal: { kind: 'race', count: 40, progress: 40, done: true } }) })
  assert.equal(done.label, '이번 주: The Howling Moon, 목표 달성, 3일 4시간 남음')
  assert.equal(done.done, true)
  assert.equal(calendarButtonModel({}), null)
})

test('the coming weeks each have their dates, event and kind', () => {
  assert.deepEqual(comingWeeks({ weekly: weekly() }), [
    { week: '2026-W48', dates: '11월 23일 – 29일', id: 'clear-skies', name: 'Clear Skies', kind: 'season', kindLabel: '계절' },
    { week: '2026-W49', dates: '11월 30일 – 12월 6일', id: 'bone-tide', name: 'Bone Tide', kind: 'race', kindLabel: '종족 주간' }
  ])
  assert.deepEqual(comingWeeks({ weekly: null }), [])
})
