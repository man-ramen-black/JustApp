// Writes the message a person would likely send next about one step of the plan. Plain
// templates, no model: the text is a starting point to edit, and it is never sent by the plugin.
import type { Step } from './protocol.ts'

/** The step a side track hangs under, when `index` is one. */
function parentOf(steps: readonly Step[], index: number): Step | null {
  for (let i = index - 1; i >= 0; i--) {
    if (steps[i].depth < steps[index].depth) {
      return steps[i]
    }
  }
  return null
}

/** A message that picks the work up at `steps[index]`, given where the plan stands; null when there is no such step. */
export function draftFor(steps: readonly Step[], index: number): string | null {
  const step = steps[index]
  if (!step) {
    return null
  }
  const parent = parentOf(steps, index)
  const where = parent ? ` ("${parent.text}"의 곁가지)` : ''
  if (step.status === 'done') {
    return `완료한 "${step.text}"${where} 단계에서 무엇을 했고 어떻게 확인했는지 짧게 다시 알려 주세요.`
  }
  if (step.status === 'current') {
    return `진행 중인 "${step.text}"${where} 단계를 이어서 진행해 주세요.\n먼저 이 단계가 어디까지 됐는지 한두 문장으로 말한 뒤 계속해 주세요.`
  }
  // The innermost step in progress is the one the agent is actually on.
  const current = [...steps].reverse().find((other) => other.status === 'current')
  const handover = current ? `\n넘어가기 전에 "${current.text}" 단계가 어디까지 됐는지 한 문장으로 말해 주세요.` : ''
  return `"${step.text}"${where} 단계로 넘어가 주세요.${handover}`
}
