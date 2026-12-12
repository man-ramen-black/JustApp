// The wording of a city's rank on the Market tab. Puts numbers already worked out into sentences.
import { formatAmount, formatShare } from './game-format.js'

export const NUMERALS = Object.freeze(['I', 'II', 'III', 'IV', 'V'])

/** "II", or the number itself past the numerals. */
export const numeral = (rank) => NUMERALS[rank - 1] ?? String(rank)

/** A city that rose a rank, told over the world's rooms. */
export const CITY_RANK_EVENT = {
  rose: (name, rank, title) => `${name} 등급 ${numeral(rank)}${title ? ` · ${title}` : ''} 달성!`
}

export const CITY_RANK = {
  rank: (rank, title) => `등급 ${numeral(rank)} · ${title}`,
  badge: (rank) => `등급 ${numeral(rank)}`,
  note: '여기서 하는 모든 거래와 노점에서 산 모든 물건이 이 도시의 평판을 쌓습니다. 평판이 충분하면 ' +
    '헌장을 사서 등급을 올립니다. 등급이 오르면 수수료가 낮아지고 노점 물건이 좋아지며, 세계의 모든 ' +
    '파티가 혜택을 받습니다.',
  standing: '평판',
  standingText: (standing, needed, rank) =>
    `등급 ${numeral(rank)}까지 ${formatAmount(standing)} / ${formatAmount(needed)}`,
  standingReady: (needed, rank) => `${formatAmount(needed)} 달성: 등급 ${numeral(rank)} 준비 완료`,
  standingTop: (standing) => `${formatAmount(standing)}: 이 도시의 마지막 등급`,
  fee: (fee) => `이곳 수수료: ${formatShare(fee)}`,
  festival: '이번 주 축제: 주가 끝날 때까지 이곳 수수료가 1%p 낮습니다',
  festivalBadge: '축제',
  perks: '보유한 헌장',
  perk: (name, text) => `${name}: ${text}`,
  next: (rank, title) => `다음: 등급 ${numeral(rank)} · ${title}`,
  feeCut: (cut) => `이곳 수수료 ${formatShare(cut).replace('%', '')}%p 인하`,
  extraOffer: '노점이 하루에 장비를 하나 더 내놓습니다',
  tierBonus: '노점이 한 단계 높은 장비를 팝니다',
  relicMoreOften: '노점에 유물이 더 자주 나옵니다',
  legendary: (names) => `노점에서 가끔 전설 장비를 팝니다: ${names}`,
  charter: '헌장',
  buy: (name) => `${name} 구매`,
  buyAria: (name, city, rank) => `${name} 구매: ${city} 등급 ${numeral(rank)} 달성`,
  top: '이 도시는 마지막 등급에 이르렀습니다.',
  coins: '코인',
  blocks: {
    standing: (short) => `먼저 이곳에서 거래해 평판을 ${formatAmount(short)} 더 쌓아야 합니다`,
    coins: (short) => `코인 ${formatAmount(short)} 부족`,
    materials: '재료 부족',
    viewOnly: ''
  }
}

/** A legendary piece on a city's stall, drawn as a relic on offer is (stall-relic-view.js). */
export const STALL_LEGENDARY = {
  kicker: '전설',
  ownsAll: '이 도시의 전설 물건이 나와 있지만, 받을 방이 이미 모두 가지고 있습니다.',
  soldToday: '오늘의 전설 물건은 팔렸습니다. 가끔 다른 물건이 나옵니다.',
  buyLabel: (name, price) => `전설 ${name}, ${price}에 구매`
}
