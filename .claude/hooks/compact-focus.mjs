// Claude Code PreCompact hook (Mac/Windows 공통)
// 표준 출력이 압축 요약 지시로 쓰이는 점을 이용해, 자동 압축에도 요약에 남길 초점을 고정
// 수동 `/compact <지시>`의 지시가 훅 출력과 합쳐지는지 대체되는지 문서에 없어, 사용자 지시를 맨 앞에 다시 실어 어느 쪽이든 남게 함
// 원본은 사용자 레벨 ~/.claude/hooks/compact-focus.py(upstream-sync 스킬 sources.json의 user-compact-focus)

import fs from "node:fs";
import os from "node:os";
import path from "node:path";

const focus = `요약에는 아래를 빠짐없이, 원문 그대로 구체적으로 남긴다.
1. 사용자가 맡긴 작업과 지금 진행 중인 단계, 남은 할 일(순서대로)
2. 사용자가 확정한 결정과 교정한 내용(뒤집지 않도록 이유까지)
3. 수정 중이거나 수정한 파일의 절대 경로와 무엇을 바꿨는지, 아직 커밋하지 않은 변경
4. 디버깅 중이면 정확한 오류 문구·실패한 테스트 이름, 시도한 가설과 각 결과, 다음에 확인할 것
5. 실행 환경(기기·계정·워크트리·브랜치)과 이미 확인한 함정
6. 사용자에게 묻고 답을 기다리는 질문
이미 끝나 다시 쓸 일이 없는 탐색 출력(긴 로그·파일 덤프)은 결론만 남긴다.`;

/**
 * 사용자 레벨 설정에 같은 훅이 이미 등록됐는지 여부
 *
 * 사용자 레벨 훅이 있는 PC에서는 두 훅이 모두 돌아 같은 지시가 두 번 실리므로 이 훅은 출력을 생략.
 */
function registeredAtUserLevel() {
  try {
    const settings = fs.readFileSync(path.join(os.homedir(), ".claude", "settings.json"), "utf8");
    return settings.includes("compact-focus");
  } catch {
    return false;
  }
}

function main() {
  if (registeredAtUserLevel()) {
    return;
  }
  let payload = {};
  try {
    payload = JSON.parse(fs.readFileSync(0, "utf8"));
  } catch {
    payload = {};
  }
  const userInstructions = (payload.custom_instructions ?? "").trim();
  if (userInstructions !== "") {
    console.log(`사용자 지시(가장 우선): ${userInstructions}\n`);
  }
  console.log(focus);
}

main();
