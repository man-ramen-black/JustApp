import assert from 'node:assert/strict'
import { test } from 'node:test'
import { josa } from './korean.mjs'

test('워커 쪽 조사 선택도 화면 쪽과 같은 결과', () => {
  // Given/When/Then: 받침 유무와 ㄹ 받침의 으로/로
  assert.equal(josa('드래곤', '이/가'), '드래곤이')
  assert.equal(josa('슬라임', '과/와'), '슬라임과')
  assert.equal(josa('해골', '으로/로'), '해골로')
  assert.equal(josa('늑대인간', '은/는'), '늑대인간은')
  assert.equal(josa('고블린 무리', '을/를'), '고블린 무리를')
})
