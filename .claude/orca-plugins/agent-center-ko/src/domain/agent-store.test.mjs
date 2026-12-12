import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createAgentStore, mostUrgentState } from './agent-store.mjs'

const WORKSPACES = [
  { id: 'w-base', kind: 'worktree', name: 'main', path: '/p/base', branch: 'main', hostId: 'local' },
  { id: 'w-api', kind: 'worktree', name: 'dev', path: '/p/base/api', branch: 'dev', hostId: 'local' },
  { id: 'w-feature', kind: 'worktree', name: 'feature', path: '/p/base/worktrees/feature', branch: 'feature', hostId: 'local' },
  { id: 'w-front', kind: 'worktree', name: 'main', path: '/p/front', branch: 'main', hostId: 'build-box' },
  { id: 'w-basement', kind: 'worktree', name: 'main', path: '/p/basement', branch: 'main', hostId: 'local' }
]

function setup() {
  let clock = 1_000
  const store = createAgentStore({ now: () => clock, sleepMs: 60_000 })
  store.setWorkspaces(WORKSPACES)
  return { store, tick: (ms) => (clock += ms) }
}

test('groups agents into the room of the outermost workspace', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', terminalId: 't1', state: 'working', receivedAt: 1 })
  store.status({ workspaceId: 'w-feature', paneKey: 'p2', terminalId: 't2', state: 'waiting', receivedAt: 1 })
  store.status({ workspaceId: 'w-front', paneKey: 'p3', terminalId: 't3', state: 'blocked', receivedAt: 1 })
  const { rooms, counts } = store.snapshot()
  // Occupied rooms come first; the empty one shows last.
  assert.deepEqual(rooms.map((room) => [room.name, room.agents.length]), [['base', 2], ['front', 1], ['basement', 0]])
  assert.equal(rooms[1].host, 'build-box')
  assert.deepEqual(rooms[0].agents.map((agent) => [agent.name, agent.activity]), [['api', 'think'], ['feature', 'wait']])
  assert.equal(rooms[1].agents[0].activity, 'blocked')
  assert.deepEqual(counts, { working: 1, waiting: 1, blocked: 1, done: 0, subs: 0 })
})

test('the tool in use becomes the agent activity', () => {
  const { store } = setup()
  store.toolBefore({ agent: 'claude', workspaceId: 'w-front', terminalId: 't3', tool: 'Edit', input: {}, callId: 'c1' })
  const agent = store.snapshot().rooms[0].agents[0]
  assert.equal(agent.activity, 'write')
  assert.equal(agent.kind, 'claude')
  assert.equal(agent.name, 'front')
})

test('subagents come and go with the Agent tool', () => {
  const { store } = setup()
  const ref = { agent: 'claude', workspaceId: 'w-front', terminalId: 't3' }
  store.toolBefore({ ...ref, tool: 'Agent', input: { subagent_type: 'Explore' }, callId: 'a1' })
  store.toolBefore({ ...ref, tool: 'Grep', input: {}, callId: 'g1' })
  let agents = store.snapshot().rooms[0].agents
  assert.equal(agents.length, 2)
  assert.equal(agents[0].activity, 'delegate')
  assert.deepEqual([agents[1].name, agents[1].activity, agents[1].parentId], ['Explore', 'read', 't3'])
  assert.equal(store.snapshot().counts.subs, 1)

  store.toolAfter({ ...ref, tool: 'Agent', input: {}, callId: 'a1' })
  agents = store.snapshot().rooms[0].agents
  assert.equal(agents.length, 1)
  assert.equal(agents[0].activity, 'think')
})

test('a status that arrives with only a paneKey is joined to its terminal later', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-front', paneKey: 'p3', state: 'working', receivedAt: 1 })
  store.status({ workspaceId: 'w-front', paneKey: 'p3', terminalId: 't3', state: 'waiting', receivedAt: 2 })
  const agents = store.snapshot().rooms[0].agents
  assert.equal(agents.length, 1)
  assert.equal(agents[0].id, 'p3')
})

