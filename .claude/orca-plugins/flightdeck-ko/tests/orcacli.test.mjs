// 한국어 사본: Orca CLI 찾기(orcacli.mjs의 binary) 테스트
// - Windows는 Orca.exe 옆 resources/bin/orca.exe를 찾고 로그인 셸을 부르지 않음
// - macOS는 원본 순서(설치 경로 → 로그인 셸) 그대로
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { join, dirname } from 'node:path';
import { createOrcaCli, windowsCandidates } from '../src/orcacli.mjs';

const WIN_EXE = join('C:', 'Users', 'me', 'AppData', 'Local', 'Programs', 'orca', 'Orca.exe');
const WIN_CLI = join(dirname(WIN_EXE), 'resources', 'bin', 'orca.exe');

// exec 호출을 기록하고 정한 결과를 돌려주는 가짜
function fakeExec(reply = () => [null, '', '']) {
  const calls = [];
  const exec = (file, args, opts, cb) => { calls.push({ file, args }); cb(...reply(file, args)); };
  return { exec, calls };
}

test('test_01_Windows에서_앱에_딸린_orca_exe를_찾음', async () => {
  // Given: Windows, Orca.exe 옆에 resources/bin/orca.exe가 있음
  const { exec, calls } = fakeExec();
  const cli = createOrcaCli({ exec, platform: 'win32', execPath: WIN_EXE, env: {}, exists: (p) => p === WIN_CLI });

  // When: CLI 경로를 찾음
  const bin = await cli.binary();

  // Then: orca.exe를 쓰고 로그인 셸은 부르지 않음
  assert.equal(bin, WIN_CLI);
  assert.equal(calls.length, 0);
});

test('test_02_Windows에서_orca_exe가_없으면_셸_없이_못_찾음으로_끝남', async () => {
  // Given: Windows, 후보 파일이 하나도 없음
  const { exec, calls } = fakeExec();
  const logs = [];
  const cli = createOrcaCli({ exec, log: (m) => logs.push(m), platform: 'win32', execPath: WIN_EXE, env: {}, exists: () => false });

  // When: 명령을 실행함
  const r = await cli.run(['terminal', 'list']);

  // Then: /bin/zsh를 부르지 않고 실패로 돌려주며 로그를 남김
  assert.equal(r.ok, false);
  assert.equal(calls.length, 0);
  assert.match(logs[0], /not found/);
});

test('test_03_Windows에서_찾은_orca_exe로_명령을_실행함', async () => {
  // Given: Windows, orca.exe가 JSON 결과를 돌려줌
  const { exec, calls } = fakeExec(() => [null, JSON.stringify({ ok: true, result: { terminals: [] } }), '']);
  const cli = createOrcaCli({ exec, platform: 'win32', execPath: WIN_EXE, env: {}, exists: (p) => p === WIN_CLI });

  // When: 터미널 목록을 읽음
  const r = await cli.run(['terminal', 'list']);

  // Then: orca.exe에 --json을 붙여 실행하고 result를 돌려줌
  assert.deepEqual(calls, [{ file: WIN_CLI, args: ['terminal', 'list', '--json'] }]);
  assert.deepEqual(r, { ok: true, result: { terminals: [] } });
});

test('test_04_macOS는_설치_경로가_없으면_로그인_셸로_찾음', async () => {
  // Given: macOS, 설치 경로 후보는 없고 로그인 셸이 경로를 알려 줌
  const found = '/Users/me/bin/orca';
  const { exec, calls } = fakeExec((file) => (file === '/bin/zsh' ? [null, `${found}\n`, ''] : [null, '', '']));
  const cli = createOrcaCli({ exec, platform: 'darwin', execPath: '/Applications/Orca.app/Contents/MacOS/Orca', env: {}, exists: (p) => p === found });

  // When: CLI 경로를 찾음
  const bin = await cli.binary();

  // Then: 원본처럼 /bin/zsh -lc 로 찾은 경로를 씀
  assert.equal(bin, found);
  assert.deepEqual(calls, [{ file: '/bin/zsh', args: ['-lc', 'command -v orca'] }]);
});

test('test_05_macOS는_Windows_후보를_보지_않음', async () => {
  // Given: macOS, Windows 후보 경로만 있다고 답하는 exists
  const { exec } = fakeExec(() => [new Error('no zsh'), '', '']);
  const winOnly = windowsCandidates('/Applications/Orca.app/Contents/MacOS/Orca');
  const cli = createOrcaCli({ exec, platform: 'darwin', execPath: '/Applications/Orca.app/Contents/MacOS/Orca', env: {}, exists: (p) => winOnly.includes(p) });

  // When: CLI 경로를 찾음
  const bin = await cli.binary();

  // Then: Windows 후보를 쓰지 않음
  assert.equal(bin, null);
});
