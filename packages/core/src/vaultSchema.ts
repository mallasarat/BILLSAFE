import type { AssetCategory } from './lifespan.js';

export const VAULT_SCHEMA_VERSION = 2 as const;
export const USERS_COLLECTION = 'users' as const;
export const VAULT_SUBCOLLECTIONS = {
  assets: 'assets',
  attachments: 'attachments',
  lifecycles: 'lifecycles',
  claims: 'claims',
  analyzedProducts: 'analyzed_products',
} as const;

export const LEGACY_COLLECTIONS = {
  webVaultStates: 'web_vault_states',
  androidVaultStates: 'vault_states',
} as const;

export type VaultIngestSource = 'email' | 'share' | 'upload' | 'camera';
export type VaultAttachmentKind = 'invoice' | 'warranty' | 'service_bill' | 'photo';
export type VaultLifecycleKind =
  | 'warranty'
  | 'extended_warranty_cutoff'
  | 'maintenance'
  | 'consumable'
  | 'insurance';
export type VaultClaimStage = 'seller' | 'brand' | 'nch' | 'ejagriti' | 'resolved';
export type VaultClaimRemedy = 'repair' | 'replacement' | 'refund';
export type VaultPlanTier = 'free' | 'family_annual' | 'business_annual';

export interface SyncMetadata {
  id: string;
  uid: string;
  schemaVersion: typeof VAULT_SCHEMA_VERSION;
  updatedAtMs: number;
  deletedAtMs: number | null;
  version: number;
}

export interface VaultMigrationMeta {
  v2CompletedAtMs: number;
  sources: {
    webVaultStates: boolean;
    androidVaultStates: boolean;
  };
  warnings: string[];
}

export interface VaultUsagePatternProfile {
  usageIntensity: string;
  environmentNote: string;
  totalCheckIns: number;
  totalSkips: number;
  learnedHints: string[];
  analyzedCategories: string[];
  lastUpdatedIso: string | null;
}

export interface VaultProfileDoc {
  uid: string;
  schemaVersion: typeof VAULT_SCHEMA_VERSION;
  email: string;
  name: string;
  phone: string;
  inboundEmailToken: string;
  lastVerificationCode: string | null;
  lastVerificationAt: string | null;
  planTier: VaultPlanTier;
  emailReminders: boolean;
  pushReminders: boolean;
  localPushReminders: boolean;
  defaultRemindDays: number[];
  timezone: string;
  usageProfile: VaultUsagePatternProfile;
  migration?: VaultMigrationMeta | null;
  updatedAtMs: number;
  version: number;
}

export interface VaultAssetDoc extends SyncMetadata {
  name: string;
  brand: string | null;
  category: AssetCategory;
  sellerName: string | null;
  invoiceNumber: string | null;
  duplicateKey: string | null;
  gstin: string | null;
  gstinValid: boolean;
  purchaseDate: string | null;
  amountPaise: number;
  warrantyMonths: number;
  warrantyExpiresOn: string | null;
  expectedLifespanMonths: number;
  serialNumber: string | null;
  ingestSource: VaultIngestSource;
  notes: string | null;
  createdAtIso: string;
  lastLifecycleAlertPercent: number;
}

export interface VaultAttachmentDoc extends SyncMetadata {
  assetId: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  storagePath: string | null;
  kind: VaultAttachmentKind;
  createdAtIso: string;
}

export interface VaultLifecycleDoc extends SyncMetadata {
  assetId: string | null;
  kind: VaultLifecycleKind;
  title: string;
  dueDate: string;
  repeatIntervalDays: number | null;
  lastCompletedAtIso: string | null;
  remindDays: number[];
  doneAtIso: string | null;
  lastNotifiedDate: string | null;
}

export interface VaultClaimTimelineEntry {
  date: string;
  note: string;
}

export interface VaultClaimDoc extends SyncMetadata {
  assetId: string;
  stage: VaultClaimStage;
  tier: 'free' | 'pro_paid';
  defectSummary: string;
  priorTicketId: string | null;
  requestedRemedy: VaultClaimRemedy;
  timeline: VaultClaimTimelineEntry[];
  createdAtIso: string;
}

