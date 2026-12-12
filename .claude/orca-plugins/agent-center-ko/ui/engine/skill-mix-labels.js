// The wording of where a world's split between work skills comes from, under the Skills tab's
// work skills, and of the "Rebalance work skills" setting with its before and after.
import { skillLabel } from './labels.js'

/** The line under the work skills, by where the split comes from (skillSplit.from). */
const SPLIT_FROM = {
  tools: '에이전트들이 쓴 도구로 나눕니다.',
  activity: '토큰을 셀 당시 각 에이전트가 하던 일로 나눕니다.',
  none: null
}

/** What the time no tool explains follows, by the world's mix (skillSplit.mix). */
const MIX_FOLLOWED = {
  observed: '다른 에이전트들이 쓰는 것으로 확인된 도구',
  default: '코딩 작업의 기본 배합'
}

/**
 * The line that says where a world's split between work skills comes from now, or null when
 * there is nothing to say yet.
 *
 * @param {{ from?: string, mix?: string } | undefined} skillSplit
 * @returns {string | null}
 */
export function splitSourceLine(skillSplit) {
  const from = skillSplit?.from
  if (!from) return null
  if (Object.hasOwn(SPLIT_FROM, from)) return SPLIT_FROM[from]
  const followed = MIX_FOLLOWED[skillSplit.mix] ?? MIX_FOLLOWED.default
  return from === 'mix'
    ? `추정 배합: 이 에이전트들은 도구가 보이지 않아 시간을 ${followed}에 맞춰 나눕니다.`
    : `추정 배합: 일부 에이전트는 도구가 보이지 않아 시간을 ${followed}에 맞춰 나눕니다.`
}

/**
 * "비전 52 → 16, 단조 4 → 15, …" for the skills a rebalance changes, or null when it changes none.
 *
 * @param {{ skillId: string, from: number, to: number }[] | undefined} preview
 * @returns {string | null}
 */
export function rebalanceChanges(preview) {
  const changed = (preview ?? []).filter((entry) => entry.from !== entry.to)
  if (!changed.length) return null
  return changed.map((entry) => `${skillLabel(entry.skillId)} ${entry.from} → ${entry.to}`).join(', ')
}

export const REBALANCE = {
  title: '작업 기술 재분배',
  note: '이 세계의 작업 기술 경험치를 지금 에이전트들의 시간이 따르는 배합대로 다시 나눕니다. 한쪽으로 ' +
    '치우친 세계를 위한 기능이며, 세계 레벨은 그대로입니다.',
  world: '재분배할 세계',
  nothing: '작업 기술이 이미 배합을 따르고 있어 재분배해도 바뀌는 것이 없습니다.',
  question: (worldId, changes) => `"${worldId}"의 작업 기술을 재분배할까요? ${changes}. ` +
    '세계 레벨은 그대로이고, 그 레벨이 담을 수 있는 것보다 많은 경험치는 사라지며, 별은 그대로 ' +
    '남습니다. 되돌릴 수 없습니다.',
  confirm: (worldId) => `${worldId} 재분배`,
  mix: { observed: '배합: 에이전트들이 쓰는 것으로 확인된 도구.', default: '배합: 코딩 작업의 기본값.' }
}
