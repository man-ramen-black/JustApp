// cswap·node 실행 파일과 설정 경로 해석
import { assert, test } from 'orca/testing'
import { homedir } from 'node:os'
import { delimiter, join } from 'node:path'
import { expandHome, resolveCswap, resolveNode } from './sources'

const NODE = process.platform === 'win32' ? 'node.exe' : 'node'

test('~로 시작하는 설정 경로는 홈 폴더 기준', () => {
  assert.equal(expandHome('~/home-agent/briefing/ai-limits.mjs'), join(homedir(), 'home-agent/briefing/ai-limits.mjs'))
  assert.equal(expandHome('D:/tools/ai-limits.mjs'), 'D:/tools/ai-limits.mjs')
})

test('cswap은 설정값, 없으면 ~/.local/bin, 그것도 없으면 PATH 이름', () => {
  assert.equal(resolveCswap(' D:/bin/cswap.exe '), 'D:/bin/cswap.exe')
  const local = join(homedir(), '.local', 'bin', process.platform === 'win32' ? 'cswap.exe' : 'cswap')
  assert.equal(resolveCswap('', (path) => path === local), local)
  assert.equal(resolveCswap('', () => false), 'cswap')
})

test('워커 실행 파일이 node면 그대로, Orca 실행 파일이면 PATH에서 node를 찾음', () => {
  // 드라이브 문자(C:)는 macOS PATH 구분자(:)와 겹쳐 쪼개지므로 드라이브 없는 경로로 확인
  const own = join('/node', NODE)
  assert.equal(resolveNode(own, '', () => false), own)
  const found = join('/Program Files/nodejs', NODE)
  const pathValue = ['/missing', '/Program Files/nodejs'].join(delimiter)
  assert.equal(resolveNode('/Orca/Orca.exe', pathValue, (path) => path === found), found)
  assert.equal(resolveNode('/Orca/Orca.exe', pathValue, () => false), null)
})
