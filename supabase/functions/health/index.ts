import 'jsr:@supabase/functions-js/edge-runtime.d.ts';

Deno.serve(() =>
  Response.json(
    {
      ok: true,
      service: 'billsafe-supabase-edge',
      auth: 'firebase-third-party-auth',
      ts: new Date().toISOString(),
    },
    { headers: { 'Cache-Control': 'no-store' } }
  )
);