test('a finished agent sleeps and leaves after the limit', () => {
  const { store, tick } = setup()
  store.status({ workspaceId: 'w-front', paneKey: 'p3', terminalId: 't3', state: 'done', unread: false, receivedAt: 1_000 })
  assert.equal(store.snapshot().rooms[0].agents[0].activity, 'sleep')
  tick(30_000)
  assert.equal(store.prune(), false)
  tick(40_000)
  assert.equal(store.prune(), true)
  assert.equal(store.snapshot().rooms.flatMap((room) => room.agents).length, 0)
})

test('a folder with a similar name does not join another room', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-basement', paneKey: 'p9', terminalId: 't9', state: 'working', receivedAt: 1 })
  const occupied = store.snapshot().rooms.filter((room) => room.agents.length > 0)
  assert.deepEqual(occupied.map((room) => room.name), ['basement'])
})

test('the CLI snapshot brings in what was already running and removes what closed', () => {
  const { store, tick } = setup()
  const rows = [
    {
      workspaceId: 'w-api',
      agents: [
        { paneKey: 'p1', parentPaneKey: null, state: 'working', agentType: 'claude', toolName: 'Bash', stateStartedAt: 500 },
        { paneKey: 'p1-sub', parentPaneKey: 'p1', state: 'working', displayName: 'reviewer', toolName: 'Read' },
        { paneKey: 'p2', parentPaneKey: null, state: 'done', agentType: 'codex', mainAgent: { state: 'done', stateStartedAt: 1 } },
        { paneKey: 'p-dead', parentPaneKey: null, state: 'done', hasLivePty: false }
      ]
    }
  ]
  store.sync('local', rows)
  let agents = store.snapshot().rooms[0].agents
  assert.deepEqual(
    agents.map((agent) => [agent.id, agent.kind, agent.activity, agent.parentId]),
    [['p1', 'claude', 'run', null], ['p1-sub', 'claude', 'read', 'p1'], ['p2', 'codex', 'sleep', null]]
  )

  // A later event for the same pane updates the same agent without duplicating it.
  store.status({ workspaceId: 'w-api', paneKey: 'p1', terminalId: 't1', state: 'waiting', receivedAt: 2_000 })
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', terminalId: 't1', tool: 'Edit', input: {} })
  agents = store.snapshot().rooms[0].agents
  assert.equal(agents.filter((agent) => agent.parentId === null).length, 2)

  // One snapshot without it is not enough: a busy agent can be missed once.
  const withoutP1 = [{ workspaceId: 'w-api', agents: [rows[0].agents[2]] }]
  tick(20_000)
  store.sync('local', withoutP1)
  assert.deepEqual(store.snapshot().rooms[0].agents.filter((agent) => !agent.parentId).map((agent) => agent.id), ['p1', 'p2'])
  tick(20_000)
  store.sync('local', withoutP1)
  assert.deepEqual(store.snapshot().rooms[0].agents.map((agent) => agent.id), ['p2'])
})

test('worktrees of the same repository share a room, and empty rooms show up', () => {
  const store = createAgentStore()
  store.setWorkspaces([
    { id: 'a', repoId: 'r1', path: '/p/kitchen', hostId: 'build-box' },
    { id: 'b', repoId: 'r1', path: '/elsewhere/worktrees/task', hostId: 'build-box' },
    { id: 'c', repoId: 'r2', path: '/p/other', hostId: 'build-box' }
  ])
  assert.deepEqual(store.snapshot().rooms.map((room) => [room.name, room.agents.length]), [['kitchen', 0], ['other', 0]])
})

const occupied = (store) => store.snapshot().rooms.filter((room) => room.agents.length > 0)
const agentsOf = (store) => occupied(store).flatMap((room) => room.agents)

test('an agent that keeps sending events is not removed by snapshots that miss it', () => {
  const { store, tick } = setup()
  const ref = { agent: 'claude', workspaceId: 'w-api', paneKey: 'p1', terminalId: 't1' }
  store.status({ ...ref, state: 'working', receivedAt: 1_000 })
  for (let round = 0; round < 4; round++) {
    tick(15_000)
    store.toolBefore({ ...ref, tool: 'Edit', input: {} })
    tick(1_000)
    store.sync('local', [{ workspaceId: 'w-api', agents: [] }])
  }
  assert.deepEqual(agentsOf(store).map((agent) => [agent.id, agent.activity]), [['p1', 'write']])
})

