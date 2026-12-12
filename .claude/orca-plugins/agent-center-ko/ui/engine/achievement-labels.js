// The wording of achievements, titles and the "While you worked" summary. Never touches the DOM.

import { numeral } from './city-rank-labels.js'
import { josa } from './korean.js'
export const ACHIEVEMENTS = {
  view: '업적',
  heading: '업적',
  points: (points, total) => `${total}점 중 ${points}점`,
  earned: (earned, total) => `${total}개 중 ${earned}개 달성`,
  groupCount: (earned, total) => `${earned}/${total}`,
  secret: '숨겨진 업적',
  secretNote: '계속 플레이하면 알 수 있습니다.',
  earnedOn: (date) => `${date} 달성`,
  progress: (value, target) => `${value} / ${target}`,
  progressLabel: (name) => `${name} 진행도`,
  grantsTitle: (title) => `칭호: ${title}`,
  backfilled: (count) => `${count}개는 업적 기능이 생길 당시 이미 달성한 업적입니다.`,
  titleHeading: '칭호',
  titleFor: (room) => `${room} 파티의 칭호`,
  noTitle: '칭호 없음',
  noTitlesYet: '아직 얻은 칭호가 없습니다. 일부 업적이 칭호를 줍니다.',
  titleNote: '칭호는 꾸밈용입니다. 파티 탭과 에이전트 카드에서 파티 이름 옆에 보입니다.',
  viewOnly: '칭호는 Orca를 실행하는 컴퓨터에서 고릅니다.'
}

/** 이름 앞에 칭호를 붙인 파티 이름: "불굴의 Pip", "트롤의 재앙 Pip" */
export function withTitle(name, title) {
  if (!title) return name
  return `${title} ${name}`
}

/** What plays over the rooms when an achievement is earned. */
export const ACHIEVEMENT_EVENT = {
  earned: (name) => `업적: ${name}!`,
  earnedTitle: (name, title) => `업적: ${name}! 칭호 "${title}" 획득`,
  backfill: (count) => `이미 달성한 업적 ${count}개: 세계 탭의 업적에서 확인`
}

export const SUMMARY = {
  open: '작업하는 동안',
  openUnread: '작업하는 동안: 새 소식 있음',
  title: '작업하는 동안',
  close: '닫기',
  today: '오늘',
  since: '마지막으로 본 뒤로',
  sinceFirst: '요약 집계를 시작한 뒤로',
  nothing: '아직 없습니다.',
  nothingSince: '마지막으로 본 뒤로 새 소식이 없습니다.',
  strip: '최근 14일',
  stripLabel: '최근 14일 동안 날마다 처치한 몬스터 수',
  dayBar: (date, kills) => `${date}: ${kills}마리 처치`,
  highlights: '주요 소식',
  viewOnly: '다른 컴퓨터에서 보는 중이라 요약을 읽음으로 표시하지 않습니다.',
  activeDays: (days) => `모두 ${days}일 플레이했습니다.`
}

/** One line per counter, in the order the card shows them; a count of 0 is left out. */
export const SUMMARY_LINES = [
  ['kills', (n, shown) => `몬스터 ${shown}마리 처치`],
  ['bosses', (n, shown) => `보스 ${shown}마리 격파`],
  ['levels', (n, shown) => `캐릭터 레벨 ${shown} 상승`],
  ['skillLevels', (n, shown) => `기술 레벨 ${shown} 상승`],
  ['loot', (n, shown) => `주목할 만한 전리품 ${shown}개`],
  ['coins', (n, shown) => `코인 ${shown} 획득`],
  ['materials', (n, shown) => `채집하거나 얻은 재료 ${shown}`],
  ['achievements', (n, shown) => `업적 ${shown}개 달성`],
  ['buildings', (n, shown) => `건물 레벨 ${shown} 완성`],
  ['cleared', (n, shown) => `던전 ${shown}곳 클리어`],
  ['failed', (n, shown) => `던전 원정 ${shown}회 실패`]
]

/** A highlight as a line. */
export const HIGHLIGHT = {
  legendary: (name) => `전설 발견: ${name}`,
  loot: (name, tier) => `새 최고 장비: ${name} (${tier}단계)`,
  boss: (name) => `첫 승리: ${name}`,
  achievement: (name) => `업적: ${name}`,
  building: (name) => `건설: ${name}`,
  stage: (name) => `정착지가 ${josa(name, '으로/로')} 성장`,
  instance: (name, tier) => `${name} ${tier}단계 클리어`,
  scroll: (name) => `특성 두루마리 발견: ${name}`,
  weekly: (name) => `주간 목표 달성: ${name}`,
  city: (name, rank) => `${name} 등급 ${numeral(rank)} 달성`,
  rematch: (name, rematch) => `${name} 재대결 ${numeral(rematch)} 승리`,
  region: (name) => `새 지역 개방: ${name}`,
  quest: (name) => `일일 퀘스트 완료: ${name}`,
  quests: (_name, streak) => `일일 퀘스트 모두 완료${streak > 1 ? `, ${streak}일 연속 달성` : ''}`
}
