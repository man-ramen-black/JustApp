// Runs Orca's own command line (`orca ...`) for the things a plugin cannot do through the host API:
// terminal splits, built-in browser tabs, the phone simulator and computer use.
// Commands run with the workspace's folder as the working directory, because the CLI picks
// "the current workspace" from there.
import { existsSync } from 'node:fs';
import { homedir } from 'node:os';
import { dirname, join } from 'node:path';

const CANDIDATES = ['/usr/local/bin/orca', '/opt/homebrew/bin/orca', join(homedir(), '.local', 'bin', 'orca')];

/**
 * 한국어 사본: Windows 설치본의 CLI 후보. 위 macOS 경로가 없고 `/bin/zsh`도 없어 원본은 CLI를 찾지 못함
 * (플러그인 로그: `orca command line not found`, 네트워크 보기의 오케스트레이션 묶음과 워커 작업 제목이 빠짐).
 * 플러그인 워커는 Orca.exe가 Node 모드로 돌리므로 그 옆 `resources/bin/orca.exe`가 앱에 딸린 CLI.
 * PATH의 `orca.cmd`는 셸 없이 `execFile`로 실행할 수 없어 후보에 넣지 않음
 */
export function windowsCandidates(execPath = process.execPath) {
  return [join(dirname(execPath), 'resources', 'bin', 'orca.exe')];
}

export function createOrcaCli({ exec, log = () => {}, configured = () => null, exists = existsSync, env = process.env, platform = process.platform, execPath = process.execPath }) {
  let found = null;

  const execP = (file, args, opts) => new Promise((resolve) => {
    exec(file, args, { timeout: 60_000, maxBuffer: 4 * 1024 * 1024, ...opts }, (err, stdout = '', stderr = '') => {
      resolve({ ok: !err, stdout: String(stdout), stderr: String(stderr), err });
    });
  });

  // deck.vrx `orca-cli`, then ORCA_CLI_COMMAND, then the usual install places, then the login shell.
  async function binary() {
    const pinned = configured();
    if (pinned) return pinned;
    if (found) return found;
    if (env.ORCA_CLI_COMMAND && exists(env.ORCA_CLI_COMMAND)) return (found = env.ORCA_CLI_COMMAND);
    // 한국어 사본: Windows는 앱에 딸린 orca.exe만 찾고, 없는 `/bin/zsh`는 부르지 않음
    if (platform === 'win32') {
      for (const c of windowsCandidates(execPath)) if (exists(c)) return (found = c);
      return null;
    }
    for (const c of CANDIDATES) if (exists(c)) return (found = c);
    const r = await execP('/bin/zsh', ['-lc', 'command -v orca'], {});
    const path = r.stdout.trim().split('\n').pop();
    if (r.ok && path && exists(path)) return (found = path);
    return null;
  }

  // Run one command with --json. Resolves { ok, result } where result is the CLI's `result` object.
  async function run(args, { cwd } = {}) {
    const bin = await binary();
    if (!bin) {
      log('orca command line not found: in Orca use Settings → install the "orca" command, or set @deck <id> orca-cli = "/path/to/orca"');
      return { ok: false, result: null };
    }
    const r = await execP(bin, [...args, '--json'], { cwd: cwd || homedir() });
    let body = null;
    try { body = JSON.parse(r.stdout); } catch {}
    if (!r.ok || body?.ok === false) {
      const why = body?.error?.message ?? r.stderr.trim() ?? r.err?.message;
      log(`orca ${args.slice(0, 2).join(' ')} failed: ${String(why).slice(0, 300)}`);
      return { ok: false, result: body?.result ?? null };
    }
    return { ok: true, result: body?.result ?? null };
  }

  return { run, binary };
}
