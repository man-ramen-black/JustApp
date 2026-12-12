// Draws the "office-loft" theme (themes/office-loft) from Office Tycoon's pixel art: the loft's
// tall steel window onto the street, its concrete floor, white desks, sofa on a pink rug and coffee
// counter, and its people. Run `node scripts/office-theme/generate.mjs` and commit the SVG files it
// writes. theme.json is written by hand; the script refuses to run when its sizes or its desk and
// sofa stations no longer fit the drawing.
//
// The art is Office Tycoon's (MIT, Copyright (c) 2026 Palú Labs; the licence is in
// themes/office-loft/LICENSE). Its painters are loaded from the Office Tycoon plugin beside this
// one (see tycoon.mjs) and drawn into a pixel canvas (see pixels.mjs). The functions below that
// are not Office Tycoon's own calls are adapted from its src/sprites.js and src/loft.js: the
// window band, the standing and sitting people and the familiar.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { createCanvas, rectsToSvg, toRects } from './pixels.mjs'
import { loadTycoon, paintMat } from './tycoon.mjs'

const PLUGIN_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..')
const THEME_DIR = path.join(PLUGIN_ROOT, 'themes', 'office-loft')

// ---- sizes ---------------------------------------------------------------------------------------

/** The room, in art pixels: 8:5 like every room. One room unit is one art pixel. */
export const ROOM = { width: 288, height: 180 }
/** The window band across the top, its ledge included. */
const BAND = 48
/** The concrete columns at the room's sides, half at each edge so rooms side by side share one. */
const EDGE = 3
/**
 * A character's box: a standing person fills its height, so the bubbles sit just over the head.
 * At a desk the box holds the monitor and the shoulders, and the head reaches above the box.
 */
export const ACTOR = { width: 28, height: 18 }
/** The familiar's box: a small person on a stool. */
export const FAMILIAR = { width: 12, height: 15 }
const CX = ACTOR.width / 2
/** The top row of a standing person's head, outline excluded. */
const HEAD_TOP = ACTOR.height - 16
/** How far a symbol may reach outside its box: a seated head, an effect over a head. */
const REACH = 12

// Desks: one per seat, its back edge on row `desk`; a person sits behind it, the monitor faces you.
const DESK_W = 26
const DESK_DEEP = 12
const MON_W = 16
/** From a desk's back edge to the bottom of its seat's box: the monitor's riser and outline. */
const SEAT_DROP = 11

/** Office Tycoon's look for one person, which the theme swaps for the character's own colours. */
const STAFF_ID = 'of175'
const SKIN = '#e3b07a'
const HAIR = '#2b1d14'
const SHIRT = '#5b8cff'
const SHADE = '#3f68c9'
/** The character's colours: c1 and c2 from its species, o1 (its hair) from the outfit colours. */
const ACTOR_COLORS = { [SHIRT]: 'var(--c1)', [SHADE]: 'var(--c2)', [HAIR]: 'var(--o1, #2b1d14)' }
const PANTS = '#30324a'

/** The desks: two rows of three, the back row first. */
const SEAT_XS = [108, 144, 180]
const DESK_ROWS = [72, 110]
const SOFA = { x: 20, y: 118, w: 66 }
const SOFA_SEATS = 6

// ---- painters ------------------------------------------------------------------------------------

/** Paints only inside x0 <= x < x1, y0 <= y < y1. */
function clip(p, x0, y0, x1, y1) {
  return (x, y, w, h, c) => {
    const left = Math.max(x, x0)
    const top = Math.max(y, y0)
    const right = Math.min(x + w, x1)
    const bottom = Math.min(y + h, y1)
    if (right > left && bottom > top) p(left, top, right - left, bottom - top, c)
  }
}

/** Paints everything twice, the second time one room further left, so the floor tiles. */
function wrapped(p, width) {
  return (x, y, w, h, c) => {
    p(x, y, w, h, c)
    if (x + w > width) p(x - width, y, w, h, c)
  }
}

// ---- the window band -----------------------------------------------------------------------------

