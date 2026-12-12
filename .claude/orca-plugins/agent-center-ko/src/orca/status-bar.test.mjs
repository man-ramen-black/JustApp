import { test } from 'node:test'
import assert from 'node:assert/strict'
import { summarize } from './status-bar.mjs'

const counts = (overrides) => ({ working: 0, waiting: 0, blocked: 0, done: 0, subs: 0, ...overrides })

test('nothing running is neutral', () => {
  assert.deepEqual(summarize(counts({})), { text: '작업 중 0', tone: 'neutral' })
})

test('subagents count as active', () => {
  assert.deepEqual(summarize(counts({ working: 2, subs: 1 })), { text: '작업 중 3', tone: 'accent' })
})

test('waiting outranks working, and blocked outranks waiting', () => {
  assert.equal(summarize(counts({ working: 1, waiting: 1 })).tone, 'warning')
  assert.deepEqual(summarize(counts({ working: 1, waiting: 2, blocked: 1 })), {
    text: '작업 중 1 · 대기 중 2 · 막힘 1',
    tone: 'danger'
  })
})
