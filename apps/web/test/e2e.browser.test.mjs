/**
 * Browser-based end-to-end test for adding a bill in BillSafe Web (Local Demo Vault).
 *
 * Uses playwright-core against the built `apps/web/dist` bundle.
 * Automatically reuses a local Chromium binary if present (CHROME_PATH or Playwright cache).
 *
 * Run after `npm run build`:
 *   npm run test:e2e:browser
 */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { after, before, test } from 'node:test';
import { chromium } from 'playwright-core';
import { unzipSync } from 'fflate';

const DIST_DIR = path.resolve(process.cwd(), 'apps/web/dist');

const MIME_MAP = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.xml': 'application/xml; charset=utf-8',
  '.txt': 'text/plain; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
};

function findChromiumExecutable() {
  if (process.env.CHROME_PATH && fs.existsSync(process.env.CHROME_PATH)) {
    return process.env.CHROME_PATH;
  }

  const cacheRoots = [
    process.env.PLAYWRIGHT_BROWSERS_PATH,
    process.env.LOCALAPPDATA ? path.join(process.env.LOCALAPPDATA, 'ms-playwright') : null,
    path.join(os.homedir(), '.cache', 'ms-playwright'),
    path.join(os.homedir(), 'Library', 'Caches', 'ms-playwright'),
  ].filter(Boolean);

  for (const root of cacheRoots) {
    if (!fs.existsSync(root)) continue;
    const entries = fs
      .readdirSync(root)
      .filter((name) => name.startsWith('chromium-'))
      .sort()
      .reverse();
    for (const entry of entries) {
      const candidates = [
        path.join(root, entry, 'chrome-win64', 'chrome.exe'),
        path.join(root, entry, 'chrome-win', 'chrome.exe'),
        path.join(root, entry, 'chrome-linux', 'chrome'),
        path.join(root, entry, 'chrome-linux64', 'chrome'),
        path.join(root, entry, 'chrome-mac', 'Chromium.app', 'Contents', 'MacOS', 'Chromium'),
      ];
      for (const candidate of candidates) {
        if (fs.existsSync(candidate)) return candidate;
      }
    }
  }
  return undefined;
}

let server;
let baseUrl;
let browser;

