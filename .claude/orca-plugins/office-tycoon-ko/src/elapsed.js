// 경과 시간 문구: 상세 패널·마우스 카드의 상태 조합(`완료 12분째`)과 머리 위 표시(완료 `12분 전`, 작업 중 `12분째`, 응답 대기 `?3분째` 등)가 함께 사용
// (원본에 없는 한국어 사본 전용 파일)

/**
 * `from`부터 `now`까지의 경과 시간 문구(`12초`, `5분`, `2시간`)
 *
 * `from`이 없으면(0, undefined) 빈 문자열. 시계가 어긋나 `from`이 미래여도 `0초`로 표시.
 */
export function elapsedLabel(from, now) {
  if (!from) return ''
  const s = Math.max(0, Math.round((now - from) / 1000))
  if (s < 60) return `${s}초`
  const m = Math.round(s / 60)
  if (m < 60) return `${m}분`
  return `${Math.round(m / 60)}시간`
}

/**
 * 완료 경과 시간의 기준 시각
 *
 * 완료 상태가 아니면 null. 워커가 준 상태 시작 시각(`since`)을 먼저 쓰고, 없으면 패널이 완료를 본 시각(`doneAt`).
 */
export function doneBase(state, since, doneAt) {
  if (state !== 'done') return null
  return since || doneAt || null
}

/** 완료 캐릭터 머리 위에 그릴 경과 시간 문구(`12분 전`), 그리지 않을 때는 null */
export function doneAgo(state, since, doneAt, now) {
  const from = doneBase(state, since, doneAt)
  return from ? `${elapsedLabel(from, now)} 전` : null
}

/**
 * 작업 중 캐릭터 머리 위에 그릴 작업 경과 시간 문구(`12분째`), 그리지 않을 때는 null
 *
 * 기준은 워커가 준 상태 시작 시각(`since`, 이번 작업 차례가 시작된 시각).
 */
export function workingFor(state, since, now) {
  if (state !== 'working' || !since) return null
  return `${elapsedLabel(since, now)}째`
}

/**
 * 작업 중이 아니면서 끝나지도 않은 상태의 머리 위 문구 앞 기호
 *
 * monitoring은 휴게 공간에서 쉬는 모습이라 완료·유휴와 구분되도록, waiting·blocked는 모니터의 작은 `?`·`!`만으로는
 * 한눈에 찾기 어려워 표시. 표가 기존 표(`12분째`)보다 한 글자만 길도록 상태 이름 대신 기호 한 글자이며,
 * waiting·blocked는 모니터의 `?`·`!`와 같은 기호.
 */
const PENDING_PREFIX = { monitoring: '⋯', waiting: '?', blocked: '!' }

/**
 * 백그라운드 작업 대기·응답 대기·막힘 캐릭터 머리 위에 그릴 문구(`⋯12분째`, `?3분째`, `!1분째`), 그리지 않을 때는 null
 *
 * 기준은 워커가 준 상태 시작 시각(`since`). 응답 대기는 워커가 Orca의 대기 판정 시각을 우선해서 넣음.
 */
export function pendingFor(state, since, now) {
  const prefix = PENDING_PREFIX[state]
  if (!prefix || !since) return null
  return `${prefix}${elapsedLabel(since, now)}째`
}

/**
 * 머리 위 경과 시간 표 하나의 문구와 종류, 그리지 않을 때는 null
 *
 * 종류는 `done`(완료 후), `working`(작업 중), 그 밖에는 상태 이름(`monitoring`, `waiting`, `blocked`).
 * 완료 기준 시각은 [doneBase]와 같음.
 */
export function headTime(state, since, doneAt, now) {
  const ago = doneAgo(state, since, doneAt, now)
  if (ago) return { text: ago, kind: 'done' }
  const working = workingFor(state, since, now)
  if (working) return { text: working, kind: 'working' }
  const pending = pendingFor(state, since, now)
  return pending ? { text: pending, kind: state } : null
}
