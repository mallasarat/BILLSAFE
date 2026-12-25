import { AuthError, verifyFirebaseIdToken } from './auth.js';
import { runDailyReminderSweep } from './cron.js';
import {
  applyVaultMutations,
  deleteAllUserD1Data,
  fetchUserVault,
  insertFeedback,
  rotateUserInboundToken,
  type SyncMutationInput,
} from './db.js';
import { handleEmailIngestRoute } from './emailIngest.js';
import {
  PayloadTooLargeError,
  buildCorsHeaders,
  errorResponse,
  extractBearerToken,
  jsonResponse,
  logEvent,
  readBoundedText,
} from './http.js';
import {
  DEFAULT_MAX_UPLOAD_BYTES,
  deleteAllUserFiles,
  isAuthorizedR2Key,
  putUserFile,
} from './storage.js';
import type { ApiEnv, VerifiedAuthUser } from './types.js';

const RECENT_AUTH_WINDOW_SEC = 5 * 60;
const MAX_JSON_BODY_BYTES = 2 * 1024 * 1024; // 2 MiB for batched sync mutations

async function requireAuth(request: Request, env: ApiEnv): Promise<VerifiedAuthUser> {
  const token = extractBearerToken(request);
  if (!token) {
    throw new AuthError('Missing Bearer Firebase ID token.');
  }
  const projectId = env.FIREBASE_PROJECT_ID ?? '';
  return verifyFirebaseIdToken(token, { projectId });
}

