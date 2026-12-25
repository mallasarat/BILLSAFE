import type { FirebaseApp } from 'firebase/app';
import type { Auth } from 'firebase/auth';

const firebaseConfig = {
  apiKey:
    (import.meta.env.VITE_FIREBASE_API_KEY as string | undefined) ||
    'AIzaSyBPcgIz-ytJFWmD_NCiaCDs1KxCCt1TX4A',
  authDomain:
    (import.meta.env.VITE_FIREBASE_AUTH_DOMAIN as string | undefined) ||
    'direct-icon-tds98.firebaseapp.com',
  projectId:
    (import.meta.env.VITE_FIREBASE_PROJECT_ID as string | undefined) ||
    'direct-icon-tds98',
  messagingSenderId:
    (import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID as string | undefined) ||
    '346494054346',
  appId:
    (import.meta.env.VITE_FIREBASE_APP_ID as string | undefined) ||
    '1:346494054346:web:79fe8b84bc4104cc17a933',
};

export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.projectId && firebaseConfig.appId
);

let appInstance: FirebaseApp | null = null;
let authInstance: Auth | null = null;

let appSdkPromise: Promise<typeof import('firebase/app')> | null = null;
let authSdkPromise: Promise<typeof import('firebase/auth')> | null = null;
let v2SyncPromise: Promise<typeof import('./vaultV2Sync')> | null = null;

/** Firebase is used strictly for Authentication; vault data & files live on Cloudflare D1 + R2. */
export function loadAuthSdk() {
  if (!authSdkPromise) authSdkPromise = import('firebase/auth');
  return authSdkPromise;
}

export function loadVaultV2Sync() {
  if (!v2SyncPromise) v2SyncPromise = import('./vaultV2Sync');
  return v2SyncPromise;
}

async function ensureAppAsync(): Promise<FirebaseApp | null> {
  if (!isFirebaseConfigured) return null;
  if (!appSdkPromise) appSdkPromise = import('firebase/app');
  const { initializeApp, getApps } = await appSdkPromise;
  if (!appInstance) {
    appInstance = getApps().length > 0 ? getApps()[0]! : initializeApp(firebaseConfig);
  }
  return appInstance;
}

export async function getFirebaseAuthAsync(): Promise<Auth | null> {
  if (authInstance) return authInstance;
  const app = await ensureAppAsync();
  if (!app) return null;
  const { getAuth } = await loadAuthSdk();
  authInstance = getAuth(app);
  return authInstance;
}
