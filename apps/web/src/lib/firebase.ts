import { initializeApp, getApps, type FirebaseApp } from 'firebase/app';
import { getAuth, type Auth } from 'firebase/auth';
import { getFirestore, type Firestore } from 'firebase/firestore';
import { getStorage, type FirebaseStorage } from 'firebase/storage';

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
    '1:346494054346:web:d7e551beae7bc32717a933',
};

export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.projectId && firebaseConfig.appId
);

let appInstance: FirebaseApp | null = null;
let authInstance: Auth | null = null;
let dbInstance: Firestore | null = null;
let storageInstance: FirebaseStorage | null = null;

function ensureApp(): FirebaseApp | null {
  if (!isFirebaseConfigured) return null;
  if (!appInstance) {
    appInstance = getApps().length > 0 ? getApps()[0]! : initializeApp(firebaseConfig);
  }
  return appInstance;
}

export function getFirebaseAuth(): Auth | null {
  const app = ensureApp();
  if (!app) return null;
  if (!authInstance) {
    authInstance = getAuth(app);
  }
  return authInstance;
}

export function getFirebaseDb(): Firestore | null {
  const app = ensureApp();
  if (!app) return null;
  if (!dbInstance) {
    dbInstance = getFirestore(app, FIREBASE_DATABASE_ID);
  }
  return dbInstance;
}

export function getFirebaseStorage(): FirebaseStorage | null {
  const app = ensureApp();
  if (!app) return null;
  if (!storageInstance) {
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
