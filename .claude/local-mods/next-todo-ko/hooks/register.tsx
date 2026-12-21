import { atom, read, update } from 'claude-code'
import type { EngineInterface, Register } from 'claude-code'

import type { TodoItem, WorkerTab } from '../types'
import { followUpDraft, followUpText, listText, proceedText, removeText } from './message'
import { showWorker, switchToWorker } from './orca'
import { checkedTodos, parseTodos } from './parse'
import { cellsOf, GROUP_TITLE, groupOf, markOf, nameColumnCells, oneLineCells, plainText, rowLabel, rowParts } from './row'

// 띠 번호 단축키는 한 자리 숫자만 받음
const MAX_HOTKEY = 9
// 번호 단축키 표시(`1: `)가 차지하는 칸
const HOTKEY_CELLS = 3
// 목록 머리 줄의 수와 안내 사이
const HINT_GAP = '  ·  '
const USAGE = '사용법: /next, /next <번호>, /next <번호> <덧붙일 글>, /next <번호> 탭, /next <번호> 제거'
// 워커 탭 상태 글(unknown은 상태 글을 빼고 워커 이름만 보임)
const TAB_TEXT: Record<Exclude<WorkerTab['state'], 'unknown'>, string> = { checking: '확인 중', open: '열려 있음', closed: '닫혀 있음' }

// kept: 바로 보내지 못했고 입력창에 쓰던 글이 있어 넣지도 않음
type Sent = 'sent' | 'filled' | 'kept' | 'failed'
const SENT_TEXT: Record<Sent, string> = {
  sent: '보냈습니다',
  filled: '바로 보내지 못해 입력창에 넣었습니다',
  kept: '바로 보내지 못했습니다. 입력창에 쓰던 내용이 있어 넣지 않았습니다',
  failed: '보내지 못했습니다',
}

type Drafted = 'filled' | 'kept' | 'failed'
const DRAFT_TEXT: Record<Exclude<Drafted, 'filled'>, string> = { kept: '입력창에 쓰던 내용이 있어 넣지 않았습니다', failed: '입력창에 넣지 못했습니다' }

// 띠 목록, 고른 항목의 열쇠, 고른 워커 항목의 탭 상태
const items = atom({ plugin: 'next-todo-ko', key: 'items' } as const, [], { shape: 'items-1' })
const picked = atom({ plugin: 'next-todo-ko', key: 'picked' } as const, null)
const worker = atom({ plugin: 'next-todo-ko', key: 'worker' } as const, null)

// 띠 목록 가운데 꼴이 맞는 항목(대화에서 되살린 값은 고쳐졌을 수 있음)
const readItems = async ($: EngineInterface) => checkedTodos(await read($, items))

/**
 * 요청 바로 보내기, 막히면 같은 글을 입력창에 넣음
 *
 * consent는 사용자의 버튼 누름·명령 입력을 근거로 그 턴을 사용자의 턴으로 남기는 값.
 * asUser라 모델은 모드 안내 머리 없이 글만 읽고, 출처는 그대로 이 모드(`{ kind: 'plugin', name: 'next-todo-ko' }`).
 * 입력창에 쓰던 글은 덮어쓰지 않음(`prompt.fill` 기본 mode가 replace).
 */
async function send($: EngineInterface, text: string, consent: string): Promise<Sent> {
  const sent = await $.prompt.submit({ text, asUser: true, consent: consent.slice(0, 200) }).catch(() => undefined)
  if (sent && sent.drop === undefined) return 'sent'
  // 입력창을 읽지 못하면 덮어쓸 수 있어 넣지 않음
  const box = await $.prompt.read().catch(() => undefined)
  if (!box) return 'failed'
  if (box.text.trim()) return 'kept'
  const filled = await $.prompt.fill({ text }).catch(() => undefined)
  return filled?.isFilled ? 'filled' : 'failed'
}

/**
 * 추가 요청 초안을 입력창에 넣기
 *
 * 쓰던 글은 덮어쓰지 않음(요청 목록 모드 conclaude-ko의 후속 요청 버튼과 같은 동작).
 */
