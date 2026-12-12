// The wording of the game's settings and of their "Save file" card, apart from the rest of the
// wording in labels.js, which had grown well past the size a module should have.

export const SETTINGS = {
  open: '게임 설정',
  title: '게임 설정',
  close: '닫기',
  keepTitles: '세션 제목 남기기',
  keepTitlesHint: '끄면 은퇴자에게는 지어 준 이름, 레벨, 한 일만 남습니다. 끄는 순간 이미 남긴 ' +
    '제목도 지웁니다.',
  travel: '몬스터마다 새 장면',
  travelHint: '게임 중이고 자기 테마가 없는 방은 몬스터가 쓰러질 때마다 파티가 길을 떠난 듯 ' +
    '다른 테마로 옮겨 갑니다. 몬스터도 그 장면에 맞게 나옵니다.',
  worlds: '세계',
  worldsNote: '세계마다 기술, 재료, 강화를 따로 가집니다. 게임에서 뺀 방은 토큰을 세지 ' +
    '않습니다.',
  roomWorld: (room) => `${room} 방의 세계`,
  outOfGame: '게임에서 뺌',
  newWorld: '새 세계…',
  newWorldName: '새 세계 이름',
  create: '만들기',
  cancel: '취소',
  newWorldError: {
    empty: '세계 이름에 글자나 숫자를 하나 이상 넣으세요.',
    taken: '같은 이름의 세계가 이미 있습니다.',
    full: '세계는 최대 8개까지 만들 수 있고, 이미 8개가 있습니다.'
  },
  reset: '이 세계 초기화',
  resetWorld: '초기화할 세계',
  resetQuestion: (worldId) => `"${worldId}" 세계를 초기화할까요? 이 세계의 기술, 재료, 공동 강화와 ` +
    '이 세계에 속한 모든 방의 웨이브, 상자, 은퇴자가 처음으로 돌아갑니다. 되돌릴 수 없습니다.',
  resetConfirm: (worldId) => `${worldId} 초기화`,
  local: '모든 내용은 이 컴퓨터에만 남습니다.'
}

/** The "Save file" card of the game settings: export the game, or import one in its place. */
export const SAVE_FILE = {
  title: '저장 파일',
  note: '게임 사본을 남겨 두거나 다른 컴퓨터로 옮깁니다. 토큰 수는 파일에 들어가지 않아, ' +
    '가져온 뒤에는 그때부터 다시 셉니다.',
  privacy: '이 파일은 비공개로 다루세요. 프로젝트 폴더 경로, 연결된 컴퓨터 이름, 세션 id와, ' +
    '제목을 남기는 경우 대화 제목이 들어 있습니다. 공개 버그 보고에 첨부하지 마세요.',
  export: '내보내기',
  exporting: '내보내는 중…',
  exported: '파일 다운로드를 시작했습니다. 받지 못했다면 아래 글을 복사해 파일로 보관하세요.',
  exportText: '내보낸 저장 파일',
  copy: '복사',
  copied: '복사했습니다.',
  copySelected: '글을 선택했습니다. Ctrl+C 또는 ⌘C를 눌러 복사하세요.',
  import: '가져오기',
  importFile: '가져올 저장 파일',
  importText: '또는 여기에 저장 파일 붙여 넣기',
  importQuestion: '이 파일로 게임 전체를 바꿀까요? 이 컴퓨터의 모든 세계의 진행 상황이 파일의 ' +
    '내용으로 바뀝니다. 되돌릴 수 없습니다.',
  importConfirm: '게임 바꾸기',
  imported: '게임을 파일 내용으로 바꿨습니다.',
  readFailed: '파일을 읽지 못했습니다.',
  textError: {
    empty: '먼저 파일을 고르거나 저장 파일을 붙여 넣으세요.',
    invalid: '올바른 JSON이 아니어서 저장 파일일 수 없습니다.',
    notObject: '저장 파일이 아닙니다. JSON 객체 하나여야 합니다.'
  }
}

/** The marker by the tabs on a page opened from another machine, and what it means. */
export const VIEW_ONLY_MARKER = '보기 전용'
export const VIEW_ONLY_NOTE = '네트워크의 다른 컴퓨터에서 연 페이지입니다. 여기서는 게임을 ' +
  '지켜볼 수만 있고, 게임은 Orca가 실행 중인 컴퓨터에서만 할 수 있습니다.'

/** "main · 레벨 11" as a choice of world. */
export const worldChoice = (world) => `${world.id} · 레벨 ${world.level}`
