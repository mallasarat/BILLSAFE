import { beforeEach, describe, expect, it } from 'vitest';
import {
  clearAttachmentQueue,
  computeBackoffDelayMs,
  enqueueAttachmentUpload,
  flushAttachmentUploadQueue,
  loadAttachmentQueue,
  removeAttachmentFromQueue,
} from '../src/lib/attachmentQueue';

const store = new Map<string, string>();
const fakeLocalStorage = {
  getItem: (k: string) => store.get(k) ?? null,
  setItem: (k: string, v: string) => {
    store.set(k, v);
  },
  removeItem: (k: string) => {
    store.delete(k);
  },
  clear: () => store.clear(),
};

Object.defineProperty(globalThis, 'localStorage', {
  value: fakeLocalStorage,
  configurable: true,
});

describe('attachmentQueue', () => {
  beforeEach(() => {
    store.clear();
  });

  it('deduplicates repeated enqueues and isolates accounts', () => {
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-1',
      attachmentId: 'att-1',
      fileName: 'bill.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 1200,
    });
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-1',
      attachmentId: 'att-1',
      fileName: 'bill.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 1200,
    });
    enqueueAttachmentUpload({
      ownerUid: 'user-b',
      assetId: 'asset-2',
      attachmentId: 'att-2',
      fileName: 'other.jpg',
      mimeType: 'image/jpeg',
      sizeBytes: 500,
    });

    expect(loadAttachmentQueue('user-a')).toHaveLength(1);
    expect(loadAttachmentQueue('user-b')).toHaveLength(1);
    expect(loadAttachmentQueue('user-b')[0]?.attachmentId).toBe('att-2');
  });

  it('applies exponential backoff on failure and retries cleanly when forced', async () => {
    expect(computeBackoffDelayMs(0)).toBe(2000);
    expect(computeBackoffDelayMs(1)).toBe(4000);
    expect(computeBackoffDelayMs(2)).toBe(8000);
    expect(computeBackoffDelayMs(20)).toBe(5 * 60 * 1000);

    const now = 1_000_000;
    enqueueAttachmentUpload(
      {
        ownerUid: 'user-a',
        assetId: 'asset-1',
        attachmentId: 'att-1',
        fileName: 'bill.pdf',
        mimeType: 'application/pdf',
        sizeBytes: 4,
      },
      'offline',
      now
    );

    const first = await flushAttachmentUploadQueue({
      uid: 'user-a',
      nowMs: now,
      readLocalBlob: async () => ({
        bytes: new Uint8Array([1, 2, 3, 4]),
        mimeType: 'application/pdf',
        fileName: 'bill.pdf',
      }),
      uploadBlob: async () => {
        throw new Error('network down');
      },
    });
    expect(first.failedCount).toBe(1);
    expect(first.remainingCount).toBe(1);
    expect(loadAttachmentQueue('user-a')[0]?.nextRetryAtMs).toBeGreaterThan(now);

    let uploadCalls = 0;
    const skipped = await flushAttachmentUploadQueue({
      uid: 'user-a',
      nowMs: now + 500,
      readLocalBlob: async () => ({
        bytes: new Uint8Array([1, 2, 3, 4]),
        mimeType: 'application/pdf',
        fileName: 'bill.pdf',
      }),
      uploadBlob: async () => {
        uploadCalls += 1;
        return 'user-a/asset-1/att-1-bill.pdf';
      },
    });
    expect(uploadCalls).toBe(0);
    expect(skipped.remainingCount).toBe(1);

    const recovered = await flushAttachmentUploadQueue({
      uid: 'user-a',
      nowMs: now + 500,
      forceAll: true,
      readLocalBlob: async () => ({
        bytes: new Uint8Array([1, 2, 3, 4]),
        mimeType: 'application/pdf',
        fileName: 'bill.pdf',
      }),
      uploadBlob: async () => 'user-a/asset-1/att-1-bill.pdf',
    });
    expect(recovered.uploadedPaths.get('att-1')).toBe('user-a/asset-1/att-1-bill.pdf');
    expect(recovered.remainingCount).toBe(0);
  });

  it('preserves invoice B enqueued mid-upload, drops deleted invoice C, and shares one active flush per account', async () => {
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-a',
      attachmentId: 'att-a',
      fileName: 'a.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 10,
    });
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-c',
      attachmentId: 'att-c',
      fileName: 'c.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 10,
    });

    let uploadCount = 0;
    let releaseUpload!: () => void;
    const gate = new Promise<void>((resolve) => {
      releaseUpload = resolve;
    });

    const flush1 = flushAttachmentUploadQueue({
      uid: 'user-a',
      forceAll: true,
      readLocalBlob: async (id) => ({
        bytes: new Uint8Array([1, 2, 3]),
        mimeType: 'application/pdf',
        fileName: `${id}.pdf`,
      }),
      uploadBlob: async (item) => {
        uploadCount += 1;
        await gate;
        return `user-a/${item.assetId}/${item.attachmentId}-${item.fileName}`;
      },
    });

    // Second concurrent flush call for same account must reuse the active promise
    const flush2 = flushAttachmentUploadQueue({
      uid: 'user-a',
      forceAll: true,
      readLocalBlob: async () => null,
      uploadBlob: async () => 'should-not-run',
    });
    expect(flush1).toBe(flush2);

    // Enqueue invoice B AND delete invoice C while A is uploading
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-b',
      attachmentId: 'att-b',
      fileName: 'b.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 20,
    });
    removeAttachmentFromQueue('user-a', ['att-c']);

    releaseUpload();
    const res = await flush1;

    expect(uploadCount).toBe(1);
    expect(res.uploadedPaths.has('att-a')).toBe(true);
    // Invoice C was deleted before its turn so it must never upload
    expect(res.uploadedPaths.has('att-c')).toBe(false);
    // Invoice B arrived mid-upload and MUST remain intact in the queue
    const remainingIds = loadAttachmentQueue('user-a').map((i) => i.attachmentId);
    expect(remainingIds).toEqual(['att-b']);
  });

  it('tracks an item deleted while its own upload was in flight for remote cleanup', async () => {
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-d',
      attachmentId: 'att-d',
      fileName: 'd.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 10,
    });

    const res = await flushAttachmentUploadQueue({
      uid: 'user-a',
      forceAll: true,
      readLocalBlob: async () => ({
        bytes: new Uint8Array([9]),
        mimeType: 'application/pdf',
        fileName: 'd.pdf',
      }),
      uploadBlob: async () => {
        removeAttachmentFromQueue('user-a', ['att-d']);
        return 'user-a/asset-d/att-d-d.pdf';
      },
    });

    expect(res.uploadedPaths.size).toBe(0);
    expect(res.deletedDuringUploadPaths).toEqual(['user-a/asset-d/att-d-d.pdf']);
    expect(loadAttachmentQueue('user-a')).toHaveLength(0);
  });

  it('keeps entries with clear error when local bytes are missing and supports cleanup', async () => {
    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-1',
      attachmentId: 'att-missing',
      fileName: 'gone.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 100,
    });
    const res = await flushAttachmentUploadQueue({
      uid: 'user-a',
      readLocalBlob: async () => null,
      uploadBlob: async () => 'unused',
    });
    expect(res.missingLocalIds).toEqual(['att-missing']);
    expect(loadAttachmentQueue('user-a')[0]?.lastError).toMatch(/missing/i);

    removeAttachmentFromQueue('user-a', ['att-missing']);
    expect(loadAttachmentQueue('user-a')).toHaveLength(0);

    enqueueAttachmentUpload({
      ownerUid: 'user-a',
      assetId: 'asset-2',
      attachmentId: 'att-x',
      fileName: 'x.pdf',
      mimeType: 'application/pdf',
      sizeBytes: 10,
    });
    clearAttachmentQueue('user-a');
    expect(loadAttachmentQueue('user-a')).toHaveLength(0);
  });
});
