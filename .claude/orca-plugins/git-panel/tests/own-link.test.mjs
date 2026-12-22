// 단독 diff 탭의 링크 파일(hosts/orca/tab.mjs `own`): 실행은 `node --test .claude/orca-plugins/git-panel/tests/*.test.mjs`
import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createTabs, pruneLinks, LINKS_REL } from '../hosts/orca/tab.mjs';

const A = 'a'.repeat(40), B = 'b'.repeat(40);
const commit = (file, hash = A) => ({ name: 'diff', args: { kind: 'commit', commit: hash, path: file } });
const local = (file) => ({ name: 'diff', args: { kind: 'local', path: file } });

/** 메인 체크아웃과 연결된 워크트리가 있는 임시 저장소, 가짜 Orca 호스트 */
function setup(t, { refuse = false } = {}) {
  const base = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'git-panel-own-')));
  t.after(() => fs.rmSync(base, { recursive: true, force: true }));
  const main = path.join(base, 'main'), wt = path.join(base, 'wt'), gitdir = path.join(main, '.git', 'worktrees', 'wt');
  fs.mkdirSync(gitdir, { recursive: true });
  fs.mkdirSync(path.join(base, 'plain'));
  fs.writeFileSync(path.join(main, '.git', 'HEAD'), 'ref: refs/heads/main\n');
  fs.writeFileSync(path.join(gitdir, 'commondir'), '../..\n');
  fs.mkdirSync(wt);
  fs.writeFileSync(path.join(wt, '.git'), `gitdir: ${gitdir}\n`);
  const opened = [];
  const workspaces = [['main', main], ['wt', wt], ['plain', path.join(base, 'plain')]].map(([id, p]) => ({ id, name: id, path: p, hostId: 'local' }));
  const host = { call: async (method, args) => {
    if (method === 'workspace.list') return { workspaces };
    if (refuse) throw Object.assign(new Error('refused'), { code: 'not_supported' });
    opened.push(args);
    return {};
  } };
  const tabs = createTabs({ host, home: { readJson: (n, d) => d, writeJson() {} }, bridge: { broadcast() {} } });
  const own = (opener, repo = main, workspaceId = 'main') => tabs.own({ workspaceId, repo, opener });
  const read = (r, root = main) => JSON.parse(fs.readFileSync(path.join(root, r.path), 'utf8'));
  return { main, wt, opened, own, read, links: (root = main) => fs.readdirSync(path.join(root, LINKS_REL)).sort() };
}

test('커밋 diff는 파일 이름과 해시로 이름 지은 링크를 쓰고 그 파일을 엶', async (t) => {
  const s = setup(t);
  const r = await s.own(commit('src/Foo.kt'));
  assert.deepEqual(r, { taken: true, path: '.git-panel/links/Foo.kt @aaaaaaaa.gitpanel' });
  assert.deepEqual(s.opened, [{ workspaceId: 'main', path: r.path }]);
  const link = s.read(r);
  assert.equal(link.view, 'diff');
  assert.equal(link.repo, s.main);
  assert.equal(link.opener.args.commit, A);
});

test('같은 diff를 다시 열면 같은 링크, 다른 커밋과 다른 폴더의 같은 이름은 다른 링크', async (t) => {
  const s = setup(t);
  const first = await s.own(commit('src/a/Foo.kt'));
  assert.equal((await s.own(commit('src/a/Foo.kt'))).path, first.path);
  assert.equal(s.links().length, 1);
  await s.own(commit('src/a/Foo.kt', B));
  const other = await s.own(commit('src/b/Foo.kt'));
  assert.equal(path.basename(other.path), 'Foo.kt (b) @aaaaaaaa.gitpanel');
  assert.equal(s.read(first).opener.args.path, 'src/a/Foo.kt');
  assert.equal((await s.own(commit('src/b/Foo.kt'))).path, other.path);
  assert.equal(s.links().length, 3);
});

test('로컬 변경은 워크트리마다 다른 링크, 커밋은 어느 워크트리에서 열어도 같은 링크', async (t) => {
  const s = setup(t);
  const inMain = await s.own(local('Foo.kt'));
  const inWt = await s.own(local('Foo.kt'), s.wt);
  assert.equal(path.basename(inMain.path), 'Foo.kt @local.gitpanel');
  assert.notEqual(inWt.path, inMain.path);
  assert.equal(s.read(inWt).repo, s.wt);
  const c = await s.own(commit('Foo.kt'));
  assert.equal((await s.own(commit('Foo.kt'), s.wt)).path, c.path);
});

