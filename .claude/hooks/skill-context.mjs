// Claude Code PreToolUse(Skill) hook (Mac/Windows 공통)
// super-flow 단계 스킬(brainstorming·writing-plans·subagent-driven-development) 호출 시 그 단계의 진행 규칙을 컨텍스트로 주입
// 긴 플로우에서 초기 규칙이 컨텍스트 압축으로 희석되는 것을 막기 위해 단계마다 다시 주입
// git 마무리 스킬(finishing-a-development-branch·using-git-worktrees)은 메뉴 제시·확인 대기·origin 기본 브랜치 분기가
// 저장소 규칙(CLAUDE.md git 절)과 반대라, 호출 시점에 저장소 규칙을 주입

// 구현 스킬(compose·ui-test·unit-test)은 구현을 시작하는 시점에 불리므로, 여러 요청을 메인 세션이 혼자 처리하지 않도록 CLAUDE.md 여러 항목 규칙을 다시 주입
// (2026-12-12 TV 리모컨 화면에 대한 요청 세 개를 compose만 부르고 스펙·서브에이전트 없이 처리)
const multiItemReminder = [
  "구현 시작 전 확인(CLAUDE.md 소통·작업 방식 절의 여러 항목 규칙):",
  "- 이번 사용자 메시지의 요청이 둘 이상이면(한 화면·기능 안이어도) 직접 구현하지 말고 스펙을 쓴 뒤 같은 파일을 고치는 항목끼리 단위로 묶어 서브에이전트에 맡김",
  "- 서브에이전트로 맡은 단위를 진행하는 중이거나 요청이 하나면 해당 없음",
];

const contextBySkill = {
  compose: multiItemReminder,
  "ui-test": multiItemReminder,
  "unit-test": multiItemReminder,
  "superpowers:brainstorming": [
    "브레인스토밍 진행 규칙(아래 규칙이 스킬 기본 지침보다 우선):",
    '- 스킬에 "2~3개 제안" 지침이 있어도 무조건 제안하지 말 것. 권장안은 알아서 채택하고 정말 애매한 항목만 질문',
    '- 설계 결정이 정해지면 "스펙 문서를 작성할까요?"처럼 작성 여부를 되묻지 말고 같은 턴에 스펙 문서를 작성. 검토는 작성된 본문으로 받음',
    "- 정하지 못한 사항·트레이드오프가 있어도 작성을 미루지 말고 스펙 문서 본문의 열린 항목에 적음",
    "- 스펙 문서의 시작 HEAD는 세션 시작 때 본 HEAD가 아니라 기록 직전 git rev-parse release로 다시 확인한 release 최신 커밋으로 기록",
    "- 브레인스토밍으로 생성된 스펙·설계 문서는 커밋 금지",
    "- 스펙 문서 작성 후 다음 단계로 자동 진행하지 말고, 사용자가 스펙 문서를 검토·승인한 뒤에 진행",
  ],
  "superpowers:writing-plans": [
    "writing-plans 진행 규칙(아래 규칙이 스킬 기본 지침보다 우선):",
    "- 대상 플랜 문서(docs/superpowers/plans/)가 이미 있으면 통째로 다시 쓰지 말고 읽어서 검토·보강",
    "- 스펙 문서의 시작 HEAD를 플랜 문서에 옮겨 적음. 그 전에 git rev-parse release로 스펙 기록 뒤 release가 움직였는지 보고, 움직였으면 작업 브랜치를 release 최신으로 올린 뒤(git merge --ff-only release) 두 문서의 시작 HEAD와 그 사이 바뀐 경로·규칙을 고침",
    '- 플랜 문서를 쓴 뒤 "계획 검토"·"실행 방식 선택"을 묻지 말고 같은 턴에 subagent-driven-development로 구현 시작(사용자 검토는 스펙 문서에서만 받음)',
    '- 각 태스크에 "적용 스킬"과 그 SKILL.md 경로를 명시. 스킬명은 외워 쓰지 말고 사용 가능한 스킬 목록에서 description으로 확인 (예: JVM 유닛 테스트 unit-test, Fragment 계측 테스트 ui-test, Compose 화면 compose, 커밋 commit)',
    "- 플랜 문서는 git add·커밋 금지",
  ],
  "superpowers:subagent-driven-development": [
    "구현 단계 진행 규칙(아래 규칙이 스킬 기본 지침보다 우선):",
    '- 태스크를 서브에이전트에 맡길 때 플랜에 명시된 "적용 스킬"의 SKILL.md 경로를 프롬프트에 포함. 명시가 없어도 description이 태스크와 맞는 스킬이 있으면 포함',
    "- 스펙·플랜 문서(docs/superpowers/)는 git add·커밋 금지",
  ],
  "superpowers:finishing-a-development-branch": [
    "브랜치 마무리 규칙(아래 규칙이 스킬 기본 지침보다 우선, 출처 CLAUDE.md git 절과 merge·handoff 스킬):",
    '- 옵션 메뉴를 제시하지 말 것. 먼저 merge 스킬 "머지하는 때"로 지금 병합할지 판정(규칙·모드·플러그인만 바꾼 브랜치는 시험을 통과하면 지시 없이 병합). 병합할 때가 아니면 squash 스킬 기준으로 필요한 스쿼시까지 한 뒤 워크트리에 머문 채 검증 결과와 .claude/references/output-rules.md "커밋·스쿼시·머지·푸시 보고" 절의 반영 상태 묶음만 보고',
    '- 머지를 시키는 말이나 "마무리해줘"를 받았거나 자동 머지 조건을 채웠으면 묻지 말고 release 병합 후 같은 흐름에서 작업 워크트리와 브랜치까지 삭제',
    "- 이어서 할 수 있게 멈추라는 마무리(작업 인계)는 병합하지 않고 handoff 스킬을 따름",
    "- 머지와 워크트리·브랜치 정리는 merge 스킬을 따름",
  ],
  "superpowers:using-git-worktrees": [
    "워크트리 규칙(아래 규칙이 스킬 기본 지침보다 우선, 출처 CLAUDE.md git 절):",
    "- 워크트리는 release에서 분기해 .claude/worktrees/<주제>에 생성: 기본 체크아웃이 release면 git pull --ff-only origin release로 원격과 맞춘 뒤(실패하면 로컬 release에서 분기하고 알림) git worktree add -b <브랜치> .claude/worktrees/<주제> release 후 EnterWorktree(path)",
    "- EnterWorktree(name)은 origin 기본 브랜치(master)에서 분기하므로 쓰지 않음. orca worktree create(최상위 워크트리)도 쓰지 않음",
  ],
};

let raw = "";
process.stdin.setEncoding("utf8");
process.stdin.on("data", (chunk) => {
  raw += chunk;
});
process.stdin.on("end", () => {
  let payload;
  try {
    payload = JSON.parse(raw);
  } catch {
    process.exit(0);
  }

  // 대상 단계 스킬이 아니면 아무것도 주입하지 않음
  const lines = contextBySkill[payload?.tool_input?.skill];
  if (!lines) {
    process.exit(0);
  }

  process.stdout.write(
    JSON.stringify({
      hookSpecificOutput: {
        hookEventName: "PreToolUse",
        additionalContext: lines.join("\n"),
      },
    }),
  );
  process.exit(0);
});