before(async () => {
  assert.ok(
    fs.existsSync(path.join(DIST_DIR, 'index.html')),
    'apps/web/dist/index.html missing — run `npm run build` first'
  );

  server = http.createServer((req, res) => {
    const rawUrl = (req.url || '/').split('?')[0];
    let filePath = path.join(DIST_DIR, rawUrl === '/' ? 'index.html' : rawUrl);

    if (!filePath.startsWith(DIST_DIR)) {
      res.writeHead(403);
      res.end('Forbidden');
      return;
    }

    if (fs.existsSync(filePath) && fs.statSync(filePath).isDirectory()) {
      filePath = path.join(filePath, 'index.html');
    } else if (!fs.existsSync(filePath) && !path.extname(rawUrl)) {
      filePath = path.join(DIST_DIR, 'index.html');
    }

    if (!fs.existsSync(filePath)) {
      res.writeHead(404);
      res.end('Not Found');
      return;
    }

    const ext = path.extname(filePath);
    res.writeHead(200, { 'Content-Type': MIME_MAP[ext] || 'application/octet-stream' });
    fs.createReadStream(filePath).pipe(res);
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const address = server.address();
  baseUrl = `http://127.0.0.1:${address.port}`;

  const executablePath = findChromiumExecutable();
  browser = await chromium.launch({
    headless: true,
    ...(executablePath ? { executablePath } : {}),
  });
});

after(async () => {
  if (browser) await browser.close();
  if (server) await new Promise((resolve) => server.close(resolve));
});

test('adds a bill manually in demo vault, persists across reload, and omits Resend claim', async () => {
  const context = await browser.newContext();
  const page = await context.newPage();
  const pageErrors = [];
  page.on('pageerror', (err) => pageErrors.push(err.message));

  try {
    // 1. Open auth screen and launch Local Demo Vault
    await page.goto(`${baseUrl}/auth`, { waitUntil: 'networkidle' });
    await page.getByRole('button', { name: /Explore Local Demo Vault/i }).click();
    await page.waitForURL('**/app');

    // 2. Navigate to Add Bill and skip scan
    await page.goto(`${baseUrl}/app/add`, { waitUntil: 'networkidle' });
    await page.getByRole('button', { name: /Skip scan and enter details manually/i }).click();

    // 3. Fill bill fields
    await page.getByPlaceholder('e.g., Voltas 1.5T Inverter Split AC').fill('Bosch 7kg Front-Load Washer');
    await page.locator('select').first().selectOption('washing_machine');
    await page.getByPlaceholder('e.g., Voltas, Samsung, Apple').fill('Bosch');
    await page.getByPlaceholder('41990').fill('34990');
    await page.locator('input[type="date"]').first().fill('2026-01-15');
    await page.locator('input[type="number"]').nth(1).fill('24');
    await page.getByPlaceholder('Optional but recommended for claims').fill('BOSCH-WSH-202601');
    await page.getByPlaceholder('Reliance Digital / Amazon').fill('Croma');
    await page.getByPlaceholder('INV-RD-2026-4812').fill('INV-E2E-2026');
    await page.getByPlaceholder('15-character GSTIN from tax invoice').fill('27AAACR5055K1Z7');

    // GSTIN checksum feedback should validate live with honest format label
    await page.getByText(/Format & checksum valid/i).waitFor({ timeout: 5000 });

    // 4. Review summary on Step 3
    await page.getByRole('button', { name: /Confirm & continue to Save/i }).click();
    await page.getByText('Ready to save').waitFor({ timeout: 5000 });
    await page.getByText('Bosch 7kg Front-Load Washer').waitFor({ timeout: 5000 });
    await page.getByText('₹34,990').waitFor({ timeout: 5000 });

    // 5. Save and verify detail view + persistence after reload
    await page.getByRole('button', { name: /Save bill to file/i }).click();
    await page.waitForURL('**/app/assets/asset-*', { timeout: 10000 });
    await page.getByRole('heading', { name: 'Bosch 7kg Front-Load Washer' }).waitFor({ timeout: 5000 });
    await page.getByText('Croma').first().waitFor({ timeout: 5000 });
    await page.getByText('₹34,990').first().waitFor({ timeout: 5000 });

    await page.reload({ waitUntil: 'networkidle' });
    await page.getByRole('heading', { name: 'Bosch 7kg Front-Load Washer' }).waitFor({ timeout: 5000 });
    await page.getByText('Croma').first().waitFor({ timeout: 5000 });

    // 6. Confirm unimplemented Resend email reminders claim is gone and inactive forwarding actions are hidden
    await page.goto(`${baseUrl}/app/settings`, { waitUntil: 'networkidle' });
    await page.getByRole('heading', { name: 'Reminders' }).waitFor({ timeout: 5000 });
    const settingsText = await page.locator('body').innerText();
    assert.ok(!/Resend/i.test(settingsText), 'Settings page must not claim Resend email delivery');
    assert.match(settingsText, /Scheduled email reminders are not active/i);
    assert.equal(await page.getByRole('button', { name: /^Rotate$/i }).count(), 0);
    assert.equal(await page.getByRole('button', { name: /^Copy$/i }).count(), 0);

    // 7. Confirm public complaint builder leaves amount/date blank by default
    await page.goto(`${baseUrl}/tools/complaint-letter`, { waitUntil: 'networkidle' });
    const amountValue = await page.getByPlaceholder('Enter invoice total').inputValue();
    assert.equal(amountValue, '', 'Complaint builder must not default to a fabricated price');

    // 8. Confirm landing page uses sharpened positioning copy
    await page.goto(`${baseUrl}/`, { waitUntil: 'networkidle' });
    const landingText = await page.locator('body').innerText();
    assert.match(landingText, /Every bill\.\s*Every warranty\.\s*One safe place\./i);

    assert.deepEqual(pageErrors, [], `Unexpected page errors: ${pageErrors.join('; ')}`);
  } finally {
    await context.close();
  }
});

test('premium UI: responsive landing, walkthrough, theme, Inbox, quick-save and vault search', async () => {
  const context = await browser.newContext({ viewport: { width: 1440, height: 1000 } });
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  const screenshotDir = process.env.BILLSAFE_SCREENSHOT_DIR;
  const out = screenshotDir ? path.resolve(screenshotDir) : null;
  if (out) fs.mkdirSync(out, { recursive: true });
  const assertFits = async (name) => {
    const { scrollWidth, clientWidth } = await page.evaluate(() => ({ scrollWidth: document.documentElement.scrollWidth, clientWidth: document.documentElement.clientWidth }));
    assert.ok(scrollWidth <= clientWidth + 1, `${name}: overflow ${scrollWidth} > ${clientWidth}`);
  };
  const screenshot = async (name, fullPage = false) => {
    if (!out) return;
    await page.waitForTimeout(400);
    await page.screenshot({ path: path.join(out, name + '.png'), fullPage, animations: 'disabled' });
  };
  try {
    await page.goto(baseUrl, { waitUntil: 'networkidle' });
    await page.getByRole('heading', { name: /Every bill/ }).waitFor();
    await page.getByRole('button', { name: 'Warranty', exact: true }).click();
    await page.getByText('Coverage recorded.', { exact: true }).waitFor();
    await page.getByRole('button', { name: 'Claim', exact: true }).click();
    await page.getByText('Evidence, in one place.', { exact: true }).waitFor();
    await page.getByRole('button', { name: 'Play walkthrough', exact: true }).click();
    await page.getByRole('button', { name: 'Pause walkthrough' }).click();
    await page.getByRole('button', { name: 'Receipt', exact: true }).click();
    await screenshot('landing-desktop');
    for (const width of [320, 390, 430, 768, 1024, 1440]) {
      await page.setViewportSize({ width, height: 920 });
      await assertFits('landing ' + width);
      if (width === 390) await screenshot('landing-mobile');
    }
    await page.getByRole('button', { name: 'Switch to dark theme' }).click();
    assert.equal(await page.locator('html').getAttribute('data-theme'), 'dark');
    await screenshot('landing-dark');
    await page.reload({waitUntil:'networkidle'});
    assert.equal(await page.locator('html').getAttribute('data-theme'), 'dark');
    await page.getByRole('button', { name: 'Switch to light theme' }).click();
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.waitForFunction(() => document.querySelector('button[aria-label="Play walkthrough"]')?.disabled === true);
    assert.ok(await page.getByRole('button', { name: 'Play walkthrough' }).isDisabled());
    await page.getByRole('button', { name: 'Warranty', exact: true }).click();
    await page.getByText('Coverage recorded.', {exact:true}).waitFor();
    await page.emulateMedia({ reducedMotion: 'no-preference' });
    if (out) {
      // Reveal each bento area before taking the full-page screenshot.
      const height = await page.evaluate(()=>document.documentElement.scrollHeight);
      for (let y = 600; y < height; y += 600) {
        await page.evaluate(y=>window.scrollTo(0,y),y);
        await page.waitForTimeout(320);
      }
      await page.evaluate(()=>window.scrollTo(0,0));
      await screenshot('landing-full', true);
    }
    await page.getByRole('button', { name: 'Explore the demo', exact: true }).first().click();
    await page.waitForURL('**/app');
    await page.getByRole('heading', { name: 'Overview' }).waitFor();
    await screenshot('dashboard-desktop');
    await page.goto(baseUrl + '/app/add', {waitUntil:'networkidle'});
    const pixel = Buffer.from(await page.evaluate(() => {
      const canvas = document.createElement('canvas');
      canvas.width = 300; canvas.height = 180;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#ffffff'; ctx.fillRect(0,0,300,180); ctx.fillStyle = '#191919'; ctx.font = '16px sans-serif';
      ctx.fillText('SAMPLE RECEIPT', 20, 40); ctx.fillText('Test record', 20, 70);
      return canvas.toDataURL('image/png').split(',')[1];
    }), 'base64');
    await page.locator('label').filter({ hasText: 'Quick Save (review later)' }).locator('input[type=file]').setInputFiles({name:'QA-receipt.png', mimeType:'image/png', buffer:pixel});
    await page.waitForURL('**/app/inbox?saved=*', {timeout:10000});
    await page.getByText('Saved on this device.', {exact:true}).waitFor();
    await screenshot('inbox-desktop');
    await page.getByRole('link', {name:'Open invoice'}).click();
    await page.reload({waitUntil:'networkidle'});
    await page.getByRole('button', {name:/Documents/}).click();
    const downloadButton = page.getByRole('button', {name:'Download', exact:true}).first();
    await downloadButton.waitFor();
    const downloadPromise = page.waitForEvent('download');
    await downloadButton.click();
    const download = await downloadPromise;
    const downloadedPath = await download.path();
    assert.deepEqual(fs.readFileSync(downloadedPath), pixel, 'Quick Save must preserve the exact original bytes after reload');
    await page.goto(baseUrl+'/app', {waitUntil:'networkidle'});
    await page.getByRole('searchbox', {name:'Search your bill vault'}).fill('QA receipt');
    await page.getByRole('button', {name:'Search',exact:true}).click();
    await page.waitForURL(url => url.pathname === '/app/vault' && url.searchParams.get('q') === 'QA receipt');
    await page.getByRole('searchbox', {name:'Search bills'}).waitFor();
    assert.equal(await page.getByRole('searchbox', {name:'Search bills'}).inputValue(), 'QA receipt');
    await page.getByText('QA receipt',{exact:true}).first().waitFor();
    await page.getByRole('button', { name:'Clear search' }).click();
    await page.waitForURL('**/app/vault');
    await screenshot('vault-desktop');
    await page.goto(baseUrl+'/app/settings',{waitUntil:'networkidle'});
    const zipPromise = page.waitForEvent('download');
    await page.getByRole('button',{name:'Export Vault ZIP',exact:true}).click();
    const archive = await zipPromise;
    const archiveBytes = fs.readFileSync(await archive.path());
    const files = unzipSync(archiveBytes);
    assert.ok(Object.values(files).some(bytes=>Buffer.from(bytes).equals(pixel)), 'ZIP must include the byte-identical original receipt');
    await page.locator('input[accept="application/zip,.zip"]').setInputFiles({name:'QA-vault.zip',mimeType:'application/zip',buffer:archiveBytes});
    const dialog = page.getByRole('dialog',{name:'Preview backup restore'});
    await dialog.waitFor();
    await page.keyboard.press('Tab');
    assert.equal(await dialog.evaluate(el => el.contains(document.activeElement)), true);
    await page.keyboard.press('Escape');
    await dialog.waitFor({state:'hidden'});
    await page.setViewportSize({width:390,height:844});
    for(const route of ['/app','/app/vault','/app/add','/app/inbox','/app/claims','/app/something-broke','/app/settings']) {
      await page.goto(baseUrl+route,{waitUntil:'networkidle'});
      await page.locator('main h1').first().waitFor();
      await assertFits(route);
      if (route==='/app') await screenshot('dashboard-mobile');
      if (route==='/app/vault') await screenshot('vault-mobile');
    }
    assert.deepEqual(errors,[]);
  } finally { await context.close(); }
});
