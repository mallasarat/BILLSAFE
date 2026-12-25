import type { User as FirebaseUser } from 'firebase/auth';
import type { VaultV2Snapshot } from '@billsafe/core';
import type { OutboxMutation } from './vaultV2Sync';

export const CLOUDFLARE_API_BASE_URL = (
  (import.meta.env.VITE_API_BASE_URL as string | undefined) || ''
).replace(/\/$/, '');

export class CloudflareApiError extends Error {
  status: number;
  code: string;

  constructor(message: string, status: number, code = '') {
    super(message);
    this.name = 'CloudflareApiError';
    this.status = status;
    this.code = code;
  }
}

function apiUrl(path: string): string {
  return `${CLOUDFLARE_API_BASE_URL}${path}`;
}

async function authHeaders(user: FirebaseUser, extra?: Record<string, string>): Promise<Headers> {
  const token = await user.getIdToken();
  const headers = new Headers(extra);
  headers.set('Authorization', `Bearer ${token}`);
  return headers;
}

async function parseError(res: Response): Promise<CloudflareApiError> {
  let message = `Request failed (HTTP ${res.status}).`;
  let code = '';
  try {
    const body = (await res.json()) as { error?: string; code?: string };
    if (typeof body.error === 'string' && body.error) message = body.error;
    if (typeof body.code === 'string') code = body.code;
  } catch {
    // ignore non-JSON error body
  }
  return new CloudflareApiError(message, res.status, code);
}

export async function cfFetchVault(
  user: FirebaseUser
): Promise<{ snapshot: VaultV2Snapshot; created: boolean }> {
  const headers = await authHeaders(user);
  const res = await fetch(apiUrl('/api/vault'), { method: 'GET', headers });
  if (!res.ok) throw await parseError(res);
  return (await res.json()) as { snapshot: VaultV2Snapshot; created: boolean };
}

export async function cfSyncMutations(
  user: FirebaseUser,
  mutations: OutboxMutation[]
): Promise<{ accepted: number; skippedStale: number }> {
  const headers = await authHeaders(user, { 'Content-Type': 'application/json' });
  const res = await fetch(apiUrl('/api/vault/sync'), {
    method: 'POST',
    headers,
    body: JSON.stringify({
      mutations: mutations.map((m) => ({
        subcollection: m.subcollection,
        id: m.id,
        payload: m.payload,
      })),
    }),
  });
  if (!res.ok) throw await parseError(res);
  return (await res.json()) as { accepted: number; skippedStale: number };
}

export async function cfRotateInboundToken(
  user: FirebaseUser
): Promise<{ token: string; serverEnforced: boolean }> {
  const headers = await authHeaders(user, { 'Content-Type': 'application/json' });
  const res = await fetch(apiUrl('/api/inbound-token/rotate'), { method: 'POST', headers });
  if (!res.ok) throw await parseError(res);
  return (await res.json()) as { token: string; serverEnforced: boolean };
}

export async function cfSubmitFeedback(
  user: FirebaseUser,
  entry: { category: string; pagePath: string; message: string }
): Promise<{ id: string; ok: boolean }> {
  const headers = await authHeaders(user, { 'Content-Type': 'application/json' });
  const res = await fetch(apiUrl('/api/feedback'), {
    method: 'POST',
    headers,
    body: JSON.stringify(entry),
  });
  if (!res.ok) throw await parseError(res);
  return (await res.json()) as { id: string; ok: boolean };
}

export async function cfUploadAttachment(
  user: FirebaseUser,
  params: {
    assetId: string;
    attachmentId: string;
    fileName: string;
    mimeType: string;
    file: Blob | File;
  }
): Promise<{ storagePath: string; mimeType: string; sizeBytes: number }> {
  const qs = new URLSearchParams({
    assetId: params.assetId,
    attachmentId: params.attachmentId,
    fileName: params.fileName,
  });
  const headers = await authHeaders(user, { 'Content-Type': params.mimeType });
  const res = await fetch(apiUrl(`/api/files?${qs.toString()}`), {
    method: 'PUT',
    headers,
    body: params.file,
  });
  if (!res.ok) throw await parseError(res);
  return (await res.json()) as { storagePath: string; mimeType: string; sizeBytes: number };
}

export async function cfDeleteAttachment(user: FirebaseUser, storagePath: string): Promise<void> {
  const encodedPath = storagePath
    .split('/')
    .map((seg) => encodeURIComponent(seg))
    .join('/');
  const headers = await authHeaders(user);
  const res = await fetch(apiUrl(`/api/files/${encodedPath}`), {
    method: 'DELETE',
    headers,
  });
  if (!res.ok && res.status !== 404) throw await parseError(res);
}

export async function cfDeleteAccountData(
  user: FirebaseUser
): Promise<{ deleted: boolean; deletedFiles: number }> {
  // Force-refresh ID token so `auth_time` reflects recent re-authentication cleanly
  const token = await user.getIdToken(true);
  const headers = new Headers({ Authorization: `Bearer ${token}` });
  const res = await fetch(apiUrl('/api/account'), {
    method: 'DELETE',
    headers,
  });
  if (!res.ok) throw await parseError(res);
  return (await res.json()) as { deleted: boolean; deletedFiles: number };
}

export function isOfflineOrTransientError(err: unknown): boolean {
  if (typeof navigator !== 'undefined' && !navigator.onLine) return true;
  if (err instanceof TypeError) return true; // network failure in fetch()
  if (err instanceof CloudflareApiError) {
    return err.status === 0 || err.status === 502 || err.status === 503 || err.status === 504;
  }
  return false;
}
