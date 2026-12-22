/* The page of an Orca panel (hosts/orca/panels/*.html; hosts/orca/README.md).
   <script src="../ui-files.js"></script><script src="../panel.js" data-view="commit|log|branches|" data-ui="../../../ui/">
   1. adds ui/index.html's stylesheets and scripts (hosts/orca/ui-files.js, generated from it) with ui/host/orca.js in
      place of the standalone host, in order, git/boot.js held back;
   2. connects to the worker and asks it for the focused workspace (a local folder, or why there is none);
   3. starts the UI the way ui/index.html?view=…&repo=… does, then follows Orca's `workspace.changed`.
   No repository (nothing focused, a remote workspace, no match) is the picker page with a message saying why;
   a folder that is not a repository is the picker's own "Not a Git repository" state. Another path is never tried. */
(function () {
  'use strict';
  // The product name a user reads under Orca and the prefix of the panels' localStorage keys (hosts/orca/README.md
  // "Identity"; the worker's are in product.mjs). Handed to the UI before it loads (ui/host/product.js lists the fields).
  const PRODUCT = 'Hay Git';
  const STORAGE_PREFIX = 'git-panel:';
  // where a problem report goes: the new-issue page of the plugin's public repository (orca-plugin.json `repository`)
  const ISSUES = 'https://github.com/omerfarukgzr/orca-git-plugin/issues/new';
  // (ui/git/report.js fills that page from `title` and `body`: how the link is spelled and how long it may be is there)
  const pre = (window.Git = window.Git || {});
  pre.host = Object.assign(pre.host || {}, { product: PRODUCT, storagePrefix: STORAGE_PREFIX });
  const me = document.currentScript;
  // `editor`: the custom editor frame (panels/editor.html); its document says which view it is (see start())
  let view = (me && me.dataset.view) || '';
  const editor = view === 'editor';
  if (editor) view = '';
  const ui = (me && me.dataset.ui) || '../../../ui/';
  // This folder, named from the UI folder. Not from `me.src`: in the running Orca (1.4.255) a frame's script `src`
  // reads as a path from the plugin root ("hosts/orca/panel.js"), which does not resolve from the page.
  const here = '../hosts/orca/';
  const files = window.OrcaPanelFiles;
  const app = document.getElementById('app');
  const say = (text) => { if (app) { app.textContent = text; app.className = 'orca-note'; } };
  if (!files) { say(PRODUCT + ': hosts/orca/ui-files.js is missing'); return; }
  if (document.body) document.body.classList.add('g-root');

  // Orca's frame refuses part of a big burst of file requests (seen in the real app: one of ~80 scripts fired `error`
  // while the same URL answered 200 a moment later). So an assembled plugin (tools/orca-paket.mjs) carries one
  // stylesheet and one script (`files.bundle`); without a bundle the files are asked for one after another. A load that
  // fails is tried again before it counts.
  const bundle = files.bundle || null;
  // The host's own look (hosts/orca/look/): Orca's interface font (Geist) and its explorer's file icons, which Orca
  // gives plugins no API for. The icons' script comes before the UI so Git.host.fileIcon is the host's.
  const LOOK = { css: here + 'look/look.css', scripts: [here + 'look/file-icons-data.js', here + 'look/file-icons.js'] };
  (bundle ? [bundle.css] : files.css).concat(LOOK.css).forEach((href) => {
    const l = document.createElement('link');
    l.rel = 'stylesheet';
    l.href = ui + href;
    document.head.appendChild(l);
  });
  const once = (src) => new Promise((resolve, reject) => {
    const s = document.createElement('script');
    s.src = /^[a-z]+:/i.test(src) ? src : ui + src;
    s.async = false;
    s.onload = () => resolve();
    s.onerror = () => { s.remove(); reject(new Error('cannot load ' + src)); };
    document.body.appendChild(s);
  });
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const load = (src) => once(src).catch(() => wait(150).then(() => once(src))).catch(() => wait(600).then(() => once(src)));
  const scripts = LOOK.scripts.concat(bundle ? [bundle.js] : ['host/orca.js'].concat(files.scripts.filter((s) => s !== 'git/boot.js')));
  // A script that still does not load: say what Orca answers for it (a changed file, a limit), so the message is
  // useful without DevTools.
  const why = (src) => fetch(ui + src).then((r) => r.text().then((t) => ' [' + r.status + ' ' + r.statusText + '] ' + t.slice(0, 200)), (e) => ' [' + (e && e.message) + ']');
  scripts.reduce((p, src) => p.then(() => load(src)), Promise.resolve()).then(start, (e) => {
    say(PRODUCT + ': ' + e.message);
    const m = /^cannot load (.+)$/.exec(e.message);
    if (m) why(m[1]).then((t) => say(PRODUCT + ': ' + e.message + t));
  });

  /** The editor frame's document: the diff marker ({"view":"diff"}) → 'diff'; empty or anything else → 'git'. */
  // diff 링크 파일(scripts/gitdiff_link.py)이 적은 opener, 있으면 이 탭은 그 diff만 보임(editor.js)
  const LINK_OPENERS = ['diff', 'texts'];
  let linkOpener = null;
  // 단독 탭(tab.mjs `own`)의 링크 파일은 저장소도 적음, 있으면 이 탭은 작업 공간이 바뀌어도 그 저장소에 고정됨
  let linkRepo = null;
  // Git 로그 링크 파일(scripts/gitlog_link.py)이 적은 저장소·커밋, 있으면 이 탭은 그 저장소에 고정되고 Log에서 그 커밋을 선택(revealLinkCommit)
  let linkLog = null;
  // Windows는 링크의 저장소가 드라이브 경로(`C:/Users/…`, git rev-parse 출력)라 `/`로 시작하지 않음
  const ABSOLUTE_REPO = /^(\/|[A-Za-z]:[\\/])/;
  function documentKind() {
    let doc = null;
    try { doc = window.orca && window.orca.document; } catch (e) { doc = null; }
    if (!doc || typeof doc.get !== 'function') return Promise.resolve('git');
    const read = Promise.resolve().then(() => doc.get()).then((d) => {
      const text = d && d.content && typeof d.content.text === 'string' ? d.content.text.trim() : '';
      if (!text) return 'git';
      try {
        const v = JSON.parse(text);
        if (v && v.view === 'diff' && v.opener && LINK_OPENERS.indexOf(v.opener.name) >= 0 && v.opener.args && typeof v.opener.args === 'object') {
          linkOpener = { name: v.opener.name, args: v.opener.args };
          if (typeof v.repo === 'string' && ABSOLUTE_REPO.test(v.repo)) linkRepo = v.repo;
        }
        if (v && v.view === 'log' && typeof v.commit === 'string' && /^[0-9a-f]{40,64}$/.test(v.commit) && typeof v.repo === 'string' && ABSOLUTE_REPO.test(v.repo)) linkLog = { commit: v.commit, repo: v.repo };
        return v && v.view === 'diff' ? 'diff' : 'git';
      } catch (e) { return 'git'; }
    }, () => 'git');
    return Promise.race([read, new Promise((r) => setTimeout(() => r('git'), 4000))]);
  }

  const MARK = 'orca:no-repository';
  let search = null;                      // the query the UI must see when the frame refuses to change its URL

  function setQuery(repo) {
    const q = new URLSearchParams();
    if (view) q.set('view', view);
    q.set('repo', repo);
    const want = '?' + q.toString();
    try { history.replaceState(history.state, '', location.pathname + want); } catch (e) { /* Orca's frame may refuse */ }
    if (location.search === want) { search = null; return; }
    if (search === null && !window.URLSearchParams.__gitPanel) {
      // workbench.js reads view and repo with `new URLSearchParams(location.search)`; answer with ours.
      const Real = window.URLSearchParams;
      const Params = class extends Real { constructor(init) { super(search !== null && init === location.search ? search : init); } };
      Params.__gitPanel = true;
      window.URLSearchParams = Params;
    }
    search = want;
  }

  async function start() {
    const Git = window.Git;
    Git.host.product = PRODUCT;
    if (editor) view = (await documentKind()) === 'diff' ? 'tab' : '';
    if (view === 'tab' && linkOpener) Git.host.linkOpener = linkOpener;
    // Git 로그 링크 탭은 Log 자리(커밋 선택, Changed Files)와 가운데 탭을 링크마다 따로 기억(ui/git/log-place.js, keepEditorTabs)
    if (linkLog) Git.host.placeScope = 'link:' + linkLog.commit;
    Git.addTR({
      'No workspace is focused in Orca.': 'Orca\'da odaklanmış bir çalışma alanı yok.',
      'The workspace {0} is on another host ({1}). {2} opens local repositories only.': '{0} çalışma alanı başka bir makinede ({1}). {2} yalnız yerel depoları açar.',
      'Orca does not list the folder of the workspace {0}.': '{0} çalışma alanının klasörü Orca\'nın listesinde yok.',
      'Several workspaces are called {0}; {1} cannot tell which folder is meant.': 'Birden çok çalışma alanının adı {0}; hangi klasör olduğu anlaşılamıyor.',
      'Orca did not tell which workspace is focused ({0}).': 'Orca odaklanmış çalışma alanını söylemedi ({0}).',
      'Cannot reach the {0} worker of Orca.': 'Orca\'daki {0} işçisine ulaşılamıyor.',
      'Which project are you in?': 'Hangi projedesin?',
      'Orca has {1} workspaces called "{0}" and does not tell plugins which one is open. Pick the project you are working in now. It is remembered; the project name at the top of the panel changes it.':
        'Orca\'da adı "{0}" olan {1} çalışma alanı var ve Orca, hangisinin açık olduğunu eklentilere bildirmiyor. Şu an çalıştığın projeyi seç. Seçimin hatırlanır; panelin üstündeki proje adına tıklayıp değiştirebilirsin.',
      'Shown project. Click to pick another one.': 'Gösterilen proje. Başkasını seçmek için tıkla.',
      '{0} opened': '{0} açıldı',
      'Orca has {1} workspaces called {0} and does not tell which one is focused. The one picked last time was opened.':
        'Orca\'da adı {0} olan {1} çalışma alanı var ve Orca hangisinin açık olduğunu söylemiyor. Geçen sefer seçilen açıldı.',
      'Change…': 'Değiştir…',
      'Orca asks first: choose Open.': 'Önce Orca sorar: Open\'ı seç.',
      'In Orca, open Settings → Plugins, choose ⋯ → Refresh catalogs, then press Update on {0}.':
        'Orca\'da Settings → Plugins sayfasını aç, ⋯ → Refresh catalogs\'u seç, sonra {0} satırında Update\'e bas.',
    });
    const t = (...a) => Git.t(...a);
    let pictures = false;
    try {
      const hello = await Git.orca.start(view);
      // the plugin's version, for the Options menu's last row (ui/git/options.js)
      if (hello && hello.about && typeof hello.about.version === 'string') Git.host.version = hello.about.version.slice(0, 40);
      // the worker can put a report's screenshot on the clipboard (hosts/orca/picture.mjs: macOS)
      pictures = !!(hello && hello.about && hello.about.pictures === true);
    } catch (e) { say(t('Cannot reach the {0} worker of Orca.', PRODUCT)); return; }

    // Updates (ui/git/update.js; the worker reads the channel, hosts/orca/update.mjs): a newer release is a dot on the
    // Options button and a row in its menu; below the channel's minimum the dialog also opens by itself, once a day.
    // Nothing is ever locked. A worker that does not answer (or could not read the channel) says nothing, and nothing
    // is shown. "Update Now" asks the worker to run Orca's own `plugin update` (update.mjs updateArgs); the sentence says
    // the way by hand. "Check for Updates…" (always in the Options menu) reads the channel now.
    const readUpdate = () => Git.orca.request('update.state', {}, { retries: 0, timeoutMs: 4000 }).then((r) => r || null, () => null);
    Git.host.update = {
      steps: () => t('In Orca, open Settings → Plugins, choose ⋯ → Refresh catalogs, then press Update on {0}.', PRODUCT),
      check: readUpdate,
      // "Check for Updates…": the worker reads the channel now
      checkNow: () => Git.orca.request('update.check', {}, { retries: 0, timeoutMs: 12000 }),
      run: () => Git.orca.request('update.run', {}, { retries: 0, timeoutMs: 250000 }),
    };
    const updating = readUpdate();     // asked now, looked at before the UI starts

    // The panel asks Orca itself which workspace it belongs to: in the running app the context a panel reads carries
    // the workspace's id (the one a worker reads on its own does not), so the worker can look the folder up exactly.
    // Without that (older Orca, a refused call) the worker falls back to matching the name.
    const frameContext = () => {
      try {
        const o = window.orca;
        if (o && o.host && typeof o.host.call === 'function') {
          return Promise.resolve(o.host.call('workspace.readContext', {})).then((c) => ({ context: c === undefined ? null : c }), () => ({}));
        }
      } catch (e) { /* no host API in this frame */ }
      return Promise.resolve({});
    };
    // Report a Problem (ui/git/report.js): the worker's facts about the focus (hosts/orca/diagnostics.mjs: kinds and
    // counts, never a path or a name) with this frame's own API level, and the public repository's new-issue page,
    // which Orca opens in the browser on the person's click (it asks once before it opens that site for a plugin).
    // Without `orca.shell` (a browser client) there is no page to open: the dialog then only copies.
    const apiOf = () => { try { const a = window.orca && window.orca.api; return a && typeof a.major === 'number' ? a.major + '.' + a.minor : 'unknown'; } catch (e) { return 'unknown'; } };
    const canOpen = () => { try { return !!(window.orca && window.orca.shell && typeof window.orca.shell.openExternal === 'function'); } catch (e) { return false; } };
    Git.host.report = Object.assign({
      open: true,                                    // issues of the public repository can be read by anyone
      // Orca asks the person before a plugin opens a site for the first time (a dialog with the link's beginning): say so
      asks: () => t('Orca asks first: choose Open.'),
      diagnostics: () => frameContext().then((input) => Git.orca.request('diagnostics', input, { retries: 1, timeoutMs: 15000 }))
        .then((r) => ({ environment: r && Array.isArray(r.environment) ? r.environment : [], lines: r && Array.isArray(r.lines) ? r.lines : [], detail: (r && r.detail) || null }),
          () => ({ environment: [], lines: ['worker: no answer'], detail: null }))
        .then((d) => ({ environment: d.environment, detail: d.detail, lines: d.lines.concat('panel: host api ' + apiOf() + ', can open links ' + (canOpen() ? 'yes' : 'no')) })),
      // The link carries the whole report as the issue's text (the owner, 17 Nov 2026: an issue must bring the plugin's
      // detailed log with it, readable): the person's words, the Environment, the diagnostics and as much of the
      // detailed log as the link has room for (ui/git/report.js `github`). No issue form: a page that is filled in
      // from `title` and `body` works in every repository, and was seen to.
    }, canOpen() ? { github: ISSUES } : {},
    // A screenshot given to the dialog: a link cannot carry it and a frame may not write the clipboard, so it goes to
    // the worker in pieces (a host call takes 64 KiB) and the worker puts it on the clipboard when the page opens.
    canOpen() && pictures ? { picture: {
      async set(base64) {
        const id = 'p' + Date.now().toString(36) + Math.random().toString(36).slice(2, 8), PIECE = 36 * 1024;
        for (let at = 0, seq = 0; at < base64.length || seq === 0; at += PIECE, seq++) {
          const r = await Git.orca.request('report.picture.put', { id, seq, last: at + PIECE >= base64.length, data: base64.slice(at, at + PIECE) }, { retries: 2, timeoutMs: 20000 });
          if (!r || r.ok !== true) return false;
        }
        return true;
      },
      clear: () => Git.orca.request('report.picture.clear', {}, { retries: 1, timeoutMs: 8000 }).then(() => true, () => false),
      copy: () => Git.orca.request('report.picture.copy', {}, { retries: 0, timeoutMs: 10000 }).then((r) => !!(r && r.ok === true), () => false),
    } } : {});
    const resolve = () => frameContext().then((input) => Git.orca.request('workspace', input))
      .then((w) => w || { status: 'error', code: 'empty' }, (e) => ({ status: 'error', code: (e && e.code) || 'action_failed' }));
    const keyOf = (w) => w.status + '|' + (w.path || w.name || '') + '|' + (w.workspaceId || '');
    function why(w) {
      if (w.status === 'none') return t('No workspace is focused in Orca.');
      if (w.status === 'remote') return t('The workspace {0} is on another host ({1}). {2} opens local repositories only.', w.name, w.hostId, PRODUCT);
      if (w.status === 'unmatched') return t('Orca does not list the folder of the workspace {0}.', w.name);
      if (w.status === 'ambiguous') return t('Several workspaces are called {0}; {1} cannot tell which folder is meant.', w.name, PRODUCT);
      return t('Orca did not tell which workspace is focused ({0}).', w.code || w.status);
    }
    const folderName = (p) => String(p).replace(/\/+$/, '').split('/').pop();
    const short = (p) => String(p).replace(/^\/Users\/[^/]+\//, '~/');
    // Orca names the main worktree of every project `main` and its context carries no id: several folders can fit the
    // focused name. That is not an error, it is one question: which project. The page asks only that (picker.js
    // `ask`), and the worker remembers the answer for that name.
    function askWhich(name, cands) {
      Git.workbench.picker({ path: '', ask: {
        title: t('Which project are you in?'),
        text: t('Orca has {1} workspaces called "{0}" and does not tell plugins which one is open. Pick the project you are working in now. It is remembered; the project name at the top of the panel changes it.', name, cands.length),
        items: cands.map((c) => ({ root: c.path, name: folderName(c.path), hint: short(c.path) })),
        onPick: choose,
      } });
    }
    function noRepo(w) {
      const cands = w.status === 'ambiguous' ? w.candidates || [] : [];
      if (cands.length) { askWhich(w.name, cands); return; }
      Git.workbench.picker({ error: Git.GitError('orca_workspace', why(w), { status: w.status }), errorText: why(w), path: '' });
      const box = document.getElementById('wp-error');
      if (box) box.dataset.orca = w.status;
    }
    // The single views name the project they show; with several workspaces of one name the name is the switch.
    Git.host.repoChip = function () {
      if (!Git.repo.root) return null;
      const w = Git.orca.workspace || {}, cands = w.candidates || [];
      const many = cands.length > 1;
      return Git.h('button.wb-repo', { type: 'button', id: 'wb-repo', title: many ? t('Shown project. Click to pick another one.') : Git.repo.root,
        onclick: (e) => { if (many) Git.menu(e.currentTarget, cands.map((c) => ({ label: folderName(c.path), checked: c.path === Git.repo.root, action: () => { if (c.path !== Git.repo.root) choose(c.path); } }))); } },
      Git.icon('nodes/module'), Git.h('span.wb-repo-name', Git.repo.name || folderName(Git.repo.root)), many ? Git.icon('chevronDownSmall', 12) : null);
    };
    function choose(folder) {
      frameContext().then((input) => Git.orca.request('workspace.choose', Object.assign({ path: folder }, input)))
        .then((next) => apply(next && next.status ? next : { status: 'error', code: 'empty' }), (e) => apply({ status: 'error', code: (e && e.code) || 'action_failed' }));
    }
    // A remembered answer may be the wrong one today (the context cannot tell): say which folder was opened, once per
    // folder and panel, with the way to the other ones.
    const told = new Set();
    function tell(w) {
      const cands = w.candidates || [];
      if (!w.chosen || cands.length < 2 || told.has(w.name + '\n' + w.path)) return;
      told.add(w.name + '\n' + w.path);
      Git.notify({ kind: 'info', title: t('{0} opened', folderName(w.path)),
        text: t('Orca has {1} workspaces called {0} and does not tell which one is focused. The one picked last time was opened.', w.name, cands.length),
        actions: [{ label: t('Change…'), run: () => { key = ''; setQuery(MARK); Git.store.close(); askWhich(w.name, cands); } }] });
    }

    // Diagnostics (`orca plugin logs`): one line in the worker's log whenever this page opens or re-opens a repository:
    // "boot" or the previous workspace → the next one, and the view. Only the status and the folder name go out.
    const label = (w) => (w ? w.status + (w.path ? ':' + folderName(w.path) : w.name ? ':' + w.name : '') : 'none');
    const note = (from, to) => { try { Git.orca.request('note', { view: view || 'git', from, to }).catch(() => {}); } catch (e) { /* no worker */ } };

    // Git 로그 링크 탭: 터미널이 속한 작업 공간과 상관없이 링크가 적은 저장소를 엶
    const pinned = (repo) => ({ status: 'local', path: repo, name: folderName(repo) });
    let ws = linkLog ? pinned(linkLog.repo) : await resolve();
    // 단독 탭: 작업 공간의 저장소와 같으면 workspaceId가 있는 답을 그대로 둠(Jump to Source가 Orca 편집기로 엶)
    if (linkRepo && !(ws.status === 'local' && ws.path === linkRepo)) ws = pinned(linkRepo);
    Git.orca.workspace = ws;
    // "boot #n": how often this view's page has booted with the same sessionStorage. It tells whether Orca keeps a
    // panel's storage when it re-creates the frame (the Log remembers its place there, ui/git/log-place.js).
    // The second number counts the same in localStorage (kept across frames when the host gives panels one origin).
    const count = (store) => {
      try {
        const k = STORAGE_PREFIX + 'boots.' + (view || 'git'), n = (Number(store.getItem(k)) || 0) + 1;
        store.setItem(k, String(n));
        return n;
      } catch (e) { return 0; /* no storage in this frame */ }
    };
    let boots = 0, bootsLocal = 0;
    try { boots = count(window.sessionStorage); } catch (e) { /* refused */ }
    try { bootsLocal = count(window.localStorage); } catch (e) { /* refused */ }
    note('boot #' + boots + '/' + bootsLocal, label(ws));
    setQuery(ws.status === 'local' ? ws.path : MARK);
    const W = Git.workbench, open = W.open;
    W.open = function (p) {
      W.open = open;
      if (p === MARK) return noRepo(ws);
      return open.call(W, p);
    };
    // Everything a side panel opens (ui/git/openers.js: a diff, a file, File History, a comparison…) goes to Orca's center
    // area when the worker can put it there (hosts/orca/tab.mjs); "not taken" (a workspace that is a linked worktree,
    // editor.open refused…) runs it here as before. The editor frames (the center tab, "+ ▸ Git") never forward.
    if (!editor) {
      Git.host.forward = function (name, args) {
        const w = Git.orca.workspace, root = Git.repo && Git.repo.root;
        if (!w || w.status !== 'local' || !w.workspaceId || !root) return false;
        // Another worktree picked in this panel (ui/git/worktrees.js): the tab belongs to the workspace's own folder (the
        // worker addresses its note file by it), so the opener goes there with the worktree it is about, and the tab
        // shows that worktree (hosts/orca/editor.js).
        const WT = Git.worktrees, away = !!(WT && WT.away() && WT.home());
        const opener = away ? { name, args, worktree: root } : { name, args };
        return Git.orca.request('tab.open', { workspaceId: w.workspaceId, root: away ? WT.home() : root, opener }, { retries: 2, timeoutMs: 20000 })
          .then((r) => !!(r && r.taken), () => false);
      };
    }
    // 단독 탭(사본, ui/git/openers.js Git.ownTab): 사이드바 패널과 편집기 탭 모두 워커가 링크 파일을 쓰고 엶. 단독 탭 안에는 두지 않음
    if (!linkOpener) {
      Git.host.openOwnTab = async (opener) => {
        const repo = Git.repo && Git.repo.root;
        if (!repo) return false;
        // Git 로그 링크 탭은 저장소에 고정돼 workspaceId가 없으므로 지금 작업 공간을 물음
        const w = Git.orca.workspace && Git.orca.workspace.workspaceId ? Git.orca.workspace : await resolve();
        if (!w || w.status !== 'local' || !w.workspaceId) return false;
        const r = await Git.orca.request('tab.own', { workspaceId: w.workspaceId, repo, opener }, { retries: 2, timeoutMs: 20000 });
        return !!(r && r.taken);
      };
    }
    // ⌃W로 안쪽 창을 다 닫은 뒤(사본, ui/git/pages.js)
    // 플러그인은 자기 탭을 닫을 수 없음: 호스트 API에 없고, window.close()는 Orca가 화면을 새로 만들어 되돌림(1.4.318에서 확인).
    // 그래서 탭을 닫는 키를 알려 줌
    if (editor) {
      let hint = null;
      Git.host.leaveTab = () => {
        if (hint && !hint.closed) return;
        hint = Git.notify({ kind: 'info', title: t('No diff left to close'), text: t('Orca does not let a plugin close its own tab. Press ⌘W to close it.') });
      };
    }
    // Centre presence (ui/git/centre.js): Orca tells nothing when the center tab closes or hides, so the tab's frame
    // reports itself to the worker while it renders and the panels ask the worker (hosts/orca/tab.mjs). The panels and
    // the editor frame may not share a storage, so the base's localStorage default is not used here.
    if (!editor) {
      Git.host.centreShown = (root) => Git.orca.request('centre.state', { root }, { retries: 2, timeoutMs: 3000 }).then((r) => !!(r && r.shown), () => false);
    } else if (view === 'tab' && linkOpener) {
      // diff 링크 탭은 패널이 여는 diff를 받지 않으므로 가운데 탭으로 보고하지 않음
      Git.host.centreReport = () => Promise.resolve();
    } else if (view === 'tab') {
      Git.host.centreReport = (s) => Git.orca.request('centre.beat', s, { retries: 0, timeoutMs: 3000 });
    }
    // the view of the center tab's frame (hosts/orca/editor.js)
    if (view === 'tab') await load(here + 'editor.js');
    // 편집기 탭 전체 화면의 가운데 탭(diff 등)은 탭을 다시 보일 때마다 사라지므로 다시 엶
    if (editor && view === '') keepEditorTabs();
    await load('git/boot.js');
    if (ws.status === 'local') tell(ws);
    if (linkLog) revealLinkCommit(linkLog.commit);
    // what the update channel says (asked above): the mark on the Options button, and below the minimum the dialog,
    // once a day. The page is up either way; a slow or silent worker holds nothing back.
    const updated = () => { try { if (Git.update) Git.update.remind(); } catch (e) { /* the dialog is a courtesy */ } };
    if (Git.update) updating.then((u) => { Git.update.apply(u); updated(); });

    // follow the focused workspace
    let key = keyOf(ws), timer = null;
    function apply(next) {
      if (linkLog || linkRepo) return;   // Git 로그 링크 탭과 단독 탭은 링크가 적은 저장소에 고정
      const k = keyOf(next);
      if (k === key) return;
      key = k;
      // The same folder as the one open (another workspace id or status text for it, a choice that picked it again):
      // the page stays as it is, only what Orca said is updated.
      const showing = Git.repo.root || Git.store.status === 'loading';
      if (showing && ws.status === 'local' && next.status === 'local' && next.path === ws.path) { ws = next; Git.orca.workspace = next; return; }
      note(label(ws), label(next));
      ws = next;
      Git.orca.workspace = next;
      if (next.status === 'local') { setQuery(next.path); Git.workbench.open(next.path); tell(next); }
      else { setQuery(MARK); Git.store.close(); noRepo(next); }
    }
    const check = () => {
      clearTimeout(timer);
      timer = setTimeout(async () => { apply(await resolve()); }, 120);
    };
    try { if (window.orca && window.orca.on) window.orca.on('workspace.changed', check); } catch (e) { /* no workspace events */ }
    // a page that comes back also asks again what the update channel says (the worker reads it now and then)
    document.addEventListener('visibilitychange', () => { if (!document.hidden) { check(); if (Git.update) Git.update.refresh().then(updated); } });
    Git.orca.check = check;
  }

  /** 편집기 탭 전체 화면(view '')의 가운데 탭(diff, 파일 보기, 비교 등): Orca는 편집기 탭을 다시 보일 때마다 프레임을 새로
      만들어 이 탭들이 사라짐. 탭을 연 opener(ui/git/openers.js, 이름과 JSON 인자)를 탭 id마다 기억해 열린 탭 목록과 앞에 있던
      탭을 저장소(링크 탭은 링크)마다 localStorage에 적고, 저장소를 연 뒤('workbench' 이벤트) 차례로 다시 엶.
      탭 안에서 옮겨 간 파일(Next File)은 opener를 거치지 않아 처음 연 파일로 되살아남. */
  function keepEditorTabs() {
    const Git = window.Git;
    const O = Git.openers, T = Git.tabs;
    if (!O || !T || typeof O.run !== 'function' || typeof T.list !== 'function') return;
    const MAX_TABS = 8;
    const MAX_AGE = 12 * 3600 * 1000;              // log-place.js와 같은 하루치
    const keyOf = (root) => STORAGE_PREFIX + 'editor.tabs:' + root + (Git.host.placeScope ? '#' + Git.host.placeScope : '');
    const openers = new Map();                     // 탭 id → { name, args }
    let ready = null;                              // 되살리기를 마친 저장소, 그 전에는 적지 않음(빈 목록으로 덮지 않게)
    function save() {
      const root = Git.repo && Git.repo.root;
      if (!root || ready !== root) return;
      const tabs = T.list().map((x) => x.id).filter((id) => openers.has(id)).slice(-MAX_TABS).map((id) => Object.assign({ id }, openers.get(id)));
      try { localStorage.setItem(keyOf(root), JSON.stringify({ at: Date.now(), tabs, current: T.active() })); } catch (e) { /* 저장 불가: 되살리지 않음 */ }
    }
    function read(root) {
      try {
        const v = JSON.parse(localStorage.getItem(keyOf(root)) || 'null');
        if (!v || !Array.isArray(v.tabs) || !Number.isFinite(v.at) || Date.now() - v.at > MAX_AGE) return null;
        const tabs = v.tabs.filter((x) => x && typeof x.id === 'string' && typeof x.name === 'string' && O.names().indexOf(x.name) >= 0 && x.args && typeof x.args === 'object');
        return { tabs: tabs.slice(-MAX_TABS), current: typeof v.current === 'string' ? v.current : null };
      } catch (e) { return null; }
    }
    // opener를 실행하기 전에 기억해야 함: diff는 실행 안에서 바로 탭을 열어 그 자리에서 save()가 불림
    const run = O.run;
    O.run = function (name, args) {
      try {
        const d = O.describe(name, args || {});
        if (d && d.id) { const plain = JSON.parse(JSON.stringify(args || {})); delete plain.preview; openers.set(d.id, { name, args: plain }); }
      } catch (e) { /* 기억하지 못한 탭은 되살리지 않음 */ }
      return run.call(O, name, args);
    };
    ['open', 'close', 'select'].forEach((k) => {
      const f = T[k];
      if (typeof f !== 'function') return;
      T[k] = function () { const r = f.apply(this, arguments); save(); return r; };
    });
    // 저장소를 여는 동안(W.open이 앞 저장소의 탭을 닫음)은 적지 않음
    Git.on('store', (ev) => { if (ev && ev.status === 'loading') ready = null; });
    Git.on('workbench', (ev) => {
      const root = Git.repo && Git.repo.root;
      if (!ev || ev.mode !== 'workbench' || !root) return;
      openers.clear();
      const saved = read(root);
      const done = () => { if (Git.repo.root !== root) return; ready = root; save(); };
      if (!saved || !saved.tabs.length) { done(); return; }
      saved.tabs.forEach((x) => { try { O.run(x.name, Object.assign({}, x.args, { preview: true })); } catch (e) { console.error(e); } });
      // texts는 내용을 읽은 뒤 탭을 열므로 저장한 탭이 모두 열릴 때까지(최대 5초) 기다렸다가 앞에 있던 탭을 고름
      const started = Date.now();
      const settle = () => {
        if (Git.repo.root !== root) return;
        const open = T.list().map((x) => x.id);
        if (saved.tabs.some((x) => open.indexOf(x.id) < 0) && Date.now() - started < 5000) { setTimeout(settle, 150); return; }
        if (saved.current && open.indexOf(saved.current) >= 0) T.select(saved.current);
        done();
      };
      settle();
    });
  }

  /** Git 로그 링크 탭: 커밋 목록이 읽힌 뒤 Git 도구 창의 Log 탭을 열고 그 커밋을 선택(ui/git/actions-history.js `showInLog`). */
  function revealLinkCommit(commit) {
    const Git = window.Git;
    const started = Date.now();
    const tick = () => {
      // 저장소를 여는 중이면 커밋 목록이 아직 없어 Git.commit이 비어 있음
      if (Git.commit && Git.commit(commit) && Git.log && Git.frame && typeof Git.frame.toggleGit === 'function') {
        // 이 링크 탭에서 마지막으로 본 자리가 남아 있으면 Log가 그 자리를 되살리므로 링크 커밋을 다시 선택하지 않음
        // (Orca는 편집기 탭을 다시 보일 때마다 프레임을 새로 만들어 이 함수도 다시 불림)
        const place = Git.logUI && Git.logUI.place ? Git.logUI.place.read(Git.repo.root) : null;
        // (커밋을 고르기 전에도 빈 선택이 적히므로 고른 커밋이 있을 때만)
        if (place && place.sel.length && place.sel.every((id) => Git.commit(id))) return;
        Git.frame.toggleGit(true);
        Git.frame.selectTab('log');
        // 필터에 가려 false면 Log가 필터 초기화 알림을 띄우므로 다시 부르지 않음
        Git.log.reveal(commit);
        return;
      }
      if (Date.now() - started < 60000) { setTimeout(tick, 250); return; }
      // 목록 상한(최근 커밋만 읽음)을 넘었거나 어느 브랜치에도 없는 커밋
      if (Git.notify) Git.notify({ kind: 'info', title: 'Log에서 커밋 ' + commit.slice(0, 8) + '을 찾지 못함' });
    };
    tick();
  }
})();
