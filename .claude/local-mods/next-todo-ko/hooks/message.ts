import type { TodoItem } from '../types'
import { markOf } from './row'

// 보내는 글 첫 줄(코디네이터 규칙이 이 표식으로 다음 할 일 모드 요청을 알아봄)
export const PROCEED_MARK = '다음 할 일 진행:'
const EXTRA_LINE = '- 추가 요청: '
export const QUESTION_MARK = '다음 할 일 질문:'
const QUESTION_LINE = '- 질문: '
export const REMOVE_MARK = '다음 할 일 제거:'

// 응답에 적힌 꼴 그대로의 항목 글
export const itemLine = (item: TodoItem) => (item.name && item.task ? `${item.name} · ${item.task}` : item.name || item.task)

// 항목 줄과, 워커 항목이면 바로가기 줄
const bodyOf = (item: TodoItem) => [`- 항목: ${itemLine(item)}`, ...(item.worker ? [`- 워커: [바로가기: ${item.worker}]`] : [])]

/**
 * [진행]으로 입력창에 넣는 초안(커서가 서는 끝 줄은 비워 둠)
 *
 * 추가 요청 줄을 비운 채 보내면 항목 그대로, 채워 보내면 그 요청을 반영해 진행함.
 * 줄 구성을 바꾸면 이 꼴 전체를 대조하는 머지·push 보호 훅(`~/.claude/hooks/guard-pta-main-write.py`)의 PROCEED_TEXT도 함께 고침.
 */
export const proceedDraft = (item: TodoItem) => [PROCEED_MARK, ...bodyOf(item), EXTRA_LINE].join('\n')

// /next <번호>와 /next <번호> 진행 [글]로 바로 보내는 글(덧붙인 글이 없으면 추가 요청 줄을 뺌)
export const proceedText = (item: TodoItem, extra = '') =>
  extra.trim() ? `${proceedDraft(item)}${extra.trim()}` : [PROCEED_MARK, ...bodyOf(item)].join('\n')

/**
 * [질문]으로 입력창에 넣는 초안(커서가 서는 끝 줄은 비워 둠)
 *
 * 질문 줄을 비운 채 보내면 받은 쪽이 그 항목의 상세 내용을, 채워 보내면 그 질문의 답을 씀(받는 쪽 규칙은 JustApp `CLAUDE.md`).
 */
export const questionDraft = (item: TodoItem) => [QUESTION_MARK, ...bodyOf(item), QUESTION_LINE].join('\n')

// /next <번호> 질문 [글]로 바로 보내는 글
export const questionText = (item: TodoItem, question: string) => `${questionDraft(item)}${question.trim()}`.trimEnd()

// Orca가 코디네이터 세션에 우편 도착을 알리며 자동 입력하는 글(앞에 줄바꿈이 붙어 옴)
const WAKE = /^\s*You have \d+ orchestration messages?\./

// 그 답에 다음 할 일 목록이 없어도 띠를 그대로 둘 턴의 글(질문, Orca 깨움)
export const isListKeepingText = (text: string) => text.startsWith(QUESTION_MARK) || WAKE.test(text)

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
    '/next <번호> 진행 [글]: 글을 덧붙이면 그 요청을 반영해 진행',
    '/next <번호> 질문 [글]: 상세 내용 묻기, 글을 덧붙이면 그 질문의 답 받기',
    '/next <번호> 탭: 워커 탭 열기',
    '/next <번호> 제거: 하지 않을 일로 목록에서 빼기',
  ].join('\n')
}
