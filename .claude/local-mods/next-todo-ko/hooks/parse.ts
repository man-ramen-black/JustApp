import type { TodoItem } from '../types'

// 목록 제목 줄
const NOW_TITLE = /^\*\*다음 할 일\*\*$/
const EARLIER_TITLE = /^\*\*📌 이전 요청 다음 할 일\*\*$/
// 어디서든 목록이 끝나는 줄(세션 완료 줄, 구분선, 마크다운 제목)
const END_LINE = /^(?:\*\*세션 완료:\*\*|-{3,}$|#{1,6}\s)/
// 경로만 있는 줄(응답 끝 산출 파일 경로 목록), 항목 문단 밖에서만 목록 끝
const PATH_LINE = /^(?:[A-Za-z]:[\\/]|\/|~[\\/])/
// 할 사람 묶음 머리
const USER_HEAD = /^🙋\s*\*\*[^*]+\*\*$/
const CLAUDE_HEAD = /^🤖\s*\*\*[^*]+\*\*$/
// 항목 줄: ▸ 문단은 들여써도 항목, - 목록은 맨 앞에서만 항목(들여쓴 - 줄은 하위 목록)
const ARROW_ITEM = /^[ \t]*▸[ \t]+(.+)$/
const DASH_ITEM = /^-[ \t]+(.+)$/
const SHORTCUT_LINE = /^\[바로가기:\s*(term_[\w-]+)\]$/
const SHORTCUT = /\s*\[바로가기:\s*(term_[\w-]+)\]/g
const NAMED = /^\*\*(.+?)\*\*\s*·\s*(.*)$/
// 작업 이름만 있는 항목 첫 줄(할 일은 다음 줄에 들여 씀), 이름 뒤 (선택)은 할 일 앞으로 옮김
const NAME_ONLY = /^\*\*([^*]+)\*\*\s*(\(선택\))?$/
const OPTIONAL = /^\(선택\)/
// 백틱 세 개로 감싼 코드 블록
const CODE_BLOCK = /^[ \t]*```[\s\S]*?^[ \t]*```[^\n]*$/gm

// isArrow: ▸ 문단으로 시작한 항목(바로 아래 - 줄을 선택지로 붙임)
type Draft = { text: string; list: TodoItem['list']; owner: TodoItem['owner']; isArrow: boolean; worker?: string }

// 항목 문단 글을 이름·할 일·워커로 나눈 항목
function toItem(draft: Draft): TodoItem {
  const inline = [...draft.text.matchAll(SHORTCUT)][0]?.[1]
  const body = draft.text.replace(SHORTCUT, '').trim()
  const named = NAMED.exec(body) ?? NAME_ONLY.exec(body)
  const name = named ? named[1]!.trim() : ''
  const task = (named ? named[2] ?? '' : body).trim()
  const worker = draft.worker ?? inline
  return {
    key: name && task ? `${name} · ${task}` : name || task,
    name,
    task,
    list: draft.list,
    owner: draft.owner,
    isOptional: OPTIONAL.test(task) || OPTIONAL.test(name),
    ...(worker ? { worker } : {}),
  }
}

/**
 * 응답 글에서 다음 할 일 항목 읽기
 *
 * 꼴은 JustApp CLAUDE.md 상태 라벨 규칙의 `다음 할 일`·`📌 이전 요청 다음 할 일` 목록.
 * 규칙은 `▸ **작업 이름**` 줄 아래에 할 일을 들여 쓰는 두 줄 문단이고, 한 줄 문단(`▸ **작업 이름** · 할 일`)과 `- ` 목록도 읽음.
 * 두 줄 문단의 할 일 줄은 `·`로 이어 한 줄 꼴과 같은 열쇠가 되게 함.
 * `▸` 문단 바로 아래(빈 줄 없이) `- ` 줄은 그 항목의 선택지라 새 항목으로 보지 않고 이어 붙임.
 * 이번 응답 목록과 이전 요청 목록에 같은 항목이 있으면 먼저 나온 것만 남기고, 워커는 어느 쪽에 있든 남김.
 */
export function parseTodos(answer: string): TodoItem[] {
  const drafts: Draft[] = []
  let list: TodoItem['list'] | undefined
  let owner: TodoItem['owner'] = 'user'
  let current: Draft | undefined

  for (const raw of answer.replace(CODE_BLOCK, '').split(/\r?\n/)) {
    const line = raw.trim()
    // 목록 제목: 새 목록 시작
    if (NOW_TITLE.test(line) || EARLIER_TITLE.test(line)) {
      list = NOW_TITLE.test(line) ? 'now' : 'earlier'
      owner = 'user'
      current = undefined
      continue
    }
    if (!list) continue
    // 빈 줄: 항목 문단 끝
    if (!line) {
      current = undefined
      continue
    }
    // 목록 끝 줄
    if (END_LINE.test(line) || (!current && PATH_LINE.test(line))) {
      list = undefined
      current = undefined
      continue
    }
    // 할 사람 머리(이전 요청 목록은 늘 사용자 몫)
    if (USER_HEAD.test(line) || CLAUDE_HEAD.test(line)) {
      owner = CLAUDE_HEAD.test(line) ? 'claude' : 'user'
      current = undefined
      continue
    }
    // 항목 바로 다음 줄의 워커 바로가기
    const shortcut = SHORTCUT_LINE.exec(line)
    if (shortcut) {
      if (current && !current.worker) current.worker = shortcut[1]
      continue
    }
    // 새 항목(▸ 문단 바로 아래 - 줄은 이어지는 줄로 넘김)
    const arrow = ARROW_ITEM.exec(raw)
    const dash = current?.isArrow ? null : DASH_ITEM.exec(raw)
    const item = arrow ?? dash
    if (item) {
      current = { text: item[1]!.trim(), list, owner: list === 'earlier' ? 'user' : owner, isArrow: arrow !== null }
      drafts.push(current)
      continue
    }
    // 같은 문단의 이어지는 줄(작업 이름만 있는 첫 줄 다음 줄은 할 일)
    if (current) {
      const nameOnly = NAME_ONLY.exec(current.text)
      current.text = nameOnly ? `**${nameOnly[1]}** · ${nameOnly[2] ? `${nameOnly[2]} ` : ''}${line}` : `${current.text} ${line}`
    }
  }

  // 같은 열쇠는 처음 것만, 처음 것에 없는 워커는 뒤 것에서 가져옴
  const kept = new Map<string, TodoItem>()
  for (const one of drafts.map(toItem)) {
    const first = kept.get(one.key)
    if (!first) kept.set(one.key, one)
    else if (!first.worker && one.worker) kept.set(one.key, { ...first, worker: one.worker })
  }
  return [...kept.values()]
}

// 워커 바로가기 핸들 꼴(orca 명령 인자로 넘기는 값)
const HANDLE = /^term_[\w-]+$/

/**
 * 대화에서 되살린 띠 목록 가운데 꼴이 맞는 항목
 *
 * lasts로 남긴 값은 대화 파일에서 되살아나고 그 파일은 누구나 고칠 수 있어(타입 문서 StateSetOptions.lasts) 그대로 믿지 않음.
 * 워커 핸들은 orca 명령 인자가 되므로 핸들 꼴만 받음.
 */
export function checkedTodos(value: unknown): TodoItem[] {
  if (!Array.isArray(value)) return []
  return value.flatMap((one): TodoItem[] => {
    if (typeof one !== 'object' || one === null) return []
    const { key, name, task, list, owner, isOptional, worker } = one as Record<string, unknown>
    const isValid = typeof key === 'string' && typeof name === 'string' && typeof task === 'string'
      && (list === 'now' || list === 'earlier') && (owner === 'user' || owner === 'claude') && typeof isOptional === 'boolean'
      && (worker === undefined || (typeof worker === 'string' && HANDLE.test(worker)))
    if (!isValid) return []
    return [{ key, name, task, list, owner, isOptional, ...(worker ? { worker } : {}) }]
  })
}
