import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { test } from 'node:test'
import { findCli, subagentsOf } from './cli.mjs'

test('the subagents a snapshot lists on their agent keep only what the room needs', () => {
  const listed = [
    { id: 'sub-1', state: 'working', startedAt: 1_000, agentType: 'claude', description: 'Survey the parser', extra: 'x' },
    { id: 7, state: 'done', startedAt: 'soon', description: '' },
    { state: 'working' },
    null
  ]
  assert.deepEqual(subagentsOf(listed), [
    { id: 'sub-1', state: 'working', startedAt: 1_000, description: 'Survey the parser' },
    { id: '7', state: 'done', startedAt: null, description: null }
  ])
})

test('an agent from an older Orca lists no subagents', () => {
  assert.deepEqual(subagentsOf(undefined), [])
  assert.deepEqual(subagentsOf('many'), [])
})

test('Windows에서는 설치 폴더의 resources/bin/orca.exe를 CLI로 찾음', () => {
  // Given: Windows 설치 폴더처럼 Orca.exe 옆 resources/bin에 orca.exe만 있는 폴더
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'agent-center-cli-'))
  const bin = path.join(root, 'resources', 'bin')
  fs.mkdirSync(bin, { recursive: true })
  fs.writeFileSync(path.join(bin, 'orca.exe'), '')
  fs.chmodSync(path.join(bin, 'orca.exe'), 0o755)
  try {
    // When: 워커 실행 파일이 그 폴더의 Orca.exe일 때 CLI를 찾으면
    const found = findCli(path.join(root, 'Orca.exe'), 'win32')
    // Then: 확장자 있는 orca.exe 경로를 돌려줌
    assert.equal(found, path.join(bin, 'orca.exe'))
  } finally {
    fs.rmSync(root, { recursive: true, force: true })
  }
})