test('a tool event that only names the terminal joins the agent the snapshot knows by its pane', () => {
  const { store } = setup()
  const rows = [
    {
      workspaceId: 'w-api',
      agents: [
        { paneKey: 'p1', parentPaneKey: null, state: 'done', agentType: 'claude', stateStartedAt: 100 },
        { paneKey: 'p2', parentPaneKey: null, state: 'done', agentType: 'claude', stateStartedAt: 100 }
      ]
    }
  ]
  store.sync('local', rows)
  store.linkTerminals([{ terminalId: 't1', paneKey: 'p1' }])
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', terminalId: 't1', tool: 'Bash', input: {} })
  assert.deepEqual(
    agentsOf(store).map((agent) => [agent.id, agent.activity]),
    [['p1', 'run'], ['p2', 'sleep']]
  )
})

test('an agent first seen under its terminal is folded into its pane once the link is known', () => {
  const { store } = setup()
  const rows = [
    {
      workspaceId: 'w-api',
      agents: [
        { paneKey: 'p1', parentPaneKey: null, state: 'done', agentType: 'claude', stateStartedAt: 100 },
        { paneKey: 'p2', parentPaneKey: null, state: 'done', agentType: 'claude', stateStartedAt: 100 }
      ]
    }
  ]
  store.sync('local', rows)
  // Two agents share the workspace, so the terminal cannot be matched yet.
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', terminalId: 't1', tool: 'Edit', input: {} })
  assert.equal(agentsOf(store).length, 3)
  store.linkTerminals([{ terminalId: 't1', paneKey: 'p1' }])
  assert.deepEqual(
    agentsOf(store).map((agent) => [agent.id, agent.state, agent.activity]),
    [['p1', 'working', 'write'], ['p2', 'done', 'sleep']]
  )
})

test('with a single agent in the workspace, a terminal-only event is taken to be about it', () => {
  const { store } = setup()
  store.sync('local', [
    { workspaceId: 'w-api', agents: [{ paneKey: 'p1', parentPaneKey: null, state: 'done', agentType: 'claude', stateStartedAt: 100 }] }
  ])
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', terminalId: 't1', tool: 'Read', input: {} })
  assert.deepEqual(agentsOf(store).map((agent) => [agent.id, agent.activity]), [['p1', 'read']])
})

test('an event naming a workspace the snapshot does not know leaves the agent in its room', () => {
  const { store } = setup()
  store.sync('build-box', [
    { workspaceId: 'w-front', agents: [{ paneKey: 'p3', parentPaneKey: null, state: 'done', agentType: 'claude', stateStartedAt: 100 }] }
  ])
  store.status({ workspaceId: 'some-other-form-of-id', paneKey: 'p3', state: 'working', receivedAt: 2_000 })
  assert.deepEqual(occupied(store).map((room) => [room.name, room.agents[0].state]), [['front', 'working']])
})

test('a snapshot that is older than the last event does not undo the event', () => {
  const { store, tick } = setup()
  const agent = { paneKey: 'p1', parentPaneKey: null, state: 'working', agentType: 'claude', stateStartedAt: 500 }
  store.sync('local', [{ workspaceId: 'w-api', agents: [agent] }])
  tick(5_000)
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'waiting', receivedAt: 6_000 })
  // The snapshot was read before the agent started waiting.
  store.sync('local', [{ workspaceId: 'w-api', agents: [agent] }])
  assert.equal(agentsOf(store)[0].activity, 'wait')
})

test('a finished agent on no known host ages out even while snapshots cover the others', () => {
  const { store, tick } = setup()
  store.status({ workspaceId: null, paneKey: 'lost', state: 'done', receivedAt: 1_000 })
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', receivedAt: 1_000 })
  tick(120_000)
  assert.equal(store.prune({ everyHost: false }), true)
  assert.deepEqual(agentsOf(store).map((agent) => agent.id), ['p1'])
})

