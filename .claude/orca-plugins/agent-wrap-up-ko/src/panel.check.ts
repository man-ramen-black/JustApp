// `orca plugin check` renders the panel once per scenario, each with the worker on a fresh host.
import { defineCheck } from 'orca/testing'
import type { WrapUpSnapshot } from './protocol'

function snapshot(over: Partial<WrapUpSnapshot> = {}): WrapUpSnapshot {
  return {
    items: [],
    archived: [],
    settings: { notify: true, previewChars: 700, hiddenWorkspaces: [], ignoreExisting: true, popup: true },
    error: null,
    refreshedAt: Date.UTC(2026, 11, 7, 4, 0, 0),
    ...over
  }
}

const card = {
  sessionId: 'aaaaaaaa-1111-2222-3333-444444444444',
  agent: 'codex',
  title: '버그 하나 수정',
  workspace: 'main',
  workspaceId: null,
  terminalId: null,
  repoPath: null,
  worktreeId: 'folder:370315df-6196-43f8-9849-f6a7761ea13d',
  signal: 'done' as const,
  outcome: null,
  reply: '고쳤습니다. 세 경로 모두 확인했고 테스트도 전부 통과합니다.',
  replyTruncated: false,
  replyFull: null,
  at: 1_000,
  kind: 'chat' as const,
  queuedDraft: null
}

export default defineCheck({
  empty: { requests: { 'wrapup.list': () => snapshot() } },
  waiting_on_person: {
    requests: {
      'wrapup.list': () =>
        snapshot({
          items: [
            { ...card, signal: 'needs-person' },
            { ...card, sessionId: 'bbbbbbbb-1111-2222-3333-444444444444', title: '다른 세션', reply: '방안 하나를 골라 주세요.' }
          ]
        })
    }
  },
  read_error: {
    requests: { 'wrapup.list': () => snapshot({ error: 'orca CLI를 찾을 수 없습니다(Orca 업데이트 중이거나 /Applications에 없음).' }) }
  },
  full_reply_and_terminal: {
    requests: {
      'wrapup.list': () =>
        snapshot({
          items: [
            {
              ...card,
              workspaceId: 'ws-1',
              terminalId: 'term-1',
              replyFull:
                '세 경로 모두 확인했습니다.\n\n- `bun run check` 전부 통과\n- 마이그레이션은 두 방언에서 모두 실행\n- 번들 진입점은 그대로 host/sqlite 사용\n\n이번 변경도 features/README에 추가할까요?'
            },
            {
              ...card,
              sessionId: 'cccccccc-1111-2222-3333-444444444444',
              title: '터미널의 codex',
              kind: 'terminal',
              signal: 'needs-person',
              reply: '이 폴더에 커밋하지 않은 probe 파일이 하나 더 있습니다. 지울까요?'
            }
          ]
        })
    }
  }
})
