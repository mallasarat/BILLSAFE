import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { buildVaultJsonBackup, parseVaultJsonBackup } from '../src/lib/vaultBackup';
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

  it('rejects invalid or empty JSON backup files', () => {
    expect(() => parseVaultJsonBackup('{not-json')).toThrow(/not valid JSON/i);
    expect(() => parseVaultJsonBackup('[]')).toThrow(/no BillSafe records/i);
    expect(() => parseVaultJsonBackup('{"assets":[]}')).toThrow(/no BillSafe records/i);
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
