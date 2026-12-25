import {
  VAULT_SCHEMA_VERSION,
  VAULT_SUBCOLLECTIONS,
  createDefaultProfileDoc,
  type SyncMetadata,
  type VaultAnalyzedProductDoc,
  type VaultAssetDoc,
  type VaultAttachmentDoc,
  type VaultClaimDoc,
  type VaultLifecycleDoc,
  type VaultProfileDoc,
  type VaultUsagePatternProfile,
  type VaultV2Snapshot,
} from '@billsafe/core';

export type VaultSubcollection = (typeof VAULT_SUBCOLLECTIONS)[keyof typeof VAULT_SUBCOLLECTIONS];

const ALLOWED_SUBCOLLECTIONS = new Set<string>(Object.values(VAULT_SUBCOLLECTIONS));

export function isAllowedSubcollection(value: string): value is VaultSubcollection {
  return ALLOWED_SUBCOLLECTIONS.has(value);
}

export function generateInboundEmailToken(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `bs-${hex}`;
}

interface UserRow {
  uid: string;
  schema_version: number;
  email: string;
  name: string;
  phone: string;
  inbound_email_token: string;
  last_verification_code: string | null;
  last_verification_at: string | null;
  plan_tier: string;
  email_reminders: number;
  push_reminders: number;
  local_push_reminders: number;
  default_remind_days_json: string;
  timezone: string;
  usage_profile_json: string;
  updated_at_ms: number;
  version: number;
}

interface RecordRow {
  collection: string;
  id: string;
  schema_version: number;
  updated_at_ms: number;
  deleted_at_ms: number | null;
  version: number;
  payload_json: string;
}

