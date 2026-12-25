import type { User as FirebaseUser } from 'firebase/auth';
import {
  VAULT_SCHEMA_VERSION,
  VAULT_SUBCOLLECTIONS,
  checkLocalOwnerGuard,
  createDefaultProfileDoc,
  createTombstone,
  filterActiveRecords,
  mergeRecordSets,
  type SyncMetadata,
  type VaultProfileDoc,
  type VaultV2Snapshot,
} from '@billsafe/core';
import {
  cfFetchVault,
  cfSyncMutations,
  isOfflineOrTransientError,
} from './cloudflareApi';
import type {
  AssetRecord,
  AttachmentRecord,
  ClaimRecord,
  LifecycleRecord,
  UserProfile,
} from './types';

export interface OutboxMutation {
  subcollection: (typeof VAULT_SUBCOLLECTIONS)[keyof typeof VAULT_SUBCOLLECTIONS] | 'profile';
  id: string;
  payload: VaultProfileDoc | SyncMetadata;
  queuedAtMs: number;
}

interface CachedVaultEntry {
  ownerUid: string;
  snapshot: VaultV2Snapshot;
  savedAtMs: number;
}

function cacheKey(uid: string): string {
  return `billsafe_vault_v2_${uid}`;
}

function outboxKey(uid: string): string {
  return `billsafe_outbox_v2_${uid}`;
}

export function loadLocalV2Cache(uid: string): CachedVaultEntry | null {
  try {
    const raw = localStorage.getItem(cacheKey(uid));
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<CachedVaultEntry>;
    if (!parsed || typeof parsed.ownerUid !== 'string' || !parsed.snapshot) return null;
    const guard = checkLocalOwnerGuard({
      localOwnerUid: parsed.ownerUid,
      activeUid: uid,
      localRecordCount: countSnapshotRecords(parsed.snapshot),
    });
    if (!guard.canUpload) return null;
    return parsed as CachedVaultEntry;
  } catch {
    return null;
  }
}

export function saveLocalV2Cache(uid: string, snapshot: VaultV2Snapshot): void {
  try {
    const entry: CachedVaultEntry = {
      ownerUid: uid,
      snapshot,
      savedAtMs: Date.now(),
    };
    localStorage.setItem(cacheKey(uid), JSON.stringify(entry));
  } catch {
    // quota overflow: ignore cache write, keep cloud state authoritative
  }
}

export function clearLocalV2Cache(uid: string): void {
  try {
    localStorage.removeItem(cacheKey(uid));
    localStorage.removeItem(outboxKey(uid));
  } catch {
    // ignore storage errors
  }
}

export function loadOutbox(uid: string): OutboxMutation[] {
  try {
    const raw = localStorage.getItem(outboxKey(uid));
    if (!raw) return [];
    const parsed = JSON.parse(raw) as unknown;
    return Array.isArray(parsed) ? (parsed as OutboxMutation[]) : [];
  } catch {
    return [];
  }
}

export function saveOutbox(uid: string, mutations: OutboxMutation[]): void {
  try {
    if (mutations.length === 0) {
      localStorage.removeItem(outboxKey(uid));
    } else {
      localStorage.setItem(outboxKey(uid), JSON.stringify(mutations));
    }
  } catch {
    // ignore storage errors
  }
}

export function enqueueOutboxMutations(uid: string, items: OutboxMutation[]): void {
  if (items.length === 0) return;
  const existing = loadOutbox(uid);
  const deduped = new Map<string, OutboxMutation>();
  for (const item of [...existing, ...items]) {
    deduped.set(`${item.subcollection}:${item.id}`, item);
  }
  saveOutbox(uid, Array.from(deduped.values()));
}

export function countSnapshotRecords(snap: VaultV2Snapshot): number {
  return (
    snap.assets.length +
    snap.attachments.length +
    snap.lifecycles.length +
    snap.claims.length +
    snap.analyzedProducts.length
  );
}

