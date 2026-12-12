// 한국어 조사 선택. 이름·수치 뒤에 붙는 조사를 앞말의 받침에 맞춤(src/support/korean.mjs와 같은 내용)

/** 받침 없이 읽히는 숫자 끝자리(2 이, 4 사, 5 오, 9 구) */
const DIGITS_WITHOUT_FINAL = new Set(['2', '4', '5', '9'])
/** 받침이 ㄹ로 읽히는 숫자 끝자리(1 일, 7 칠, 8 팔) */
const DIGITS_WITH_RIEUL = new Set(['1', '7', '8'])
/** 받침으로 읽히는 영문 단어 끝 글자(…m 엠, …n 언), l은 ㄹ 받침으로 따로 판정 */
const LATIN_WITH_FINAL = new Set(['m', 'n'])
/** 받침으로 읽히는 대문자 약어 끝 글자(M 엠, N 엔), L 엘과 R 알은 ㄹ 받침으로 따로 판정 */
const LETTER_NAMES_WITH_FINAL = new Set(['M', 'N'])
const LETTER_NAMES_WITH_RIEUL = new Set(['L', 'R'])

/**
 * 마지막 글자의 받침 종류
 *
 * 한글이 아닌 끝 글자는 읽는 소리로 어림함(숫자는 한자어 읽기, 대문자 약어는 글자 이름 읽기, 영문 단어는 l·m·n만 받침으로 봄).
 *
 * @returns {'none' | 'rieul' | 'other'}
 */
function finalOf(word) {
  const text = String(word ?? '').replace(/[\s)\]'"’”.,!?…]+$/u, '')
  const last = text.at(-1) ?? ''
  const code = last.charCodeAt(0) - 0xac00
  if (code >= 0 && code <= 11171) {
    const final = code % 28
    if (final === 0) return 'none'
    return final === 8 ? 'rieul' : 'other'
  }
  if (/[0-9]/.test(last)) {
    if (DIGITS_WITHOUT_FINAL.has(last)) return 'none'
    return DIGITS_WITH_RIEUL.has(last) ? 'rieul' : 'other'
  }
  // 대문자로만 된 끝 단어는 약어로 보고 글자 이름으로 읽음(PR 피알, HTML 에이치티엠엘)
  const lastWord = text.split(/[^A-Za-z]/).at(-1) ?? ''
  if (/^[A-Z]{2,}$/.test(lastWord)) {
    if (LETTER_NAMES_WITH_RIEUL.has(last)) return 'rieul'
    return LETTER_NAMES_WITH_FINAL.has(last) ? 'other' : 'none'
  }
  if (last.toLowerCase() === 'l') return 'rieul'
  return LATIN_WITH_FINAL.has(last.toLowerCase()) ? 'other' : 'none'
}

/**
 * 앞말에 맞는 조사를 붙인 문구: josa('고블린', '을/를') → '고블린을'
 *
 * 쌍은 '받침 있을 때/없을 때' 순서('을/를', '이/가', '은/는', '과/와', '이에요/예요', '으로/로').
 * '으로/로'는 ㄹ 받침 뒤에도 '로'를 씀.
 */
export function josa(word, pair) {
  const [withFinal, withoutFinal] = pair.split('/')
  const final = finalOf(word)
  const useWithout = final === 'none' || (pair === '으로/로' && final === 'rieul')
  return `${word}${useWithout ? withoutFinal : withFinal}`
}
