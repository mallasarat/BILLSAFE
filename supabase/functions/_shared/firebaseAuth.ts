export interface VerifiedFirebaseUser {
  uid: string;
  email: string;
  authTimeSec: number;
  issuedAtSec: number;
  expiresAtSec: number;
  claims: Record<string, unknown>;
}

interface JwkEntry extends JsonWebKey {
  kid?: string;
}

const FIREBASE_JWKS_URL =
  'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';

let cachedKeys: { keys: Map<string, CryptoKey>; expiresAtMs: number } | null = null;

function base64UrlDecode(segment: string): Uint8Array {
  const normalized = segment.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function base64UrlEncode(input: Uint8Array | string): string {
  const bytes = typeof input === 'string' ? new TextEncoder().encode(input) : input;
  let binary = '';
  for (let i = 0; i < bytes.byteLength; i += 1) binary += String.fromCharCode(bytes[i]!);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function getFirebaseKey(kid: string): Promise<CryptoKey | null> {
  const nowMs = Date.now();
  if (cachedKeys && cachedKeys.expiresAtMs > nowMs) {
    const hit = cachedKeys.keys.get(kid);
    if (hit) return hit;
  }
  const res = await fetch(FIREBASE_JWKS_URL);
  if (!res.ok) throw new Error(`Failed to fetch Firebase JWKS (HTTP ${res.status})`);
  const body = (await res.json()) as { keys?: JwkEntry[] };
  const map = new Map<string, CryptoKey>();
  for (const jwk of body.keys ?? []) {
    if (!jwk.kid || jwk.kty !== 'RSA') continue;
    const key = await crypto.subtle.importKey(
      'jwk',
      jwk,
      { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
      false,
      ['verify']
    );
    map.set(jwk.kid, key);
  }
  const match = /max-age=(\d+)/i.exec(res.headers.get('cache-control') ?? '');
  const ttlSec = match?.[1] ? Math.min(Math.max(Number(match[1]), 60), 21600) : 3600;
  cachedKeys = { keys: map, expiresAtMs: nowMs + ttlSec * 1000 };
  return map.get(kid) ?? null;
}

export async function verifyFirebaseIdToken(
  token: string,
  projectId: string
): Promise<VerifiedFirebaseUser> {
  const parts = token.split('.');
  if (parts.length !== 3 || !parts[0] || !parts[1] || !parts[2]) {
    throw new Error('Malformed Firebase ID token.');
  }
  const header = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[0]))) as {
    alg?: string;
    kid?: string;
  };
  if (header.alg !== 'RS256' || !header.kid) {
    throw new Error('Invalid Firebase token header.');
  }
  const key = await getFirebaseKey(header.kid);
  if (!key) throw new Error('Unknown Firebase signing key.');

  const ok = await crypto.subtle.verify(
    'RSASSA-PKCS1-v1_5',
    key,
    base64UrlDecode(parts[2]),
    new TextEncoder().encode(`${parts[0]}.${parts[1]}`)
  );
  if (!ok) throw new Error('Invalid Firebase ID token signature.');

  const payload = JSON.parse(new TextDecoder().decode(base64UrlDecode(parts[1]))) as Record<
    string,
    unknown
  >;
  const nowSec = Math.floor(Date.now() / 1000);
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
    throw new Error('Invalid Firebase token issuer.');
  }
  if (payload.aud !== projectId) throw new Error('Invalid Firebase token audience.');
  if (typeof payload.sub !== 'string' || !payload.sub || payload.sub.length > 128) {
    throw new Error('Invalid Firebase token subject.');
  }
  const exp = Number(payload.exp ?? 0);
  const iat = Number(payload.iat ?? 0);
  if (!Number.isFinite(exp) || exp <= nowSec) throw new Error('Firebase ID token expired.');
  if (!Number.isFinite(iat) || iat > nowSec + 60) throw new Error('Firebase ID token issued in future.');

  return {
    uid: payload.sub,
    email: typeof payload.email === 'string' ? payload.email : '',
    authTimeSec: Number.isFinite(Number(payload.auth_time)) ? Number(payload.auth_time) : iat,
    issuedAtSec: iat,
    expiresAtSec: exp,
    claims: payload,
  };
}

function pemToDerBytes(pem: string): Uint8Array {
  const clean = pem
    .replace(/-----BEGIN [A-Z ]+-----/g, '')
    .replace(/-----END [A-Z ]+-----/g, '')
    .replace(/\s+/g, '');
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

export async function mintGoogleAdminAccessToken(serviceAccount: {
  client_email: string;
  private_key: string;
  token_uri?: string;
}): Promise<string> {
  const tokenUri = serviceAccount.token_uri ?? 'https://oauth2.googleapis.com/token';
  const nowSec = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claims = base64UrlEncode(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: 'https://www.googleapis.com/auth/identitytoolkit',
      aud: tokenUri,
      iat: nowSec,
      exp: nowSec + 3600,
    })
  );
  const signingInput = `${header}.${claims}`;
  const cryptoKey = await crypto.subtle.importKey(
    'pkcs8',
    pemToDerBytes(serviceAccount.private_key),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign(
    'RSASSA-PKCS1-v1_5',
    cryptoKey,
    new TextEncoder().encode(signingInput)
  );
  const assertion = `${signingInput}.${base64UrlEncode(new Uint8Array(sig))}`;
  const res = await fetch(tokenUri, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion,
    }),
  });
  if (!res.ok) throw new Error(`Google OAuth token exchange failed (HTTP ${res.status}).`);
  const body = (await res.json()) as { access_token?: string };
  if (!body.access_token) throw new Error('Missing access_token from Google OAuth response.');
  return body.access_token;
}

export function buildCorsHeaders(req: Request): Headers {
  const headers = new Headers({
    'Access-Control-Allow-Headers': 'authorization, content-type, apikey, x-client-info',
    'Access-Control-Allow-Methods': 'GET, POST, DELETE, OPTIONS',
    'Vary': 'Origin',
  });
  const allowedRaw = Deno.env.get('ALLOWED_ORIGINS') ?? '';
  const origin = req.headers.get('origin');
  if (!origin) return headers;
  const allowed = allowedRaw.split(',').map((s) => s.trim().replace(/\/$/, '')).filter(Boolean);
  if (allowed.length === 0 || allowed.includes('*') || allowed.includes(origin.replace(/\/$/, ''))) {
    headers.set('Access-Control-Allow-Origin', origin);
  }
  return headers;
}
