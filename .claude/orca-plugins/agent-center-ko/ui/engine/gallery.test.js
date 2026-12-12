import { test } from 'node:test'
import assert from 'node:assert/strict'
import { evenGrid, GALLERY_GAP, GALLERY_SPACING, OFFICE_SPACING, pinnedGrid, ROOM_HEAD } from './gallery.js'

const ASPECT = 8 / 5
const SHAPES = [[1440, 820], [500, 1000], [1000, 500], [1920, 1080], [360, 700]]

function fits(grid, count, width, height) {
  const roomHeight = grid.size / ASPECT + ROOM_HEAD
  const usedWidth = grid.columns * grid.size + GALLERY_GAP * (grid.columns - 1)
  const usedHeight = grid.rows * roomHeight + GALLERY_GAP * (grid.rows - 1)
  return grid.columns * grid.rows >= count && usedWidth <= width + 1 && usedHeight <= height + 1
}

test('a wide space puts rooms side by side, a tall one stacks them', () => {
  assert.equal(evenGrid(2, 1600, 500, ASPECT).columns, 2)
  assert.equal(evenGrid(2, 500, 1600, ASPECT).columns, 1)
})

test('every room fits in the space, for many shapes and counts', () => {
  for (const [width, height] of [[1440, 820], [500, 1000], [1000, 500], [1920, 1080]]) {
    for (let count = 1; count <= 9; count++) {
      const grid = evenGrid(count, width, height, ASPECT)
      assert.ok(fits(grid, count, width, height), `${count} rooms in ${width}x${height}`)
    }
  }
})

test('no other column count would give larger rooms', () => {
  const best = evenGrid(6, 1440, 820, ASPECT)
  for (let columns = 1; columns <= 6; columns++) {
    const rows = Math.ceil(6 / columns)
    const cellWidth = (1440 - GALLERY_GAP * (columns - 1)) / columns
    const cellHeight = (820 - GALLERY_GAP * (rows - 1)) / rows
    assert.ok(Math.min(cellWidth, (cellHeight - ROOM_HEAD) * ASPECT) <= best.size + 1)
  }
})

test('a pinned room is larger than the rooms in the strip', () => {
  const grid = pinnedGrid(5, 1440, 820, ASPECT)
  assert.equal(grid.stripColumns, 5)
  assert.ok(grid.pinnedSize > grid.stripSize * 2)
})

test('a pinned room alone takes the whole space', () => {
  const grid = pinnedGrid(0, 1000, 700, ASPECT)
  assert.equal(grid.pinnedShare, 1)
  assert.equal(grid.pinnedSize, evenGrid(1, 1000, 700, ASPECT).size)
})

test('Gallery spacing is the default', () => {
  assert.deepEqual(evenGrid(5, 1440, 820, ASPECT, GALLERY_SPACING), evenGrid(5, 1440, 820, ASPECT))
  assert.deepEqual(pinnedGrid(4, 1440, 820, ASPECT, GALLERY_SPACING), pinnedGrid(4, 1440, 820, ASPECT))
})

test('the office floor, rooms touching and no title row, fits in the space', () => {
  for (const [width, height] of SHAPES) {
    for (let count = 1; count <= 9; count++) {
      const grid = evenGrid(count, width, height, ASPECT, OFFICE_SPACING)
      const usedWidth = grid.columns * grid.size
      const usedHeight = grid.rows * (grid.size / ASPECT)
      assert.ok(grid.columns * grid.rows >= count, `${count} rooms in ${width}x${height}`)
      assert.ok(usedWidth <= width + 1 && usedHeight <= height + 1, `${count} rooms in ${width}x${height}`)
    }
  }
})

test('the office floor reaches two opposite sides of the space', () => {
  for (const [width, height] of SHAPES) {
    for (let count = 1; count <= 9; count++) {
      const grid = evenGrid(count, width, height, ASPECT, OFFICE_SPACING)
      // Each room is a whole number of pixels wide, so each column or row may give up one.
      const isFullWidth = width - grid.columns * grid.size <= grid.columns
      const isFullHeight = height - grid.rows * (grid.size / ASPECT) <= grid.rows
      assert.ok(isFullWidth || isFullHeight, `${count} rooms in ${width}x${height}`)
    }
  }
})

test('the office rooms are never smaller than the gallery rooms', () => {
  for (const [width, height] of SHAPES) {
    for (let count = 1; count <= 9; count++) {
      const office = evenGrid(count, width, height, ASPECT, OFFICE_SPACING)
      assert.ok(office.size >= evenGrid(count, width, height, ASPECT).size, `${count} rooms in ${width}x${height}`)
    }
  }
})

test('an office floor with a pinned room fits, the pinned room above the strip', () => {
  for (const [width, height] of SHAPES) {
    // Up to four others: past that the narrowest space would ask for rooms below the smallest
    // size, which the strip keeps and lets overflow, as in Gallery.
    for (let others = 0; others <= 4; others++) {
      const grid = pinnedGrid(others, width, height, ASPECT, OFFICE_SPACING)
      const usedHeight = (grid.pinnedSize + grid.stripSize) / ASPECT
      assert.ok(grid.pinnedSize <= width, `${others} others in ${width}x${height}`)
      assert.ok(others * grid.stripSize <= width + 1, `${others} others in ${width}x${height}`)
      assert.ok(usedHeight <= height + 1, `${others} others in ${width}x${height}`)
      if (others) assert.ok(grid.pinnedSize > grid.stripSize, `${others} others in ${width}x${height}`)
    }
  }
})
