// 로프트 창밖 시간대 판정 (원본에 없는 한국어 사본 전용 테스트)
import { assert, test } from 'orca/testing'
import { skyPhase } from './sky.js'

const at = (month: number, hour: number, minute = 0) => new Date(2026, month - 1, 15, hour, minute)

test('12월은 07:03부터 노을, 08:03부터 낮, 16:35부터 노을, 17:55부터 밤', () => {
  assert.equal(skyPhase(at(12, 7, 2)), 'night')
  assert.equal(skyPhase(at(12, 7, 3)), 'dusk')
  assert.equal(skyPhase(at(12, 8, 2)), 'dusk')
  assert.equal(skyPhase(at(12, 8, 3)), 'day')
  assert.equal(skyPhase(at(12, 16, 34)), 'day')
  assert.equal(skyPhase(at(12, 16, 35)), 'dusk')
  assert.equal(skyPhase(at(12, 17, 54)), 'dusk')
  assert.equal(skyPhase(at(12, 17, 55)), 'night')
})

test('6월 저녁 7시는 아직 낮이고 12월 저녁 7시는 밤', () => {
  assert.equal(skyPhase(at(6, 19, 0)), 'day')
  assert.equal(skyPhase(at(12, 19, 0)), 'night')
})

test('자정과 정오', () => {
  for (let month = 1; month <= 12; month++) {
    assert.equal(skyPhase(at(month, 0, 0)), 'night')
    assert.equal(skyPhase(at(month, 12, 0)), 'day')
  }
})
