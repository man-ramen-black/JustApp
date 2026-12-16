// hs CLI 경로 해석과 토글 결과 읽기
import { assert, test } from 'orca/testing'
import { parseToggleOutput, resolveHs } from './overlay'

test('hs는 macOS에서 앱 번들 안 실행 파일을 먼저, 없으면 Homebrew 링크, macOS 밖이면 null', () => {
  const bundled = '/Applications/Hammerspoon.app/Contents/Frameworks/hs/hs'
  assert.equal(resolveHs('darwin', () => true), bundled)
  assert.equal(resolveHs('darwin', (path) => path === '/usr/local/bin/hs'), '/usr/local/bin/hs')
  assert.equal(resolveHs('darwin', () => false), null)
  assert.equal(resolveHs('win32', () => true), null)
})

test('hs 출력의 마지막 줄을 토글 결과로 읽고 알 수 없는 출력은 예외', () => {
  assert.equal(parseToggleOutput('shown\n'), 'shown')
  assert.equal(parseToggleOutput('token-usage-widget 갱신 실패: x\nhidden'), 'hidden')
  assert.throws(() => parseToggleOutput(''), /빈 출력/)
  assert.throws(() => parseToggleOutput('nil'), /nil/)
})
