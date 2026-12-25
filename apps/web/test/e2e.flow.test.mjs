/**
 * End-to-end smoke + core journey test against the built web dist bundle
 * and compiled @billsafe/core package.
 *
 * Run after `npm run build`:
 *   node --test apps/web/test/e2e.flow.test.mjs
 */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { after, before, test } from 'node:test';
import {
  VAULT_SCHEMA_VERSION,
  addDays,
  buildLegacySnapshotsFromV2,
  createDefaultProfileDoc,
  createTombstone,
  mergeRecordSets,
  migrateLegacyVaultsToV2,
  planIstReminders,
  verifyIngestRequest,
} from '../../../packages/core/dist/index.js';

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

let server;
let baseUrl;

before(async () => {
  assert.ok(fs.existsSync(path.join(DIST_DIR, 'index.html')), 'apps/web/dist/index.html missing — run npm run build first');

  server = http.createServer((req, res) => {
    const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
    const cleanPath = decodeURIComponent(reqUrl.pathname).replace(/^\/+/, '');
    let candidate = path.join(DIST_DIR, cleanPath);

    if (!cleanPath || (fs.existsSync(candidate) && fs.statSync(candidate).isDirectory())) {
      candidate = path.join(DIST_DIR, cleanPath, 'index.html');
    }
    if (!fs.existsSync(candidate)) {
      candidate = path.join(DIST_DIR, 'index.html');
    }

    const ext = path.extname(candidate);
    res.writeHead(200, { 'Content-Type': MIME_MAP[ext] || 'application/octet-stream' });
    fs.createReadStream(candidate).pipe(res);
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const addr = server.address();
  baseUrl = `http://127.0.0.1:${addr.port}`;
});

after(async () => {
  await new Promise((resolve) => server?.close(resolve));
});

test('serves built SPA routes, SEO files, and every referenced asset bundle', async () => {
  const routes = ['/', '/app', '/vault', '/add', '/claims', '/settings', '/something-broke', '/tools/complaint', '/tools/gstin', '/tools/lifespan'];
  for (const route of routes) {
    const res = await fetch(`${baseUrl}${route}`);
    assert.equal(res.status, 200, `Expected 200 for ${route}`);
    const html = await res.text();
    assert.match(html, /<div id="root">/i, `Missing root mount on ${route}`);
  }

  const indexHtml = await (await fetch(`${baseUrl}/`)).text();
  const assetRefs = [...indexHtml.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((m) => m[1]);
  assert.ok(assetRefs.length > 0, 'Expected bundled assets in index.html');
  for (const ref of assetRefs) {
    const res = await fetch(`${baseUrl}${ref}`);
    assert.equal(res.status, 200, `Missing referenced asset ${ref}`);
    const body = await res.arrayBuffer();
    assert.ok(body.byteLength > 0, `Empty asset ${ref}`);
  }

  const sitemap = await (await fetch(`${baseUrl}/sitemap.xml`)).text();
  assert.match(sitemap, /<urlset/i);
  const robots = await (await fetch(`${baseUrl}/robots.txt`)).text();
  assert.match(robots, /Sitemap:/i);

  const headersPath = path.join(DIST_DIR, '_headers');
  assert.ok(fs.existsSync(headersPath), 'Expected dist/_headers for Cloudflare edge rules');
  const headersContent = fs.readFileSync(headersPath, 'utf-8');
  assert.match(headersContent, /Content-Security-Policy:/);
  assert.match(headersContent, /\/assets\/\*/);
  assert.match(headersContent, /\/app\r?\n\s+X-Robots-Tag:\s*noindex,\s*nofollow/);
  assert.match(headersContent, /\/sitemap\.xml/);
  assert.match(headersContent, /\/robots\.txt/);
});

test('completes full bill lifecycle journey: migrate -> remind (IST) -> delete tombstone -> reversible backup', () => {
  const nowMs = Date.parse('2026-04-01T04:00:00.000Z'); // 09:30 IST
  const webLegacy = JSON.stringify({
    profile: { user_id: 'alice', email: 'alice@example.com', inbound_email_token: 'bs-0123456789abcdef0123456789abcdef' },
    assets: [{
      id: 'ac-1',
      user_id: 'alice',
      name: 'LG Dual Inverter AC',
      brand: 'LG',
      category: 'appliances',
      purchase_date: '2025-06-10',
      amount_paise: 4299000,
      warranty_months: 12,
      warranty_expires_on: '2026-06-10',
      expected_lifespan_months: 96,
      gstin_valid: true,
      ingest_source: 'upload',
      created_at: '2025-06-10T06:00:00.000Z',
    }],
    attachments: [],
    lifecycles: [],
    claims: [],
  });

  const migrated = migrateLegacyVaultsToV2({
    uid: 'alice',
    email: 'alice@example.com',
    webStateJson: webLegacy,
    androidStateJson: null,
    nowMs,
  });
  assert.equal(migrated.snapshot.assets.length, 1);
  assert.equal(migrated.snapshot.assets[0].schemaVersion, VAULT_SCHEMA_VERSION);

  const cutoffDate = addDays('2025-06-10', 300);
  assert.ok(cutoffDate, 'Expected Day-300 cutoff date');

  const profile = createDefaultProfileDoc('alice', 'alice@example.com');
  const fullSnap = {
    ...migrated.snapshot,
    profile,
    lifecycles: [
      {
        id: 'lc-cutoff',
        uid: 'alice',
        schemaVersion: VAULT_SCHEMA_VERSION,
        updatedAtMs: nowMs,
        deletedAtMs: null,
        version: 1,
        assetId: 'ac-1',
        kind: 'extended_warranty_cutoff',
        title: 'Extended warranty cutoff (300d) — LG Dual Inverter AC',
        dueDate: cutoffDate,
        repeatIntervalDays: null,
        lastCompletedAtIso: null,
        remindDays: [7, 1],
        doneAtIso: null,
        lastNotifiedDate: null,
      },
      {
        id: 'lc-warranty',
        uid: 'alice',
        schemaVersion: VAULT_SCHEMA_VERSION,
        updatedAtMs: nowMs,
        deletedAtMs: null,
        version: 1,
        assetId: 'ac-1',
        kind: 'warranty',
        title: 'LG Dual Inverter AC warranty ends',
        dueDate: '2026-06-10',
        repeatIntervalDays: null,
        lastCompletedAtIso: null,
        remindDays: [30, 7, 1],
        doneAtIso: null,
        lastNotifiedDate: null,
      },
    ],
  };

  // IST reminder planner triggers Day-300 cutoff right on IST window without duplicates
  const firstPlan = planIstReminders({
    uid: 'alice',
    now: new Date(`${cutoffDate}T04:00:00.000Z`), // 09:30 IST
    preferences: {
      emailReminders: true,
      pushReminders: true,
      localPushReminders: false,
      defaultRemindDays: [7, 1],
    },
    lifecycles: fullSnap.lifecycles,
    sentDedupeKeys: new Set(),
  });
  assert.ok(firstPlan.length >= 1, 'Expected reminder dispatch item for Day-300 cutoff');

  const secondPlan = planIstReminders({
    uid: 'alice',
    now: new Date(`${cutoffDate}T04:00:00.000Z`),
    preferences: {
      emailReminders: true,
      pushReminders: true,
      localPushReminders: false,
      defaultRemindDays: [7, 1],
    },
    lifecycles: fullSnap.lifecycles,
    sentDedupeKeys: new Set(firstPlan.map((p) => p.dedupeKey)),
  });
  assert.equal(secondPlan.length, 0, 'Duplicate reminders must be suppressed by dedupeKey');

  // Tombstone wins conflict resolution over older remote version
  const tomb = createTombstone(fullSnap.assets[0], nowMs + 5000);
  const resolved = mergeRecordSets([fullSnap.assets[0]], [tomb]);
  assert.equal(resolved.merged[0].deletedAtMs, nowMs + 5000);

  // Reversible legacy backup JSON preserves active records cleanly
  const backup = buildLegacySnapshotsFromV2(fullSnap);
  assert.equal(JSON.parse(backup.webStateJson).assets.length, 1);
  assert.equal(JSON.parse(backup.androidStateJson).assets.length, 1);
});

test('verifies inbound email HMAC guard rejects tampered requests', async () => {
  const result = await verifyIngestRequest({
    secret: 'test-only-hmac-secret-1234',
    rawBody: '{"token":"bs-0123456789abcdef0123456789abcdef"}',
    signatureHeader: 'sha256=deadbeef',
    timestampHeader: String(Math.floor(Date.now() / 1000)),
  });
  assert.equal(result.ok, false);
});
