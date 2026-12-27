import { addDays, computeWarrantyExpiry, getExtendedWarrantyCutoffRule, getTodayIstIso } from './dates.js';
import { ASSET_BENCHMARKS, type AssetCategory } from './lifespan.js';
import { buildDuplicateInvoiceKey } from './claimReadiness.js';

export const ALLOWED_INBOUND_MIME = new Set([
  'application/pdf',
  'image/webp',
  'image/jpeg',
  'image/png',
]);

export const MAX_INBOUND_ATTACHMENT_BYTES = 10 * 1024 * 1024; // 10 MiB

export interface InboundAttachmentPayload {
  mime_type: string;
  ext: string;
  size_bytes: number;
  file_sha256: string;
  extracted_text?: string;
  content_base64: string;
}

export interface InboundLifecyclePayload {
  kind: 'warranty' | 'extended_warranty_cutoff' | 'maintenance' | 'consumable' | 'insurance';
  title: string;
  due_date: string;
  remind_days?: number[];
}

export interface InboundAssetPayload {
  name: string;
  brand?: string | null;
  category?: string;
  seller_name?: string | null;
  invoice_number?: string | null;
  duplicate_key?: string | null;
  gstin?: string | null;
  gstin_valid?: boolean;
  purchase_date?: string | null;
  amount_paise?: number;
  warranty_months?: number;
  warranty_expires_on?: string | null;
  expected_lifespan_months?: number;
  serial_number?: string | null;
  ingest_source?: string;
}

export type InboundWebhookEvent =
  | {
      type: 'gmail_verification';
      event_id?: string;
      inbound_email_token: string;
      last_verification_code: string;
      last_verification_at?: string;
    }
  | {
      type: 'invoice_ingested';
      event_id?: string;
      source_message_id?: string | null;
      received_at_iso?: string;
      inbound_email_token: string;
      asset: InboundAssetPayload;
      attachment?: InboundAttachmentPayload | null;
      lifecycles?: InboundLifecyclePayload[];
    };

export interface VerifyRequestInput {
  authorizationHeader: string | null;
  signatureHeader: string | null;
  timestampHeader: string | null;
  rawBody: string;
  secret: string;
  nowMs?: number;
  maxSkewMs?: number;
}

export interface VerifyRequestResult {
  ok: boolean;
  reason?: string;
}