test('링크가 가리키던 워크트리가 사라졌으면 지금 저장소로 다시 씀', async (t) => {
  const s = setup(t);
  await s.own(commit('Foo.kt'), s.wt);
  fs.rmSync(s.wt, { recursive: true });
  assert.equal(s.read(await s.own(commit('Foo.kt'))).repo, s.main);
});

test('gitdiff_link.py가 만든 같은 커밋의 링크는 고치지 않고 다시 씀', async (t) => {
  const s = setup(t);
  const dir = path.join(s.main, LINKS_REL), text = JSON.stringify({ view: 'diff', opener: { name: 'diff', args: { kind: 'commit', commit: A, path: 'Foo.kt', files: ['Foo.kt', 'Bar.kt'] } } });
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'Foo.kt @aaaaaaaa.gitpanel'), text);
  const r = await s.own(commit('Foo.kt'));
  assert.equal(fs.readFileSync(path.join(s.main, r.path), 'utf8'), text);
});

test('워크트리 작업 공간에서는 그 폴더에 두고 공용 info/exclude에 한 줄만 더함', async (t) => {
  const s = setup(t);
  await s.own(local('Foo.kt'), s.wt, 'wt');
  await s.own(local('Bar.kt'), s.wt, 'wt');
  await s.own(local('Bar.kt'));
  assert.equal(s.links(s.wt).length, 2);
  const lines = fs.readFileSync(path.join(s.main, '.git', 'info', 'exclude'), 'utf8').split('\n').filter((l) => l === '/.git-panel/');
  assert.equal(lines.length, 1);
});

test('최근 40개만 남기고 Git 로그 링크와 방금 연 링크는 지우지 않음', (t) => {
  const s = setup(t);
  const dir = path.join(s.main, LINKS_REL);
  fs.mkdirSync(dir, { recursive: true });
  const add = (name, age) => { const f = path.join(dir, name); fs.writeFileSync(f, '{}'); const at = new Date(Date.now() - age * 1000); fs.utimesSync(f, at, at); };
  for (let i = 0; i < 45; i++) add(`F${i} @local.gitpanel`, i);
  add('log-aaaaaaaa.gitpanel', 999);
  pruneLinks(dir, 'F44 @local.gitpanel');
  const left = s.links();
  assert.equal(left.length, 42);
  assert.ok(left.includes('F39 @local.gitpanel') && !left.includes('F40 @local.gitpanel'));
  assert.ok(left.includes('F44 @local.gitpanel') && left.includes('log-aaaaaaaa.gitpanel'));
});

test('스태시와 두 리비전 비교도 받고, 모르는 opener와 저장소가 아닌 폴더는 거절', async (t) => {
  const s = setup(t);
  const stash = { name: 'diff', args: { kind: 'stash', stash: B, rev: B, ref: 'Stash@{0}', path: 'Foo.kt', changes: [{ path: 'Foo.kt', status: 'M' }] } };
  assert.equal(path.basename((await s.own(stash)).path), 'Foo.kt @stash-bbbbbbbb.gitpanel');
  const texts = { name: 'texts', args: { path: 'Foo.kt', left: { at: { path: 'Foo.kt', rev: A } }, right: { at: { path: 'Foo.kt', worktree: true } } } };
  assert.equal(path.basename((await s.own(texts)).path), 'Foo.kt @aaaaaaaa..local.gitpanel');
  assert.equal((await s.own({ name: 'history', args: { path: 'Foo.kt' } })).reason, 'opener');
  assert.equal((await s.own(commit('Foo.kt'), path.join(s.main, 'none'))).reason, 'repo');
  assert.equal((await s.own(commit('Foo.kt'), s.main, 'gone')).reason, 'workspace');
  assert.equal((await s.own(commit('Foo.kt'), s.main, 'plain')).reason, 'folder');
  assert.equal((await setup(t, { refuse: true }).own(commit('Foo.kt'))).reason, 'editor');
});