export async function writeV2Mutations(
  user: FirebaseUser,
  mutations: OutboxMutation[]
): Promise<void> {
  if (mutations.length === 0) return;
  for (const m of mutations) {
    if (m.payload.uid !== user.uid) {
      throw new Error('Blocked write: record UID does not match signed-in user.');
    }
  }
  await cfSyncMutations(user, mutations);
}

export async function flushOutbox(user: FirebaseUser): Promise<number> {
  const pending = loadOutbox(user.uid);
  if (pending.length === 0) return 0;
  const invalidOwner = pending.some((m) => m.payload.uid !== user.uid);
  if (invalidOwner) {
    saveOutbox(user.uid, []);
    throw new Error('Discarded mismatched offline queue entries to protect your account.');
  }
  await writeV2Mutations(user, pending);
  saveOutbox(user.uid, []);
  return pending.length;
}

export interface LoadV2Result {
  snapshot: VaultV2Snapshot;
  migratedFromLegacy: boolean;
  flushedOutboxCount: number;
  warnings: string[];
}

/**
 * Loads the signed-in user's canonical v2 vault from Cloudflare D1 (authenticated by Firebase Auth ID token).
 * Merges any owner-matched local cache/outbox edits using LWW + tombstone dominance.
 */
export async function loadOrMigrateV2Vault(params: {
  user: FirebaseUser;
  generateInboundToken: () => string;
}): Promise<LoadV2Result> {
  const { user, generateInboundToken } = params;
  const uid = user.uid;
  const email = user.email ?? '';
  const warnings: string[] = [];

  // 1. Flush any owner-matched offline mutations first (best-effort if offline).
  let flushedOutboxCount = 0;
  try {
    flushedOutboxCount = await flushOutbox(user);
  } catch (err) {
    if (!isOfflineOrTransientError(err)) {
      throw err;
    }
  }

  // 2. Fetch canonical vault from Cloudflare D1 API.
  const remote = await cfFetchVault(user);
  let snapshot: VaultV2Snapshot = {
    profile: {
      ...createDefaultProfileDoc(uid, email, remote.snapshot.profile?.inboundEmailToken || generateInboundToken()),
      ...remote.snapshot.profile,
      uid,
      email: email || remote.snapshot.profile?.email || '',
    },
    assets: Array.isArray(remote.snapshot.assets) ? remote.snapshot.assets : [],
    attachments: Array.isArray(remote.snapshot.attachments) ? remote.snapshot.attachments : [],
    lifecycles: Array.isArray(remote.snapshot.lifecycles) ? remote.snapshot.lifecycles : [],
    claims: Array.isArray(remote.snapshot.claims) ? remote.snapshot.claims : [],
    analyzedProducts: Array.isArray(remote.snapshot.analyzedProducts) ? remote.snapshot.analyzedProducts : [],
  };

  // 3. Merge any owner-matched local cache (e.g. offline edits awaiting sync).
  const cached = loadLocalV2Cache(uid);
  if (cached) {
    const assetMerge = mergeRecordSets(cached.snapshot.assets, snapshot.assets);
    const attMerge = mergeRecordSets(cached.snapshot.attachments, snapshot.attachments);
    const lcMerge = mergeRecordSets(cached.snapshot.lifecycles, snapshot.lifecycles);
    const claimMerge = mergeRecordSets(cached.snapshot.claims, snapshot.claims);
    const prodMerge = mergeRecordSets(cached.snapshot.analyzedProducts, snapshot.analyzedProducts);
    snapshot = {
      profile:
        cached.snapshot.profile.updatedAtMs > snapshot.profile.updatedAtMs
          ? cached.snapshot.profile
          : snapshot.profile,
      assets: assetMerge.merged,
      attachments: attMerge.merged,
      lifecycles: lcMerge.merged,
      claims: claimMerge.merged,
      analyzedProducts: prodMerge.merged,
    };

    const pendingOutbox = loadOutbox(uid);
    if (pendingOutbox.length === 0) {
      const diffOps: OutboxMutation[] = [
        ...assetMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.assets,
          id: r.id,
          payload: r,
          queuedAtMs: Date.now(),
        })),
        ...attMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.attachments,
          id: r.id,
          payload: r,
          queuedAtMs: Date.now(),
        })),
        ...lcMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.lifecycles,
          id: r.id,
          payload: r,
          queuedAtMs: Date.now(),
        })),
        ...claimMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.claims,
          id: r.id,
          payload: r,
          queuedAtMs: Date.now(),
        })),
        ...prodMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.analyzedProducts,
          id: r.id,
          payload: r,
          queuedAtMs: Date.now(),
        })),
      ];
      if (diffOps.length > 0) {
        await writeV2Mutations(user, diffOps);
      }
    }
  }

  saveLocalV2Cache(uid, snapshot);
  return { snapshot, migratedFromLegacy: false, flushedOutboxCount, warnings };
}

