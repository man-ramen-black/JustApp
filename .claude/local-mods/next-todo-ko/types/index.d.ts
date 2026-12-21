/**
 * 응답 끝 다음 할 일 목록의 항목 하나
 */
export type TodoItem = {
  // 응답이 바뀌어도 고른 상태를 이어 가는 열쇠(작업 이름과 할 일)
  key: string
  // 굵은 글씨 작업 이름, 없으면 빈 글
  name: string
  // 할 일(같은 문단의 이어지는 줄은 공백 하나로 이음)
  task: string
  // now: 이번 응답 목록, earlier: 📌 이전 요청 목록
  list: 'now' | 'earlier'
  // 할 사람(🤖 머리 아래 항목은 claude)
  owner: 'user' | 'claude'
  // 할 일이나 작업 이름이 (선택)으로 시작하는 항목 여부
  isOptional: boolean
  // 항목의 [바로가기: term_…]가 가리키는 Orca 워커 탭 핸들
  worker?: string
}

/**
 * 고른 워커 항목의 Orca 탭 상태
 */
export type WorkerTab = {
  handle: string
  // checking: 조회 중, unknown: orca 명령 실패·시간 초과·읽을 수 없는 답(띠는 탭 상태 글을 뺌)
  state: 'checking' | 'open' | 'closed' | 'unknown'
  title?: string
}

declare module 'claude-code' {
  interface PluginState {
    'next-todo-ko': { items: Shaped<TodoItem[]>; picked: string | null; worker: WorkerTab | null; keepsList: boolean }
  }
}
