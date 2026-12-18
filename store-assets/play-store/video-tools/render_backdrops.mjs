import {spawn} from 'node:child_process';
import {mkdir, mkdtemp, readFile, writeFile} from 'node:fs/promises';
import path from 'node:path';
import {fileURLToPath, pathToFileURL} from 'node:url';

const toolsDir = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(toolsDir, '..');
const repo = path.resolve(root, '../..');
const chrome = process.env.CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const landOnly = process.argv.includes('--land-only');
const selected = process.argv.slice(2).filter(arg => arg !== '--land-only');

const i18n = JSON.parse(await readFile(path.join(root, 'i18n.json'), 'utf8'));
const videoI18n = JSON.parse(await readFile(path.join(toolsDir, 'video-i18n.json'), 'utf8'));
const locales = i18n.filter(row => !selected.length || selected.includes(row.locale));
if (!locales.length) throw Error('No matching locales');

const outRoot = path.join(repo, 'build', 'video-backdrops');
await mkdir(outRoot, {recursive: true});

const fontUrl = pathToFileURL(path.join(repo, 'app/src/main/res/font/nunito_extra_bold.ttf')).href;
const iconUrl = pathToFileURL(path.join(root, 'icon/play-store-icon-editorial-512.png')).href;

const htmlPath = path.join(outRoot, 'stage.html');
const html = `<!doctype html>
<html lang="en">
<meta charset="utf-8">
<style>
  @font-face {
    font-family: 'AppDisplay';
    src: url('${fontUrl}') format('truetype');
    font-weight: 800;
  }
  * { box-sizing: border-box; }
  html, body { margin: 0; overflow: hidden; background: #141c2d; }
  body {
    font-family: 'Segoe UI', 'Nirmala UI', 'Leelawadee UI', 'Yu Gothic UI', 'Malgun Gothic', 'Microsoft YaHei UI', sans-serif;
    -webkit-font-smoothing: antialiased;
  }
  h1, .end-title, .badge, .end-cta {
    font-family: 'AppDisplay', 'Segoe UI', 'Nirmala UI', 'Leelawadee UI', 'Yu Gothic UI', 'Malgun Gothic', 'Microsoft YaHei UI', sans-serif;
  }
  #stage { position: relative; overflow: hidden; }
  .theme-ink {
    background:
      radial-gradient(960px 780px at 86% 10%, rgba(35, 75, 155, 0.46), transparent 64%),
      radial-gradient(820px 720px at 10% 88%, rgba(140, 36, 91, 0.32), transparent 64%),
      radial-gradient(640px 560px at 94% 92%, rgba(166, 64, 43, 0.24), transparent 66%),
      linear-gradient(168deg, #162035 0%, #111827 56%, #0d1320 100%);
    color: #fbf8f2;
  }
  .theme-paper {
    background:
      radial-gradient(920px 740px at 90% 14%, rgba(35, 75, 155, 0.12), transparent 62%),
      radial-gradient(780px 700px at 8% 86%, rgba(166, 64, 43, 0.11), transparent 62%),
      radial-gradient(600px 520px at 90% 92%, rgba(11, 107, 114, 0.08), transparent 64%),
      linear-gradient(165deg, #fbf8f2 0%, #f5efe6 58%, #eee6da 100%);
    color: #141c2d;
  }
  .grid {
    position: absolute; inset: 0;
    background-image: radial-gradient(rgba(255,255,255,0.055) 1.5px, transparent 1.5px);
    background-size: 44px 44px;
    mask-image: radial-gradient(ellipse 85% 75% at 50% 55%, black 20%, transparent 100%);
  }
  .theme-paper .grid {
    background-image: radial-gradient(rgba(20,28,45,0.05) 1.5px, transparent 1.5px);
  }
  .badge {
    display: inline-block; padding: 10px 22px; border-radius: 999px;
    font-size: 22px; font-weight: 800; letter-spacing: 0.4px; margin-bottom: 24px;
    background: rgba(237, 142, 185, 0.16); color: #f6bed7;
    border: 1px solid rgba(237, 142, 185, 0.36);
  }
  .theme-paper .badge {
    background: rgba(35, 75, 155, 0.10); color: #234b9b;
    border: 1px solid rgba(35, 75, 155, 0.22);
  }
  .shadow-cradle {
    position: absolute; border-radius: 38px;
    box-shadow: 0 36px 90px rgba(4, 9, 20, 0.62), 0 12px 28px rgba(4, 9, 20, 0.34);
    border: 2px solid rgba(255,255,255,0.16);
    background: rgba(0,0,0,0.22);
  }
  .theme-paper .shadow-cradle {
    box-shadow: 0 32px 76px rgba(20, 28, 45, 0.24), 0 8px 20px rgba(20, 28, 45, 0.12);
    border: 2px solid rgba(20,28,45,0.12);
  }
  h1 { text-wrap: balance; }
  .sub { text-wrap: balance; }
  :lang(ko) h1, :lang(ko) .sub, :lang(ko) .end-title { word-break: keep-all; }
  :lang(ja) h1, :lang(ja) .sub, :lang(ja) .end-title { word-break: auto-phrase; }
  [dir=rtl] h1, [dir=rtl] .sub, [dir=rtl] .badge, [dir=rtl] .end-title { letter-spacing: 0 !important; }

  /* 16:9 Landscape layout (1920x1080) */
  .land header { position: absolute; left: 108px; top: 218px; width: 920px; z-index: 3; }
  [dir=rtl] .land header { left: auto; right: 108px; text-align: right; }
  .land h1 { font-size: 94px; line-height: 1.07; letter-spacing: -2px; margin: 0; max-height: 230px; }
  .land .sub { font-size: 36px; line-height: 1.38; margin: 26px 0 0; color: #c5d1e8; font-weight: 500; max-height: 120px; }
  .land.theme-paper .sub { color: #49576d; }
  .land .pills { display: flex; gap: 14px; margin-top: 38px; flex-wrap: wrap; }
  [dir=rtl] .land .pills { justify-content: flex-end; }
  .land .pill {
    padding: 12px 22px; border-radius: 16px; font-size: 23px; font-weight: 700;
    background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.14); color: #edf2fb;
  }
  .land.theme-paper .pill {
    background: rgba(20,28,45,0.06); border: 1px solid rgba(20,28,45,0.12); color: #1d293f;
  }

  /* 9:16 Vertical layout (1080x1920) */
  .vert header { position: absolute; left: 72px; right: 72px; top: 76px; z-index: 3; }
  [dir=rtl] .vert header { text-align: right; }
  .vert h1 { font-size: 86px; line-height: 1.07; letter-spacing: -1.8px; margin: 0; max-height: 205px; }
  .vert .sub { font-size: 33px; line-height: 1.36; margin: 18px 0 0; color: #c5d1e8; font-weight: 500; max-height: 104px; }
  .vert.theme-paper .sub { color: #49576d; }

  /* End card */
  .end-wrap {
    position: absolute; inset: 0; display: flex; flex-direction: column;
    align-items: center; justify-content: center; text-align: center; padding: 72px; z-index: 3;
  }
  .end-icon {
    width: 240px; height: 240px; border-radius: 56px; overflow: hidden;
    box-shadow: 0 34px 86px rgba(4, 9, 20, 0.65), 0 0 0 2px rgba(255,255,255,0.16);
    margin-bottom: 42px;
  }
  .end-icon img { width: 100%; height: 100%; display: block; }
  .end-title { font-size: 72px; line-height: 1.1; letter-spacing: -1.6px; margin: 0; color: #fbf8f2; max-width: 1500px; }
  .vert .end-title { font-size: 64px; max-width: 920px; }
  .end-sub { font-size: 32px; color: #c5d1e8; margin: 22px 0 0; font-weight: 500; max-width: 1400px; text-wrap: balance; }
  .vert .end-sub { font-size: 30px; max-width: 900px; }
  .end-cta {
    margin-top: 44px; padding: 18px 42px; border-radius: 999px;
    background: #8c245b; color: #fbf8f2;
    font-size: 30px; font-weight: 800; letter-spacing: -0.3px;
    box-shadow: 0 18px 46px rgba(140, 36, 91, 0.50);
  }
  .end-url { margin-top: 28px; font-size: 26px; color: #9db0d1; font-weight: 600; letter-spacing: 0.3px; }
</style>
<div id="stage"></div>
<script>
  const CATALOG = ${JSON.stringify(Object.fromEntries(i18n.map(r => [r.locale, r])))};
  const VIDEO = ${JSON.stringify(videoI18n)};
  const esc = s => String(s).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('"', '&quot;');
  const escH1 = s => esc(s).replace(/(\\d+[–-]\\d+[.,!?]?)/g, '<span style="white-space:nowrap">$1</span>');

  const p = new URLSearchParams(location.search);
  const loc = p.get('locale') || 'en-US';
  const key = p.get('scene') || 's1';
  const mode = p.get('mode') || 'land';
  const item = CATALOG[loc];
  const vid = VIDEO[loc];
  const isRtl = item.dir === 'rtl';

  document.documentElement.lang = loc;
  document.documentElement.dir = isRtl ? 'rtl' : 'ltr';

  const h = (idx, fallbackIdx) => (vid.headlines && vid.headlines[idx]) || item.headlines[fallbackIdx];
  const sub = (idx, fallbackIdx) => (vid.subtitles && vid.subtitles[idx]) || item.subtitles[fallbackIdx];
  const badge = idx => (vid.badges && vid.badges[idx]) || vid.badges[0];
  const pills = idx => (vid.pills && vid.pills[idx]) || vid.pills[0];

  const map = {
    s1: { theme: 'theme-ink', badge: badge(0), h1: h(0, 0), sub: sub(0, 0), pills: pills(0) },
    s2: { theme: 'theme-paper', badge: badge(1), h1: h(1, 5), sub: sub(1, 5), pills: pills(1) },
    s3: { theme: 'theme-ink', badge: badge(2), h1: h(2, 2), sub: sub(2, 2), pills: pills(2) },
    s4: { theme: 'theme-paper', badge: badge(3), h1: h(3, 1), sub: sub(3, 1), pills: pills(3) },
    end: { theme: 'theme-ink', end: true }
  };
  const s = map[key];
  const stage = document.getElementById('stage');
  stage.style.width = mode === 'land' ? '1920px' : '1080px';
  stage.style.height = mode === 'land' ? '1080px' : '1920px';
  stage.className = mode + ' ' + s.theme;

  if (s.end) {
    stage.innerHTML = '<div class="grid"></div><div class="end-wrap">'
      + '<div class="end-icon"><img src="${iconUrl}"></div>'
      + '<h1 class="end-title fit">' + esc(item.title) + '</h1>'
      + '<p class="end-sub">' + esc(vid.endSub) + '</p>'
      + '<div class="end-cta">' + esc(vid.endCta) + '</div>'
      + '<div class="end-url">yesno.apps.marserlabs.com</div>'
      + '</div>';
  } else {
    // RTL places phone cradle on LEFT in 16:9 so Arabic text leads on RIGHT!
    const slot = mode === 'land'
      ? { x: isRtl ? 152 : 1188, y: 74, w: 580, h: 932 }
      : { x: 150, y: 492, w: 780, h: 1252 };
    stage.innerHTML = '<div class="grid"></div>'
      + '<header>'
      + '<div class="badge">' + esc(s.badge) + '</div>'
      + '<h1 class="fit">' + escH1(s.h1) + '</h1>'
      + '<p class="sub fit">' + esc(s.sub) + '</p>'
      + (mode === 'land' ? '<div class="pills">' + s.pills.map(x => '<div class="pill">' + esc(x) + '</div>').join('') + '</div>' : '')
      + '</header>'
      + '<div class="shadow-cradle" style="left:' + slot.x + 'px;top:' + slot.y + 'px;width:' + slot.w + 'px;height:' + slot.h + 'px"></div>';
  }

  window.sceneReady = (async () => {
    await document.fonts.ready;
    await Promise.all([...document.images].map(img => img.decode()));
    for (const el of document.querySelectorAll('.fit')) {
      let size = parseFloat(getComputedStyle(el).fontSize);
      const maxH = parseFloat(getComputedStyle(el).maxHeight);
      while (size > 24 && (el.scrollWidth > el.clientWidth + 2 || (maxH && el.scrollHeight > maxH + 2))) {
        size -= 2;
        el.style.fontSize = size + 'px';
      }
    }
    return true;
  })();
</script>
</html>`;
await writeFile(htmlPath, html, 'utf8');

