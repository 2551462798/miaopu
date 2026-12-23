// Node.js 18+. Use the same assets that Android and GitHub Pages serve.
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
const read = name => fs.readFileSync(path.join(root, 'docs', name));
const version = '1.10'; // Android 1.11 adds device-only capture. The web game is unchanged.
const html = read('index.html').toString('utf8').replace(/url\(([\w-]+\.png)\)/g,
  (_, name) => 'url(data:image/png;base64,' + read(name).toString('base64') + ')');
const out = path.join(root, 'dist', 'Miaopu-' + version + '.html');
fs.mkdirSync(path.dirname(out), {recursive:true});
fs.writeFileSync(out, html);
console.log(out);
