/**
 * Computes a lowercase hex SHA-256 verification digest for original invoice bytes.
 * Used to verify byte-identical recovery across local IndexedDB, cloud storage, and ZIP backups.
 */
export async function computeSha256Hex(bytes: Uint8Array): Promise<string | null> {
  if (typeof globalThis.crypto?.subtle?.digest !== 'function') {
    return null;
  }
  try {
    const copy = new Uint8Array(bytes.byteLength);
    copy.set(bytes);
    const hashBuffer = await globalThis.crypto.subtle.digest('SHA-256', copy);
    const hashBytes = new Uint8Array(hashBuffer);
    return Array.from(hashBytes, (b) => b.toString(16).padStart(2, '0')).join('');
  } catch {
    return null;
  }
}

export function formatShortDigest(digest: string | null | undefined): string | null {
  if (!digest || digest.length < 12) return null;
  return `${digest.slice(0, 8)}…${digest.slice(-4)}`;
}
