// Loads the Office Tycoon painters the office theme is drawn with. The Office Tycoon plugin (MIT,
// Copyright (c) 2026 Palú Labs, see themes/office-loft/LICENSE) is expected beside this plugin, in
// ../office-tycoon-ko. Its src/sprites.js exports its painters; src/loft.js keeps most of its own
// to itself, so a copy of it with an export list added is written to a temporary file and loaded
// from there. The original files are only read.
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const PLUGIN_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..')
export const TYCOON_SOURCE = path.resolve(PLUGIN_ROOT, '..', 'office-tycoon-ko', 'src')

/** The functions and constants of loft.js the theme draws with. */
const LOFT_NAMES = [
  'INK',
  'ol',
  'at',
  'shadow',
  'hash',
  'hashText',
  'screen',
  'monitorFront',
  'chairFront',
  'stoolSpecialist',
  'FACADES',
  'facade',
  'klokgebouw',
  'trudo',
  'birch',
  'concrete',
  'rug',
  'sofa',
  'coffeeTable',
  'counter',
  'fridge',
  'cooler',
  'plant',
  'drawers',
  'mat',
  'PROPS'
]

/**
 * A stand-in for the browser's OffscreenCanvas, which loft.js paints its desk mats into: it
 * keeps the rectangles filled, so a mat can be painted again through any painter.
 */
class RecordingCanvas {
  constructor(width, height) {
    this.width = width
    this.height = height
    this.rects = []
    const rects = this.rects
    this.context = {
      fillStyle: '#000000',
      fillRect(x, y, w, h) {
        rects.push([x, y, w, h, this.fillStyle])
      }
    }
  }

  getContext() {
    return this.context
  }
}

/**
 * @returns {Promise<{ sprites: Record<string, any>, loft: Record<string, any> }>} the two modules
 */
export async function loadTycoon() {
  const spritesFile = path.join(TYCOON_SOURCE, 'sprites.js')
  const loftFile = path.join(TYCOON_SOURCE, 'loft.js')
  if (!fs.existsSync(spritesFile) || !fs.existsSync(loftFile)) {
    throw new Error(`Office Tycoon sources not found in ${TYCOON_SOURCE}`)
  }
  globalThis.OffscreenCanvas ??= RecordingCanvas
  const spritesUrl = pathToFileURL(spritesFile).href
  const sprites = await import(spritesUrl)
  // loft.js imports './sprites.js'; the copy imports the same file, so both share its state.
  const source = fs
    .readFileSync(loftFile, 'utf8')
    .replace("from './sprites.js'", `from '${spritesUrl}'`)
  const copy = path.join(os.tmpdir(), `office-loft-${process.pid}-${Date.now()}.mjs`)
  fs.writeFileSync(copy, `${source}\nexport { ${LOFT_NAMES.join(', ')} }\n`)
  try {
    const loft = await import(pathToFileURL(copy).href)
    return { sprites, loft }
  } finally {
    fs.rmSync(copy, { force: true })
  }
}

/** Paints a desk mat of loft.js (a little canvas of its own there) through `p` at (x, y). */
export function paintMat(loft, p, key, x, y, w, h) {
  for (const [rx, ry, rw, rh, color] of loft.mat(key, w, h).rects) p(x + rx, y + ry, rw, rh, color)
}
