// 경과 시간 문구와 머리 위 표시 여부(완료 후, 작업 중, 대기·막힘) (원본에 없는 한국어 사본 전용 테스트)
import { assert, test } from 'orca/testing'
import { doneAgo, doneBase, elapsedLabel, headTime, pendingFor, workingFor } from './elapsed.js'

const NOW = 1_800_000_000_000

test('경과 시간은 초, 분, 시간 단위로 반올림해 표시', () => {
  assert.equal(elapsedLabel(NOW - 12_000, NOW), '12초')
  assert.equal(elapsedLabel(NOW - 59_400, NOW), '59초')
  assert.equal(elapsedLabel(NOW - 90_000, NOW), '2분')
  assert.equal(elapsedLabel(NOW - 59 * 60_000, NOW), '59분')
  // 59.5분은 60분으로 반올림되어 시간 단위로 넘어감
  assert.equal(elapsedLabel(NOW - 3_570_000, NOW), '1시간')
  assert.equal(elapsedLabel(NOW - 2 * 3_600_000, NOW), '2시간')
})

test('기준 시각이 없으면 빈 문자열, 미래 시각이면 0초', () => {
  assert.equal(elapsedLabel(0, NOW), '')
  assert.equal(elapsedLabel(undefined, NOW), '')
  assert.equal(elapsedLabel(NOW + 5_000, NOW), '0초')
})

test('완료 기준 시각은 상태 시작 시각이 먼저이고, 없으면 패널이 완료를 본 시각', () => {
  assert.equal(doneBase('done', NOW - 60_000, NOW - 1_000), NOW - 60_000)
  assert.equal(doneBase('done', 0, NOW - 1_000), NOW - 1_000)
  assert.equal(doneBase('done', 0, undefined), null)
})

test('완료가 아닌 상태에는 경과 시간을 그리지 않음', () => {
  for (const state of ['working', 'monitoring', 'waiting', 'blocked', 'idle', 'watching', 'asleep']) {
    assert.equal(doneBase(state, NOW - 60_000, NOW - 1_000), null, state)
    assert.equal(doneAgo(state, NOW - 60_000, NOW - 1_000, NOW), null, state)
  }
})

test('완료 캐릭터는 완료 후 경과 시간을 "전"으로 표시', () => {
  assert.equal(doneAgo('done', NOW - 12 * 60_000, undefined, NOW), '12분 전')
  assert.equal(doneAgo('done', 0, NOW - 30_000, NOW), '30초 전')
  assert.equal(doneAgo('done', 0, undefined, NOW), null)
})

test('작업 중 캐릭터는 이번 작업 차례 시작 후 경과 시간을 "째"로 표시', () => {
  assert.equal(workingFor('working', NOW - 45_000, NOW), '45초째')
  assert.equal(workingFor('working', NOW - 12 * 60_000, NOW), '12분째')
  assert.equal(workingFor('working', NOW - 2 * 3_600_000, NOW), '2시간째')
  // 상태 시작 시각이 없으면 그리지 않음
  assert.equal(workingFor('working', 0, NOW), null)
})

test('작업 중이 아닌 상태에는 작업 경과 시간을 그리지 않음', () => {
  for (const state of ['monitoring', 'waiting', 'blocked', 'done', 'idle', 'watching', 'asleep']) {
    assert.equal(workingFor(state, NOW - 60_000, NOW), null, state)
  }
})

test('백그라운드 작업 대기, 응답 대기, 막힘은 상태 기호와 경과 시간을 "째"로 표시', () => {
  assert.equal(pendingFor('monitoring', NOW - 12 * 60_000, NOW), '⋯12분째')
  assert.equal(pendingFor('waiting', NOW - 45_000, NOW), '?45초째')
  assert.equal(pendingFor('blocked', NOW - 2 * 3_600_000, NOW), '!2시간째')
  // 상태 시작 시각이 없으면 그리지 않음
  assert.equal(pendingFor('waiting', 0, NOW), null)
  for (const state of ['working', 'done', 'idle', 'watching', 'asleep']) {
    assert.equal(pendingFor(state, NOW - 60_000, NOW), null, state)
  }
})

test('머리 위 표는 완료면 완료 후, 그 밖의 진행 상태면 상태별 경과 시간이고 유휴에는 없음', () => {
  assert.deepEqual(headTime('done', NOW - 60_000, undefined, NOW), { text: '1분 전', kind: 'done' })
  assert.deepEqual(headTime('done', 0, NOW - 30_000, NOW), { text: '30초 전', kind: 'done' })
  assert.deepEqual(headTime('working', NOW - 60_000, undefined, NOW), { text: '1분째', kind: 'working' })
  assert.deepEqual(headTime('monitoring', NOW - 60_000, undefined, NOW), { text: '⋯1분째', kind: 'monitoring' })
  assert.deepEqual(headTime('waiting', NOW - 60_000, undefined, NOW), { text: '?1분째', kind: 'waiting' })
  assert.deepEqual(headTime('blocked', NOW - 60_000, undefined, NOW), { text: '!1분째', kind: 'blocked' })
  for (const state of ['idle', 'watching', 'asleep']) {
    assert.equal(headTime(state, NOW - 60_000, NOW - 1_000, NOW), null, state)
  }
})
