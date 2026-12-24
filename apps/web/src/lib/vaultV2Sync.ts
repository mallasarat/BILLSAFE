import {
  collection,
  doc,
  getDoc,
  getDocs,
  serverTimestamp,
  writeBatch,
  type Firestore,
} from 'firebase/firestore';
import {
  LEGACY_COLLECTIONS,
  USERS_COLLECTION,
  VAULT_SCHEMA_VERSION,
  VAULT_SUBCOLLECTIONS,
  buildLegacySnapshotsFromV2,
  checkLocalOwnerGuard,
  createDefaultProfileDoc,
  createTombstone,
  filterActiveRecords,
  mergeRecordSets,
  migrateLegacyVaultsToV2,
  type SyncMetadata,
  type VaultAnalyzedProductDoc,
  type VaultAssetDoc,
  type VaultAttachmentDoc,
  type VaultClaimDoc,
  type VaultLifecycleDoc,
  type VaultProfileDoc,
  type VaultV2Snapshot,
} from '@billsafe/core';
import type {
  AssetRecord,
  AttachmentRecord,
  ClaimRecord,
  LifecycleRecord,
  UserProfile,
} from './types';

const MAX_BATCH_OPS = 420;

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

async function commitBatchedWrites(
  db: Firestore,
  ops: Array<{ path: string[]; data: Record<string, unknown> }>
): Promise<void> {
  for (let i = 0; i < ops.length; i += MAX_BATCH_OPS) {
    const slice = ops.slice(i, i + MAX_BATCH_OPS);
    const batch = writeBatch(db);
    for (const op of slice) {
      const [first, ...rest] = op.path;
      batch.set(doc(db, first!, ...rest), {
        ...op.data,
        updatedAt: serverTimestamp(),
      });
    }
    await batch.commit();
  }
}

export async function writeV2Mutations(
  db: Firestore,
  uid: string,
  mutations: OutboxMutation[]
): Promise<void> {
  if (mutations.length === 0) return;
  const ops: Array<{ path: string[]; data: Record<string, unknown> }> = [];
  for (const m of mutations) {
    if (m.subcollection === 'profile') {
      const profile = m.payload as VaultProfileDoc;
      if (profile.uid !== uid) {
        throw new Error('Blocked write: profile UID does not match signed-in user.');
      }
      ops.push({
        path: [USERS_COLLECTION, uid],
        data: { ...profile, schemaVersion: VAULT_SCHEMA_VERSION, uid },
      });
    } else {
      const rec = m.payload as SyncMetadata;
      if (rec.uid !== uid) {
        throw new Error('Blocked write: record UID does not match signed-in user.');
      }
      ops.push({
        path: [USERS_COLLECTION, uid, m.subcollection, m.id],
        data: { ...rec, schemaVersion: VAULT_SCHEMA_VERSION, uid },
      });
    }
  }
  await commitBatchedWrites(db, ops);
}

export async function flushOutbox(db: Firestore, uid: string): Promise<number> {
  const pending = loadOutbox(uid);
  if (pending.length === 0) return 0;
  const invalidOwner = pending.some((m) => m.payload.uid !== uid);
  if (invalidOwner) {
    saveOutbox(uid, []);
    throw new Error('Discarded mismatched offline queue entries to protect your account.');
  }
  await writeV2Mutations(db, uid, pending);
  saveOutbox(uid, []);
  return pending.length;
}

async function fetchSubcollection<T extends SyncMetadata>(
  db: Firestore,
  uid: string,
  sub: (typeof VAULT_SUBCOLLECTIONS)[keyof typeof VAULT_SUBCOLLECTIONS]
): Promise<T[]> {
  const snap = await getDocs(collection(db, USERS_COLLECTION, uid, sub));
  const out: T[] = [];
  snap.forEach((docSnap) => {
    const data = docSnap.data() as Record<string, unknown>;
    if (data && typeof data === 'object') {
      out.push({
        ...data,
        id: typeof data.id === 'string' ? data.id : docSnap.id,
        uid: typeof data.uid === 'string' ? data.uid : uid,
      } as T);
    }
  });
  return out;
}

