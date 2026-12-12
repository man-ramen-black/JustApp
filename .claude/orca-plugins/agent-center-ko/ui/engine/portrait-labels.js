// The wording of a character's portrait on the Party tab.

export const PORTRAIT = {
  /** The portrait's accessible name and tooltip when it shows the sprite and leads to the room. */
  show: (name) => `${name}: 방에서 보기`,
  /** Why the portrait is a placeholder. */
  placeholder(name, reason) {
    if (reason === 'hidden') return `${name}: 방이 숨겨져 있어 화면에 없습니다.`
    if (reason === 'loading') return `${name}: 방이 아직 테마를 불러오는 중입니다.`
    return `${name}: 화면에 보이는 방에서 이 세션을 실행하는 에이전트가 없어 화면에 없습니다.`
  }
}
