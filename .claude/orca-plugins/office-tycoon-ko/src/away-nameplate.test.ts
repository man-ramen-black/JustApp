// 책상을 떠난 캐릭터의 책상 이름표 숨김 (원본에 없는 한국어 사본 전용 테스트)
import { assert, test } from 'orca/testing'
import { drawLoft, layoutLoft } from './loft.js'

const helpers = {
  families: (desks: any[]) => desks.map((desk) => [desk]),
  familySeats: (family: any[]) => family.flatMap((desk) => desk.staff.map((staff: any) => ({ desk, staff }))),
  activeSpecialists: () => []
}
const office = {
  at: 0,
  error: null,
  floors: [{
    repo: 'team',
    desks: ['orchestrator', 'writer'].map((name) => ({ id: name, name, label: name, parentId: null, staff: [{ id: `${name}-agent`, state: 'done', specialists: [] }] }))
  }]
}

/** 가짜 캔버스로 drawLoft를 돌려 drawText로 그린 글자 목록 */
function textsDrawn(away: (seat: any) => boolean) {
  const globalScope = globalThis as any
  const offscreen = globalScope.OffscreenCanvas
  const anything = () => new Proxy({} as any, { get: (target, key) => (key in target ? target[key] : () => {}) })
  globalScope.OffscreenCanvas = class {
    getContext() {
      return anything()
    }
  }
  try {
    const texts: string[] = []
    drawLoft(anything(), layoutLoft(office, 900, 3, helpers), {
      tick: 0,
      away,
      seatedAt: () => [],
      people: [],
      sittersAt: new Set(),
      palu: null,
      bowls: () => {},
      nameplate: (seat: any) => seat.desk.name,
      drawText: (text: string) => texts.push(text)
    })
    return texts
  } finally {
    globalScope.OffscreenCanvas = offscreen
  }
}

test('책상을 떠난 캐릭터의 책상 이름표는 그리지 않고 책상에 있는 캐릭터의 이름표는 그림', () => {
  assert.ok(textsDrawn(() => false).includes('orchestrator'))
  const texts = textsDrawn((seat) => seat.desk.name === 'orchestrator')
  assert.equal(texts.includes('orchestrator'), false)
  assert.ok(texts.includes('writer'))
})
