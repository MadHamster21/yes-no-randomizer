import {spawn} from 'node:child_process';
import {readFile, mkdir, writeFile} from 'node:fs/promises';
import path from 'node:path';
import {fileURLToPath} from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const repo = path.resolve(root, '../..');
const serial = process.env.ANDROID_SERIAL || 'emulator-5554';
const adb = process.env.ADB || 'C:/Users/sblas/AppData/Local/Android/Sdk/platform-tools/adb.exe';
const appId = process.env.STORE_APP_ID || 'com.sblashkov.yesnorandomizer';
const tablet = process.argv.includes('--tablet');
const extras = process.argv.includes('--extras');
const selected = process.argv.slice(2).filter(arg => !['--tablet', '--extras'].includes(arg));
const rawFolder = tablet ? 'raw-tablet' : 'raw';
const locales = JSON.parse(await readFile(path.join(root, 'i18n.json'), 'utf8'))
  .filter(item => !selected.length || selected.includes(item.locale));
if (!locales.length) throw Error('No matching locales');
async function run(args, live = false) {
  return new Promise((resolve, reject) => {
    const child = spawn(adb, ['-s', serial, ...args], {cwd: repo, windowsHide: true});
    let output = '';
    child.stdout.on('data', chunk => { output += chunk; if (live) process.stdout.write(chunk); });
    child.stderr.on('data', chunk => { output += chunk; if (live) process.stderr.write(chunk); });
    child.on('error', reject);
    child.on('exit', code => code === 0 ? resolve(output) : reject(Error(output)));
  });
}
const original = {};
original.windowRotation = (await run(['shell', 'wm', 'user-rotation'])).trim().split(/\s+/);
for (const field of ['size', 'density']) {
  original[field] = (await run(['shell', 'wm', field])).match(/Override (?:size|density): (\S+)/)?.[1] || 'reset';
}
for (const field of ['accelerometer_rotation', 'user_rotation']) {
  original[field] = (await run(['shell', 'settings', 'get', 'system', field])).trim();
}
await mkdir(path.join(root, rawFolder), {recursive: true});
const failed = [];
try {
  await run(['install', '-r', 'app/build/outputs/apk/debug/app-debug.apk']);
  await run(['install', '-r', 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk']);
  await run(['shell', 'wm', 'size', tablet ? '2560x1600' : '1080x1920']);
  await run(['shell', 'wm', 'density', tablet ? '320' : '400']);
  await run(['shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0']);
  await run(['shell', 'settings', 'put', 'system', 'user_rotation', '0']);
  await run(['shell', 'wm', 'user-rotation', 'lock', '0']);
  const batchSize = extras ? 6 : 1;
  for (let i = 0; i < locales.length; i += batchSize) {
    // Isolate each ActivityScenario so the previous PiP task cannot retain
    // another locale's configuration. Pull each successful locale immediately.
    const batch = locales.slice(i, i + batchSize).map(({locale, appLocale, label, question, d6Question}) =>
      ({locale, appLocale, label, question, d6Question: d6Question || ''}));
    const name = batch[0].locale;
    const input = Buffer.from(JSON.stringify(batch)).toString('base64');
    const command = ['shell', 'am', 'instrument', '-w', '-r', '-e', 'storeLocales', input,
      '-e', 'storeTablet', String(tablet), '-e', 'storeExtras', String(extras),
      '-e', 'class', 'com.sblashkov.yesnorandomizer.StoreListingCapture',
      `${appId}.test/androidx.test.runner.AndroidJUnitRunner`];
    let result = await run(command, true);
    if (!result.includes('OK (1 test)')) {
      console.log(`Retrying capture for ${batch.map(item => item.locale).join(', ')}.`);
      result = await run(command, true);
    }
    await writeFile(path.join(repo, `build/localized-capture-${tablet ? 'tablet-' : ''}${extras ? 'extras-' : ''}${name}.txt`), result);
    if (!result.includes('OK (1 test)')) {
      failed.push(...batch.map(item => item.locale));
      continue;
    }
    for (const {locale} of batch) {
      // Pull only this run's inputs, keeping captures from other form factors and sessions intact.
      const source = `/sdcard/Android/data/${appId}/files/store-localized/${locale}`;
      const destination = path.join(root, rawFolder, locale);
      await mkdir(destination, {recursive: true});
      const images = [
        'wheel-light', 'wheel-modes', 'wheel-editor', 'wheel-elim', 'wheel-tally',
        'widget-wheel', 'sharecard-wheel',
        'light', 'widget', 'widget-compact', 'qs-tile', 'sharecard', 'modes', 'editor',
        'history', 'd6', 'tally', 'settings', 'languages'
      ];
      if (!extras) images.push('dark', 'widget-dark', 'widget-compact-dark', 'shake', 'floating');
      for (const image of images) await run(['pull', `${source}/${image}.png`, destination]);
    }
  }
} finally {
  for (const field of ['size', 'density']) await run(['shell', 'wm', field, original[field]]);
  for (const field of ['accelerometer_rotation', 'user_rotation']) {
    await run(['shell', 'settings', original[field] === 'null' ? 'delete' : 'put', 'system', field,
      ...(original[field] === 'null' ? [] : [original[field]])]);
  }
  await run(['shell', 'wm', 'user-rotation', ...original.windowRotation]);
}
if (failed.length) throw Error(`Capture instrumentation failed: ${failed.join(', ')}`);
console.log(`Captured ${locales.length} locales on ${serial}; display settings restored.`);
