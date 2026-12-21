import { expect, mock, test } from 'claude-code/testing'
import type { On } from 'claude-code'

import { COLOR } from '../hooks/look'
import type { TodoItem } from '../types'

const BAND = {
  plugin: 'next-todo-ko',
  component: 'AbovePrompt',
  props: {
    hasSurvey: false,
    isCollapsed: false,
    isFocused: true,
    isWorking: false,
    maxRows: 20,
    bodyColumns: 80,
    scroll: { offset: 0, bodyRows: 20 },
    view: {},
  },
} as const

const RUN = { command: 'next', origin: { kind: 'composer' }, presentation: { isFullscreen: true, columns: 160 } } as const
const START = { cwd: '.', surface: 'terminal', isInteractive: true } as const

const WORKER = 'term_e4a5a3b8-1111'
const SHOW = `terminal show --terminal ${WORKER} --json`
const SWITCH = `terminal switch --terminal ${WORKER} --json`
const OPEN = { ok: true, result: { terminal: { handle: WORKER, title: '설계 워커', connected: true } } }
const STALE = { ok: false, error: { code: 'terminal_handle_stale', message: 'terminal_handle_stale' } }

const REPLY = [
  '작업을 마쳤습니다.',
  '',
  '**다음 할 일**',
  '',
  '▸ **다음 할 일 모드 설계** · 설계 문서 1절 결정 항목에 번호로 답하기',
  `[바로가기: ${WORKER}]`,
  '',
  '▸ **봉고캣 휴일 전날** · (선택) 오늘 밤 켜지는지 보기',
  '',
  '**📌 이전 요청 다음 할 일**',
  '',
  '▸ **오피스타이쿤 수정** · 브랜치 머지 확인',
  '',
  'C:/Users/t/docs/plan.md',
].join('\n')

// 번호 단축키 9개를 넘는 10개 항목
const TEN = ['**다음 할 일**', ...Array.from({ length: 10 }, (_, at) => ['', `▸ **항목 ${at + 1}** · 할 일`]).flat()].join('\n')

const answer = (turnId: string, text: string) =>
  ({ answer: text, durationMs: 10, isAborted: false, turnId, reason: 'answer' }) as const

// tampered: 대화에서 되살린 띠 목록 대신 들어갈 값(대화 파일을 고친 경우), isStateBroken: 띠 목록 읽기 실패
type World = { draft?: string; orca?: Record<string, object>; isDropped?: boolean; isReadBroken?: boolean; isStateBroken?: boolean; tampered?: unknown[]; onSubmit?: () => Promise<unknown> }

// 모드 아래 엔진 흉내: 보낸 요청, 입력창에 넣은 글, 토스트, 실행한 orca 인자, 띠 상태 쓰기를 모음
const engine = (on: On, world: World = {}) => {
  const submitted: { text: string; origin: { kind: string; name?: string; asUser?: boolean } }[] = []
  const filled: string[] = []
  const toasts: string[] = []
  const ran: string[] = []
  const writes: { key: string; lasts?: string }[] = []
  mock.env(on, {})
  on('state.set', (_$, e, next) => {
    if (e.plugin !== 'next-todo-ko') return next(e)
    writes.push({ key: e.key, ...(e.lasts ? { lasts: e.lasts } : {}) })
    return e.key === 'items' && world.tampered ? next({ ...e, value: { shape: 'items-1', value: world.tampered as TodoItem[] } }) : next(e)
  })
  on('state.get', (_$, e, next) => {
    // 시험 훅이 던지면 건너뛰고 키트가 답하므로 거절로 읽기 실패를 냄
    if (world.isStateBroken && e.plugin === 'next-todo-ko' && e.key === 'items') return { deny: '띠 목록 읽기 실패' }
    return next(e)
  })
  on('session.start', (_$, e) => ({ cwd: e.cwd }))
  on('command.register', (_$, e) => ({ value: { command: e.name } }))
  on('turn.start', (_$, e) => ({ turnId: e.turnId }))
  on('turn.complete', (_$, e) => ({ text: e.answer }))
  on('prompt.submit', async (_$, e) => {
    submitted.push({ text: e.text, origin: e.origin as { kind: string; name?: string; asUser?: boolean } })
    await world.onSubmit?.()
    return world.isDropped ? { drop: 'policy' } : { text: e.text }
  })
  on('prompt.read', () => {
    if (world.isReadBroken) throw new Error('입력창 읽기 실패')
    return { value: { text: world.draft ?? '', cursor: 0 } }
  })
  on('prompt.fill', (_$, e) => {
    filled.push(e.text)
    return { isFilled: true }
  })
  on('process.run', (_$, e) => {
    const args = e.argv.slice(1).join(' ')
    ran.push(args)
    const reply = world.orca?.[args]
    if (!reply) return { deny: 'orca 없음' }
    const ok = (reply as { ok?: boolean }).ok === true
    return { value: { exitCode: ok ? 0 : 1, stdout: JSON.stringify(reply), stderr: '', isStdoutTruncated: false, isStderrTruncated: false } }
  })
  on('ui.toast', (_$, e) => {
    // 터미널 토스트는 줄바꿈을 그리지 못함
    expect(e.text).not.toContain('\n')
    toasts.push(e.text)
    return { value: undefined }
  })
  return { submitted, filled, toasts, ran, writes }
}

