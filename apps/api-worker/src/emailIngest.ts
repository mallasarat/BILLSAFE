import {
  VAULT_SCHEMA_VERSION,
  VAULT_SUBCOLLECTIONS,
  processInboundEmailEvent,
  verifyIngestRequest,
  type InboundWebhookEvent,
  type StoredIngestDeps,
} from '@billsafe/core';
import { errorResponse, jsonResponse, logEvent, readBoundedText } from './http.js';
import { ALLOWED_MIME_TYPES, DEFAULT_MAX_UPLOAD_BYTES, sanitizeStorageFileName } from './storage.js';
import type { ApiEnv } from './types.js';

function base64ToUint8Array(b64: string): Uint8Array {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function createD1R2IngestDeps(db: D1Database, bucket: R2Bucket | undefined): StoredIngestDeps {
  return {
    async lookupUserByToken(token: string): Promise<string | null> {
      const row = await db
        .prepare('SELECT uid FROM inbound_tokens WHERE token = ?')
        .bind(token)
        .first<{ uid: string }>();
      if (row?.uid) return row.uid;
      const userRow = await db
        .prepare('SELECT uid FROM users WHERE inbound_email_token = ?')
        .bind(token)
        .first<{ uid: string }>();
      return userRow?.uid ?? null;
    },

    async saveGmailVerification(uid: string, code: string, atIso: string): Promise<void> {
      await db
        .prepare(
          'UPDATE users SET last_verification_code = ?, last_verification_at = ?, updated_at_ms = ?, version = version + 1 WHERE uid = ?'
        )
        .bind(code, atIso, Date.now(), uid)
        .run();
    },

    async hasProcessedEvent(uid: string, eventKey: string): Promise<boolean> {
      const row = await db
        .prepare('SELECT event_id FROM ingest_events WHERE event_id = ? AND uid = ?')
        .bind(eventKey, uid)
        .first<{ event_id: string }>();
      return Boolean(row);
    },

    async findDuplicateAssetId(
      uid: string,
      keys: { duplicateKey: string | null; fileSha256: string | null }
    ): Promise<string | null> {
      if (keys.duplicateKey) {
        const rows = await db
          .prepare(
            'SELECT id, payload_json FROM vault_records WHERE uid = ? AND collection = ? AND deleted_at_ms IS NULL'
          )
          .bind(uid, VAULT_SUBCOLLECTIONS.assets)
          .all<{ id: string; payload_json: string }>();

        for (const row of rows.results ?? []) {
          try {
            const parsed = JSON.parse(row.payload_json) as { duplicateKey?: string | null };
            if (parsed.duplicateKey && parsed.duplicateKey === keys.duplicateKey) {
              return row.id;
            }
          } catch {
            // skip unreadable row
          }
        }
      }
      if (keys.fileSha256) {
        const attRows = await db
          .prepare(
            'SELECT payload_json FROM vault_records WHERE uid = ? AND collection = ? AND deleted_at_ms IS NULL'
          )
          .bind(uid, VAULT_SUBCOLLECTIONS.attachments)
          .all<{ payload_json: string }>();
        for (const row of attRows.results ?? []) {
          try {
            const parsed = JSON.parse(row.payload_json) as { fileSha256?: string | null; assetId?: string };
            if (parsed.fileSha256 && parsed.fileSha256 === keys.fileSha256 && parsed.assetId) {
              return parsed.assetId;
            }
          } catch {
            // skip unreadable row
          }
        }
      }
      return null;
    },

    async storeAttachmentBytes(params): Promise<void> {
      if (!bucket) {
        throw new Error('R2 bucket binding BILLSAFE_FILES is not configured.');
      }
      const mime = params.mimeType.split(';')[0]?.trim().toLowerCase() ?? '';
      if (!ALLOWED_MIME_TYPES.has(mime)) {
        throw new Error(`Unsupported attachment MIME type: ${mime}`);
      }
      if (params.sizeBytes <= 0 || params.sizeBytes > DEFAULT_MAX_UPLOAD_BYTES) {
        throw new Error('Attachment size exceeds 10 MiB limit.');
      }
      const bytes = base64ToUint8Array(params.base64);
      const fileName = sanitizeStorageFileName(params.storagePath.split('/').pop() ?? 'invoice.bin');
      await bucket.put(params.storagePath, bytes, {
        httpMetadata: {
          contentType: mime,
          contentDisposition: `attachment; filename="${fileName}"`,
        },
      });
    },

    async saveIngestedRecords(params): Promise<void> {
      const nowMs = Date.now();
      const assetId = String(params.asset.id ?? '');
      const stmts: D1PreparedStatement[] = [
        db
          .prepare(
            `INSERT INTO vault_records (uid, collection, id, schema_version, updated_at_ms, deleted_at_ms, version, payload_json)
             VALUES (?, ?, ?, ?, ?, NULL, 1, ?)
             ON CONFLICT (uid, collection, id) DO NOTHING`
          )
          .bind(
            params.uid,
            VAULT_SUBCOLLECTIONS.assets,
            assetId,
            VAULT_SCHEMA_VERSION,
            nowMs,
            JSON.stringify({ ...params.asset, uid: params.uid, updatedAtMs: nowMs, deletedAtMs: null, version: 1 })
          ),
        db
          .prepare(
            'INSERT OR REPLACE INTO ingest_events (event_id, uid, event_type, status, created_at_ms) VALUES (?, ?, ?, ?, ?)'
          )
          .bind(params.eventKey, params.uid, 'inbound_email', 'saved', nowMs),
      ];

      if (params.attachment) {
        stmts.push(
          db
            .prepare(
              `INSERT INTO vault_records (uid, collection, id, schema_version, updated_at_ms, deleted_at_ms, version, payload_json)
               VALUES (?, ?, ?, ?, ?, NULL, 1, ?)
               ON CONFLICT (uid, collection, id) DO NOTHING`
            )
            .bind(
              params.uid,
              VAULT_SUBCOLLECTIONS.attachments,
              String(params.attachment.id ?? ''),
              VAULT_SCHEMA_VERSION,
              nowMs,
              JSON.stringify({ ...params.attachment, uid: params.uid, updatedAtMs: nowMs, deletedAtMs: null, version: 1 })
            )
        );
      }

      for (const lc of params.lifecycles) {
        stmts.push(
          db
            .prepare(
              `INSERT INTO vault_records (uid, collection, id, schema_version, updated_at_ms, deleted_at_ms, version, payload_json)
               VALUES (?, ?, ?, ?, ?, NULL, 1, ?)
               ON CONFLICT (uid, collection, id) DO NOTHING`
            )
            .bind(
              params.uid,
              VAULT_SUBCOLLECTIONS.lifecycles,
              String(lc.id ?? ''),
              VAULT_SCHEMA_VERSION,
              nowMs,
              JSON.stringify({ ...lc, uid: params.uid, updatedAtMs: nowMs, deletedAtMs: null, version: 1 })
            )
        );
      }

      await db.batch(stmts);
    },
  };
}

export async function handleEmailIngestRoute(request: Request, env: ApiEnv): Promise<Response> {
  if (!env.BILLSAFE_DB) {
    return errorResponse('D1 database binding BILLSAFE_DB is not configured.', 503);
  }
  const secret = env.INGEST_WEBHOOK_SECRET ?? '';
  let rawBody: string;
  try {
    // Cap at 16 MiB to cover base64-encoded 10 MiB PDFs + metadata
    rawBody = await readBoundedText(request, 16 * 1024 * 1024);
  } catch {
    return errorResponse('Payload too large.', 413);
  }

  const verification = await verifyIngestRequest({
    authorizationHeader: request.headers.get('authorization'),
    signatureHeader: request.headers.get('x-billsafe-signature'),
    timestampHeader: request.headers.get('x-billsafe-timestamp'),
    rawBody,
    secret,
  });
  if (!verification.ok) {
    return errorResponse(verification.reason ?? 'Unauthorized', 401);
  }

  let payload: InboundWebhookEvent;
  try {
    payload = JSON.parse(rawBody) as InboundWebhookEvent;
  } catch {
    return errorResponse('Invalid JSON payload.', 400);
  }

  const deps = createD1R2IngestDeps(env.BILLSAFE_DB, env.BILLSAFE_FILES);
  const result = await processInboundEmailEvent(payload, deps);
  logEvent('info', 'email_ingest_processed', { statusCode: result.statusCode, type: payload.type });
  return jsonResponse(result.body, result.statusCode);
}
