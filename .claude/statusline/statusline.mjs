#!/usr/bin/env node
// 상태 표시줄 진입점: claude-hud 출력 뒤에 로그인 계정 줄 추가
//
// claude-hud에는 로그인 계정 표시 항목이 없고 customLine은 고정 문자열만 받아 이 스크립트로 감쌈.
// HUD를 자식 프로세스로 띄우지 않고 같은 프로세스에서 main()을 불러 갱신마다 node를 하나만 씀.
// install.mjs가 ~/.claude/statusline/statusline.mjs로 복사해 statusLine 명령으로 등록함.

import { existsSync, readFileSync } from "node:fs";
import { homedir } from "node:os";
import path from "node:path";
import { pathToFileURL } from "node:url";

const HOME = homedir();
const HUD_ENTRY = path.join(HOME, ".claude", "plugins", "marketplaces", "claude-hud", "dist", "index.js");
// Claude Code는 CLAUDE_CONFIG_DIR가 있으면 그 폴더의 .claude.json에 로그인 계정을 기록함
const CLAUDE_CONFIG = path.join(process.env.CLAUDE_CONFIG_DIR ?? HOME, ".claude.json");

const DIM = "\x1b[2m";
const RESET = "\x1b[0m";
const VERTEX_COLOR = "\x1b[94m";

/**
 * Vertex 세션 배지
 *
 * Vertex 세션은 구독 계정 자격증명을 쓰지 않는데도 ~/.claude.json의 oauthAccount가 남아 있어
 * 이메일만 그리면 구독 계정 세션과 구분되지 않음. 그래서 계정보다 먼저 판정함.
 * settings.json의 env가 claude 프로세스를 거쳐 상태 표시줄 자식 프로세스까지 상속됨.
 */
function vertexTag() {
  const flag = process.env.CLAUDE_CODE_USE_VERTEX;
  if (!flag || ["0", "false"].includes(flag.toLowerCase())) {
    return null;
  }
  const project = process.env.ANTHROPIC_VERTEX_PROJECT_ID;
  return `${VERTEX_COLOR}☁️ vertex${project ? ` ${project}` : ""}${RESET}`;
}

/**
 * 로그인 계정(이메일) 배지
 *
 * ~/.claude.json이 갱신 중이라 파싱에 실패하면 그 갱신 주기만 배지를 생략함.
 */
function accountTag() {
  const vertex = vertexTag();
  if (vertex) {
    return vertex;
  }
  try {
    const email = JSON.parse(readFileSync(CLAUDE_CONFIG, "utf8"))?.oauthAccount?.emailAddress;
    if (!email) {
      return null;
    }
    return `${DIM}👤 ${email}${RESET}`;
  } catch {
    return null;
  }
}

// HUD 출력(main()이 console.log로 줄마다 출력, 오류는 자체 처리)
if (existsSync(HUD_ENTRY)) {
  try {
    const { main } = await import(pathToFileURL(HUD_ENTRY).href);
    await main();
  } catch (error) {
    console.log(`[statusline] claude-hud 실행 실패: ${error instanceof Error ? error.message : error}`);
  }
}

// 계정 줄
const tag = accountTag();
if (tag) {
  console.log(`${RESET}${tag}`);
}