test('마지막 응답의 다음 할 일이 번호 붙은 띠로 뜸(터미널·데스크톱)', async ($, on) => {
  engine(on, { orca: { [SHOW]: OPEN } })
  await $.session.start(START)
  await $.turn.start({ text: 'q', turnId: 't1' })
  await $.turn.complete(answer('t1', REPLY))

  for (const surface of ['terminal', 'desktop'] as const) {
    const ui = await $.ui.mount({ ...BAND, surface })
    expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ })).toBeDefined()
    expect(await ui.find({ type: 'Button', text: /^다음 할 일 모드 설계 +설계 문서 1절 결정 항목에 번호로 답하기 +↗ 워커$/ })).toBeDefined()
    expect(await ui.find({ type: 'Button', text: /^봉고캣 휴일 전날 +오늘 밤 켜지는지 보기 +선택$/ })).toBeDefined()
    expect(await ui.find({ type: 'Button', text: /^오피스타이쿤 수정 +브랜치 머지 확인$/ })).toBeDefined()
    expect(await ui.find({ type: 'Text', text: /^(┄┄ )?📌 이전 요청( ┄+)?$/ })).toBeDefined()
    await ui.unmount()
  }
})

test('항목을 골라 진행을 누르면 그 항목 글을 이 모드 이름으로 바로 보내고 목록으로 돌아감', async ($, on) => {
  const world = engine(on)
  await $.session.start(START)
  await $.turn.start({ text: 'q', turnId: 't1' })
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-2' })
  expect(await ui.find({ type: 'Text', text: /^봉고캣 휴일 전날$/ })).toBeDefined()
  expect(await ui.find({ type: 'Button', text: /워커 탭 열기/ })).toBeUndefined()
  await ui.press({ key: 'go' })

  expect(world.submitted.map(one => one.text)).toEqual(['다음 할 일 진행:\n- 항목: 봉고캣 휴일 전날 · (선택) 오늘 밤 켜지는지 보기'])
  expect([world.submitted[0]?.origin.kind, world.submitted[0]?.origin.name, world.submitted[0]?.origin.asUser]).toEqual(['plugin', 'next-todo-ko', true])
  expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ })).toBeDefined()
  expect(world.toasts).toEqual([])
  await ui.unmount()
})

test('바로 보내기가 막히면 같은 글을 입력창에 넣고 알림', async ($, on) => {
  const world = engine(on, { isDropped: true })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-3' })
  await ui.press({ key: 'go' })

  expect(world.filled).toEqual(['다음 할 일 진행:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인'])
  expect(world.toasts).toEqual(['바로 보내지 못해 입력창에 넣었습니다'])
  expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ })).toBeDefined()
  await ui.unmount()
})

test('질문은 빈 입력창에만 항목과 비운 질문 줄을 담은 초안을 넣고, 쓰던 글이 있으면 알림만', async ($, on) => {
  const world: World = { draft: '쓰던 글', orca: { [SHOW]: OPEN } }
  const seen = engine(on, world)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-1' })
  await ui.press({ key: 'ask' })
  expect(seen.filled).toEqual([])
  expect(seen.toasts).toEqual(['입력창에 쓰던 내용이 있어 넣지 않았습니다'])
  expect(await ui.find({ type: 'Text', text: /^다음 할 일 모드 설계$/ })).toBeDefined()

  world.draft = ''
  await ui.press({ key: 'ask' })
  expect(seen.filled).toEqual([`다음 할 일 질문:\n- 항목: 다음 할 일 모드 설계 · 설계 문서 1절 결정 항목에 번호로 답하기\n- 워커: [바로가기: ${WORKER}]\n- 질문: `])
  expect(seen.toasts.at(-1)).toBe('입력창에 넣었습니다. Esc를 누른 뒤 질문을 덧붙이거나 그대로 Enter를 누르세요.')
  expect(seen.submitted).toEqual([])
  expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ })).toBeDefined()
  await ui.unmount()
})

