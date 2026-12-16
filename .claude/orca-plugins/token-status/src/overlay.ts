// Hammerspoon 토큰 사용량 오버레이(~/git/token-usage-widget) 여닫기: hs CLI로 위젯이 만든 전역 함수 호출
import { execFile } from 'node:child_process'
import { existsSync } from 'node:fs'

/** 위젯 갱신까지 기다리는 시간(hs 기본 4초는 cswap 조회가 겹치면 모자랄 수 있음) */
const TIMEOUT_SECONDS = 10

/** hs CLI 후보: 앱 번들 안 실행 파일(설치 방식과 무관), Apple Silicon·Intel Homebrew 링크 */
const HS_CANDIDATES = [
  '/Applications/Hammerspoon.app/Contents/Frameworks/hs/hs',
  '/opt/homebrew/bin/hs',
  '/usr/local/bin/hs'
]

/** 위젯 단축키(⌃⌥⌘U)와 같은 토글을 부르고 바뀐 뒤 보이는지 출력 */
export const TOGGLE_LUA = 'tokenUsageWidgetToggle(); return tokenUsageWidget.widget.visible and "shown" or "hidden"'

/** shown·hidden은 토글 뒤 상태, unavailable은 이 PC에 Hammerspoon이 없음(macOS 밖 포함) */
export type OverlayResult = 'shown' | 'hidden' | 'unavailable'

export type Overlay = { toggle(): Promise<OverlayResult> }

/** 이 PC의 hs CLI 경로(macOS가 아니거나 Hammerspoon이 없으면 null) */
export function resolveHs(platform: string = process.platform, exists: (path: string) => boolean = existsSync): string | null {
  return platform === 'darwin' ? (HS_CANDIDATES.find((path) => exists(path)) ?? null) : null
}

/** hs 출력의 마지막 줄을 토글 결과로(위젯이 출력한 다른 줄은 무시) */
export function parseToggleOutput(stdout: string): 'shown' | 'hidden' {
  const last = stdout.trim().split('\n').at(-1)?.trim()
  if (last === 'shown' || last === 'hidden') {
    return last
  }
  throw new Error(`Hammerspoon 응답을 알 수 없음: ${last || '(빈 출력)'}`)
}

function runHs(file: string): Promise<string> {
  return new Promise((resolve, reject) => {
    const child = execFile(file, ['-q', '-t', String(TIMEOUT_SECONDS), '-c', TOGGLE_LUA], { timeout: (TIMEOUT_SECONDS + 5) * 1000 }, (error, stdout, stderr) => {
      if (error) {
        reject(new Error(String(stderr || stdout).trim().split('\n')[0] || error.message.split('\n')[0]))
        return
      }
      resolve(stdout)
    })
    // stdin이 열린 파이프면 hs가 -c 실행 뒤 stdin 명령을 기다리므로 바로 닫음
    child.stdin?.end()
  })
}

export const realOverlay: Overlay = {
  async toggle() {
    const hs = resolveHs()
    return hs ? parseToggleOutput(await runHs(hs)) : 'unavailable'
  }
}
