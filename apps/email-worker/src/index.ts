import PostalMime from 'postal-mime';
import {
  ASSET_BENCHMARKS,
  addDays,
  buildDuplicateInvoiceKey,
  computeHmacSha256Hex,
  computeWarrantyExpiry,
  getTodayIstIso,
  parseIndianInvoiceText,
} from '@billsafe/core';

export interface Env {
  /** Preferred: Cloudflare Service Binding to the `billsafe` API Worker (zero public hop). */
  API_WORKER?: Fetcher;
  INGEST_WEBHOOK_URL?: string;
  INGEST_WEBHOOK_SECRET?: string;
  INBOUND_DOMAIN?: string;
  MAX_ATTACHMENT_BYTES?: string;
  MAX_RAW_EMAIL_BYTES?: string;
  MAX_WEBHOOK_ATTEMPTS?: string;
}

const DEFAULT_MAX_RAW_EMAIL_BYTES = 15 * 1024 * 1024;
const DEFAULT_MAX_ATTACHMENT_BYTES = 10 * 1024 * 1024;
const BASE64_CHUNK_BYTES = 0x4000;

function logEvent(
  level: 'info' | 'warn' | 'error',
  event: string,
  meta: Record<string, string | number | boolean | null> = {}
): void {
  const payload = JSON.stringify({
    level,
    event,
    ts: new Date().toISOString(),
    ...meta,
  });
  if (level === 'error') {
    console.error(payload);
  } else if (level === 'warn') {
    console.warn(payload);
  } else {
    console.log(payload);
  }
}

async function readTextSnippet(res: Response, maxBytes: number): Promise<string> {
  if (!res.body) return '';
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let total = 0;
  let out = '';
  try {
    while (total < maxBytes) {
      const { done, value } = await reader.read();
      if (done || !value) break;
      const remaining = maxBytes - total;
      const slice = value.byteLength > remaining ? value.subarray(0, remaining) : value;
      out += decoder.decode(slice, { stream: true });
      total += slice.byteLength;
      if (value.byteLength > remaining) {
        await reader.cancel();
        break;
      }
    }
    out += decoder.decode();
  } finally {
    reader.releaseLock();
  }
  return out;
}

const ALLOWED_MIME = new Set(['application/pdf', 'image/webp', 'image/jpeg', 'image/png']);
const EXT_BY_MIME: Record<string, string> = {
  'application/pdf': 'pdf',
  'image/webp': 'webp',
  'image/jpeg': 'jpg',
  'image/png': 'png',
};

function toArrayBuffer(content: string | ArrayBuffer | Uint8Array): ArrayBuffer {
  if (typeof content === 'string') {
    const encoded = new TextEncoder().encode(content);
    return encoded.buffer.slice(encoded.byteOffset, encoded.byteOffset + encoded.byteLength) as ArrayBuffer;
  }
  if (content instanceof Uint8Array) {
    return content.buffer.slice(content.byteOffset, content.byteOffset + content.byteLength) as ArrayBuffer;
  }
  return content;
}

async function sha256Hex(buffer: ArrayBuffer): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', buffer);
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/**
 * Chunked base64 encoder to keep CPU time low under Cloudflare Workers Free Tier limits
 * (avoids O(n^2) single-character string concatenation on multi-MB PDF attachments).
 */
export function arrayBufferToBase64(buffer: ArrayBuffer): string {
  const bytes = new Uint8Array(buffer);
  const chunks: string[] = [];
  for (let i = 0; i < bytes.byteLength; i += BASE64_CHUNK_BYTES) {
    const slice = bytes.subarray(i, Math.min(i + BASE64_CHUNK_BYTES, bytes.byteLength));
    chunks.push(String.fromCharCode(...slice));
  }
  return btoa(chunks.join(''));
}

function extractRecipientToken(toAddress: string): string | null {
  const local = toAddress.split('@')[0]?.trim().toLowerCase() ?? '';
  if (!local || !/^[a-z0-9][a-z0-9._-]{4,64}$/.test(local)) return null;
  return local;
}

/**
 * Detects Gmail forwarding confirmation codes/URLs so users can finish the 30-second filter inside BillSafe.
 */
