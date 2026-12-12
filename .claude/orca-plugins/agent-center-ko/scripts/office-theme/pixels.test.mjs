import { test } from 'node:test'
import assert from 'node:assert/strict'
import { composite, createCanvas, rectsToSvg, toRects } from './pixels.mjs'

test('an opaque paint replaces what is under it', () => {
  assert.equal(composite('#112233', '#ffffff'), '#ffffff')
  assert.equal(composite(null, 'var(--c1)'), 'var(--c1)')
})

test('a translucent paint mixes into an opaque colour', () => {
  assert.equal(composite('#000000', 'rgba(255,255,255,0.5)'), '#808080')
  assert.equal(composite('#ff0000', 'rgba(0, 0, 255, 1)'), '#0000ff')
  assert.equal(composite('#ff0000', 'rgba(0,0,255,0)'), '#ff0000')
})

test('a translucent paint keeps its transparency over nothing and leaves a variable alone', () => {
  assert.equal(composite(null, 'rgba(25,22,45,0.2)'), '#19162d@0.2')
  assert.equal(composite('var(--c1)', 'rgba(25,22,45,0.2)'), 'var(--c1)')
})

test('the canvas rounds and clips what is painted, and swaps remapped colours', () => {
  const canvas = createCanvas(4, 3, { '#5B8CFF': 'var(--c1)' })
  canvas.paint(-2, -1, 3.4, 2, '#5b8cff')
  canvas.paint(3, 2, 5, 5, '#000000')
  assert.equal(canvas.at(0, 0), 'var(--c1)')
  assert.equal(canvas.at(1, 0), null)
  assert.equal(canvas.at(0, 1), null)
  assert.equal(canvas.at(3, 2), '#000000')
})

test('rects cover every painted pixel once, rows of one span stacked', () => {
  const canvas = createCanvas(5, 4)
  canvas.paint(1, 0, 3, 3, '#aa0000')
  canvas.paint(2, 1, 1, 1, '#00aa00')
  canvas.paint(0, 3, 5, 1, '#aa0000')
  const rects = toRects(canvas)
  const covered = new Map()
  for (const { x, y, w, h, color } of rects) {
    for (let row = y; row < y + h; row++) {
      for (let col = x; col < x + w; col++) {
        const key = `${col},${row}`
        assert.ok(!covered.has(key), `pixel ${key} is covered twice`)
        covered.set(key, color)
      }
    }
  }
  for (let y = 0; y < canvas.height; y++) {
    for (let x = 0; x < canvas.width; x++) {
      assert.equal(covered.get(`${x},${y}`) ?? null, canvas.at(x, y), `pixel ${x},${y}`)
    }
  }
  assert.deepEqual(
    rects.find((rect) => rect.y === 0),
    { x: 1, y: 0, w: 3, h: 1, color: '#aa0000' }
  )
  assert.deepEqual(
    rects.find((rect) => rect.color === '#aa0000' && rect.x === 1 && rect.y === 2),
    { x: 1, y: 2, w: 3, h: 1, color: '#aa0000' }
  )
})

test('svg groups rects by colour and writes the opacity of a translucent one', () => {
  const svg = rectsToSvg(
    [
      { x: 0, y: 0, w: 2, h: 1, color: '#123456' },
      { x: -1, y: 3, w: 1, h: 2, color: '#123456' },
      { x: 4, y: 0, w: 1, h: 1, color: '#19162d@0.2' }
    ],
    '  '
  )
  assert.equal(
    svg,
    '  <g fill="#123456"><rect width="2" height="1"/><rect x="-1" y="3" width="1" height="2"/></g>\n' +
      '  <g fill="#19162d" fill-opacity="0.2"><rect x="4" width="1" height="1"/></g>'
  )
})
