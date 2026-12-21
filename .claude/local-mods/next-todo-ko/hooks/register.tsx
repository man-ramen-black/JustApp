import { atom, read, update } from 'claude-code'
import type { EngineInterface, Register } from 'claude-code'

import type { TodoItem, WorkerTab } from '../types'
import { isListKeepingText, listText, proceedText, questionDraft, questionText, removeText } from './message'
import { showWorker, switchToWorker } from './orca'
import { checkedTodos, parseTodos } from './parse'
import { COLOR, GROUP_COLOR } from './look'
import { cellsOf, type Group, GROUP_TITLE, groupOf, markOf, nameColumnCells, oneLineCells, plainText, rowLabel, rowParts } from './row'

// 띠 번호 단축키는 한 자리 숫자만 받음
const MAX_HOTKEY = 9
// 번호 단축키 표시(`1: `)가 차지하는 칸
const HOTKEY_CELLS = 3
// 데스크톱 제목 줄의 제목과 안내 사이
const HINT_GAP = '  ·  '
// 터미널 카드의 테두리 두 칸과 좌우 여백 두 칸
const CARD_CELLS = 4
// 위 테두리에 겹쳐 쓴 제목·안내와 카드 모서리 사이 칸
const TITLE_OFFSET = 2
// 위 테두리 안내 앞뒤 빈칸 두 칸과 제목 사이 한 칸
const HINT_EDGE_CELLS = 3
// 위 테두리 안내를 잘라서라도 붙일 최소 칸
const MIN_HINT_CELLS = 4
// 고른 항목 보기의 워커 줄 머리(목록 줄 꼬리 `↗ 워커`와 같은 표시)
const WORKER_HEAD = '↗ 워커  '
const USAGE = '사용법: /next, /next <번호>, /next <번호> 질문 [덧붙일 질문], /next <번호> 탭, /next <번호> 제거'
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
// 지금 턴이 목록 없는 답에도 띠를 그대로 둘 글(질문, Orca 깨움)로 시작했는지
const keepsList = atom({ plugin: 'next-todo-ko', key: 'keepsList' } as const, false)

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
 * 질문 초안을 입력창에 넣기
 *
 * 쓰던 글은 덮어쓰지 않음(요청 목록 모드 conclaude-ko의 후속 요청 버튼과 같은 동작).
 */
async function fillDraft($: EngineInterface, text: string): Promise<Drafted> {
  const box = await $.prompt.read().catch(() => undefined)
  if (!box) return 'failed'
  if (box.text.trim()) return 'kept'
  const filled = await $.prompt.fill({ text }).catch(() => undefined)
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
  const question = /^질문(?:\s+([\s\S]*))?$/.exec(extra)
  if (question) return `${at}번 항목 질문을 ${SENT_TEXT[await send($, questionText(item, question[1] ?? ''), `/next ${asked}`)]}`
  if (extra) return `${USAGE}\n\n${listText(list)}`
  return `${at}번 항목을 ${SENT_TEXT[await send($, proceedText(item), `/next ${asked}`)]}`
}