export interface LoadV2Result {
  snapshot: VaultV2Snapshot;
  migratedFromLegacy: boolean;
  flushedOutboxCount: number;
  warnings: string[];
  /** True if Firestore rules for `users/{uid}` are not deployed yet. */
  v2RulesPending?: boolean;
}

function getErrorCode(err: unknown): string {
  if (err && typeof err === 'object' && 'code' in err && typeof err.code === 'string') {
    return err.code;
  }
  return '';
}

function toMsFromFirestoreTimestamp(raw: unknown, fallbackMs: number): number {
  if (raw && typeof raw === 'object' && 'toMillis' in raw && typeof raw.toMillis === 'function') {
    const ms = (raw as { toMillis: () => number }).toMillis();
    if (Number.isFinite(ms) && ms > 0) return ms;
  }
  return fallbackMs;
}

/**
 * Loads the signed-in user's v2 per-record vault from `users/{uid}/`.
 * - If `users/{uid}` does not exist yet, checks `web_vault_states/{uid}` and `vault_states/{uid}`,
 *   performs a non-destructive, reversible migration into `users/{uid}/`, and leaves legacy docs untouched.
 * - Merges any cached local/outbox edits belonging strictly to `uid` using LWW + tombstone dominance.
 */
export async function loadOrMigrateV2Vault(params: {
  db: Firestore;
  uid: string;
  email: string;
  generateInboundToken: () => string;
}): Promise<LoadV2Result> {
  const { db, uid, email, generateInboundToken } = params;
  const warnings: string[] = [];

  // 1. Flush any owner-matched offline mutations first (best-effort; kept if still offline).
  let flushedOutboxCount = 0;
  try {
    flushedOutboxCount = await flushOutbox(db, uid);
  } catch (err) {
    if (getErrorCode(err) !== 'unavailable') {
      throw err;
    }
  }

  // 2. Read canonical profile document at `users/{uid}`.
  const profileRef = doc(db, USERS_COLLECTION, uid);
  const profileSnap = await getDoc(profileRef);
  let snapshot: VaultV2Snapshot;
  let migratedFromLegacy = false;

  if (profileSnap.exists()) {
    const remoteProfile = profileSnap.data() as VaultProfileDoc;
    const [assets, attachments, lifecycles, claims, analyzedProducts] = await Promise.all([
      fetchSubcollection<VaultAssetDoc>(db, uid, VAULT_SUBCOLLECTIONS.assets),
      fetchSubcollection<VaultAttachmentDoc>(db, uid, VAULT_SUBCOLLECTIONS.attachments),
      fetchSubcollection<VaultLifecycleDoc>(db, uid, VAULT_SUBCOLLECTIONS.lifecycles),
      fetchSubcollection<VaultClaimDoc>(db, uid, VAULT_SUBCOLLECTIONS.claims),
      fetchSubcollection<VaultAnalyzedProductDoc>(db, uid, VAULT_SUBCOLLECTIONS.analyzedProducts),
    ]);
    snapshot = {
      profile: {
        ...createDefaultProfileDoc(uid, email, remoteProfile.inboundEmailToken || generateInboundToken()),
        ...remoteProfile,
        uid,
        email: email || remoteProfile.email,
      },
      assets,
      attachments,
      lifecycles,
      claims,
      analyzedProducts,
    };
  } else {
    // 3. No v2 doc yet -> check both legacy collections for safe, non-destructive migration.
    const [webLegacySnap, androidLegacySnap] = await Promise.all([
      getDoc(doc(db, LEGACY_COLLECTIONS.webVaultStates, uid)),
      getDoc(doc(db, LEGACY_COLLECTIONS.androidVaultStates, uid)),
    ]);

    const hasLegacy = webLegacySnap.exists() || androidLegacySnap.exists();
    if (hasLegacy) {
      const nowMs = Date.now();
      const webData = webLegacySnap.exists() ? webLegacySnap.data() : undefined;
      const androidData = androidLegacySnap.exists() ? androidLegacySnap.data() : undefined;
      const migrated = migrateLegacyVaultsToV2({
        uid,
        email,
        fallbackInboundEmailToken: generateInboundToken(),
        webStateJson: typeof webData?.stateJson === 'string' ? webData.stateJson : null,
        androidStateJson: typeof androidData?.stateJson === 'string' ? androidData.stateJson : null,
        webUpdatedAtMs: toMsFromFirestoreTimestamp(webData?.updatedAt, nowMs),
        androidUpdatedAtMs: toMsFromFirestoreTimestamp(androidData?.updatedAt, nowMs),
        nowMs,
      });
      snapshot = migrated.snapshot;
      warnings.push(...migrated.warnings);
      migratedFromLegacy = true;

      // Persist v2 docs WITHOUT modifying or deleting legacy docs!
      const ops: Array<{ path: string[]; data: Record<string, unknown> }> = [
        { path: [USERS_COLLECTION, uid], data: { ...snapshot.profile } },
        ...snapshot.assets.map((a) => ({
          path: [USERS_COLLECTION, uid, VAULT_SUBCOLLECTIONS.assets, a.id],
          data: { ...a },
        })),
        ...snapshot.attachments.map((att) => ({
          path: [USERS_COLLECTION, uid, VAULT_SUBCOLLECTIONS.attachments, att.id],
          data: { ...att },
        })),
        ...snapshot.lifecycles.map((lc) => ({
          path: [USERS_COLLECTION, uid, VAULT_SUBCOLLECTIONS.lifecycles, lc.id],
          data: { ...lc },
        })),
        ...snapshot.claims.map((c) => ({
          path: [USERS_COLLECTION, uid, VAULT_SUBCOLLECTIONS.claims, c.id],
          data: { ...c },
        })),
        ...snapshot.analyzedProducts.map((p) => ({
          path: [USERS_COLLECTION, uid, VAULT_SUBCOLLECTIONS.analyzedProducts, p.id],
          data: { ...p },
        })),
      ];
      await commitBatchedWrites(db, ops);
    } else {
      // Brand new user: initialize canonical v2 profile doc.
      snapshot = {
        profile: createDefaultProfileDoc(uid, email, generateInboundToken()),
        assets: [],
        attachments: [],
        lifecycles: [],
        claims: [],
        analyzedProducts: [],
      };
      await commitBatchedWrites(db, [
        { path: [USERS_COLLECTION, uid], data: { ...snapshot.profile } },
      ]);
    }
  }

  // 4. Merge any owner-matched local cache (e.g. offline edits awaiting sync).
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
        await writeV2Mutations(db, uid, diffOps);
      }
    }
  }

  saveLocalV2Cache(uid, snapshot);
  return { snapshot, migratedFromLegacy, flushedOutboxCount, warnings };
}

/**
 * Computes exact per-record diffs (upserts & tombstones) between previous and next v2 snapshots
 * so only modified/deleted documents are written to Firestore.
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
      } else if (JSON.stringify({ ...existing, updatedAtMs: 0, version: 0 }) !== JSON.stringify({ ...item, updatedAtMs: 0, version: 0 })) {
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

/** Reversible helper: rebuilds legacy JSON backups from a v2 snapshot without removing v2 data. */
export async function exportReversibleLegacyBackup(
  db: Firestore,
  uid: string,
  snapshot: VaultV2Snapshot
): Promise<{ webStateJson: string; androidStateJson: string }> {
  const { webStateJson, androidStateJson } = buildLegacySnapshotsFromV2(snapshot);
  await commitBatchedWrites(db, [
    {
      path: [LEGACY_COLLECTIONS.webVaultStates, uid],
      data: { uid, stateJson: webStateJson, schemaVersion: 1 },
    },
    {
      path: [LEGACY_COLLECTIONS.androidVaultStates, uid],
      data: { uid, stateJson: androidStateJson, schemaVersion: 1 },
    },
  ]);
  return { webStateJson, androidStateJson };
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