export interface VaultAnalyzedProductDoc extends SyncMetadata {
  productName: string;
  categoryLabel: string;
  brand: string | null;
  ageMonths: number;
  estimatedTotalMonths: number;
  estimatedRemainingDays: number;
  lifeUsedPercent: number;
  confidenceNote: string;
  answers: Array<{ question: string; selectedOption: string }>;
  dailyPlan: Array<{
    id: string;
    title: string;
    frequency: string;
    tip: string;
    completedDates: string[];
    skippedCount: number;
  }>;
  poweredByAi: boolean;
  lastAnalyzedIso: string;
  lastLifecycleAlertPercent: number;
  lastDailyNudgeDate: string | null;
  lastCheckInDate: string | null;
}

export interface VaultV2Snapshot {
  profile: VaultProfileDoc;
  assets: VaultAssetDoc[];
  attachments: VaultAttachmentDoc[];
  lifecycles: VaultLifecycleDoc[];
  claims: VaultClaimDoc[];
  analyzedProducts: VaultAnalyzedProductDoc[];
}

export interface ConflictResolution<T extends SyncMetadata> {
  winner: T;
  source: 'local' | 'remote';
  changedRemote: boolean;
  changedLocal: boolean;
}

/**
 * Deterministic Last-Write-Wins merge with tombstone dominance.
 * - Higher `updatedAtMs` wins.
 * - On equal `updatedAtMs`, higher `version` wins.
 * - On equal `updatedAtMs` and `version`, a tombstone (`deletedAtMs !== null`) wins
 *   so offline deletions cannot be resurrected by stale copies.
 */
export function resolveRecordConflict<T extends SyncMetadata>(
  local: T,
  remote: T
): ConflictResolution<T> {
  if (local.updatedAtMs > remote.updatedAtMs) {
    return { winner: local, source: 'local', changedRemote: true, changedLocal: false };
  }
  if (remote.updatedAtMs > local.updatedAtMs) {
    return { winner: remote, source: 'remote', changedRemote: false, changedLocal: true };
  }
  if (local.version > remote.version) {
    return { winner: local, source: 'local', changedRemote: true, changedLocal: false };
  }
  if (remote.version > local.version) {
    return { winner: remote, source: 'remote', changedRemote: false, changedLocal: true };
  }
  const localDeleted = local.deletedAtMs !== null;
  const remoteDeleted = remote.deletedAtMs !== null;
  if (localDeleted && !remoteDeleted) {
    return { winner: local, source: 'local', changedRemote: true, changedLocal: false };
  }
  if (remoteDeleted && !localDeleted) {
    return { winner: remote, source: 'remote', changedRemote: false, changedLocal: true };
  }
  return { winner: remote, source: 'remote', changedRemote: false, changedLocal: false };
}

export interface RecordSetMergeResult<T extends SyncMetadata> {
  merged: T[];
  toPushRemote: T[];
  toApplyLocal: T[];
}

/** Merges local and remote record arrays (including tombstones) per record ID. */
export function mergeRecordSets<T extends SyncMetadata>(
  localRecords: readonly T[],
  remoteRecords: readonly T[]
): RecordSetMergeResult<T> {
  const localMap = new Map<string, T>();
  for (const rec of localRecords) {
    const existing = localMap.get(rec.id);
    localMap.set(rec.id, existing ? resolveRecordConflict(existing, rec).winner : rec);
  }
  const remoteMap = new Map<string, T>();
  for (const rec of remoteRecords) {
    const existing = remoteMap.get(rec.id);
    remoteMap.set(rec.id, existing ? resolveRecordConflict(existing, rec).winner : rec);
  }

  const allIds = new Set<string>([...localMap.keys(), ...remoteMap.keys()]);
  const merged: T[] = [];
  const toPushRemote: T[] = [];
  const toApplyLocal: T[] = [];

  for (const id of allIds) {
    const local = localMap.get(id);
    const remote = remoteMap.get(id);
    if (local && !remote) {
      merged.push(local);
      toPushRemote.push(local);
    } else if (!local && remote) {
      merged.push(remote);
      toApplyLocal.push(remote);
    } else if (local && remote) {
      const res = resolveRecordConflict(local, remote);
      merged.push(res.winner);
      if (res.changedRemote) toPushRemote.push(res.winner);
      if (res.changedLocal) toApplyLocal.push(res.winner);
    }
  }

  return { merged, toPushRemote, toApplyLocal };
}

/** Returns only non-deleted records for UI rendering. */
export function filterActiveRecords<T extends SyncMetadata>(records: readonly T[]): T[] {
  return records.filter((rec) => rec.deletedAtMs === null);
}