test('the state that needs the person most wins', () => {
  assert.equal(mostUrgentState('working', 'blocked'), 'blocked')
  assert.equal(mostUrgentState('waiting', 'working'), 'waiting')
  assert.equal(mostUrgentState('done', 'working'), 'working')
  assert.equal(mostUrgentState('done', undefined, 'interrupted'), 'done')
  assert.equal(mostUrgentState(undefined, null), undefined)
})

test('a pane blocked on an approval shows as blocked even while its main agent is working', () => {
  const { store } = setup()
  store.status({
    workspaceId: 'w-api',
    paneKey: 'p1',
    state: 'blocked',
    mainAgent: { state: 'working', stateStartedAt: 500 },
    receivedAt: 2_000
  })
  assert.equal(agentsOf(store)[0].activity, 'blocked')
  assert.equal(store.snapshot().counts.blocked, 1)
})

test('a snapshot that reports a waiting pane shows the agent waiting', () => {
  const { store } = setup()
  store.sync('local', [
    {
      workspaceId: 'w-api',
      agents: [
        { paneKey: 'p1', parentPaneKey: null, state: 'waiting', agentType: 'claude', mainAgent: { state: 'working', stateStartedAt: 100 }, stateStartedAt: 900 }
      ]
    }
  ])
  assert.equal(agentsOf(store)[0].activity, 'wait')
})

test('an agent leads to the terminal it runs in, and a subagent to its parent\'s', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-front', paneKey: 'p1', terminalId: 't1', state: 'working', receivedAt: 1 })
  store.toolBefore({ workspaceId: 'w-front', paneKey: 'p1', tool: 'Agent', input: { subagent_type: 'Explore' }, callId: 'c1' })
  const helper = store.snapshot().rooms.flatMap((room) => room.agents).find((agent) => agent.parentId === 'p1')

  assert.deepEqual(store.terminalOf('p1'), { terminalId: 't1', hostId: 'build-box' })
  assert.deepEqual(store.terminalOf(helper.id), { terminalId: 't1', hostId: 'build-box' })
})

test('an agent without a linked terminal, or an unknown one, has no terminal', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1 })
  assert.equal(store.terminalOf('p1'), null)
  assert.equal(store.terminalOf('nobody'), null)
})

const activityOf = (store, id) =>
  store.snapshot().rooms.flatMap((room) => room.agents).find((agent) => agent.id === id).activity
const unreadRow = (unread, state = 'done') => [
  { workspaceId: 'w-api', agents: [{ paneKey: 'p1', parentPaneKey: null, state, unread, stateStartedAt: 1 }] }
]

test('an agent that finishes stays up until the snapshot says it was seen', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1 })
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', receivedAt: 2 })
  assert.equal(activityOf(store, 'p1'), 'done')

  store.sync('local', unreadRow(true))
  assert.equal(activityOf(store, 'p1'), 'done')
  store.sync('local', unreadRow(false))
  assert.equal(activityOf(store, 'p1'), 'sleep')
})

test('an agent found already finished and seen is asleep, and one not seen is up', () => {
  const { store } = setup()
  store.sync('local', unreadRow(false))
  assert.equal(activityOf(store, 'p1'), 'sleep')
  store.sync('local', unreadRow(true))
  assert.equal(activityOf(store, 'p1'), 'done')
})

test('starting to work again clears the unseen finish', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', receivedAt: 1 })
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 2 })
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', unread: false, receivedAt: 3 })
  assert.equal(activityOf(store, 'p1'), 'sleep')
})

const lastMessageOf = (store, id) =>
  store.snapshot().rooms.flatMap((room) => room.agents).find((agent) => agent.id === id).lastMessage
/** A snapshot row of p1 in w-api, finished at `startedAt`, with its last answer. */
const answerRow = (answer, startedAt = 1, state = 'done') => [
  { workspaceId: 'w-api', agents: [{ paneKey: 'p1', state, unread: true, stateStartedAt: startedAt, lastAssistantMessage: answer }] }
]

test('a finished agent carries the first line of its last answer from the snapshot', () => {
  const { store } = setup()
  store.sync('local', answerRow('\n  PR #42를 올렸습니다.\n\n- 테스트 통과\n- 리뷰 요청'))
  assert.equal(lastMessageOf(store, 'p1'), 'PR #42를 올렸습니다.')
  store.sync('local', answerRow(`${'가'.repeat(300)}\n둘째 줄`))
  assert.equal([...lastMessageOf(store, 'p1')].length, 120)
})

