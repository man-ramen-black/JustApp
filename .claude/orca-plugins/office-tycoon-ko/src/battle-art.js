// 전투 도트: Agent Center의 몬스터 몸체(12 × 12)와 직업 아이콘(10 × 10)
//
// 출처: Agent Center(agent-center-ko/ui/engine/pixel-art.js MONSTER_SHAPES,
// agent-center-ko/ui/engine/game-icons.js의 physical·magical·defense·support,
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
