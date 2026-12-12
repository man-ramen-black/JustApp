// The wording of the Market tab, apart from labels.js, which is past the size a module should
// have. Computes nothing beyond putting numbers already worked out into sentences.
import { josa } from './korean.js'
import { formatAmount } from './game-format.js'
import { materialLabel, skillLabel, slotText } from './labels.js'

export const MARKET = {
  cities: '도시',
  citiesNote: '도시마다 직접 만드는 것은 싸게 팔고 원하는 것은 비싸게 삽니다. 거래마다 수수료가 붙고, ' +
    '크게 팔면 그곳 가격이 회복될 때까지 떨어집니다. 위에 재료와 함께 보이는 코인은 판매로 얻고, ' +
    '도시 노점에서 장비를 사는 데 씁니다.',
  visit: (name) => `${name} 방문`,
  back: '모든 도시',
  locked: (level) => `세계 Lv ${level}에 열림`,
  sellsCheap: '싸게 파는 것:',
  paysWell: '비싸게 사는 것:',
  noWorld: '아직 세계에서 플레이하는 방이 없습니다. 첫 방이 참여하면 시장이 열립니다.',
  sell: '판매',
  sellNote: '팔수록 가격이 떨어집니다. 합계에 이미 반영되어 있습니다.',
  nothingToSell: '아직 팔 것이 없습니다. 재료는 처치와 채집으로 얻습니다.',
  trade: '거래',
  tradeNote: (city) => `재료 하나를 ${josa(city, '이/가')} 만드는 다른 재료로 한 번에 바꿉니다. 판매와 ` +
    '구매가 함께 일어나며 각각 수수료가 붙습니다.',
  youGive: '내는 것',
  youGet: '받는 것',
  giveMaterial: '낼 재료',
  getMaterial: '받을 재료',
  max: '최대',
  sellOpen: '판매…',
  sellClose: '닫기',
  stall: '노점',
  stallNote: '지금 몬스터가 떨어뜨리는 것보다 한 단계 높은 장비. 매일 새 물건이 나옵니다.',
  goesTo: '받는 방',
  buy: '구매',
  wanted: '수요 많음',
  plenty: '이곳에 많음',
  viewOnly: '보기 전용: 거래는 Orca를 실행하는 컴퓨터에서 합니다.'
}

/** A material's name with "1,204 보유". */
export const heldText = (amount) => `${formatAmount(amount)} 보유`

/** "개당 5.4", and the mark of a price above or below the city's usual. */
export function priceEach(price, trend) {
  const mark = { up: ' ▲', down: ' ▼', usual: '' }[trend]
  return `개당 ${formatPrice(price)}${mark}`
}

/** What a price mark means, for screen readers and on hover. */
export const TREND_NOTE = {
  up: '구매가 이어져 이곳 평소 가격보다 높음',
  down: '판매가 이어져 이곳 평소 가격보다 낮음',
  usual: '이곳 평소 가격'
}

/** A unit price: two decimals below 10 coins, whole above, and "0.01 미만" for a dumped one. */
export function formatPrice(price) {
  if (price < 0.01) return '0.01 미만'
  return price < 10 ? price.toFixed(2).replace(/\.?0+$/, '') : formatAmount(price)
}

/** A world's coins to the coin while they fit a line, "12 M" past ten million. */
export function formatCoins(coins) {
  return coins < 1e7 ? Math.floor(coins).toLocaleString('en-US') : formatAmount(coins)
}

/** "61,379 코인": to the coin, so a price and the coins held compare at a glance. */
export const coinsText = (coins) => `${formatCoins(coins)} 코인`

/** An amount to the unit while it fits a line: what a button promises must be exact. */
const exact = (amount) => formatCoins(amount)

/** "광석 1,204". */
export const unitsText = (amount, materialId) => `${materialLabel(materialId)} ${exact(amount)}`

/** The Sell button: "300개를 708 코인에 판매", or "판매" while no amount is chosen. */
export const sellButton = (amount, coins) =>
  (amount >= 1 && coins >= 1 ? `${exact(amount)}개를 ${coinsText(coins)}에 판매` : MARKET.sell)

/** What the button that opens a Sell row's amount says to a screen reader. */
export const sellOpenLabel = (materialId) => `판매할 ${materialLabel(materialId)} 양 고르기`

/** A Sell row's amount controls, named for screen readers: "판매할 광석 양". */
export const sellAmountLabel = (materialId) => `판매할 ${materialLabel(materialId)} 양`

/** The trade's amount controls: "낼 주괴 양". */
export const giveAmountLabel = (materialId) => `낼 ${materialLabel(materialId)} 양`

/** "주괴 1,204 중 555": how much of a stock is chosen. */
export const ofHeld = (amount, held, materialId) => `${unitsText(held, materialId)} 중 ${exact(amount)}`

/** A choice of a material to give: "주괴, 1,204 보유". */
export const materialChoice = (materialId, held) => `${materialLabel(materialId)}, ${exact(held)} 보유`

/** "+4 코인 돌려받음", what the purchase leaves of the sale. */
export const coinsBack = (coins) => `+${coinsText(coins)} 돌려받음`

/** "주괴 2.13당 작물 1": what a trade costs per unit received, fee and price moves included. */
export function rateText(rate, toId, fromId) {
  const number = (value) => (value < 100 ? value.toFixed(2).replace(/\.?0+$/, '') : formatAmount(value))
  // Said the way round that puts a 1 in front: "작물 1당 광석 1.43" rather than "광석 1당 작물 0.7".
  if (rate < 1) return `${materialLabel(fromId)} 1당 ${materialLabel(toId)} ${number(1 / rate)}`
  return `${materialLabel(fromId)} ${number(rate)}당 ${materialLabel(toId)} 1`
}

/** Why a trade gives nothing yet. */
export function tradeWhy(why, { amount, fromId, toId }) {
  if (why === 'tooLittle') return `${josa(unitsText(amount, fromId), '으로/로')}는 ${materialLabel(toId)} 1개도 받을 수 없습니다.`
  return `낼 ${materialLabel(fromId)} 양을 고르세요.`
}

/** The Trade button: "주괴 555를 작물 260으로 거래", or "거래" while there is no deal. */
export const tradeButton = ({ amount, fromId, units, toId }) =>
  (amount >= 1 && units >= 1
    ? `${josa(unitsText(amount, fromId), '을/를')} ${josa(unitsText(units, toId), '으로/로')} 거래`
    : MARKET.trade)

/** A comma list of material names: "작물, 생선". */
export const materialList = (ids) => ids.map(materialLabel).join(', ')

/** "3단계 · 무기, 마법 · 장비 레벨 4". */
export const offerFacts = (offer) => `${offer.tier}단계 · ${slotText(offer)} · 장비 레벨 ${offer.power}`

/** Why Buy is off for a stall piece. */
export function offerBlockText(block, { price, coins }) {
  if (block === 'sold') return '오늘 팔렸습니다.'
  if (block === 'noRoom') return '이 세계에 받을 방이 없습니다.'
  if (block === 'full') return '그 방의 상자에 이미 이 물건이 네 개 있습니다.'
  if (block === 'coins') return `${coinsText(price - coins)} 더 필요합니다.`
  return ''
}

/** The Buy button's name for screen readers: "Runed Grimoire, 9,120 코인에 구매". */
export const buyLabel = (offer) => `${offer.name}, ${coinsText(offer.price)}에 구매`

/** What a Sell row's trade icon means: "낚시로 채집". */
export const gatheredBy = (trade) => `${josa(skillLabel(trade), '으로/로')} 채집`
