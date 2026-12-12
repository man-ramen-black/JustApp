// `orca plugin test .` runs this in Node with the same runtime and checks Orca uses.
import { assert, mockHost, mount, test } from 'orca/testing'
import * as panel from './panel'
import type { WrapUpSnapshot } from './protocol'

const SESSION = 'aaaaaaaa-1111-2222-3333-444444444444'

function snapshot(over: Partial<WrapUpSnapshot> = {}): WrapUpSnapshot {
  return {
    items: [
      {
        sessionId: SESSION,
        agent: 'codex',
        title: '修一个 bug',
        workspace: 'main',
        workspaceId: null,
        terminalId: null,
        repoPath: null,
        worktreeId: 'folder:370315df-6196-43f8-9849-f6a7761ea13d',
        signal: 'done',
        outcome: null,
        reply: '改好了，测试通过。',
        replyTruncated: false,
        replyFull: null,
        at: 1_000,
        kind: 'chat',
        queuedDraft: null
      }
    ],
    archived: [],
    settings: { notify: true, previewChars: 700, hiddenWorkspaces: [], ignoreExisting: true, popup: true },
    error: null,
    refreshedAt: 2_000,
    ...over
  }
}

test('a card shows the tail of the reply and sends a follow-up', async () => {
  let current = snapshot()
  const sent: { sessionId: string; text: string }[] = []
  const host = mockHost({
    capabilities: ['storage:own', 'agent:read', 'notifications:show', 'settings:own'],
    requests: {
      'wrapup.list': () => current,
      'wrapup.reply': ({ sessionId, text }) => {
        sent.push({ sessionId, text })
        current = snapshot({ items: [] })
        return { ok: true, message: '보냈으며 답변을 기다립니다.' }
      }
    }
  })
  const view = await mount(panel, { host })
  assert.ok(view.find({ text: '改好了，测试通过。' }))
  assert.ok(view.find({ text: '修一个 bug' }))

  await view.type({ label: '이어 보낼 내용' }, '再做一次')
  await view.press({ text: '이어 보내기' })

  assert.deepEqual(sent, [{ sessionId: SESSION, text: '再做一次' }])
  assert.ok(view.find({ text: '보냈으며 답변을 기다립니다.' }))
  assert.deepEqual(view.errors, [])
  assert.deepEqual(view.refusals, [])
  await view.unmount()
})

test('归档 takes the card out through the worker', async () => {
  let current = snapshot()
  const archived: string[] = []
  const host = mockHost({
    capabilities: ['storage:own', 'agent:read', 'notifications:show', 'settings:own'],
    requests: {
      'wrapup.list': () => current,
      'wrapup.archive': ({ sessionId }) => {
        archived.push(sessionId)
        current = snapshot({ items: [], archived: snapshot().items })
        return { ok: true, message: '보관했으며 다시 알리지 않습니다.' }
      }
    }
  })
  const view = await mount(panel, { host })
  await view.press({ text: '보관' })
  assert.deepEqual(archived, [SESSION])
  assert.ok(view.find({ text: '보관했으며 다시 알리지 않습니다.' }))
  assert.deepEqual(view.errors, [])
  await view.unmount()
})

test('an empty queue explains what will appear here', async () => {
  const host = mockHost({
    capabilities: ['storage:own', 'agent:read', 'notifications:show', 'settings:own'],
    requests: { 'wrapup.list': () => snapshot({ items: [] }) }
  })
  const view = await mount(panel, { host })
  assert.ok(view.find({ text: '처리할 세션이 없습니다.' }))
  await view.unmount()
})

test('a long reply loads its full text on demand', async () => {
  let current = snapshot({
    items: [{ ...snapshot().items[0], replyTruncated: true }]
  })
  const host = mockHost({
    capabilities: ['storage:own', 'agent:read', 'notifications:show', 'settings:own'],
    requests: {
      'wrapup.list': () => current,
      'wrapup.replyDetail': () => ({ text: '整段完整回复', error: null })
    }
  })
  const view = await mount(panel, { host })
  await view.press({ text: '전체 불러오기' })
  assert.ok(view.find({ text: '整段完整回复' }))
  assert.deepEqual(view.errors, [])
  await view.unmount()
})