test('starting again forgets the last answer, and a new finish waits for the snapshot to read its own', () => {
  const { store } = setup()
  store.sync('local', answerRow('첫 번째 답'))
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', paneKey: 'p1', tool: 'Edit', input: {} })
  assert.equal(lastMessageOf(store, 'p1'), null)
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', receivedAt: 3_000 })
  assert.equal(lastMessageOf(store, 'p1'), null)
  store.sync('local', answerRow('두 번째 답', 3_000))
  assert.equal(lastMessageOf(store, 'p1'), '두 번째 답')
})

test('a snapshot read before the agent started again does not bring back its old answer', () => {
  const { store } = setup()
  store.sync('local', answerRow('첫 번째 답'))
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 2_000 })
  store.sync('local', answerRow('첫 번째 답'))
  assert.equal(lastMessageOf(store, 'p1'), null)
  // The snapshot does not see the agent finished yet: what it read is the answer before.
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', receivedAt: 3_000 })
  store.sync('local', answerRow('첫 번째 답', 2_000, 'working'))
  assert.equal(lastMessageOf(store, 'p1'), null)
})

test('a working agent on no known host leaves after long silence, and not before', () => {
  const { store, tick } = setup()
  store.status({ workspaceId: 'w-unknown', paneKey: 'p1', state: 'working', receivedAt: 1 })
  tick(20 * 60_000)
  assert.equal(store.prune({ everyHost: false }), false)
  tick(11 * 60_000)
  assert.equal(store.prune({ everyHost: false }), true)
  assert.equal(store.snapshot().rooms.flatMap((room) => room.agents).length, 0)
})

test('a silent working agent on a known host stays: its snapshot decides', () => {
  const { store, tick } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1 })
  tick(60 * 60_000)
  assert.equal(store.prune({ everyHost: false }), false)
})

test('an event for a terminal whose agent is long gone starts a new agent', () => {
  const { store, tick } = setup()
  store.status({ workspaceId: 'w-unknown', paneKey: 'p1', terminalId: 't1', state: 'working', receivedAt: 1 })
  tick(31 * 60_000)
  store.prune()
  store.toolBefore({ workspaceId: 'w-unknown', terminalId: 't1', tool: 'Bash', input: {} })
  assert.deepEqual(store.snapshot().rooms.flatMap((room) => room.agents).map((agent) => agent.id), ['t1'])
})

test('a call id that is not text still ends its subagent, and later snapshots still work', () => {
  const { store } = setup()
  const ref = { agent: 'claude', workspaceId: 'w-api', paneKey: 'p1', terminalId: 't1' }
  store.toolBefore({ ...ref, tool: 'Agent', input: { subagent_type: 'Explore' }, callId: 42 })
  store.toolAfter({ ...ref, tool: 'Agent', input: {} })
  assert.doesNotThrow(() => store.sync('local', unreadRow(false, 'working')))
  assert.equal(store.snapshot().counts.subs, 0)
})

test('a title is cleaned and cut before it is shown', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', title: `Fix\u202E ${'x'.repeat(500)}`, receivedAt: 1 })
  const { title } = agentsOf(store)[0]
  assert.ok([...title].length <= 80)
  assert.ok(!title.includes('\u202E'))
})

test('an agent a hook created under its terminal joins its pane when a status names both', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1 })
  store.status({ workspaceId: 'w-api', paneKey: 'p2', state: 'working', receivedAt: 1 })
  // Two agents in the workspace, so the hook cannot tell which one it is about.
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', terminalId: 't9', tool: 'Edit', input: {} })
  assert.equal(agentsOf(store).length, 3)
  store.status({ workspaceId: 'w-api', paneKey: 'p1', terminalId: 't9', state: 'working', receivedAt: 2 })
  assert.deepEqual(agentsOf(store).map((agent) => agent.id).sort(), ['p1', 'p2'])
})

test('a snapshot read before the agent finished does not clear its bell', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1 })
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'done', receivedAt: 5 })
  store.sync('local', unreadRow(false, 'working'))
  assert.equal(activityOf(store, 'p1'), 'done')
})

