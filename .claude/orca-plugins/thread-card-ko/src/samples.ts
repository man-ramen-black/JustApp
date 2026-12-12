// Made-up cards for tests and for `orca plugin check` scenarios. No real conversation is in here.
import type { CardState, ThreadCard } from './protocol.ts'

const base: ThreadCard = {
  kind: 'thread',
  sessionId: '11111111-2222-4333-8444-555555555555',
  title: '보고서 화면에 CSV 내보내기 추가',
  agent: 'claude',
  state: 'done',
  stateSince: 1_750_000_000_000 - 3 * 3_600_000,
  startedAt: 1_750_000_000_000 - 26 * 3_600_000,
  lastOpened: 1_750_000_000_000 - 20 * 3_600_000,
  lastError: null,
  changes: { branch: 'reports-csv-export', base: 'origin/main', files: 3, added: 126, removed: 8, uncommitted: 2 },
  loading: false,
  question: null,
  steps: [
    { text: '보고서 화면에 내보내기 버튼 추가', status: 'done', depth: 0 },
    { text: '화면과 같은 열 순서로 CSV 작성', status: 'done', depth: 0 },
    { text: '빈 보고서 테스트', status: 'current', depth: 0 },
    { text: '사용자 가이드 갱신', status: 'todo', depth: 0 }
  ],
  earlier: [],
  lastUser: '좋습니다. 빈 보고서 테스트도 추가하고, 열 순서는 화면과 같게 유지해 주세요.',
  earlierUser: [
    '기존 다운로드 버튼 스타일을 쓰고, 새 스타일은 만들지 마세요.',
    '보고서 화면에 CSV 내보내기를 추가해 주세요. 표에 보이는 열은 모두 넣어야 합니다.'
  ],
  lastAssistant:
    '완료했습니다. 이제 내보내기에 빈 보고서 테스트가 있습니다.\n\n- 열은 화면 순서를 따릅니다.\n- 빈 보고서는 머리글 행만 있는 파일을 만듭니다.\n\n테스트 42개가 모두 통과합니다. 아직 아무것도 커밋하지 않았습니다.',
  runningTool: null,
  readAt: 1_750_000_000_000,
  problem: null
}

export const samples = {
  done: base,
  working: {
    ...base,
    state: 'working',
    stateSince: null,
    runningTool: 'Bash',
    lastAssistant: '지금 빈 보고서 테스트를 추가하고 있습니다.'
  },
  question: {
    ...base,
    state: 'waiting',
    question: '숨긴 열도 내보낼 수 있습니다. 숨긴 열도 넣을까요, 화면에 보이는 열만 넣을까요?'
  },
  failed: {
    ...base,
    lastError: 'API Error: the request timed out after 3 attempts.',
    changes: { branch: 'main', base: null, files: 0, added: 0, removed: 0, uncommitted: 0 }
  },
  loading: {
    ...base,
    state: null,
    stateSince: null,
    lastOpened: null,
    changes: null,
    loading: true,
    steps: [],
    lastUser: null,
    earlierUser: [],
    lastAssistant: null,
    readAt: null
  },
  problem: { ...base, problem: 'Orca CLI가 아무것도 출력하지 않았습니다.' },
  noSteps: { ...base, steps: [] },
  earlierPlans: {
    ...base,
    earlier: [
      {
        at: 1_750_000_000_000 - 5 * 3_600_000,
        steps: [
          { text: '보고서 표가 열을 가져오는 위치 찾기', status: 'done', depth: 0 },
          { text: 'CSV와 스프레드시트 내보내기 중 선택', status: 'done', depth: 0 },
          { text: '내보내기에 쓸 날짜 형식 묻기', status: 'todo', depth: 0 }
        ]
      },
      {
        at: 1_750_000_000_000 - 23 * 3_600_000,
        steps: [
          { text: '느린 보고서 화면 재현', status: 'done', depth: 0 },
          { text: '날짜 필터용 인덱스 추가', status: 'done', depth: 0 }
        ]
      }
    ]
  },
  sideTrack: {
    ...base,
    state: 'working',
    steps: [
      { text: '보고서 화면에 내보내기 버튼 추가', status: 'done', depth: 0 },
      { text: '화면과 같은 열 순서로 CSV 작성', status: 'current', depth: 0 },
      { text: '내보내기에서 드러난 날짜 형식 수정', status: 'done', depth: 1 },
      { text: '합계가 화면과 다른 이유 확인', status: 'current', depth: 1 },
      { text: '합계 쿼리의 반올림', status: 'todo', depth: 2 },
      { text: '빈 보고서 테스트', status: 'todo', depth: 0 },
      { text: '사용자 가이드 갱신', status: 'todo', depth: 0 }
    ]
  },
  allDone: { ...base, steps: base.steps.map((step) => ({ ...step, status: 'done' })) },
  notAChat: { kind: 'none', reason: 'not-a-chat', detail: '선택한 탭이 채팅 스레드가 아닙니다.' },
  unreadable: {
    kind: 'none',
    reason: 'unreadable',
    detail: 'Orca 상태를 읽지 못했습니다: no such table: profile_state_document_parts'
  }
} satisfies Record<string, CardState>
