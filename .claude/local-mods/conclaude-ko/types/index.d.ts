/**
 * Orca 코디네이터 우편함에서 읽은 우편 하나(워커 완료 보고, 막힘, 질문 등)
 *
 * 본문은 첫 문장만 한 줄로 남김.
 */
export type OrcaMessage = {
  id: string
  runId: string
  type: string
  subject: string
  body: string
  outcome?: string
  taskId?: string
  dispatchId?: string
  taskTitle?: string
}

export type Asked = {
  id: number
  text: string
  uuid?: string
  turnId?: string
  isIdle: boolean
  tldr?: string
  at?: number
  tookMs?: number
  answerKey?: string
  // 대화 행과 턴 시작 글에 맞춰 볼 글(text와 다를 때만, 우편 행은 그 우편을 알린 Orca 알림)
  prompt?: string
  // 목록에 보일 이름(text와 다를 때만, 후속 요청 초안의 추가 요청)
  title?: string
  group?: string
  groupBy?: 'auto' | 'link' | 'manual'
  followUpOf?: number
  orca?: OrcaMessage
}

export type SummaryJob = { turnId: string; answer: string; sessionId: string; tldr?: string; tries?: number }

// droppedMail: 지운 주제에 있던 우편 행의 우편 id(다음 우편함 읽기가 다시 넣지 않게 함)
export type SavedSession = { version: 1; sessionId: string; cwd: string; savedAt: number; asked: Asked[]; droppedMail?: string[] }

export type SavedMeta = { sessionId: string; cwd: string; savedAt: number; count: number; title: string }

export type PaneView = {
  mode: 'current' | 'saved' | 'detail'
  query?: string
  search?: string
  confirm?: 'clear' | 'delete' | 'group'
  // 지우기를 묻는 주제 이름(confirm group)
  group?: string
  detail?: SavedSession
  open?: { id: number; isFull?: boolean }
  seen?: number
}

export type PaneStatus = { text: string }

export type PaneLayout = 'group' | 'time'

declare module 'claude-code' {
  interface PluginState {
    'conclaude-ko': {
      asked: Asked[]
      turn: Shaped<{ turnId: string; sessionId: string | null; isFinished?: boolean } | null>
      jobs: SummaryJob[]
      view: PaneView
      saved: SavedMeta[]
      status: PaneStatus | null
      unsaved: SavedSession[]
      session: string | null
      isDirty: boolean
      locked: string | null
      answersVersion: number
      autoOpened: string | null
      layout: PaneLayout
      fold: Record<string, boolean>
      orcaRun: { sessionId: string; runId: string } | null
      droppedMail: string[]
    }
  }
}