test('띠가 키보드를 쥐지 않았거나 데스크톱이면 질문 토스트에 Esc 안내가 없음', async ($, on) => {
  const world = engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))

  for (const [surface, isFocused] of [['terminal', false], ['desktop', true]] as const) {
    const ui = await $.ui.mount({ ...BAND, surface, props: { ...BAND.props, isFocused } })
    await ui.press({ key: 'pick-3' })
    await ui.press({ key: 'ask' })
    await ui.unmount()
  }

  expect(world.toasts).toEqual(Array(2).fill('입력창에 넣었습니다. 질문을 덧붙이거나 그대로 보내세요.'))
})

test('질문 글로 시작한 턴의 답에 목록이 없으면 띠를 그대로 두고, 다른 턴은 그대로 비움', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const title = async () => {
    const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })
    const text = (await ui.find({ type: 'Text', text: /◆ 다음 할 일/ }))?.text
    await ui.unmount()
    return text
  }

  await $.turn.start({ text: '다음 할 일 질문:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인\n- 질문: 왜 머지를 먼저 하나요', turnId: 't2' })
  await $.turn.complete(answer('t2', '브랜치 머지 확인은 …을 뜻합니다.'))
  expect(await title()).toBe(' ◆ 다음 할 일 3 ')

  // 질문 답이 목록을 다시 적으면 그 목록으로 바꿈
  await $.turn.start({ text: '다음 할 일 질문:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인\n- 질문: 왜 머지를 먼저 하나요', turnId: 't4' })
  await $.turn.complete(answer('t4', ['설명입니다.', '', '**다음 할 일**', '', '▸ **오피스타이쿤 수정** · 브랜치 머지 확인'].join('\n')))
  expect(await title()).toBe(' ◆ 다음 할 일 1 ')

  await $.turn.start({ text: '다른 질문', turnId: 't5' })
  await $.turn.complete(answer('t5', '목록 없는 답'))
  expect(await title()).toBeUndefined()
})

test('Orca 깨움 턴의 답이 소프트 하이픈뿐이거나 목록이 없으면 띠를 그대로 두고, 새 목록이 있으면 바꿈', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const title = async () => {
    const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })
    const text = (await ui.find({ type: 'Text', text: /◆ 다음 할 일/ }))?.text
    await ui.unmount()
    return text
  }
  const WAKE = '\nYou have 1 orchestration message. Run `orca orchestration check --terminal term_7deb2adf`.'

  // 코디네이터가 승인 알림 메일에 글 없이 답하는 턴
  await $.turn.start({ text: WAKE, turnId: 't2' })
  await $.turn.complete(answer('t2', '\u00AD'))
  expect(await title()).toBe(' ◆ 다음 할 일 3 ')
  await $.turn.start({ text: WAKE.replace('1 orchestration message', '2 orchestration messages'), turnId: 't3' })
  await $.turn.complete(answer('t3', '워커가 끝났습니다.'))
  expect(await title()).toBe(' ◆ 다음 할 일 3 ')
  // 깨움 턴이 아니어도 소프트 하이픈뿐인 답은 글 없는 답과 같음
  await $.turn.start({ text: '확인', turnId: 't4' })
  await $.turn.complete(answer('t4', '\u00AD\n'))
  expect(await title()).toBe(' ◆ 다음 할 일 3 ')

  await $.turn.start({ text: WAKE, turnId: 't5' })
  await $.turn.complete(answer('t5', ['워커가 끝났습니다.', '', '**다음 할 일**', '', '▸ **오피스타이쿤 수정** · 브랜치 머지 확인'].join('\n')))
  expect(await title()).toBe(' ◆ 다음 할 일 1 ')
})

test('초점 없는 띠의 고르기 안내는 데스크톱이면 클릭만, 터미널이면 ctrl+x tab도 알림', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  // 데스크톱은 isFocused를 주지 않을 수 있음
  const { isFocused: _, ...unfocused } = BAND.props

  const desktop = await $.ui.mount({ ...BAND, surface: 'desktop', props: unfocused })
  expect((await desktop.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ }))?.text).toBe('◆ 다음 할 일 3  ·  클릭으로 고르기')
  await desktop.unmount()
  const terminal = await $.ui.mount({ ...BAND, surface: 'terminal', props: { ...BAND.props, isFocused: false } })
  // 터미널은 제목과 안내를 카드 위 테두리 양 끝에 따로 겹쳐 씀
  expect((await terminal.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ }))?.text).toBe(' ◆ 다음 할 일 3 ')
  expect(await terminal.find({ type: 'Text', text: /^ ctrl\+x tab 또는 클릭으로 고르기 $/ })).toBeDefined()
  await terminal.unmount()
})

