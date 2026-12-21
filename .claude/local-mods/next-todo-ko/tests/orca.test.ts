import { expect, mock, test } from 'claude-code/testing'
import type { Engine } from 'claude-code/testing'
import type { On } from 'claude-code'

// showWorker·switchToWorker는 모드 훅의 $로만 돌 수 있어(시험의 $에는 env·process가 없음) /next 명령과 띠로 시험
const WORKER = 'term_a'
const SHOW = `terminal show --terminal ${WORKER} --json`
const SWITCH = `terminal switch --terminal ${WORKER} --json`
const OPEN = { ok: true, result: { terminal: { handle: WORKER, title: '설계 워커', connected: true } } }
const STALE = { ok: false, error: { code: 'terminal_handle_stale', message: 'terminal_handle_stale' } }
// 닫았지만 Orca가 기록을 남긴 워커 탭(실제 Orca 응답 꼴, 제목은 terminal rename 전 Orca가 붙인 이름)
const RETAINED = { ok: true, result: { terminal: { handle: WORKER, title: 'worker-task_cd96c3dda70e', connected: false, orphaned: true } } }

const RUN = { command: 'next', origin: { kind: 'composer' }, presentation: { isFullscreen: true, columns: 160 } } as const
const BAND = {
  plugin: 'next-todo-ko',
  component: 'AbovePrompt',
  surface: 'terminal',
  props: { hasSurvey: false, isCollapsed: false, isFocused: true, isWorking: false, maxRows: 20, bodyColumns: 80, scroll: { offset: 0, bodyRows: 20 }, view: {} },
} as const
const REPLY = ['**다음 할 일**', '', '▸ **설계** · 결정 항목에 답하기', `[바로가기: ${WORKER}]`].join('\n')

// orca CLI 흉내: 인자(실행 파일 뒤)별 응답, 없는 인자는 실행 실패
const orca = (on: On, replies: Record<string, object>) => {
  const ran: string[] = []
  mock.env(on, { ORCA_CLI_COMMAND: 'C:/orca/orca.exe' })
  on('session.start', (_$, e) => ({ cwd: e.cwd }))
  on('command.register', (_$, e) => ({ value: { command: e.name } }))
  on('turn.complete', (_$, e) => ({ text: e.answer }))
  on('process.run', (_$, e) => {
    ran.push(e.argv.join(' '))
    const reply = replies[e.argv.slice(1).join(' ')]
    if (!reply) return { deny: '시간 초과' }
    const ok = (reply as { ok?: boolean }).ok === true
    return { value: { exitCode: ok ? 0 : 1, stdout: JSON.stringify(reply), stderr: '', isStdoutTruncated: false, isStderrTruncated: false } }
  })
  return ran
}

// 워커 항목 하나가 있는 응답까지 받은 세션
const ready = async ($: Engine) => {
  await $.session.start({ cwd: '.', surface: 'terminal', isInteractive: true })
  await $.turn.complete({ answer: REPLY, durationMs: 10, isAborted: false, turnId: 't1', reason: 'answer' })
}

// 띠에서 워커 항목을 골랐을 때 보이는 탭 상태 줄
const tabLine = async ($: Engine) => {
  const ui = await $.ui.mount(BAND)
  await ui.press({ key: 'pick-1' })
  const found = await ui.find({ type: 'Text', text: /^↗ 워커 {2}/ })
  await ui.unmount()
  return found ? (found as { text?: string }).text : undefined
}

test('열린 탭은 open, ORCA_CLI_COMMAND 실행 파일로 조회와 옮겨 가기를 함', async ($, on) => {
  const ran = orca(on, { [SHOW]: OPEN, [SWITCH]: { ok: true, result: { navigated: true } } })
  await ready($)

  expect((await $.command.run({ ...RUN, args: '1 탭' })).text).toBe('1번 항목의 워커 탭으로 옮겨 갔습니다')
  expect(ran).toEqual([`C:/orca/orca.exe ${SHOW}`, `C:/orca/orca.exe ${SWITCH}`])
  expect(await tabLine($)).toBe('↗ 워커  설계 워커 · 열려 있음')
})

test('닫힌 핸들은 종료 코드 1이어도 closed, 실행 실패는 unknown', async ($, on) => {
  const ran = orca(on, { [SHOW]: STALE })
  await ready($)

  expect((await $.command.run({ ...RUN, args: '1 탭' })).text).toBe('워커 탭이 닫혀 있습니다')
  expect(ran).toEqual([`C:/orca/orca.exe ${SHOW}`])
  expect(await tabLine($)).toBe('↗ 워커  term_a · 닫혀 있음')
})

test('기록이 남은 닫힌 탭은 Orca가 남긴 제목 대신 핸들 앞부분을 보여 줌', async ($, on) => {
  orca(on, { [SHOW]: RETAINED })
  await ready($)

  expect(await tabLine($)).toBe('↗ 워커  term_a · 닫혀 있음')
})

test('조회 실패는 탭 상태 글을 빼고, 탭 옮겨 가기는 orca가 ok를 답할 때만 성공', async ($, on) => {
  const ran = orca(on, {})
  await ready($)

  expect(await tabLine($)).toBe('↗ 워커  term_a')
  expect((await $.command.run({ ...RUN, args: '1 탭' })).text).toBe('워커 탭으로 옮겨 가지 못했습니다')
  expect(ran.slice(-2)).toEqual([`C:/orca/orca.exe ${SHOW}`, `C:/orca/orca.exe ${SWITCH}`])
})
