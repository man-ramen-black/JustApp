// The right-sidebar panel: one card per finished turn. A card shows the last reply in full and
// asks the one question that matters — continue it, or put it away.
import {
  Badge,
  Box,
  Button,
  Callout,
  Collapsible,
  Field,
  Heading,
  IconButton,
  Input,
  plugin,
  read,
  Row,
  set,
  Spinner,
  Stack,
  Switch,
  Text,
  Textarea,
  atom,
  update,
  type PanelContext
} from 'orca'
import type { WrapUpItem, WrapUpSnapshot } from './protocol'
import './protocol'

const snapshot = atom<WrapUpSnapshot | null>(null)
const busy = atom<Record<string, boolean>>({})
const drafts = atom<Record<string, string>>({})
const notice = atom<string | null>(null)
const showSettings = atom<boolean>(false)
const showArchived = atom<boolean>(false)
/** Full replies loaded on demand, for cards whose stored text was cut. */
const details = atom<Record<string, string>>({})
const settingsDraft = atom<{ previewChars: string; hidden: string }>({ previewChars: '', hidden: '' })

function applySnapshot(next: WrapUpSnapshot): void {
  set(snapshot, next)
  const draft = read(settingsDraft)
  if (!draft.previewChars) {
    set(settingsDraft, {
      previewChars: String(next.settings.previewChars),
      hidden: next.settings.hiddenWorkspaces.join(', ')
    })
  }
}

async function load(refresh: boolean): Promise<void> {
  try {
    applySnapshot(await plugin.request('wrapup.list', { refresh }))
    set(notice, null)
  } catch (caught) {
    set(notice, `읽지 못했습니다: ${messageOf(caught)}`)
  }
}

export function setup(ctx: PanelContext): void {
  ctx.subscriptions.push(plugin.on('wrapup.changed', applySnapshot))
  void load(true)
}

function messageOf(caught: unknown): string {
  if (caught && typeof caught === 'object' && 'message' in caught) return String((caught as Error).message)
  return String(caught)
}

function setBusy(sessionId: string, value: boolean): void {
  update(busy, (current) => ({ ...current, [sessionId]: value }))
}

async function sendReply(item: WrapUpItem): Promise<void> {
  const draft = (read(drafts)[item.sessionId] ?? item.queuedDraft ?? '').trim()
  if (!draft) {
    set(notice, '이어 보낼 내용을 먼저 적어 주세요.')
    return
  }
  setBusy(item.sessionId, true)
  try {
    const answer = await plugin.request('wrapup.reply', { sessionId: item.sessionId, text: draft })
    set(notice, answer.message)
    if (answer.ok) update(drafts, (current) => ({ ...current, [item.sessionId]: '' }))
  } catch (caught) {
    set(notice, `이어 보내지 못했습니다: ${messageOf(caught)}`)
  } finally {
    setBusy(item.sessionId, false)
  }
}

async function openPopup(item: WrapUpItem): Promise<void> {
  setBusy(item.sessionId, true)
  try {
    const answer = await plugin.request('wrapup.popup', { sessionId: item.sessionId })
    set(notice, answer.message)
  } catch (caught) {
    set(notice, `창을 띄우지 못했습니다: ${messageOf(caught)}`)
  } finally {
    setBusy(item.sessionId, false)
  }
}

async function archive(item: WrapUpItem): Promise<void> {
  setBusy(item.sessionId, true)
  try {
    const answer = await plugin.request('wrapup.archive', { sessionId: item.sessionId })
    set(notice, answer.message)
  } finally {
    setBusy(item.sessionId, false)
  }
}

async function restore(item: WrapUpItem): Promise<void> {
  const answer = await plugin.request('wrapup.restore', { sessionId: item.sessionId })
  set(notice, answer.message)
}

async function reveal(item: WrapUpItem): Promise<void> {
  setBusy(item.sessionId, true)
  try {
    const answer = await plugin.request('wrapup.reveal', { sessionId: item.sessionId })
    set(notice, answer.message)
  } catch (caught) {
    set(notice, `이동하지 못했습니다: ${messageOf(caught)}`)
  } finally {
    setBusy(item.sessionId, false)
  }
}

async function loadDetail(item: WrapUpItem): Promise<void> {
  setBusy(item.sessionId, true)
  try {
    const answer = await plugin.request('wrapup.replyDetail', { sessionId: item.sessionId })
    update(details, (current) => ({ ...current, [item.sessionId]: answer.error ?? answer.text }))
  } catch (caught) {
    update(details, (current) => ({ ...current, [item.sessionId]: `읽지 못했습니다: ${messageOf(caught)}` }))
  } finally {
    setBusy(item.sessionId, false)
  }
}

type SaveFields = {
  notify?: boolean
  previewChars?: number
  ignoreExisting?: boolean
  hiddenWorkspaces?: string
  popup?: boolean
}

