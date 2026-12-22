import { expect, test } from 'claude-code/testing'

import { isListKeepingText, itemLine, listText, proceedDraft, proceedText, questionDraft, questionText, removeText } from '../hooks/message'
import { cellsOf, oneLineCells, plainText, rowLabel } from '../hooks/row'
import type { TodoItem } from '../types'

const WORKER_ITEM: TodoItem = { key: '오피스타이쿤 수정 · 브랜치 머지 확인', name: '오피스타이쿤 수정', task: '브랜치 머지 확인', list: 'earlier', owner: 'user', isOptional: false, worker: 'term_4ca675c5-aaaa' }
const PLAIN_ITEM: TodoItem = { key: '(선택) 태블릿에서 띠 확인', name: '', task: '(선택) 태블릿에서 띠 확인', list: 'now', owner: 'user', isOptional: true }
const CLAUDE_ITEM: TodoItem = { key: '결정 반영 · 답을 받으면 반영', name: '결정 반영', task: '답을 받으면 반영', list: 'now', owner: 'claude', isOptional: false }

test('한글은 두 칸으로 세어 한 줄로 자름', () => {
  expect(cellsOf('가a')).toBe(3)
  expect(oneLineCells('가나다라', 5)).toBe('가나…')
  expect(oneLineCells('abc\n  d', 10)).toBe('abc d')
})

test('띠 줄에서는 마크다운 표시를 빼고 목록 표시와 워커 꼬리를 붙임', () => {
  expect(plainText('**굵게** `코드` 1\\~2')).toBe('굵게 코드 1~2')
  expect(rowLabel(WORKER_ITEM, 80)).toBe('📌 오피스타이쿤 수정 · 브랜치 머지 확인  ↗ 워커')
  expect(rowLabel(CLAUDE_ITEM, 80)).toBe('🤖 결정 반영 · 답을 받으면 반영')
  expect(rowLabel(PLAIN_ITEM, 80)).toBe('(선택) 태블릿에서 띠 확인')
  expect(rowLabel(WORKER_ITEM, 20).endsWith('…  ↗ 워커')).toBe(true)
})

test('진행 초안은 끝 추가 요청 줄을 비워 두고, /next 글은 덧붙인 글이 있을 때만 그 줄을 담음', () => {
  expect(itemLine(PLAIN_ITEM)).toBe('(선택) 태블릿에서 띠 확인')
  expect(proceedText(WORKER_ITEM)).toBe('다음 할 일 진행:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인\n- 워커: [바로가기: term_4ca675c5-aaaa]')
  expect(proceedText(PLAIN_ITEM)).toBe('다음 할 일 진행:\n- 항목: (선택) 태블릿에서 띠 확인')
  expect(proceedText(PLAIN_ITEM, '  ')).toBe(proceedText(PLAIN_ITEM))
  expect(proceedText(PLAIN_ITEM, ' 테스트도 같이 고쳐줘 ')).toBe('다음 할 일 진행:\n- 항목: (선택) 태블릿에서 띠 확인\n- 추가 요청: 테스트도 같이 고쳐줘')
  expect(proceedDraft(WORKER_ITEM)).toBe('다음 할 일 진행:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인\n- 워커: [바로가기: term_4ca675c5-aaaa]\n- 추가 요청: ')
})

test('질문 초안은 끝 질문 줄을 비워 두고, /next 글은 그 줄을 채우거나 비운 채 보냄', () => {
  expect(questionDraft(WORKER_ITEM)).toBe('다음 할 일 질문:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인\n- 워커: [바로가기: term_4ca675c5-aaaa]\n- 질문: ')
  expect(questionText(PLAIN_ITEM, ' 왜 이렇게 하나요 ')).toBe('다음 할 일 질문:\n- 항목: (선택) 태블릿에서 띠 확인\n- 질문: 왜 이렇게 하나요')
  expect(questionText(PLAIN_ITEM, '')).toBe('다음 할 일 질문:\n- 항목: (선택) 태블릿에서 띠 확인\n- 질문:')
  expect([questionDraft(PLAIN_ITEM), proceedDraft(PLAIN_ITEM), removeText(PLAIN_ITEM)].map(isListKeepingText)).toEqual([true, false, false])
  expect(['\nYou have 1 orchestration message. Run `orca orchestration check --terminal term_a`.', 'You have 3 orchestration messages. Run …', '메일 You have 1 orchestration message.'].map(isListKeepingText)).toEqual([true, true, false])
})

test('제거 글은 표식과 항목 원문만 담고 워커 줄은 담지 않음', () => {
  expect(removeText(WORKER_ITEM)).toBe('다음 할 일 제거:\n- 항목: 오피스타이쿤 수정 · 브랜치 머지 확인')
  expect(removeText(PLAIN_ITEM)).toBe('다음 할 일 제거:\n- 항목: (선택) 태블릿에서 띠 확인')
})

test('/next 목록 글', () => {
  expect(listText([WORKER_ITEM, CLAUDE_ITEM])).toBe([
    '다음 할 일 2',
    '1. 📌 오피스타이쿤 수정 · 브랜치 머지 확인 ↗ 워커',
    '2. 🤖 결정 반영 · 답을 받으면 반영',
    '',
    '/next <번호>: 진행',
    '/next <번호> 진행 [글]: 글을 덧붙이면 그 요청을 반영해 진행',
    '/next <번호> 질문 [글]: 상세 내용 묻기, 글을 덧붙이면 그 질문의 답 받기',
    '/next <번호> 탭: 워커 탭 열기',
    '/next <번호> 제거: 하지 않을 일로 목록에서 빼기',
  ].join('\n'))
  expect(listText([])).toBe('다음 할 일이 없습니다. 마지막 응답에 다음 할 일 목록이 없습니다.')
})
