// Names for retired characters. The game keeps only a number for each (`nameId`); the same
// number always gives the same name, made of two short words. Never touches the DOM.

const FIRST_WORDS = [
  '호박', '잿빛', '자작', '가시덤불', '잉걸', '토끼풀', '구리', '땅거미',
  '불씨', '고사리', '부싯돌', '서리', '개암', '담쟁이', '노간주', '종다리',
  '단풍', '늪', '이끼', '쐐기풀', '참나무', '조약돌', '깃펜', '갈대',
  '마가목', '녹', '세이지', '석판', '괭이밥', '엉겅퀴', '버들', '굴뚝새'
]
const SECOND_WORDS = [
  '방울', '시냇물', '단추', '양초', '두건', '외투', '북', '깃털',
  '장갑', '하프', '모자', '갈고리', '주전자', '매듭', '등잔', '등불',
  '잎새', '베틀', '털장갑', '바늘', '피리', '주머니', '리본', '반지',
  '목도리', '불꽃', '숟가락', '돌멩이', '골무', '횃불', '호루라기', '심지'
]

/**
 * The name of a retired character: "이끼 등불".
 *
 * @param {number} nameId a whole number from the view state, possibly large
 */
export function retireeName(nameId) {
  const number = Math.abs(Math.floor(Number(nameId))) || 0
  const first = FIRST_WORDS[number % FIRST_WORDS.length]
  const second = SECOND_WORDS[Math.floor(number / FIRST_WORDS.length) % SECOND_WORDS.length]
  return `${first} ${second}`
}
