import type { User as FirebaseUser } from 'firebase/auth';
import { cfDeleteAccountData } from '../cloudflareApi';
import { loadAuthSdk, loadVaultV2Sync } from '../firebase';
import { REAUTH_REQUIRED_CODE, isRecentLogin } from './storeHelpers';

/**
 * Deletes the user's Cloudflare D1 + R2 data first (after confirming recent Firebase Auth),
 * then deletes the Firebase Auth account and clears owner-scoped local cache/outbox.
 */
export async function deleteCloudAccountAndData(params: {
  user: FirebaseUser;
  initialToken: string | null;
  password?: string;
}): Promise<string> {
  const { user, password } = params;

  // 1. Re-authenticate FIRST before deleting any Cloudflare data or the Auth account.
  const { EmailAuthProvider, deleteUser, reauthenticateWithCredential } = await loadAuthSdk();
  if (password && password.length > 0 && user.email) {
    const credential = EmailAuthProvider.credential(user.email, password);
    await reauthenticateWithCredential(user, credential);
  } else if (!isRecentLogin(user)) {
    const err = new Error(
      'Please enter your password to confirm account deletion before any data is removed.'
    ) as Error & { code?: string };
    err.code = REAUTH_REQUIRED_CODE;
    throw err;
  }

  // 2. Delete all Cloudflare R2 objects and D1 rows for this verified UID.
  await cfDeleteAccountData(user);

  // 3. Delete the Firebase Auth user and wipe owner-scoped local cache/outbox.
  const deletedUid = user.uid;
  await deleteUser(user);
  const { clearLocalV2Cache } = await loadVaultV2Sync();
  clearLocalV2Cache(deletedUid);
  return deletedUid;
}
