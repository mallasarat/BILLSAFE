import { describe, expect, it } from 'vitest';
import {
  VAULT_SCHEMA_VERSION,
  buildLegacySnapshotsFromV2,
  checkLocalOwnerGuard,
  createTombstone,
  filterActiveRecords,
  mergeRecordSets,
  migrateLegacyVaultsToV2,
  resolveRecordConflict,
  type VaultAssetDoc,
} from '../src/index.js';

function makeAsset(overrides: Partial<VaultAssetDoc> = {}): VaultAssetDoc {
  return {
    id: 'asset-1',
    uid: 'user-a',
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: 1000,
    deletedAtMs: null,
    version: 1,
    name: 'Daikin 1.5T AC',
    brand: 'Daikin',
    category: 'ac',
    sellerName: 'Croma',
    invoiceNumber: 'INV-100',
    duplicateKey: 'croma|inv-100|2025-05-01',
    gstin: null,
    gstinValid: false,
    purchaseDate: '2025-05-01',
    amountPaise: 4200000,
    warrantyMonths: 12,
    warrantyExpiresOn: '2026-05-01',
    expectedLifespanMonths: 96,
    serialNumber: 'SN-1',
    ingestSource: 'upload',
    notes: null,
    createdAtIso: '2025-05-01T00:00:00.000Z',
    lastLifecycleAlertPercent: 0,
    ...overrides,
  };
}

describe('vaultSchema conflict resolution & tombstones', () => {
  it('picks higher updatedAtMs, then higher version, then tombstone dominance', () => {
    const older = makeAsset({ updatedAtMs: 1000, version: 2, name: 'Old' });
    const newer = makeAsset({ updatedAtMs: 2000, version: 1, name: 'New' });
    expect(resolveRecordConflict(older, newer).winner.name).toBe('New');
    expect(resolveRecordConflict(newer, older).source).toBe('local');

    const v1 = makeAsset({ updatedAtMs: 2000, version: 1, name: 'v1' });
    const v2 = makeAsset({ updatedAtMs: 2000, version: 2, name: 'v2' });
    expect(resolveRecordConflict(v1, v2).winner.name).toBe('v2');

    const active = makeAsset({ updatedAtMs: 3000, version: 2, deletedAtMs: null });
    const tombstone = makeAsset({ updatedAtMs: 3000, version: 2, deletedAtMs: 3000 });
    expect(resolveRecordConflict(active, tombstone).winner.deletedAtMs).toBe(3000);
    expect(resolveRecordConflict(tombstone, active).winner.deletedAtMs).toBe(3000);
  });

  it('prevents deleted items from returning when merged with stale remote records', () => {
    const remoteStale = makeAsset({ id: 'asset-del', updatedAtMs: 1000, version: 1 });
    const localTombstone = createTombstone(remoteStale, 2500);

    const mergeResult = mergeRecordSets([localTombstone], [remoteStale]);
    expect(mergeResult.merged).toHaveLength(1);
    expect(mergeResult.merged[0]?.deletedAtMs).toBe(2500);
    expect(mergeResult.toPushRemote).toHaveLength(1);
    expect(mergeResult.toApplyLocal).toHaveLength(0);
    expect(filterActiveRecords(mergeResult.merged)).toHaveLength(0);
  });
});

describe('checkLocalOwnerGuard', () => {
  it('blocks uploading local data owned by another user or unowned non-empty data', () => {
    expect(
      checkLocalOwnerGuard({ localOwnerUid: 'user-a', activeUid: 'user-b', localRecordCount: 3 })
        .canUpload
    ).toBe(false);
    expect(
      checkLocalOwnerGuard({ localOwnerUid: null, activeUid: 'user-b', localRecordCount: 1 })
        .canUpload
    ).toBe(false);
    expect(
      checkLocalOwnerGuard({ localOwnerUid: 'user-a', activeUid: 'user-b', localRecordCount: 0 })
        .canUpload
    ).toBe(true);
    expect(
      checkLocalOwnerGuard({ localOwnerUid: 'user-b', activeUid: 'user-b', localRecordCount: 5 })
        .canUpload
    ).toBe(true);
  });
});

