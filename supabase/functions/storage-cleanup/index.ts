import 'jsr:@supabase/functions-js/edge-runtime.d.ts';
import { createClient } from 'npm:@supabase/supabase-js@2';
import { buildCorsHeaders, verifyFirebaseIdToken } from '../_shared/firebaseAuth.ts';

const BUCKET = 'billsafe-vault';
const RECENT_AUTH_WINDOW_SEC = 5 * 60;

Deno.serve(async (req: Request) => {
  const cors = buildCorsHeaders(req);
  if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors });
  if (req.method !== 'POST' && req.method !== 'DELETE') {
    return Response.json({ error: 'Method not allowed' }, { status: 405, headers: cors });
  }

  const projectId = Deno.env.get('FIREBASE_PROJECT_ID') ?? 'direct-icon-tds98';
  const token = (req.headers.get('authorization') ?? '').replace(/^Bearer\s+/i, '').trim();
  if (!token) {
    return Response.json({ error: 'Missing Firebase ID token.' }, { status: 401, headers: cors });
  }

  try {
    const user = await verifyFirebaseIdToken(token, projectId);
    const nowSec = Math.floor(Date.now() / 1000);
    if (nowSec - user.authTimeSec > RECENT_AUTH_WINDOW_SEC) {
      return Response.json(
        { error: 'Please re-authenticate before deleting your account files.', code: 'billsafe/reauth-required' },
        { status: 403, headers: cors }
      );
    }

    const admin = createClient(
      Deno.env.get('SUPABASE_URL') ?? '',
      Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '',
      { auth: { persistSession: false, autoRefreshToken: false } }
    );

    const toDelete: string[] = [];
    const walk = async (prefix: string): Promise<void> => {
      let offset = 0;
      while (true) {
        const { data, error } = await admin.storage.from(BUCKET).list(prefix, { limit: 100, offset });
        if (error) throw error;
        if (!data || data.length === 0) break;
        for (const entry of data) {
          const full = `${prefix}/${entry.name}`;
          if (entry.id === null) await walk(full);
          else toDelete.push(full);
        }
        if (data.length < 100) break;
        offset += data.length;
      }
    };

    await walk(user.uid);
    for (let i = 0; i < toDelete.length; i += 100) {
      const { error } = await admin.storage.from(BUCKET).remove(toDelete.slice(i, i + 100));
      if (error) throw error;
    }

    await admin.from('user_storage_quotas').delete().eq('firebase_uid', user.uid);
    return Response.json({ ok: true, deletedFiles: toDelete.length }, { headers: cors });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Storage cleanup failed';
    return Response.json({ error: msg }, { status: 400, headers: cors });
  }
});
