import type { User as FirebaseUser } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import type { FirebaseStorage, StorageReference } from 'firebase/storage';
import { buildDemoSeed } from '../demoData';
import {
  FIREBASE_INBOUND_TOKENS_COLLECTION,
  loadFirestoreSdk,
  loadStorageSdk,
} from '../firebase';
import type { UserProfile } from '../types';
import type { DemoState, VaultData } from './types';

export const DEMO_STORAGE_KEY = 'billsafe_demo_state_v1';
export const MAX_FIRESTORE_STATE_CHARS = 950_000;
export const SCHEMA_VERSION = 1;
export const REAUTH_WINDOW_MS = 5 * 60 * 1000;
export const REAUTH_REQUIRED_CODE = 'billsafe/reauth-required';

export function loadDemoState(): DemoState {
  try {
    const raw = localStorage.getItem(DEMO_STORAGE_KEY);
    if (raw) {
      return JSON.parse(raw) as DemoState;
    }
  } catch {
    // ignore corrupt local state
  }
  return { ...buildDemoSeed(), signedIn: false };
}

export function saveDemoState(state: DemoState) {
  try {
    localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(state));
  } catch {
    // quota overflow fallback (skip large base64 data URLs if needed)
  }
}

export function generateInboundEmailToken(): string {
  const bytes = new Uint8Array(16); // 128-bit CSPRNG entropy
  if (typeof globalThis.crypto?.getRandomValues !== 'function') {
    throw new Error('Secure random generator is unavailable in this environment.');
  }
  globalThis.crypto.getRandomValues(bytes);
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `bs-${hex}`;
}

export function getFirebaseErrorCode(err: unknown): string {
  if (err && typeof err === 'object' && 'code' in err && typeof err.code === 'string') {
    return err.code;
  }
  return '';
}

export function isRecentLogin(user: FirebaseUser): boolean {
  const lastSignIn = user.metadata.lastSignInTime;
  if (!lastSignIn) return false;
  const parsed = Date.parse(lastSignIn);
  if (!Number.isFinite(parsed)) return false;
  return Date.now() - parsed <= REAUTH_WINDOW_MS;
}

export async function deleteStorageObjectSafe(storage: FirebaseStorage, path: string): Promise<void> {
  const { deleteObject, ref: storageRef } = await loadStorageSdk();
  try {
    await deleteObject(storageRef(storage, path));
  } catch (err) {
    if (getFirebaseErrorCode(err) === 'storage/object-not-found') {
      return;
    }
    throw err;
  }
}

export async function collectAllStorageRefs(ref: StorageReference): Promise<StorageReference[]> {
  const { listAll } = await loadStorageSdk();
  const listed = await listAll(ref);
  const nested = await Promise.all(listed.prefixes.map((prefix) => collectAllStorageRefs(prefix)));
  return [...listed.items, ...nested.flat()];
}

export function extractStoragePathsFromStateJson(raw: unknown): string[] {
  if (typeof raw !== 'string') return [];
  try {
    const parsed = JSON.parse(raw) as {
      attachments?: Array<{ storage_path?: unknown; remoteStoragePath?: unknown; cloudStoragePath?: unknown }>;
    };
    if (!Array.isArray(parsed.attachments)) return [];
    const paths: string[] = [];
    for (const att of parsed.attachments) {
      for (const candidate of [att.storage_path, att.remoteStoragePath, att.cloudStoragePath]) {
        if (typeof candidate === 'string' && candidate.trim()) {
          paths.push(candidate.trim());
        }
      }
    }
    return paths;
  } catch {
    return [];
  }
}

export async function claimUniqueInboundToken(
  db: Firestore,
  uid: string,
  previousToken?: string | null
): Promise<{ token: string; serverEnforced: boolean }> {
  const { doc, runTransaction, serverTimestamp } = await loadFirestoreSdk();
  for (let attempt = 0; attempt < 3; attempt++) {
    const candidate = generateInboundEmailToken();
    try {
      await runTransaction(db, async (tx) => {
        const tokenRef = doc(db, FIREBASE_INBOUND_TOKENS_COLLECTION, candidate);
        const existing = await tx.get(tokenRef);
        if (existing.exists()) {
          const conflict = new Error('Inbound token collision');
          (conflict as Error & { code?: string }).code = 'already-exists';
          throw conflict;
        }
        if (previousToken && previousToken !== candidate) {
          const prevRef = doc(db, FIREBASE_INBOUND_TOKENS_COLLECTION, previousToken);
          const prevSnap = await tx.get(prevRef);
          if (prevSnap.exists() && prevSnap.data().uid === uid) {
            tx.delete(prevRef);
          }
        }
        tx.set(tokenRef, {
          uid,
          createdAt: serverTimestamp(),
        });
      });
      return { token: candidate, serverEnforced: true };
    } catch (err) {
      const code = getFirebaseErrorCode(err);
      if (code === 'already-exists') {
        continue;
      }
      if (code === 'permission-denied') {
        // Firestore rules for inbound_tokens may not be deployed yet; keep CSPRNG token
        // so the user isn't blocked, and let caller warn the user.
        return { token: candidate, serverEnforced: false };
      }
      throw err;
    }
  }
  throw new Error('Could not allocate a unique inbound email token. Please retry.');
}

export function makeEmptyProfile(uid: string, email: string, token?: string): UserProfile {
  return {
    user_id: uid,
    email,
    inbound_email_token: token ?? generateInboundEmailToken(),
    last_verification_code: null,
    last_verification_at: null,
    plan_tier: 'free',
    email_reminders: true,
    push_reminders: false,
    default_remind_days: [30, 7, 1],
    timezone: 'Asia/Kolkata',
  };
}

export function makeEmptyCloudVault(uid: string, email: string): VaultData {
  return {
    profile: makeEmptyProfile(uid, email),
    assets: [],
    attachments: [],
    lifecycles: [],
    claims: [],
  };
}

export function stripDataUrlsForCloud(data: VaultData): VaultData {
  return {
    ...data,
    attachments: data.attachments.map(({ data_url: _omit, ...rest }) => rest),
  };
}
