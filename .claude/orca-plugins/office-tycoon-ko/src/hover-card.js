// 마우스 카드 자리: 커서 그림에 가리지 않게 커서 아래, 아래 자리가 모자라면 커서 위

/** 커서 끝에서 카드 왼쪽까지 가로 거리(CSS 픽셀) */
const CURSOR_SIDE = 14
/** 커서 끝에서 카드 위쪽까지 세로 거리(CSS 픽셀), 손가락 모양 커서 그림(약 22px) 아래 */
export const CURSOR_BELOW = 28
/** 커서 위에 놓을 때 카드 아래쪽과 커서 끝 사이 거리(CSS 픽셀) */
export const CURSOR_ABOVE = 8

/**
 * 마우스 카드 왼쪽 위 자리(CSS 픽셀)
 *
 * 커서 아래에 두고, 패널 아래쪽이 모자라면 커서 위로 올림. 위도 모자라면 패널 안에 들어가는 가장 아래 자리.
 * 가로는 커서 오른쪽에 두되 패널 오른쪽 끝을 넘지 않게 당김.
 */
export function hoverCardSpot({ pointerX, pointerY, width, height, viewWidth, viewHeight, margin = 10 }) {
  const x = Math.max(margin, Math.min(viewWidth - width - margin, pointerX + CURSOR_SIDE))
  const below = pointerY + CURSOR_BELOW
  if (below + height <= viewHeight - margin) {
    return { x, y: below }
  }
  const above = pointerY - CURSOR_ABOVE - height
  if (above >= margin) {
    return { x, y: above }
  }
  return { x, y: Math.max(margin, viewHeight - height - margin) }
}
