import 'jsr:@supabase/functions-js/edge-runtime.d.ts';
import { createClient } from 'npm:@supabase/supabase-js@2';

const BUCKET = 'billsafe-vault';

function getAllowedOrigins(): string[] {
  const raw = Deno.env.get('ALLOWED_ORIGINS') ?? '';
  const fromEnv = raw
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  return fromEnv.length > 0
    ? fromEnv
    : [
        'http://localhost:5173',
        'http://127.0.0.1:5173',
        'https://billsafe.in',
        'https://www.billsafe.in',
      ];
}

function buildCorsHeaders(req: Request): Headers {
  const origin = req.headers.get('origin') ?? '';
  const allowed = getAllowedOrigins();
  const headers = new Headers({
    'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
    'Access-Control-Allow-Methods': 'POST, DELETE, OPTIONS',
    'Cache-Control': 'no-store',
    Vary: 'Origin',
  });
  if (origin && (allowed.includes(origin) || allowed.includes('*') || origin.endsWith('.workers.dev'))) {
    headers.set('Access-Control-Allow-Origin', origin);
  }
  return headers;
}

Deno.serve(async (req: Request) => {
  const cors = buildCorsHeaders(req);
  if (req.method === 'OPTIONS') {
    return new Response(null, { status: 204, headers: cors });
  }
  if (req.method !== 'POST' && req.method !== 'DELETE') {
    return Response.json({ error: 'Method not allowed' }, { status: 405, headers: cors });
  }

  const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
  const serviceRoleKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  if (!supabaseUrl || !serviceRoleKey) {
    return Response.json({ error: 'Server misconfiguration' }, { status: 500, headers: cors });
  }

  const authHeader = req.headers.get('authorization') ?? '';
  const jwt = authHeader.replace(/^Bearer\s+/i, '').trim();
  if (!jwt) {
    return Response.json({ error: 'Missing Authorization Bearer token.' }, { status: 401, headers: cors });
  }

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  // Verify the caller's native Supabase Auth JWT server-side.
  const { data: userData, error: authErr } = await admin.auth.getUser(jwt);
  if (authErr || !userData?.user) {
    return Response.json({ error: 'Invalid or expired session.' }, { status: 401, headers: cors });
  }
  const userId = userData.user.id;

  try {
    // 1. Recursively collect and delete every Storage object owned by this user.
    const toDelete: string[] = [];
    const walk = async (prefix: string): Promise<void> => {
      let offset = 0;
      while (true) {
        const { data, error } = await admin.storage.from(BUCKET).list(prefix, { limit: 100, offset });
        if (error) throw error;
        if (!data || data.length === 0) break;
        for (const entry of data) {
          const full = `${prefix}/${entry.name}`;
          if (entry.id === null) {
            await walk(full);
          } else {
            toDelete.push(full);
          }
        }
        if (data.length < 100) break;
        offset += data.length;
      }
    };

    await walk(userId);
    for (let i = 0; i < toDelete.length; i += 100) {
      const { error } = await admin.storage.from(BUCKET).remove(toDelete.slice(i, i + 100));
      if (error) throw error;
    }

    // 2. Delete the auth.users row; ON DELETE CASCADE removes profiles, assets,
    // attachments, lifecycles, claims, analyzed_products, feedback, and storage_quotas.
    const { error: deleteUserErr } = await admin.auth.admin.deleteUser(userId);
    if (deleteUserErr) throw deleteUserErr;

    return Response.json(
      { ok: true, deletedUser: true, deletedFiles: toDelete.length },
      { status: 200, headers: cors }
    );
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Account deletion failed';
    return Response.json({ error: msg }, { status: 500, headers: cors });
  }
});