test('an agent keeps the session id its status event names, and a later event without one keeps it', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1, sessionId: 'session-1' })
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'waiting', receivedAt: 2 })
  assert.deepEqual(store.sessionLinks(), { p1: 'session-1' })
})

test('the snapshot can name an agent\'s session too', () => {
  const { store } = setup()
  const agent = { paneKey: 'p9', state: 'working', hasLivePty: true, sessionId: 'session-9' }
  store.sync('local', [{ workspaceId: 'w-base', agents: [agent] }])
  assert.deepEqual(store.sessionLinks(), { p9: 'session-9' })
})

test('a session id that is not text is ignored', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-api', paneKey: 'p1', state: 'working', receivedAt: 1, sessionId: 42 })
  assert.deepEqual(store.sessionLinks(), {})
})

test('known workspaces are described with their folder, host and room', () => {
  const { store } = setup()
  const described = store.describeWorkspaces()
  const feature = described.find((workspace) => workspace.id === 'w-feature')
  assert.deepEqual(feature, { id: 'w-feature', path: '/p/base/worktrees/feature', hostId: 'local', roomId: 'local:/p/base' })
})

/** A repository on this machine as `orca worktree ps` lists it: its main checkout and one worktree. */
const REPOSITORY = [
  { id: 'identity:app-main', repoId: 'repo-1', name: 'main', path: 'C:/work/app', branch: 'main', hostId: 'local' },
  { id: 'identity:app-search', repoId: 'repo-1', name: 'search', path: 'C:/work/app-worktrees/search', branch: 'search', hostId: 'local' }
]
/** Orca's own id for a worktree of that repository that was deleted while its agent ran. */
const DELETED_WORKTREE = 'repo-1::C:/work/app-worktrees/gone'

function setupRepository() {
  let clock = 1_000
  const store = createAgentStore({ now: () => clock })
  store.setWorkspaces(REPOSITORY)
  return { store, tick: (ms) => (clock += ms) }
}

test('an agent of a deleted worktree goes to the room of its repository, named after its folder', () => {
  const { store } = setupRepository()
  store.status({ workspaceId: DELETED_WORKTREE, paneKey: 'p1', state: 'done', receivedAt: 1_000 })
  const rooms = occupied(store)
  assert.deepEqual(rooms.map((room) => room.id), ['local:C:/work/app'])
  const [agent] = rooms[0].agents
  assert.deepEqual([agent.name, agent.folder, agent.branch, agent.workspaceId], ['gone', 'gone', null, DELETED_WORKTREE])
})

test('a deleted worktree of an unknown repository goes to the room whose folder holds it', () => {
  const { store } = setup()
  store.status({ workspaceId: 'repo-9::/p/base/worktrees/gone', paneKey: 'p1', state: 'working', receivedAt: 1_000 })
  assert.deepEqual(occupied(store).map((room) => room.id), ['local:/p/base'])
})

test('an agent whose workspace leads to no repository or folder stays in the No project room', () => {
  const { store } = setupRepository()
  store.status({ workspaceId: 'repo-9::C:/elsewhere/gone', paneKey: 'p1', state: 'working', receivedAt: 1_000 })
  store.status({ workspaceId: 'some-other-form-of-id', paneKey: 'p2', state: 'working', receivedAt: 1_000 })
  const rooms = occupied(store)
  assert.deepEqual(rooms.map((room) => [room.id, room.agents.length]), [['no-project', 2]])
  assert.equal(rooms[0].agents[0].folder, null)
})

test('snapshots of the host do not take an agent of a deleted worktree for gone', () => {
  const { store, tick } = setupRepository()
  store.status({ workspaceId: DELETED_WORKTREE, paneKey: 'p1', state: 'working', receivedAt: 1_000 })
  // Its terminal is in no snapshot: the worktree is not listed any more.
  for (let round = 0; round < 3; round++) {
    tick(20_000)
    store.sync('local', [{ workspaceId: 'identity:app-main', agents: [] }])
  }
  assert.deepEqual(agentsOf(store).map((agent) => agent.id), ['p1'])
})