/**
 * The street across the road: a haze of tall blocks far behind, then the facades, with a landmark
 * of the loft's street where the variant puts one. Adapted from loft.js skyline.
 */
function street(t, p, base, { seed, landmarks }) {
  const { hash, facade, FACADES } = t.loft
  for (let x = -6, i = 0; x < ROOM.width; i++) {
    const h = hash(i * 2713 + 11 + seed * 977)
    const w = 14 + (h % 18)
    const top = base - 20 - ((h >>> 6) % 10)
    p(x, top, w, base - top, '#a9c4d6')
    x += w
  }
  const marks = landmarks.map(({ at, draw }) => ({ at: Math.round(ROOM.width * at), draw: t.loft[draw] }))
  for (let x = -4, i = 0; x < ROOM.width; i++) {
    const mark = marks.find((m) => !m.done && x >= m.at - 24)
    if (mark) {
      mark.done = true
      x += mark.draw(p, x, base, false) + 1
      continue
    }
    const h = hash(i * 7907 + 5 + seed * 131)
    const w = 18 + (h % 22)
    const height = 10 + ((h >>> 5) % 16)
    facade(p, x, base - height, w, height, FACADES[(h >>> 10) % FACADES.length], h, false)
    x += w + ((h >>> 14) % 4 === 0 ? 3 : 0)
  }
}

/**
 * The tall steel window across the top, onto the street. Adapted from loft.js buildingWindow,
 * shortened to the room's band and ending in half a column at each side.
 */
function windowBand(t, p, variant) {
  const { hash, birch } = t.loft
  const W = ROOM.width
  p(0, 0, W, BAND, '#72b5e6')
  for (const [x, y, w] of variant.clouds) {
    p(x, y + 4, w, 4, '#f4f7f2')
    p(x + 6, y + 2, Math.max(8, w - 12), 2, '#ffffff')
    p(x + 12, y, Math.max(6, w - 24), 2, '#ffffff')
  }
  const base = 34
  street(t, p, base, variant)
  // the street side: a kerb, a strip of verge, then a paved path along the glass
  p(0, base, W, BAND - base, '#9db07c')
  p(0, base, W, 2, '#b9b6ad')
  const grass = ['#c9b56a', '#7e9a5c', '#b08a52', '#d8c98a']
  for (let i = 0; i < W / 4; i++) {
    const h = hash(i * 6151 + variant.seed)
    p(h % W, base + 2 + ((h >>> 9) % 3), 1, 1 + ((h >>> 4) % 2), grass[(h >>> 14) % 4])
  }
  const PATH = base + 5
  const stone = ['#d6cfc1', '#cdc5b6', '#ddd7cb']
  const joint = '#b3ab9c'
  p(0, PATH, W, BAND - 3 - PATH, stone[0])
  p(0, PATH, W, 1, '#e9e4d8')
  for (let row = 0, y = PATH + 1; y < BAND - 3; row++, y += 4) {
    const rh = Math.min(4, BAND - 3 - y)
    p(0, y + rh - 1, W, 1, joint)
    for (let x = row & 1 ? -5 : 0, k = 0; x < W; x += 10, k++) {
      const h = hash(row * 4099 + k * 131)
      p(x + 1, y, 9, rh - 1, stone[h % 3])
      p(x, y, 1, rh - 1, joint)
    }
  }
  // the birches in their pits on the path; loft.js draws them for a band 68 rows deep
  const lift = -16
  for (const [kind, tx] of variant.birches) {
    p(tx - 5, 58 + lift, 12, 3, '#6b5a45')
    p(tx - 5, 58 + lift, 12, 1, joint)
    birch(clip(t.loft.at(p, 0, lift), 0, 1, W, BAND - 3), tx, false, kind)
  }
  // the steel frame, and the concrete columns with their rusty edges at both sides
  const FR = '#4d5a53'
  for (const y of [0, 16, 33]) p(0, y, W, 1, FR)
  for (let x = EDGE + 25; x < W - EDGE; x += 25) p(x, 0, 1, BAND - 3, FR)
  for (const [cx, cw, rust] of [[0, EDGE, EDGE - 1], [W - EDGE, EDGE, W - EDGE]]) {
    p(cx, 0, cw, BAND - 3, '#b4afa5')
    for (let i = 0; i < 5; i++) {
      const h = hash(cx * 13 + i)
      p(cx + (h % cw), (h >>> 8) % (BAND - 4), 1, 1, '#9f998e')
    }
    p(rust, 0, 1, BAND - 3, '#c0632e')
  }
  p(0, BAND - 3, W, 3, '#8e9590')
  p(0, BAND, W, 1, '#6f7672')
}