describe('reversible legacy v1 -> v2 migration', () => {
  it('migrates both web_vault_states and vault_states, deduplicates, preserves unique records, and reverses cleanly', () => {
    const webStateJson = JSON.stringify({
      profile: {
        user_id: 'uid-1',
        email: 'asha@example.in',
        inbound_email_token: 'bs-0123456789abcdef0123456789abcdef',
        email_reminders: true,
        push_reminders: true,
        default_remind_days: [30, 7, 1],
        timezone: 'Asia/Kolkata',
      },
      assets: [
        {
          id: 'asset-shared',
          user_id: 'uid-1',
          name: 'LG Washing Machine',
          brand: 'LG',
          category: 'washing_machine',
          seller_name: 'Reliance Digital',
          invoice_number: 'RD-1',
          amount_paise: 3299000,
          warranty_months: 24,
          warranty_expires_on: '2027-06-01',
          expected_lifespan_months: 96,
          ingest_source: 'upload',
          created_at: '2025-06-01T10:00:00.000Z',
        },
        {
          id: 'asset-web-only',
          user_id: 'uid-1',
          name: 'Sony TV',
          brand: 'Sony',
          category: 'tv',
          amount_paise: 5400000,
          warranty_months: 12,
          expected_lifespan_months: 84,
          ingest_source: 'email',
          created_at: '2025-07-01T10:00:00.000Z',
        },
      ],
      attachments: [
        {
          id: 'att-1',
          asset_id: 'asset-shared',
          file_name: 'wm.pdf',
          mime_type: 'application/pdf',
          size_bytes: 12000,
          storage_path: 'billsafe-vault/uid-1/asset-shared/att-1-wm.pdf',
          kind: 'invoice',
          created_at: '2025-06-01T10:00:00.000Z',
        },
      ],
      lifecycles: [
        {
          id: 'lc-1',
          asset_id: 'asset-shared',
          kind: 'warranty',
          title: 'WM warranty ends',
          due_date: '2027-06-01',
          repeat_interval_days: null,
          last_completed_at: null,
          remind_days: [30, 7, 1],
          done_at: null,
        },
      ],
      claims: [
        {
          id: 'claim-1',
          asset_id: 'asset-shared',
          stage: 'brand',
          tier: 'free',
          defect_summary: 'Spin cycle vibration',
          prior_ticket_id: 'LG-77',
          requested_remedy: 'repair',
          timeline_json: [{ date: '2026-01-10', note: 'Ticket opened' }],
          created_at: '2026-01-10T09:00:00.000Z',
        },
      ],
    });

    const androidStateJson = JSON.stringify({
      profile: {
        name: 'Asha Rao',
        phone: '+919876543210',
        email: 'asha@example.in',
        localPushReminders: true,
        defaultRemindDays: [60, 30, 7, 1],
        timezone: 'Asia/Kolkata',
      },
      assets: [
        {
          id: 'asset-shared',
          name: 'LG Front Load 7kg',
          brand: 'LG',
          category: 'WASHING_MACHINE',
          amountPaise: 3299000,
          warrantyMonths: 24,
          warrantyExpiresOn: '2027-06-01',
          expectedLifespanMonths: 96,
          ingestSource: 'UPLOAD',
          createdAtIso: '2025-06-05T10:00:00.000Z',
          lastLifecycleAlertPercent: 75,
        },
        {
          id: 'asset-android-only',
          name: 'Aquaguard RO',
          brand: 'Eureka Forbes',
          category: 'RO_PURIFIER',
          amountPaise: 1499900,
          warrantyMonths: 12,
          expectedLifespanMonths: 60,
          ingestSource: 'SHARE',
          createdAtIso: '2025-08-01T10:00:00.000Z',
        },
      ],
      attachments: [],
      lifecycles: [],
      analyzedProducts: [
        {
          id: 'prod-1',
          productName: 'Running Shoes',
          categoryLabel: 'Shoes',
          brand: 'ASICS',
          ageMonths: 6,
          estimatedTotalMonths: 18,
          estimatedRemainingDays: 365,
          lifeUsedPercent: 33,
          confidenceNote: 'Typical daily wear',
          answers: [],
          dailyPlan: [],
          poweredByAi: false,
          lastAnalyzedIso: '2026-01-01T00:00:00.000Z',
        },
      ],
      usageProfile: {
        usageIntensity: 'Consistent',
        environmentNote: 'Urban',
        totalCheckIns: 10,
        totalSkips: 1,
        learnedHints: ['Dry after rain'],
        analyzedCategories: ['Shoes'],
        lastUpdatedIso: '2026-01-02T00:00:00.000Z',
      },
      lastUpdatedIso: '2026-01-02T00:00:00.000Z',
    });

    const result = migrateLegacyVaultsToV2({
      uid: 'uid-1',
      email: 'asha@example.in',
      fallbackInboundEmailToken: 'bs-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
      webStateJson,
      androidStateJson,
      webUpdatedAtMs: 1_750_000_000_000,
      androidUpdatedAtMs: 1_760_000_000_000,
      nowMs: 1_770_000_000_000,
    });

    expect(result.warnings).toEqual([]);
    expect(result.migratedWeb).toBe(true);
    expect(result.migratedAndroid).toBe(true);
    expect(result.snapshot.assets).toHaveLength(3);
    // Android shared asset had a newer createdAtIso so it wins the dedupe merge
    const shared = result.snapshot.assets.find((a) => a.id === 'asset-shared');
    expect(shared?.name).toBe('LG Front Load 7kg');
    expect(result.snapshot.claims).toHaveLength(1);
    expect(result.snapshot.analyzedProducts).toHaveLength(1);
    expect(result.snapshot.profile.name).toBe('Asha Rao');
    expect(result.snapshot.profile.emailReminders).toBe(true);
    expect(result.snapshot.profile.usageProfile.totalCheckIns).toBe(10);

    // Reverse back to legacy shapes and verify data fidelity
    const reversed = buildLegacySnapshotsFromV2(result.snapshot);
    const revWeb = JSON.parse(reversed.webStateJson) as {
      assets: Array<{ id: string }>;
      claims: Array<{ id: string }>;
      attachments: Array<{ id: string }>;
    };
    const revAndroid = JSON.parse(reversed.androidStateJson) as {
      assets: Array<{ id: string; category: string }>;
      analyzedProducts: Array<{ id: string }>;
    };
    expect(revWeb.assets).toHaveLength(3);
    expect(revWeb.claims).toHaveLength(1);
    expect(revWeb.attachments).toHaveLength(1);
    expect(revAndroid.assets).toHaveLength(3);
    expect(revAndroid.analyzedProducts).toHaveLength(1);
    expect(revAndroid.assets.find((a) => a.id === 'asset-android-only')?.category).toBe('RO_PURIFIER');
  });

  it('records warnings on corrupt legacy JSON without throwing', () => {
    const result = migrateLegacyVaultsToV2({
      uid: 'uid-2',
      email: 'test@example.in',
      fallbackInboundEmailToken: 'bs-bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
      webStateJson: '{bad json',
      androidStateJson: null,
    });
    expect(result.migratedWeb).toBe(false);
    expect(result.warnings.length).toBe(1);
    expect(result.snapshot.assets).toEqual([]);
  });
});