/** Creates a tombstone record for durable cross-device deletion. */
export function createTombstone<T extends SyncMetadata>(
  record: T,
  nowMs: number = Date.now()
): T {
  const nextTs = Math.max(nowMs, record.updatedAtMs + 1);
  return {
    ...record,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs: nextTs,
    deletedAtMs: nextTs,
    version: record.version + 1,
  };
}

/**
 * Prevents one user's local cached vault from ever uploading into a different user's account.
 */
export function checkLocalOwnerGuard(params: {
  localOwnerUid: string | null | undefined;
  activeUid: string;
  localRecordCount: number;
}): { canUpload: boolean; reason: string | null } {
  const { localOwnerUid, activeUid, localRecordCount } = params;
  if (!activeUid.trim()) {
    return { canUpload: false, reason: 'No authenticated user ID.' };
  }
  if (localRecordCount === 0) {
    return { canUpload: true, reason: null };
  }
  if (!localOwnerUid) {
    return {
      canUpload: false,
      reason: 'Local vault has unsaved data without an owner account; blocked automatic upload to prevent cross-account mixing.',
    };
  }
  if (localOwnerUid !== activeUid) {
    return {
      canUpload: false,
      reason: 'Local vault belongs to a different account; blocked upload into the signed-in account.',
    };
  }
  return { canUpload: true, reason: null };
}

export function createDefaultUsageProfile(): VaultUsagePatternProfile {
  return {
    usageIntensity: 'Balanced',
    environmentNote: 'Home / Indoor',
    totalCheckIns: 0,
    totalSkips: 0,
    learnedHints: [],
    analyzedCategories: [],
    lastUpdatedIso: null,
  };
}

export function createDefaultProfileDoc(
  uid: string,
  email: string,
  inboundEmailToken: string,
  nowMs: number = Date.now()
): VaultProfileDoc {
  return {
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    email,
    name: '',
    phone: '',
    inboundEmailToken,
    lastVerificationCode: null,
    lastVerificationAt: null,
    planTier: 'free',
    emailReminders: true,
    pushReminders: false,
    localPushReminders: true,
    defaultRemindDays: [30, 7, 1],
    timezone: 'Asia/Kolkata',
    usageProfile: createDefaultUsageProfile(),
    migration: null,
    updatedAtMs: nowMs,
    version: 1,
  };
}

// ==================== Legacy v1 -> v2 Migration & Reversible Rollback ====================

const VALID_CATEGORIES = new Set<string>([
  'ac',
  'refrigerator',
  'washing_machine',
  'ro_purifier',
  'water_heater',
  'tv',
  'smartphone',
  'laptop',
  'tablet',
  'inverter_battery',
  'tyres',
  'vehicle',
  'audio',
  'microwave',
  'other',
]);

function normalizeCategory(raw: unknown): AssetCategory {
  if (typeof raw === 'string') {
    const lower = raw.trim().toLowerCase();
    if (VALID_CATEGORIES.has(lower)) return lower as AssetCategory;
  }
  return 'other';
}

function normalizeIngestSource(raw: unknown): VaultIngestSource {
  const lower = typeof raw === 'string' ? raw.trim().toLowerCase() : '';
  if (lower === 'email' || lower === 'share' || lower === 'upload' || lower === 'camera') {
    return lower;
  }
  return 'upload';
}

function normalizeAttachmentKind(raw: unknown): VaultAttachmentKind {
  const lower = typeof raw === 'string' ? raw.trim().toLowerCase() : '';
  if (lower === 'invoice' || lower === 'warranty' || lower === 'service_bill' || lower === 'photo') {
    return lower;
  }
  return 'invoice';
}

function normalizeLifecycleKind(raw: unknown): VaultLifecycleKind {
  const lower = typeof raw === 'string' ? raw.trim().toLowerCase() : '';
  if (
    lower === 'warranty' ||
    lower === 'extended_warranty_cutoff' ||
    lower === 'maintenance' ||
    lower === 'consumable' ||
    lower === 'insurance'
  ) {
    return lower;
  }
  return 'maintenance';
}

function parseIsoToMs(raw: unknown, fallbackMs: number): number {
  if (typeof raw === 'number' && Number.isFinite(raw) && raw > 0) return Math.round(raw);
  if (typeof raw === 'string') {
    const parsed = Date.parse(raw);
    if (Number.isFinite(parsed) && parsed > 0) return parsed;
  }
  return fallbackMs;
}