// ---- furniture -----------------------------------------------------------------------------------

/** A desk's white top, its edge and legs, as loft.js draws an island's, one seat wide. */
function desk(t, p, cx, top, key) {
  const { ol, shadow } = t.loft
  const x = cx - DESK_W / 2
  shadow(p, x + 1, top + DESK_DEEP + 8, DESK_W, 2)
  ol(p, (q) => {
    for (const lx of [2, DESK_W - 4]) {
      q(x + lx, top + DESK_DEEP + 2, 2, 6, '#e8e8ec')
      q(x + lx - 1, top + DESK_DEEP + 8, 4, 1, '#c9cad2')
    }
  })
  ol(p, (q) => {
    q(x, top, DESK_W, DESK_DEEP, '#f3f2ef')
    q(x, top + DESK_DEEP, DESK_W, 2, '#d3d1cc')
  })
  paintMat(t.loft, p, key, x + 2, top + 1, DESK_W - 4, DESK_DEEP - 3)
}

/** The monitor on a desk, its screen toward you, as loft.js draws a front-row one. */
function monitor(t, p, cx, top, state, tick = 0, light = false) {
  const seat = state === 'off' ? null : { key: light ? 'light' : 'dark', desk: {}, staff: { state } }
  const x = cx - MON_W / 2
  const y = top - 3
  t.loft.monitorFront(p, x, y, seat, tick)
  // monitorFront picks the editor theme from the seat's key; draw the one asked for
  if (seat) t.loft.screen(p, x + 1, y + 3, MON_W - 2, 6, state, tick, light)
}

/** A seat: the chair pulled out behind the desk, the desk and its monitor, switched off. */
function seat(t, p, cx, top) {
  t.loft.ol(p, (q) => t.loft.chairFront(q, cx, top))
  desk(t, p, cx, top, `office-loft|${cx}|${top}`)
  monitor(t, p, cx, top, 'off')
}

/** A whiteboard on legs, with sticky notes, after sprites.js whiteboard. */
function whiteboard(t, p, x, y, w) {
  const { ol, shadow } = t.loft
  shadow(p, x + 2, y + 21, w - 2, 2)
  ol(p, (q) => {
    q(x + 3, y + 7, 1, 14, '#9aa0b4')
    q(x + w - 4, y + 7, 1, 14, '#9aa0b4')
    q(x + 1, y + 20, 5, 1, '#9aa0b4')
    q(x + w - 6, y + 20, 5, 1, '#9aa0b4')
  })
  ol(p, (q) => t.sprites.whiteboard(t.loft.at(q, x, y), w, ['#ffd166', '#06d6a0', '#ef476f', '#118ab2', '#c77dff']))
  p(x + w - 10, y + 2, 7, 1, '#4f7cff')
  p(x + w - 10, y + 4, 5, 1, '#c4453c')
}

