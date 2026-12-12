// The words of the settlement: the Camp tab's stage, progress and buildings, the badge above the
// tabs, and the news over the rooms. The names of stages, buildings and tiers come from the view
// state (game/settlement.json). Never touches the DOM.
import { josa } from './korean.js'

export const SETTLEMENT = {
  title: '정착지',
  stageOf: (number, count) => `단계 ${number}/${count}`,
  /** "읍이 되기까지 건물 레벨 31/45". */
  toStage: (total, needed, name) => `${josa(name, '이/가')} 되기까지 건물 레벨 ${total}/${needed}`,
  toStar: (have, need) => `마지막 단계 이후 다음 개축 별까지 건물 레벨 ${have}/${need}`,
  progressName: '다음 단계까지',
  stars: (count) => `개축 별 ${count}개`,
  starsShort: (count) => `★ ${count}`,
  heroAlt: (alt, name, number, count) => `${alt}. 지금 정착지는 ${name}, 단계 ${number}/${count}입니다.`,
  bonusTitle: '정착지 보너스, 세계의 모든 방에 적용',
  noBonus: '아직 없습니다. 다음 단계에서 첫 보너스가 생깁니다.',
  buildings: '건물',
  buildingsHint: '어느 건물이든 레벨이 오를 때마다 다음 단계에 가까워집니다.',
  level: (level) => `Lv ${level}`,
  notBuilt: '아직 짓지 않음',
  tierOf: (tier, count) => `단계 ${tier}/${count}`,
  nextTier: (name, levels) => `${name}까지 ${levels}레벨`,
  nextTierPicture: (name) => `다음 단계, ${name}`,
  opensAt: (name, from) => `${name} 단계에 열림 (건물 레벨 합계 ${from})`,
  locked: '잠김',
  now: '현재',
  next: '다음 레벨',
  build: '건설',
  buildAria: (name, level) => `${name} 레벨 ${level} 건설`,
  withCoins: '절반을 코인으로 내기',
  withCoinsHint: '재료마다 절반을 기본 가치만큼 코인으로 냅니다. 시장에서 사는 것보다 쌉니다.',
  buildWithCoins: '코인으로 건설',
  buildWithCoinsAria: (name, level) => `${name} 레벨 ${level} 건설, 절반은 코인으로 냄`,
  coinsFrom: (tierName) => `${tierName}부터는 절반을 코인으로 낼 수 있습니다.`,
  needsCoins: (amountText) => `코인 ${amountText} 더 필요`,
  coins: '코인',
  badge: (name) => `정착지: ${name}`,
  badgeOpen: (name) => `정착지: ${name}. 정착지 탭 열기`
}

/**
 * What a building does at a level, from its effect in the view state (`effect` or `nextEffect`).
 *
 * @param {string} upgradeId
 * @param {Record<string, number>} effect
 * @param {(share: number) => string} formatShare
 */
export function buildingEffectText(upgradeId, effect, formatShare) {
  const value = effect ?? {}
  if (upgradeId === 'campfire') return `처치할 때마다 잃은 기력의 ${formatShare(value.staminaAfterKill)} 회복`
  if (upgradeId === 'workbench') return `아이템 강화 비용이 원래 가격의 ${formatShare(value.upgradeCostFactor)}`
  if (upgradeId === 'runeCircle') return `몬스터가 체력이 ${formatShare(value.monsterHealthCut)} 줄어든 채 등장`
  if (upgradeId === 'storehouse') return `시장 수수료 ${formatShare(value.marketFee)}`
  if (upgradeId === 'defences') return `몬스터가 빼앗는 기력 ${formatShare(value.staminaDrainCut)} 감소`
  return ''
}

/** What the news of a settlement says over the rooms. */
export const SETTLEMENT_EVENT = {
  built: (building) => `${building} 건설!`,
  tier: (building, tierName) => `${josa(building, '이/가')} ${josa(tierName, '으로/로')} 성장!`,
  stage: (name) => `정착지가 이제 ${josa(name, '이/가')} 되었습니다!`,
  stars: (count) => `개축: ★ ${count}`
}