function asStr(raw: unknown): string | null {
  return typeof raw === 'string' && raw.trim().length > 0 ? raw : null;
}

function asNum(raw: unknown, fallback: number): number {
  return typeof raw === 'number' && Number.isFinite(raw) ? raw : fallback;
}

function asBool(raw: unknown, fallback: boolean): boolean {
  return typeof raw === 'boolean' ? raw : fallback;
}

function asNumArray(raw: unknown, fallback: number[]): number[] {
  if (!Array.isArray(raw)) return fallback;
  const nums = raw.filter((v): v is number => typeof v === 'number' && Number.isFinite(v));
  return nums.length > 0 ? nums : fallback;
}

function parseLegacyStateJson(
  raw: string | null | undefined,
  label: string,
  warnings: string[]
): Record<string, unknown> | null {
  if (!raw || !raw.trim()) return null;
  try {
    const parsed = JSON.parse(raw) as unknown;
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return parsed as Record<string, unknown>;
    }
    warnings.push(`${label} JSON was not an object and was skipped.`);
    return null;
  } catch {
    warnings.push(`${label} JSON could not be parsed and was skipped.`);
    return null;
  }
}

export interface LegacyMigrationInput {
  uid: string;
  email: string;
  fallbackInboundEmailToken: string;
  webStateJson?: string | null;
  androidStateJson?: string | null;
  webUpdatedAtMs?: number | null;
  androidUpdatedAtMs?: number | null;
  nowMs?: number;
}

export interface LegacyMigrationOutput {
  snapshot: VaultV2Snapshot;
  warnings: string[];
  migratedWeb: boolean;
  migratedAndroid: boolean;
}

function mapLegacyAsset(
  raw: Record<string, unknown>,
  uid: string,
  fallbackMs: number
): VaultAssetDoc | null {
  const id = asStr(raw.id);
  if (!id) return null;
  const createdAtIso = asStr(raw.createdAtIso) ?? asStr(raw.created_at) ?? new Date(fallbackMs).toISOString();
  const updatedAtMs = parseIsoToMs(raw.updatedAtMs ?? raw.createdAtIso ?? raw.created_at, fallbackMs);
  return {
    id,
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs,
    deletedAtMs: typeof raw.deletedAtMs === 'number' ? raw.deletedAtMs : null,
    version: Math.max(1, Math.round(asNum(raw.version, 1))),
    name: asStr(raw.name) ?? 'Untitled item',
    brand: asStr(raw.brand),
    category: normalizeCategory(raw.category),
    sellerName: asStr(raw.sellerName ?? raw.seller_name),
    invoiceNumber: asStr(raw.invoiceNumber ?? raw.invoice_number),
    duplicateKey: asStr(raw.duplicateKey ?? raw.duplicate_key),
    gstin: asStr(raw.gstin),
    gstinValid: asBool(raw.gstinValid ?? raw.gstin_valid, false),
    purchaseDate: asStr(raw.purchaseDate ?? raw.purchase_date),
    amountPaise: Math.max(0, Math.round(asNum(raw.amountPaise ?? raw.amount_paise, 0))),
    warrantyMonths: Math.max(0, Math.round(asNum(raw.warrantyMonths ?? raw.warranty_months, 12))),
    warrantyExpiresOn: asStr(raw.warrantyExpiresOn ?? raw.warranty_expires_on),
    expectedLifespanMonths: Math.max(1, Math.round(asNum(raw.expectedLifespanMonths ?? raw.expected_lifespan_months, 60))),
    serialNumber: asStr(raw.serialNumber ?? raw.serial_number),
    ingestSource: normalizeIngestSource(raw.ingestSource ?? raw.ingest_source),
    notes: asStr(raw.notes),
    createdAtIso,
    lastLifecycleAlertPercent: Math.max(0, Math.round(asNum(raw.lastLifecycleAlertPercent, 0))),
  };
}

