import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import {
  VAULT_SCHEMA_VERSION,
  createDefaultProfileDoc,
  mergeRecordSets,
  type VaultAssetDoc,
  type VaultV2Snapshot,
} from '@billsafe/core';
import {
  applyWebViewToV2,
  clearLocalV2Cache,
  countSnapshotRecords,
  diffV2Snapshots,
  enqueueOutboxMutations,
  filterWinningOutboxMutations,
  loadLocalV2Cache,
  loadOutbox,
  saveLocalV2Cache,
  saveOutbox,
  v2ToWebView,
} from '../src/lib/vaultV2Sync';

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

function makeAsset(overrides: Partial<VaultAssetDoc> = {}): VaultAssetDoc {
  return {
    id: 'asset-1',
    uid: 'alice',
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: 1760000000000,
    deletedAtMs: null,
    version: 1,
    name: 'Voltas 1.5T AC',
    brand: 'Voltas',
    category: 'appliances',
    sellerName: 'Croma',
    invoiceNumber: 'INV-1001',
    duplicateKey: 'voltas|inv-1001|2025-05-01',
    gstin: '27AAACR5055K1Z7',
    gstinValid: true,
    purchaseDate: '2025-05-01',
    amountPaise: 3899000,
    warrantyMonths: 12,
    warrantyExpiresOn: '2026-05-01',
    expectedLifespanMonths: 96,
    serialNumber: 'VOL-9988',
    ingestSource: 'upload',
    notes: 'Living room',
    createdAtIso: '2025-05-01T10:00:00.000Z',
    lastLifecycleAlertPercent: 0,
    ...overrides,
  };
}

function makeSnapshot(uid = 'alice', assets: VaultAssetDoc[] = []): VaultV2Snapshot {
  return {
    profile: {
      ...createDefaultProfileDoc(uid, `${uid}@example.com`, 'bs-0123456789abcdef0123456789abcdef'),
      updatedAtMs: 1760000000000,
    },
    assets,
    attachments: [],
    lifecycles: [],
    claims: [],
  };
}

