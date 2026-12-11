---
name: super-flow
description: 새 기능 개발이나 여러 화면·파일의 동작·디자인 변경을 시작할 때, 아래 팀 규칙을 컨텍스트로 삼아 superpowers:brainstorming 스킬을 호출하는 래퍼. 설계(brainstorming) → 계획(writing-plans) → 서브에이전트 구현 → 테스트 코드 검증 → 커밋 스쿼시로 이어지며, 권장안은 질문 없이 채택하고 설계·계획 문서는 .md로 만들되 커밋하지 않는다. 사용자가 "새 기능 만들자", "○○ 화면/기능 개발 시작", "기능을 처음부터 진행해줘"처럼 새 기능·화면 개발을 통째로 맡기거나, "누를 수 있어 보이게 앱 전체 수정해줘"처럼 기존 화면 여러 곳의 동작·디자인 변경을 맡길 때 사용한다. 단순 버그 수정이나 단일 파일 변경에는 쓰지 않는다.
---

# super-flow

새 기능 개발과 여러 화면·파일에 걸친 동작·디자인 변경의 출발점이다. 사용자의 요청을 그대로 입력으로 삼아, 아래 적용 규칙을 함께 전달하며 `superpowers:brainstorming` 스킬을 호출한다. brainstorming은 설계 → 계획(`superpowers:writing-plans`) → 구현(`superpowers:subagent-driven-development`) → 완료로 이어진다.

단계마다 지킬 규칙은 `.claude/hooks/skill-context.mjs`가 그 단계 스킬(brainstorming·writing-plans·subagent-driven-development)을 부를 때 주입하고, 작업 전반에는 `CLAUDE.md`가 적용된다. 여기에는 그 두 자리에 없는 규칙만 둔다.

## 적용 규칙

brainstorming부터 기능 완성까지 지키며, 하위 스킬의 기본 동작보다 우선한다.

1. 의도·요구사항이 모호해 권장안을 세울 수 없어 부득이 질문할 때는 `PushNotification`으로 알린다.
2. 탐색·검토 등 독립적인 작업도 서브에이전트로 진행한다.
3. 설계 문서에 "이후 `superpowers:writing-plans` 스킬로 계획을 진행한다"는 내용을 적는다.
4. 모든 작업이 끝나면 구현 중 쌓인 커밋을 스쿼시하되, 하나의 커밋으로 몰지 않고 변경 성격(기능·테스트·리팩터링 등)에 따라 여러 커밋으로 나눈다.
