import type { FirebaseApp } from 'firebase/app';
import type { Auth } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import type { FirebaseStorage } from 'firebase/storage';

export const FIREBASE_DATABASE_ID =
  (import.meta.env.VITE_FIREBASE_DATABASE_ID as string | undefined) ||
  'ai-studio-billsafeindia-dc7f6de7-d923-4459-8001-8452a4cd8ec7';

export const FIREBASE_WEB_VAULT_COLLECTION = 'web_vault_states';
export const FIREBASE_ANDROID_VAULT_COLLECTION = 'vault_states';
export const FIREBASE_INBOUND_TOKENS_COLLECTION = 'inbound_tokens';
export const FIREBASE_FEEDBACK_COLLECTION = 'feedback';
export const FIREBASE_STORAGE_ROOT = 'billsafe-vault';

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
  storageBucket:
    (import.meta.env.VITE_FIREBASE_STORAGE_BUCKET as string | undefined) ||
    'direct-icon-tds98.firebasestorage.app',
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
let dbInstance: Firestore | null = null;
let storageInstance: FirebaseStorage | null = null;

let appSdkPromise: Promise<typeof import('firebase/app')> | null = null;
let authSdkPromise: Promise<typeof import('firebase/auth')> | null = null;
let firestoreSdkPromise: Promise<typeof import('firebase/firestore')> | null = null;
let storageSdkPromise: Promise<typeof import('firebase/storage')> | null = null;
let v2SyncPromise: Promise<typeof import('./vaultV2Sync')> | null = null;

export function loadAuthSdk() {
  if (!authSdkPromise) authSdkPromise = import('firebase/auth');
  return authSdkPromise;
}

export function loadFirestoreSdk() {
  if (!firestoreSdkPromise) firestoreSdkPromise = import('firebase/firestore');
  return firestoreSdkPromise;
}

export function loadStorageSdk() {
  if (!storageSdkPromise) storageSdkPromise = import('firebase/storage');
  return storageSdkPromise;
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
  const app = await ensureAppAsync();
  if (!app) return null;
  if (!authInstance) {
    const { getAuth } = await loadAuthSdk();
    authInstance = getAuth(app);
  }
  return authInstance;
}

export async function getFirebaseDbAsync(): Promise<Firestore | null> {
  const app = await ensureAppAsync();
  if (!app) return null;
  if (!dbInstance) {
    const { getFirestore } = await loadFirestoreSdk();
    dbInstance = getFirestore(app, FIREBASE_DATABASE_ID);
  }
  return dbInstance;
}

export async function getFirebaseStorageAsync(): Promise<FirebaseStorage | null> {
  const app = await ensureAppAsync();
  if (!app) return null;
  if (!storageInstance) {
    const { getStorage } = await loadStorageSdk();
    storageInstance = getStorage(app);
  }
  return storageInstance;
}

export function sanitizeStorageFileName(fileName: string): string {
  const trimmed = fileName.trim() || 'bill.bin';
  const dotIdx = trimmed.lastIndexOf('.');
  const baseRaw = dotIdx > 0 ? trimmed.slice(0, dotIdx) : trimmed;
  const extRaw =
    dotIdx > 0 && dotIdx < trimmed.length - 1
      ? `.${trimmed.slice(dotIdx + 1).toLowerCase().replace(/[^a-z0-9]/g, '')}`
      : '';
  const cleanBase =
    baseRaw
      .toLowerCase()
      .replace(/[^a-z0-9_-]+/g, '-')
      .replace(/^[-_]+|[-_]+$/g, '')
      .slice(0, 48) || 'bill';
  return `${cleanBase}${extRaw}`;
}
