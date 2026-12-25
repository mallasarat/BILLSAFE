import type { VerifiedAuthUser } from './types.js';

const FIREBASE_JWKS_URL =
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';

interface JwkEntry extends JsonWebKey {
  kid?: string;
}

interface JwksResponse {
  keys?: JwkEntry[];
}

interface CachedJwks {
  keysByKid: Map<string, CryptoKey>;
  expiresAtMs: number;
}

let jwksCache: CachedJwks | null = null;

function base64UrlDecode(segment: string): Uint8Array {
  const normalized = segment.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function parseMaxAgeSeconds(cacheControl: string | null): number {
  if (!cacheControl) return 3600;
  const match = /max-age=(\d+)/i.exec(cacheControl);
  if (!match?.[1]) return 3600;
  const parsed = Number(match[1]);
  if (!Number.isFinite(parsed)) return 3600;
  return Math.min(Math.max(parsed, 60), 6 * 3600);
}

async function importJwks(keys: JwkEntry[]): Promise<Map<string, CryptoKey>> {
  const map = new Map<string, CryptoKey>();
  for (const key of keys) {
    if (!key.kid || key.kty !== 'RSA') continue;
    const cryptoKey = await crypto.subtle.importKey(
      'jwk',
      key,
      { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
      false,
      ['verify']
    );
    map.set(key.kid, cryptoKey);
  }
  return map;
}

async function getFirebaseSigningKey(
  kid: string,
  fetchFn: typeof fetch,
  nowMs: number,
  useCache: boolean
): Promise<CryptoKey | null> {
  if (useCache && jwksCache && jwksCache.expiresAtMs > nowMs) {
    const hit = jwksCache.keysByKid.get(kid);
    if (hit) return hit;
  }

  const res = await fetchFn(FIREBASE_JWKS_URL, { method: 'GET' });
  if (!res.ok) {
    throw new Error(`Failed to fetch Firebase JWKS (HTTP ${res.status}).`);
  }
  const body = (await res.json()) as JwksResponse;
  const keysByKid = await importJwks(Array.isArray(body.keys) ? body.keys : []);

  if (useCache) {
    const maxAgeSec = parseMaxAgeSeconds(res.headers.get('cache-control'));
    jwksCache = { keysByKid, expiresAtMs: nowMs + maxAgeSec * 1000 };
  }

  return keysByKid.get(kid) ?? null;
}

export interface VerifyFirebaseTokenOptions {
  projectId: string;
  nowSec?: number;
  fetchFn?: typeof fetch;
  /** Disable module cache when passing custom mock `fetchFn` in unit tests. */
  useCache?: boolean;
}

export class AuthError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'AuthError';
  }
}

/**
 * Verifies a Firebase Auth RS256 ID Token directly at the Cloudflare edge using Web Crypto.
 * Validates header `alg`/`kid`, RSA-SHA256 signature, `iss`, `aud`, `sub`, `exp`, and `iat`.
 */
export async function verifyFirebaseIdToken(
  token: string,
  options: VerifyFirebaseTokenOptions
): Promise<VerifiedAuthUser> {
  const projectId = options.projectId.trim();
  if (!projectId) {
    throw new AuthError('FIREBASE_PROJECT_ID is not configured.');
  }

  const parts = token.split('.');
  if (parts.length !== 3 || !parts[0] || !parts[1] || !parts[2]) {
    throw new AuthError('Malformed Firebase ID token.');
  }

  let header: { alg?: unknown; kid?: unknown };
  let payload: Record<string, unknown>;
  try {
    header = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[0]))) as {
      alg?: unknown;
      kid?: unknown;
    };
    payload = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[1]))) as Record<
      string,
      unknown
    >;
  } catch {
    throw new AuthError('Unreadable Firebase ID token payload.');
  }

  if (header.alg !== 'RS256') {
    throw new AuthError('Unsupported token signing algorithm.');
  }
  if (typeof header.kid !== 'string' || !header.kid) {
    throw new AuthError('Missing token signing key ID.');
  }

  const nowSec = options.nowSec ?? Math.floor(Date.now() / 1000);
  const fetchFn = options.fetchFn ?? fetch;
  const useCache = options.useCache ?? !options.fetchFn;

  const signingKey = await getFirebaseSigningKey(header.kid, fetchFn, nowSec * 1000, useCache);
  if (!signingKey) {
    throw new AuthError('Unknown Firebase signing key.');
  }

  const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const signature = base64UrlDecode(parts[2]);
  const signatureOk = await crypto.subtle.verify(
    'RSASSA-PKCS1-v1_5',
    signingKey,
    signature,
    signingInput
  );
  if (!signatureOk) {
    throw new AuthError('Invalid Firebase ID token signature.');
  }

  const expectedIss = `https://securetoken.google.com/${projectId}`;
  if (payload.iss !== expectedIss) {
    throw new AuthError('Invalid token issuer.');
  }
  if (payload.aud !== projectId) {
    throw new AuthError('Invalid token audience.');
  }
  const sub = payload.sub;
  if (typeof sub !== 'string' || sub.length === 0 || sub.length > 128) {
    throw new AuthError('Invalid token subject.');
  }

  const exp = typeof payload.exp === 'number' ? payload.exp : 0;
  const iat = typeof payload.iat === 'number' ? payload.iat : 0;
  const authTime = typeof payload.auth_time === 'number' ? payload.auth_time : iat;

  if (!Number.isFinite(exp) || exp <= nowSec) {
    throw new AuthError('Firebase ID token has expired.');
  }
  if (!Number.isFinite(iat) || iat > nowSec + 60) {
    throw new AuthError('Firebase ID token issued in the future.');
  }

  return {
    uid: sub,
    email: typeof payload.email === 'string' ? payload.email : '',
    authTimeSec: Number.isFinite(authTime) ? authTime : iat,
    issuedAtSec: iat,
    expiresAtSec: exp,
  };
}

export function clearJwksCacheForTests(): void {
  jwksCache = null;
}
