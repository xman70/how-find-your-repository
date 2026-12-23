// The store listing's icon (512 x 512) and feature graphic (1024 x 500), drawn from the app's own
// launcher icon with Playwright's Chromium. Run it again only when that icon or the name changes:
//   node scripts/store_graphics.js
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const project = path.resolve(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(project, 'app/src/main/res', file), 'utf8');
const background = '#' + read('values/ic_launcher_background.xml').match(/>#FF([0-9A-F]{6})</)[1];
const drawing = [...read('drawable/ic_launcher_foreground.xml').matchAll(/fillColor="#FF([0-9A-F]{6})"\s+android:pathData="([^"]+)"/g)]
  .map(([, colour, data]) => `<path fill="#${colour}" d="${data}"/>`)
  .join('');
// Android shows the middle 72 of the icon's 108 units.
const eye = (size) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="18 18 72 72">${drawing}</svg>`;

const pages = {
  'icon.png': [512, 512, eye(512)],
  'feature-graphic.png': [1024, 500, `${eye(360)}<span>EyeAccess</span>`],
};

// Google Play wants the icon with an alpha channel and the feature graphic without one. Chromium's
// screenshots of an opaque page have none, a canvas always has one.
async function withAlpha(page, picture) {
  const data = await page.evaluate(async (base64) => {
    const image = new Image();
    image.src = 'data:image/png;base64,' + base64;
    await image.decode();
    const canvas = Object.assign(document.createElement('canvas'), { width: image.width, height: image.height });
    canvas.getContext('2d').drawImage(image, 0, 0);
    return canvas.toDataURL('image/png').split(',')[1];
  }, picture.toString('base64'));
  return Buffer.from(data, 'base64');
}

(async () => {
  const browser = await chromium.launch();
  for (const [name, [width, height, content]] of Object.entries(pages)) {
    const page = await browser.newPage({ viewport: { width, height } });
    await page.setContent(`<style>
      body { margin: 0; height: ${height}px; background: ${background}; display: flex; align-items: center; justify-content: center; gap: 8px; }
      span { font: 500 104px/1 system-ui, sans-serif; color: #fff; padding-right: 40px; }
    </style>${content}`);
    const picture = await page.screenshot();
    fs.writeFileSync(path.join(project, 'docs/store-listing/graphics', name), name === 'icon.png' ? await withAlpha(page, picture) : picture);
  }
  await browser.close();
})();
