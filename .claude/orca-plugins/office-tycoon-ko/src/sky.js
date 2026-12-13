// 로프트 창밖 시간대: 이 PC의 현재 시각으로 낮, 노을, 밤을 고름(화면 모드와 무관)
// (원본에 없는 한국어 사본 전용 파일)

/**
 * 달마다 15일 기준 서울 일출, 일몰 시각(분 단위, 1월부터)
 *
 * 그 달 안의 날짜 차이는 반영하지 않음(달 경계에서 최대 20분 안팎 어긋남).
 */
const SUN = [
  [7 * 60 + 47, 17 * 60 + 34],
  [7 * 60 + 26, 18 * 60 + 7],
  [6 * 60 + 51, 18 * 60 + 35],
  [6 * 60 + 7, 19 * 60 + 3],
  [5 * 60 + 33, 19 * 60 + 29],
  [5 * 60 + 11, 19 * 60 + 53],
  [5 * 60 + 20, 19 * 60 + 54],
  [5 * 60 + 44, 19 * 60 + 29],
  [6 * 60 + 9, 18 * 60 + 47],
  [6 * 60 + 35, 18 * 60 + 3],
  [7 * 60 + 5, 17 * 60 + 27],
  [7 * 60 + 33, 17 * 60 + 15]
]

/** 일출 전후 노을 구간(분) */
const DAWN_BEFORE = 30
const DAWN_AFTER = 30
/** 일몰 전후 노을 구간(분) */
const DUSK_BEFORE = 40
const DUSK_AFTER = 40

/**
 * `date`의 창밖 시간대: `'day'`, `'dusk'`(일출, 일몰 무렵 노을), `'night'`
 *
 * 이 PC의 지역 시각(`getHours`)을 서울 일출, 일몰표에 맞춰 판정.
 */
export function skyPhase(date) {
  const [sunrise, sunset] = SUN[date.getMonth()]
  const minute = date.getHours() * 60 + date.getMinutes()
  if (minute >= sunrise - DAWN_BEFORE && minute < sunrise + DAWN_AFTER) {
    return 'dusk'
  }
  if (minute >= sunset - DUSK_BEFORE && minute < sunset + DUSK_AFTER) {
    return 'dusk'
  }
  if (minute >= sunrise + DAWN_AFTER && minute < sunset - DUSK_BEFORE) {
    return 'day'
  }
  return 'night'
}