test('워커 항목은 탭 상태를 보여 주고 열린 탭으로 옮겨 감', async ($, on) => {
  const world = engine(on, { orca: { [SHOW]: OPEN, [SWITCH]: { ok: true, result: { navigated: true } } } })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-1' })
  expect((await ui.find({ type: 'Text', text: /^↗ 워커 {2}/ }))?.text).toBe('↗ 워커  설계 워커 · 열려 있음')
  await ui.press({ key: 'tab' })

  expect(world.ran).toEqual([SHOW, SWITCH])
  expect(world.toasts).toEqual([])
  await ui.unmount()
})

test('닫힌 워커 탭은 옮겨 가지 않고 알림, 진행은 워커 줄을 담아 그대로 보냄', async ($, on) => {
  const world = engine(on, { orca: { [SHOW]: STALE } })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-1' })
  expect((await ui.find({ type: 'Text', text: /^↗ 워커 {2}/ }))?.text).toBe('↗ 워커  term_e4a5a3b8 · 닫혀 있음')
  await ui.press({ key: 'tab' })
  expect(world.ran).toEqual([SHOW])
  expect(world.toasts).toEqual(['워커 탭이 닫혀 있습니다'])

  await ui.press({ key: 'go' })
  expect(world.submitted.map(one => one.text)).toEqual([`다음 할 일 진행:\n- 항목: 다음 할 일 모드 설계 · 설계 문서 1절 결정 항목에 번호로 답하기\n- 워커: [바로가기: ${WORKER}]`])
  await ui.unmount()
})

test('목록 없는 답은 띠를 비우고, 글 없는 답·서브에이전트 답·중단·거절·오류로 끝난 턴은 띠를 그대로 둠', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  await $.turn.complete(answer('t2', ''))
  await $.turn.complete({ ...answer('t3', '목록 없는 서브에이전트 답'), agentId: 'a1' })
  await $.turn.complete({ answer: '중단된 답', durationMs: 5, isAborted: true, turnId: 't4', reason: 'aborted' })
  await $.turn.complete({ ...answer('t6', '거절한 답'), reason: 'refusal', refusal: { category: null, explanation: null } })
  await $.turn.complete({ ...answer('t7', '오류로 끝난 답'), reason: 'error' })
  const kept = await $.ui.mount({ ...BAND, surface: 'terminal' })
  expect(await kept.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ })).toBeDefined()
  await kept.unmount()

  await $.turn.complete(answer('t5', '목록 없는 답'))
  const cleared = await $.ui.mount({ ...BAND, surface: 'terminal' })
  expect(await cleared.find({ type: 'Text', text: /다음 할 일/ })).toBeUndefined()
  await cleared.unmount()
})

test('/next 명령으로 목록 보기, 진행, 질문, 잘못된 번호·인자', async ($, on) => {
  const world = engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))

  const list = (await $.command.run({ ...RUN, args: '' })).text ?? ''
  expect(list.startsWith('다음 할 일 3\n1. 다음 할 일 모드 설계 · 설계 문서 1절 결정 항목에 번호로 답하기 ↗ 워커')).toBe(true)
  // 시험 키트는 명령 훅 안의 $.prompt.submit을 거절함: "prompt.submit: called from a command.run hook, it would wait on the turn this hook is holding; submit from a later event (turn.complete) (host check)"
  // 그래서 이 시험은 같은 글을 입력창에 넣는 경로를 봄. /next 바로 보내기는 실제 발동 확인 범위
  expect((await $.command.run({ ...RUN, args: '3' })).text).toBe('3번 항목을 바로 보내지 못해 입력창에 넣었습니다')
  expect((await $.command.run({ ...RUN, args: '1 질문' })).text).toBe('1번 항목 질문을 바로 보내지 못해 입력창에 넣었습니다')
  expect((await $.command.run({ ...RUN, args: '2 질문 왜 오늘 밤에 보나요' })).text).toBe('2번 항목 질문을 바로 보내지 못해 입력창에 넣었습니다')
  expect(((await $.command.run({ ...RUN, args: '2 오늘 해야 하나요' })).text ?? '').startsWith('사용법: /next')).toBe(true)
  expect(world.filled).toEqual([
    '다음 할 일 진행:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인',
    `다음 할 일 질문:\n- 항목: 다음 할 일 모드 설계 · 설계 문서 1절 결정 항목에 번호로 답하기\n- 워커: [바로가기: ${WORKER}]\n- 질문:`,
    '다음 할 일 질문:\n- 항목: 봉고캣 휴일 전날 · (선택) 오늘 밤 켜지는지 보기\n- 질문: 왜 오늘 밤에 보나요',
  ])
  expect(((await $.command.run({ ...RUN, args: '9' })).text ?? '').startsWith('9번 항목이 없습니다\n\n다음 할 일 3')).toBe(true)
  expect((await $.command.run({ ...RUN, args: '2 탭' })).text).toBe('2번 항목에는 워커 탭이 없습니다')
  expect(((await $.command.run({ ...RUN, args: '둘' })).text ?? '').startsWith('사용법: /next')).toBe(true)
  expect(world.filled.length).toBe(3)
})

