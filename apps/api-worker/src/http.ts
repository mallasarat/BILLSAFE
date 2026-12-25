export function logEvent(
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

function parseAllowedOrigins(raw: string | undefined): string[] {
  if (!raw || !raw.trim()) return [];
  return raw
    .split(',')
    .map((s) => s.trim().replace(/\/$/, ''))
    .filter(Boolean);
}

export function buildCorsHeaders(request: Request, allowedOriginsRaw?: string): Headers {
  const headers = new Headers({
    'Vary': 'Origin',
    'X-Content-Type-Options': 'nosniff',
  });
  const origin = request.headers.get('origin');
  if (!origin) return headers;

  const cleanOrigin = origin.replace(/\/$/, '');
  const reqOrigin = new URL(request.url).origin.replace(/\/$/, '');
  const allowed = parseAllowedOrigins(allowedOriginsRaw);
  const isAllowed =
    cleanOrigin === reqOrigin ||
    allowed.includes(cleanOrigin) ||
    allowed.includes('*');

  if (isAllowed) {
    headers.set('Access-Control-Allow-Origin', origin);
    headers.set('Access-Control-Allow-Methods', 'GET, POST, PUT, DELETE, OPTIONS');
    headers.set('Access-Control-Allow-Headers', 'Authorization, Content-Type, X-BillSafe-Filename, X-BillSafe-Asset-Id, X-BillSafe-Attachment-Id');
    headers.set('Access-Control-Max-Age', '86400');
  }
  return headers;
}

export function jsonResponse(
  data: unknown,
  status: number,
  corsHeaders?: Headers
): Response {
  const headers = new Headers(corsHeaders);
  headers.set('Content-Type', 'application/json; charset=utf-8');
  headers.set('Cache-Control', 'no-store');
  return new Response(JSON.stringify(data), { status, headers });
}

export function errorResponse(
  message: string,
  status: number,
  corsHeaders?: Headers,
  code?: string
): Response {
  return jsonResponse(code ? { error: message, code } : { error: message }, status, corsHeaders);
}

export async function readBoundedText(request: Request, maxBytes: number): Promise<string> {
  if (!request.body) return '';
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done || !value) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        throw new PayloadTooLargeError(`Request body exceeds ${maxBytes} bytes.`);
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(merged);
}

export class PayloadTooLargeError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'PayloadTooLargeError';
  }
}

export function extractBearerToken(request: Request): string | null {
  const auth = request.headers.get('authorization');
  if (!auth) return null;
  const match = /^Bearer\s+(.+)$/i.exec(auth.trim());
  const token = match?.[1]?.trim();
  return token && token.length > 20 ? token : null;
}
