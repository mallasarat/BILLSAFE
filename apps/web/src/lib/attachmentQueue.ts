/**
 * Persistent owner-scoped attachment upload queue with exponential backoff.
 * Ensures offline or interrupted invoice uploads resume cleanly across restarts
 * without creating duplicate uploads or marking incomplete records as backed up.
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
  missingLocalIds: string[];
  failedCount: number;
  remainingCount: number;
}

/**
 * Uploads all due queued attachments using injectable blob lookup and uploader functions
 * so the retry/backoff/dedupe logic is 100% unit-testable.
 */
async function drainQueue(params: {
  uid: string;
  nowMs?: number;
  forceAll?: boolean;
  readLocalBlob: (attachmentId: string) => Promise<{ bytes: Uint8Array; mimeType: string; fileName: string } | null>;
  uploadBlob: (item: PendingAttachmentUpload, blob: { bytes: Uint8Array; mimeType: string; fileName: string }) => Promise<string>;
}): Promise<FlushAttachmentQueueResult> {
  const { uid, readLocalBlob, uploadBlob, forceAll = false } = params;
  const nowMs = params.nowMs ?? Date.now();
  const queue = loadAttachmentQueue(uid);
  const uploadedPaths = new Map<string, string>();
  const missingLocalIds: string[] = [];
  const nextQueue: PendingAttachmentUpload[] = [];
  let failedCount = 0;

  for (const item of queue) {
    if (!forceAll && item.nextRetryAtMs > nowMs) {
      nextQueue.push(item);
      continue;
    }

    const blob = await readLocalBlob(item.attachmentId);
    if (!blob || blob.bytes.byteLength === 0) {
      missingLocalIds.push(item.attachmentId);
      nextQueue.push({
        ...item,
        attempts: item.attempts + 1,
        nextRetryAtMs: nowMs + computeBackoffDelayMs(item.attempts + 1),
        lastError: 'Local copy missing on this device. Re-attach original file.',
      });
      failedCount += 1;
      continue;
    }

    try {
      const storagePath = await uploadBlob(item, blob);
      uploadedPaths.set(item.attachmentId, storagePath);
    } catch (err) {
      const attempts = item.attempts + 1;
      failedCount += 1;
      nextQueue.push({
        ...item,
        attempts,
        nextRetryAtMs: nowMs + computeBackoffDelayMs(attempts),
        lastError: err instanceof Error ? err.message : 'Upload failed. Will retry.',
      });
    }
  }

  // A save or deletion may have happened while the remote write was pending.
  const original = new Map(queue.map(i => [i.attachmentId, i]));
  const retries = new Map(nextQueue.map(i => [i.attachmentId, i]));
  const merged = loadAttachmentQueue(uid).flatMap(current => {
    const id = current.attachmentId;
    if (JSON.stringify(original.get(id)) !== JSON.stringify(current)) {
      uploadedPaths.delete(id);
      return [current];
    }
    const retry = retries.get(id);
    return retry ? [retry] : [];
  });
  saveAttachmentQueue(uid, merged);
  return {
    uploadedPaths,
    missingLocalIds,
    failedCount,
    remainingCount: merged.length,
  };
}

const inFlight = new Map<string, Promise<FlushAttachmentQueueResult>>();
export function flushAttachmentUploadQueue(params: Parameters<typeof drainQueue>[0]) {
  const active = inFlight.get(params.uid);
  if (active) return active;
  const task = drainQueue(params).finally(() => inFlight.delete(params.uid));
  inFlight.set(params.uid, task);
  return task;
}