function mapLegacyAttachment(
  raw: Record<string, unknown>,
  uid: string,
  fallbackMs: number
): VaultAttachmentDoc | null {
  const id = asStr(raw.id);
  const assetId = asStr(raw.assetId ?? raw.asset_id);
  if (!id || !assetId) return null;
  const createdAtIso = asStr(raw.createdAtIso) ?? asStr(raw.created_at) ?? new Date(fallbackMs).toISOString();
  const updatedAtMs = parseIsoToMs(raw.updatedAtMs ?? raw.createdAtIso ?? raw.created_at, fallbackMs);
  return {
    id,
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs,
    deletedAtMs: typeof raw.deletedAtMs === 'number' ? raw.deletedAtMs : null,
    version: Math.max(1, Math.round(asNum(raw.version, 1))),
    assetId,
    fileName: asStr(raw.fileName ?? raw.file_name) ?? 'invoice.bin',
    mimeType: asStr(raw.mimeType ?? raw.mime_type) ?? 'application/octet-stream',
    sizeBytes: Math.max(0, Math.round(asNum(raw.sizeBytes ?? raw.size_bytes, 0))),
    storagePath: asStr(raw.storagePath ?? raw.storage_path),
    kind: normalizeAttachmentKind(raw.kind),
    createdAtIso,
  };
}

function mapLegacyLifecycle(
  raw: Record<string, unknown>,
  uid: string,
  fallbackMs: number
): VaultLifecycleDoc | null {
  const id = asStr(raw.id);
  const dueDate = asStr(raw.dueDate ?? raw.due_date);
  if (!id || !dueDate) return null;
  const updatedAtMs = parseIsoToMs(
    raw.updatedAtMs ?? raw.doneAtIso ?? raw.done_at ?? raw.lastCompletedAtIso ?? raw.last_completed_at,
    fallbackMs
  );
  return {
    id,
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs,
    deletedAtMs: typeof raw.deletedAtMs === 'number' ? raw.deletedAtMs : null,
    version: Math.max(1, Math.round(asNum(raw.version, 1))),
    assetId: asStr(raw.assetId ?? raw.asset_id),
    kind: normalizeLifecycleKind(raw.kind),
    title: asStr(raw.title) ?? 'Reminder',
    dueDate,
    repeatIntervalDays:
      typeof (raw.repeatIntervalDays ?? raw.repeat_interval_days) === 'number'
        ? (raw.repeatIntervalDays ?? raw.repeat_interval_days) as number
        : null,
    lastCompletedAtIso: asStr(raw.lastCompletedAtIso ?? raw.last_completed_at),
    remindDays: asNumArray(raw.remindDays ?? raw.remind_days, [30, 7, 1]),
    doneAtIso: asStr(raw.doneAtIso ?? raw.done_at),
    lastNotifiedDate: asStr(raw.lastNotifiedDate),
  };
}

function mapLegacyClaim(
  raw: Record<string, unknown>,
  uid: string,
  fallbackMs: number
): VaultClaimDoc | null {
  const id = asStr(raw.id);
  const assetId = asStr(raw.assetId ?? raw.asset_id);
  if (!id || !assetId) return null;
  const createdAtIso = asStr(raw.createdAtIso) ?? asStr(raw.created_at) ?? new Date(fallbackMs).toISOString();
  const updatedAtMs = parseIsoToMs(raw.updatedAtMs ?? raw.createdAtIso ?? raw.created_at, fallbackMs);
  const stageRaw = (asStr(raw.stage) ?? 'seller').toLowerCase();
  const stage: VaultClaimStage =
    stageRaw === 'brand' || stageRaw === 'nch' || stageRaw === 'ejagriti' || stageRaw === 'resolved'
      ? stageRaw
      : 'seller';
  const remedyRaw = (asStr(raw.requestedRemedy ?? raw.requested_remedy) ?? 'repair').toLowerCase();
  const requestedRemedy: VaultClaimRemedy =
    remedyRaw === 'replacement' || remedyRaw === 'refund' ? remedyRaw : 'repair';
  const rawTimeline = raw.timeline ?? raw.timeline_json;
  const timeline: VaultClaimTimelineEntry[] = Array.isArray(rawTimeline)
    ? rawTimeline
        .filter((e): e is Record<string, unknown> => Boolean(e && typeof e === 'object'))
        .map((e) => ({ date: asStr(e.date) ?? '', note: asStr(e.note) ?? '' }))
        .filter((e) => e.date || e.note)
    : [];
  return {
    id,
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs,
    deletedAtMs: typeof raw.deletedAtMs === 'number' ? raw.deletedAtMs : null,
    version: Math.max(1, Math.round(asNum(raw.version, 1))),
    assetId,
    stage,
    tier: raw.tier === 'pro_paid' ? 'pro_paid' : 'free',
    defectSummary: asStr(raw.defectSummary ?? raw.defect_summary) ?? '',
    priorTicketId: asStr(raw.priorTicketId ?? raw.prior_ticket_id),
    requestedRemedy,
    timeline,
    createdAtIso,
  };
}

