import { describe, expect, it } from 'vitest';
import {
  computeHmacSha256Hex,
  processInboundEmailEvent,
  verifyIngestRequest,
  type StoredIngestDeps,
} from '../src/emailIngest.js';

const SECRET = 'billsafe-test-webhook-secret-32chars!';
const TOKEN = 'bs-0123456789abcdef0123456789abcdef';

function createMemoryDeps(overrides: Partial<StoredIngestDeps> = {}) {
  const processed = new Set<string>();
  const storedObjects: Array<{ path: string; mime: string }> = [];
  const savedAssets: Array<Record<string, unknown>> = [];
  const verifications: Array<{ uid: string; code: string }> = [];

  const deps: StoredIngestDeps = {
    lookupUserByToken: async (t) => (t === TOKEN ? 'uid-alice' : null),
    saveGmailVerification: async (uid, code) => {
      verifications.push({ uid, code });
    },
    hasProcessedEvent: async (uid, eventKey) => processed.has(`${uid}:${eventKey}`),
    findDuplicateAssetId: async () => null,
    storeAttachmentBytes: async ({ storagePath, mimeType }) => {
      storedObjects.push({ path: storagePath, mime: mimeType });
    },
    saveIngestedRecords: async ({ uid, eventKey, asset }) => {
      processed.add(`${uid}:${eventKey}`);
      savedAssets.push(asset);
    },
    nowMs: () => 1760000000000,
    createId: (p) => `${p}_test1`,
    ...overrides,
  };

  return { deps, processed, storedObjects, savedAssets, verifications };
}

describe('emailIngest receiver', () => {
  it('verifies HMAC-SHA256 signatures and rejects stale or invalid requests', async () => {
    const body = JSON.stringify({ hello: 'world' });
    const now = 1760000000000;
    const ts = String(now);
    const sig = await computeHmacSha256Hex(SECRET, `${ts}.${body}`);

    expect(
      (
        await verifyIngestRequest({
          authorizationHeader: null,
          signatureHeader: `sha256=${sig}`,
          timestampHeader: ts,
          rawBody: body,
          secret: SECRET,
          nowMs: now,
        })
      ).ok
    ).toBe(true);

    // Expired timestamp rejected
    expect(
      (
        await verifyIngestRequest({
          authorizationHeader: null,
          signatureHeader: `sha256=${sig}`,
          timestampHeader: String(now - 10 * 60 * 1000),
          rawBody: body,
          secret: SECRET,
          nowMs: now,
        })
      ).ok
    ).toBe(false);

    // Wrong Bearer token rejected
    expect(
      (
        await verifyIngestRequest({
          authorizationHeader: 'Bearer wrong-secret',
          signatureHeader: null,
          timestampHeader: null,
          rawBody: body,
          secret: SECRET,
          nowMs: now,
        })
      ).ok
    ).toBe(false);
  });

  it('rejects unknown token and stores valid bill attachment + deduplicates retries', async () => {
    const { deps, storedObjects, savedAssets } = createMemoryDeps();

    const unknownRes = await processInboundEmailEvent(
      {
        type: 'invoice_ingested',
        inbound_email_token: 'bs-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
        asset: { name: 'Mystery AC' },
      },
      deps
    );
    expect(unknownRes.statusCode).toBe(404);
    expect(unknownRes.retryable).toBe(false);

    const validEvent = {
      type: 'invoice_ingested' as const,
      event_id: 'msg-123@amazon.in',
      inbound_email_token: TOKEN,
      asset: {
        name: 'Voltas 1.5T AC',
        brand: 'Voltas',
        category: 'ac',
        purchase_date: '2026-06-01',
        amount_paise: 3899000,
      },
      attachment: {
        mime_type: 'application/pdf',
        ext: 'pdf',
        size_bytes: 12,
        file_sha256: 'abc123',
        content_base64: Buffer.from('fake-pdf-123').toString('base64'),
      },
    };

    const first = await processInboundEmailEvent(validEvent, deps);
    expect(first.statusCode).toBe(201);
    expect(storedObjects).toHaveLength(1);
    expect(storedObjects[0]?.path).toContain('billsafe-vault/uid-alice/');
    expect(savedAssets).toHaveLength(1);

    const second = await processInboundEmailEvent(validEvent, deps);
    expect(second.statusCode).toBe(200);
    expect(second.body.status).toBe('duplicate');
    expect(savedAssets).toHaveLength(1);
  });

  it('returns 503 retryable error on transient storage failure without marking event processed', async () => {
    const { deps, processed } = createMemoryDeps({
      storeAttachmentBytes: async () => {
        throw new Error('Storage temporarily unavailable');
      },
    });
    const res = await processInboundEmailEvent(
      {
        type: 'invoice_ingested',
        event_id: 'msg-transient',
        inbound_email_token: TOKEN,
        asset: { name: 'LG Fridge' },
        attachment: {
          mime_type: 'image/jpeg',
          ext: 'jpg',
          size_bytes: 5,
          file_sha256: 'def456',
          content_base64: Buffer.from('hello').toString('base64'),
        },
      },
      deps
    );
    expect(res.statusCode).toBe(503);
    expect(res.retryable).toBe(true);
    expect(processed.size).toBe(0);
  });

  it('rejects unsupported MIME type cleanly', async () => {
    const { deps } = createMemoryDeps();
    const res = await processInboundEmailEvent(
      {
        type: 'invoice_ingested',
        inbound_email_token: TOKEN,
        asset: { name: 'Bad file' },
        attachment: {
          mime_type: 'application/x-msdownload',
          ext: 'exe',
          size_bytes: 10,
          file_sha256: 'bad',
          content_base64: Buffer.from('MZ12345678').toString('base64'),
        },
      },
      deps
    );
    expect(res.statusCode).toBe(415);
    expect(res.retryable).toBe(false);
  });
});
