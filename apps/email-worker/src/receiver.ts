import {
  processInboundEmailEvent,
  verifyIngestRequest,
  type InboundWebhookEvent,
  type StoredIngestDeps,
} from '@billsafe/core';

export interface ReceiverEnv {
  INGEST_WEBHOOK_SECRET: string;
}

/**
 * Portable HTTP receiver handler for `apps/email-worker`.
 * BillSafe mounts the equivalent Cloudflare D1 + R2 handler at `apps/api-worker/src/emailIngest.ts`
 * (connected directly via Cloudflare Service Binding `API_WORKER`).
 *
 * Deployment requires configuring `INGEST_WEBHOOK_SECRET` on both Workers.
 */
export async function handleIngestHttpRequest(
  request: Request,
  env: ReceiverEnv,
  deps: StoredIngestDeps
): Promise<Response> {
  if (request.method !== 'POST') {
    return new Response(JSON.stringify({ error: 'Method not allowed' }), {
      status: 405,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  const rawBody = await request.text();
  const verification = await verifyIngestRequest({
    authorizationHeader: request.headers.get('authorization'),
    signatureHeader: request.headers.get('x-billsafe-signature'),
    timestampHeader: request.headers.get('x-billsafe-timestamp'),
    rawBody,
    secret: env.INGEST_WEBHOOK_SECRET ?? '',
  });

  if (!verification.ok) {
    return new Response(JSON.stringify({ error: verification.reason ?? 'Unauthorized' }), {
      status: 401,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  let payload: InboundWebhookEvent;
  try {
    payload = JSON.parse(rawBody) as InboundWebhookEvent;
  } catch {
    return new Response(JSON.stringify({ error: 'Invalid JSON body' }), {
      status: 400,
      headers: { 'Content-Type': 'application/json' },
    });
  }

  const result = await processInboundEmailEvent(payload, deps);
  return new Response(JSON.stringify(result.body), {
    status: result.statusCode,
    headers: {
      'Content-Type': 'application/json',
      ...(result.retryable ? { 'Retry-After': '60' } : {}),
    },
  });
}
