// A pixel canvas for the Office Tycoon painters. Office Tycoon draws every sprite through a painter
// p(x, y, w, h, color) onto a 2D canvas; this canvas takes the same calls, keeps one colour per
// pixel (translucent shadows mixed into what is under them, as a canvas would) and writes the
// result as SVG <rect> elements, runs of one colour merged, so a scene stays a few thousand rects.
//
// A colour is a hex colour, an rgba() colour or a CSS variable such as `var(--c1)`. A variable
// is kept as it is, so a sprite can take its colours from the character it is drawn for.

const HEX = /^#[0-9a-f]{6}$/i
const RGBA = /^rgba\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*([\d.]+)\s*\)$/i

/** Two hex digits of a channel. */
const hex2 = (value) => Math.round(value).toString(16).padStart(2, '0')

/** A translucent colour as { rgb, alpha }, or null when `color` is opaque. */
function translucent(color) {
  const match = String(color).match(RGBA)
  if (!match) return null
  const alpha = Number(match[4])
  return { rgb: [Number(match[1]), Number(match[2]), Number(match[3])], alpha }
}

/** The channels of a hex colour. */
function channels(hex) {
  const n = parseInt(hex.slice(1), 16)
  return [n >> 16, (n >> 8) & 255, n & 255]
}

/**
 * What a pixel shows after `paint` is laid over `under`. An opaque paint replaces it; a translucent
 * one is mixed into an opaque hex colour, and over an empty pixel keeps its own transparency.
 *
 * @param {string | null} under the pixel's colour, null when nothing is painted there yet
 * @param {string} paint the colour painted over it
 * @returns {string | null}
 */
export function composite(under, paint) {
  const over = translucent(paint)
  if (!over) return paint
  if (over.alpha >= 1) return `#${over.rgb.map(hex2).join('')}`
  if (over.alpha <= 0) return under
  if (under === null) return `#${over.rgb.map(hex2).join('')}@${over.alpha}`
  if (!HEX.test(under)) return under // a variable colour: nothing to mix with
  const base = channels(under)
  const mixed = base.map((value, i) => value * (1 - over.alpha) + over.rgb[i] * over.alpha)
  return `#${mixed.map(hex2).join('')}`
}

/**
 * A canvas `width` x `height` pixels. `paint` is an Office Tycoon painter; `remap` swaps colours
 * as they are painted (a shirt colour for a CSS variable, say).
 *
 * @param {number} width
 * @param {number} height
 * @param {Record<string, string>} [remap] colour painted -> colour kept
 */
export function createCanvas(width, height, remap = {}) {
  const pixels = new Array(width * height).fill(null)
  const lowerRemap = Object.fromEntries(Object.entries(remap).map(([from, to]) => [from.toLowerCase(), to]))
  /** @type {(x: number, y: number, w: number, h: number, color: string) => void} */
  const paint = (x, y, w, h, color) => {
    const x0 = Math.max(0, Math.round(x))
    const y0 = Math.max(0, Math.round(y))
    const x1 = Math.min(width, Math.round(x + w))
    const y1 = Math.min(height, Math.round(y + h))
    const kept = lowerRemap[String(color).toLowerCase()] ?? color
    for (let row = y0; row < y1; row++) {
      for (let col = x0; col < x1; col++) {
        const index = row * width + col
        pixels[index] = composite(pixels[index], kept)
      }
    }
  }
  return {
    width,
    height,
    paint,
    /** The colour of one pixel, null when nothing is painted there. */
    at: (x, y) => pixels[y * width + x],
    pixels
  }
}

/**
 * The canvas as rectangles of one colour each, covering every painted pixel exactly once: runs
 * along each row, then runs of the same span stacked down the rows.
 *
 * @returns {{ x: number, y: number, w: number, h: number, color: string }[]}
 */
export function toRects(canvas) {
  const { width, height, pixels } = canvas
  const open = new Map() // "x|w|color" -> the rect still growing downward
  const rects = []
  for (let y = 0; y < height; y++) {
    const seen = new Set()
    for (let x = 0; x < width; ) {
      const color = pixels[y * width + x]
      let end = x + 1
      while (end < width && pixels[y * width + end] === color) end++
      if (color !== null) {
        const key = `${x}|${end - x}|${color}`
        const rect = open.get(key)
        if (rect && rect.y + rect.h === y) rect.h++
        else {
          const fresh = { x, y, w: end - x, h: 1, color }
          rects.push(fresh)
          open.set(key, fresh)
        }
        seen.add(key)
      }
      x = end
    }
    for (const key of open.keys()) if (!seen.has(key)) open.delete(key)
  }
  return rects
}

/** The SVG paint attributes of a colour kept by the canvas. */
function paintAttributes(color) {
  const [fill, alpha] = color.split('@')
  return alpha === undefined ? `fill="${fill}"` : `fill="${fill}" fill-opacity="${alpha}"`
}

/**
 * Rects as SVG markup, grouped by colour so each colour is written once. The rects do not overlap,
 * so the order of the groups does not matter.
 *
 * @param {{ x: number, y: number, w: number, h: number, color: string }[]} rects
 * @param {string} indent put before every line
 */
export function rectsToSvg(rects, indent = '') {
  const byColor = new Map()
  for (const rect of rects) {
    if (!byColor.has(rect.color)) byColor.set(rect.color, [])
    byColor.get(rect.color).push(rect)
  }
  const lines = []
  for (const [color, group] of byColor) {
    const shapes = group
      .map(({ x, y, w, h }) => `<rect${x ? ` x="${x}"` : ''}${y ? ` y="${y}"` : ''} width="${w}" height="${h}"/>`)
      .join('')
    lines.push(`${indent}<g ${paintAttributes(color)}>${shapes}</g>`)
  }
  return lines.join('\n')
}
