import type { User as FirebaseUser } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { USERS_COLLECTION, VAULT_SUBCOLLECTIONS } from '@billsafe/core';
import {
  FIREBASE_ANDROID_VAULT_COLLECTION,
  FIREBASE_INBOUND_TOKENS_COLLECTION,
  FIREBASE_WEB_VAULT_COLLECTION,
  getFirebaseDbAsync,
  loadAuthSdk,
  loadFirestoreSdk,
  loadVaultV2Sync,
} from '../firebase';
import { cleanupSupabaseAccountFiles } from '../supabaseStorage';
import {
  MAX_FIRESTORE_STATE_CHARS,
  REAUTH_REQUIRED_CODE,
  SCHEMA_VERSION,
  getFirebaseErrorCode,
  isRecentLogin,
  makeEmptyCloudVault,
  stripDataUrlsForCloud,
} from './storeHelpers';
import type { VaultData } from './types';

export async function fetchLegacyCloudVault(db: Firestore, user: FirebaseUser): Promise<VaultData> {
  const { doc, getDoc } = await loadFirestoreSdk();
  const snap = await getDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, user.uid));
  if (!snap.exists()) {
    return makeEmptyCloudVault(user.uid, user.email ?? '');
  }
  const raw = snap.data().stateJson;
  if (typeof raw !== 'string') {
    throw new Error('Your cloud vault record is in an unexpected format.');
  }
  const parsed = JSON.parse(raw) as Partial<VaultData>;
  const fallback = makeEmptyCloudVault(user.uid, user.email ?? '');
  return {
    profile: parsed.profile
      ? {
          ...fallback.profile,
          ...parsed.profile,
          user_id: user.uid,
          email: user.email ?? parsed.profile.email,
        }
      : fallback.profile,
    assets: Array.isArray(parsed.assets) ? parsed.assets : [],
    attachments: Array.isArray(parsed.attachments) ? parsed.attachments : [],
    lifecycles: Array.isArray(parsed.lifecycles) ? parsed.lifecycles : [],
    claims: Array.isArray(parsed.claims) ? parsed.claims : [],
  };
}

export async function saveLegacyCloudVault(uid: string, next: VaultData): Promise<void> {
  const db = await getFirebaseDbAsync();
  if (!db) throw new Error('Firebase Firestore is not configured.');
  const { doc, serverTimestamp, setDoc } = await loadFirestoreSdk();
  const sanitized = stripDataUrlsForCloud(next);
  const encoded = JSON.stringify(sanitized);
  if (encoded.length > MAX_FIRESTORE_STATE_CHARS) {
    throw new Error('Vault data exceeds Firestore document size limit.');
  }
  await setDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, uid), {
    uid,
    stateJson: encoded,
    updatedAt: serverTimestamp(),
    schemaVersion: SCHEMA_VERSION,
  });
}

export async function deleteCloudAccountAndData(params: {
  user: FirebaseUser;
  initialToken: string | null;
  password?: string;
}): Promise<string> {
  const { user, initialToken, password } = params;

  // 1. Re-authenticate FIRST before deleting any Supabase files or Firestore records.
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

  // 2. Delete all bill files in Supabase Storage via `storage-cleanup` Edge Function.
  await cleanupSupabaseAccountFiles(user);

  // 3. Delete Firestore v2 + legacy records and release inbound token.
  const db = await getFirebaseDbAsync();
  let tokenToRelease: string | null = initialToken;
  if (db) {
    const { collection, deleteDoc, doc, getDoc, getDocs } = await loadFirestoreSdk();
    if (!tokenToRelease) {
      const snap = await getDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, user.uid));
      if (snap.exists()) {
        try {
          const parsed = JSON.parse(String(snap.data().stateJson ?? '{}')) as {
            profile?: { inbound_email_token?: string };
          };
          if (parsed.profile?.inbound_email_token) tokenToRelease = parsed.profile.inbound_email_token;
        } catch {
          // ignore
        }
      }
    }
    if (tokenToRelease) {
      try {
        await deleteDoc(doc(db, FIREBASE_INBOUND_TOKENS_COLLECTION, tokenToRelease));
      } catch (err) {
        if (getFirebaseErrorCode(err) !== 'permission-denied') throw err;
      }
    }
    for (const sub of Object.values(VAULT_SUBCOLLECTIONS)) {
      try {
        const subSnap = await getDocs(collection(db, USERS_COLLECTION, user.uid, sub));
        await Promise.all(subSnap.docs.map((d) => deleteDoc(d.ref)));
      } catch (err) {
        if (getFirebaseErrorCode(err) !== 'permission-denied') throw err;
      }
    }
    try {
      await deleteDoc(doc(db, USERS_COLLECTION, user.uid));
    } catch (err) {
      if (getFirebaseErrorCode(err) !== 'permission-denied') throw err;
    }
    await deleteDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, user.uid));
    await deleteDoc(doc(db, FIREBASE_ANDROID_VAULT_COLLECTION, user.uid));
  }

  // 4. Delete the Firebase Auth user and wipe owner-scoped local cache/outbox.
  const deletedUid = user.uid;
  await deleteUser(user);
  const { clearLocalV2Cache } = await loadVaultV2Sync();
  clearLocalV2Cache(deletedUid);
  return deletedUid;
}
