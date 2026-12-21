import { expect, test } from 'claude-code/testing'

import { checkedTodos, parseTodos } from '../hooks/parse'

test('▸ 문단과 할 사람 머리, 바로가기 줄, 📌 목록을 읽고 경로 목록에서 멈춤', () => {
  const answer = [
    '**사용자 차례:** 결정 문서에 답해 주세요',
    '',
    '**다음 할 일**',
    '',
    '🙋 **사용자**',
    '',
    '▸ **머지 확인** · 브랜치 머지 확인',
    '[바로가기: term_4ca675c5-aaaa]',
    '',
    '▸ **실기기 확인** · (선택) 태블릿에서 화면 확인',
    '',
    '🤖 **코디네이터**',
    '',
    '▸ **결정 반영** · 결정 문서 답을 받으면 반영',
    '',
    '**📌 이전 요청 다음 할 일**',
    '',
    '▸ **오피스타이쿤 수정** · 브랜치 머지 확인',
    '',
    'C:/Users/t/docs/decision.md',
    '- 경로 뒤 목록 줄은 항목이 아님',
  ].join('\n')

  expect(parseTodos(answer)).toEqual([
    { key: '머지 확인 · 브랜치 머지 확인', name: '머지 확인', task: '브랜치 머지 확인', list: 'now', owner: 'user', isOptional: false, worker: 'term_4ca675c5-aaaa' },
    { key: '실기기 확인 · (선택) 태블릿에서 화면 확인', name: '실기기 확인', task: '(선택) 태블릿에서 화면 확인', list: 'now', owner: 'user', isOptional: true },
    { key: '결정 반영 · 결정 문서 답을 받으면 반영', name: '결정 반영', task: '결정 문서 답을 받으면 반영', list: 'now', owner: 'claude', isOptional: false },
    { key: '오피스타이쿤 수정 · 브랜치 머지 확인', name: '오피스타이쿤 수정', task: '브랜치 머지 확인', list: 'earlier', owner: 'user', isOptional: false },
  ])
})

test('- 목록, 머리 없는 목록, 이어지는 줄과 하위 목록, 세션 완료 줄에서 멈춤', () => {
  const answer = [
    '**다음 할 일**',
    '- **머지** · release에 머지할지 말씀해 주세요',
    '  워크트리: C:/x',
    '    - 하위 설명',
    '- (선택) 태블릿에서 띠 확인',
    '',
    '**세션 완료:** 끝났습니다.',
    '- 끝난 뒤 줄',
  ].join('\n')

  expect(parseTodos(answer).map(one => [one.name, one.task, one.isOptional, one.owner])).toEqual([
    ['머지', 'release에 머지할지 말씀해 주세요 워크트리: C:/x - 하위 설명', false, 'user'],
    ['', '(선택) 태블릿에서 띠 확인', true, 'user'],
  ])
})

test('코드 블록 안의 목록과 목록 제목이 없는 답은 항목이 없음', () => {
  expect(parseTodos(['설명', '```', '**다음 할 일**', '▸ **가** · 나', '```', '끝'].join('\n'))).toEqual([])
  expect(parseTodos('목록 없는 답')).toEqual([])
  expect(parseTodos('')).toEqual([])
})

test('글 안의 바로가기, 구분선에서 멈춤, 두 목록에 같은 항목은 한 번만', () => {
  const answer = [
    '**다음 할 일**',
    '',
    '▸ **오피스타이쿤 수정** · 브랜치 머지 확인 [바로가기: term_4ca675c5-bbbb]',
    '',
    '---',
    '',
    '- 다른 요청 답의 목록 줄',
    '',
    '**📌 이전 요청 다음 할 일**',
    '',
    '▸ **오피스타이쿤 수정** · 브랜치 머지 확인',
  ].join('\n')

  expect(parseTodos(answer)).toEqual([
    { key: '오피스타이쿤 수정 · 브랜치 머지 확인', name: '오피스타이쿤 수정', task: '브랜치 머지 확인', list: 'now', owner: 'user', isOptional: false, worker: 'term_4ca675c5-bbbb' },
  ])
})

