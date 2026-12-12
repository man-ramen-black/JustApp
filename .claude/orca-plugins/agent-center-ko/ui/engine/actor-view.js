// One character in a room: the button, its sprite, its bubble, the note over a finished agent's
// head and its name.
import { el } from './dom.js'
import { actorDescription, agoText, BUBBLE, finishedNote } from './labels.js'
import { speciesFor } from './stations.js'
import { lookFor } from './variants.js'

/** @param {() => void} onClick */
export function createActor(onClick) {
  const actor = el('button', 'ac-actor')
  actor.type = 'button'
  const note = el('span', 'ac-note')
  note.hidden = true
  note.append(el('span', 'ac-ago'), el('span', 'ac-said'))
  actor.append(el('span', 'ac-bubble'), note, el('span', 'ac-sprite'), el('span', 'ac-label'))
  actor.addEventListener('click', onClick)
  return actor
}

/**
 * Positions a character. The point is where its feet go, in the theme's room units.
 *
 * @param {boolean} mirrored whether this room draws its scenery mirrored
 */
export function placeActor(theme, actor, point, scale, mirrored) {
  const x = mirrored ? theme.room.width - point.x : point.x
  actor.style.left = `${(x / theme.room.width) * 100}%`
  actor.style.top = `${(point.y / theme.room.height) * 100}%`
  actor.style.width = `${((theme.actors.width * scale) / theme.room.width) * 100}%`
  actor.style.zIndex = String(Math.round(point.y))
  // Where it stands across the room, from 0 at the left wall to 1 at the right one: the note
  // over its head leans that far the other way, so it stays inside the scene.
  actor.style.setProperty('--ac-x', String(x / theme.room.width))
}

function spriteMarkup(symbolIds, width, height) {
  const uses = symbolIds.map((id) => `<use href="#${id}"/>`).join('')
  return `<svg viewBox="0 0 ${width} ${height}" aria-hidden="true">${uses}</svg>`
}

/**
 * Draws symbols from the theme's sprite sheet as a character's sprite. Symbol ids come from the
 * theme's own files; the sprite is rebuilt only when they change.
 *
 * @param {string[]} symbolIds
 * @param {{ width: number, height: number }} [size] the size they are drawn at, in room units
 */
export function drawSprite(theme, actor, symbolIds, size = theme.actors) {
  const { width, height } = size
  const signature = `${theme.id}|${symbolIds.join(',')}|${width}x${height}`
  if (actor.dataset.sprite === signature) return
  actor.dataset.sprite = signature
  actor.querySelector('.ac-sprite').innerHTML = spriteMarkup(symbolIds, width, height)
}

/**
 * Gives a character the colours of a kind of agent and the look derived from an id.
 *
 * @param {string} kind the agent kind that picks the species
 * @param {string} lookId the id the outfit, outfit colour and tint are derived from
 * @returns {{ species: object, look: { outfit: string[], outfitColor: string | null, hue: number } }}
 */
export function applyLook(theme, actor, kind, lookId) {
  const species = speciesFor(theme, kind)
  const look = lookFor(theme, lookId)
  actor.querySelector('.ac-sprite').style.filter = look.hue ? `hue-rotate(${look.hue}deg)` : ''
  if (look.outfitColor) actor.style.setProperty('--o1', look.outfitColor)
  for (const [name, value] of Object.entries(species.colors ?? {})) actor.style.setProperty(`--${name}`, value)
  return { species, look }
}

/**
 * Draws an agent's sprite standing idle, facing forward, in a box of its own: the same species,
 * outfit, outfit colour and tint as its character in the room. `node` holds an `.ac-sprite`.
 *
 * @param {{ kind: string | null, lookId: string }} who `lookId` is the id the look is derived from
 */
export function drawPortrait(theme, node, { kind, lookId }) {
  const poses = theme.actors.poses ?? {}
  const { species, look } = applyLook(theme, node, kind, lookId)
  drawSprite(theme, node, [poses.idle, ...(species.parts ?? []), ...look.outfit].filter(Boolean))
}

/**
 * Updates a character to show an agent's current activity.
 *
 * @param {{ id: string, name: string } | null} [parent] the agent this one is a subagent of; a
 *   subagent drawn as a character wears its parent's look
 */
export function drawActor(theme, actor, agent, isSelected, parent = null) {
  const poses = theme.actors.poses ?? {}
  const pose = poses[agent.activity] ?? poses.idle
  const { species, look } = applyLook(theme, actor, agent.kind, parent?.id ?? agent.id)
  drawSprite(theme, actor, [pose, ...(species.parts ?? []), ...look.outfit])

  actor.dataset.activity = agent.activity
  actor.classList.toggle('ac-sub', agent.parentId !== null)
  actor.classList.toggle('ac-selected', isSelected)
  actor.querySelector('.ac-bubble').textContent = BUBBLE[agent.activity] ?? ''
  actor.querySelector('.ac-label').textContent = agent.name
  actor.setAttribute('aria-label', actorDescription(agent, parent?.name))
  drawNote(actor, agent)
}

/**
 * The note over a finished agent's head (finishedNote): how long ago it finished, and the line it
 * says, if any, which turns the note into a speech bubble. The line is cut with an ellipsis when
 * it does not fit; the whole of it shows on hover.
 */
function drawNote(actor, agent) {
  const note = actor.querySelector('.ac-note')
  const content = finishedNote(agent)
  note.hidden = !content
  const said = content?.said ?? ''
  note.classList.toggle('ac-note-said', Boolean(said))
  note.querySelector('.ac-said').textContent = said
  if (said) note.title = said
  else note.removeAttribute('title')
  if (content) note.dataset.since = String(content.since)
  else delete note.dataset.since
  drawNoteClock(actor, Date.now())
}

/**
 * Brings the time on a finished agent's note up to `now`. The engine's clock calls it for every
 * character several times a second; the text is only touched when it changes.
 */
export function drawNoteClock(actor, now) {
  const note = actor.querySelector(':scope > .ac-note')
  if (!note || note.hidden || !note.dataset.since) return
  const ago = note.querySelector('.ac-ago')
  const text = agoText(Number(note.dataset.since), now)
  if (ago.textContent !== text) ago.textContent = text
}
