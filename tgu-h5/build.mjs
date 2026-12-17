/**
 * 把 index.html + CSS + JS 打成一个自包含的 HTML 文件，方便直接发到手机打开。
 * 用法：node build.mjs
 */
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)));
const read = (p) => readFileSync(resolve(root, p), 'utf8');
const readB64 = (p) => readFileSync(resolve(root, p)).toString('base64');

let html = read('index.html');

html = html
  .replace(/\s*<link rel="manifest"[^>]*>/, '')
  .replace(/\s*<link rel="icon"[^>]*>/, '')
  .replace(/<link rel="apple-touch-icon"[^>]*>/, `<link rel="apple-touch-icon" href="data:image/png;base64,${readB64('assets/icon-180.png')}">`)
  .replace('<link rel="stylesheet" href="assets/app.css">', `<style>\n${read('assets/app.css')}\n</style>`)
  .replace('<script src="assets/logic.js"></script>', `<script>\n${read('assets/logic.js')}\n</script>`)
  .replace('<script src="assets/data.js"></script>', `<script>\n${read('assets/data.js')}\n</script>`)
  .replace('<script src="assets/app.js"></script>', `<script>\n${read('assets/app.js')}\n</script>`);

if (html.includes('assets/app.css') || html.includes('assets/app.js')) {
  throw new Error('内联失败：index.html 里的引用和 build.mjs 不匹配');
}

mkdirSync(resolve(root, 'dist'), { recursive: true });
const out = resolve(root, 'dist/tgu-h5.html');
writeFileSync(out, html, 'utf8');
console.log('✓ dist/tgu-h5.html  ' + (Buffer.byteLength(html) / 1024).toFixed(1) + ' KB');
