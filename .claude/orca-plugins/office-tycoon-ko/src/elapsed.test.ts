// 경과 시간 문구와 완료 캐릭터 머리 위 표시 여부 (원본에 없는 한국어 사본 전용 테스트)
import { assert, test } from 'orca/testing'
import { doneAgo, doneBase, elapsedLabel } from './elapsed.js'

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
