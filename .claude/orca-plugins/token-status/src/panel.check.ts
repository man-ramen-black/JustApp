// `orca plugin check`가 패널을 그려 볼 상황: 첫 조회 전, 저장된 결과가 있을 때
// (워커의 첫 조회는 15초 뒤라 check 렌더에서 실제 cswap·Codex를 실행하지 않음)
import { defineCheck } from 'orca/testing'

const NOW = Date.parse('2026-12-13T13:05:31Z')

export default defineCheck({
  fresh: {},
  stored: {
    storage: {
      snapshot: {
        rows: [
          {
            key: 'codex:Codex:5시간',
            title: 'Codex · 5시간',
            source: 'codex',
            active: true,
            percent: 90,
            risk: 'danger',
            trend: '빠름 · 12/13(일) 22:32쯤 소진 예상',
            detail: '균등 기준 80% · 초기화 12/13(일) 23:05 (1시간 뒤)',
            exhaustAt: NOW + 1_600_000,
            margin: 10
          },
          {
            key: 'claude:second.user:주간',
            title: 'second.user · 주간',
            source: 'claude',
            active: true,
            percent: 62,
            risk: 'success',
            trend: '여유 · 초기화까지 버팀 (예상 77%)',
            detail: '균등 기준 81% · 초기화 12/15(화) 06:00 (1일 7시간 뒤)',
            exhaustAt: null,
            margin: -19
          }
        ],
        errors: [],
        note: null,
        fetchedAt: NOW
      }
    }
  }
})
