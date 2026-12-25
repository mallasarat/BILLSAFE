export const STORAGE_ROOT = 'billsafe-vault';
export const DEFAULT_MAX_UPLOAD_BYTES = 10 * 1024 * 1024; // 10 MiB

export const ALLOWED_MIME_TYPES = new Set([
  'application/pdf',
  'image/webp',
  'image/jpeg',
  'image/png',
]);

export function sanitizeSegment(raw: string, fallback: string, maxLen = 64): string {
  const cleaned = raw
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9_-]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, maxLen);
  return cleaned || fallback;
}

export function sanitizeStorageFileName(fileName: string): string {
  const trimmed = fileName.trim() || 'bill.bin';
  const dotIdx = trimmed.lastIndexOf('.');
  const baseRaw = dotIdx > 0 ? trimmed.slice(0, dotIdx) : trimmed;
  const extRaw =
    dotIdx > 0 && dotIdx < trimmed.length - 1
      ? '.' + trimmed.slice(dotIdx + 1).toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 8)
      : '';
  const cleanBase = sanitizeSegment(baseRaw, 'bill', 48);
  return `${cleanBase}${extRaw}`;
}

export function buildR2ObjectKey(
  uid: string,
  assetId: string,
  attachmentId: string,
  fileName: string
): string {
  const safeUid = uid.trim();
  const safeAsset = sanitizeSegment(assetId, 'asset', 80);
  const safeAtt = sanitizeSegment(attachmentId, 'att', 80);
  const safeName = sanitizeStorageFileName(fileName);
  return `${STORAGE_ROOT}/${safeUid}/${safeAsset}/${safeAtt}-${safeName}`;
}

export function isAuthorizedR2Key(uid: string, key: string): boolean {
  if (!uid || !key) return false;
  if (key.includes('..') || key.includes('\\') || key.startsWith('/')) return false;
  return key.startsWith(`${STORAGE_ROOT}/${uid}/`);
}

export async function putUserFile(
  bucket: R2Bucket,
  params: {
    uid: string;
    assetId: string;
    attachmentId: string;
    fileName: string;
    mimeType: string;
    body: ArrayBuffer | ReadableStream | Uint8Array;
    sizeBytes: number;
    maxBytes?: number;
  }
): Promise<{ storagePath: string; mimeType: string; sizeBytes: number }> {
  const maxBytes = params.maxBytes ?? DEFAULT_MAX_UPLOAD_BYTES;
  const mime = params.mimeType.split(';')[0]?.trim().toLowerCase() ?? '';
  if (!ALLOWED_MIME_TYPES.has(mime)) {
    throw new Error('Unsupported file type. Allowed: PDF, WebP, PNG, JPEG.');
  }
  if (params.sizeBytes <= 0 || params.sizeBytes > maxBytes) {
    throw new Error(`File size must be between 1 byte and ${Math.round(maxBytes / (1024 * 1024))} MB.`);
  }
  const storagePath = buildR2ObjectKey(params.uid, params.assetId, params.attachmentId, params.fileName);
  await bucket.put(storagePath, params.body, {
    httpMetadata: {
      contentType: mime,
      contentDisposition: `attachment; filename="${sanitizeStorageFileName(params.fileName)}"`,
    },
    customMetadata: {
      uid: params.uid,
      assetId: params.assetId,
      attachmentId: params.attachmentId,
    },
  });
  return { storagePath, mimeType: mime, sizeBytes: params.sizeBytes };
}

export async function deleteAllUserFiles(bucket: R2Bucket, uid: string): Promise<number> {
  const prefix = `${STORAGE_ROOT}/${uid}/`;
  let cursor: string | undefined;
  let deleted = 0;
  do {
    const listed = await bucket.list({ prefix, cursor });
    if (listed.objects.length > 0) {
      await bucket.delete(listed.objects.map((o) => o.key));
      deleted += listed.objects.length;
    }
    cursor = listed.truncated ? listed.cursor : undefined;
  } while (cursor);
  return deleted;
}
