import { buildDemoSeed } from '../demoData';
import type { UserProfile } from '../types';
import type { DemoState, VaultData } from './types';

export const DEMO_STORAGE_KEY = 'billsafe_demo_state_v1';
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

export function saveDemoState(state: DemoState): void {
  try {
    localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(state));
  } catch (err) {
    const isQuota =
      err instanceof DOMException &&
      (err.name === 'QuotaExceededError' || err.name === 'NS_ERROR_DOM_QUOTA_REACHED');
    throw new Error(
      isQuota
        ? 'Browser storage is full. Export a ZIP backup or remove large files before saving.'
        : 'Could not save data to browser storage.'
    );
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

export function getSupabaseErrorCode(err: unknown): string {
  if (err && typeof err === 'object' && 'code' in err && typeof err.code === 'string') {
    return err.code;
  }
  return '';
}

export function isOfflineError(err: unknown): boolean {
  if (typeof navigator !== 'undefined' && !navigator.onLine) return true;
  if (err instanceof TypeError && /fetch|network/i.test(err.message)) return true;
  if (err instanceof Error && /failed to fetch|network/i.test(err.message)) return true;
  return false;
}

export function isRecentSignIn(lastSignInAt?: string | null): boolean {
  if (!lastSignInAt) return false;
  const parsed = Date.parse(lastSignInAt);
  if (!Number.isFinite(parsed)) return false;
  return Date.now() - parsed <= REAUTH_WINDOW_MS;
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
