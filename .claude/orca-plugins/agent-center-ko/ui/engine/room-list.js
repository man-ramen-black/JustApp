// The set of rooms on screen: creates and removes room views as rooms come and go, swaps a
// room's view when its theme changes (a travelling room's next scene included), and sizes them
// for the current view.
import { evenGrid, GALLERY_GAP, OFFICE_SPACING, pinnedGrid } from './gallery.js'
import { roomThemeIds } from './room-themes.js'
import { createRoomView } from './room-view.js'
import { LEAVING_SCENE_MS, swapRoomView } from './scene-swap.js'
import { ROOM_ASPECT } from './stations.js'
import { assignVariants } from './variants.js'

/**
 * @param {{
 *   container: HTMLElement,
 *   library: { get: (id: string) => object | undefined, has: (id: string) => boolean },
 *   transport: object,
 *   emotePace: object | null,
 *   onSelectAgent: (agentId: string) => void,
 *   onTogglePin: (roomId: string) => void,
 *   isMotionWanted?: () => boolean
 * }} options `emotePace` is a pace from emotes.js, or null for rooms without emotes;
 *   `isMotionWanted` says whether a change of scene may fade (false under reduced motion or
 *   while the page is hidden)
 */
export function createRoomList(options) {
  const { container, library, transport, emotePace, onSelectAgent, onTogglePin } = options
  const isMotionWanted = options.isMotionWanted ?? (() => false)
  /** @type {Map<string, ReturnType<typeof createRoomView>>} */
  const views = new Map()
  /** Old scenes fading over the new ones, with the time they are taken away at the latest. */
  const leavingScenes = new Map()

  /** The theme of every room, hidden ones too, among the themes that loaded. */
  function themeIdsFor(state) {
    return roomThemeIds(state, (id) => library.has(id))
  }

  function viewFor(room, themeId, variants) {
    const theme = library.get(themeId)
    return createRoomView({
      room,
      theme,
      variant: variants.get(room.id),
      transport,
      emotePace,
      onSelectAgent,
      onTogglePin
    })
  }

  /**
   * @param {object[]} rooms the visible rooms, in display order
   * @param {object} state the full view state
   * @param {{ selectedAgentId: string | null, pinnedRoomId: string | null, now: number }} options
   */
  function render(rooms, state, { selectedAgentId, pinnedRoomId, now }) {
    // Themes and variants are worked out over every room, hidden ones too, so hiding a room
    // does not change the others.
    const themeIds = themeIdsFor(state)
    const variants = assignVariants(state.rooms, (room) => library.get(themeIds.get(room.id)))

    const visibleIds = new Set(rooms.map((room) => room.id))
    for (const [id, view] of views) {
      if (!visibleIds.has(id)) {
        view.section.remove()
        views.delete(id)
      }
    }
    const sections = []
    for (const room of rooms) {
      const options = { selectedAgentId, isPinned: room.id === pinnedRoomId, now }
      const themeId = themeIds.get(room.id)
      let view = views.get(room.id)
      if (view?.themeId === themeId) {
        view.update(room, state, options)
      } else {
        const previous = view
        view = viewFor(room, themeId, variants)
        view.update(room, state, options)
        views.set(room.id, view)
        // A room that switched themes is rebuilt in place. The old view is told the state once
        // more first, so a monster just killed falls in the scene that fades away.
        if (previous) {
          previous.update(room, state, options)
          const leaving = swapRoomView(previous, view, { fade: isMotionWanted() })
          if (leaving) leavingScenes.set(leaving, now + LEAVING_SCENE_MS)
        }
      }
      // The pinned room is shown first, whatever its place in the list.
      if (room.id === pinnedRoomId) sections.unshift(view.section)
      else sections.push(view.section)
    }
    arrange(sections)
  }

  /**
   * Puts the room sections in the given order. A section that is moved loses every walk in
   * progress inside it (the browser drops the transitions of a re-inserted element), so nothing
   * is touched while the order on the page is already right.
   */
  function arrange(sections) {
    const current = [...container.children].filter((child) => sections.includes(child))
    const isInOrder = current.length === sections.length && sections.every((section, at) => section === current[at])
    if (!isInOrder) container.append(...sections)
  }

  function clearSizes() {
    container.style.gridTemplateColumns = ''
    container.style.gridTemplateRows = ''
    for (const view of views.values()) {
      view.section.style.removeProperty('--ac-room-size')
      view.section.style.gridColumn = ''
      view.section.style.gridRow = ''
    }
  }

  /**
   * Sizes the rooms for Gallery or Office view, or clears the sizes for List view.
   *
   * @param {{ view: 'list' | 'gallery' | 'office', pinnedRoomId: string | null }} options
   */
  function layout({ view: name, pinnedRoomId }) {
    clearSizes()
    if (name === 'list' || views.size === 0) return
    const { width, height } = container.getBoundingClientRect()
    const pinned = pinnedRoomId ? views.get(pinnedRoomId) : null
    if (name === 'office') {
      layoutOffice(width, height, pinned)
      return
    }

    if (!pinned) {
      const grid = evenGrid(views.size, width, height, ROOM_ASPECT)
      container.style.gridTemplateColumns = `repeat(${grid.columns}, minmax(0, 1fr))`
      container.style.gridTemplateRows = `repeat(${grid.rows}, minmax(0, 1fr))`
      for (const view of views.values()) view.section.style.setProperty('--ac-room-size', `${grid.size}px`)
      return
    }

    // One room large on top, the others in a strip below.
    const others = views.size - 1
    const grid = pinnedGrid(others, width, height, ROOM_ASPECT)
    container.style.gridTemplateColumns = `repeat(${grid.stripColumns}, minmax(0, 1fr))`
    container.style.gridTemplateRows = others
      ? `minmax(0, ${grid.pinnedShare}fr) minmax(0, ${1 - grid.pinnedShare}fr)`
      : 'minmax(0, 1fr)'
    for (const view of views.values()) {
      const isPinned = view === pinned
      view.section.style.setProperty('--ac-room-size', `${isPinned ? grid.pinnedSize : grid.stripSize}px`)
      if (isPinned) view.section.style.gridColumn = '1 / -1'
    }
    if (container.firstElementChild !== pinned.section) container.prepend(pinned.section)
  }

  /**
   * Office view: the rooms touch, as one floor in the middle of the space. The tracks are exactly
   * as large as the rooms, so no cell leaves a gap round its room.
   */
  function layoutOffice(width, height, pinned) {
    if (!pinned) {
      const grid = evenGrid(views.size, width, height, ROOM_ASPECT, OFFICE_SPACING)
      container.style.gridTemplateColumns = `repeat(${grid.columns}, ${grid.size}px)`
      container.style.gridTemplateRows = `repeat(${grid.rows}, auto)`
      for (const view of views.values()) view.section.style.setProperty('--ac-room-size', `${grid.size}px`)
      return
    }

    // The pinned room spans the floor on top; the strip sits under it in the middle columns,
    // which the empty columns on either side keep centred under the pinned room.
    const others = views.size - 1
    const grid = pinnedGrid(others, width, height, ROOM_ASPECT, OFFICE_SPACING)
    container.style.gridTemplateColumns = others
      ? `minmax(0, 1fr) repeat(${others}, ${grid.stripSize}px) minmax(0, 1fr)`
      : 'minmax(0, 1fr)'
    container.style.gridTemplateRows = others ? 'auto auto' : 'auto'
    pinned.section.style.setProperty('--ac-room-size', `${grid.pinnedSize}px`)
    pinned.section.style.gridColumn = '1 / -1'
    pinned.section.style.gridRow = '1'
    if (container.firstElementChild !== pinned.section) container.prepend(pinned.section)
    // The strip keeps the rooms' order on the page.
    const sections = new Set([...views.values()].map((view) => view.section))
    const strip = [...container.children].filter((child) => child !== pinned.section && sections.has(child))
    strip.forEach((section, index) => {
      section.style.setProperty('--ac-room-size', `${grid.stripSize}px`)
      section.style.gridColumn = String(index + 2)
      section.style.gridRow = '2'
    })
  }

  /** Moves the emotes of every room on to `now`. */
  function tickEmotes(now) {
    for (const view of views.values()) view.tickEmotes(now)
  }

  /**
   * Plays the game's new events in the rooms on screen.
   *
   * @param {import('./game-effects.js').Effect[]} effects
   * @param {number} now
   */
  function playGame(effects, now) {
    for (const [roomId, view] of views) {
      const own = effects.filter((effect) => effect.roomId === roomId)
      if (own.length) view.playGame(own, now)
    }
  }

  /** @param {boolean} isMoving false while the page is hidden or motion is unwanted */
  function tickGame(now, isMoving) {
    for (const view of views.values()) view.tickGame(now, isMoving)
    for (const [scene, until] of leavingScenes) {
      if (now < until && scene.isConnected) continue
      scene.remove()
      leavingScenes.delete(scene)
    }
  }

  function stopEmotes() {
    for (const view of views.values()) view.stopEmotes()
  }

  /** Brings the time on the finished agents' notes in every room up to `now`. */
  function tickClock(now) {
    for (const view of views.values()) view.tickClock(now)
  }

  /** Puts an element over the bottom of a room's scene, so showing it moves nothing else. */
  function overlay(roomId, element) {
    const stage = views.get(roomId)?.stage
    if (stage && element.parentElement !== stage) stage.append(element)
  }

  return {
    render,
    layout,
    overlay,
    tickEmotes,
    stopEmotes,
    playGame,
    tickGame,
    tickClock,
    has: (roomId) => views.has(roomId),
    /** The character drawn for an agent in any room on screen, or null. */
    actorOf(agentId) {
      for (const view of views.values()) {
        const actor = view.actorOf(agentId)
        if (actor) return actor
      }
      return null
    },
    gap: GALLERY_GAP
  }
}
