// 토큰 현황 패널: 워커가 만든 행을 소진 위험 순으로 그리고 새로 고침 버튼을 둠
import {
  atom,
  Badge,
  Box,
  Callout,
  Collapsible,
  EmptyState,
  Heading,
  IconButton,
  plugin,
  Progress,
  read,
  Row,
  set,
  Spinner,
  Stack,
  Text,
  type PanelContext,
  type Tone
} from 'orca'
import type { LimitRow, Risk, StatusState } from './protocol'

const status = atom<StatusState | null>(null)
const failure = atom<string | null>(null)

const TONE: Record<Risk, Tone> = { danger: 'danger', warning: 'warning', success: 'success', neutral: 'neutral' }

const errorMessage = (error: unknown) => (error instanceof Error ? error.message : String(error))

async function refresh(): Promise<void> {
  try {
    set(status, await plugin.request('status.refresh'))
    set(failure, null)
  } catch (error) {
    set(failure, errorMessage(error))
  }
}

export function setup(ctx: PanelContext): void {
  ctx.subscriptions.push(plugin.on('status.changed', (payload) => set(status, payload)))
  void plugin
    .request('status.get')
    .then((answer) => set(status, answer))
    .catch((error) => set(failure, errorMessage(error)))
}

/** `22:31` (한국 시간) */
function clock(ms: number): string {
  return new Intl.DateTimeFormat('ko-KR', { timeZone: 'Asia/Seoul', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(new Date(ms))
}

function LimitCard({ row }: { row: LimitRow }) {
  const tone = TONE[row.risk]
  return (
    <Box border={row.risk === 'danger' ? 'danger' : true} radius="md" padding="sm" gap="xs">
      <Row justify="between" gap="sm">
        <Row gap="xs">
          <Text weight="semibold" truncate>
            {row.title}
          </Text>
          {row.source === 'claude' && row.active ? <Badge tone="accent">사용 중</Badge> : null}
        </Row>
        <Badge tone={tone}>{`${row.percent}%`}</Badge>
      </Row>
      <Progress label={`${row.title} 사용률`} labelHidden value={row.percent} />
      <Text size="xs" tone={tone === 'neutral' ? undefined : tone} muted={tone === 'neutral'}>
        {row.trend}
      </Text>
      <Text size="xs" muted>
        {row.detail}
      </Text>
    </Box>
  )
}

export default function Panel() {
  const current = read(status)
  const error = read(failure)
  const snapshot = current?.snapshot ?? null
  const refreshing = current?.refreshing ?? false
  // 사용률 0%인 한도(쓰지 않은 모델별 주간, 창이 시작되지 않은 5시간)는 접어 둠
  const used = snapshot?.rows.filter((row) => row.percent > 0) ?? []
  const unused = snapshot?.rows.filter((row) => row.percent <= 0) ?? []
  return (
    <Stack gap="sm">
      <Row justify="between">
        <Heading level={2}>토큰 현황</Heading>
        <Row gap="xs">
          {refreshing ? <Spinner label="조회 중" labelHidden /> : null}
          <IconButton icon="refresh" label="지금 새로 고침" variant="ghost" disabled={refreshing} onPress={refresh} />
        </Row>
      </Row>
      {current ? (
        <Text size="xs" muted>
          {snapshot ? `${clock(snapshot.fetchedAt)} 조회 · ${current.refreshMinutes}분마다 자동 갱신` : `첫 조회 대기 중 · ${current.refreshMinutes}분마다 자동 갱신`}
        </Text>
      ) : null}
      {error ? (
        <Callout tone="danger" title="워커 응답 실패">
          {error}
        </Callout>
      ) : null}
      {snapshot?.errors.map((item) => (
        <Callout key={item.source} tone="warning" title={`${item.source} 조회 실패`}>
          {item.message}
        </Callout>
      ))}
      {used.map((row) => (
        <LimitCard key={row.key} row={row} />
      ))}
      {unused.length ? (
        <Collapsible title={`사용하지 않은 한도 ${unused.length}개`}>
          <Stack gap="sm">
            {unused.map((row) => (
              <LimitCard key={row.key} row={row} />
            ))}
          </Stack>
        </Collapsible>
      ) : null}
      {snapshot ? null : (
        <EmptyState icon="gauge" title="아직 조회한 결과가 없습니다" description="Orca 시작 15초 뒤 첫 조회를 합니다." />
      )}
      {snapshot?.note ? (
        <Text size="xs" muted>
          {snapshot.note}
        </Text>
      ) : null}
    </Stack>
  )
}