test('줄 끝이 CRLF여도 같게 읽음', () => {
  expect(parseTodos('**다음 할 일**\r\n\r\n▸ **가** · 나\r\n').map(one => one.key)).toEqual(['가 · 나'])
})

test('▸ 문단 바로 아래 - 줄은 그 항목의 이어지는 줄, - 항목끼리는 각각 항목', () => {
  const answer = [
    '**다음 할 일**',
    '',
    '▸ **결정** · 아래 중 골라 주세요',
    '- A: 지금 방식',
    '- B: 새 방식',
    '',
    '- **머지** · 머지 확인',
    '- **정리** · 워크트리 정리',
  ].join('\n')

  expect(parseTodos(answer).map(one => one.key)).toEqual([
    '결정 · 아래 중 골라 주세요 - A: 지금 방식 - B: 새 방식',
    '머지 · 머지 확인',
    '정리 · 워크트리 정리',
  ])
})

test('같은 항목을 하나로 줄일 때 먼저 나온 항목에 없는 워커는 뒤 항목에서 가져옴', () => {
  const answer = [
    '**다음 할 일**',
    '',
    '▸ **오피스타이쿤 수정** · 브랜치 머지 확인',
    '',
    '**📌 이전 요청 다음 할 일**',
    '',
    '▸ **오피스타이쿤 수정** · 브랜치 머지 확인',
    '[바로가기: term_4ca675c5-cccc]',
  ].join('\n')

  expect(parseTodos(answer)).toEqual([
    { key: '오피스타이쿤 수정 · 브랜치 머지 확인', name: '오피스타이쿤 수정', task: '브랜치 머지 확인', list: 'now', owner: 'user', isOptional: false, worker: 'term_4ca675c5-cccc' },
  ])
})

test('작업 이름이 (선택)으로 시작해도 선택 항목', () => {
  expect(parseTodos('**다음 할 일**\n\n▸ **(선택) 실기기 확인** · 태블릿에서 띠 보기').map(one => one.isOptional)).toEqual([true])
})

test('되살린 값은 배열의 꼴 맞는 항목만 남김', () => {
  const good = { key: '가 · 나', name: '가', task: '나', list: 'earlier', owner: 'claude', isOptional: true }
  expect(checkedTodos([good, { ...good, worker: 'term_a-1' }, { ...good, owner: 'bot' }, { ...good, name: 1 }, { ...good, worker: 'x' }, undefined])).toEqual([
    good,
    { ...good, worker: 'term_a-1' },
  ])
  expect(checkedTodos({ items: [good] })).toEqual([])
  expect(checkedTodos(undefined)).toEqual([])
})

test('두 줄 문단은 작업 이름 줄 아래 할 일 줄을 ·로 이어 한 줄 꼴과 같은 항목으로 읽음', () => {
  const answer = [
    '**다음 할 일**',
    '',
    '▸ **머지 확인**',
    '  브랜치 머지 확인',
    '  [바로가기: term_4ca675c5-aaaa]',
    '',
    '▸ **실기기 확인**',
    '  (선택) 태블릿에서',
    '  화면 확인',
    '',
    '▸ **이름만 있는 일**',
    '',
    '▸ **release 머지** (선택)',
    '  색이 괜찮으면 머지하라고 말하기',
    '',
    '**📌 이전 요청 다음 할 일**',
    '',
    '▸ **머지 확인** · 브랜치 머지 확인',
  ].join('\n')

  expect(parseTodos(answer)).toEqual([
    { key: '머지 확인 · 브랜치 머지 확인', name: '머지 확인', task: '브랜치 머지 확인', list: 'now', owner: 'user', isOptional: false, worker: 'term_4ca675c5-aaaa' },
    { key: '실기기 확인 · (선택) 태블릿에서 화면 확인', name: '실기기 확인', task: '(선택) 태블릿에서 화면 확인', list: 'now', owner: 'user', isOptional: true },
    { key: '이름만 있는 일', name: '이름만 있는 일', task: '', list: 'now', owner: 'user', isOptional: false },
    { key: 'release 머지 · (선택) 색이 괜찮으면 머지하라고 말하기', name: 'release 머지', task: '(선택) 색이 괜찮으면 머지하라고 말하기', list: 'now', owner: 'user', isOptional: true },
  ])
})
