import type { SupabaseClient } from '@supabase/supabase-js';
import {
  VAULT_SCHEMA_VERSION,
  VAULT_SUBCOLLECTIONS,
  checkLocalOwnerGuard,
  createDefaultProfileDoc,
  createTombstone,
  filterActiveRecords,
  mergeRecordSets,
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

// ==================== Postgres Row <-> Canonical Doc Mappers ====================

function profileToRow(p: VaultProfileDoc, uid: string): Record<string, unknown> {
  return {
    user_id: uid,
    schema_version: VAULT_SCHEMA_VERSION,
    email: p.email,
    name: p.name,
    phone: p.phone,
    inbound_email_token: p.inboundEmailToken,
    last_verification_code: p.lastVerificationCode,
    last_verification_at: p.lastVerificationAt,
    plan_tier: p.planTier,
    email_reminders: p.emailReminders,
    push_reminders: p.pushReminders,
    local_push_reminders: p.localPushReminders,
    default_remind_days: p.defaultRemindDays,
    timezone: p.timezone,
    usage_profile: p.usageProfile ?? {},
    updated_at_ms: p.updatedAtMs,
    version: p.version,
  };
}

function rowToProfile(
  row: Record<string, unknown>,
  uid: string,
  fallbackEmail: string,
  generateInboundToken: () => string
): VaultProfileDoc {
  const base = createDefaultProfileDoc(
    uid,
    fallbackEmail || String(row.email ?? ''),
    typeof row.inbound_email_token === 'string' && row.inbound_email_token
      ? row.inbound_email_token
      : generateInboundToken()
  );
  return {
    ...base,
    uid,
    email: fallbackEmail || String(row.email ?? ''),
    name: String(row.name ?? ''),
    phone: String(row.phone ?? ''),
    lastVerificationCode: (row.last_verification_code as string | null) ?? null,
    lastVerificationAt: (row.last_verification_at as string | null) ?? null,
    planTier: (row.plan_tier as VaultProfileDoc['planTier']) || 'free',
    emailReminders: typeof row.email_reminders === 'boolean' ? row.email_reminders : true,
    pushReminders: typeof row.push_reminders === 'boolean' ? row.push_reminders : false,
    localPushReminders:
      typeof row.local_push_reminders === 'boolean' ? row.local_push_reminders : true,
    defaultRemindDays: Array.isArray(row.default_remind_days)
      ? (row.default_remind_days as number[])
      : [30, 7, 1],
    timezone: String(row.timezone || 'Asia/Kolkata'),
    usageProfile:
      row.usage_profile && typeof row.usage_profile === 'object'
        ? { ...base.usageProfile, ...(row.usage_profile as Record<string, unknown>) }
        : base.usageProfile,
    updatedAtMs: Number(row.updated_at_ms ?? 0),
    version: Math.max(1, Number(row.version ?? 1)),
  };
}

function assetToRow(a: VaultAssetDoc, uid: string): Record<string, unknown> {
  return {
    user_id: uid,
    id: a.id,
    schema_version: VAULT_SCHEMA_VERSION,
    updated_at_ms: a.updatedAtMs,
    deleted_at_ms: a.deletedAtMs,
    version: a.version,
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
    created_at_iso: a.createdAtIso,
    last_lifecycle_alert_percent: a.lastLifecycleAlertPercent,
  };
}

function rowToAsset(row: Record<string, unknown>, uid: string): VaultAssetDoc {
  return {
    id: String(row.id),
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: Number(row.updated_at_ms ?? 0),
    deletedAtMs: row.deleted_at_ms === null || row.deleted_at_ms === undefined ? null : Number(row.deleted_at_ms),
    version: Math.max(1, Number(row.version ?? 1)),
    name: String(row.name ?? ''),
    brand: (row.brand as string | null) ?? null,
    category: (row.category as VaultAssetDoc['category']) || 'other',
    sellerName: (row.seller_name as string | null) ?? null,
    invoiceNumber: (row.invoice_number as string | null) ?? null,
    duplicateKey: (row.duplicate_key as string | null) ?? null,
    gstin: (row.gstin as string | null) ?? null,
    gstinValid: Boolean(row.gstin_valid),
    purchaseDate: (row.purchase_date as string | null) ?? null,
    amountPaise: Number(row.amount_paise ?? 0),
    warrantyMonths: Number(row.warranty_months ?? 12),
    warrantyExpiresOn: (row.warranty_expires_on as string | null) ?? null,
    expectedLifespanMonths: Number(row.expected_lifespan_months ?? 60),
    serialNumber: (row.serial_number as string | null) ?? null,
    ingestSource: (row.ingest_source as VaultAssetDoc['ingestSource']) || 'upload',
    notes: (row.notes as string | null) ?? null,
    createdAtIso: String(row.created_at_iso ?? ''),
    lastLifecycleAlertPercent: Number(row.last_lifecycle_alert_percent ?? 0),
  };
}

function attachmentToRow(att: VaultAttachmentDoc, uid: string): Record<string, unknown> {
  return {
    user_id: uid,
    id: att.id,
    schema_version: VAULT_SCHEMA_VERSION,
    updated_at_ms: att.updatedAtMs,
    deleted_at_ms: att.deletedAtMs,
    version: att.version,
    asset_id: att.assetId,
    file_name: att.fileName,
    mime_type: att.mimeType,
    size_bytes: att.sizeBytes,
    storage_path: att.storagePath,
    kind: att.kind,
    created_at_iso: att.createdAtIso,
  };
}

function rowToAttachment(row: Record<string, unknown>, uid: string): VaultAttachmentDoc {
  return {
    id: String(row.id),
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: Number(row.updated_at_ms ?? 0),
    deletedAtMs: row.deleted_at_ms === null || row.deleted_at_ms === undefined ? null : Number(row.deleted_at_ms),
    version: Math.max(1, Number(row.version ?? 1)),
    assetId: String(row.asset_id ?? ''),
    fileName: String(row.file_name ?? 'invoice.bin'),
    mimeType: String(row.mime_type ?? 'application/octet-stream'),
    sizeBytes: Number(row.size_bytes ?? 0),
    storagePath: (row.storage_path as string | null) ?? null,
    kind: (row.kind as VaultAttachmentDoc['kind']) || 'invoice',
    createdAtIso: String(row.created_at_iso ?? ''),
  };
}

function lifecycleToRow(lc: VaultLifecycleDoc, uid: string): Record<string, unknown> {
  return {
    user_id: uid,
    id: lc.id,
    schema_version: VAULT_SCHEMA_VERSION,
    updated_at_ms: lc.updatedAtMs,
    deleted_at_ms: lc.deletedAtMs,
    version: lc.version,
    asset_id: lc.assetId,
    kind: lc.kind,
    title: lc.title,
    due_date: lc.dueDate,
    repeat_interval_days: lc.repeatIntervalDays,
    last_completed_at_iso: lc.lastCompletedAtIso,
    remind_days: lc.remindDays,
    done_at_iso: lc.doneAtIso,
    last_notified_date: lc.lastNotifiedDate,
  };
}

function rowToLifecycle(row: Record<string, unknown>, uid: string): VaultLifecycleDoc {
  return {
    id: String(row.id),
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: Number(row.updated_at_ms ?? 0),
    deletedAtMs: row.deleted_at_ms === null || row.deleted_at_ms === undefined ? null : Number(row.deleted_at_ms),
    version: Math.max(1, Number(row.version ?? 1)),
    assetId: (row.asset_id as string | null) ?? null,
    kind: (row.kind as VaultLifecycleDoc['kind']) || 'maintenance',
    title: String(row.title ?? ''),
    dueDate: String(row.due_date ?? ''),
    repeatIntervalDays:
      row.repeat_interval_days === null || row.repeat_interval_days === undefined
        ? null
        : Number(row.repeat_interval_days),
    lastCompletedAtIso: (row.last_completed_at_iso as string | null) ?? null,
    remindDays: Array.isArray(row.remind_days) ? (row.remind_days as number[]) : [30, 7, 1],
    doneAtIso: (row.done_at_iso as string | null) ?? null,
    lastNotifiedDate: (row.last_notified_date as string | null) ?? null,
  };
}

function claimToRow(c: VaultClaimDoc, uid: string): Record<string, unknown> {
  return {
    user_id: uid,
    id: c.id,
    schema_version: VAULT_SCHEMA_VERSION,
    updated_at_ms: c.updatedAtMs,
    deleted_at_ms: c.deletedAtMs,
    version: c.version,
    asset_id: c.assetId,
    stage: c.stage,
    tier: c.tier,
    defect_summary: c.defectSummary,
    prior_ticket_id: c.priorTicketId,
    requested_remedy: c.requestedRemedy,
    timeline: c.timeline,
    created_at_iso: c.createdAtIso,
  };
}

function rowToClaim(row: Record<string, unknown>, uid: string): VaultClaimDoc {
  return {
    id: String(row.id),
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: Number(row.updated_at_ms ?? 0),
    deletedAtMs: row.deleted_at_ms === null || row.deleted_at_ms === undefined ? null : Number(row.deleted_at_ms),
    version: Math.max(1, Number(row.version ?? 1)),
    assetId: String(row.asset_id ?? ''),
    stage: (row.stage as VaultClaimDoc['stage']) || 'seller',
    tier: row.tier === 'pro_paid' ? 'pro_paid' : 'free',
    defectSummary: String(row.defect_summary ?? ''),
    priorTicketId: (row.prior_ticket_id as string | null) ?? null,
    requestedRemedy: (row.requested_remedy as VaultClaimDoc['requestedRemedy']) || 'repair',
    timeline: Array.isArray(row.timeline) ? (row.timeline as VaultClaimDoc['timeline']) : [],
    createdAtIso: String(row.created_at_iso ?? ''),
  };
}

function analyzedProductToRow(p: VaultAnalyzedProductDoc, uid: string): Record<string, unknown> {
  return {
    user_id: uid,
    id: p.id,
    schema_version: VAULT_SCHEMA_VERSION,
    updated_at_ms: p.updatedAtMs,
    deleted_at_ms: p.deletedAtMs,
    version: p.version,
    product_name: p.productName,
    category_label: p.categoryLabel,
    brand: p.brand,
    age_months: p.ageMonths,
    estimated_total_months: p.estimatedTotalMonths,
    estimated_remaining_days: p.estimatedRemainingDays,
    life_used_percent: p.lifeUsedPercent,
    confidence_note: p.confidenceNote,
    answers: p.answers,
    daily_plan: p.dailyPlan,
    powered_by_ai: p.poweredByAi,
    last_analyzed_iso: p.lastAnalyzedIso,
    last_lifecycle_alert_percent: p.lastLifecycleAlertPercent,
    last_daily_nudge_date: p.lastDailyNudgeDate,
    last_check_in_date: p.lastCheckInDate,
  };
}

function rowToAnalyzedProduct(row: Record<string, unknown>, uid: string): VaultAnalyzedProductDoc {
  return {
    id: String(row.id),
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: Number(row.updated_at_ms ?? 0),
    deletedAtMs: row.deleted_at_ms === null || row.deleted_at_ms === undefined ? null : Number(row.deleted_at_ms),
    version: Math.max(1, Number(row.version ?? 1)),
    productName: String(row.product_name ?? ''),
    categoryLabel: String(row.category_label ?? 'Other'),
    brand: (row.brand as string | null) ?? null,
    ageMonths: Number(row.age_months ?? 0),
    estimatedTotalMonths: Number(row.estimated_total_months ?? 12),
    estimatedRemainingDays: Number(row.estimated_remaining_days ?? 0),
    lifeUsedPercent: Number(row.life_used_percent ?? 0),
    confidenceNote: String(row.confidence_note ?? ''),
    answers: Array.isArray(row.answers) ? (row.answers as VaultAnalyzedProductDoc['answers']) : [],
    dailyPlan: Array.isArray(row.daily_plan) ? (row.daily_plan as VaultAnalyzedProductDoc['dailyPlan']) : [],
    poweredByAi: Boolean(row.powered_by_ai),
    lastAnalyzedIso: String(row.last_analyzed_iso ?? ''),
    lastLifecycleAlertPercent: Number(row.last_lifecycle_alert_percent ?? 0),
    lastDailyNudgeDate: (row.last_daily_nudge_date as string | null) ?? null,
    lastCheckInDate: (row.last_check_in_date as string | null) ?? null,
  };
}

// ==================== Supabase PostgREST Sync ====================

export async function writeV2Mutations(
  supabase: SupabaseClient,
  uid: string,
  mutations: OutboxMutation[]
): Promise<void> {
  if (mutations.length === 0) return;

  const profiles: Record<string, unknown>[] = [];
  const assets: Record<string, unknown>[] = [];
  const attachments: Record<string, unknown>[] = [];
  const lifecycles: Record<string, unknown>[] = [];
  const claims: Record<string, unknown>[] = [];
  const analyzedProducts: Record<string, unknown>[] = [];

  for (const m of mutations) {
    if (m.payload.uid !== uid) {
      throw new Error('Blocked write: record user ID does not match signed-in user.');
    }
    switch (m.subcollection) {
      case 'profile':
        profiles.push(profileToRow(m.payload as VaultProfileDoc, uid));
        break;
      case VAULT_SUBCOLLECTIONS.assets:
        assets.push(assetToRow(m.payload as VaultAssetDoc, uid));
        break;
      case VAULT_SUBCOLLECTIONS.attachments:
        attachments.push(attachmentToRow(m.payload as VaultAttachmentDoc, uid));
        break;
      case VAULT_SUBCOLLECTIONS.lifecycles:
        lifecycles.push(lifecycleToRow(m.payload as VaultLifecycleDoc, uid));
        break;
      case VAULT_SUBCOLLECTIONS.claims:
        claims.push(claimToRow(m.payload as VaultClaimDoc, uid));
        break;
      case VAULT_SUBCOLLECTIONS.analyzedProducts:
        analyzedProducts.push(analyzedProductToRow(m.payload as VaultAnalyzedProductDoc, uid));
        break;
    }
  }

  const upsertTable = async (
    table: string,
    rows: Record<string, unknown>[],
    onConflict: string
  ) => {
    if (rows.length === 0) return;
    const { error } = await supabase.from(table).upsert(rows, { onConflict });
    if (error) throw new Error(error.message);
  };

  await Promise.all([
    upsertTable('profiles', profiles, 'user_id'),
    upsertTable('assets', assets, 'user_id,id'),
    upsertTable('attachments', attachments, 'user_id,id'),
    upsertTable('lifecycles', lifecycles, 'user_id,id'),
    upsertTable('claims', claims, 'user_id,id'),
    upsertTable('analyzed_products', analyzedProducts, 'user_id,id'),
  ]);
}

export async function flushOutbox(supabase: SupabaseClient, uid: string): Promise<number> {
  const pending = loadOutbox(uid);
  if (pending.length === 0) return 0;
  const invalidOwner = pending.some((m) => m.payload.uid !== uid);
  if (invalidOwner) {
    saveOutbox(uid, []);
    throw new Error('Discarded mismatched offline queue entries to protect your account.');
  }
  await writeV2Mutations(supabase, uid, pending);
  saveOutbox(uid, []);
  return pending.length;
}

export interface LoadV2Result {
  snapshot: VaultV2Snapshot;
  flushedOutboxCount: number;
}

export async function loadV2VaultFromSupabase(params: {
  supabase: SupabaseClient;
  uid: string;
  email: string;
  generateInboundToken: () => string;
}): Promise<LoadV2Result> {
  const { supabase, uid, email, generateInboundToken } = params;

  let flushedOutboxCount = 0;
  try {
    flushedOutboxCount = await flushOutbox(supabase, uid);
  } catch {
    // keep queued if still offline
  }

  const [profileRes, assetsRes, attsRes, lcsRes, claimsRes, prodsRes] = await Promise.all([
    supabase.from('profiles').select('*').eq('user_id', uid).maybeSingle(),
    supabase.from('assets').select('*').eq('user_id', uid),
    supabase.from('attachments').select('*').eq('user_id', uid),
    supabase.from('lifecycles').select('*').eq('user_id', uid),
    supabase.from('claims').select('*').eq('user_id', uid),
    supabase.from('analyzed_products').select('*').eq('user_id', uid),
  ]);

  if (profileRes.error) throw new Error(profileRes.error.message);
  if (assetsRes.error) throw new Error(assetsRes.error.message);
  if (attsRes.error) throw new Error(attsRes.error.message);
  if (lcsRes.error) throw new Error(lcsRes.error.message);
  if (claimsRes.error) throw new Error(claimsRes.error.message);
  if (prodsRes.error) throw new Error(prodsRes.error.message);

  let profile: VaultProfileDoc;
  if (profileRes.data) {
    profile = rowToProfile(
      profileRes.data as Record<string, unknown>,
      uid,
      email,
      generateInboundToken
    );
  } else {
    profile = createDefaultProfileDoc(uid, email, generateInboundToken());
    await writeV2Mutations(supabase, uid, [
      { subcollection: 'profile', id: uid, payload: profile, queuedAtMs: Date.now() },
    ]);
  }

  let snapshot: VaultV2Snapshot = {
    profile,
    assets: ((assetsRes.data ?? []) as Record<string, unknown>[]).map((r) => rowToAsset(r, uid)),
    attachments: ((attsRes.data ?? []) as Record<string, unknown>[]).map((r) =>
      rowToAttachment(r, uid)
    ),
    lifecycles: ((lcsRes.data ?? []) as Record<string, unknown>[]).map((r) =>
      rowToLifecycle(r, uid)
    ),
    claims: ((claimsRes.data ?? []) as Record<string, unknown>[]).map((r) => rowToClaim(r, uid)),
    analyzedProducts: ((prodsRes.data ?? []) as Record<string, unknown>[]).map((r) =>
      rowToAnalyzedProduct(r, uid)
    ),
  };

  // Merge any owner-matched local cache (e.g. offline edits awaiting sync).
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
      const nowMs = Date.now();
      const diffOps: OutboxMutation[] = [
        ...assetMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.assets,
          id: r.id,
          payload: r,
          queuedAtMs: nowMs,
        })),
        ...attMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.attachments,
          id: r.id,
          payload: r,
          queuedAtMs: nowMs,
        })),
        ...lcMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.lifecycles,
          id: r.id,
          payload: r,
          queuedAtMs: nowMs,
        })),
        ...claimMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.claims,
          id: r.id,
          payload: r,
          queuedAtMs: nowMs,
        })),
        ...prodMerge.toPushRemote.map((r) => ({
          subcollection: VAULT_SUBCOLLECTIONS.analyzedProducts,
          id: r.id,
          payload: r,
          queuedAtMs: nowMs,
        })),
      ];
      if (diffOps.length > 0) {
        await writeV2Mutations(supabase, uid, diffOps);
      }
    }
  }

  saveLocalV2Cache(uid, snapshot);
  return { snapshot, flushedOutboxCount };
}

/**
 * Computes exact per-record diffs (upserts & tombstones) between previous and next v2 snapshots
 * so only modified/deleted rows are sent to Supabase Postgres.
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
