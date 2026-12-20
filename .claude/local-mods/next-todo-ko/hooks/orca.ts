import type { EngineInterface } from 'claude-code'

import type { WorkerTab } from '../types'

type OrcaReply = {
  ok?: boolean
  result?: { terminal?: { connected?: boolean; title?: string } }
  error?: { code?: string }
}

/**
 * orca CLI를 JSON으로 실행
 *
 * 실행 파일은 Orca가 알려 주면(ORCA_CLI_COMMAND) 그 경로, 아니면 PATH의 orca.
 * 닫힌 핸들 조회는 종료 코드 1과 함께 오류 JSON을 stdout에 내므로 종료 코드와 상관없이 읽음.
 */
async function orcaJson($: EngineInterface, args: string[]): Promise<OrcaReply> {
  const command = (await $.env.get('ORCA_CLI_COMMAND').catch(() => undefined)) || 'orca'
  const ran = await $.process.run([command, ...args, '--json'], { timeoutMs: 15_000 })
  return JSON.parse(ran.stdout) as OrcaReply
}

/**
 * 워커 탭 상태 한 번 읽기
 *
 * orca 명령이 없거나 15초 안에 끝나지 않거나, 답을 읽을 수 없거나 닫힌 핸들이 아닌 오류를 답하면 unknown(띠는 탭 상태 글만 빼고 버튼은 그대로 둠).
 * 열린 탭이면 탭 제목도 읽어 띠의 워커 줄에 씀.
 * 닫힌 탭의 제목은 쓰지 않음(기록이 남은 닫힌 탭은 terminal rename 전 Orca가 붙인 `worker-task_…` 이름을 답함).
 */
export async function showWorker($: EngineInterface, handle: string): Promise<WorkerTab> {
  try {
    const reply = await orcaJson($, ['terminal', 'show', '--terminal', handle])
    const terminal = reply.ok ? reply.result?.terminal : undefined
    if (terminal) {
      if (terminal.connected === false) return { handle, state: 'closed' }
      return { handle, state: 'open', ...(terminal.title ? { title: terminal.title } : {}) }
    }
    return { handle, state: reply.error?.code === 'terminal_handle_stale' ? 'closed' : 'unknown' }
  } catch {
    return { handle, state: 'unknown' }
  }
}

/**
 * 워커 탭으로 옮겨 가기
 *
 * Orca 도움말은 사용자가 요청한 경우에만 탭을 옮기라고 함. 사용자가 누른 [워커 탭 열기]·`/next <번호> 탭`에서만 부름.
 */
export async function switchToWorker($: EngineInterface, handle: string): Promise<boolean> {
  try {
    return (await orcaJson($, ['terminal', 'switch', '--terminal', handle])).ok === true
  } catch {
    return false
  }
}
