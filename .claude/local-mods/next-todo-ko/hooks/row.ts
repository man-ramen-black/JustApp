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
  const head = `${markOf(item)}${item.name ? `${plainText(item.name)} · ` : ''}${plainText(item.task)}`
  return `${oneLineCells(head, Math.max(4, cells - cellsOf(tail)))}${tail}`
}