/** The whole room for one variant of the street outside. */
function drawRoom(t, p, variant) {
  const { concrete, rug, sofa, coffeeTable, counter, cooler, fridge, plant, drawers } = t.loft
  windowBand(t, p, variant)
  concrete(wrapped(p, ROOM.width), ROOM.width, BAND + 1, ROOM.height)
  // furniture from the back of the room to the front, so nearer things cover farther ones
  counter(p, { x: 206, y: 58, w: 52 }, 0)
  cooler(p, { x: 194, floor: 73 }, 0)
  fridge(p, { x: 263, floor: 74 })
  whiteboard(t, p, 22, 58, 40)
  plant(p, { x: 8, y: 60 }, 0)
  drawers(p, { x: 78, base: 76, h: 18, top: 'books' }, 0)
  for (const top of DESK_ROWS) for (const cx of SEAT_XS) seat(t, p, cx, top)
  rug(p, { x: 6, y: 110, w: 96, h: 62 })
  sofa(p, SOFA)
  coffeeTable(p, { x: SOFA.x + Math.floor(SOFA.w / 2) - 12, y: 146 })
  plant(p, { x: 214, y: 140 }, 0)
  plant(p, { x: 268, y: 156 }, 0)
}

/** The streets outside, one per scenery file; everything inside the room is the same in each. */
const VARIANTS = [
  {
    file: 'room.svg',
    street: 'a clock-towered factory hall among the facades',
    seed: 0,
    clouds: [[14, 3, 26], [140, 8, 34], [236, 2, 28]],
    landmarks: [{ at: 0.42, draw: 'klokgebouw' }],
    birches: [[0, 60]]
  },
  {
    file: 'room-b.svg',
    street: 'a tall tower with trees on its balconies',
    seed: 1,
    clouds: [[40, 6, 30], [196, 2, 26]],
    landmarks: [{ at: 0.66, draw: 'trudo' }],
    birches: [[1, 196]]
  },
  {
    file: 'room-c.svg',
    street: 'the tower with trees and the clock-towered hall',
    seed: 2,
    clouds: [[8, 2, 28], [110, 5, 34], [230, 9, 24]],
    landmarks: [{ at: 0.18, draw: 'trudo' }, { at: 0.6, draw: 'klokgebouw' }],
    birches: [[0, 128]]
  }
]

// ---- people --------------------------------------------------------------------------------------

/**
 * Someone standing, 8 x 15 from (0, 0) at its top left: sprites.js walker standing still, with
 * arms that can go up and eyes that can look to the front or shut. `arms`: down, up, wave, head,
 * chin or sip (a mug at the mouth).
 */
function stander(q, { arms = 'down', eyes = 'right' } = {}) {
  q(1, 0, 6, 2, HAIR)
  q(1, 2, 6, 4, SKIN)
  q(0, 2, 1, 2, HAIR)
  q(7, 2, 1, 2, HAIR)
  const eyeXs = { right: [3, 5], left: [2, 4], front: [2, 5] }[eyes]
  if (eyes === 'shut') {
    q(2, 4, 1, 1, '#1b1822')
    q(5, 4, 1, 1, '#1b1822')
  } else {
    for (const x of eyeXs) q(x, 3, 1, 2, '#1b1822')
  }
  q(1, 6, 6, 5, SHIRT)
  if (arms === 'down' || arms === 'chin' || arms === 'sip') q(0, 7, 1, 3, SHIRT)
  if (arms === 'sip') {
    q(7, 6, 1, 3, SHIRT)
    q(7, 5, 1, 1, SKIN)
    q(6, 4, 2, 2, '#fbf7ee')
    q(8, 4, 1, 1, '#fbf7ee')
  }
  if (arms === 'down' || arms === 'wave') q(7, 7, 1, 3, SHIRT)
  if (arms === 'up') {
    q(-1, 1, 1, 7, SHIRT)
    q(8, 1, 1, 7, SHIRT)
    q(-1, 0, 1, 1, SKIN)
    q(8, 0, 1, 1, SKIN)
  }
  if (arms === 'wave') {
    q(-1, 1, 1, 7, SHIRT)
    q(-1, 0, 1, 1, SKIN)
  }
  if (arms === 'head') {
    q(-1, 2, 1, 6, SHIRT)
    q(8, 2, 1, 6, SHIRT)
    q(0, 1, 1, 1, SKIN)
    q(7, 1, 1, 1, SKIN)
  }
  if (arms === 'chin') {
    q(7, 6, 1, 3, SHIRT)
    q(5, 5, 2, 1, SKIN)
  }
  q(2, 11, 4, 1, PANTS)
  q(2, 12, 1, 3, PANTS)
  q(5, 12, 1, 2, PANTS)
  q(1, 14, 2, 1, '#1b1822')
  q(5, 13, 2, 1, '#1b1822')
}

