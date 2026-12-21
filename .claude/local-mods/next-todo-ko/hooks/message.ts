import type { TodoItem } from '../types'
import { markOf } from './row'

// 보내는 글 첫 줄(코디네이터 규칙이 이 표식으로 다음 할 일 모드 요청을 알아봄)
export const PROCEED_MARK = '다음 할 일 진행:'
export const FOLLOW_UP_MARK = '다음 할 일에 이어서 진행:'
export const REMOVE_MARK = '다음 할 일 제거:'
const EXTRA_LINE = '- 추가 요청: '

// 응답에 적힌 꼴 그대로의 항목 글
export const itemLine = (item: TodoItem) => (item.name && item.task ? `${item.name} · ${item.task}` : item.name || item.task)

// 항목 줄과, 워커 항목이면 바로가기 줄
const bodyOf = (item: TodoItem) => [`- 항목: ${itemLine(item)}`, ...(item.worker ? [`- 워커: [바로가기: ${item.worker}]`] : [])]

/**
 * [진행]으로 바로 보내는 글
 *
 * 받은 쪽이 할 일은 규칙 문서에 두고, 글에는 표식과 항목 원문만 담음.
 */
export const proceedText = (item: TodoItem) => [PROCEED_MARK, ...bodyOf(item)].join('\n')

// [추가 요청]으로 입력창에 넣는 초안(커서가 서는 끝 줄은 비워 둠)
export const followUpDraft = (item: TodoItem) => [FOLLOW_UP_MARK, ...bodyOf(item), EXTRA_LINE].join('\n')

// /next <번호> <글>로 바로 보내는 글
export const followUpText = (item: TodoItem, extra: string) => `${followUpDraft(item)}${extra.trim()}`

/**
 * [제거]로 바로 보내는 글
 *
 * 받은 쪽이 이후 목록에서 그 항목을 빼게 하는 요청(받는 쪽 규칙 없이 요청 글만으로 빼고 남은 항목을 다시 적음).
 * 워커 줄은 담지 않음: 코디네이터 규칙이 워커 줄을 그 워커를 지목한 것으로 읽어 일을 넘김.
 */
export const removeText = (item: TodoItem) => [REMOVE_MARK, `- 항목: ${itemLine(item)}`].join('\n')

// /next 목록 글
export function listText(items: readonly TodoItem[]): string {
  if (items.length === 0) return '다음 할 일이 없습니다. 마지막 응답에 다음 할 일 목록이 없습니다.'
  return [
    `다음 할 일 ${items.length}`,
    ...items.map((item, at) => `${at + 1}. ${markOf(item)}${itemLine(item)}${item.worker ? ' ↗ 워커' : ''}`),
    '',
    '/next <번호>: 진행',
    '/next <번호> <글>: 글을 덧붙여 보냄',
    '/next <번호> 탭: 워커 탭 열기',
    '/next <번호> 제거: 하지 않을 일로 목록에서 빼기',
  ].join('\n')
}
