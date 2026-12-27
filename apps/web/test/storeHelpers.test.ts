import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { strToU8, zipSync } from 'fflate';
import { buildVaultJsonBackup, parseVaultJsonBackup } from '../src/lib/vaultBackup';
import { buildVaultExportZipAsync, parseVaultBackupZip } from '../src/lib/zipExport';
import { saveDemoState } from '../src/lib/store/storeHelpers';
import { disableAppLock, enableAppLock, isAppLockEnabled, verifyAppLockPin } from '../src/lib/appLock';
import { buildDemoSeed } from '../src/lib/demoData';

class MemoryStorage {
  private map = new Map<string, string>();
  get length() {
    return this.map.size;
  }
  clear() {
    this.map.clear();
  }
  getItem(key: string) {
    return this.map.get(key) ?? null;
  }
  setItem(key: string, value: string) {
    this.map.set(key, String(value));
  }
  removeItem(key: string) {
    this.map.delete(key);
  }
  key(index: number) {
    return Array.from(this.map.keys())[index] ?? null;
  }
}

describe('web vault backup and app lock helpers', () => {
  const originalLocalStorage = globalThis.localStorage;

  beforeEach(() => {
    Object.defineProperty(globalThis, 'localStorage', {
      value: new MemoryStorage(),
      configurable: true,
      writable: true,
    });
  });

  afterEach(() => {
    Object.defineProperty(globalThis, 'localStorage', {
      value: originalLocalStorage,
      configurable: true,
      writable: true,
    });
  });

  it('exports and restores a v2 JSON vault backup cleanly', async () => {
    const seed = buildDemoSeed();
    const blob = buildVaultJsonBackup({
      profile: seed.profile,
      assets: seed.assets,
      attachments: seed.attachments,
      lifecycles: seed.lifecycles,
      claims: seed.claims,
    });
    const text = await blob.text();
    const parsed = parseVaultJsonBackup(text);

    expect(parsed.format).toBe('billsafe-backup');
    expect(parsed.schemaVersion).toBe(2);
    expect(parsed.assets.length).toBe(seed.assets.length);
    expect(parsed.attachments.length).toBe(seed.attachments.length);
    expect(parsed.lifecycles.length).toBe(seed.lifecycles.length);
    expect(parsed.claims.length).toBe(seed.claims.length);
  });

  it('rejects invalid or empty JSON backup files and strips impossible dates', () => {
    expect(() => parseVaultJsonBackup('{not-json')).toThrow(/not valid JSON/i);
    expect(() => parseVaultJsonBackup('[]')).toThrow(/no BillSafe records/i);
    expect(() => parseVaultJsonBackup('{"assets":[]}')).toThrow(/no BillSafe records/i);

    const parsed = parseVaultJsonBackup(
      JSON.stringify({
        assets: [
          {
            id: 'a-1',
            user_id: 'u-1',
            name: 'AC',
            brand: 'LG',
            category: 'ac',
            seller_name: null,
            invoice_number: null,
            duplicate_key: null,
            gstin: null,
            gstin_valid: false,
            purchase_date: '2026-02-31',
            amount_paise: 10000,
            warranty_months: 12,
            warranty_expires_on: '2027-04-31',
            expected_lifespan_months: 120,
            serial_number: null,
            ingest_source: 'upload',
            notes: null,
            created_at: '2026-01-01T00:00:00Z',
          },
        ],
        lifecycles: [{ id: 'lc-bad', asset_id: 'a-1', kind: 'warranty', title: 'Bad', due_date: '2026-02-31', repeat_interval_days: null, last_completed_at: null, remind_days: [7], done_at: null }],
      })
    );
    expect(parsed.assets[0]!.purchase_date).toBeNull();
    expect(parsed.assets[0]!.warranty_expires_on).toBeNull();
    expect(parsed.lifecycles).toHaveLength(0);
  });

  it('bundles actual invoice documents in web ZIP export and restores them reliably', async () => {
    const seed = buildDemoSeed();
    const pdfBytes = new Uint8Array([37, 80, 68, 70, 45, 49, 46, 55]); // "%PDF-1.7"
    const cloudAtt = {
      id: 'att-cloud-1',
      asset_id: seed.assets[0]!.id,
      file_name: 'invoice.pdf',
      mime_type: 'application/pdf',
      size_bytes: pdfBytes.byteLength,
      storage_path: 'u1/a1/att-cloud-1-invoice.pdf',
      kind: 'invoice' as const,
      created_at: '2026-01-01T00:00:00Z',
    };
    const missingAtt = {
      id: 'att-missing-1',
      asset_id: seed.assets[0]!.id,
      file_name: 'gone.pdf',
      mime_type: 'application/pdf',
      size_bytes: 123,
      storage_path: 'u1/a1/gone.pdf',
      kind: 'invoice' as const,
      created_at: '2026-01-01T00:00:00Z',
    };

    const exported = await buildVaultExportZipAsync(
      {
        profile: seed.profile,
        assets: seed.assets,
        attachments: [cloudAtt, missingAtt],
        lifecycles: seed.lifecycles,
        claims: seed.claims,
      },
      async (att) => {
        if (att.id === 'att-cloud-1') return { bytes: pdfBytes, mimeType: 'application/pdf' };
        return null;
      }
    );

    expect(exported.bundledFiles).toBe(1);
    expect(exported.missingFiles).toEqual(['gone.pdf']);

    const restored = await parseVaultBackupZip(exported.blob);
    expect(restored.backup.assets.length).toBe(seed.assets.length);
    expect(restored.bundledFiles).toHaveLength(1);
    expect(restored.bundledFiles[0]!.attachmentId).toBe('att-cloud-1');
    expect(Array.from(restored.bundledFiles[0]!.bytes)).toEqual(Array.from(pdfBytes));
    expect(restored.missingFiles).toEqual(['gone.pdf']);
  });

  it('restores Android camelCase ZIP backups and rejects path traversal entries', async () => {
    const imgBytes = new Uint8Array([1, 2, 3, 4]);
    const androidZip = zipSync({
      'vault.json': strToU8(
        JSON.stringify({
          assets: [
            {
              id: 'asset-and-1',
              name: 'LG AC',
              brand: 'LG',
              category: 'AC',
              purchaseDate: '2026-05-10',
              amountPaise: 4000000,
              warrantyMonths: 12,
              warrantyExpiresOn: '2027-05-10',
            },
          ],
          attachments: [
            {
              id: 'att-and-1',
              assetId: 'asset-and-1',
              fileName: 'bill.webp',
              mimeType: 'image/webp',
              sizeBytes: 4,
              localPath: '/data/user/0/in.billsafe.app/files/vault_files/uuid-bill.webp',
              kind: 'INVOICE',
            },
          ],
          lifecycles: [],
          claims: [],
        })
      ),
      'files/uuid-bill.webp': imgBytes,
    });

    const parsed = await parseVaultBackupZip(androidZip);
    expect(parsed.backup.assets[0]!.purchase_date).toBe('2026-05-10');
    expect(parsed.backup.assets[0]!.category).toBe('ac');
    expect(parsed.bundledFiles).toHaveLength(1);
    expect(Array.from(parsed.bundledFiles[0]!.bytes)).toEqual([1, 2, 3, 4]);

    const traversalZip = zipSync({
      '../evil.txt': strToU8('boom'),
    });
    await expect(parseVaultBackupZip(traversalZip)).rejects.toThrow(/unsafe path/i);
  });

  it('throws a clear error instead of swallowing localStorage persistence failures', () => {
    Object.defineProperty(globalThis, 'localStorage', {
      value: {
        setItem() {
          throw new DOMException('Quota exceeded', 'QuotaExceededError');
        },
        getItem() {
          return null;
        },
        removeItem() {},
        clear() {},
        key() {
          return null;
        },
        length: 0,
      },
      configurable: true,
      writable: true,
    });
    expect(() => saveDemoState(buildDemoSeed())).toThrow(/storage is full/i);
  });

  it('enables, verifies, rejects wrong PIN, and disables local app lock', async () => {
    expect(isAppLockEnabled()).toBe(false);
    await expect(enableAppLock('12')).rejects.toThrow(/4 to 8 digits/i);

    await enableAppLock('4829');
    expect(isAppLockEnabled()).toBe(true);
    expect(await verifyAppLockPin('4829')).toBe(true);
    expect(await verifyAppLockPin('4828')).toBe(false);

    disableAppLock();
    expect(isAppLockEnabled()).toBe(false);
  });
});