/**
 * Someone at a desk, facing you over the monitor: loft.js backAgent without its chair (the room
 * has the chair) and with eyes that can look down at a document. `y` is the desk's back edge.
 */
function sitter(q, cx, y, { tick = 0, eyes = 'front', bob = 0 } = {}) {
  q(cx - 5, y - 7, 10, 8, SHIRT)
  q(cx - 5, y - 7, 1, 8, SHADE)
  q(cx + 4, y - 7, 1, 8, SHADE)
  q(cx - 3, y - 13 - bob, 6, 6, SKIN)
  q(cx - 3, y - 14 - bob, 6, 2, HAIR)
  q(cx - 4, y - 13 - bob, 1, 3, HAIR)
  q(cx + 3, y - 13 - bob, 1, 3, HAIR)
  if (eyes === 'down') {
    q(cx - 2, y - 10 - bob, 1, 1, '#1d1b26')
    q(cx + 1, y - 10 - bob, 1, 1, '#1d1b26')
  } else if (tick % 30) {
    q(cx - 2, y - 11 - bob, 1, 2, '#1d1b26')
    q(cx + 1, y - 11 - bob, 1, 2, '#1d1b26')
  }
}

/** A seat in use: the person behind the desk (hidden below its edge) and the monitor in front. */
function seated(t, p, { state, tick = 1, light = false, eyes = 'front', bob = 0, mug = false }) {
  const top = ACTOR.height - SEAT_DROP
  t.loft.ol(p, (q) => sitter(clip(q, -REACH, -REACH, ACTOR.width + REACH, top - 1), CX, top, { tick, eyes, bob }))
  monitor(t, p, CX, top, state, tick, light)
  if (mug) {
    t.loft.ol(p, (q) => t.loft.PROPS.mug(q, CX + 9, top + 9))
    if (mug === 'steam') p(CX + 10, top + 4, 1, 1, '#e8e4f2')
  }
}

/** Someone standing, feet on the bottom of the box. */
function standing(t, p, options) {
  t.loft.ol(p, (q) => stander(t.loft.at(q, CX - 4, HEAD_TOP), options))
}

/** Office Tycoon's walker as it is, with a mug or on the phone. */
function walker(t, p, pose, tick = 0) {
  t.loft.standing(p, CX - 4, HEAD_TOP, { id: STAFF_ID }, tick, false, false, null, pose)
}

/** Someone on the sofa, napping or reading: sprites.js lounger, feet on the bottom of the box. */
function lounger(t, p, pose, tick) {
  t.loft.lounging(p, CX - 4, ACTOR.height - 14, { id: STAFF_ID }, tick, pose)
}

/**
 * The familiar: a small helper on Office Tycoon's orange stool, facing you, after loft.js
 * stoolSpecialist (which draws one side-on, on a taller stool). It wears its agent's shirt in
 * the shade, and the role badge.
 */
function helper(t, p) {
  const { ol } = t.loft
  const x = 2
  // the seat is wider than the sitter, so it shows past the sitter's outline at both sides
  ol(p, (q) => {
    q(x - 1, 12, 1, 2, '#d9502a')
    q(x - 2, 14, 1, 1, '#d9502a')
    q(x + 8, 12, 1, 2, '#d9502a')
    q(x + 9, 14, 1, 1, '#d9502a')
    q(x - 2, 9, 12, 3, '#ef6a3e')
    q(x - 2, 9, 12, 1, '#f58a62')
    q(x - 2, 11, 12, 1, '#c94a26')
  })
  ol(p, (q) => {
    q(x + 1, 1, 6, 2, HAIR)
    q(x + 1, 3, 6, 3, SKIN)
    q(x + 2, 4, 1, 1, '#1d1b26')
    q(x + 5, 4, 1, 1, '#1d1b26')
    q(x + 1, 6, 6, 3, SHADE)
    q(x + 3, 7, 2, 1, '#ffd166')
    q(x, 7, 1, 2, SKIN)
    q(x + 7, 7, 1, 2, SKIN)
    // the lap on the seat, and the legs hanging in front of the stool
    q(x + 1, 9, 6, 1, PANTS)
    q(x + 2, 10, 1, 2, PANTS)
    q(x + 5, 10, 1, 2, PANTS)
    q(x + 1, 12, 2, 1, '#1b1822')
    q(x + 5, 12, 2, 1, '#1b1822')
  })
}

