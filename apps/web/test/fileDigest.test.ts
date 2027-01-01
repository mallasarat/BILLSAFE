import { describe, expect, it } from 'vitest';
import { computeSha256Hex, formatShortDigest } from '../src/lib/fileDigest';

describe('fileDigest', () => {
  it('computes deterministic SHA-256 hex digest for original invoice bytes', async () => {
    const bytes = new TextEncoder().encode('BillSafe-Original-Invoice');
    const digestA = await computeSha256Hex(bytes);
    const digestB = await computeSha256Hex(bytes);
    expect(digestA).toMatch(/^[0-9a-f]{64}$/);
    expect(digestA).toBe(digestB);
    expect(formatShortDigest(digestA)).toBe(`${digestA!.slice(0, 8)}…${digestA!.slice(-4)}`);
  });

  it('returns null for missing or short digests', () => {
    expect(formatShortDigest(null)).toBeNull();
    expect(formatShortDigest('short')).toBeNull();
  });
});
