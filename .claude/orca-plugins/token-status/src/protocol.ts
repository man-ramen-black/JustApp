// 패널과 워커가 함께 읽는 요청·이벤트·자료 형식
export {}

/** 행 색: danger 초기화 전 소진 예상, warning 80% 이상, success 초기화까지 버팀, neutral 추정 불가·미사용 */
export type Risk = 'danger' | 'warning' | 'success' | 'neutral'

/** 계정·한도 하나의 표시 행(문구는 워커가 만들어 패널은 그리기만 함) */
export type LimitRow = {
  key: string
  /** `nm_axtf_ai13 · 주간`, `Codex · 5시간` */
  title: string
  source: 'claude' | 'codex'
  /** cswap에서 지금 사용 중인 Claude 계정(Codex는 늘 true) */
  active: boolean
  percent: number
  risk: Risk
  /** `빠름 · 12/16(수) 05:07쯤 소진 예상`, `여유 · 초기화까지 버팀 (예상 77%)` */
  trend: string
  /** `균등 기준 81% · 초기화 12/15(화) 06:00 (1일 7시간 뒤)` */
  detail: string
  /** 정렬용: 초기화 전 소진 예상 시각(ms) */
  exhaustAt: number | null
  /** 정렬용: 사용률 - 균등 기준 */
  margin: number
}

export type SourceError = { source: string; message: string }

export type StatusSnapshot = {
  /** 소진 위험이 큰 순 */
  rows: LimitRow[]
  errors: SourceError[]
  /** Codex 무료 초기화 크레딧 안내 */
  note: string | null
  fetchedAt: number
}

export type StatusState = {
  snapshot: StatusSnapshot | null
  refreshing: boolean
  refreshMinutes: number
}

declare module 'orca' {
  interface PluginRequests {
    /** 마지막 조회 결과와 조회 중 여부 */
    'status.get': { output: StatusState }
    /** 바로 다시 조회(이미 조회 중이면 그 결과를 기다림) */
    'status.refresh': { output: StatusState }
  }
  interface PluginPanelEvents {
    /** 조회 시작·끝마다 열린 패널 전부에 보냄 */
    'status.changed': StatusState
  }
}