async function fillDraft($: EngineInterface, item: TodoItem): Promise<Drafted> {
  const box = await $.prompt.read().catch(() => undefined)
  if (!box) return 'failed'
  if (box.text.trim()) return 'kept'
  const filled = await $.prompt.fill({ text: followUpDraft(item) }).catch(() => undefined)
  return filled?.isFilled ? 'filled' : 'failed'
}

// 워커 탭으로 옮겨 가기, 못 옮기면 그 까닭
async function openTab($: EngineInterface, tab: WorkerTab): Promise<string | undefined> {
  if (tab.state === 'closed') return '워커 탭이 닫혀 있습니다'
  return (await switchToWorker($, tab.handle)) ? undefined : '워커 탭으로 옮겨 가지 못했습니다'
}

/**
 * 항목 제거: 띠에서 바로 빼고, 하지 않기로 한 일이라고 이 세션에 보냄
 *
 * 띠에서만 빼면 다음 응답 목록에 그 항목이 다시 적혀 또 뜨므로 받은 쪽이 이후 목록에서 빼도록 요청을 보냄.
 * 보내지도 입력창에 넣지도 못했으면 띠를 되돌림(그새 다른 답이 띠를 바꿨으면 그대로 둠).
 */
async function remove($: EngineInterface, item: TodoItem, consent: string): Promise<Sent> {
  const before = await readItems($)
  const after = before.filter(one => one.key !== item.key)
  await update($, items, () => after, { lasts: 'transcript' })
  await update($, picked, () => null)
  const sent = await send($, removeText(item), consent)
  if (sent === 'kept' || sent === 'failed') {
    const isUnchanged = (now: unknown) => {
      const list = checkedTodos(now)
      return list.length === after.length && list.every((one, at) => one.key === after[at]?.key)
    }
    await update($, items, now => (isUnchanged(now) ? before : now), { lasts: 'transcript' })
  }
  return sent
}

// 항목 고르기, 워커 항목이면 탭 상태를 한 번 읽음
async function pick($: EngineInterface, item: TodoItem) {
  await update($, picked, () => item.key)
  const handle = item.worker
  if (!handle) {
    await update($, worker, () => null)
    return
  }
  await update($, worker, () => ({ handle, state: 'checking' as const }))
  const tab = await showWorker($, handle)
  await update($, worker, now => (now?.handle === handle ? tab : now))
}

/**
 * /next 명령
 *
 * 번호는 띠와 같이 1부터. 결과 글은 대화에만 보이고 모델에는 가지 않음(isTextDisplayOnly).
 */
async function runNext($: EngineInterface, args: string): Promise<string> {
  const list = await readItems($)
  const asked = args.trim()
  if (!asked) return listText(list)
  const match = /^(\d+)(?:\s+([\s\S]+))?$/.exec(asked)
  if (!match) return `${USAGE}\n\n${listText(list)}`
  const at = Number(match[1])
  const item = list[at - 1]
  if (!item) return `${at}번 항목이 없습니다\n\n${listText(list)}`
  const extra = (match[2] ?? '').trim()
  if (extra === '탭') {
    if (!item.worker) return `${at}번 항목에는 워커 탭이 없습니다`
    return (await openTab($, await showWorker($, item.worker))) ?? `${at}번 항목의 워커 탭으로 옮겨 갔습니다`
  }
  if (extra === '제거') return `${at}번 항목 제거 요청을 ${SENT_TEXT[await remove($, item, `/next ${asked}`)]}`
  const sent = await send($, extra ? followUpText(item, extra) : proceedText(item), `/next ${asked}`)
  return `${at}번 항목을 ${SENT_TEXT[sent]}`
}

