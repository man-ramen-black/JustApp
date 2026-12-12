// 마우스 카드와 상세 패널의 DOM: Agent Center 캐릭터 상세(agent-center-ko/ui/engine/detail.js)의 모양
//
// 제목 줄, 직업 아이콘과 `전사 · Lv 9`와 레벨 진행 막대, 능력치 칸, 장비 칸, 특성 배지, 몬스터의 rank 태그와 체력 막대.
// 문구는 game-labels.js staffCard, monsterCard가 만들고 여기서는 그리기만. 색과 크기는 panel.html의 .card-* 규칙.
// 출처: Agent Center(agent-center-ko/ui/engine/detail.js characterHead, attributeRow, equipmentRow,
// agent-center-ko/ui/engine/game-controls.js meter, agent-center-ko/ui/engine/trait-view.js traitRow)
// Copyright (c) 2026 Agent Center contributors, MIT License(licenses/agent-center-LICENSE)
import { CLASS_ICONS, SLOT_ICONS, paintGrid } from './battle-art.js'

/** 아이콘 격자 한 변(battle-art.js 직업, 장비 칸 아이콘) */
const ICON_GRID = 10

function node(tag, className, text) {
  const element = document.createElement(tag)
  if (className) {
    element.className = className
  }
  if (text !== undefined) {
    element.textContent = text
  }
  return element
}

/** 10 × 10 도트 아이콘 캔버스, 화면 배율만큼 크게 그리고 CSS(.card-icon)로 12픽셀에 맞춤 */
export function pixelIcon(icon) {
  const canvas = node('canvas', 'card-icon')
  canvas.setAttribute('aria-hidden', 'true')
  if (!icon) {
    return canvas
  }
  const ratio = Math.max(1, Math.round(globalThis.devicePixelRatio || 1))
  canvas.width = ICON_GRID * ratio
  canvas.height = ICON_GRID * ratio
  const brush = canvas.getContext('2d')
  paintGrid((x, y, width, height, color) => {
    brush.fillStyle = color
    brush.fillRect(x, y, width, height)
  }, icon.rows, icon.colors, 0, 0, ratio)
  return canvas
}

/** 막대 하나: 채운 비율과 옆 글자(Agent Center meter) */
function meter(className, share, text, label) {
  const element = node('span', `card-meter ${className}`.trim())
  element.setAttribute('aria-label', `${label} ${text}`)
  const track = node('span', 'card-meter-track')
  track.setAttribute('aria-hidden', 'true')
  const fill = node('span', 'card-meter-fill')
  fill.style.width = `${Math.max(0, Math.min(1, share)) * 100}%`
  track.append(fill)
  element.append(track, node('span', 'card-meter-text', text))
  return element
}

/** 둥근 배지: 마름모 보석과 이름, color가 있으면 그 색 테두리(특성 배지, 몬스터 rank 태그) */
function badge(text, color = null) {
  const element = node('span', 'card-badge')
  if (color) {
    element.style.setProperty('--badge-colour', color)
  }
  element.append(node('span', 'card-badge-gem'), node('span', 'card-badge-name', text))
  element.title = text
  return element
}

/** 카드 제목과 사실 줄 */
export function cardHead(title, lines) {
  const info = node('div', 'card-info')
  info.append(node('strong', 'card-title', title))
  for (const line of lines) {
    info.append(node('span', 'card-muted', line))
  }
  return info
}

/** 직원의 게임 캐릭터 부분: 직업 아이콘, `치유사 · Lv 15`, 레벨 진행 막대, 채집, 능력치, 장비, 특성 */
export function staffGamePart(card) {
  const part = node('div', 'card-game')
  const hero = node('div', 'card-hero')
  hero.append(pixelIcon(CLASS_ICONS[card.classId]), node('strong', 'card-facts', card.facts), meter('', card.progress, card.progressText, '다음 레벨까지'))
  if (card.trade) {
    hero.append(node('span', 'card-muted card-trade', card.trade))
  }
  part.append(hero)
  if (card.attributes.length) {
    const list = node('dl', 'card-attributes')
    list.setAttribute('aria-label', '능력치')
    for (const attribute of card.attributes) {
      const pair = node('div', 'card-attribute')
      pair.append(node('dt', '', attribute.short), node('dd', '', String(attribute.value)))
      list.append(pair)
    }
    part.append(list)
  }
  const equipment = node('ul', 'card-equipment')
  for (const slot of card.equipment) {
    const row = node('li', `card-slot${slot.empty ? ' card-slot-empty' : ''}${slot.legendary ? ' card-slot-legendary' : ''}`)
    row.title = slot.text
    row.setAttribute('aria-label', slot.text)
    row.append(pixelIcon(SLOT_ICONS[slot.iconId]), node('span', 'card-slot-name', slot.name))
    if (slot.level) {
      row.append(node('span', 'card-slot-level', slot.level))
    }
    equipment.append(row)
  }
  part.append(equipment)
  if (card.traits.length) {
    const traits = node('div', 'card-traits')
    traits.setAttribute('aria-label', '특성')
    traits.append(...card.traits.map((name) => badge(name)))
    part.append(traits)
  }
  return part
}

/**
 * 몬스터 부분: rank 태그(그 rank 빛 색 테두리), 체력 막대, 종족과 웨이브, 전투 상태
 *
 * tone은 전투 상태 글자 색: good 전투 중, muted 휴식, warn 응답 대기, bad 막힘.
 */
export function monsterPart(card, { glow = null, tone = 'good' } = {}) {
  const part = node('div', 'card-game')
  const hero = node('div', 'card-hero')
  hero.append(badge(card.tag, glow), meter('card-health', card.health.share, card.health.text, '체력'))
  part.append(hero)
  for (const fact of [card.race, card.wave]) {
    if (fact) {
      part.append(node('span', 'card-muted', fact))
    }
  }
  part.append(node('strong', `card-state card-state-${tone}`, card.status))
  return part
}
