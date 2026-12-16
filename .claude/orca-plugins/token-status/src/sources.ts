// 토큰 현황 원본 조회: Claude는 `cswap list --json`, Codex는 home-agent ai-limits.mjs의 readCodexLimits
import { execFile } from 'node:child_process'
import { existsSync } from 'node:fs'
import { homedir } from 'node:os'
import { basename, delimiter, join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { cswapWindows, type CodexLimits, type WindowInput } from './limits'
import type { SourceError } from './protocol'

const TIMEOUT_MS = 30_000

export type SourceSettings = { cswapPath: string; codexLimitsModule: string }

export type Sources = {
  readClaude(settings: SourceSettings): Promise<{ windows: WindowInput[]; errors: SourceError[] }>
  /** Codex 한도 조회 모듈이 없는 PC(Codex를 쓰지 않음)는 null */
  readCodex(settings: SourceSettings): Promise<CodexLimits | null>
}

/** `~/…`를 홈 폴더 기준 경로로 */
export function expandHome(path: string): string {
  return path === '~' || path.startsWith('~/') || path.startsWith('~\\') ? join(homedir(), path.slice(1)) : path
}

/** cswap 실행 파일(설정값, 없으면 ~/.local/bin/cswap.exe, 그것도 없으면 PATH의 cswap) */
export function resolveCswap(setting: string, exists: (path: string) => boolean = existsSync): string {
  if (setting.trim()) {
    return expandHome(setting.trim())
  }
  const local = join(homedir(), '.local', 'bin', process.platform === 'win32' ? 'cswap.exe' : 'cswap')
  return exists(local) ? local : 'cswap'
}

/**
 * Codex app-server를 띄울 node 실행 파일
 *
 * readCodexLimits의 기본값 process.execPath는 플러그인 워커 안에서 Orca 실행 파일일 수 있어
 * (그대로 넘기면 codex.js 대신 Orca가 뜸) 이름이 node인 실행 파일만 쓰고, 아니면 PATH에서 찾음.
 */
export function resolveNode(
  execPath: string = process.execPath,
  pathValue: string = process.env.PATH ?? '',
  exists: (path: string) => boolean = existsSync
): string | null {
  const name = process.platform === 'win32' ? 'node.exe' : 'node'
  if (basename(execPath).toLowerCase() === name) {
    return execPath
  }
  for (const folder of pathValue.split(delimiter)) {
    const candidate = folder && join(folder, name)
    if (candidate && exists(candidate)) {
      return candidate
    }
  }
  return null
}

function runCswap(file: string): Promise<string> {
  return new Promise((resolve, reject) => {
    execFile(file, ['list', '--json'], { timeout: TIMEOUT_MS, windowsHide: true, maxBuffer: 4 * 1024 * 1024 }, (error, stdout) => {
      if (error) {
        reject(new Error((error as Error & { code?: string }).code === 'ENOENT' ? `cswap 실행 파일 없음: ${file}` : error.message.split('\n')[0]))
        return
      }
      resolve(stdout)
    })
  })
}

type AiLimitsModule = {
  readCodexLimits(options: { file: string; args: string[] }): Promise<CodexLimits>
}
type CodexExecModule = { codexEntry: string }

export const realSources: Sources = {
  async readClaude(settings) {
    return cswapWindows(JSON.parse(await runCswap(resolveCswap(settings.cswapPath))))
  },
  async readCodex(settings) {
    // 모듈이 없으면 이 PC는 Codex를 쓰지 않는 것으로 보고 조회 실패 대신 Codex를 통째로 뺌
    const modulePath = expandHome(settings.codexLimitsModule.trim())
    if (!modulePath || !existsSync(modulePath)) {
      return null
    }
    const node = resolveNode()
    if (!node) {
      throw new Error('node 실행 파일을 PATH에서 찾지 못함')
    }
    const limits = (await import(pathToFileURL(modulePath).href)) as AiLimitsModule
    // codexEntry는 ai-limits.mjs가 기본 인자로 쓰는 값과 같은 모듈에서 읽음
    const exec = (await import(pathToFileURL(join(modulePath, '..', '..', 'codex-exec.mjs')).href)) as CodexExecModule
    return limits.readCodexLimits({ file: node, args: [exec.codexEntry, 'app-server'] })
  }
}
