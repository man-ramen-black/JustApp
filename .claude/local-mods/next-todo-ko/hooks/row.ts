import type { TodoItem } from '../types'

// 터미널에서 두 칸을 차지하는 글자(한글·한자·전각·그림 문자)
const isWide = (code: number) =>
  (code >= 0x1100 && code <= 0x115f) || (code >= 0x2e80 && code <= 0xa4cf) || (code >= 0xac00 && code <= 0xd7a3)
  || (code >= 0xf900 && code <= 0xfaff) || (code >= 0xfe30 && code <= 0xfe4f) || (code >= 0xff00 && code <= 0xff60)
  || (code >= 0xffe0 && code <= 0xffe6) || (code >= 0x1f300 && code <= 0x1faff) || (code >= 0x20000 && code <= 0x3fffd)

// 터미널에서 차지하는 칸 수
export const cellsOf = (text: string) => [...text].reduce((sum, ch) => sum + (isWide(ch.codePointAt(0)!) ? 2 : 1), 0)

/**
 * 터미널 칸 수 기준 한 줄 자르기
 *
 * 글자 수로 자르면 한글이 두 배 폭으로 넘쳐 띠 줄이 다음 줄로 밀림.
 */
export const oneLineCells = (text: string, cells: number) => {
  const chars = [...text.replace(/\s+/g, ' ').trim()]
  const widths = chars.map(ch => (isWide(ch.codePointAt(0)!) ? 2 : 1))
  if (widths.reduce((sum, w) => sum + w, 0) <= cells) {
    return chars.join('')
  }
  let used = 0
  let kept = ''
  for (const [at, ch] of chars.entries()) {
    if (used + widths[at]! > Math.max(1, cells) - 1) {
      break
    }
    used += widths[at]!
    kept += ch
  }
  return `${kept}…`
}

// 띠에 그릴 때 뺄 마크다운 표시(굵게, 코드, 물결표 이스케이프)
export const plainText = (text: string) => text.replace(/\*\*/g, '').replace(/`/g, '').replace(/\\~/g, '~')

// 작업 이름 앞 표시: 📌 이전 요청 목록, 🤖 Claude 몫
export const markOf = (item: TodoItem) => (item.list === 'earlier' ? '📌 ' : item.owner === 'claude' ? '🤖 ' : '')

/**
 * 띠의 항목 한 줄 글
 *
 * cells는 번호 단축키 표시(`1: `)를 뺀 칸 수. 워커 표시는 자르지 않고 끝에 남김.
 */
export function rowLabel(item: TodoItem, cells: number): string {
  const tail = item.worker ? '  ↗ 워커' : ''
  const head = `${markOf(item)}${[plainText(item.name), plainText(item.task)].filter(Boolean).join(' · ')}`
  return `${oneLineCells(head, Math.max(4, cells - cellsOf(tail)))}${tail}`
}

// 할 일·작업 이름 앞 (선택) 표시(띠는 줄 끝 꼬리로 옮겨 그림)
const OPTIONAL_HEAD = /^\(선택\)\s*/
// 띠 줄의 작업 이름 열이 차지할 수 있는 칸 비율
const NAME_COLUMN_RATIO = 0.4
// 작업 이름 열과 할 일, 할 일과 꼬리 사이
const COLUMN_GAP = '  '

// 띠 묶음: 이번 요청의 사용자 몫, Claude 몫, 📌 이전 요청
export type Group = 'user' | 'claude' | 'earlier'
export const groupOf = (item: TodoItem): Group => (item.list === 'earlier' ? 'earlier' : item.owner === 'claude' ? 'claude' : 'user')
export const GROUP_TITLE: Record<Group, string> = { user: '이번 요청', claude: '🤖 Claude', earlier: '📌 이전 요청' }

const bareName = (item: TodoItem) => plainText(item.name).replace(OPTIONAL_HEAD, '')
const padCells = (text: string, cells: number) => `${text}${' '.repeat(Math.max(0, cells - cellsOf(text)))}`

/**
 * 띠 줄의 작업 이름 열 폭
 *
 * 가장 긴 작업 이름에 맞추되 줄 폭의 40%를 넘으면 그 폭에서 자름(할 일이 보일 자리를 남김).
 */
export const nameColumnCells = (items: readonly TodoItem[], cells: number) =>
  Math.min(Math.max(0, ...items.map(one => cellsOf(bareName(one)))), Math.floor(cells * NAME_COLUMN_RATIO))

/**
 * 띠 줄 조각: 작업 이름 열, 할 일, 꼬리 앞 빈칸, 꼬리(워커·선택)
 *
 * cells는 번호 단축키 표시(`1: `)를 뺀 칸 수, nameCells는 작업 이름 열 폭.
 * isAligned면 작업 이름을 열 폭으로 채우고 꼬리를 줄 오른쪽 끝에 붙임(고정폭 글꼴인 터미널만).
 * 아니면 작업 이름과 할 일, 꼬리를 두 칸씩 띄워 이음.
 */
export function rowParts(item: TodoItem, nameCells: number, cells: number, isAligned: boolean) {
  const name = bareName(item)
  const task = plainText(item.task).replace(OPTIONAL_HEAD, '')
  const worker = item.worker ? '↗ 워커' : ''
  const optional = item.isOptional ? '선택' : ''
  const tail = [worker, optional].filter(Boolean).join(COLUMN_GAP)
  if (!isAligned) {
    return { name: name ? `${name}${COLUMN_GAP}` : '', task, pad: tail ? COLUMN_GAP : '', worker, optional }
  }
  const nameText = nameCells > 0 ? `${padCells(oneLineCells(name, nameCells), nameCells)}${COLUMN_GAP}` : ''
  const taskCells = Math.max(4, cells - cellsOf(nameText) - (tail ? cellsOf(tail) + cellsOf(COLUMN_GAP) : 0))
  const taskText = oneLineCells(task, taskCells)
  const pad = tail ? ' '.repeat(Math.max(0, taskCells - cellsOf(taskText)) + cellsOf(COLUMN_GAP)) : ''
  return { name: nameText, task: taskText, pad, worker, optional }
}