function mapLegacyAnalyzedProduct(
  raw: Record<string, unknown>,
  uid: string,
  fallbackMs: number
): VaultAnalyzedProductDoc | null {
  const id = asStr(raw.id);
  const productName = asStr(raw.productName);
  if (!id || !productName) return null;
  const lastAnalyzedIso = asStr(raw.lastAnalyzedIso) ?? new Date(fallbackMs).toISOString();
  const updatedAtMs = parseIsoToMs(raw.updatedAtMs ?? raw.lastAnalyzedIso, fallbackMs);
  return {
    id,
    uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    updatedAtMs,
    deletedAtMs: typeof raw.deletedAtMs === 'number' ? raw.deletedAtMs : null,
    version: Math.max(1, Math.round(asNum(raw.version, 1))),
    productName,
    categoryLabel: asStr(raw.categoryLabel) ?? 'Other',
    brand: asStr(raw.brand),
    ageMonths: Math.max(0, Math.round(asNum(raw.ageMonths, 0))),
    estimatedTotalMonths: Math.max(1, Math.round(asNum(raw.estimatedTotalMonths, 12))),
    estimatedRemainingDays: Math.max(0, Math.round(asNum(raw.estimatedRemainingDays, 0))),
    lifeUsedPercent: Math.max(0, Math.min(100, Math.round(asNum(raw.lifeUsedPercent, 0)))),
    confidenceNote: asStr(raw.confidenceNote) ?? '',
    answers: Array.isArray(raw.answers)
      ? raw.answers
          .filter((a): a is Record<string, unknown> => Boolean(a && typeof a === 'object'))
          .map((a) => ({
            question: asStr(a.question) ?? '',
            selectedOption: asStr(a.selectedOption) ?? '',
          }))
      : [],
    dailyPlan: Array.isArray(raw.dailyPlan)
      ? raw.dailyPlan
          .filter((t): t is Record<string, unknown> => Boolean(t && typeof t === 'object'))
          .map((t) => ({
            id: asStr(t.id) ?? 'task',
            title: asStr(t.title) ?? '',
            frequency: asStr(t.frequency) ?? 'Daily',
            tip: asStr(t.tip) ?? '',
            completedDates: Array.isArray(t.completedDates)
              ? t.completedDates.filter((d): d is string => typeof d === 'string')
              : [],
            skippedCount: Math.max(0, Math.round(asNum(t.skippedCount, 0))),
          }))
      : [],
    poweredByAi: asBool(raw.poweredByAi, false),
    lastAnalyzedIso,
    lastLifecycleAlertPercent: Math.max(0, Math.round(asNum(raw.lastLifecycleAlertPercent, 0))),
    lastDailyNudgeDate: asStr(raw.lastDailyNudgeDate),
    lastCheckInDate: asStr(raw.lastCheckInDate),
  };
}

/**
 * Pure, deterministic migration from legacy `web_vault_states` and `vault_states` JSON blobs
 * into the canonical version 2 per-record Firestore schema.
 * Never mutates or deletes the legacy source documents.
 */
