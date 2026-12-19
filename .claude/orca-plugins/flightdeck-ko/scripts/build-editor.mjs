// Builds editor/index.html (the full-width mission room) from panel/index.html.
// The two pages are the same except for one flag, because a frame cannot load other files (CSP).
import { readFileSync, writeFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';

const root = new URL('..', import.meta.url);
const panel = readFileSync(new URL('panel/index.html', root), 'utf8');
// 한국어 사본: Windows 체크아웃(core.autocrlf)은 CRLF라 파일의 줄 끝을 따름
const eol = panel.includes('\r\n') ? '\r\n' : '\n';
const marker = `<script>${eol};(() => {`;
if (!panel.includes(marker)) throw new Error('panel/index.html: script marker not found');
export const editorHtml = panel
  .replace('<title>Flightdeck</title>', '<title>Flightdeck · 넓게 보기</title>')
  .replace(marker, '<script>globalThis.__MC_EDITOR = true</script>' + eol + marker);

// 한국어 사본: Windows 경로(`C:\…`)도 맞도록 파일 URL로 바꿔 비교
if (import.meta.url === pathToFileURL(process.argv[1]).href) {
  writeFileSync(new URL('editor/index.html', root), editorHtml);
  console.log('wrote editor/index.html');
}