function extractGmailVerification(subject: string, bodyText: string): string | null {
  if (!/gmail\s+forwarding\s+confirmation/i.test(subject) && !/forwarding-noreply@google\.com/i.test(bodyText)) {
    return null;
  }
  const codeMatch = /confirmation\s+code\s*[:\-]?\s*(\d{6,12})/i.exec(bodyText);
  if (codeMatch?.[1]) return `Code: ${codeMatch[1]}`;
  const linkMatch = /(https:\/\/mail-settings\.google\.com\/mail\/[^\s)]+)/i.exec(bodyText);
  if (linkMatch?.[1]) return linkMatch[1];
  return 'Verification email received — check subject';
}

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function postWebhookWithRetry(env: Env, payload: Record<string, unknown>): Promise<void> {
  const targetUrl = env.API_WORKER
    ? 'https://billsafe-api.internal/api/internal/email-ingest'
    : env.INGEST_WEBHOOK_URL;
  if (!targetUrl || !env.INGEST_WEBHOOK_SECRET) {
    // Fail loudly so mail is NEVER dropped silently.
    throw new Error('BillSafe ingest receiver is not configured (missing API_WORKER binding or INGEST_WEBHOOK_URL / INGEST_WEBHOOK_SECRET).');
  }

  const rawBody = JSON.stringify(payload);
  const maxAttempts = Math.min(Math.max(Number(env.MAX_WEBHOOK_ATTEMPTS ?? '3'), 1), 5);
  const doFetch = env.API_WORKER
    ? (url: string, init: RequestInit) => env.API_WORKER!.fetch(url, init)
    : (url: string, init: RequestInit) => fetch(url, init);

  let lastError: Error | null = null;
  for (let attempt = 1; attempt <= maxAttempts; attempt += 1) {
    const timestamp = String(Date.now());
    const signature = await computeHmacSha256Hex(env.INGEST_WEBHOOK_SECRET, `${timestamp}.${rawBody}`);
    const headers = new Headers({
      'Content-Type': 'application/json',
      Authorization: `Bearer ${env.INGEST_WEBHOOK_SECRET}`,
      'X-BillSafe-Timestamp': timestamp,
      'X-BillSafe-Signature': `sha256=${signature}`,
      'X-BillSafe-Attempt': String(attempt),
    });

    try {
      const res = await doFetch(targetUrl, {
        method: 'POST',
        headers,
        body: rawBody,
      });

      if (res.ok) return;

      const errText = await readTextSnippet(res, 400);
      lastError = new Error(`Ingest webhook HTTP ${res.status}: ${errText}`);

      // Retry only on transient server/rate-limit errors
      const retryable = res.status >= 500 || res.status === 429 || res.status === 408;
      if (!retryable) {
        throw lastError;
      }
    } catch (err) {
      lastError = err instanceof Error ? err : new Error(String(err));
    }

    if (attempt < maxAttempts) {
      await sleep(300 * Math.pow(2, attempt - 1));
    }
  }

  throw lastError ?? new Error('Ingest webhook failed after retries.');
}