async function saveSettings(fields: SaveFields): Promise<void> {
  try {
    await plugin.request('wrapup.saveSettings', fields)
  } catch (caught) {
    set(notice, `설정을 저장하지 못했습니다: ${messageOf(caught)}`)
  }
}

function Card({ item }: { item: WrapUpItem }): ReturnType<typeof Box> {
  const isBusy = read(busy)[item.sessionId] === true
  const draft = read(drafts)[item.sessionId] ?? ''
  const full = read(details)[item.sessionId]
  const title = item.title || '이름 없는 세션'
  const body = full ?? item.replyFull ?? item.reply
  const cut = full === undefined && !item.replyFull && item.replyTruncated
  const canReveal = Boolean(item.workspaceId || item.terminalId)

  return (
    <Box border radius="md" padding="sm" background="card" direction="column" gap="sm">
      <Row justify="between" align="center" gap="xs">
        <Stack gap="xs">
          <Text weight="semibold" truncate>
            {title}
          </Text>
          <Row gap="xs" wrap align="center">
            {item.signal === 'needs-person' ? <Badge tone="warning">결정 필요</Badge> : <Badge tone="accent">끝남</Badge>}
            {item.agent ? <Badge>{item.agent}</Badge> : null}
            {item.workspace ? (
              <Text muted size="xs">
                {item.workspace}
              </Text>
            ) : null}
          </Row>
        </Stack>
        {canReveal ? (
          <IconButton
            icon="open-external"
            label="이동"
            tooltip="이 세션의 워크스페이스로 이동해 터미널에 포커스를 둡니다."
            disabled={isBusy}
            onPress={() => void reveal(item)}
          />
        ) : null}
      </Row>

      <Box background="muted" radius="sm" padding="xs" maxHeight={420} scroll="y">
        <Text size="sm">{body}</Text>
      </Box>

      {cut ? (
        <Row justify="start">
          <Button variant="ghost" size="xs" icon="file-text" disabled={isBusy} onPress={() => void loadDetail(item)}>
            전체 불러오기
          </Button>
        </Row>
      ) : null}

      {item.kind === 'terminal' ? (
        <Callout tone="neutral" icon="terminal">
          <Text size="xs">{'터미널 세션은 그 터미널에서만 답할 수 있습니다.\nOrca는 플러그인이 에이전트 입력란에 입력하는 것을 허용하지 않습니다.'}</Text>
        </Callout>
      ) : (
        <Textarea
          label="이어 보낼 내용"
          labelHidden
          rows={2}
          value={draft}
          placeholder="이어서 요청할 내용(Cmd/Ctrl+Enter로 보내기)"
          disabled={isBusy}
          onChange={(value) => update(drafts, (current) => ({ ...current, [item.sessionId]: value }))}
          onSubmit={() => void sendReply(item)}
        />
      )}
      <Row justify="between" align="center" gap="xs">
        <Text muted size="xs">
          {item.kind === 'terminal' ? '이동 버튼은 이 세션의 터미널로 전환합니다.' : '이어 보낸 내용은 지금 턴이 끝난 뒤에 전달됩니다.'}
        </Text>
        <Row gap="xs">
          <Button
            variant="ghost"
            size="xs"
            icon="open-external"
            disabled={isBusy}
            tooltip="답변 전체, 이어 보낼 내용 입력란, 보관 버튼이 있는 마무리 창을 띄웁니다."
            onPress={() => void openPopup(item)}
          >
            창 띄우기
          </Button>
          <Button variant="ghost" size="xs" disabled={isBusy} onPress={() => void archive(item)}>
            보관
          </Button>
          {item.kind === 'terminal' ? (
            <Button
              tone="accent"
              size="xs"
              icon="open-external"
              disabled={isBusy || !canReveal}
              onPress={() => void reveal(item)}
            >
              이동
            </Button>
          ) : (
            <Button tone="accent" size="xs" icon="next" disabled={isBusy} onPress={() => void sendReply(item)}>
              이어 보내기
            </Button>
          )}
        </Row>
      </Row>
    </Box>
  )
}

