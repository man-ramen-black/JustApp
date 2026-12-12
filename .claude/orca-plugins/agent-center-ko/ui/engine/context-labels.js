// The wording of the strip above the game's tabs: the room switcher and what it applies to. Kept
// apart from labels.js, which is past the size a module should have.

export const CONTEXT = {
  room: '방',
  allRooms: '모든 방',
  /** Said with the switcher on Camp, Skills, Market and Bestiary, where it only picks the world. */
  worldTabs: '파티와 상자는 이 방을, 정착지·기술·시장·세계는 이 방이 속한 세계를 보여 줍니다.',
  /** Said with the switcher on Rooms. */
  roomsTab: '방 하나만 보거나 모든 방을 봅니다.',
  /** Said with the switcher on every tab: how to move along it from the keyboard. */
  keys: '왼쪽·오른쪽 화살표로 옆 방을 고릅니다. 게임 어디서든 [ 키와 ] 키로도 고를 수 있습니다.',
  scrollBack: '앞쪽 방 보기',
  scrollOn: '뒤쪽 방 보기',
  jump: '방으로 이동',
  jumpShort: '더 보기…',
  world: '세계',
  /**
   * A chip's accessible name and tooltip: the room, then what its signs say in words, so nothing
   * is told by colour or shape alone.
   *
   * @param {{ fullName: string, characters: number | null, isFighting: boolean, canUpgrade: boolean,
   *   isInside?: boolean }} chip
   */
  chip({ fullName, characters, isFighting, canUpgrade, isInside }) {
    if (characters === null) return fullName
    const facts = [`캐릭터 ${characters}명`]
    if (isFighting) facts.push('전투 중')
    if (canUpgrade) facts.push('강화 가능')
    if (isInside) facts.push('던전 안')
    return `${fullName}: ${facts.join(', ')}`
  }
}
