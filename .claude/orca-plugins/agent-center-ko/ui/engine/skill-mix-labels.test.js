import assert from 'node:assert/strict'
import { test } from 'node:test'
import { rebalanceChanges, splitSourceLine } from './skill-mix-labels.js'

test('a split explained by tools says so', () => {
  assert.equal(splitSourceLine({ from: 'tools', mix: 'observed' }), '에이전트들이 쓴 도구로 나눕니다.')
})

test('a split partly estimated names what the unknown time follows', () => {
  assert.match(splitSourceLine({ from: 'mixed', mix: 'default' }), /일부 에이전트는.*코딩 작업의 기본 배합/)
  assert.match(splitSourceLine({ from: 'mix', mix: 'observed' }), /이 에이전트들은.*다른 에이전트들이 쓰는 것으로 확인된 도구/)
})

test('nothing is said before any work was seen', () => {
  assert.equal(splitSourceLine({ from: 'none', mix: 'default' }), null)
  assert.equal(splitSourceLine(undefined), null)
})

test('a rebalance preview lists only the skills that move', () => {
  const preview = [{ skillId: 'arcana', from: 52, to: 16 }, { skillId: 'forge', from: 15, to: 15 },
    { skillId: 'command', from: 1, to: 10 }]
  assert.equal(rebalanceChanges(preview), '비전 52 → 16, 지휘 1 → 10')
  assert.equal(rebalanceChanges([{ skillId: 'forge', from: 3, to: 3 }]), null)
})