// ---- effects -------------------------------------------------------------------------------------

// The effects sit round a standing head (rows HEAD_TOP to HEAD_TOP + 6), and reach above the box.

/** Confetti over the head, left of the bubble. */
function confetti(t, p) {
  const colors = ['#ffd166', '#06d6a0', '#ef476f', '#118ab2', '#c77dff']
  const dots = [[4, -4], [8, -7], [12, -5], [16, -8], [20, -6], [6, 0], [10, -2], [18, -2], [22, 1]]
  dots.forEach(([x, y], i) => p(x, HEAD_TOP + y, 1, 1, colors[i % colors.length]))
}

/** A lamp lit over the head. */
function idea(t, p) {
  const y = HEAD_TOP - 7
  t.loft.ol(p, (q) => {
    q(CX - 2, y, 3, 3, '#f6e7a1')
    q(CX - 1, y + 3, 1, 1, '#9aa0b4')
  })
  p(CX - 2, y, 1, 1, '#ffffff')
}

/** Steam rising from a mug at (x, y). */
function steam(t, p, x, y) {
  p(x, y, 1, 1, '#e8e4f2')
  p(x + 1, y - 2, 1, 1, '#e8e4f2')
  p(x, y - 4, 1, 1, '#e8e4f2')
}

/** Puffs off both sides of the head. */
function fume(t, p) {
  for (const [x, y] of [[CX - 7, HEAD_TOP + 2], [CX + 6, HEAD_TOP + 1]]) {
    p(x, y, 2, 1, '#e8e4f2')
    p(x + (x < CX ? -1 : 1), y - 2, 2, 1, '#e8e4f2')
  }
}

// ---- the sprite sheet ----------------------------------------------------------------------------

/**
 * Every symbol of actors.svg: its id, what it is and how it is drawn. A symbol is drawn on a
 * character's box unless it has a `size` of its own.
 */
