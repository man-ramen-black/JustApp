// 전투 도트: Agent Center의 몬스터 몸체(12 × 12, 두 배로 그림)와 직업, 장비 칸 아이콘(10 × 10)
//
// 출처: Agent Center(agent-center-ko/ui/engine/pixel-art.js MONSTER_SHAPES,
// agent-center-ko/ui/engine/game-icons.js의 physical·magical·defense·support와 weapon-physical·weapon-magical·outfit·tool,
// 몬스터 잉크 색은 agent-center-ko/ui/game.css의 .ac-ink-* 규칙)
// Copyright (c) 2026 Agent Center contributors, MIT License(licenses/agent-center-LICENSE)

/** 몬스터 몸체: 12 × 12 격자, 잉크 `o` 외곽선, `b` 몸(몬스터 강조색), `h` 하이라이트, `s` 그늘, `e` 눈, `p` 눈동자, `.` 빈 칸 */
export const MONSTER_SHAPES = {
  blob: [
    '............',
    '............',
    '....oooo....',
    '..oohhbboo..',
    '.ohhbbbbbbo.',
    '.obeebbeebo.',
    'obbepbbepbbo',
    'obbbbbbbbbbo',
    'obbbbssbbbbo',
    'obbbbbbbbbso',
    'osbbbbbbbsso',
    '.oooooooooo.'
  ],
  tall: [
    '...oooooo...',
    '..obhbbbbo..',
    '..obepbepo..',
    '..obbssbbo..',
    '...oobboo...',
    '.oobbbbbboo.',
    'obhobbbbobbo',
    'obbobbbbobbo',
    'ooo.obbo.ooo',
    '...obbbbo...',
    '..obo..obo..',
    '..ooo..ooo..'
  ],
  wide: [
    '............',
    '..oo....oo..',
    '.oepo..oepo.',
    '..oo....oo..',
    '.oooooooooo.',
    'obhhbbbbbbbo',
    'obhbbbbbbbbo',
    'obbbbbbbbbbo',
    'osbbsbbsbbso',
    '.oooooooooo.',
    '.o.o.oo.o.o.',
    '............'
  ],
  floating: [
    '....oooo....',
    '..oohhbboo..',
    '.ohbbbbbbbo.',
    '.obeebbeebo.',
    'obbepbbepbbo',
    'obbbbbbbbbbo',
    'obbbboobbbbo',
    'obbbbbbbbbbo',
    'obbbbbbbbbso',
    'obsbbsbbsbso',
    'oo.oo.oo.oo.',
    '............'
  ],
  swarm: [
    '............',
    '....ooo.....',
    '...obeo.....',
    '...obbo..ooo',
    '....oo..obeo',
    '.ooo....obbo',
    '.obeo....oo.',
    '.obbo.......',
    '..oo..ooo...',
    '.....obeo...',
    '.....obbo...',
    '......oo....'
  ]
}

/** 직업 아이콘: 10 × 10 격자, 잉크 `a`·`b`와 각 잉크 색 */
export const CLASS_ICONS = {
  physical: {
    colors: { a: '#E8EAF0', b: '#D9A066' },
    rows: ['........aa', '.......aaa', '......aaa.', '.....aaa..', '....aaa...', '.b.aaa....', '..bba.....',
      '..bb......', '.b..b.....', 'b.........']
  },
  magical: {
    colors: { a: '#C9A6FF', b: '#F8D56B' },
    rows: ['....aa....', '....aa....', '...abba...', '.aabbbbaa.', 'aabbbbbbaa', 'aabbbbbbaa', '.aabbbbaa.',
      '...abba...', '....aa....', '....aa....']
  },
  defense: {
    colors: { a: '#7FB2FF', b: '#E8EAF0' },
    rows: ['.aaaaaaaa.', '.aaabbaaa.', '.aaabbaaa.', '.abbbbbba.', '.aaabbaaa.', '.aaabbaaa.', '..aabbaa..',
      '..aaaaaa..', '...aaaa...', '....aa....']
  },
  support: {
    colors: { a: '#6FCF7F', b: '#E8F8E0' },
    rows: ['...aaaa...', '...abba...', '...abba...', 'aaaabbaaaa', 'abbbbbbbba', 'abbbbbbbba', 'aaaabbaaaa',
      '...abba...', '...abba...', '...aaaa...']
  }
}

