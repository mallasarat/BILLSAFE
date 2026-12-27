import { createClient, type SupabaseClient, type User as SupabaseUser } from '@supabase/supabase-js';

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

let supabaseInstance: SupabaseClient | null = null;

/**
 * Shared Supabase client using only the public publishable key.
 * Never place a service role or secret key in frontend code.
 */
export function getSupabaseClient(): SupabaseClient | null {
  if (!isSupabaseConfigured) return null;
  if (!supabaseInstance) {
    supabaseInstance = createClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, {
      auth: {
        persistSession: true,
        autoRefreshToken: true,
        detectSessionInUrl: true,
      },
    });
  }
  return supabaseInstance;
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

/** Matches Supabase Storage RLS: `{auth.uid()}/{assetId}/{attId}-{safeFileName}`. */
export function buildSupabaseStoragePath(
  userId: string,
  assetId: string,
  attachmentId: string,
  fileName: string
): string {
  return `${userId}/${assetId}/${attachmentId}-${sanitizeStorageFileName(fileName)}`;
}

export async function uploadBillToSupabase(
  user: SupabaseUser,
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
  const supabase = getSupabaseClient();
  if (!supabase) {
    throw new Error('Supabase is not configured.');
  }
  const storagePath = buildSupabaseStoragePath(
    user.id,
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
  user: SupabaseUser,
  storagePath: string
): Promise<void> {
  const clean = storagePath.trim();
  if (!clean || !clean.startsWith(`${user.id}/`) || clean.includes('..')) {
    return;
  }
  const supabase = getSupabaseClient();
  if (!supabase) return;
  const { error } = await supabase.storage.from(SUPABASE_STORAGE_BUCKET).remove([clean]);
  if (error && !/not found/i.test(error.message)) {
    throw new Error(error.message);
  }
}

export async function downloadBillBytesFromSupabase(
  user: SupabaseUser,
  storagePath: string
): Promise<{ bytes: Uint8Array; mimeType: string }> {
  const clean = storagePath.trim();
  if (!clean || !clean.startsWith(`${user.id}/`) || clean.includes('..')) {
    throw new Error('Invalid storage path for this account.');
  }
  const supabase = getSupabaseClient();
  if (!supabase) {
    throw new Error('Supabase is not configured.');
  }
  const { data, error } = await supabase.storage
    .from(SUPABASE_STORAGE_BUCKET)
    .download(clean);
  if (error || !data) {
    throw new Error(error?.message || 'Could not download bill file.');
  }
  const buf = await data.arrayBuffer();
  return {
    bytes: new Uint8Array(buf),
    mimeType: data.type || 'application/octet-stream',
  };
}

export async function getSignedBillUrl(
  storagePath: string,
  expiresInSec = 3600
): Promise<string> {
  const supabase = getSupabaseClient();
  if (!supabase) {
    throw new Error('Supabase is not configured.');
  }
  const { data, error } = await supabase.storage
    .from(SUPABASE_STORAGE_BUCKET)
    .createSignedUrl(storagePath, expiresInSec);
  if (error || !data?.signedUrl) {
    throw new Error(error?.message || 'Could not generate download link.');
  }
  return data.signedUrl;
}

export async function invokeDeleteAccountEdgeFunction(accessToken: string): Promise<{
  deletedUser: boolean;
  deletedFiles: number;
}> {
  if (!isSupabaseConfigured) {
    throw new Error('Supabase is not configured.');
  }
  const res = await fetch(`${SUPABASE_URL}/functions/v1/delete-account`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      apikey: SUPABASE_PUBLISHABLE_KEY,
      'Content-Type': 'application/json',
    },
  });
  if (!res.ok) {
    let msg = `Account deletion failed (HTTP ${res.status}).`;
    try {
      const body = (await res.json()) as { error?: string };
      if (body.error) msg = body.error;
    } catch {
      // keep fallback
    }
    throw new Error(msg);
  }
  const body = (await res.json()) as { deletedUser?: boolean; deletedFiles?: number };
  return {
    deletedUser: Boolean(body.deletedUser),
    deletedFiles: Number(body.deletedFiles ?? 0),
  };
}
