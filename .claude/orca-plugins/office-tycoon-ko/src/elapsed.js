// 경과 시간 문구: 상세 패널·마우스 카드의 상태 조합(`완료 12분째`)과 완료 캐릭터 머리 위 표시(`12분 전`)가 함께 사용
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