test('a deleted worktree an agent names is described in the room the agent is in', () => {
  const { store } = setupRepository()
  store.status({ workspaceId: DELETED_WORKTREE, paneKey: 'p1', state: 'working', receivedAt: 1_000 })
  store.status({ workspaceId: 'repo-9::C:/elsewhere/gone', paneKey: 'p2', state: 'working', receivedAt: 1_000 })
  const described = store.describeWorkspaces()
  assert.deepEqual(described.map((workspace) => workspace.id), ['identity:app-main', 'identity:app-search', DELETED_WORKTREE])
  assert.deepEqual(described[2], { id: DELETED_WORKTREE, path: 'C:/work/app-worktrees/gone', hostId: 'local', roomId: 'local:C:/work/app' })
})

test('the store counts each agent working time by activity and the tool calls it starts', () => {
  const { store, tick } = setup()
  store.status({ workspaceId: 'w-base', paneKey: 'p1', terminalId: 't1', state: 'working' })
  tick(10_000)
  store.toolBefore({ workspaceId: 'w-base', terminalId: 't1', tool: 'Read', input: {}, callId: 'c1' })
  tick(20_000)
  store.toolBefore({ workspaceId: 'w-base', terminalId: 't1', tool: 'Edit', input: {}, callId: 'c2' })
  tick(5_000)
  store.status({ workspaceId: 'w-base', paneKey: 'p1', terminalId: 't1', state: 'waiting' })
  tick(60_000)
  const meter = store.workMeters().p1
  assert.deepEqual(meter.workedMs, { think: 10_000, read: 20_000, write: 5_000 })
  assert.equal(meter.toolCalls, 2)
  assert.equal(meter.startedAt, 1_000)
})

test('a subagent tool call counts for the agent that started the subagent', () => {
  const { store } = setup()
  store.status({ workspaceId: 'w-base', paneKey: 'p1', terminalId: 't1', state: 'working' })
  store.toolBefore({ workspaceId: 'w-base', terminalId: 't1', tool: 'Agent', input: { subagent_type: 'Explore' }, callId: 'c1' })
  store.toolBefore({ workspaceId: 'w-base', terminalId: 't1', tool: 'Grep', input: {}, callId: 'c2' })
  assert.deepEqual(Object.keys(store.workMeters()), ['p1'])
  assert.equal(store.workMeters().p1.toolCalls, 2)
})

test('tool calls counted before the pane was known stay with the agent once it is', () => {
  const { store, tick } = setup()
  store.toolBefore({ workspaceId: 'w-front', terminalId: 't9', tool: 'Bash', input: {}, callId: 'c1' })
  tick(4_000)
  store.status({ workspaceId: 'w-front', paneKey: 'p9', terminalId: 't9', state: 'working' })
  const meters = store.workMeters()
  assert.deepEqual(Object.keys(meters), ['p9'])
  assert.equal(meters.p9.toolCalls, 1)
  assert.deepEqual(meters.p9.workedMs, { run: 4_000 })
})

/** One agent row of a snapshot, as `orca worktree ps` gives it. */
const psAgent = (paneKey, state, extra = {}) => ({ paneKey, state, hasLivePty: true, ...extra })

test('an agent known only from the snapshot counts the time the snapshots saw it working', () => {
  const { store, tick } = setup()
  store.sync('build-box', [{ workspaceId: 'w-front', agents: [psAgent('p5', 'working', { toolName: 'Edit' })] }])
  tick(15_000)
  store.sync('build-box', [{ workspaceId: 'w-front', agents: [psAgent('p5', 'done')] }])
  tick(15_000)
  const meter = store.workMeters().p5
  assert.deepEqual(meter.workedMs, { write: 15_000 })
  assert.equal(meter.toolCalls, 0)
})

test('a session orca lost track of counts its working time like any other agent', () => {
  const { store, tick } = setup()
  // What untracked-sessions.mjs adds for a terminal that printed a moment ago.
  const untracked = psAgent('p6', 'working', { conversationName: 'Fix checkout rounding', stateStartedAt: 900 })
  store.sync('local', [{ workspaceId: 'w-base', agents: [untracked] }])
  tick(20_000)
  assert.deepEqual(store.workMeters().p6.workedMs, { think: 20_000 })
})