test('띠 목록은 대화와 함께 남도록(lasts) 씀', async ($, on) => {
  const world = engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  await $.turn.complete(answer('t2', '목록 없는 답'))

  expect(world.writes.filter(one => one.key === 'items')).toEqual([
    { key: 'items', lasts: 'transcript' },
    { key: 'items', lasts: 'transcript' },
  ])
})

test('고른 항목은 위 테두리 제목에 순번을 쓰고, 터미널 버튼은 바탕색을 깐 칩으로 그림', async ($, on) => {
  engine(on, { orca: { [SHOW]: OPEN } })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))

  const ui = await $.ui.mount({ ...BAND, surface: 'terminal', props: { ...BAND.props, isFocused: false } })
  await ui.press({ key: 'pick-1' })
  expect((await ui.find({ type: 'Text', text: /◆ 다음 할 일/ }))?.text).toBe(' ◆ 다음 할 일 1/3 ')
  expect((await ui.find({ type: 'Text', text: /^다음 할 일 모드 설계$/ }))?.props.bold).toBe(true)
  // 칩 글(바탕색 있는 칩은 앞뒤 한 칸), 단축키가 없으면 번호를 같은 색으로 직접 붙임
  const chips = (await ui.findAll({ type: 'Text', text: /^ ?(진행|질문|↗ 워커 탭 열기|제거|목록) ?$/ }))
  expect(chips.map(one => [one.text, one.props.color, one.props.backgroundColor])).toEqual([
    [' 진행 ', COLOR.accent, COLOR.goBg],
    [' 질문 ', COLOR.text, COLOR.chipBg],
    [' ↗ 워커 탭 열기 ', COLOR.worker, COLOR.workerBg],
    [' 제거 ', COLOR.remove, COLOR.removeBg],
    ['목록', COLOR.dim, undefined],
  ])
  expect((await ui.findAll({ type: 'Text', text: /^\d: $/ })).map(one => one.text)).toEqual(['1: ', '2: ', '3: ', '4: ', '0: '])
  await ui.unmount()

  // 데스크톱은 앱 버튼 그대로(진행만 primary)
  const desktop = await $.ui.mount({ ...BAND, surface: 'desktop' })
  expect((await desktop.findAll({ type: 'Button' })).map(one => [one.props.label, one.props.variant])).toEqual([
    ['1: 진행', 'primary'], ['2: 질문', undefined], ['3: 워커 탭 열기', undefined], ['4: 제거', undefined], ['0: 목록', undefined],
  ])
  await desktop.unmount()
})

test('번호 단축키는 띠가 키보드를 쥐었을 때만 주고, 단축키 없는 줄은 글에 번호를 붙임', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', TEN))

  // 빈 입력창의 숫자가 띠 버튼을 누르지 않게 초점 없는 띠에는 단축키 없음
  const idle = await $.ui.mount({ ...BAND, surface: 'terminal', props: { ...BAND.props, isFocused: false } })
  const idleRows = await idle.findAll({ type: 'Button' })
  expect(idleRows.map(one => one.props.hotkey)).toEqual(Array(10).fill(undefined))
  expect(idleRows.map(one => String(one.props.label).split(' ')[0])).toEqual(['1:', '2:', '3:', '4:', '5:', '6:', '7:', '8:', '9:', '10:'])
  await idle.press({ key: 'pick-1' })
  expect((await idle.findAll({ type: 'Button' })).map(one => one.props.hotkey)).toEqual([undefined, undefined, undefined, undefined])
  await idle.unmount()

  // 초점 있는 띠는 9번까지 단축키(엔진이 `1: `을 그림), 10번은 글에 번호
  const focused = await $.ui.mount({ ...BAND, surface: 'terminal' })
  await focused.press({ key: 'back' })
  const rows = await focused.findAll({ type: 'Button' })
  expect(rows.map(one => one.props.hotkey)).toEqual(['1', '2', '3', '4', '5', '6', '7', '8', '9', undefined])
  expect(String(rows[0]?.props.label)).toBe('항목 1 · 할 일')
  expect(String(rows[9]?.props.label)).toBe('10: 항목 10 · 할 일')
  await focused.unmount()
})

