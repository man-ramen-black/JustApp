// 마우스 카드 자리: 커서 아래, 모자라면 커서 위, 패널 안 (원본에 없는 한국어 사본 전용 테스트)
import { assert, test } from 'orca/testing'
import { CURSOR_ABOVE, CURSOR_BELOW, hoverCardSpot } from './hover-card.js'

const view = { viewWidth: 400, viewHeight: 800, margin: 10 }

test('자리가 있으면 카드 위쪽이 커서 그림보다 아래이고 커서 오른쪽', () => {
  const spot = hoverCardSpot({ ...view, pointerX: 100, pointerY: 200, width: 180, height: 120 })
  assert.equal(spot.y, 200 + CURSOR_BELOW)
  assert.ok(spot.y >= 200 + 22, '손가락 커서 그림 아래')
  assert.equal(spot.x, 114)
})

test('아래가 모자라면 카드 아래쪽이 커서 끝보다 위', () => {
  const spot = hoverCardSpot({ ...view, pointerX: 100, pointerY: 700, width: 180, height: 200 })
  assert.equal(spot.y + 200, 700 - CURSOR_ABOVE)
})

test('위아래 모두 모자라면 패널 안에 들어가는 가장 아래 자리', () => {
  const spot = hoverCardSpot({ ...view, pointerX: 100, pointerY: 300, width: 180, height: 600 })
  assert.equal(spot.y, 800 - 600 - 10)
  const tall = hoverCardSpot({ ...view, pointerX: 100, pointerY: 300, width: 180, height: 900 })
  assert.equal(tall.y, 10)
})

test('오른쪽 끝 가까이에서는 카드가 패널 오른쪽을 넘지 않음', () => {
  const spot = hoverCardSpot({ ...view, pointerX: 380, pointerY: 100, width: 180, height: 120 })
  assert.equal(spot.x, 400 - 180 - 10)
  const wide = hoverCardSpot({ ...view, pointerX: 380, pointerY: 100, width: 500, height: 120 })
  assert.equal(wide.x, 10)
})
