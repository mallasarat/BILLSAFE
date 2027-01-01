/**
 * Persistent owner-scoped attachment upload queue with exponential backoff,
 * per-account single-flight worker lock, and latest-queue reconciliation.
 *
 * Guarantees:
 * - An invoice B enqueued while invoice A is uploading is NEVER overwritten or lost.
 * - An invoice C deleted while uploading stays deleted (never resurrected).
 * - Concurrent flush calls for the same account share one active in-flight run.
 */

export interface PendingAttachmentUpload {
  ownerUid: string;
  assetId: string;
  attachmentId: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  attempts: number;
  nextRetryAtMs: number;
  queuedAtMs: number;
  lastError: string | null;
}

const MAX_BACKOFF_MS = 5 * 60 * 1000; // 5 minutes
const BASE_BACKOFF_MS = 2_000;

const activeFlushesByUid = new Map<string, Promise<FlushAttachmentQueueResult>>();

function queueKey(uid: string): string {
  return `billsafe_att_queue_v1_${uid}`;
}

export function computeBackoffDelayMs(attempts: number): number {
  const safeAttempts = Math.max(0, Math.min(attempts, 10));
  return Math.min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * 2 ** safeAttempts);
}

export function loadAttachmentQueue(uid: string): PendingAttachmentUpload[] {
  if (!uid) return [];
  try {
    const raw = localStorage.getItem(queueKey(uid));
    if (!raw) return [];
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (item): item is PendingAttachmentUpload =>
        Boolean(item && typeof item === 'object' && (item as PendingAttachmentUpload).ownerUid === uid)
    );
  } catch {
    return [];
  }
}

export function saveAttachmentQueue(uid: string, items: PendingAttachmentUpload[]): void {
  if (!uid) return;
  try {
    if (items.length === 0) {
      localStorage.removeItem(queueKey(uid));
    } else {
      localStorage.setItem(queueKey(uid), JSON.stringify(items));
    }
  } catch {
    // ignore quota error during queue cleanup
  }
}

export function enqueueAttachmentUpload(
  entry: Omit<PendingAttachmentUpload, 'attempts' | 'nextRetryAtMs' | 'queuedAtMs' | 'lastError'>,
  lastError: string | null = null,
  nowMs: number = Date.now()
): PendingAttachmentUpload[] {
  const existing = loadAttachmentQueue(entry.ownerUid);
  const byId = new Map<string, PendingAttachmentUpload>();
  for (const item of existing) {
    byId.set(item.attachmentId, item);
  }
  const prev = byId.get(entry.attachmentId);
  const nextItem: PendingAttachmentUpload = {
    ...entry,
    attempts: prev ? prev.attempts : 0,
    nextRetryAtMs: nowMs,
    queuedAtMs: prev ? prev.queuedAtMs : nowMs,
    lastError,
  };
  byId.set(entry.attachmentId, nextItem);
  const list = Array.from(byId.values());
  saveAttachmentQueue(entry.ownerUid, list);
  return list;
}

export function removeAttachmentFromQueue(uid: string, attachmentIds: readonly string[]): void {
  if (attachmentIds.length === 0) return;
  const drop = new Set(attachmentIds);
  const remaining = loadAttachmentQueue(uid).filter((i) => !drop.has(i.attachmentId));
  saveAttachmentQueue(uid, remaining);
}

export function clearAttachmentQueue(uid: string): void {
  saveAttachmentQueue(uid, []);
}

export interface FlushAttachmentQueueResult {
  uploadedPaths: Map<string, string>;
  deletedDuringUploadPaths: string[];
  missingLocalIds: string[];
  failedCount: number;
  remainingCount: number;
}

function reconcileQueueItem(
  uid: string,
  attachmentId: string,
  updater: (current: PendingAttachmentUpload) => PendingAttachmentUpload | null
): { existed: boolean; remainingCount: number } {
  const latest = loadAttachmentQueue(uid);
  const idx = latest.findIndex((i) => i.attachmentId === attachmentId);
  if (idx === -1) {
    return { existed: false, remainingCount: latest.length };
  }
  const updated = updater(latest[idx]!);
  if (updated === null) {
    latest.splice(idx, 1);
  } else {
    latest[idx] = updated;
  }
  saveAttachmentQueue(uid, latest);
  return { existed: true, remainingCount: latest.length };
}

/**
 * Uploads all due queued attachments using a per-account single-flight lock and
 * reconciles each result against the LATEST persisted queue so concurrent enqueues
 * or deletions are never overwritten.
 */
export function flushAttachmentUploadQueue(params: {
  uid: string;
  nowMs?: number;
  forceAll?: boolean;
  readLocalBlob: (attachmentId: string) => Promise<{ bytes: Uint8Array; mimeType: string; fileName: string } | null>;
  uploadBlob: (
    item: PendingAttachmentUpload,
    blob: { bytes: Uint8Array; mimeType: string; fileName: string }
  ) => Promise<string>;
}): Promise<FlushAttachmentQueueResult> {
  const existing = activeFlushesByUid.get(params.uid);
  if (existing) return existing;

  const run = (async (): Promise<FlushAttachmentQueueResult> => {
    const { uid, readLocalBlob, uploadBlob, forceAll = false } = params;
    const nowMs = params.nowMs ?? Date.now();
    const initialSnapshot = loadAttachmentQueue(uid);
    const uploadedPaths = new Map<string, string>();
    const deletedDuringUploadPaths: string[] = [];
    const missingLocalIds: string[] = [];
    let failedCount = 0;

    for (const snapshotItem of initialSnapshot) {
      // Re-check latest queue before starting each item in case it was removed mid-run.
      const currentItem = loadAttachmentQueue(uid).find(
        (i) => i.attachmentId === snapshotItem.attachmentId
      );
      if (!currentItem) continue;
      if (!forceAll && currentItem.nextRetryAtMs > nowMs) continue;

      const blob = await readLocalBlob(currentItem.attachmentId);
      if (!blob || blob.bytes.byteLength === 0) {
        const res = reconcileQueueItem(uid, currentItem.attachmentId, (latest) => ({
          ...latest,
          attempts: latest.attempts + 1,
          nextRetryAtMs: nowMs + computeBackoffDelayMs(latest.attempts + 1),
          lastError: 'Local copy missing on this device. Re-attach original file.',
        }));
        if (res.existed) {
          missingLocalIds.push(currentItem.attachmentId);
          failedCount += 1;
        }
        continue;
      }

      try {
        const storagePath = await uploadBlob(currentItem, blob);
        const res = reconcileQueueItem(uid, currentItem.attachmentId, () => null);
        if (res.existed) {
          uploadedPaths.set(currentItem.attachmentId, storagePath);
        } else {
          // Item was deleted while upload was in flight — report path so caller can clean up remote file.
          deletedDuringUploadPaths.push(storagePath);
        }
      } catch (err) {
        const errorMsg = err instanceof Error ? err.message : 'Upload failed. Will retry.';
        const res = reconcileQueueItem(uid, currentItem.attachmentId, (latest) => ({
          ...latest,
          attempts: latest.attempts + 1,
          nextRetryAtMs: nowMs + computeBackoffDelayMs(latest.attempts + 1),
          lastError: errorMsg,
        }));
        if (res.existed) {
          failedCount += 1;
        }
      }
    }

    return {
      uploadedPaths,
      deletedDuringUploadPaths,
      missingLocalIds,
      failedCount,
      remainingCount: loadAttachmentQueue(uid).length,
    };
  })().finally(() => {
    activeFlushesByUid.delete(params.uid);
  });

  activeFlushesByUid.set(params.uid, run);
  return run;
}