const SYMBOLS = [
  { id: 'of-idle', note: 'idle: a coffee in hand, steaming', draw: (t, p) => walker(t, p, 'mug', 0) },
  { id: 'of-idle-sip', note: 'idle emote: a sip of the coffee', draw: (t, p) => standing(t, p, { arms: 'sip', eyes: 'shut' }) },
  { id: 'of-think', note: 'think: a hand at the chin', draw: (t, p) => standing(t, p, { arms: 'chin', eyes: 'left' }) },
  { id: 'of-delegate', note: 'delegate: on the phone to the helpers', draw: (t, p) => walker(t, p, 'phone', 0) },
  { id: 'of-write', note: 'write: behind the desk, code on the screen', draw: (t, p) => seated(t, p, { state: 'working', tick: 1 }) },
  {
    id: 'of-write-burst',
    note: 'write emote: typing on, the code further down',
    draw: (t, p) => seated(t, p, { state: 'working', tick: 6, bob: 1 })
  },
  {
    id: 'of-run',
    note: 'run: a command going, a coffee beside the screen',
    draw: (t, p) => seated(t, p, { state: 'monitoring', tick: 5, mug: true })
  },
  {
    id: 'of-run-later',
    note: 'run emote: the command further on, the coffee steaming',
    draw: (t, p) => seated(t, p, { state: 'monitoring', tick: 9, mug: 'steam' })
  },
  {
    id: 'of-read',
    note: 'read: behind the desk, a document on a pale screen',
    draw: (t, p) => seated(t, p, { state: 'working', tick: 2, light: true, eyes: 'down' })
  },
  {
    id: 'of-read-scroll',
    note: 'read emote: the document scrolled on',
    draw: (t, p) => seated(t, p, { state: 'working', tick: 7, light: true, eyes: 'down' })
  },
  { id: 'of-wait', note: 'wait: a hand up, looking at you', draw: (t, p) => standing(t, p, { arms: 'wave', eyes: 'front' }) },
  { id: 'of-blocked', note: 'blocked: hands on the head', draw: (t, p) => standing(t, p, { arms: 'head', eyes: 'front' }) },
  { id: 'of-done', note: 'done: arms up, it worked', draw: (t, p) => standing(t, p, { arms: 'up', eyes: 'front' }) },
  { id: 'of-sleep', note: 'sleep: dozing on the sofa', draw: (t, p) => lounger(t, p, 'nap', 12) },
  { id: 'of-fx-confetti', note: 'effect: confetti for a job done', draw: confetti },
  { id: 'of-fx-idea', note: 'effect: a lamp switching on', draw: idea },
  {
    id: 'of-fx-steam',
    note: 'effect: steam off the coffee beside the screen',
    draw: (t, p) => steam(t, p, CX + 10, ACTOR.height - SEAT_DROP + 3)
  },
  { id: 'of-fx-fume', note: 'effect: steam let off in a temper', draw: fume },
  { id: 'of-familiar', note: 'familiar: a helper on a stool', size: FAMILIAR, draw: helper }
]

/**
 * Draws one symbol, the character's colours swapped in. The canvas reaches `pad` past the box on
 * every side; `overflows` says whether anything was drawn there.
 */
export function drawSymbol(t, symbol) {
  const size = symbol.size ?? ACTOR
  const pad = REACH
  const canvas = createCanvas(size.width + pad * 2, size.height + pad * 2, ACTOR_COLORS)
  symbol.draw(t, t.loft.at(canvas.paint, pad, pad))
  const overflows = toRects(canvas).some(
    (rect) => rect.x < pad || rect.y < pad || rect.x + rect.w > pad + size.width || rect.y + rect.h > pad + size.height
  )
  return { canvas, pad, size, overflows }
}

/** Draws one scenery file. */
export function drawScenery(t, variant) {
  const canvas = createCanvas(ROOM.width, ROOM.height)
  drawRoom(t, canvas.paint, variant)
  return canvas
}

/** The room's seats, where the write stations go: a seat's box bottom, centred on the desk. */
export function seatPoints() {
  return DESK_ROWS.flatMap((top) => SEAT_XS.map((x) => ({ x, y: top + SEAT_DROP })))
}

/** The sofa's places, where the sleep stations go. */
export function sofaPoints() {
  return Array.from({ length: SOFA_SEATS }, (_, i) => ({ x: SOFA.x + 7 + i * 10, y: SOFA.y + 11 }))
}

const SOURCE_NOTE =
  'Pixel art from Office Tycoon by Palú Labs (MIT licence, Copyright (c) 2026 Palú Labs; the full\n' +
  '       text is in LICENSE beside this file), drawn with its painters by\n' +
  '       scripts/office-theme/generate.mjs. Generated: change the script and run it again.'

function scenerySvg(canvas, variant) {
  // the commonest colour (the floor's) goes down once under everything, so it needs no rects
  const counts = new Map()
  for (const color of canvas.pixels) counts.set(color, (counts.get(color) ?? 0) + 1)
  const [base] = [...counts].sort((a, b) => b[1] - a[1])[0]
  const rest = { width: canvas.width, height: canvas.height, pixels: canvas.pixels.map((c) => (c === base ? null : c)) }
  return [
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${ROOM.width} ${ROOM.height}" shape-rendering="crispEdges">`,
    `  <!-- The office: a tall steel window onto the street (${variant.street}),`,
    '       a concrete floor, two rows of white desks with their monitors switched off, a sofa on a',
    '       pink rug, a coffee counter, a water cooler, a fridge and plants. Half a concrete column at',
    '       each side, so rooms side by side share one. No readable text.',
    `       ${SOURCE_NOTE} -->`,
    `  <rect width="${ROOM.width}" height="${ROOM.height}" fill="${base}"/>`,
    rectsToSvg(toRects(rest), '  '),
    '</svg>',
    ''
  ].join('\n')
}

