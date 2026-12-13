// 패널: 워커가 준 행과 조회 실패를 그리고 새로 고침 버튼으로 다시 조회
import { assert, mockHost, mount, test } from 'orca/testing'
import * as panel from './panel'
import type { LimitRow, StatusState } from './protocol'

const NOW = Date.parse('2026-12-13T13:05:31Z')

const row = (overrides: Partial<LimitRow>): LimitRow => ({
  key: 'claude:second.user:주간',
  title: 'second.user · 주간',
  source: 'claude',
  active: true,
  percent: 62,
  risk: 'success',
  trend: '여유 · 초기화까지 버팀 (예상 77%)',
  detail: '균등 기준 81% · 초기화 12/15(화) 06:00 (1일 7시간 뒤)',
  exhaustAt: null,
  margin: -19,
  ...overrides
})

const STATE: StatusState = {
  refreshing: false,
  refreshMinutes: 5,
  snapshot: {
    rows: [
      row({ key: 'claude:first.user:주간', title: 'first.user · 주간', active: false, percent: 44, risk: 'danger', trend: '빠름 · 12/17(목) 05:07쯤 소진 예상' }),
      row({})
    ],
    errors: [{ source: 'Codex', message: '시간 초과' }],
    note: 'Codex 무료 초기화 1회 보유 · 가장 빠른 만료 12/15(화) 22:06',
    fetchedAt: NOW
  }
}

test('행마다 계정·한도, 사용률, 추세, 균등 기준과 초기화 시각을 위험 순서대로 표시', async () => {
  const host = mockHost({ requests: { 'status.get': STATE, 'status.refresh': STATE } })
  const view = await mount(panel, { host })
  assert.ok(view.find({ text: 'first.user · 주간' }))
  assert.ok(view.find({ text: '빠름 · 12/17(목) 05:07쯤 소진 예상' }))
  assert.ok(view.find({ text: '균등 기준 81% · 초기화 12/15(화) 06:00 (1일 7시간 뒤)' }))
  assert.ok(view.find({ text: '사용 중' }))
  assert.ok(view.find({ text: '22:05 조회 · 5분마다 자동 갱신' }))
  assert.ok(view.summary().some((line) => line.includes('Codex 조회 실패')), view.summary().join('\n'))
  assert.ok(view.find({ text: STATE.snapshot!.note! }))
  assert.deepEqual(view.errors, [])
  assert.deepEqual(view.refusals, [])
  await view.unmount()
})

test('새로 고침 버튼은 워커에 바로 조회를 요청', async () => {
  let refreshed = 0
  const host = mockHost({
    requests: {
      'status.get': { ...STATE, snapshot: null },
      'status.refresh': () => {
        refreshed += 1
        return STATE
      }
    }
  })
  const view = await mount(panel, { host })
  assert.ok(view.summary().some((line) => line.includes('아직 조회한 결과가 없습니다')), view.summary().join('\n'))
  await view.press({ label: '지금 새로 고침' })
  assert.equal(refreshed, 1)
  assert.ok(view.find({ text: 'second.user · 주간' }))
  await view.unmount()
})

test('사용률 0%인 한도는 접힌 묶음에 넣고 펼치면 보임', async () => {
  const unused = row({ key: 'claude:second.user:Fable 주간', title: 'second.user · Fable 주간', percent: 0, risk: 'neutral', trend: '이번 창에서 아직 사용 안 함' })
  const state: StatusState = { ...STATE, snapshot: { ...STATE.snapshot!, rows: [...STATE.snapshot!.rows, unused] } }
  const host = mockHost({ requests: { 'status.get': state } })
  const view = await mount(panel, { host })
  assert.equal(view.find({ text: 'second.user · Fable 주간' }), null)
  await view.toggle({ label: '사용하지 않은 한도 1개' })
  assert.ok(view.find({ text: 'second.user · Fable 주간' }))
  assert.deepEqual(view.errors, [])
  await view.unmount()
})

test('워커가 조회 결과를 보내면 패널이 바로 바뀜', async () => {
  const host = mockHost({ requests: { 'status.get': { ...STATE, snapshot: null } } })
  const view = await mount(panel, { host })
  await view.post('status.changed', STATE)
  assert.ok(view.find({ text: 'first.user · 주간' }))
  await view.unmount()
})
