import assert from 'node:assert/strict'
import { test } from 'node:test'
import { displayText, firstLineText } from './display-text.mjs'

test('a plain title is kept as it is', () => {
  assert.equal(displayText('Fix checkout rounding', 80), 'Fix checkout rounding')
})

test('a long title is cut to the limit, with an ellipsis', () => {
  const text = displayText('x'.repeat(5000), 60)
  assert.equal([...text].length, 60)
  assert.ok(text.endsWith('…'))
})

test('control characters, bidi overrides and runs of whitespace are taken out', () => {
  assert.equal(displayText('Release\u202E notes\n\tdraft\u0007', 80), 'Release notes draft')
})

test('an emoji sequence keeps its joiner', () => {
  assert.equal(displayText('Ship it 🧑\u200D💻', 80), 'Ship it 🧑\u200D💻')
})

test('emoji are counted and cut as whole characters', () => {
  assert.equal(displayText('🚀🚀🚀🚀', 3), '🚀🚀…')
})

test('anything that is not text, or is empty once cleaned, gives null', () => {
  assert.equal(displayText(42, 80), null)
  assert.equal(displayText(' \u200B ', 80), null)
})

test('the first line of a longer text is kept, after any blank lines before it', () => {
  assert.equal(firstLineText('\n\n  PR을 올렸습니다.  \r\n\n- 변경 1\n- 변경 2', 120), 'PR을 올렸습니다.')
  assert.equal(firstLineText('첫 줄\r둘째 줄', 120), '첫 줄')
})

test('a first line is cleaned and cut like any label', () => {
  const line = firstLineText(`${'가'.repeat(200)}\n둘째 줄`, 120)
  assert.equal([...line].length, 120)
  assert.ok(line.endsWith('…'))
  assert.equal(firstLineText('탭\t문자와\u202E 방향 제어', 120), '탭 문자와 방향 제어')
})

test('a text with no first line to show gives null', () => {
  assert.equal(firstLineText(' \n \n', 120), null)
  assert.equal(firstLineText(undefined, 120), null)
})
