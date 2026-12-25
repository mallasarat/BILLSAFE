import type { User as FirebaseUser } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import { buildDemoSeed } from '../demoData';
import {
  FIREBASE_INBOUND_TOKENS_COLLECTION,
  loadFirestoreSdk,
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
    // quota overflow fallback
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
      if (code === 'already-exists') continue;
      if (code === 'permission-denied') {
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