const profile = await mkdtemp(path.join(repo, 'build/video-chrome-'));
const browser = spawn(chrome, ['--headless=new', '--disable-gpu', '--in-process-gpu', '--hide-scrollbars',
  '--no-first-run', '--no-default-browser-check', '--allow-file-access-from-files',
  '--remote-debugging-port=0', `--user-data-dir=${profile}`, 'about:blank'], {windowsHide: true, stdio: 'ignore'});
const delay = ms => new Promise(r => setTimeout(r, ms));
let socket;
try {
  let port;
  for (let i = 0; i < 120 && !port; i++) {
    try { port = Number((await readFile(path.join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0]); }
    catch { await delay(250); }
  }
  const targets = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(targets.find(t => t.type === 'page').webSocketDebuggerUrl);
  await new Promise((res, rej) => { socket.onopen = res; socket.onerror = rej; });
  let seq = 0; const pending = new Map();
  socket.onmessage = ({data}) => {
    const r = JSON.parse(data);
    if (pending.has(r.id)) {
      const {res, rej} = pending.get(r.id); pending.delete(r.id);
      r.error ? rej(Error(JSON.stringify(r.error))) : res(r.result);
    }
  };
  const send = (method, params = {}) => new Promise((res, rej) => {
    const id = ++seq; pending.set(id, {res, rej}); socket.send(JSON.stringify({id, method, params}));
  });
  await send('Page.enable');
  await send('Runtime.enable');

  for (const row of locales) {
    const locDir = path.join(outRoot, row.locale);
    await mkdir(locDir, {recursive: true});
    const modes = landOnly ? ['land'] : ['land', 'vert'];
    for (const mode of modes) {
      const [width, height] = mode === 'land' ? [1920, 1080] : [1080, 1920];
      await send('Emulation.setDeviceMetricsOverride', {width, height, deviceScaleFactor: 1, mobile: false});
      for (const scene of ['s1', 's2', 's3', 's4', 'end']) {
        const url = pathToFileURL(htmlPath);
        url.search = new URLSearchParams({locale: row.locale, mode, scene}).toString();
        await send('Page.navigate', {url: url.href});
        for (let a = 0; a < 80; a++) {
          const probe = await send('Runtime.evaluate', {expression: 'location.href', returnByValue: true});
          if (probe.result.value === url.href) {
            const ok = await send('Runtime.evaluate', {expression: 'typeof window.sceneReady !== "undefined"', returnByValue: true});
            if (ok.result.value) break;
          }
          await delay(80);
        }
        await send('Runtime.evaluate', {expression: 'window.sceneReady', awaitPromise: true});
        const shot = await send('Page.captureScreenshot', {format: 'png', clip: {x: 0, y: 0, width, height, scale: 1}});
        await writeFile(path.join(locDir, `${mode}_${scene}.png`), Buffer.from(shot.data, 'base64'));
      }
    }
    console.log(`Rendered backdrops for ${row.locale} (${modes.join(' + ')}).`);
  }
} finally {
  socket?.close();
  browser.kill();
}