/**
 * Computes exact per-record diffs (upserts & tombstones) between previous and next v2 snapshots
 * so only modified/deleted documents are written to Cloudflare D1.
 */
export function diffV2Snapshots(
  prev: VaultV2Snapshot,
  next: VaultV2Snapshot,
  nowMs: number = Date.now()
): { nextWithMeta: VaultV2Snapshot; mutations: OutboxMutation[] } {
  const mutations: OutboxMutation[] = [];

  let nextProfile = next.profile;
  if (JSON.stringify(prev.profile) !== JSON.stringify(next.profile)) {
    nextProfile = {
      ...next.profile,
      updatedAtMs: Math.max(nowMs, prev.profile.updatedAtMs + 1),
      version: prev.profile.version + 1,
    };
    mutations.push({
      subcollection: 'profile',
      id: nextProfile.uid,
      payload: nextProfile,
      queuedAtMs: nowMs,
    });
  }

  const diffList = <T extends SyncMetadata>(
    subcollection: (typeof VAULT_SUBCOLLECTIONS)[keyof typeof VAULT_SUBCOLLECTIONS],
    prevList: readonly T[],
    nextActiveList: readonly T[]
  ): T[] => {
    const prevMap = new Map(prevList.map((r) => [r.id, r]));
    const nextIds = new Set(nextActiveList.map((r) => r.id));
    const result: T[] = [];

    for (const item of nextActiveList) {
      const existing = prevMap.get(item.id);
      if (!existing) {
        const created: T = {
          ...item,
          schemaVersion: VAULT_SCHEMA_VERSION,
          updatedAtMs: Math.max(nowMs, item.updatedAtMs || 0),
          deletedAtMs: null,
          version: Math.max(1, item.version || 1),
        };
        result.push(created);
        mutations.push({ subcollection, id: created.id, payload: created, queuedAtMs: nowMs });
      } else if (
        JSON.stringify({ ...existing, updatedAtMs: 0, version: 0 }) !==
        JSON.stringify({ ...item, updatedAtMs: 0, version: 0 })
      ) {
        const updated: T = {
          ...item,
          schemaVersion: VAULT_SCHEMA_VERSION,
          updatedAtMs: Math.max(nowMs, existing.updatedAtMs + 1),
          deletedAtMs: null,
          version: existing.version + 1,
        };
        result.push(updated);
        mutations.push({ subcollection, id: updated.id, payload: updated, queuedAtMs: nowMs });
      } else {
        result.push(existing);
      }
    }

    // Any previously active record omitted from `nextActiveList` becomes a durable tombstone!
    for (const existing of prevList) {
      if (!nextIds.has(existing.id)) {
        if (existing.deletedAtMs !== null) {
          result.push(existing);
        } else {
          const tomb = createTombstone(existing, nowMs);
          result.push(tomb);
          mutations.push({ subcollection, id: tomb.id, payload: tomb, queuedAtMs: nowMs });
        }
      }
    }

    return result;
  };

  const assets = diffList(VAULT_SUBCOLLECTIONS.assets, prev.assets, filterActiveRecords(next.assets));
  const attachments = diffList(
    VAULT_SUBCOLLECTIONS.attachments,
    prev.attachments,
    filterActiveRecords(next.attachments)
  );
  const lifecycles = diffList(
    VAULT_SUBCOLLECTIONS.lifecycles,
    prev.lifecycles,
    filterActiveRecords(next.lifecycles)
  );
  const claims = diffList(VAULT_SUBCOLLECTIONS.claims, prev.claims, filterActiveRecords(next.claims));
  const analyzedProducts = diffList(
    VAULT_SUBCOLLECTIONS.analyzedProducts,
    prev.analyzedProducts,
    filterActiveRecords(next.analyzedProducts)
  );

  return {
    nextWithMeta: {
      profile: nextProfile,
      assets,
      attachments,
      lifecycles,
      claims,
      analyzedProducts,
    },
    mutations,
  };
}

