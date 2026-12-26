import type { User as SupabaseUser } from '@supabase/supabase-js';
import { getSupabaseClient, invokeDeleteAccountEdgeFunction } from '../supabase';
import { clearLocalV2Cache } from '../vaultV2Sync';
import { REAUTH_REQUIRED_CODE, generateInboundEmailToken, isRecentSignIn } from './storeHelpers';

/**
 * Deletes the signed-in user's Storage objects, all Postgres rows (via ON DELETE CASCADE),
 * and the `auth.users` account through the `delete-account` Edge Function.
 */
export async function deleteCloudAccountAndData(params: {
  user: SupabaseUser;
  password?: string;
}): Promise<string> {
  const { user, password } = params;
  const supabase = getSupabaseClient();
  if (!supabase) {
    throw new Error('Supabase is not configured.');
  }

  let accessToken: string | undefined;

  // 1. Re-authenticate first if password is supplied or session is older than 5 minutes.
  if (password && password.length > 0 && user.email) {
    const { data, error } = await supabase.auth.signInWithPassword({
      email: user.email,
      password,
    });
    if (error || !data.session?.access_token) {
      throw new Error(error?.message || 'Password verification failed. Account was not deleted.');
    }
    accessToken = data.session.access_token;
  } else if (!isRecentSignIn(user.last_sign_in_at)) {
    const err = new Error(
      'Please enter your password to confirm account deletion before any data is removed.'
    ) as Error & { code?: string };
    err.code = REAUTH_REQUIRED_CODE;
    throw err;
  } else {
    const { data } = await supabase.auth.getSession();
    accessToken = data.session?.access_token;
  }

  if (!accessToken) {
    const err = new Error('Your session expired. Please sign in again before deleting your account.') as Error & {
      code?: string;
    };
    err.code = REAUTH_REQUIRED_CODE;
    throw err;
  }

  // 2. Server-side deletion: Storage files -> auth.users row (cascades all Postgres tables).
  await invokeDeleteAccountEdgeFunction(accessToken);

  // 3. Clear local session and owner-scoped cache/outbox.
  const deletedUid = user.id;
  await supabase.auth.signOut({ scope: 'local' }).catch(() => {});
  clearLocalV2Cache(deletedUid);
  return deletedUid;
}

/**
 * Updates `public.profiles.inbound_email_token`. Uniqueness is enforced server-side
 * by Postgres UNIQUE constraint on `inbound_email_token`.
 */
export async function claimUniqueInboundTokenSupabase(
  userId: string
): Promise<{ token: string; serverEnforced: boolean }> {
  const supabase = getSupabaseClient();
  if (!supabase) {
    return { token: generateInboundEmailToken(), serverEnforced: false };
  }
  for (let attempt = 0; attempt < 3; attempt++) {
    const candidate = generateInboundEmailToken();
    const { error } = await supabase
      .from('profiles')
      .update({
        inbound_email_token: candidate,
        last_verification_code: null,
        updated_at_ms: Date.now(),
      })
      .eq('user_id', userId);
    if (!error) {
      return { token: candidate, serverEnforced: true };
    }
    if (error.code === '23505') {
      continue;
    }
    throw new Error(error.message);
  }
  throw new Error('Could not allocate a unique inbound email token. Please retry.');
}