test('선택 항목 줄은 흐리게, 위 테두리의 제목과 안내는 띠 폭 안에 맞춤', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))

  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })
  const names = await ui.findAll({ type: 'Text', text: /^(다음 할 일 모드 설계|봉고캣 휴일 전날|오피스타이쿤 수정) +$/ })
  expect(names.map(one => one.props.color === COLOR.dim)).toEqual([false, true, false])
  await ui.unmount()

  // 폭 20: 안내 글을 뺌, 폭 30: 안내 글을 잘라 붙임(제목·안내 양 끝 두 칸, 제목과 안내 사이 한 칸)
  const cells = (text: string) => [...text].reduce((sum, ch) => sum + (/[가-힣]/.test(ch) ? 2 : 1), 0)
  for (const [columns, hint] of [[20, undefined], [30, ' ctrl+x… ']] as const) {
    const narrow = await $.ui.mount({ ...BAND, surface: 'terminal', props: { ...BAND.props, isFocused: false, bodyColumns: columns } })
    const title = (await narrow.find({ type: 'Text', text: /◆ 다음 할 일/ }))?.text ?? ''
    const shown = (await narrow.find({ type: 'Text', text: /^ ctrl/ }))?.text
    expect(title).toBe(' ◆ 다음 할 일 3 ')
    expect(shown).toBe(hint)
    expect(2 + cells(title) + (shown ? 1 + cells(shown) : 0) + 2).toBeLessThanOrEqual(columns)
    await narrow.unmount()
  }
})

test('바로 보내기가 막혔는데 입력창에 쓰던 글이 있으면 넣지 않고 알림', async ($, on) => {
  const world = engine(on, { isDropped: true, draft: '쓰던 글' })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-3' })
  await ui.press({ key: 'go' })
  expect((await $.command.run({ ...RUN, args: '3' })).text).toBe('3번 항목을 바로 보내지 못했습니다. 입력창에 쓰던 내용이 있어 넣지 않았습니다')

  expect(world.filled).toEqual([])
  expect(world.toasts).toEqual(['바로 보내지 못했습니다. 입력창에 쓰던 내용이 있어 넣지 않았습니다'])
  // 보내지 못한 항목은 고른 채로 남김
  expect(await ui.find({ type: 'Text', text: /^📌 오피스타이쿤 수정$/ })).toBeDefined()
  await ui.unmount()
})

test('입력창을 읽지 못하면 넣지 않고 알림, 진행은 고른 항목으로 돌아감', async ($, on) => {
  const world = engine(on, { isDropped: true, isReadBroken: true })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-3' })
  await ui.press({ key: 'go' })
  expect(await ui.find({ type: 'Text', text: /^📌 오피스타이쿤 수정$/ })).toBeDefined()
  expect((await $.command.run({ ...RUN, args: '3' })).text).toBe('3번 항목을 보내지 못했습니다')

  expect(world.filled).toEqual([])
  expect(world.toasts).toEqual(['보내지 못했습니다'])
  await ui.unmount()
})

test('진행을 누르면 보내기 전에 목록으로 돌아감(두 번 눌러 두 번 보내지 않게)', async ($, on) => {
  let ui: Awaited<ReturnType<typeof $.ui.mount<'terminal', 'AbovePrompt'>>> | undefined
  let seen: string | undefined
  // 보내는 중(prompt.submit 훅 안)에 띠가 그린 머리 줄
  const world = engine(on, { onSubmit: async () => (seen = (await ui?.find({ type: 'Text', text: /◆ 다음 할 일/ }))?.text) })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-3' })
  await ui.press({ key: 'go' })

  expect(world.submitted.length).toBe(1)
  expect(seen).toBe(' ◆ 다음 할 일 3 ')
  await ui.unmount()
})

test('/next 처리 중 오류가 나면 실패 글을 냄', async ($, on) => {
  const world: World = { isDropped: true }
  engine(on, world)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  world.isStateBroken = true

  expect((await $.command.run({ ...RUN, args: '3' })).text).toBe('/next를 처리하지 못했습니다')
})