/** 장비 칸 아이콘: 직업 아이콘과 같은 10 × 10 격자, 직원 카드의 장비 칸에 씀(game-labels.js staffCard의 iconId) */
export const SLOT_ICONS = {
  'weapon-physical': {
    colors: { a: '#C3C9D4', b: '#B07A4A' },
    rows: ['...a..a...', '..aaaaaa..', '.aaaaaaaa.', '..aaaaaa..', '....bb....', '....bb....', '....bb....',
      '....bb....', '...bbbb...', '....bb....']
  },
  'weapon-magical': {
    colors: { a: '#E0B8FF', b: '#B07A4A' },
    rows: ['.......a..', '......aaa.', '.......a..', '......b...', '.....b....', '....bb....', '...bb.....',
      '..bb......', '.bb.......', '..........']
  },
  outfit: {
    colors: { a: '#E8956B', b: '#F8D56B' },
    rows: ['..aa..aa..', '.aaaaaaaa.', 'aaaaaaaaaa', 'aa.aaaa.aa', '...aaaa...', '...bbbb...', '...aaaa...',
      '..aaaaaa..', '..aaaaaa..', '..........']
  },
  tool: {
    colors: { a: '#AEB6C2', b: '#8A5A33' },
    rows: ['...bbbb...', '....bb....', '....bb....', '....bb....', '....bb....', '..aaaaaa..', '..aaaaaa..',
      '..aaaaaa..', '...aaaa...', '....aa....']
  }
}

/** 몸 색이 없을 때 쓰는 색(center.ts의 몬스터 기본 색과 같음) */
const DEFAULT_BODY = '#c0504a'
const OUTLINE = '#0b0e13'
const EYE = '#f4f1e8'

/** `#rgb`·`#rgba`·`#rrggbb`·`#rrggbbaa`의 빨강, 초록, 파랑(알파는 버림) */
function channels(hex) {
  const digits = hex.slice(1)
  const full = digits.length <= 4 ? [...digits].map((digit) => digit + digit).join('') : digits
  return [0, 2, 4].map((start) => parseInt(full.slice(start, start + 2), 16))
}

/** CSS `color-mix(in srgb, hex share%, to)`와 같은 섞기 */
function mixHex(hex, to, share) {
  const target = channels(to)
  return `#${channels(hex)
    .map((value, index) => Math.round(value * share + target[index] * (1 - share)).toString(16).padStart(2, '0'))
    .join('')}`
}

/**
 * 몬스터 잉크 색: 몸 색(b)에서 밝은 곳(h)과 그늘(s)을 만듦
 *
 * agent-center-ko/ui/game.css의 `.ac-ink-*` 규칙과 같음: o·p는 #0b0e13, h는 몸 색 55%와 흰색,
 * s는 몸 색 60%와 검정, e는 #f4f1e8. 몸 색에 알파가 있으면 h·s는 알파 없이 섞음.
 */
export function monsterInks(body) {
  const color = typeof body === 'string' && /^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/.test(body) ? body : DEFAULT_BODY
  return {
    o: OUTLINE,
    b: color,
    h: mixHex(color, '#ffffff', 0.55),
    s: mixHex(color, '#000000', 0.6),
    e: EYE,
    p: OUTLINE
  }
}

/** 잉크 색마다 투명도 alpha를 준 색(쉬는 몬스터를 흐리게 그리는 데 사용) */
export function translucentInks(inks, alpha) {
  return Object.fromEntries(Object.entries(inks).map(([ink, hex]) => [ink, `rgba(${channels(hex).join(',')},${alpha})`]))
}

/** 글자 격자 그리기: 칸마다 colors[글자] 색의 scale × scale 사각형, '.'과 colors에 없는 글자는 건너뜀 */
export function paintGrid(p, rows, colors, x, y, scale = 1) {
  rows.forEach((row, rowIndex) => {
    for (let column = 0; column < row.length; column++) {
      const color = colors[row[column]]
      if (color) {
        p(x + column * scale, y + rowIndex * scale, scale, scale, color)
      }
    }
  })
}

/** 글자 격자를 가로세로 두 배로 늘린 격자(12 × 12 모양을 24 × 24 몬스터 크기로) */
export function doubledRows(rows) {
  return rows.flatMap((row) => {
    const wide = [...row].map((ink) => ink + ink).join('')
    return [wide, wide]
  })
}

/**
 * 몸 바깥 1픽셀 테두리 칸 `[열, 행]`: 빈 칸 가운데 상하좌우로 몸 칸에 닿는 칸
 *
 * 격자 바깥 한 줄(-1, 길이)도 포함해 격자 끝에 닿은 뿔, 무기도 테두리를 두름.
 */
export function outsideRing(rows) {
  const filled = (column, row) => row >= 0 && row < rows.length && column >= 0 && column < rows[row].length && rows[row][column] !== '.'
  const width = Math.max(0, ...rows.map((row) => row.length))
  const ring = []
  for (let row = -1; row <= rows.length; row++) {
    for (let column = -1; column <= width; column++) {
      if (filled(column, row)) {
        continue
      }
      if (filled(column + 1, row) || filled(column - 1, row) || filled(column, row + 1) || filled(column, row - 1)) {
        ring.push([column, row])
      }
    }
  }
  return ring
}