/** Constant-time string comparison to avoid timing side-channels. */
export function timingSafeEqualStr(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

/** Computes lowercase hex HMAC-SHA256 using Web Crypto (works in Node 20+, Cloudflare Workers, browsers). */
export async function computeHmacSha256Hex(secret: string, message: string): Promise<string> {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    'raw',
    enc.encode(secret),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', key, enc.encode(message));
  return [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/**
 * Verifies inbound webhook requests from the Cloudflare email worker.
 * Accepts either valid HMAC-SHA256 (`X-BillSafe-Signature` + `X-BillSafe-Timestamp`)
 * or constant-time `Authorization: Bearer <secret>`.
 * Requires secret to be configured (fails closed).
 */
export async function verifyIngestRequest(input: VerifyRequestInput): Promise<VerifyRequestResult> {
  const secret = input.secret.trim();
  if (!secret || secret.length < 16) {
    return { ok: false, reason: 'Webhook secret not configured securely on server.' };
  }

  const nowMs = input.nowMs ?? Date.now();
  const maxSkewMs = input.maxSkewMs ?? 5 * 60 * 1000;

  if (input.signatureHeader && input.timestampHeader) {
    const ts = Number(input.timestampHeader);
    if (!Number.isFinite(ts) || Math.abs(nowMs - ts) > maxSkewMs) {
      return { ok: false, reason: 'Webhook timestamp expired or invalid.' };
    }
    const expected = await computeHmacSha256Hex(secret, `${input.timestampHeader}.${input.rawBody}`);
    const received = input.signatureHeader.replace(/^sha256=/i, '').trim().toLowerCase();
    if (!timingSafeEqualStr(expected, received)) {
      return { ok: false, reason: 'Invalid HMAC signature.' };
    }
    return { ok: true };
  }

  if (input.authorizationHeader) {
    const match = /^Bearer\s+(.+)$/i.exec(input.authorizationHeader.trim());
    if (match?.[1] && timingSafeEqualStr(secret, match[1].trim())) {
      return { ok: true };
    }
    return { ok: false, reason: 'Invalid Bearer token.' };
  }

  return { ok: false, reason: 'Missing authentication headers.' };
}

export function isValidInboundToken(token: string): boolean {
  const clean = token.trim().toLowerCase();
  return /^bs-[0-9a-f]{32}$/.test(clean) || /^[a-z0-9][a-z0-9._-]{4,64}$/.test(clean);
}

export function buildStorageAttachmentPath(
  uid: string,
  assetId: string,
  attachmentId: string,
  ext: string
): string {
  const safeExt = ext.toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 8) || 'bin';
  return `billsafe-vault/${uid}/${assetId}/${attachmentId}-inbound.${safeExt}`;
}

export function computeInboundEventKey(event: InboundWebhookEvent): string {
  if (event.event_id && event.event_id.trim().length > 0) {
    return `evt:${event.event_id.trim().slice(0, 128)}`;
  }
  if (event.type === 'gmail_verification') {
    return `gmail:${event.inbound_email_token}:${event.last_verification_code.slice(0, 64)}`;
  }
  if (event.source_message_id && event.source_message_id.trim().length > 0) {
    return `msg:${event.source_message_id.trim().slice(0, 128)}`;
  }
  if (event.attachment?.file_sha256) {
    return `sha:${event.attachment.file_sha256}`;
  }
  return `dup:${event.asset.duplicate_key ?? event.asset.name}:${event.asset.purchase_date ?? ''}`;
}

export interface StoredIngestDeps {
  lookupUserByToken: (token: string) => Promise<string | null>;
  saveGmailVerification: (uid: string, code: string, atIso: string) => Promise<void>;
  hasProcessedEvent: (uid: string, eventKey: string) => Promise<boolean>;
  findDuplicateAssetId: (
    uid: string,
    keys: { duplicateKey: string | null; fileSha256: string | null }
  ) => Promise<string | null>;
  storeAttachmentBytes: (params: {
    storagePath: string;
    mimeType: string;
    base64: string;
    sizeBytes: number;
  }) => Promise<void>;
  saveIngestedRecords: (params: {
    uid: string;
    eventKey: string;
    asset: Record<string, unknown>;
    attachment: Record<string, unknown> | null;
    lifecycles: Array<Record<string, unknown>>;
  }) => Promise<void>;
  nowMs?: () => number;
  createId?: (prefix: string) => string;
}

export interface ProcessIngestResponse {
  statusCode: number;
  retryable: boolean;
  body: Record<string, unknown>;
}

function defaultId(prefix: string): string {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  const hex = [...bytes].map((b) => b.toString(16).padStart(2, '0')).join('');
  return `${prefix}_${hex}`;
}

export function decodeBase64Size(base64: string): number {
  const clean = base64.replace(/\s+/g, '');
  const padding = clean.endsWith('==') ? 2 : clean.endsWith('=') ? 1 : 0;
  return Math.max(0, Math.floor((clean.length * 3) / 4) - padding);
}

/**
 * Pure, vendor-neutral inbound email receiver handler.
 * Enforces token mapping, idempotent deduplication, attachment allowlist & size cap,
 * and returns 503 (retryable) on transient storage/DB failures so mail is never dropped silently.
 */
export async function processInboundEmailEvent(
  event: InboundWebhookEvent,
  deps: StoredIngestDeps
): Promise<ProcessIngestResponse> {
  if (!event || typeof event !== 'object' || !('type' in event) || !('inbound_email_token' in event)) {
    return { statusCode: 400, retryable: false, body: { error: 'Invalid payload shape.' } };
  }

  const token = String(event.inbound_email_token ?? '').trim().toLowerCase();
  if (!isValidInboundToken(token)) {
    return { statusCode: 400, retryable: false, body: { error: 'Invalid inbound token format.' } };
  }

  // Validate attachment before hitting storage/DB
  if (event.type === 'invoice_ingested' && event.attachment) {
    const mime = event.attachment.mime_type.toLowerCase();
    if (!ALLOWED_INBOUND_MIME.has(mime)) {
      return {
        statusCode: 415,
        retryable: false,
        body: { error: `Unsupported attachment MIME type: ${mime}` },
      };
    }
    const estBytes = decodeBase64Size(event.attachment.content_base64 ?? '');
    if (estBytes <= 0 || estBytes > MAX_INBOUND_ATTACHMENT_BYTES || event.attachment.size_bytes > MAX_INBOUND_ATTACHMENT_BYTES) {
      return {
        statusCode: 413,
        retryable: false,
        body: { error: 'Attachment exceeds 10 MiB limit or is empty.' },
      };
    }
  }

  let uid: string | null;
  try {
    uid = await deps.lookupUserByToken(token);
  } catch (err) {
    return {
      statusCode: 503,
      retryable: true,
      body: { error: 'Temporary error resolving inbound token.', detail: err instanceof Error ? err.message : 'unknown' },
    };
  }
  if (!uid) {
    return { statusCode: 404, retryable: false, body: { error: 'Unknown inbound email token.' } };
  }

  const nowMs = deps.nowMs?.() ?? Date.now();
  const nowIso = new Date(nowMs).toISOString();
  const makeId = deps.createId ?? defaultId;

  if (event.type === 'gmail_verification') {
    const code = String(event.last_verification_code ?? '').trim().slice(0, 300);
    if (!code) {
      return { statusCode: 400, retryable: false, body: { error: 'Missing verification code.' } };
    }
    try {
      await deps.saveGmailVerification(uid, code, event.last_verification_at ?? nowIso);
      return { statusCode: 200, retryable: false, body: { status: 'verification_saved', uid } };
    } catch (err) {
      return {
        statusCode: 503,
        retryable: true,
        body: { error: 'Temporary error saving verification code.', detail: err instanceof Error ? err.message : 'unknown' },
      };
    }
  }

  const eventKey = computeInboundEventKey(event);
  const category = (event.asset.category && event.asset.category in ASSET_BENCHMARKS
    ? event.asset.category
    : 'other') as AssetCategory;
  const benchmark = ASSET_BENCHMARKS[category];
  const purchaseDate = event.asset.purchase_date ?? getTodayIstIso(new Date(nowMs));
  const duplicateKey =
    event.asset.duplicate_key ??
    buildDuplicateInvoiceKey({
      sellerName: event.asset.seller_name ?? null,
      invoiceNumber: event.asset.invoice_number ?? null,
      purchaseDate,
    });
  const fileSha256 = event.attachment?.file_sha256 ?? null;

  try {
    if (await deps.hasProcessedEvent(uid, eventKey)) {
      return { statusCode: 200, retryable: false, body: { status: 'duplicate', reason: 'event_already_processed', eventKey } };
    }
    const existingAssetId = await deps.findDuplicateAssetId(uid, { duplicateKey, fileSha256 });
    if (existingAssetId) {
      return { statusCode: 200, retryable: false, body: { status: 'duplicate', reason: 'asset_exists', existingAssetId } };
    }

    const assetId = makeId('ast');
    const warrantyMonths = Math.max(0, Math.round(event.asset.warranty_months ?? benchmark.defaultWarrantyMonths));
    const warrantyExpiresOn = event.asset.warranty_expires_on ?? computeWarrantyExpiry(purchaseDate, warrantyMonths);

    let attachmentDoc: Record<string, unknown> | null = null;
    if (event.attachment) {
      const attId = makeId('att');
      const mime = event.attachment.mime_type.toLowerCase();
      const storagePath = buildStorageAttachmentPath(uid, assetId, attId, event.attachment.ext || 'bin');
      await deps.storeAttachmentBytes({
        storagePath,
        mimeType: mime,
        base64: event.attachment.content_base64,
        sizeBytes: event.attachment.size_bytes,
      });
      attachmentDoc = {
        id: attId,
        uid,
        schemaVersion: 2,
        updatedAtMs: nowMs,
        deletedAtMs: null,
        version: 1,
        assetId,
        fileName: `inbound-${attId}.${event.attachment.ext || 'bin'}`,
        mimeType: mime,
        sizeBytes: event.attachment.size_bytes,
        storagePath,
        fileSha256,
        kind: 'invoice',
        createdAtIso: nowIso,
      };
    }

    const assetDoc: Record<string, unknown> = {
      id: assetId,
      uid,
      schemaVersion: 2,
      updatedAtMs: nowMs,
      deletedAtMs: null,
      version: 1,
      name: (event.asset.name || `${event.asset.brand ?? 'Purchase'} ${benchmark.label}`).trim().slice(0, 140),
      brand: event.asset.brand ?? null,
      category,
      sellerName: event.asset.seller_name ?? null,
      invoiceNumber: event.asset.invoice_number ?? null,
      duplicateKey,
      gstin: event.asset.gstin ?? null,
      gstinValid: Boolean(event.asset.gstin_valid),
      purchaseDate,
      amountPaise: Math.max(0, Math.round(event.asset.amount_paise ?? 0)),
      warrantyMonths,
      warrantyExpiresOn,
      expectedLifespanMonths: event.asset.expected_lifespan_months ?? benchmark.expectedLifespanMonths,
      serialNumber: event.asset.serial_number ?? null,
      ingestSource: 'email',
      notes: 'Imported automatically via BillSafe forwarding inbox.',
      createdAtIso: nowIso,
      lastLifecycleAlertPercent: 0,
    };

    const cutoffRule = getExtendedWarrantyCutoffRule({
      category: typeof assetDoc.category === 'string' ? assetDoc.category : event.asset.category ?? null,
      brand: typeof assetDoc.brand === 'string' ? assetDoc.brand : event.asset.brand ?? null,
      warrantyMonths,
    });
    const cutoffDate = cutoffRule ? addDays(purchaseDate, cutoffRule.days) : null;
    const lifecycleInputs: InboundLifecyclePayload[] =
      event.lifecycles && event.lifecycles.length > 0
        ? event.lifecycles
        : [
            ...(warrantyExpiresOn
              ? [{ kind: 'warranty' as const, title: `${assetDoc.name} warranty ends`, due_date: warrantyExpiresOn, remind_days: [30, 7, 1] }]
              : []),
            ...(cutoffRule && cutoffDate
              ? [
                  {
                    kind: 'extended_warranty_cutoff' as const,
                    title: `${cutoffRule.label} — ${assetDoc.name}`,
                    due_date: cutoffDate,
                    remind_days: [30, 7, 1],
                  },
                ]
              : []),
          ];

    const lifecycleDocs = lifecycleInputs
      .filter((lc) => typeof lc.due_date === 'string' && lc.due_date.length >= 10)
      .map((lc) => ({
        id: makeId('lc'),
        uid,
        schemaVersion: 2,
        updatedAtMs: nowMs,
        deletedAtMs: null,
        version: 1,
        assetId,
        kind: lc.kind,
        title: lc.title.slice(0, 160),
        dueDate: lc.due_date,
        repeatIntervalDays: null,
        lastCompletedAtIso: null,
        remindDays: Array.isArray(lc.remind_days) && lc.remind_days.length > 0 ? lc.remind_days : [30, 7, 1],
        doneAtIso: null,
        lastNotifiedDate: null,
      }));

    await deps.saveIngestedRecords({
      uid,
      eventKey,
      asset: assetDoc,
      attachment: attachmentDoc,
      lifecycles: lifecycleDocs,
    });

    return {
      statusCode: 201,
      retryable: false,
      body: {
        status: 'ingested',
        uid,
        assetId,
        eventKey,
        attachmentStored: Boolean(attachmentDoc),
        lifecycleCount: lifecycleDocs.length,
      },
    };
  } catch (err) {
    // Return 503 without marking eventKey processed so Cloudflare/sender retries cleanly.
    return {
      statusCode: 503,
      retryable: true,
      body: {
        error: 'Temporary ingest failure — retry scheduled.',
        detail: err instanceof Error ? err.message : 'unknown',
      },
    };
  }
}
