import type { Group } from './row'

/**
 * 띠 색: Orca Flightdeck 패널 사본(JustApp `.claude/orca-plugins/flightdeck-ko`)의 어두운 테마 색
 *
 * 호박색은 Flightdeck에서 사용자 차례 상태 색이고, 띠 안 다른 요소(번호 라벤더, 워커 청록, Claude 소제목 푸른 회색,
 * 제거 붉은색)에 쓰지 않는 색이라 띠 테두리·제목·진행 칩에 씀.
 * 칩(바탕색을 깐 버튼 글)은 초점이 가면 엔진이 반전해 그리므로 글자를 밝게, 바탕을 어둡게 둠.
 */
export const COLOR = {
  accent: '#f2b45a',
  // 호박색을 터미널 바탕(#181818) 쪽으로 낮춘 색, 테두리가 제목보다 덜 튀게 함
  border: '#8a6a33',
  name: '#fafafa',
  text: '#e5e5e5',
  task: '#a3a3a3',
  dim: '#737373',
  worker: '#5EE6CF',
  workerBg: '#0E2A2A',
  claude: '#9FB3CC',
  remove: '#ef8383',
  removeBg: '#2E1216',
  chipBg: '#333333',
  goBg: '#3d2f16',
} as const

// 묶음 소제목 색: Claude 몫은 Flightdeck 완료 색(푸른 회색), 나머지는 할 일 글과 같은 회색
export const GROUP_COLOR: Record<Group, string> = { user: COLOR.task, claude: COLOR.claude, earlier: COLOR.task }
