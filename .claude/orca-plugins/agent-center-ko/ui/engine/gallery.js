// Sizing for Gallery and Office views: how to fit every room in the space there is, with no
// scrolling. Pure arithmetic, so it is unit tested.

export const GALLERY_GAP = 12
/** Height of a room's title row. */
export const ROOM_HEAD = 24
const MIN_ROOM_SIZE = 80
/** Share of the height the pinned room's row takes when a room is pinned. */
const PINNED_SHARE = 0.72

/**
 * The space a view puts round each room: the gap between rooms and the title row above a scene.
 *
 * @typedef {{ gap: number, head: number }} Spacing
 */

/** Gallery view: rooms apart, each with its title row above the scene. */
export const GALLERY_SPACING = Object.freeze({ gap: GALLERY_GAP, head: ROOM_HEAD })
/** Office view: rooms touching like one floor, the title on a nameplate over the scene. */
export const OFFICE_SPACING = Object.freeze({ gap: 0, head: 0 })

/** The widest a room can be in a cell: limited by the cell's width or by its height. */
function fitWidth(cellWidth, cellHeight, aspect, spacing) {
  return Math.max(MIN_ROOM_SIZE, Math.floor(Math.min(cellWidth, (cellHeight - spacing.head) * aspect)))
}

/**
 * The grid that gives equally sized rooms the largest size.
 *
 * @param {Spacing} [spacing]
 * @returns {{ columns: number, rows: number, size: number }} size is a room's width in px
 */
export function evenGrid(count, width, height, aspect, spacing = GALLERY_SPACING) {
  const { gap } = spacing
  let best = { columns: 1, rows: Math.max(1, count), size: 0 }
  for (let columns = 1; columns <= Math.max(1, count); columns++) {
    const rows = Math.ceil(count / columns)
    const cellWidth = (width - gap * (columns - 1)) / columns
    const cellHeight = (height - gap * (rows - 1)) / rows
    const size = fitWidth(cellWidth, cellHeight, aspect, spacing)
    if (size > best.size) best = { columns, rows, size }
  }
  return best
}

/**
 * One room pinned large on top, the others in a single strip below.
 *
 * @param {number} others how many rooms share the strip
 * @param {Spacing} [spacing]
 * @returns {{ pinnedSize: number, stripSize: number, stripColumns: number, pinnedShare: number }}
 */
export function pinnedGrid(others, width, height, aspect, spacing = GALLERY_SPACING) {
  const { gap } = spacing
  if (others === 0) {
    return { pinnedSize: fitWidth(width, height, aspect, spacing), stripSize: 0, stripColumns: 1, pinnedShare: 1 }
  }
  const pinnedHeight = (height - gap) * PINNED_SHARE
  const stripHeight = height - gap - pinnedHeight
  const stripCellWidth = (width - gap * (others - 1)) / others
  return {
    pinnedSize: fitWidth(width, pinnedHeight, aspect, spacing),
    stripSize: fitWidth(stripCellWidth, stripHeight, aspect, spacing),
    stripColumns: others,
    pinnedShare: PINNED_SHARE
  }
}
