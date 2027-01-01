/**
 * Unified offline-first document retrieval service for BillSafe Web.
 * Priority: inline data_url -> owner-scoped IndexedDB -> private Supabase Storage (cached locally).
 */
import type { User as SupabaseUser } from '@supabase/supabase-js';
import { getLocalBlob, putLocalBlob } from './localBlobStore';
import { downloadBillBytesFromSupabase } from './supabase';
import { dataUrlToBytes } from './zipExport';
import type { AttachmentRecord } from './types';
import { computeSha256Hex } from './fileDigest';

export interface RetrievedDocument {
  bytes: Uint8Array;
  mimeType: string;
  fileName: string;
  source: 'inline' | 'indexeddb' | 'cloud';
}

export async function retrieveAttachmentDocument(params: {
  attachment: AttachmentRecord;
  ownerUid: string | null;
  supabaseUser: SupabaseUser | null;
}): Promise<RetrievedDocument | null> {
  const { attachment, ownerUid, supabaseUser } = params;
  const matchesDigest = async (bytes: Uint8Array) => {
    if (!attachment.digest_sha256) return true;
    const actual = await computeSha256Hex(bytes);
    return actual !== null && actual === attachment.digest_sha256.toLowerCase();
  };

  // 1. Inline data URL (local demo or legacy record)
  if (attachment.data_url) {
    const decoded = dataUrlToBytes(attachment.data_url);
    if (decoded && decoded.bytes.byteLength > 0 && await matchesDigest(decoded.bytes)) {
      return {
        bytes: decoded.bytes,
        mimeType: decoded.mimeType || attachment.mime_type,
        fileName: attachment.file_name,
        source: 'inline',
      };
    }
  }

  // 2. Owner-scoped IndexedDB (works offline in signed-in mode)
  if (ownerUid) {
    const local = await getLocalBlob(ownerUid, attachment.id);
    if (local && local.bytes.byteLength > 0 && await matchesDigest(local.bytes)) {
      return {
        bytes: local.bytes,
        mimeType: local.mimeType || attachment.mime_type,
        fileName: local.fileName || attachment.file_name,
        source: 'indexeddb',
      };
    }
  }

  // 3. Private Supabase Storage (cache into IndexedDB for future offline access)
  if (supabaseUser && attachment.storage_path) {
    const remote = await downloadBillBytesFromSupabase(supabaseUser, attachment.storage_path);
    if (remote && remote.bytes.byteLength > 0 && await matchesDigest(remote.bytes)) {
      if (ownerUid) {
        void putLocalBlob({
          ownerUid,
          attachmentId: attachment.id,
          fileName: attachment.file_name,
          mimeType: remote.mimeType || attachment.mime_type,
          bytes: remote.bytes,
        });
      }
      return {
        bytes: remote.bytes,
        mimeType: remote.mimeType || attachment.mime_type,
        fileName: attachment.file_name,
        source: 'cloud',
      };
    }
  }

  return null;
}

export function createDocumentBlobUrl(doc: RetrievedDocument): string {
  const copy = new Uint8Array(doc.bytes.byteLength);
  copy.set(doc.bytes);
  return URL.createObjectURL(new Blob([copy], { type: doc.mimeType }));
}

export function downloadDocumentFile(doc: RetrievedDocument): void {
  const url = createDocumentBlobUrl(doc);
  const a = document.createElement('a');
  a.href = url;
  a.download = doc.fileName || 'invoice.bin';
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function shareDocumentFile(doc: RetrievedDocument): Promise<'shared' | 'downloaded'> {
  const copy = new Uint8Array(doc.bytes.byteLength);
  copy.set(doc.bytes);
  const file = new File([copy], doc.fileName || 'invoice.bin', { type: doc.mimeType });
  if (
    typeof navigator !== 'undefined' &&
    typeof navigator.canShare === 'function' &&
    navigator.canShare({ files: [file] }) &&
    typeof navigator.share === 'function'
  ) {
    await navigator.share({ files: [file], title: doc.fileName });
    return 'shared';
  }
  downloadDocumentFile(doc);
  return 'downloaded';
}