describe('vaultV2Sync cache, outbox, diff and adapters', () => {
  const originalLocalStorage = globalThis.localStorage;
  let storage: MemoryStorage;

  beforeEach(() => {
    storage = new MemoryStorage();
    Object.defineProperty(globalThis, 'localStorage', {
      value: storage,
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

  it('isolates local cache per user and blocks cross-user reads', () => {
    const aliceSnap = makeSnapshot('alice', [makeAsset({ uid: 'alice' })]);
    saveLocalV2Cache('alice', aliceSnap);

    expect(loadLocalV2Cache('alice')?.snapshot.assets).toHaveLength(1);
    expect(loadLocalV2Cache('bob')).toBeNull();

    // Tamper stored entry so ownerUid mismatches requested uid
    const raw = storage.getItem('billsafe_vault_v2_alice');
    expect(raw).not.toBeNull();
    storage.setItem('billsafe_vault_v2_bob', raw!);
    expect(loadLocalV2Cache('bob')).toBeNull();

    clearLocalV2Cache('alice');
    expect(loadLocalV2Cache('alice')).toBeNull();
  });

  it('deduplicates outbox mutations by subcollection and record id', () => {
    enqueueOutboxMutations('alice', [
      { subcollection: 'assets', id: 'asset-1', payload: makeAsset({ version: 1 }), queuedAtMs: 100 },
      { subcollection: 'assets', id: 'asset-2', payload: makeAsset({ id: 'asset-2', version: 1 }), queuedAtMs: 101 },
    ]);
    enqueueOutboxMutations('alice', [
      { subcollection: 'assets', id: 'asset-1', payload: makeAsset({ version: 2, name: 'Updated AC' }), queuedAtMs: 200 },
    ]);

    const outbox = loadOutbox('alice');
    expect(outbox).toHaveLength(2);
    const updated = outbox.find((m) => m.id === 'asset-1');
    expect((updated?.payload as VaultAssetDoc).version).toBe(2);
    expect((updated?.payload as VaultAssetDoc).name).toBe('Updated AC');

    saveOutbox('alice', []);
    expect(loadOutbox('alice')).toHaveLength(0);
    expect(storage.getItem('billsafe_outbox_v2_alice')).toBeNull();
  });

  it('diffs create, no-op, update, and tombstone delete accurately', () => {
    const empty = makeSnapshot('alice');
    const asset1 = makeAsset();
    const withOne = makeSnapshot('alice', [asset1]);

    // Create
    const createDiff = diffV2Snapshots(empty, withOne, 1760000001000);
    expect(createDiff.mutations).toHaveLength(1);
    expect(createDiff.mutations[0]?.subcollection).toBe('assets');
    expect((createDiff.mutations[0]?.payload as VaultAssetDoc).version).toBe(1);
    expect(countSnapshotRecords(createDiff.nextWithMeta)).toBe(1);

    // No-op when nothing changed
    const noopDiff = diffV2Snapshots(createDiff.nextWithMeta, createDiff.nextWithMeta, 1760000002000);
    expect(noopDiff.mutations).toHaveLength(0);

    // Update increments version and updatedAtMs
    const edited = {
      ...createDiff.nextWithMeta,
      assets: [{ ...createDiff.nextWithMeta.assets[0]!, name: 'Voltas 1.5T Inverter AC' }],
    };
    const updateDiff = diffV2Snapshots(createDiff.nextWithMeta, edited, 1760000003000);
    expect(updateDiff.mutations).toHaveLength(1);
    expect((updateDiff.mutations[0]?.payload as VaultAssetDoc).version).toBe(2);
    expect((updateDiff.mutations[0]?.payload as VaultAssetDoc).updatedAtMs).toBe(1760000003000);

    // Delete emits durable tombstone instead of dropping record
    const deleted = { ...updateDiff.nextWithMeta, assets: [] };
    const deleteDiff = diffV2Snapshots(updateDiff.nextWithMeta, deleted, 1760000004000);
    expect(deleteDiff.mutations).toHaveLength(1);
    const tomb = deleteDiff.nextWithMeta.assets[0]!;
    expect(tomb.deletedAtMs).toBe(1760000004000);
    expect(tomb.version).toBe(3);

    // Deleted tombstone beats older remote copy during merge
    const mergedResult = mergeRecordSets(
      [createDiff.nextWithMeta.assets[0]!],
      [tomb]
    );
    expect(mergedResult.merged[0]?.deletedAtMs).toBe(1760000004000);

    // Second diff against already-tombstoned snapshot emits no extra mutation
    const postTombDiff = diffV2Snapshots(deleteDiff.nextWithMeta, deleted, 1760000005000);
    expect(postTombDiff.mutations).toHaveLength(0);
  });

  it('hides tombstoned records in v2ToWebView and preserves metadata across applyWebViewToV2', () => {
    const active = makeAsset({ id: 'a-live', version: 4, updatedAtMs: 1760000010000 });
    const tomb = makeAsset({ id: 'a-del', version: 2, deletedAtMs: 1760000005000 });
    const snap = makeSnapshot('alice', [active, tomb]);

    const view = v2ToWebView(snap);
    expect(view.assets).toHaveLength(1);
    expect(view.assets[0]?.id).toBe('a-live');

    const roundTrip = applyWebViewToV2(snap, {
      ...view,
      assets: view.assets.map((a) => ({ ...a, notes: 'Bedroom AC' })),
    });
    expect(roundTrip.assets).toHaveLength(1);
    expect(roundTrip.assets[0]?.version).toBe(4);
    expect(roundTrip.assets[0]?.notes).toBe('Bedroom AC');
    expect(roundTrip.assets[0]?.lastLifecycleAlertPercent).toBe(0);
  });

  it('drops stale offline outbox mutations when remote has newer version or tombstone', () => {
    const staleAsset = makeAsset({ id: 'a-stale', updatedAtMs: 1000, version: 1, name: 'Old offline edit' });
    const winningAsset = makeAsset({ id: 'a-win', updatedAtMs: 3000, version: 3, name: 'Newer offline edit' });
    const brandNewAsset = makeAsset({ id: 'a-new', updatedAtMs: 500, version: 1, name: 'Brand new offline item' });
    const staleOverTomb = makeAsset({ id: 'a-del', updatedAtMs: 1000, version: 1, name: 'Resurrect attempt' });

    const remoteMeta = new Map([
      ['assets:a-stale', { id: 'a-stale', updatedAtMs: 2000, version: 2, deletedAtMs: null }],
      ['assets:a-win', { id: 'a-win', updatedAtMs: 2000, version: 2, deletedAtMs: null }],
      ['assets:a-del', { id: 'a-del', updatedAtMs: 2000, version: 2, deletedAtMs: 2000 }],
    ]);

    const { toPush, skippedStale } = filterWinningOutboxMutations(
      [
        { subcollection: 'assets', id: 'a-stale', payload: staleAsset, queuedAtMs: 1000 },
        { subcollection: 'assets', id: 'a-win', payload: winningAsset, queuedAtMs: 3000 },
        { subcollection: 'assets', id: 'a-new', payload: brandNewAsset, queuedAtMs: 500 },
        { subcollection: 'assets', id: 'a-del', payload: staleOverTomb, queuedAtMs: 1000 },
      ],
      remoteMeta
    );

    expect(skippedStale).toBe(2);
    expect(toPush.map((m) => m.id).sort()).toEqual(['a-new', 'a-win']);
  });
});
