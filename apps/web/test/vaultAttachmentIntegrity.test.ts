import { expect, it } from 'vitest';
import { createDefaultProfileDoc } from '@billsafe/core';
import { applyWebViewToV2, v2ToWebView } from '../src/lib/vaultV2Sync';
import type { AttachmentRecord } from '../src/lib/types';

it('preserves attachment integrity metadata through the synced vault view', () => {
  const snapshot = {
    profile: createDefaultProfileDoc('test-user', 'fixture@example.invalid', 'fixture-token'),
    assets: [],
    attachments: [],
    lifecycles: [],
    claims: [],
  };
  const attachment: AttachmentRecord = {
    id: 'attachment', asset_id: 'asset', file_name: 'sample.pdf', mime_type: 'application/pdf',
    size_bytes: 42, kind: 'invoice', created_at: '2027-01-01T00:00:00Z',
    digest_sha256: 'A'.repeat(64), is_original: true,
  };
  const legacy = { ...attachment, id: 'legacy', digest_sha256: undefined, is_original: undefined };
  const next = applyWebViewToV2(snapshot, {
    ...v2ToWebView(snapshot), attachments: [attachment, legacy],
  });
  const [original, historical] = v2ToWebView(next).attachments;
  expect(original).toMatchObject({ digest_sha256: 'a'.repeat(64), is_original: true });
  expect(historical).toMatchObject({ digest_sha256: undefined, is_original: undefined });
});