export default {
  async email(message: ForwardableEmailMessage, env: Env, _ctx: ExecutionContext): Promise<void> {
    const token = extractRecipientToken(message.to);
    if (!token) {
      message.setReject('Invalid BillSafe forwarding address');
      return;
    }

    // Fail loudly before parsing if backend receiver is missing so mail is never silently lost.
    if ((!env.API_WORKER && !env.INGEST_WEBHOOK_URL) || !env.INGEST_WEBHOOK_SECRET) {
      logEvent('warn', 'email_rejected_unconfigured', { rawBytes: message.rawSize });
      message.setReject('BillSafe forwarding receiver is not active yet — please upload your bill in the app.');
      return;
    }

    // Reject oversized messages before buffering to stay safely within Workers Free Tier memory (128 MB).
    const maxRawBytes = Number(env.MAX_RAW_EMAIL_BYTES ?? String(DEFAULT_MAX_RAW_EMAIL_BYTES));
    if (Number.isFinite(maxRawBytes) && maxRawBytes > 0 && message.rawSize > maxRawBytes) {
      const maxMb = Math.max(1, Math.round(maxRawBytes / (1024 * 1024)));
      logEvent('warn', 'email_rejected_oversized', { rawBytes: message.rawSize, maxRawBytes });
      message.setReject(`Email exceeds BillSafe size limit (${maxMb} MB) — please upload the PDF directly in the app.`);
      return;
    }

    const rawBuffer = await new Response(message.raw).arrayBuffer();
    const rawHash = await sha256Hex(rawBuffer);
    const messageIdHeader = message.headers.get('message-id')?.trim() ?? null;
    const eventId = messageIdHeader ? `${token}:${messageIdHeader}` : `${token}:${rawHash}`;

    const parser = new PostalMime();
    const parsedEmail = await parser.parse(rawBuffer);

    const subject = parsedEmail.subject ?? '';
    const bodyText = `${parsedEmail.text ?? ''}\n${parsedEmail.html ?? ''}`.slice(0, 50_000);

    try {
      // 1. Handle Gmail auto-forward verification emails immediately
      const verification = extractGmailVerification(subject, bodyText);
      if (verification) {
        await postWebhookWithRetry(env, {
          type: 'gmail_verification',
          event_id: eventId,
          inbound_email_token: token,
          last_verification_code: verification,
          last_verification_at: new Date().toISOString(),
        });
        logEvent('info', 'email_verification_forwarded', { rawBytes: rawBuffer.byteLength });
        return;
      }

      // 2. Filter eligible invoice attachments (MIME allowlist + max size cap)
      const maxBytes = Number(env.MAX_ATTACHMENT_BYTES ?? String(DEFAULT_MAX_ATTACHMENT_BYTES));
      const eligible = (parsedEmail.attachments ?? []).filter((att) => {
        const mime = (att.mimeType ?? '').toLowerCase();
        if (!ALLOWED_MIME.has(mime)) return false;
        const bytes = toArrayBuffer(att.content).byteLength;
        return bytes > 0 && bytes <= maxBytes;
      });

      // Prefer PDFs over inline signature logos/images
      const chosen = eligible.find((a) => a.mimeType.toLowerCase() === 'application/pdf') ?? eligible[0];

      const fields = parseIndianInvoiceText(`${subject}\n${parsedEmail.text ?? ''}`);
      const benchmark = ASSET_BENCHMARKS[fields.category];
      const purchaseDate = fields.purchaseDate ?? getTodayIstIso();
      const warrantyExpiry = computeWarrantyExpiry(purchaseDate, benchmark.defaultWarrantyMonths);
      const duplicateKey = buildDuplicateInvoiceKey({
        sellerName: fields.sellerName,
        invoiceNumber: fields.invoiceNumber,
        purchaseDate,
      });

      let attachmentPayload: Record<string, unknown> | null = null;
      if (chosen) {
        const fileBuf = toArrayBuffer(chosen.content);
        const fileHash = await sha256Hex(fileBuf);
        const mime = chosen.mimeType.toLowerCase();
        const ext = EXT_BY_MIME[mime] ?? 'bin';
        attachmentPayload = {
          mime_type: mime,
          ext,
          size_bytes: fileBuf.byteLength,
          file_sha256: fileHash,
          extracted_text: (parsedEmail.text ?? '').slice(0, 20_000),
          content_base64: arrayBufferToBase64(fileBuf),
        };
      }

      const assetName =
        subject.replace(/^(fwd:|fw:|re:)\s*/gi, '').trim().slice(0, 120) ||
        `${fields.brand ?? 'Purchase'} ${benchmark.label}`;

      const lifecycles: Array<Record<string, unknown>> = [];
      if (warrantyExpiry) {
        lifecycles.push({
          kind: 'warranty',
          title: `${assetName} warranty ends`,
          due_date: warrantyExpiry,
          remind_days: [30, 7, 1],
        });
      }
      const day300 = addDays(purchaseDate, 300);
      if (day300 > getTodayIstIso()) {
        lifecycles.push({
          kind: 'extended_warranty_cutoff',
          title: `Extended warranty cutoff (Day 300) — ${assetName}`,
          due_date: day300,
          remind_days: [30, 7, 1],
        });
      }

      await postWebhookWithRetry(env, {
        type: 'invoice_ingested',
        event_id: eventId,
        source_message_id: messageIdHeader,
        received_at_iso: new Date().toISOString(),
        inbound_email_token: token,
        asset: {
          name: assetName,
          brand: fields.brand,
          category: fields.category,
          seller_name: fields.sellerName,
          invoice_number: fields.invoiceNumber,
          duplicate_key: duplicateKey,
          gstin: fields.gstin,
          gstin_valid: fields.gstinValid,
          purchase_date: purchaseDate,
          amount_paise: fields.amountPaise ?? 0,
          warranty_months: benchmark.defaultWarrantyMonths,
          warranty_expires_on: warrantyExpiry,
          expected_lifespan_months: benchmark.expectedLifespanMonths,
          serial_number: fields.serialNumber,
          ingest_source: 'email',
        },
        attachment: attachmentPayload,
        lifecycles,
      });
      logEvent('info', 'email_invoice_forwarded', {
        rawBytes: rawBuffer.byteLength,
        hasAttachment: Boolean(attachmentPayload),
        attachmentBytes: attachmentPayload ? Number(attachmentPayload.size_bytes ?? 0) : 0,
        lifecycleCount: lifecycles.length,
      });
    } catch (err) {
      const reason = err instanceof Error ? err.message.slice(0, 200) : 'Temporary ingest error';
      logEvent('error', 'email_delivery_failed', { rawBytes: rawBuffer.byteLength, reason });
      // Reject so the sender's mail server bounces/retries rather than silently losing the invoice.
      message.setReject(`BillSafe could not save this email right now: ${reason}`);
    }
  },
};
