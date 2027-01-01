import { describe, expect, it } from 'vitest';
import { retrieveAttachmentDocument } from '../src/lib/documentRetrieval';
import type { AttachmentRecord } from '../src/lib/types';

describe('retrieveAttachmentDocument', () => {
  it('retrieves inline data URLs cleanly', async () => {
    const att: AttachmentRecord = {
      id: 'att-inline',
      asset_id: 'asset-1',
      file_name: 'receipt.txt',
      mime_type: 'text/plain',
      size_bytes: 5,
      data_url: 'data:text/plain;base64,aGVsbG8=',
      kind: 'invoice',
      created_at: '2026-01-01T00:00:00Z',
    };
    const doc = await retrieveAttachmentDocument({
      attachment: att,
      ownerUid: null,
      supabaseUser: null,
    });
    expect(doc).not.toBeNull();
    expect(doc?.source).toBe('inline');
    expect(new TextDecoder().decode(doc!.bytes)).toBe('hello');
  });

  it('returns null honestly when no local or cloud source is available', async () => {
    const att: AttachmentRecord = {
      id: 'att-missing',
      asset_id: 'asset-1',
      file_name: 'missing.pdf',
      mime_type: 'application/pdf',
      size_bytes: 100,
      kind: 'invoice',
      created_at: '2026-01-01T00:00:00Z',
    };
    const doc = await retrieveAttachmentDocument({
      attachment: att,
      ownerUid: 'u-1',
      supabaseUser: null,
    });
    expect(doc).toBeNull();
  });
});