// ==================== UI Adapters (Web `VaultData` <-> Canonical `VaultV2Snapshot`) ====================

export function v2ToWebView(snapshot: VaultV2Snapshot): {
  profile: UserProfile;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
} {
  return {
    profile: {
      user_id: snapshot.profile.uid,
      email: snapshot.profile.email,
      inbound_email_token: snapshot.profile.inboundEmailToken,
      last_verification_code: snapshot.profile.lastVerificationCode,
      last_verification_at: snapshot.profile.lastVerificationAt,
      plan_tier: snapshot.profile.planTier,
      email_reminders: snapshot.profile.emailReminders,
      push_reminders: snapshot.profile.pushReminders,
      default_remind_days: snapshot.profile.defaultRemindDays,
      timezone: snapshot.profile.timezone,
    },
    assets: filterActiveRecords(snapshot.assets).map((a) => ({
      id: a.id,
      user_id: a.uid,
      name: a.name,
      brand: a.brand,
      category: a.category,
      seller_name: a.sellerName,
      invoice_number: a.invoiceNumber,
      duplicate_key: a.duplicateKey,
      gstin: a.gstin,
      gstin_valid: a.gstinValid,
      purchase_date: a.purchaseDate,
      amount_paise: a.amountPaise,
      warranty_months: a.warrantyMonths,
      warranty_expires_on: a.warrantyExpiresOn,
      expected_lifespan_months: a.expectedLifespanMonths,
      serial_number: a.serialNumber,
      ingest_source: a.ingestSource,
      notes: a.notes,
      created_at: a.createdAtIso,
    })),
    attachments: filterActiveRecords(snapshot.attachments).map((att) => ({
      id: att.id,
      asset_id: att.assetId,
      file_name: att.fileName,
      mime_type: att.mimeType,
      size_bytes: att.sizeBytes,
      storage_path: att.storagePath ?? undefined,
      kind: att.kind,
      created_at: att.createdAtIso,
    })),
    lifecycles: filterActiveRecords(snapshot.lifecycles).map((lc) => ({
      id: lc.id,
      asset_id: lc.assetId,
      kind: lc.kind,
      title: lc.title,
      due_date: lc.dueDate,
      repeat_interval_days: lc.repeatIntervalDays,
      last_completed_at: lc.lastCompletedAtIso,
      remind_days: lc.remindDays,
      done_at: lc.doneAtIso,
    })),
    claims: filterActiveRecords(snapshot.claims).map((c) => ({
      id: c.id,
      asset_id: c.assetId,
      stage: c.stage,
      tier: c.tier,
      defect_summary: c.defectSummary,
      prior_ticket_id: c.priorTicketId,
      requested_remedy: c.requestedRemedy,
      timeline_json: c.timeline,
      created_at: c.createdAtIso,
    })),
  };
}