function Settings(): ReturnType<typeof Stack> {
  const current = read(snapshot)
  const draft = read(settingsDraft)
  if (!current) return <Stack gap="sm" />
  const { settings } = current
  return (
    <Stack gap="sm">
      <Field label="새 카드 데스크톱 알림" description="알림 본문은 답변의 앞부분이 아니라 끝부분입니다.">
        <Switch
          label="새 카드 데스크톱 알림"
          checked={settings.notify}
          onChange={(checked) => void saveSettings({ notify: checked })}
        />
      </Field>
      <Field
        label="턴이 끝나면 마무리 창 띄우기"
        description={'턴이 끝나면 답변 전체, 이어 보낼 내용 입력란, 보관과 이어 보내기 버튼이 있는 창을 띄웁니다.\nmacOS에서만 동작하며 처음에는 창을 컴파일하느라 몇 초 걸립니다.'}
      >
        <Switch
          label="턴이 끝나면 마무리 창 띄우기"
          checked={settings.popup}
          onChange={(checked) => void saveSettings({ popup: checked })}
        />
      </Field>
      <Field
        label="플러그인 시작 전에 끝난 세션 무시"
        description="켜면 새로 끝난 턴만 목록에 들어오고, 이전 세션이 한꺼번에 몰려오지 않습니다."
      >
        <Switch
          label="플러그인 시작 전에 끝난 세션 무시"
          checked={settings.ignoreExisting}
          onChange={(checked) => void saveSettings({ ignoreExisting: checked })}
        />
      </Field>
      <Field
        label="답변 미리보기 글자 수"
        description={'목록 요약에 남길 글자 수입니다.\n전체 답변은 agent read로 따로 읽으므로 이 값의 영향을 받지 않습니다.'}
      >
        <Input
          label="답변 미리보기 글자 수"
          labelHidden
          value={draft.previewChars}
          onChange={(value) => update(settingsDraft, (currentDraft) => ({ ...currentDraft, previewChars: value }))}
          onSubmit={(value) => {
            const parsed = Number(value)
            if (Number.isFinite(parsed)) void saveSettings({ previewChars: parsed })
          }}
        />
      </Field>
      <Field label="무시할 워크스페이스" description="워크스페이스 이름에 이 문자열이 들어 있으면 무시하며, 여러 개는 쉼표로 구분합니다.">
        <Input
          label="무시할 워크스페이스"
          labelHidden
          value={draft.hidden}
          onChange={(value) => update(settingsDraft, (currentDraft) => ({ ...currentDraft, hidden: value }))}
          onSubmit={(value) => void saveSettings({ hiddenWorkspaces: value })}
        />
      </Field>
      <Row justify="end">
        <Button
          size="xs"
          icon="check"
          onPress={() => {
            const parsed = Number(read(settingsDraft).previewChars)
            void saveSettings({
              previewChars: Number.isFinite(parsed) ? parsed : undefined,
              hiddenWorkspaces: read(settingsDraft).hidden
            })
          }}
        >
          저장
        </Button>
      </Row>
    </Stack>
  )
}

export default function Panel() {
  const current = read(snapshot)
  const banner = read(notice)

  if (!current) {
    return (
      <Stack gap="sm" align="center">
        <Spinner label="세션 읽는 중" />
        <Text muted size="xs">
          Orca에서 방금 끝난 세션을 확인하는 중…
        </Text>
      </Stack>
    )
  }

  const items = current.items
  const archived = current.archived

  return (
    <Stack gap="md">
      <Row justify="between" align="center">
        <Row gap="xs" align="center">
          <Heading level={2}>세션 마무리</Heading>
          <Badge tone={items.length > 0 ? 'accent' : 'neutral'}>{items.length}</Badge>
        </Row>
        <Row gap="xs">
          <IconButton icon="refresh" label="새로고침" tooltip="Orca에서 다시 읽기" onPress={() => void load(true)} />
          <IconButton icon="settings" label="설정" tooltip="설정" onPress={() => set(showSettings, !read(showSettings))} />
        </Row>
      </Row>

      {banner ? (
        <Callout tone="neutral" icon="info">
          <Text size="sm">{banner}</Text>
        </Callout>
      ) : null}

      {current.error ? (
        <Callout tone="danger" icon="warning" title="Orca를 읽을 수 없음">
          <Text size="sm">{current.error}</Text>
        </Callout>
      ) : null}

      {read(showSettings) ? <Settings /> : null}

      {items.length === 0 ? (
        <Box padding="md" background="muted" radius="md">
          <Stack gap="xs" align="center">
            <Text weight="medium">처리할 세션이 없습니다.</Text>
            <Text muted size="xs">
              세션이 끝나거나 결정이 필요해지면 마지막 답변과 함께 여기에 나타납니다.
            </Text>
          </Stack>
        </Box>
      ) : (
        items.map((item) => <Card key={item.sessionId} item={item} />)
      )}

      {archived.length > 0 ? (
        <Collapsible
          title={`보관됨 ${archived.length}`}
          open={read(showArchived)}
          onChange={(open) => set(showArchived, open)}
        >
          <Stack gap="xs">
            {archived.slice(0, 20).map((item) => (
              <Row key={item.sessionId} justify="between" align="center" gap="xs">
                <Stack gap="none">
                  <Text size="sm" truncate>
                    {item.title || item.sessionId}
                  </Text>
                  <Text muted size="xs" truncate>
                    {(item.replyFull ?? item.reply).slice(0, 80)}
                  </Text>
                </Stack>
                <Button variant="ghost" size="xs" icon="expand" onPress={() => void restore(item)}>
                  되돌리기
                </Button>
              </Row>
            ))}
          </Stack>
        </Collapsible>
      ) : null}

      <Text muted size="xs">
        이어 보내기는 그 세션에 새 메시지로 보내고, 보관은 세션을 건드리지 않고 목록에서만 뺍니다.
      </Text>
    </Stack>
  )
}