export const register: Register = on => {
  on('session.start', async ($, e, next) => {
    await $.command.register({
      name: 'next',
      immediate: true,
      description: '마지막 응답의 다음 할 일 목록 보기, /next <번호>로 진행, /next <번호> <글>로 글을 덧붙여 보냄, /next <번호> 탭으로 워커 탭 열기, /next <번호> 제거로 목록에서 빼기',
      argumentHint: '[번호] [덧붙일 글 | 탭 | 제거]',
    }).catch(() => undefined)
    return next(e)
  }).catch(($, e, next) => next(e))

  on('command.run', { command: 'next' }, async ($, e) => ({ text: await runNext($, e.args), isTextDisplayOnly: true as const }))
    .catch(() => ({ text: '/next를 처리하지 못했습니다', isTextDisplayOnly: true as const }))

  /**
   * 메인 대화의 답이 끝날 때마다 띠 목록을 그 답의 목록으로 바꿈
   *
   * 목록은 대화와 함께 남김(lasts): resume·fork는 되살리고, 되감기는 그 시점 목록으로 돌리고, /clear로 시작한 대화에는 남기지 않음.
   * 같은 프로세스 안 /resume에는 session.start가 다시 오지 않음.
   */
  on('turn.complete', async ($, e, next) => {
    // 서브에이전트 답, 중단·거절·오류로 끝난 턴, 글 없는 답(코디네이터가 워커 우편만 받은 턴)은 띠를 그대로 둠
    if (e.agentId || e.reason !== 'answer' || !e.answer.trim()) return next(e)
    const list = parseTodos(e.answer)
    await update($, items, () => list, { lasts: 'transcript' })
    await update($, picked, now => (now !== null && list.some(one => one.key === now) ? now : null))
    return next(e)
  }).catch(($, e, next) => next(e))

  on('ui.render', { component: 'AbovePrompt' }, async ($, e, next) => {
    const list = await readItems($)
    if (e.props.hasSurvey || list.length === 0) return next(e)
    const { Box, Button, Text } = $.ui.resolve(e)
    const cells = e.props.bodyColumns
    const key = await read($, picked)
    const at = list.findIndex(one => one.key === key)
    const item = list[at]
    // 빈 입력창에 친 숫자도 띠 버튼 단축키를 누르므로 단축키는 띠가 키보드를 쥐었을 때만 줌
    const isFocused = e.props.isFocused === true
    const hotkeyOf = (digit: string) => (isFocused ? { hotkey: digit } : {})

    // 목록 보기: 띠 폭 한 줄 머리, 묶음 소제목, 번호 붙은 항목 줄(굵은 작업 이름 열, 할 일, 오른쪽 끝 꼬리)
    if (!item) {
      const head = oneLineCells(`다음 할 일 ${list.length}`, cells)
      const hintCells = cells - cellsOf(head) - cellsOf(HINT_GAP)
      // 데스크톱은 isFocused를 주지 않을 수 있어 단축키가 없을 수 있음
      const hint = isFocused ? '번호를 눌러 고르기' : e.surface === 'desktop' ? '클릭으로 고르기' : 'ctrl+x tab 또는 클릭으로 고르기'
      // 작업 이름 열 맞춤은 고정폭 글꼴인 터미널에서만 맞음
      const isAligned = e.surface === 'terminal'
      const nameCells = isAligned ? nameColumnCells(list, cells - HOTKEY_CELLS) : 0
      return (
        <Box flexDirection="column">
          <Text bold>
            {head}
            {hintCells >= 4 ? <Text dimColor>{`${HINT_GAP}${oneLineCells(hint, hintCells)}`}</Text> : null}
          </Text>
          {list.flatMap((one, index) => {
            const digit = String(index + 1)
            const hasHotkey = isFocused && index < MAX_HOTKEY
            // 단축키 있는 plain 버튼은 엔진이 `1: `을 그리고, 없으면 글에 번호를 직접 붙임
            const prefix = hasHotkey ? '' : `${digit}: `
            const rowCells = cells - (hasHotkey ? HOTKEY_CELLS : cellsOf(prefix))
            const parts = rowParts(one, nameCells, rowCells, isAligned)
            const dim = one.isOptional ? { dimColor: true } : {}
            // 📌·🤖 표시는 줄마다 붙이지 않고 묶음이 바뀌는 자리에 소제목 한 줄로 씀(맨 앞 사용자 몫 묶음은 소제목 없음)
            const group = groupOf(one)
            const title = group !== (index > 0 ? groupOf(list[index - 1]!) : 'user')
              ? [<Text key={`group-${digit}`} dimColor>{`${isAligned ? ' '.repeat(HOTKEY_CELLS) : ''}${GROUP_TITLE[group]}`}</Text>]
              : []
            return [
              ...title,
              <Button
                key={`pick-${digit}`}
                plain
                {...(hasHotkey ? { hotkey: digit } : {})}
                {...dim}
                label={`${prefix}${rowLabel(one, rowCells)}`}
                onPress={() => pick($, one)}
              >
                {prefix ? <Text dimColor>{prefix}</Text> : null}
                {parts.name ? <Text bold {...dim}>{parts.name}</Text> : null}
                {parts.task ? <Text {...dim}>{parts.task}</Text> : null}
                {parts.pad ? <Text>{parts.pad}</Text> : null}
                {parts.worker ? <Text color="suggestion">{parts.worker}</Text> : null}
                {parts.worker && parts.optional ? <Text>{'  '}</Text> : null}
                {parts.optional ? <Text dimColor>{parts.optional}</Text> : null}
              </Button>,
            ]
          })}
        </Box>
      )
    }

    // 고른 항목 보기: 할 일, 워커 탭 제목과 상태, 버튼 줄(괄호 버튼은 단축키 번호를 그리지 않아 이름에 번호를 넣음)
    // 번호는 버튼마다 고정(워커 탭 열기가 없는 항목도 제거는 4)
    const handle = item.worker
    const tab = handle ? await read($, worker) : null
    const known = tab && tab.handle === handle ? tab : null
    const state: WorkerTab['state'] = known ? known.state : 'checking'
    const workerName = known?.title || handle?.slice(0, 13)
    const stateText = state === 'unknown' ? '' : ` · ${TAB_TEXT[state]}`
    // 띠가 키보드를 쥔 동안에는 Esc로 입력창에 돌려줘야 이어 쓸 수 있음(conclaude-ko 후속 요청 토스트와 같은 조건)
    const filledText = isFocused && e.surface !== 'desktop' ? '입력창에 넣었습니다. Esc를 누른 뒤 추가 요청을 쓰고 Enter를 누르세요.' : '입력창에 넣었습니다'
    return (
      <Box flexDirection="column">
        <Text bold>{oneLineCells(`다음 할 일 · ${markOf(item)}${plainText(item.name) || `${at + 1}번 항목`}`, cells)}</Text>
        <Text dimColor wrap="wrap">{`  ${plainText(item.task)}`}</Text>
        {handle ? <Text dimColor>{`  ${oneLineCells(`워커 ${workerName}${stateText}`, cells - 2)}`}</Text> : null}
        <Box gap="sm">
          <Button
            key="go"
            {...hotkeyOf('1')}
            variant="primary"
            label="1: 진행"
            onPress={async () => {
              // 보내기 전에 목록으로 돌려 두 번 눌러도 한 번만 보냄, 보내지도 넣지도 못했으면 그 항목을 다시 고름
              await update($, picked, () => null)
              const sent = await send($, proceedText(item), '다음 할 일 진행 버튼')
              if (sent === 'kept' || sent === 'failed') await update($, picked, () => item.key)
              if (sent !== 'sent') void $.ui.toast(SENT_TEXT[sent])
            }}
          />
          <Button
            key="more"
            {...hotkeyOf('2')}
            label="2: 추가 요청"
            onPress={async () => {
              const drafted = await fillDraft($, item)
              if (drafted !== 'filled') {
                void $.ui.toast(DRAFT_TEXT[drafted])
                return
              }
              await update($, picked, () => null)
              void $.ui.toast(filledText)
            }}
          />
          {handle ? (
            <Button
              key="tab"
              {...hotkeyOf('3')}
              label="3: 워커 탭 열기"
              {...(state === 'closed' ? { dimColor: true } : {})}
              onPress={async () => {
                const note = await openTab($, { handle, state })
                if (note) void $.ui.toast(note)
              }}
            />
          ) : null}
          <Button
            key="remove"
            {...hotkeyOf('4')}
            label="4: 제거"
            onPress={async () => {
              // 띠에서 먼저 빼 두 번 눌러도 한 번만 보냄, 보내지도 넣지도 못했으면 그 항목을 다시 고름
              const sent = await remove($, item, '다음 할 일 제거 버튼')
              if (sent === 'kept' || sent === 'failed') await update($, picked, () => item.key)
              if (sent !== 'sent') void $.ui.toast(SENT_TEXT[sent])
            }}
          />
          <Button key="back" {...hotkeyOf('0')} label="0: 목록" onPress={() => update($, picked, () => null)} />
        </Box>
      </Box>
    )
  })
}