export const register: Register = on => {
  on('session.start', async ($, e, next) => {
    await $.command.register({
      name: 'next',
      immediate: true,
      description: '마지막 응답의 다음 할 일 목록 보기, /next <번호>로 진행, /next <번호> 질문 [글]로 상세 내용이나 덧붙인 질문의 답 받기, /next <번호> 탭으로 워커 탭 열기, /next <번호> 제거로 목록에서 빼기',
      argumentHint: '[번호] [질문 [덧붙일 질문] | 탭 | 제거]',
    }).catch(() => undefined)
    return next(e)
  }).catch(($, e, next) => next(e))

  on('command.run', { command: 'next' }, async ($, e) => ({ text: await runNext($, e.args), isTextDisplayOnly: true as const }))
    .catch(() => ({ text: '/next를 처리하지 못했습니다', isTextDisplayOnly: true as const }))

  // 질문·Orca 깨움으로 시작한 턴인지 적어 둠(질문 초안은 사용자가 덧붙여 보내므로 보낸 글로 가름)
  on('turn.start', async ($, e, next) => {
    if (!e.agentId) await update($, keepsList, () => isListKeepingText(e.text))
    return next(e)
  }).catch(($, e, next) => next(e))

  /**
   * 메인 대화의 답이 끝날 때마다 띠 목록을 그 답의 목록으로 바꿈
   *
   * 목록은 대화와 함께 남김(lasts): resume·fork는 되살리고, 되감기는 그 시점 목록으로 돌리고, /clear로 시작한 대화에는 남기지 않음.
   * 같은 프로세스 안 /resume에는 session.start가 다시 오지 않음.
   */
  on('turn.complete', async ($, e, next) => {
    // 서브에이전트 답, 중단·거절·오류로 끝난 턴, 글 없는 답은 띠를 그대로 둠
    // 코디네이터가 워커 우편에 답할 글이 없을 때 쓰는 소프트 하이픈(U+00AD)은 trim이 지우지 않아 따로 뺌
    if (e.agentId || e.reason !== 'answer' || !e.answer.replace(/\u00AD/g, '').trim()) return next(e)
    const list = parseTodos(e.answer)
    // 질문 답과 Orca 깨움 턴의 답은 목록을 다시 적지 않아도 띠를 그대로 둠(답을 읽고, 워커 보고를 받은 뒤 이어서 고르게 함)
    const wasKeeping = await read($, keepsList)
    await update($, keepsList, () => false)
    if (wasKeeping && list.length === 0) return next(e)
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
    // 테두리 카드와 작업 이름 열 맞춤은 고정폭 글꼴인 터미널에서만 맞음(데스크톱은 앱이 띠 틀을 그림)
    const isTerminal = e.surface === 'terminal'
    const innerCells = isTerminal ? cells - CARD_CELLS : cells

    /**
     * 띠 틀: 터미널은 둥근 테두리 카드에 제목·안내를 위 테두리에 겹쳐 쓰고, 그 밖은 제목 줄 한 줄을 앞에 둠
     *
     * 겹쳐 쓴 글은 테두리 상자 뒤에 둔 절대 위치 형제여야 그려짐(테두리 상자 안에 두면 테두리에 가림).
     * 안내는 제목 오른쪽에 자리가 남을 때만 잘라 붙임.
     */
    const frame = (title: string, hint: string, body: unknown[]) => {
      if (!isTerminal) {
        return (
          <Box flexDirection="column">
            <Text bold color={COLOR.accent}>
              {`◆ ${title}`}
              {hint ? <Text color={COLOR.dim}>{`${HINT_GAP}${hint}`}</Text> : null}
            </Text>
            {body}
          </Box>
        )
      }
      const titleText = ` ◆ ${oneLineCells(title, cells - 2 * TITLE_OFFSET - cellsOf(' ◆  '))} `
      const hintCells = cells - 2 * TITLE_OFFSET - cellsOf(titleText) - HINT_EDGE_CELLS
      const hintText = hint && hintCells >= MIN_HINT_CELLS ? ` ${oneLineCells(hint, hintCells)} ` : ''
      return (
        <Box flexDirection="column">
          <Box borderStyle="round" borderColor={COLOR.border} flexDirection="column" paddingX={1} width={cells}>
            {body}
          </Box>
          <Box position="absolute" top={0} left={TITLE_OFFSET}>
            <Text bold color={COLOR.accent}>{titleText}</Text>
          </Box>
          {hintText ? (
            <Box position="absolute" top={0} right={TITLE_OFFSET}>
              <Text color={COLOR.dim}>{hintText}</Text>
            </Box>
          ) : null}
        </Box>
      )
    }

    // 목록 보기: 번호 붙은 항목 줄(굵은 작업 이름 열, 할 일, 오른쪽 끝 꼬리), 묶음이 바뀌는 자리에 소제목
    if (!item) {
      // 데스크톱은 isFocused를 주지 않을 수 있어 단축키가 없을 수 있음
      const hint = isFocused ? '번호를 눌러 고르기' : e.surface === 'desktop' ? '클릭으로 고르기' : 'ctrl+x tab 또는 클릭으로 고르기'
      const nameCells = isTerminal ? nameColumnCells(list, innerCells - HOTKEY_CELLS) : 0
      // 📌·🤖 표시는 줄마다 붙이지 않고 묶음이 바뀌는 자리에 소제목 한 줄로 씀(맨 앞 사용자 몫 묶음은 소제목 없음)
      const groupTitle = (group: Group, digit: string) => {
        const head = isTerminal ? `┄┄ ${GROUP_TITLE[group]} ` : GROUP_TITLE[group]
        const rule = isTerminal ? '┄'.repeat(Math.max(0, innerCells - cellsOf(head))) : ''
        return <Text key={`group-${digit}`} color={GROUP_COLOR[group]}>{`${head}${rule}`}</Text>
      }
      const rows = list.flatMap((one, index) => {
        const digit = String(index + 1)
        const hasHotkey = isFocused && index < MAX_HOTKEY
        // 단축키 있는 plain 버튼은 엔진이 `1: `을 그리고, 없으면 같은 색으로 글에 번호를 직접 붙임
        const prefix = hasHotkey ? '' : `${digit}: `
        const rowCells = innerCells - (hasHotkey ? HOTKEY_CELLS : cellsOf(prefix))
        const parts = rowParts(one, nameCells, rowCells, isTerminal)
        const group = groupOf(one)
        const title = group !== (index > 0 ? groupOf(list[index - 1]!) : 'user') ? [groupTitle(group, digit)] : []
        return [
          ...title,
          <Button
            key={`pick-${digit}`}
            plain
            {...(hasHotkey ? { hotkey: digit } : {})}
            label={`${prefix}${rowLabel(one, rowCells)}`}
            onPress={() => pick($, one)}
          >
            {prefix ? <Text color="suggestion">{prefix}</Text> : null}
            {parts.name ? <Text bold color={one.isOptional ? COLOR.dim : COLOR.name}>{parts.name}</Text> : null}
            {parts.task ? <Text color={one.isOptional ? COLOR.dim : COLOR.task}>{parts.task}</Text> : null}
            {parts.pad ? <Text>{parts.pad}</Text> : null}
            {parts.worker ? <Text bold color={COLOR.worker}>{parts.worker}</Text> : null}
            {parts.worker && parts.optional ? <Text>{'  '}</Text> : null}
            {parts.optional ? <Text color={COLOR.dim}>{parts.optional}</Text> : null}
          </Button>,
        ]
      })
      return frame(`다음 할 일 ${list.length}`, hint, rows)
    }

    // 고른 항목 보기: 작업 이름, 할 일, 워커 탭 제목과 상태, 버튼 줄
    // 번호는 버튼마다 고정(워커 탭 열기가 없는 항목도 제거는 4)
    const handle = item.worker
    const tab = handle ? await read($, worker) : null
    const known = tab && tab.handle === handle ? tab : null
    const state: WorkerTab['state'] = known ? known.state : 'checking'
    const workerName = known?.title || handle?.slice(0, 13)
    const stateText = state === 'unknown' ? '' : ` · ${TAB_TEXT[state]}`
    // 진행: 보내기 전에 목록으로 돌려 두 번 눌러도 한 번만 보냄, 보내지도 넣지도 못했으면 그 항목을 다시 고름
    const sendPicked = async (text: string, consent: string) => {
      await update($, picked, () => null)
      const sent = await send($, text, consent)
      if (sent === 'kept' || sent === 'failed') await update($, picked, () => item.key)
      if (sent !== 'sent') void $.ui.toast(SENT_TEXT[sent])
    }
    // 띠가 키보드를 쥔 동안에는 Esc로 입력창에 돌려줘야 이어 쓸 수 있음(conclaude-ko 후속 요청 토스트와 같은 조건)
    const filledText = isFocused && e.surface !== 'desktop'
      ? '입력창에 넣었습니다. Esc를 누른 뒤 질문을 덧붙이거나 그대로 Enter를 누르세요.'
      : '입력창에 넣었습니다. 질문을 덧붙이거나 그대로 보내세요.'

    /**
     * 버튼 하나: 터미널은 바탕색을 깐 칩, 그 밖은 앱 버튼
     *
     * 이름에는 번호를 넣음(단축키가 없을 때 엔진이 번호를 그리지 않음). 터미널 칩은 단축키가 없으면 번호를 직접 붙임.
     */
    const chip = (one: { key: string; digit: string; text: string; color: string; background?: string; isDim?: boolean; onPress: () => unknown }) => {
      const label = `${one.digit}: ${one.text}`
      if (!isTerminal) {
        const look = one.key === 'go' ? { variant: 'primary' as const } : one.isDim ? { dimColor: true } : {}
        return <Button key={one.key} {...hotkeyOf(one.digit)} {...look} label={label} onPress={one.onPress} />
      }
      const shown = one.key === 'tab' ? `↗ ${one.text}` : one.text
      return (
        <Button key={one.key} plain {...hotkeyOf(one.digit)} label={label} onPress={one.onPress}>
          {isFocused ? null : <Text color="suggestion">{`${one.digit}: `}</Text>}
          <Text bold color={one.color} {...(one.background ? { backgroundColor: one.background } : {})}>
            {one.background ? ` ${shown} ` : shown}
          </Text>
        </Button>
      )
    }
    const buttons = [
      chip({
        key: 'go',
        digit: '1',
        text: '진행',
        color: COLOR.accent,
        background: COLOR.goBg,
        onPress: () => sendPicked(proceedText(item), '다음 할 일 진행 버튼'),
      }),
      // 질문: 작업을 진행시키지 않고 답만 받는 버튼이라 회색 칩, 질문을 덧붙일 수 있게 초안으로 넣음
      chip({
        key: 'ask',
        digit: '2',
        text: '질문',
        color: COLOR.text,
        background: COLOR.chipBg,
        onPress: async () => {
          const drafted = await fillDraft($, questionDraft(item))
          if (drafted !== 'filled') {
            void $.ui.toast(DRAFT_TEXT[drafted])
            return
          }
          await update($, picked, () => null)
          void $.ui.toast(filledText)
        },
      }),
      ...(handle
        ? [
            chip({
              key: 'tab',
              digit: '3',
              text: '워커 탭 열기',
              ...(state === 'closed' ? { color: COLOR.dim, isDim: true } : { color: COLOR.worker, background: COLOR.workerBg }),
              onPress: async () => {
                const note = await openTab($, { handle, state })
                if (note) void $.ui.toast(note)
              },
            }),
          ]
        : []),
      chip({
        key: 'remove',
        digit: '4',
        text: '제거',
        color: COLOR.remove,
        background: COLOR.removeBg,
        onPress: async () => {
          // 띠에서 먼저 빼 두 번 눌러도 한 번만 보냄, 보내지도 넣지도 못했으면 그 항목을 다시 고름
          const sent = await remove($, item, '다음 할 일 제거 버튼')
          if (sent === 'kept' || sent === 'failed') await update($, picked, () => item.key)
          if (sent !== 'sent') void $.ui.toast(SENT_TEXT[sent])
        },
      }),
      chip({ key: 'back', digit: '0', text: '목록', color: COLOR.dim, onPress: () => update($, picked, () => null) }),
    ]
    const name = `${markOf(item)}${plainText(item.name) || `${at + 1}번 항목`}`
    return frame(`다음 할 일 ${at + 1}/${list.length}`, '', [
      <Text key="name" bold color={COLOR.name}>{isTerminal ? oneLineCells(name, innerCells) : name}</Text>,
      <Text key="task" color={COLOR.text} wrap="wrap">{plainText(item.task)}</Text>,
      handle ? (
        <Text key="worker" color={state === 'closed' ? COLOR.dim : COLOR.worker}>
          {`${WORKER_HEAD}${oneLineCells(`${workerName}${stateText}`, innerCells - cellsOf(WORKER_HEAD))}`}
        </Text>
      ) : null,
      <Box key="buttons" gap={isTerminal ? 2 : 'sm'}>
        {buttons}
      </Box>,
    ])
  })
}