export function migrateLegacyVaultsToV2(input: LegacyMigrationInput): LegacyMigrationOutput {
  const nowMs = input.nowMs ?? Date.now();
  const warnings: string[] = [];
  const webObj = parseLegacyStateJson(input.webStateJson, 'web_vault_states', warnings);
  const androidObj = parseLegacyStateJson(input.androidStateJson, 'vault_states', warnings);

  const webTs = input.webUpdatedAtMs ?? nowMs;
  const androidTs = input.androidUpdatedAtMs ?? parseIsoToMs(androidObj?.lastUpdatedIso, nowMs);

  const webProfile = (webObj?.profile as Record<string, unknown> | undefined) ?? undefined;
  const androidProfile = (androidObj?.profile as Record<string, unknown> | undefined) ?? undefined;
  const androidUsage = (androidObj?.usageProfile as Record<string, unknown> | undefined) ?? undefined;

  const profile = createDefaultProfileDoc(
    input.uid,
    asStr(webProfile?.email) ?? asStr(androidProfile?.email) ?? input.email,
    asStr(webProfile?.inbound_email_token) ?? input.fallbackInboundEmailToken,
    Math.max(webTs, androidTs)
  );
  profile.name = asStr(androidProfile?.name) ?? asStr(webProfile?.name) ?? '';
  profile.phone = asStr(androidProfile?.phone) ?? asStr(webProfile?.phone) ?? '';
  profile.lastVerificationCode = asStr(webProfile?.last_verification_code);
  profile.lastVerificationAt = asStr(webProfile?.last_verification_at);
  profile.emailReminders = asBool(webProfile?.email_reminders, true);
  profile.pushReminders = asBool(webProfile?.push_reminders, false);
  profile.localPushReminders = asBool(androidProfile?.localPushReminders, true);
  profile.defaultRemindDays = asNumArray(
    webProfile?.default_remind_days ?? androidProfile?.defaultRemindDays,
    [30, 7, 1]
  );
  profile.timezone = asStr(webProfile?.timezone) ?? asStr(androidProfile?.timezone) ?? 'Asia/Kolkata';
  if (webProfile?.plan_tier === 'family_annual' || webProfile?.plan_tier === 'business_annual') {
    profile.planTier = webProfile.plan_tier;
  }
  if (androidUsage) {
    profile.usageProfile = {
      usageIntensity: asStr(androidUsage.usageIntensity) ?? 'Balanced',
      environmentNote: asStr(androidUsage.environmentNote) ?? 'Home / Indoor',
      totalCheckIns: Math.max(0, Math.round(asNum(androidUsage.totalCheckIns, 0))),
      totalSkips: Math.max(0, Math.round(asNum(androidUsage.totalSkips, 0))),
      learnedHints: Array.isArray(androidUsage.learnedHints)
        ? androidUsage.learnedHints.filter((h): h is string => typeof h === 'string')
        : [],
      analyzedCategories: Array.isArray(androidUsage.analyzedCategories)
        ? androidUsage.analyzedCategories.filter((c): c is string => typeof c === 'string')
        : [],
      lastUpdatedIso: asStr(androidUsage.lastUpdatedIso),
    };
  }
  profile.migration = {
    v2CompletedAtMs: nowMs,
    sources: {
      webVaultStates: Boolean(webObj),
      androidVaultStates: Boolean(androidObj),
    },
    warnings,
  };

  const mapList = <T extends SyncMetadata>(
    list: unknown,
    ts: number,
    mapper: (item: Record<string, unknown>, uid: string, fallbackMs: number) => T | null
  ): T[] => {
    if (!Array.isArray(list)) return [];
    const out: T[] = [];
    for (const item of list) {
      if (item && typeof item === 'object' && !Array.isArray(item)) {
        const mapped = mapper(item as Record<string, unknown>, input.uid, ts);
        if (mapped) out.push(mapped);
      }
    }
    return out;
  };

  const webAssets = mapList(webObj?.assets, webTs, mapLegacyAsset);
  const androidAssets = mapList(androidObj?.assets, androidTs, mapLegacyAsset);
  const assets = mergeRecordSets(androidAssets, webAssets).merged;

  const webAtts = mapList(webObj?.attachments, webTs, mapLegacyAttachment);
  const androidAtts = mapList(androidObj?.attachments, androidTs, mapLegacyAttachment);
  const attachments = mergeRecordSets(androidAtts, webAtts).merged;

  const webLcs = mapList(webObj?.lifecycles, webTs, mapLegacyLifecycle);
  const androidLcs = mapList(androidObj?.lifecycles, androidTs, mapLegacyLifecycle);
  const lifecycles = mergeRecordSets(androidLcs, webLcs).merged;

  const webClaims = mapList(webObj?.claims, webTs, mapLegacyClaim);
  const androidClaims = mapList(androidObj?.claims, androidTs, mapLegacyClaim);
  const claims = mergeRecordSets(androidClaims, webClaims).merged;

  const androidProducts = mapList(androidObj?.analyzedProducts, androidTs, mapLegacyAnalyzedProduct);

  return {
    snapshot: {
      profile,
      assets,
      attachments,
      lifecycles,
      claims,
      analyzedProducts: androidProducts,
    },
    warnings,
    migratedWeb: Boolean(webObj),
    migratedAndroid: Boolean(androidObj),
  };
}