test('대화에서 되살린 띠 목록의 꼴이 틀리면 맞는 항목만 띄움', async ($, on) => {
  const good = { key: '가 · 나', name: '가', task: '나', list: 'now', owner: 'user', isOptional: false, worker: 'term_a-1' }
  engine(on, {
    tampered: [good, { ...good, key: 3 }, { ...good, list: 'later' }, { ...good, worker: 'term_a; rm -rf' }, { ...good, isOptional: 'no' }, null, '글'],
  })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))

  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })
  expect((await ui.find({ type: 'Text', text: /◆ 다음 할 일/ }))?.text).toBe(' ◆ 다음 할 일 1 ')
  expect((await ui.findAll({ type: 'Button' })).map(one => one.props.label)).toEqual(['가 · 나  ↗ 워커'])
  await ui.unmount()
  expect(((await $.command.run({ ...RUN, args: '' })).text ?? '').startsWith('다음 할 일 1\n1. 가 · 나 ↗ 워커')).toBe(true)
})

test('제거를 누르면 띠에서 바로 빼고 워커 줄 없는 제거 요청을 이 모드 이름으로 보냄', async ($, on) => {
  const world = engine(on, { orca: { [SHOW]: OPEN } })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-1' })
  expect((await ui.findAll({ type: 'Button' })).map(one => [one.props.label, one.props.hotkey])).toEqual([
    ['1: 진행', '1'], ['2: 질문', '2'], ['3: 워커 탭 열기', '3'], ['4: 제거', '4'], ['0: 목록', '0'],
  ])
  await ui.press({ key: 'remove' })

  expect(world.submitted.map(one => one.text)).toEqual(['다음 할 일 제거:\n- 항목: 다음 할 일 모드 설계 · 설계 문서 1절 결정 항목에 번호로 답하기'])
  expect([world.submitted[0]?.origin.kind, world.submitted[0]?.origin.name, world.submitted[0]?.origin.asUser]).toEqual(['plugin', 'next-todo-ko', true])
  expect(world.toasts).toEqual([])
  expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 2( |$)/ })).toBeDefined()
  expect((await ui.findAll({ type: 'Button' })).map(one => String(one.props.label))).toEqual([
    '봉고캣 휴일 전날 · (선택) 오늘 밤 켜지는지 보기',
    '📌 오피스타이쿤 수정 · 브랜치 머지 확인',
  ])
  // 띠 목록은 대화와 함께 남도록 씀
  expect(world.writes.filter(one => one.key === 'items').at(-1)).toEqual({ key: 'items', lasts: 'transcript' })
  await ui.unmount()
})

test('워커 탭 열기가 없는 항목도 제거는 4번, 마지막 항목을 빼면 띠가 사라짐', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', ['**다음 할 일**', '', '▸ **하나뿐인 일** · 확인하기'].join('\n')))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-1' })
  expect((await ui.findAll({ type: 'Button' })).map(one => one.props.label)).toEqual(['1: 진행', '2: 질문', '4: 제거', '0: 목록'])
  await ui.press({ key: 'remove' })

  expect(await ui.find({ type: 'Text', text: /다음 할 일/ })).toBeUndefined()
  await ui.unmount()
})

test('제거 요청을 바로 보내지 못했고 입력창에 쓰던 글이 있으면 띠를 되돌리고 그 항목을 다시 고름', async ($, on) => {
  const world = engine(on, { isDropped: true, draft: '쓰던 글' })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-3' })
  await ui.press({ key: 'remove' })

  expect(world.filled).toEqual([])
  expect(world.toasts).toEqual(['바로 보내지 못했습니다. 입력창에 쓰던 내용이 있어 넣지 않았습니다'])
  expect(await ui.find({ type: 'Text', text: /^📌 오피스타이쿤 수정$/ })).toBeDefined()
  await ui.press({ key: 'back' })
  expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 3( |$)/ })).toBeDefined()
  await ui.unmount()
})

test('제거 요청을 바로 보내지 못하면 같은 글을 입력창에 넣고 띠에서는 뺀 채로 둠', async ($, on) => {
  const world = engine(on, { isDropped: true })
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))
  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })

  await ui.press({ key: 'pick-2' })
  await ui.press({ key: 'remove' })

  expect(world.filled).toEqual(['다음 할 일 제거:\n- 항목: 봉고캣 휴일 전날 · (선택) 오늘 밤 켜지는지 보기'])
  expect(world.toasts).toEqual(['바로 보내지 못해 입력창에 넣었습니다'])
  expect(await ui.find({ type: 'Text', text: /◆ 다음 할 일 2( |$)/ })).toBeDefined()
  await ui.unmount()
})