export default {
  async fetch(request: Request, env: ApiEnv, _ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);

    // Non-API routes pass straight through to static assets (SPA fallback handled at edge)
    if (!url.pathname.startsWith('/api/')) {
      if (env.ASSETS) {
        return env.ASSETS.fetch(request);
      }
      return new Response('Not found', { status: 404 });
    }

    const cors = buildCorsHeaders(request, env.ALLOWED_ORIGINS);

    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: cors });
    }

    // Internal HMAC-authenticated email ingest receiver (called via Service Binding or webhook)
    if (url.pathname === '/api/internal/email-ingest' && request.method === 'POST') {
      return handleEmailIngestRoute(request, env);
    }

    // Public health check
    if (url.pathname === '/api/health' && request.method === 'GET') {
      return jsonResponse(
        {
          ok: true,
          runtime: 'cloudflare-workers',
          auth: 'firebase-auth',
          storage: {
            d1Bound: Boolean(env.BILLSAFE_DB),
            r2Bound: Boolean(env.BILLSAFE_FILES),
          },
        },
        200,
        cors
      );
    }

    // All remaining /api/* endpoints require a valid Firebase Auth ID token
    let user: VerifiedAuthUser;
    try {
      user = await requireAuth(request, env);
    } catch (err) {
      const msg = err instanceof AuthError ? err.message : 'Unauthorized';
      logEvent('warn', 'api_auth_rejected', { path: url.pathname });
      return errorResponse(msg, 401, cors, 'auth/unauthorized');
    }

    if (!env.BILLSAFE_DB) {
      return errorResponse('Cloudflare D1 database is not bound yet.', 503, cors, 'db/unavailable');
    }

    try {
      // GET /api/vault — fetch (or initialize) user's canonical v2 vault
      if (url.pathname === '/api/vault' && request.method === 'GET') {
        const result = await fetchUserVault(env.BILLSAFE_DB, user.uid, user.email);
        return jsonResponse(result, 200, cors);
      }

      // POST /api/vault/sync — apply owner-checked LWW + tombstone batch mutations
      if (url.pathname === '/api/vault/sync' && request.method === 'POST') {
        const raw = await readBoundedText(request, MAX_JSON_BODY_BYTES);
        const body = JSON.parse(raw) as { mutations?: unknown };
        if (!Array.isArray(body.mutations)) {
          return errorResponse('Expected `{ mutations: [...] }`.', 400, cors);
        }
        const mutations: SyncMutationInput[] = [];
        for (const item of body.mutations) {
          if (!item || typeof item !== 'object') continue;
          const m = item as Record<string, unknown>;
          if (typeof m.subcollection !== 'string' || typeof m.id !== 'string' || !m.payload || typeof m.payload !== 'object') {
            continue;
          }
          mutations.push({
            subcollection: m.subcollection as SyncMutationInput['subcollection'],
            id: m.id,
            payload: m.payload as Record<string, unknown>,
          });
        }
        const result = await applyVaultMutations(env.BILLSAFE_DB, user.uid, user.email, mutations);
        return jsonResponse(result, 200, cors);
      }

      // POST /api/inbound-token/rotate — transactional unique token allocation in D1
      if (url.pathname === '/api/inbound-token/rotate' && request.method === 'POST') {
        const token = await rotateUserInboundToken(env.BILLSAFE_DB, user.uid, user.email);
        return jsonResponse({ token, serverEnforced: true }, 200, cors);
      }

      // POST /api/feedback — save user feedback in D1
      if (url.pathname === '/api/feedback' && request.method === 'POST') {
        const raw = await readBoundedText(request, 16 * 1024);
        const body = JSON.parse(raw) as { category?: string; pagePath?: string; message?: string };
        const message = typeof body.message === 'string' ? body.message.trim() : '';
        if (message.length < 3) {
          return errorResponse('Feedback message must be at least 3 characters.', 400, cors);
        }
        const id = await insertFeedback(env.BILLSAFE_DB, {
          uid: user.uid,
          category: typeof body.category === 'string' ? body.category : 'bug',
          pagePath: typeof body.pagePath === 'string' ? body.pagePath : '/',
          message,
        });
        return jsonResponse({ id, ok: true }, 201, cors);
      }

      // PUT /api/files — upload attachment directly to R2 under billsafe-vault/{uid}/...
      if (url.pathname === '/api/files' && request.method === 'PUT') {
        if (!env.BILLSAFE_FILES) {
          return errorResponse('Cloudflare R2 bucket is not bound yet.', 503, cors, 'storage/unavailable');
        }
        const assetId = url.searchParams.get('assetId') ?? request.headers.get('x-billsafe-asset-id') ?? '';
        const attachmentId = url.searchParams.get('attachmentId') ?? request.headers.get('x-billsafe-attachment-id') ?? '';
        const fileName = url.searchParams.get('fileName') ?? request.headers.get('x-billsafe-filename') ?? 'bill.bin';
        if (!assetId || !attachmentId) {
          return errorResponse('Missing assetId or attachmentId.', 400, cors);
        }
        const maxBytes = Number(env.MAX_UPLOAD_BYTES ?? String(DEFAULT_MAX_UPLOAD_BYTES));
        const contentLength = Number(request.headers.get('content-length') ?? '0');
        if (contentLength > maxBytes) {
          return errorResponse(`File exceeds ${Math.round(maxBytes / (1024 * 1024))} MB limit.`, 413, cors);
        }
        const buf = await request.arrayBuffer();
        const uploaded = await putUserFile(env.BILLSAFE_FILES, {
          uid: user.uid,
          assetId,
          attachmentId,
          fileName,
          mimeType: request.headers.get('content-type') ?? 'application/octet-stream',
          body: buf,
          sizeBytes: buf.byteLength,
          maxBytes,
        });
        return jsonResponse(uploaded, 200, cors);
      }

      // GET / DELETE /api/files/{key...} — owner-checked R2 download / delete
      if (url.pathname.startsWith('/api/files/')) {
        if (!env.BILLSAFE_FILES) {
          return errorResponse('Cloudflare R2 bucket is not bound yet.', 503, cors, 'storage/unavailable');
        }
        const key = decodeURIComponent(url.pathname.slice('/api/files/'.length));
        if (!isAuthorizedR2Key(user.uid, key)) {
          return errorResponse('Forbidden file path.', 403, cors);
        }
        if (request.method === 'GET') {
          const obj = await env.BILLSAFE_FILES.get(key);
          if (!obj) {
            return errorResponse('File not found.', 404, cors);
          }
          const headers = new Headers(cors);
          obj.writeHttpMetadata(headers);
          headers.set('ETag', obj.httpEtag);
          if (!headers.get('Content-Disposition')) {
            headers.set('Content-Disposition', 'attachment');
          }
          headers.set('Cache-Control', 'private, max-age=3600');
          return new Response(obj.body, { status: 200, headers });
        }
        if (request.method === 'DELETE') {
          await env.BILLSAFE_FILES.delete(key);
          return jsonResponse({ deleted: true }, 200, cors);
        }
      }

      // DELETE /api/account — verify recent Firebase Auth login, then wipe all D1 + R2 user data
      if (url.pathname === '/api/account' && request.method === 'DELETE') {
        const nowSec = Math.floor(Date.now() / 1000);
        if (nowSec - user.authTimeSec > RECENT_AUTH_WINDOW_SEC) {
          return errorResponse(
            'Please re-authenticate before deleting your account.',
            403,
            cors,
            'billsafe/reauth-required'
          );
        }
        let deletedFiles = 0;
        if (env.BILLSAFE_FILES) {
          deletedFiles = await deleteAllUserFiles(env.BILLSAFE_FILES, user.uid);
        }
        await deleteAllUserD1Data(env.BILLSAFE_DB, user.uid);
        logEvent('info', 'account_data_deleted', { deletedFiles });
        return jsonResponse({ deleted: true, deletedFiles }, 200, cors);
      }

      return errorResponse('API endpoint not found.', 404, cors);
    } catch (err) {
      if (err instanceof PayloadTooLargeError) {
        return errorResponse(err.message, 413, cors);
      }
      if (err instanceof SyntaxError) {
        return errorResponse('Invalid JSON request body.', 400, cors);
      }
      const message = err instanceof Error ? err.message : 'Internal server error';
      logEvent('error', 'api_request_failed', { path: url.pathname, method: request.method, reason: message.slice(0, 200) });
      return errorResponse('Request failed on server.', 500, cors);
    }
  },

  async scheduled(_controller: ScheduledController, env: ApiEnv, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil(runDailyReminderSweep(env));
  },
} satisfies ExportedHandler<ApiEnv>;