test('an agent on a paired machine that cannot be read stays in the room but counts no work', () => {
  const { store, tick } = setup()
  const rows = [{ workspaceId: 'w-front', agents: [psAgent('p5', 'working')] }]
  store.sync('build-box', rows)
  tick(10_000)
  store.setUnreachableHosts(['build-box'])
  // The snapshot keeps the machine's last rows through a few failed reads.
  store.sync('build-box', rows)
  tick(60_000)
  store.sync('build-box', rows)
  assert.deepEqual(store.workMeters().p5.workedMs, { think: 10_000 })
  assert.equal(store.snapshot().rooms.find((room) => room.host === 'build-box').agents[0].state, 'working')
  store.setUnreachableHosts([])
  tick(5_000)
  assert.deepEqual(store.workMeters().p5.workedMs, { think: 15_000 })
})

test('subagents a snapshot lists on their agent become its familiars and leave with the snapshots', () => {
  const { store } = setup()
  const parent = (subagents) => ({ paneKey: 'p1', parentPaneKey: null, state: 'working', agentType: 'claude', subagents })
  store.sync('local', [{ workspaceId: 'w-api', agents: [parent([
    { id: 'sub-1', state: 'working', startedAt: 900, description: 'Map the router' },
    { id: 'sub-2', state: 'done', startedAt: 800, description: 'Finished earlier' }
  ])] }])
  let agents = store.snapshot().rooms[0].agents
  assert.deepEqual(agents.map((agent) => [agent.id, agent.name, agent.parentId]),
    [['p1', 'api', null], ['p1/sub:sub-1', 'Map the router', 'p1']])
  assert.equal(store.snapshot().counts.subs, 1)
  store.sync('local', [{ workspaceId: 'w-api', agents: [parent([])] }])
  agents = store.snapshot().rooms[0].agents
  assert.deepEqual(agents.map((agent) => agent.id), ['p1'])
})

test('a subagent listed both on its agent and as a child entry shows once', () => {
  const { store } = setup()
  store.sync('local', [{ workspaceId: 'w-api', agents: [
    { paneKey: 'p1', parentPaneKey: null, state: 'working', subagents: [{ id: 'sub-1', state: 'working', description: 'Map the router' }] },
    { paneKey: 'p1-child', parentPaneKey: 'p1', state: 'working', displayName: 'Map the router' }
  ] }])
  assert.equal(store.snapshot().counts.subs, 1)
})

test('a subagent a hook already shows is not added again from the snapshot', () => {
  const { store } = setup()
  store.linkTerminals([{ terminalId: 't1', paneKey: 'p1' }])
  store.sync('local', [{ workspaceId: 'w-api', agents: [{ paneKey: 'p1', parentPaneKey: null, state: 'working' }] }])
  store.toolBefore({ agent: 'claude', workspaceId: 'w-api', terminalId: 't1', tool: 'Agent', input: { description: 'Map the router' }, callId: 'call-9' })
  const listed = [{ id: 'other-id', state: 'working', startedAt: 1_000, description: 'Map the router' },
    { id: 'call-9b', state: 'working', startedAt: 2_000, description: 'Check the tests' }]
  store.sync('local', [{ workspaceId: 'w-api', agents: [{ paneKey: 'p1', parentPaneKey: null, state: 'working', subagents: listed }] }])
  const names = store.snapshot().rooms[0].agents.filter((agent) => agent.parentId).map((agent) => agent.name)
  assert.deepEqual(names, ['Map the router', 'Check the tests'])
})

test('an agent with a working subagent in the snapshot earns delegating time without any hook', () => {
  const { store, tick } = setup()
  const row = { workspaceId: 'w-api', agents: [{ paneKey: 'p1', parentPaneKey: null, state: 'working',
    subagents: [{ id: 'sub-1', state: 'working', description: 'Map the router' }] }] }
  store.sync('local', [row])
  tick(60_000)
  store.sync('local', [row])
  const meter = store.workMeters().p1
  assert.equal(meter.attributedMs.delegate, 30_000)
  assert.equal(meter.attributedMs.unknown, 30_000)
})
