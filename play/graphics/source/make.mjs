// Draws the icon, the banners and the framed screenshots of the store page.
// First: ./gradlew :app:testDebugUnitTest --tests "*StoreTest*"   Then: npm i playwright && npx playwright install chromium && node make.mjs
import { copyFileSync, mkdirSync, readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { dirname, join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const { chromium } = createRequire(import.meta.url)('playwright');
const here = dirname(fileURLToPath(import.meta.url));
const out = dirname(here);
const shots = join(here, '../../../app/build/screens/store');
const page = name => pathToFileURL(join(here, name)).href;

const words = {
  ru: {
    banner: 'Шагомер, в котором вы соревнуетесь с собой вчерашним.',
    time: '17:24',
    screens: ['Обгоните себя вчерашнего', 'Ваши неделя, месяц и год', '24 плитки за ваши шаги', 'Прогулки: время, темп, километры', 'Тёмная тема и три языка'],
  },
  en: {
    banner: 'A step counter that lets you race yesterday’s you.',
    time: '5:24',
    screens: ['Get ahead of yesterday', 'Your week, month and year', '24 tiles to earn with steps', 'Walks: time, pace, distance', 'Dark theme, three languages'],
  },
};

const browser = await chromium.launch();
const open = async (width, height, name) => {
  const tab = await browser.newPage({ viewport: { width, height } });
  await tab.goto(page(name));
  return tab;
};
await (await open(512, 512, 'icon.html')).screenshot({ path: join(out, 'icon-512.png') });

for (const [lang, { banner, time, screens }] of Object.entries(words)) {
  const wide = await open(1024, 500, `feature.html`);
  await wide.goto(`${page('feature.html')}?s=${encodeURIComponent(banner)}`);
  await wide.evaluate(() => document.fonts.ready);
  await wide.screenshot({ path: join(out, `feature-${lang}.png`) });

  mkdirSync(join(out, lang), { recursive: true });
  const tall = await open(1080, 1920, 'screen.html');
  for (const [i, text] of screens.entries()) {
    const picture = 'data:image/png;base64,' + readFileSync(join(shots, lang, `${i + 1}.png`)).toString('base64');
    await tall.evaluate(it => fill(it), { text, time, picture, number: i + 1, last: screens.length });
    await tall.screenshot({ path: join(out, lang, `phone-${i + 1}.png`) });
  }
  for (const i of [1, 2, 3]) copyFileSync(join(shots, lang, `tablet-${i}.png`), join(out, lang, `tablet-${i}.png`));
}
await browser.close();