/**
 * Reversible rollback builder: converts a v2 snapshot back into legacy v1 `web_vault_states`
 * and `vault_states` JSON payloads so migration can always be rolled back without data loss.
 */
export function buildLegacySnapshotsFromV2(snapshot: VaultV2Snapshot): {
  webStateJson: string;
  androidStateJson: string;
} {
  const activeAssets = filterActiveRecords(snapshot.assets);
  const activeAttachments = filterActiveRecords(snapshot.attachments);
  const activeLifecycles = filterActiveRecords(snapshot.lifecycles);
  const activeClaims = filterActiveRecords(snapshot.claims);
  const activeProducts = filterActiveRecords(snapshot.analyzedProducts);

  const webPayload = {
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
    assets: activeAssets.map((a) => ({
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
    attachments: activeAttachments.map((att) => ({
      id: att.id,
      asset_id: att.assetId,
      file_name: att.fileName,
      mime_type: att.mimeType,
      size_bytes: att.sizeBytes,
      storage_path: att.storagePath ?? undefined,
      kind: att.kind,
      created_at: att.createdAtIso,
    })),
    lifecycles: activeLifecycles.map((lc) => ({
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
    claims: activeClaims.map((c) => ({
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

  const androidPayload = {
    profile: {
      name: snapshot.profile.name,
      phone: snapshot.profile.phone,
      email: snapshot.profile.email,
      localPushReminders: snapshot.profile.localPushReminders,
      defaultRemindDays: snapshot.profile.defaultRemindDays,
      timezone: snapshot.profile.timezone,
    },
    assets: activeAssets.map((a) => ({
      id: a.id,
      name: a.name,
      brand: a.brand,
      category: a.category.toUpperCase(),
      sellerName: a.sellerName,
      invoiceNumber: a.invoiceNumber,
      duplicateKey: a.duplicateKey,
      gstin: a.gstin,
      gstinValid: a.gstinValid,
      purchaseDate: a.purchaseDate,
      amountPaise: a.amountPaise,
      warrantyMonths: a.warrantyMonths,
      warrantyExpiresOn: a.warrantyExpiresOn,
      expectedLifespanMonths: a.expectedLifespanMonths,
      serialNumber: a.serialNumber,
      ingestSource: a.ingestSource.toUpperCase(),
      notes: a.notes,
      createdAtIso: a.createdAtIso,
      lastLifecycleAlertPercent: a.lastLifecycleAlertPercent,
    })),
    attachments: activeAttachments.map((att) => ({
      id: att.id,
      assetId: att.assetId,
      fileName: att.fileName,
      mimeType: att.mimeType,
      sizeBytes: att.sizeBytes,
      kind: att.kind.toUpperCase(),
      localPath: null,
      storagePath: att.storagePath,
      createdAtIso: att.createdAtIso,
    })),
    lifecycles: activeLifecycles.map((lc) => ({
      id: lc.id,
      assetId: lc.assetId,
      kind: lc.kind.toUpperCase(),
      title: lc.title,
      dueDate: lc.dueDate,
      repeatIntervalDays: lc.repeatIntervalDays,
      lastCompletedAtIso: lc.lastCompletedAtIso,
      remindDays: lc.remindDays,
      doneAtIso: lc.doneAtIso,
      lastNotifiedDate: lc.lastNotifiedDate,
    })),
    analyzedProducts: activeProducts.map((p) => ({
      id: p.id,
      productName: p.productName,
      categoryLabel: p.categoryLabel,
      brand: p.brand,
      ageMonths: p.ageMonths,
      estimatedTotalMonths: p.estimatedTotalMonths,
      estimatedRemainingDays: p.estimatedRemainingDays,
      lifeUsedPercent: p.lifeUsedPercent,
      confidenceNote: p.confidenceNote,
      answers: p.answers,
      dailyPlan: p.dailyPlan,
      poweredByAi: p.poweredByAi,
      lastAnalyzedIso: p.lastAnalyzedIso,
      lastLifecycleAlertPercent: p.lastLifecycleAlertPercent,
      lastDailyNudgeDate: p.lastDailyNudgeDate,
      lastCheckInDate: p.lastCheckInDate,
    })),
    usageProfile: snapshot.profile.usageProfile,
    lastUpdatedIso: new Date(snapshot.profile.updatedAtMs).toISOString(),
  };

  return {
    webStateJson: JSON.stringify(webPayload),
    androidStateJson: JSON.stringify(androidPayload),
  };
}