test('/next <번호> 제거는 그 항목을 띠에서 빼고 제거 요청을 보냄', async ($, on) => {
  const world = engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', REPLY))

  // 시험 키트는 명령 훅 안의 $.prompt.submit을 거절해 입력창에 넣는 경로를 봄(/next 진행 시험과 같은 사정)
  expect((await $.command.run({ ...RUN, args: '1 제거' })).text).toBe('1번 항목 제거 요청을 바로 보내지 못해 입력창에 넣었습니다')
  expect(world.filled).toEqual(['다음 할 일 제거:\n- 항목: 다음 할 일 모드 설계 · 설계 문서 1절 결정 항목에 번호로 답하기'])
  expect(((await $.command.run({ ...RUN, args: '' })).text ?? '').startsWith('다음 할 일 2\n1. 봉고캣 휴일 전날')).toBe(true)
  expect((await $.command.run({ ...RUN, args: '9 제거' })).text?.startsWith('9번 항목이 없습니다')).toBe(true)
})

test('터미널 띠는 작업 이름을 한 열로 맞추고 꼬리를 줄 오른쪽 끝에 붙이며, 묶음이 바뀌는 자리에 소제목을 둠', async ($, on) => {
  engine(on)
  await $.session.start(START)
  await $.turn.complete(answer('t1', [
    '**다음 할 일**',
    '',
    '▸ **짧은 일**',
    '  (선택) 해 보기',
    '',
    '▸ **이름이 조금 더 긴 일**',
    '  확인하기',
    `  [바로가기: ${WORKER}]`,
    '',
    '🤖 **Claude**',
    '',
    '▸ **결정 반영**',
    '  답을 받으면 반영',
    '',
    '**📌 이전 요청 다음 할 일**',
    '',
    '▸ **머지 확인** · 브랜치 머지 확인',
  ].join('\n')))
  const cells = (text: string) => [...text].reduce((sum, ch) => sum + (/[가-힣]/.test(ch) ? 2 : 1), 0)

  const ui = await $.ui.mount({ ...BAND, surface: 'terminal' })
  const rows = (await ui.findAll({ type: 'Button' })).map(one => one.text)
  // 작업 이름 열 폭은 가장 긴 '이름이 조금 더 긴 일'(20칸), 꼬리는 카드 테두리·여백 4칸과 단축키 표시 3칸을 뺀 73칸 끝에 맞춤
  const column = (name: string) => `${name}${' '.repeat(20 - cells(name))}  `
  expect(rows[0]).toBe(`${column('짧은 일')}해 보기${' '.repeat(73 - 22 - cells('해 보기') - cells('선택'))}선택`)
  expect(cells(rows[0] ?? '')).toBe(73)
  expect(rows[1]?.startsWith('이름이 조금 더 긴 일  확인하기 ')).toBe(true)
  expect(rows[1]?.endsWith('  ↗ 워커')).toBe(true)
  expect(cells(rows[1] ?? '')).toBe(73)
  expect(rows[2]).toBe(`${column('결정 반영')}답을 받으면 반영`)
  expect(rows[3]).toBe(`${column('머지 확인')}브랜치 머지 확인`)
  // 묶음 소제목은 카드 안 폭(76칸)을 채우는 점선 줄, 🤖 Claude만 푸른 회색
  const titles = await ui.findAll({ type: 'Text', text: /^┄┄ / })
  expect(titles.map(one => one.text.replace(/ ┄+$/, ''))).toEqual(['┄┄ 🤖 Claude', '┄┄ 📌 이전 요청'])
  expect(titles.map(one => cells(one.text.replace('🤖', '가').replace('📌', '가')))).toEqual([76, 76])
  expect(titles.map(one => one.props.color)).toEqual([COLOR.claude, COLOR.task])
  // 선택 항목은 줄 전체를 흐리게, 작업 이름은 굵게
  const first = await ui.find({ type: 'Text', text: /^짧은 일 +$/ })
  expect([first?.props.bold, first?.props.color]).toEqual([true, COLOR.dim])
  expect((await ui.find({ type: 'Text', text: /^해 보기$/ }))?.props.color).toBe(COLOR.dim)
  await ui.unmount()

  // 데스크톱은 글꼴 폭이 달라 열을 맞추지 않고 두 칸씩 띄워 이으며, 카드 테두리 없이 제목 줄과 소제목 한 줄을 둠
  const desktop = await $.ui.mount({ ...BAND, surface: 'desktop' })
  expect((await desktop.findAll({ type: 'Button' })).map(one => one.text).slice(0, 2)).toEqual(['짧은 일  해 보기  선택', '이름이 조금 더 긴 일  확인하기  ↗ 워커'])
  expect(await desktop.find({ type: 'Text', text: /^🤖 Claude$/ })).toBeDefined()
  await desktop.unmount()
})
