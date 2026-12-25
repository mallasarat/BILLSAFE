import { createClient, type SupabaseClient } from '@supabase/supabase-js';
import type { User as FirebaseUser } from 'firebase/auth';

export const SUPABASE_URL = (
  (import.meta.env.VITE_SUPABASE_URL as string | undefined) ||
  'https://bnroxjfcwuboazwmavui.supabase.co'
).replace(/\/$/, '');

export const SUPABASE_PUBLISHABLE_KEY =
  (import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY as string | undefined) ||
  'sb_publishable_fwuEtEnyU8pxHSOQUIup8g_Q4_OpqbS';

export const SUPABASE_STORAGE_BUCKET = 'billsafe-vault';

export const isSupabaseConfigured = Boolean(SUPABASE_URL && SUPABASE_PUBLISHABLE_KEY);

const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;
const ALLOWED_MIME_TYPES = new Set(['application/pdf', 'image/webp', 'image/jpeg', 'image/png']);

/**
 * Supabase client authenticated via Third-Party Auth for Firebase.
 * No Supabase session or secret key is stored in frontend code.
 */
export function createFirebaseScopedSupabase(user: FirebaseUser): SupabaseClient {
  return createClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, {
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
    accessToken: async () => user.getIdToken(false),
  });
}

export function sanitizeStorageFileName(fileName: string): string {
  const trimmed = fileName.trim() || 'bill.bin';
  const dotIdx = trimmed.lastIndexOf('.');
  const baseRaw = dotIdx > 0 ? trimmed.slice(0, dotIdx) : trimmed;
  const extRaw =
    dotIdx > 0 && dotIdx < trimmed.length - 1
      ? '.' + trimmed.slice(dotIdx + 1).toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 8)
      : '';
  const cleanBase =
    baseRaw
      .toLowerCase()
      .replace(/[^a-z0-9_-]+/g, '-')
      .replace(/^-+|-+$/g, '')
      .slice(0, 48) || 'bill';
  return `${cleanBase}${extRaw}`;
}

/** Matches Supabase Storage RLS: `{firebase_uid}/{assetId}/{attId}-{safeFileName}`. */
export function buildSupabaseStoragePath(
  uid: string,
  assetId: string,
  attachmentId: string,
  fileName: string
): string {
  return `${uid}/${assetId}/${attachmentId}-${sanitizeStorageFileName(fileName)}`;
}

/**
 * Calls `set-auth-role` Edge Function to assign `role: 'authenticated'` on the Firebase user,
 * then refreshes the Firebase ID token so Supabase Storage RLS matches immediately.
 */
export async function ensureSupabaseAuthenticatedRole(user: FirebaseUser): Promise<boolean> {
  if (!isSupabaseConfigured) return false;
  const tokenResult = await user.getIdTokenResult(false);
  if (tokenResult.claims.role === 'authenticated') return true;

  const res = await fetch(`${SUPABASE_URL}/functions/v1/set-auth-role`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${tokenResult.token}`,
      'Content-Type': 'application/json',
    },
  });
  if (!res.ok) return false;
  await user.getIdToken(true);
  return true;
}

export async function uploadBillToSupabase(
  user: FirebaseUser,
  params: {
    assetId: string;
    attachmentId: string;
    fileName: string;
    mimeType: string;
    file: Blob | File;
    sizeBytes: number;
  }
): Promise<string> {
  if (!ALLOWED_MIME_TYPES.has(params.mimeType.toLowerCase())) {
    throw new Error('Unsupported file type. Allowed: PDF, WebP, PNG, JPEG.');
  }
  if (params.sizeBytes <= 0 || params.sizeBytes > MAX_UPLOAD_BYTES) {
    throw new Error('File exceeds 10 MB Supabase Storage limit.');
  }
  const roleReady = await ensureSupabaseAuthenticatedRole(user);
  if (!roleReady) {
    throw new Error('Supabase Auth role claim is not configured yet.');
  }
  const supabase = createFirebaseScopedSupabase(user);
  const storagePath = buildSupabaseStoragePath(
    user.uid,
    params.assetId,
    params.attachmentId,
    params.fileName
  );
  const { error } = await supabase.storage
    .from(SUPABASE_STORAGE_BUCKET)
    .upload(storagePath, params.file, {
      contentType: params.mimeType,
      upsert: true,
    });
  if (error) throw new Error(error.message);
  return storagePath;
}

export async function deleteBillFromSupabase(
  user: FirebaseUser,
  storagePath: string
): Promise<void> {
  const clean = storagePath.trim();
  if (!clean || !clean.startsWith(`${user.uid}/`) || clean.includes('..')) {
    return;
  }
  await ensureSupabaseAuthenticatedRole(user);
  const supabase = createFirebaseScopedSupabase(user);
  const { error } = await supabase.storage.from(SUPABASE_STORAGE_BUCKET).remove([clean]);
  if (error && !/not found/i.test(error.message)) {
    throw new Error(error.message);
  }
}

export async function getSignedBillUrl(
  user: FirebaseUser,
  storagePath: string,
  expiresInSec = 3600
): Promise<string> {
  await ensureSupabaseAuthenticatedRole(user);
  const supabase = createFirebaseScopedSupabase(user);
  const { data, error } = await supabase.storage
    .from(SUPABASE_STORAGE_BUCKET)
    .createSignedUrl(storagePath, expiresInSec);
  if (error || !data?.signedUrl) {
    throw new Error(error?.message || 'Could not generate download link.');
  }
  return data.signedUrl;
}

export async function cleanupSupabaseAccountFiles(user: FirebaseUser): Promise<number> {
  if (!isSupabaseConfigured) return 0;
  const freshToken = await user.getIdToken(true);
  const res = await fetch(`${SUPABASE_URL}/functions/v1/storage-cleanup`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${freshToken}`,
      'Content-Type': 'application/json',
    },
  });
  if (res.status === 404 || res.status === 503) return 0;
  if (!res.ok) {
    let msg = `Could not delete stored bill files (HTTP ${res.status}).`;
    try {
      const body = (await res.json()) as { error?: string };
      if (body.error) msg = body.error;
    } catch {
      // keep fallback
    }
    throw new Error(msg);
  }
  const body = (await res.json()) as { deletedFiles?: number };
  return Number(body.deletedFiles ?? 0);
}