export function applyWebViewToV2(
  prev: VaultV2Snapshot,
  nextView: {
    profile: UserProfile;
    assets: AssetRecord[];
    attachments: AttachmentRecord[];
    lifecycles: LifecycleRecord[];
    claims: ClaimRecord[];
  }
): VaultV2Snapshot {
  const uid = prev.profile.uid;
  const nowMs = Date.now();
  const prevAssetMap = new Map(prev.assets.map((a) => [a.id, a]));
  const prevAttMap = new Map(prev.attachments.map((a) => [a.id, a]));
  const prevLcMap = new Map(prev.lifecycles.map((l) => [l.id, l]));
  const prevClaimMap = new Map(prev.claims.map((c) => [c.id, c]));

  return {
    profile: {
      ...prev.profile,
      email: nextView.profile.email,
      inboundEmailToken: nextView.profile.inbound_email_token,
      lastVerificationCode: nextView.profile.last_verification_code,
      lastVerificationAt: nextView.profile.last_verification_at,
      planTier: nextView.profile.plan_tier,
      emailReminders: nextView.profile.email_reminders,
      pushReminders: nextView.profile.push_reminders,
      defaultRemindDays: nextView.profile.default_remind_days,
      timezone: nextView.profile.timezone,
    },
    assets: nextView.assets.map((a) => {
      const ex = prevAssetMap.get(a.id);
      return {
        id: a.id,
        uid,
        schemaVersion: VAULT_SCHEMA_VERSION,
        updatedAtMs: ex?.updatedAtMs ?? nowMs,
        deletedAtMs: null,
        version: ex?.version ?? 1,
        name: a.name,
        brand: a.brand,
        category: a.category,
        sellerName: a.seller_name,
        invoiceNumber: a.invoice_number,
        duplicateKey: a.duplicate_key,
        gstin: a.gstin,
        gstinValid: a.gstin_valid,
        purchaseDate: a.purchase_date,
        amountPaise: a.amount_paise,
        warrantyMonths: a.warranty_months,
        warrantyExpiresOn: a.warranty_expires_on,
        expectedLifespanMonths: a.expected_lifespan_months,
        serialNumber: a.serial_number,
        ingestSource: a.ingest_source,
        notes: a.notes,
        createdAtIso: a.created_at,
        lastLifecycleAlertPercent: ex?.lastLifecycleAlertPercent ?? 0,
      };
    }),
    attachments: nextView.attachments.map((att) => {
      const ex = prevAttMap.get(att.id);
      return {
        id: att.id,
        uid,
        schemaVersion: VAULT_SCHEMA_VERSION,
        updatedAtMs: ex?.updatedAtMs ?? nowMs,
        deletedAtMs: null,
        version: ex?.version ?? 1,
        assetId: att.asset_id,
        fileName: att.file_name,
        mimeType: att.mime_type,
        sizeBytes: att.size_bytes,
        storagePath: att.storage_path ?? null,
        kind: att.kind,
        createdAtIso: att.created_at,
      };
    }),
    lifecycles: nextView.lifecycles.map((lc) => {
      const ex = prevLcMap.get(lc.id);
      return {
        id: lc.id,
        uid,
        schemaVersion: VAULT_SCHEMA_VERSION,
        updatedAtMs: ex?.updatedAtMs ?? nowMs,
        deletedAtMs: null,
        version: ex?.version ?? 1,
        assetId: lc.asset_id,
        kind: lc.kind,
        title: lc.title,
        dueDate: lc.due_date,
        repeatIntervalDays: lc.repeat_interval_days,
        lastCompletedAtIso: lc.last_completed_at,
        remindDays: lc.remind_days,
        doneAtIso: lc.done_at,
        lastNotifiedDate: ex?.lastNotifiedDate ?? null,
      };
    }),
    claims: nextView.claims.map((c) => {
      const ex = prevClaimMap.get(c.id);
      return {
        id: c.id,
        uid,
        schemaVersion: VAULT_SCHEMA_VERSION,
        updatedAtMs: ex?.updatedAtMs ?? nowMs,
        deletedAtMs: null,
        version: ex?.version ?? 1,
        assetId: c.asset_id,
        stage: c.stage,
        tier: c.tier,
        defectSummary: c.defect_summary,
        priorTicketId: c.prior_ticket_id,
        requestedRemedy: c.requested_remedy,
        timeline: c.timeline_json,
        createdAtIso: c.created_at,
      };
    }),
    analyzedProducts: prev.analyzedProducts,
  };
}
