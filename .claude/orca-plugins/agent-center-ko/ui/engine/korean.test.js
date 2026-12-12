import assert from 'node:assert/strict'
import { test } from 'node:test'
import { josa } from './korean.js'

test('조사를 앞말의 받침에 맞춰 붙임', () => {
  // Given/When/Then: 한글, 숫자, 영문 끝 글자별 받침 판정
  assert.equal(josa('고블린', '을/를'), '고블린을')
  assert.equal(josa('오크', '을/를'), '오크를')
  assert.equal(josa('트롤', '으로/로'), '트롤로')
  assert.equal(josa('광석', '으로/로'), '광석으로')
  assert.equal(josa('3', '이/가'), '3이')
  assert.equal(josa('2', '이/가'), '2가')
  assert.equal(josa('Orca', '은/는'), 'Orca는')
  assert.equal(josa('PR', '과/와'), 'PR과')
  assert.equal(josa('Oathbreaker', '을/를'), 'Oathbreaker를')
  assert.equal(josa('Cart drawer', '과/와'), 'Cart drawer와')
  assert.equal(josa('HTML', '으로/로'), 'HTML로')
  assert.equal(josa('Rimeheart', '을/를'), 'Rimeheart를')
  assert.equal(josa('(전설)', '이/가'), '(전설)이')
})
