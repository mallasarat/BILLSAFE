import { describe, expect, it } from 'vitest';
import { AuthError, clearJwksCacheForTests, verifyFirebaseIdToken } from '../src/auth';
import { incomingWins } from '../src/db';
import { buildR2ObjectKey, isAuthorizedR2Key, sanitizeStorageFileName } from '../src/storage';
import worker from '../src/index';

function b64url(bytes: Uint8Array | string): string {
  const buf = typeof bytes === 'string' ? new TextEncoder().encode(bytes) : bytes;
  let binary = '';
  for (let i = 0; i < buf.length; i += 1) {
    binary += String.fromCharCode(buf[i]!);
  }
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function generateTestKeyPair() {
  const pair = await crypto.subtle.generateKey(
    {
      name: 'RSASSA-PKCS1-v1_5',
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: 'SHA-256',
    },
    true,
    ['sign', 'verify']
  );
  const publicJwk = (await crypto.subtle.exportKey('jwk', pair.publicKey)) as JsonWebKey;
  return { privateKey: pair.privateKey, publicJwk: { ...publicJwk, kid: 'test-kid-1', alg: 'RS256', use: 'sig' } };
}

async function signJwt(
  privateKey: CryptoKey,
  kid: string,
  payload: Record<string, unknown>
): Promise<string> {
  const header = b64url(JSON.stringify({ alg: 'RS256', typ: 'JWT', kid }));
  const body = b64url(JSON.stringify(payload));
  const input = new TextEncoder().encode(`${header}.${body}`);
  const sig = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', privateKey, input);
  return `${header}.${body}.${b64url(new Uint8Array(sig))}`;
}

describe('api-worker auth (Firebase RS256 ID token verification)', () => {
  it('accepts a valid signed Firebase ID token and rejects tampered/expired/wrong-aud tokens', async () => {
    clearJwksCacheForTests();
    const { privateKey, publicJwk } = await generateTestKeyPair();
    const mockFetch: typeof fetch = async () =>
      new Response(JSON.stringify({ keys: [publicJwk] }), {
        status: 200,
        headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=3600' },
      });

    const nowSec = Math.floor(Date.now() / 1000);
    const valid = await signJwt(privateKey, 'test-kid-1', {
      iss: 'https://securetoken.google.com/direct-icon-tds98',
      aud: 'direct-icon-tds98',
      sub: 'user-alice-123',
      email: 'alice@example.com',
      iat: nowSec - 10,
      auth_time: nowSec - 10,
      exp: nowSec + 3600,
    });

    const user = await verifyFirebaseIdToken(valid, {
      projectId: 'direct-icon-tds98',
      nowSec,
      fetchFn: mockFetch,
      useCache: false,
    });
    expect(user.uid).toBe('user-alice-123');
    expect(user.email).toBe('alice@example.com');

    // Wrong audience
    const wrongAud = await signJwt(privateKey, 'test-kid-1', {
      iss: 'https://securetoken.google.com/direct-icon-tds98',
      aud: 'other-project',
      sub: 'user-alice-123',
      iat: nowSec - 10,
      exp: nowSec + 3600,
    });
    await expect(
      verifyFirebaseIdToken(wrongAud, { projectId: 'direct-icon-tds98', nowSec, fetchFn: mockFetch, useCache: false })
    ).rejects.toBeInstanceOf(AuthError);

    // Expired token
    const expired = await signJwt(privateKey, 'test-kid-1', {
      iss: 'https://securetoken.google.com/direct-icon-tds98',
      aud: 'direct-icon-tds98',
      sub: 'user-alice-123',
      iat: nowSec - 7200,
      exp: nowSec - 100,
    });
    await expect(
      verifyFirebaseIdToken(expired, { projectId: 'direct-icon-tds98', nowSec, fetchFn: mockFetch, useCache: false })
    ).rejects.toThrow(/expired/i);

    // Tampered signature
    const parts = valid.split('.');
    const tampered = `${parts[0]}.${parts[1]}.${parts[2]!.slice(0, -4)}AAAA`;
    await expect(
      verifyFirebaseIdToken(tampered, { projectId: 'direct-icon-tds98', nowSec, fetchFn: mockFetch, useCache: false })
    ).rejects.toThrow(/signature/i);
  });
});

describe('api-worker R2 path isolation & LWW merge rules', () => {
  it('sanitizes filenames and blocks cross-user or path-traversal keys', () => {
    expect(sanitizeStorageFileName('My AC Invoice (Final)!.PDF')).toBe('my-ac-invoice-final.pdf');
    const key = buildR2ObjectKey('alice', 'asset-1', 'att-1', 'Receipt #1.png');
    expect(key).toBe('billsafe-vault/alice/asset-1/att-1-receipt-1.png');
    expect(isAuthorizedR2Key('alice', key)).toBe(true);
    expect(isAuthorizedR2Key('bob', key)).toBe(false);
    expect(isAuthorizedR2Key('alice', 'billsafe-vault/alice/../bob/secret.pdf')).toBe(false);
    expect(isAuthorizedR2Key('alice', '/billsafe-vault/alice/a.pdf')).toBe(false);
  });

  it('enforces LWW and tombstone dominance on conflicts', () => {
    expect(
      incomingWins(
        { updatedAtMs: 2000, version: 1, deletedAtMs: null },
        { updatedAtMs: 1000, version: 5, deletedAtMs: null }
      )
    ).toBe(true);
    expect(
      incomingWins(
        { updatedAtMs: 1000, version: 5, deletedAtMs: null },
        { updatedAtMs: 2000, version: 1, deletedAtMs: null }
      )
    ).toBe(false);
    // Same timestamp & version: tombstone wins over active record
    expect(
      incomingWins(
        { updatedAtMs: 2000, version: 2, deletedAtMs: 2000 },
        { updatedAtMs: 2000, version: 2, deletedAtMs: null }
      )
    ).toBe(true);
    expect(
      incomingWins(
        { updatedAtMs: 2000, version: 2, deletedAtMs: null },
        { updatedAtMs: 2000, version: 2, deletedAtMs: 2000 }
      )
    ).toBe(false);
  });
});

describe('api-worker fetch handler', () => {
  const dummyCtx = {
    waitUntil: () => {},
    passThroughOnException: () => {},
    props: {},
  } as unknown as ExecutionContext;

  it('returns health check publicly and rejects unauthenticated /api/* requests with 401', async () => {
    const health = await worker.fetch(
      new Request('https://billsafe.in/api/health'),
      { FIREBASE_PROJECT_ID: 'direct-icon-tds98' },
      dummyCtx
    );
    expect(health.status).toBe(200);
    const body = (await health.json()) as { ok: boolean; auth: string };
    expect(body.ok).toBe(true);
    expect(body.auth).toBe('firebase-auth');

    const vault = await worker.fetch(
      new Request('https://billsafe.in/api/vault'),
      { FIREBASE_PROJECT_ID: 'direct-icon-tds98' },
      dummyCtx
    );
    expect(vault.status).toBe(401);
  });

  it('passes non-API requests straight to ASSETS binding', async () => {
    let called = false;
    const res = await worker.fetch(
      new Request('https://billsafe.in/tools/gstin-check'),
      {
        ASSETS: {
          fetch: async () => {
            called = true;
            return new Response('<html>ok</html>', { status: 200 });
          },
        } as unknown as Fetcher,
      },
      dummyCtx
    );
    expect(called).toBe(true);
    expect(res.status).toBe(200);
  });
});
