import 'jsr:@supabase/functions-js/edge-runtime.d.ts';
import {
  buildCorsHeaders,
  mintGoogleAdminAccessToken,
  verifyFirebaseIdToken,
} from '../_shared/firebaseAuth.ts';

Deno.serve(async (req: Request) => {
  const cors = buildCorsHeaders(req);
  if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors });
  if (req.method !== 'POST') {
    return Response.json({ error: 'Method not allowed' }, { status: 405, headers: cors });
  }

  const projectId = Deno.env.get('FIREBASE_PROJECT_ID') ?? 'direct-icon-tds98';
  const token = (req.headers.get('authorization') ?? '').replace(/^Bearer\s+/i, '').trim();
  if (!token) {
    return Response.json({ error: 'Missing Firebase ID token.' }, { status: 401, headers: cors });
  }

  try {
    const user = await verifyFirebaseIdToken(token, projectId);
    if (user.claims.role === 'authenticated') {
      return Response.json({ ok: true, uid: user.uid, role: 'authenticated', alreadySet: true }, { headers: cors });
    }

    const saRaw = Deno.env.get('FIREBASE_SERVICE_ACCOUNT_JSON');
    if (!saRaw) {
      return Response.json(
        { error: 'FIREBASE_SERVICE_ACCOUNT_JSON secret is not configured in Supabase yet.' },
        { status: 503, headers: cors }
      );
    }
    const sa = JSON.parse(saRaw) as { client_email: string; private_key: string; token_uri?: string };
    const adminToken = await mintGoogleAdminAccessToken(sa);

    const lookupRes = await fetch(
      `https://identitytoolkit.googleapis.com/v1/projects/${projectId}/accounts:lookup`,
      {
        method: 'POST',
        headers: { Authorization: `Bearer ${adminToken}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ localId: [user.uid] }),
      }
    );
    if (!lookupRes.ok) throw new Error(`Identity Toolkit lookup failed (HTTP ${lookupRes.status}).`);
    const lookupBody = (await lookupRes.json()) as {
      users?: Array<{ customAttributes?: string }>;
    };
    let existingClaims: Record<string, unknown> = {};
    const rawExisting = lookupBody.users?.[0]?.customAttributes;
    if (rawExisting) {
      try {
        existingClaims = JSON.parse(rawExisting) as Record<string, unknown>;
      } catch {
        existingClaims = {};
      }
    }

    const updateRes = await fetch(
      `https://identitytoolkit.googleapis.com/v1/projects/${projectId}/accounts:update`,
      {
        method: 'POST',
        headers: { Authorization: `Bearer ${adminToken}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({
          localId: user.uid,
          customAttributes: JSON.stringify({ ...existingClaims, role: 'authenticated' }),
        }),
      }
    );
    if (!updateRes.ok) throw new Error(`Identity Toolkit update failed (HTTP ${updateRes.status}).`);

    return Response.json({ ok: true, uid: user.uid, role: 'authenticated', alreadySet: false }, { headers: cors });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Unauthorized';
    return Response.json({ error: msg }, { status: 401, headers: cors });
  }
});