function safeJsonParse<T>(raw: string, fallback: T): T {
  try {
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function rowToProfileDoc(row: UserRow): VaultProfileDoc {
  const defaultRemindDays = safeJsonParse<number[]>(row.default_remind_days_json, [30, 7, 1]);
  const fallbackUsage: VaultUsagePatternProfile = {
    usageIntensity: 'Normal',
    environmentNote: 'Standard',
    totalCheckIns: 0,
    totalSkips: 0,
    learnedHints: [],
    analyzedCategories: [],
    lastUpdatedIso: null,
  };
  const usageProfile = {
    ...fallbackUsage,
    ...safeJsonParse<Partial<VaultUsagePatternProfile>>(row.usage_profile_json, {}),
  };

  return {
    uid: row.uid,
    schemaVersion: VAULT_SCHEMA_VERSION,
    email: row.email,
    name: row.name,
    phone: row.phone,
    inboundEmailToken: row.inbound_email_token,
    lastVerificationCode: row.last_verification_code,
    lastVerificationAt: row.last_verification_at,
    planTier: (row.plan_tier as VaultProfileDoc['planTier']) || 'free',
    emailReminders: Boolean(row.email_reminders),
    pushReminders: Boolean(row.push_reminders),
    localPushReminders: Boolean(row.local_push_reminders),
    defaultRemindDays: Array.isArray(defaultRemindDays) && defaultRemindDays.length > 0 ? defaultRemindDays : [30, 7, 1],
    timezone: row.timezone || 'Asia/Kolkata',
    usageProfile,
    updatedAtMs: row.updated_at_ms,
    version: row.version,
  };
}

/** Deterministic LWW + tombstone dominance comparator matching `@billsafe/core`. */
export function incomingWins(
  incoming: { updatedAtMs: number; version: number; deletedAtMs: number | null },
  existing: { updatedAtMs: number; version: number; deletedAtMs: number | null } | null
): boolean {
  if (!existing) return true;
  if (incoming.updatedAtMs !== existing.updatedAtMs) {
    return incoming.updatedAtMs > existing.updatedAtMs;
  }
  if (incoming.version !== existing.version) {
    return incoming.version > existing.version;
  }
  const incDel = incoming.deletedAtMs !== null;
  const exDel = existing.deletedAtMs !== null;
  if (incDel !== exDel) {
    return incDel;
  }
  return false;
}

export async function getOrCreateProfileRow(
  db: D1Database,
  uid: string,
  email: string
): Promise<{ profile: VaultProfileDoc; created: boolean }> {
  const existing = await db.prepare('SELECT * FROM users WHERE uid = ?').bind(uid).first<UserRow>();
  if (existing) {
    return { profile: rowToProfileDoc(existing), created: false };
  }

  const nowMs = Date.now();
  for (let attempt = 0; attempt < 3; attempt += 1) {
    const token = generateInboundEmailToken();
    const profile = createDefaultProfileDoc(uid, email, token);
    profile.updatedAtMs = nowMs;
    try {
      await db.batch([
        db
          .prepare(
            `INSERT INTO users (
              uid, schema_version, email, name, phone, inbound_email_token,
              last_verification_code, last_verification_at, plan_tier,
              email_reminders, push_reminders, local_push_reminders,
              default_remind_days_json, timezone, usage_profile_json,
              updated_at_ms, version
            ) VALUES (?, 2, ?, ?, ?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
          )
          .bind(
            uid,
            profile.email,
            profile.name,
            profile.phone,
            token,
            profile.planTier,
            profile.emailReminders ? 1 : 0,
            profile.pushReminders ? 1 : 0,
            profile.localPushReminders ? 1 : 0,
            JSON.stringify(profile.defaultRemindDays),
            profile.timezone,
            JSON.stringify(profile.usageProfile),
            nowMs,
            1
          ),
        db
          .prepare('INSERT INTO inbound_tokens (token, uid, created_at_ms) VALUES (?, ?, ?)')
          .bind(token, uid, nowMs),
      ]);
      return { profile, created: true };
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      if (msg.includes('UNIQUE') || msg.includes('PRIMARY KEY')) {
        const refetch = await db.prepare('SELECT * FROM users WHERE uid = ?').bind(uid).first<UserRow>();
        if (refetch) return { profile: rowToProfileDoc(refetch), created: false };
        continue;
      }
      throw err;
    }
  }
  throw new Error('Could not initialize user profile with unique inbound email token.');
}

export async function fetchUserVault(
  db: D1Database,
  uid: string,
  email: string
): Promise<{ snapshot: VaultV2Snapshot; created: boolean }> {
  const { profile, created } = await getOrCreateProfileRow(db, uid, email);
  const res = await db
    .prepare(
      'SELECT collection, id, schema_version, updated_at_ms, deleted_at_ms, version, payload_json FROM vault_records WHERE uid = ?'
    )
    .bind(uid)
    .all<RecordRow>();

  const assets: VaultAssetDoc[] = [];
  const attachments: VaultAttachmentDoc[] = [];
  const lifecycles: VaultLifecycleDoc[] = [];
  const claims: VaultClaimDoc[] = [];
  const analyzedProducts: VaultAnalyzedProductDoc[] = [];

  for (const row of res.results ?? []) {
    const parsed = safeJsonParse<Record<string, unknown>>(row.payload_json, {});
    const normalized = {
      ...parsed,
      id: row.id,
      uid,
      schemaVersion: VAULT_SCHEMA_VERSION,
      updatedAtMs: row.updated_at_ms,
      deletedAtMs: row.deleted_at_ms ?? null,
      version: row.version,
    };
    switch (row.collection) {
      case VAULT_SUBCOLLECTIONS.assets:
        assets.push(normalized as unknown as VaultAssetDoc);
        break;
      case VAULT_SUBCOLLECTIONS.attachments:
        attachments.push(normalized as unknown as VaultAttachmentDoc);
        break;
      case VAULT_SUBCOLLECTIONS.lifecycles:
        lifecycles.push(normalized as unknown as VaultLifecycleDoc);
        break;
      case VAULT_SUBCOLLECTIONS.claims:
        claims.push(normalized as unknown as VaultClaimDoc);
        break;
      case VAULT_SUBCOLLECTIONS.analyzedProducts:
        analyzedProducts.push(normalized as unknown as VaultAnalyzedProductDoc);
        break;
    }
  }

  return {
    snapshot: { profile, assets, attachments, lifecycles, claims, analyzedProducts },
    created,
  };
}

export interface SyncMutationInput {
  subcollection: 'profile' | VaultSubcollection;
  id: string;
  payload: Record<string, unknown>;
}

export async function applyVaultMutations(
  db: D1Database,
  uid: string,
  email: string,
  mutations: SyncMutationInput[]
): Promise<{ accepted: number; skippedStale: number }> {
  if (mutations.length === 0) return { accepted: 0, skippedStale: 0 };

  const { profile: currentProfile } = await getOrCreateProfileRow(db, uid, email);
  const existingRes = await db
    .prepare('SELECT collection, id, updated_at_ms, deleted_at_ms, version FROM vault_records WHERE uid = ?')
    .bind(uid)
    .all<{ collection: string; id: string; updated_at_ms: number; deleted_at_ms: number | null; version: number }>();

  const existingMeta = new Map<string, { updatedAtMs: number; version: number; deletedAtMs: number | null }>();
  for (const r of existingRes.results ?? []) {
    existingMeta.set(`${r.collection}:${r.id}`, {
      updatedAtMs: r.updated_at_ms,
      version: r.version,
      deletedAtMs: r.deleted_at_ms ?? null,
    });
  }

  const statements: D1PreparedStatement[] = [];
  let accepted = 0;
  let skippedStale = 0;

  for (const mut of mutations) {
    if (mut.subcollection === 'profile') {
      const p = mut.payload;
      const incomingMs = typeof p.updatedAtMs === 'number' && Number.isFinite(p.updatedAtMs) ? Math.floor(p.updatedAtMs) : Date.now();
      const incomingVer = typeof p.version === 'number' && Number.isFinite(p.version) ? Math.max(1, Math.floor(p.version)) : 1;
      const profileWins =
        incomingMs > currentProfile.updatedAtMs ||
        (incomingMs === currentProfile.updatedAtMs && incomingVer >= currentProfile.version);
      if (!profileWins) {
        skippedStale += 1;
        continue;
      }
      statements.push(
        db
          .prepare(
            `UPDATE users SET
              email = ?, name = ?, phone = ?, email_reminders = ?, push_reminders = ?,
              local_push_reminders = ?, default_remind_days_json = ?, timezone = ?,
              usage_profile_json = ?, updated_at_ms = ?, version = ?
            WHERE uid = ?`
          )
          .bind(
            typeof p.email === 'string' && p.email ? p.email : currentProfile.email,
            typeof p.name === 'string' ? p.name : currentProfile.name,
            typeof p.phone === 'string' ? p.phone : currentProfile.phone,
            typeof p.emailReminders === 'boolean' ? (p.emailReminders ? 1 : 0) : currentProfile.emailReminders ? 1 : 0,
            typeof p.pushReminders === 'boolean' ? (p.pushReminders ? 1 : 0) : currentProfile.pushReminders ? 1 : 0,
            typeof p.localPushReminders === 'boolean' ? (p.localPushReminders ? 1 : 0) : currentProfile.localPushReminders ? 1 : 0,
            Array.isArray(p.defaultRemindDays) ? JSON.stringify(p.defaultRemindDays) : JSON.stringify(currentProfile.defaultRemindDays),
            typeof p.timezone === 'string' && p.timezone ? p.timezone : currentProfile.timezone,
            p.usageProfile && typeof p.usageProfile === 'object'
              ? JSON.stringify(p.usageProfile)
              : JSON.stringify(currentProfile.usageProfile),
            incomingMs,
            incomingVer,
            uid
          )
      );
      accepted += 1;
      continue;
    }

    if (!isAllowedSubcollection(mut.subcollection)) continue;
    const recId = mut.id.trim();
    if (!recId || recId.length > 160) continue;

    const p = mut.payload as Partial<SyncMetadata> & Record<string, unknown>;
    const updatedAtMs = typeof p.updatedAtMs === 'number' && Number.isFinite(p.updatedAtMs) ? Math.max(0, Math.floor(p.updatedAtMs)) : Date.now();
    const version = typeof p.version === 'number' && Number.isFinite(p.version) ? Math.max(1, Math.floor(p.version)) : 1;
    const deletedAtMs = typeof p.deletedAtMs === 'number' && Number.isFinite(p.deletedAtMs) ? Math.floor(p.deletedAtMs) : null;

    const key = `${mut.subcollection}:${recId}`;
    const existing = existingMeta.get(key) ?? null;
    if (!incomingWins({ updatedAtMs, version, deletedAtMs }, existing)) {
      skippedStale += 1;
      continue;
    }

    const sanitizedPayload = {
      ...p,
      id: recId,
      uid,
      schemaVersion: VAULT_SCHEMA_VERSION,
      updatedAtMs,
      deletedAtMs,
      version,
    };

    statements.push(
      db
        .prepare(
          `INSERT INTO vault_records (uid, collection, id, schema_version, updated_at_ms, deleted_at_ms, version, payload_json)
           VALUES (?, ?, ?, 2, ?, ?, ?, ?)
           ON CONFLICT (uid, collection, id) DO UPDATE SET
             schema_version = excluded.schema_version,
             updated_at_ms = excluded.updated_at_ms,
             deleted_at_ms = excluded.deleted_at_ms,
             version = excluded.version,
             payload_json = excluded.payload_json`
        )
        .bind(uid, mut.subcollection, recId, updatedAtMs, deletedAtMs, version, JSON.stringify(sanitizedPayload))
    );
    existingMeta.set(key, { updatedAtMs, version, deletedAtMs });
    accepted += 1;
  }

  if (statements.length > 0) {
    // Keep D1 batches safely sized
    for (let i = 0; i < statements.length; i += 100) {
      await db.batch(statements.slice(i, i + 100));
    }
  }

  return { accepted, skippedStale };
}

export async function rotateUserInboundToken(
  db: D1Database,
  uid: string,
  email: string
): Promise<string> {
  const { profile } = await getOrCreateProfileRow(db, uid, email);
  const prevToken = profile.inboundEmailToken;
  const nowMs = Date.now();

  for (let attempt = 0; attempt < 3; attempt += 1) {
    const nextToken = generateInboundEmailToken();
    try {
      await db.batch([
        db.prepare('INSERT INTO inbound_tokens (token, uid, created_at_ms) VALUES (?, ?, ?)').bind(nextToken, uid, nowMs),
        db
          .prepare(
            `UPDATE users SET inbound_email_token = ?, last_verification_code = NULL, last_verification_at = NULL,
             updated_at_ms = ?, version = version + 1 WHERE uid = ?`
          )
          .bind(nextToken, nowMs, uid),
        db.prepare('DELETE FROM inbound_tokens WHERE token = ? AND uid = ?').bind(prevToken, uid),
      ]);
      return nextToken;
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      if (msg.includes('UNIQUE') || msg.includes('PRIMARY KEY')) continue;
      throw err;
    }
  }
  throw new Error('Could not rotate inbound email token. Please retry.');
}

export async function insertFeedback(
  db: D1Database,
  params: { uid: string; category: string; pagePath: string; message: string }
): Promise<string> {
  const allowed = new Set(['bug', 'idea', 'data_fix']);
  const category = allowed.has(params.category) ? params.category : 'bug';
  const id = `fb-${crypto.randomUUID()}`;
  await db
    .prepare('INSERT INTO feedback (id, uid, category, page_path, message, created_at_ms) VALUES (?, ?, ?, ?, ?, ?)')
    .bind(
      id,
      params.uid,
      category,
      params.pagePath.slice(0, 200),
      params.message.slice(0, 2000),
      Date.now()
    )
    .run();
  return id;
}

export async function deleteAllUserD1Data(db: D1Database, uid: string): Promise<void> {
  await db.batch([
    db.prepare('DELETE FROM vault_records WHERE uid = ?').bind(uid),
    db.prepare('DELETE FROM inbound_tokens WHERE uid = ?').bind(uid),
    db.prepare('DELETE FROM ingest_events WHERE uid = ?').bind(uid),
    db.prepare('DELETE FROM feedback WHERE uid = ?').bind(uid),
    db.prepare('DELETE FROM reminder_dispatches WHERE uid = ?').bind(uid),
    db.prepare('DELETE FROM users WHERE uid = ?').bind(uid),
  ]);
}