function actorsSvg(drawn) {
  const lines = [
    '<svg xmlns="http://www.w3.org/2000/svg">',
    `  <!-- The office's people. Every pose is drawn on a ${ACTOR.width} x ${ACTOR.height} grid, one unit per art pixel.`,
    '       Standing, the feet are on the bottom centre and the head at the top. At a desk the',
    '       bottom is the monitor\'s, which covers the one in the room exactly, and the head reaches',
    '       above the grid. c1 is the shirt and c2 its shade (the species colours), o1 the hair',
    '       (the outfit colour).',
    `       ${SOURCE_NOTE} -->`
  ]
  for (const { symbol, canvas, pad, size, overflows } of drawn) {
    const overflow = overflows ? ' overflow="visible"' : ''
    lines.push(`  <!-- ${symbol.note} -->`)
    lines.push(`  <symbol id="${symbol.id}" viewBox="0 0 ${size.width} ${size.height}"${overflow}>`)
    // the canvas starts `pad` outside the box; its rects go back where they belong
    const rects = toRects(canvas).map((rect) => ({ ...rect, x: rect.x - pad, y: rect.y - pad }))
    lines.push(rectsToSvg(rects, '    '))
    lines.push('  </symbol>')
  }
  lines.push('</svg>', '')
  return lines.join('\n')
}

/**
 * Fails when the hand-written theme.json no longer fits the drawing: the room and box sizes, and
 * the write and sleep stations, which must sit on the drawn desks and sofa seats.
 */
function checkThemeJson() {
  const theme = JSON.parse(fs.readFileSync(path.join(THEME_DIR, 'theme.json'), 'utf8'))
  const sizes = [
    ['room', theme.room, ROOM],
    ['actors', theme.actors, ACTOR],
    ['actors.familiar', theme.actors.familiar, FAMILIAR]
  ]
  for (const [where, listed, drawn] of sizes) {
    if (listed.width !== drawn.width || listed.height !== drawn.height) {
      throw new Error(`theme.json ${where} is ${listed.width} x ${listed.height}; the art is ${drawn.width} x ${drawn.height}`)
    }
  }
  for (const [activity, points] of [['write', seatPoints()], ['sleep', sofaPoints()]]) {
    const drawn = new Set(points.map(({ x, y }) => `${x},${y}`))
    const listed = new Set(theme.stations[activity].map(({ x, y }) => `${x},${y}`))
    const same = listed.size === drawn.size && [...listed].every((point) => drawn.has(point))
    if (!same) {
      throw new Error(`theme.json stations.${activity} should be, in any order: ${[...drawn].join(' ')}`)
    }
  }
}

/** Draws everything and writes the SVG files of the theme. */
export async function generate() {
  checkThemeJson()
  const t = await loadTycoon()
  fs.mkdirSync(THEME_DIR, { recursive: true })
  for (const variant of VARIANTS) {
    fs.writeFileSync(path.join(THEME_DIR, variant.file), scenerySvg(drawScenery(t, variant), variant))
  }
  const drawn = SYMBOLS.map((symbol) => ({ symbol, ...drawSymbol(t, symbol) }))
  fs.writeFileSync(path.join(THEME_DIR, 'actors.svg'), actorsSvg(drawn))
  return { t, drawn }
}

export { SYMBOLS, VARIANTS }

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  await generate()
  console.log(`office-loft: wrote ${VARIANTS.length} sceneries and actors.svg to ${path.relative(process.cwd(), THEME_DIR)}`)
}
