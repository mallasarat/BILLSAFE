import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { User as FirebaseUser } from 'firebase/auth';
import type { Firestore } from 'firebase/firestore';
import type { FirebaseStorage, StorageReference } from 'firebase/storage';
import {
  USERS_COLLECTION,
  VAULT_SUBCOLLECTIONS,
  addDays,
  buildDuplicateInvoiceKey,
  createDefaultProfileDoc,
  getTodayIstIso,
  validateGstin,
  type VaultV2Snapshot,
} from '@billsafe/core';
import { buildDemoSeed } from './demoData';
import {
  FIREBASE_ANDROID_VAULT_COLLECTION,
  FIREBASE_FEEDBACK_COLLECTION,
  FIREBASE_INBOUND_TOKENS_COLLECTION,
  FIREBASE_STORAGE_ROOT,
  FIREBASE_WEB_VAULT_COLLECTION,
  getFirebaseAuthAsync,
  getFirebaseDbAsync,
  getFirebaseStorageAsync,
  loadAuthSdk,
  loadFirestoreSdk,
  loadStorageSdk,
  loadVaultV2Sync,
  sanitizeStorageFileName,
} from './firebase';
import type { VaultJsonBackup } from './vaultBackup';
import { dispatchDueWebNotifications } from './notifications';
import type {
  AssetRecord,
  AttachmentRecord,
  ClaimRecord,
  FeedbackEntry,
  LifecycleRecord,
  UserProfile,
} from './types';

const DEMO_STORAGE_KEY = 'billsafe_demo_state_v1';
const MAX_FIRESTORE_STATE_CHARS = 950_000;
const SCHEMA_VERSION = 1;

interface VaultData {
  profile: UserProfile;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
}

interface DemoState extends VaultData {
  signedIn: boolean;
}

function loadDemoState(): DemoState {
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

function saveDemoState(state: DemoState) {
  try {
    localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(state));
  } catch {
    // quota overflow fallback (skip large base64 data URLs if needed)
  }
}

const REAUTH_WINDOW_MS = 5 * 60 * 1000;
export const REAUTH_REQUIRED_CODE = 'billsafe/reauth-required';

export function generateInboundEmailToken(): string {
  const bytes = new Uint8Array(16); // 128-bit CSPRNG entropy
  if (typeof globalThis.crypto?.getRandomValues !== 'function') {
    throw new Error('Secure random generator is unavailable in this environment.');
  }
  globalThis.crypto.getRandomValues(bytes);
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `bs-${hex}`;
}

function getFirebaseErrorCode(err: unknown): string {
  if (err && typeof err === 'object' && 'code' in err && typeof err.code === 'string') {
    return err.code;
  }
  return '';
}

function isRecentLogin(user: FirebaseUser): boolean {
  const lastSignIn = user.metadata.lastSignInTime;
  if (!lastSignIn) return false;
  const parsed = Date.parse(lastSignIn);
  if (!Number.isFinite(parsed)) return false;
  return Date.now() - parsed <= REAUTH_WINDOW_MS;
}

async function deleteStorageObjectSafe(storage: FirebaseStorage, path: string): Promise<void> {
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

async function collectAllStorageRefs(ref: StorageReference): Promise<StorageReference[]> {
  const { listAll } = await loadStorageSdk();
  const listed = await listAll(ref);
  const nested = await Promise.all(listed.prefixes.map((prefix) => collectAllStorageRefs(prefix)));
  return [...listed.items, ...nested.flat()];
}

function extractStoragePathsFromStateJson(raw: unknown): string[] {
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

async function claimUniqueInboundToken(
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

function makeEmptyProfile(uid: string, email: string, token?: string): UserProfile {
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

function makeEmptyCloudVault(uid: string, email: string): VaultData {
  return {
    profile: makeEmptyProfile(uid, email),
    assets: [],
    attachments: [],
    lifecycles: [],
    claims: [],
  };
}

function stripDataUrlsForCloud(data: VaultData): VaultData {
  return {
    ...data,
    attachments: data.attachments.map(({ data_url: _omit, ...rest }) => rest),
  };
}

export interface AddAssetInput {
  name: string;
  brand: string | null;
  category: AssetRecord['category'];
  seller_name: string | null;
  invoice_number: string | null;
  gstin: string | null;
  purchase_date: string | null;
  amount_paise: number;
  warranty_months: number;
  warranty_expires_on: string | null;
  expected_lifespan_months: number;
  serial_number: string | null;
  ingest_source: AssetRecord['ingest_source'];
  notes: string | null;
  attachment?: {
    file: File | Blob;
    file_name: string;
    mime_type: string;
    size_bytes: number;
    data_url?: string;
    extracted_text?: string;
  };
  extraLifecycles?: Array<{
    kind: LifecycleRecord['kind'];
    title: string;
    due_date: string;
    repeat_interval_days: number | null;
    remind_days: number[];
  }>;
}

interface BillSafeContextValue {
  mode: 'firebase' | 'demo';
  syncProtocol: 'v2' | 'legacy_fallback' | 'demo';
  loading: boolean;
  vaultLoaded: boolean;
  vaultLoadError: string | null;
  isAuthenticated: boolean;
  profile: UserProfile | null;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
  enterDemoMode: () => void;
  signInWithEmail: (email: string, password: string) => Promise<void>;
  signUpWithEmail: (email: string, password: string) => Promise<void>;
  resetPassword: (email: string) => Promise<void>;
  signOut: () => Promise<void>;
  deleteAccountAndData: (password?: string) => Promise<void>;
  refreshData: () => Promise<void>;
  addAsset: (input: AddAssetInput) => Promise<{ asset: AssetRecord; duplicateWarning: boolean }>;
  deleteAsset: (id: string) => Promise<void>;
  toggleLifecycleDone: (id: string) => Promise<void>;
  addLifecycle: (input: Omit<LifecycleRecord, 'id' | 'done_at' | 'last_completed_at'>) => Promise<void>;
  createClaim: (input: Omit<ClaimRecord, 'id' | 'created_at' | 'timeline_json' | 'tier'>) => Promise<ClaimRecord>;
  updateClaimStage: (id: string, stage: ClaimRecord['stage'], note?: string) => Promise<void>;
  updateProfile: (patch: Partial<Pick<UserProfile, 'email_reminders' | 'push_reminders' | 'default_remind_days'>>) => Promise<void>;
  rotateInboundToken: () => Promise<{ serverEnforced: boolean }>;
  restoreBackup: (backup: VaultJsonBackup) => Promise<{ addedAssets: number; addedLifecycles: number; addedClaims: number }>;
  submitFeedback: (entry: FeedbackEntry) => Promise<void>;
  resetAndDeleteDemo: () => void;
}

const BillSafeContext = createContext<BillSafeContextValue | null>(null);

export function BillSafeProvider({ children }: { children: React.ReactNode }) {
  const [loading, setLoading] = useState(true);
  const [vaultLoaded, setVaultLoaded] = useState(false);
  const [vaultLoadError, setVaultLoadError] = useState<string | null>(null);
  const [syncProtocol, setSyncProtocol] = useState<'v2' | 'legacy_fallback'>('v2');
  const [demoState, setDemoState] = useState<DemoState>(() => loadDemoState());
  const [fbUser, setFbUser] = useState<FirebaseUser | null>(null);
  const [fbVault, setFbVault] = useState<VaultData | null>(null);
  const [fbV2Snapshot, setFbV2Snapshot] = useState<VaultV2Snapshot | null>(null);

  const usingFirebase = Boolean(fbUser);

  const loadLegacyCloudVault = useCallback(async (db: Firestore, user: FirebaseUser): Promise<void> => {
    const { doc, getDoc } = await loadFirestoreSdk();
    const snap = await getDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, user.uid));
    if (snap.exists()) {
      const raw = snap.data().stateJson;
      if (typeof raw !== 'string') {
        throw new Error('Your cloud vault record is in an unexpected format.');
      }
      const parsed = JSON.parse(raw) as Partial<VaultData>;
      const fallback = makeEmptyCloudVault(user.uid, user.email ?? '');
      setFbVault({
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
      });
      setFbV2Snapshot(null);
      setSyncProtocol('legacy_fallback');
      setVaultLoaded(true);
      setVaultLoadError(null);
      return;
    }

    const fresh = makeEmptyCloudVault(user.uid, user.email ?? '');
    setFbVault(fresh);
    setFbV2Snapshot(null);
    setSyncProtocol('legacy_fallback');
    setVaultLoaded(true);
    setVaultLoadError(null);
  }, []);

  const loadCloudVault = useCallback(async (user: FirebaseUser): Promise<void> => {
    setVaultLoadError(null);
    const db = await getFirebaseDbAsync();
    if (!db) {
      setVaultLoaded(false);
      setVaultLoadError('Cloud database is not configured. Writes are paused to protect your data.');
      return;
    }

    try {
      const { loadOrMigrateV2Vault, v2ToWebView } = await loadVaultV2Sync();
      const v2 = await loadOrMigrateV2Vault({
        db,
        uid: user.uid,
        email: user.email ?? '',
        generateInboundToken: generateInboundEmailToken,
      });
      setFbV2Snapshot(v2.snapshot);
      setFbVault(v2ToWebView(v2.snapshot));
      setSyncProtocol('v2');
      setVaultLoaded(true);
      setVaultLoadError(null);
      return;
    } catch (err) {
      const code = getFirebaseErrorCode(err);
      // Until updated Firestore rules for users/{uid} are deployed, fall back safely
      // to legacy web_vault_states/{uid} without overwriting any data.
      if (code === 'permission-denied') {
        try {
          await loadLegacyCloudVault(db, user);
          return;
        } catch (legacyErr) {
          const msg =
            legacyErr instanceof Error && legacyErr.message
              ? legacyErr.message
              : 'Could not load your cloud vault.';
          setVaultLoaded(false);
          setVaultLoadError(`${msg} Saving is paused so existing cloud data cannot be overwritten.`);
          return;
        }
      }
      const message =
        err instanceof Error && err.message
          ? err.message
          : 'Could not load your cloud vault. Check your connection and retry.';
      setVaultLoaded(false);
      setVaultLoadError(`${message} Saving is paused so existing cloud data cannot be overwritten.`);
    }
  }, [loadLegacyCloudVault]);

  const persistCloudVault = useCallback(async (uid: string, next: VaultData) => {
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
  }, []);

  useEffect(() => {
    let cancelled = false;
    let unsub: (() => void) | null = null;
    void (async () => {
      const auth = await getFirebaseAuthAsync();
      if (cancelled) return;
      if (!auth) {
        setLoading(false);
        return;
      }
      const { onAuthStateChanged } = await loadAuthSdk();
      if (cancelled) return;
      unsub = onAuthStateChanged(auth, async (user) => {
        setFbUser(user);
        if (user) {
          setLoading(true);
          await loadCloudVault(user);
        } else {
          setFbVault(null);
          setFbV2Snapshot(null);
          setVaultLoaded(false);
          setVaultLoadError(null);
        }
        setLoading(false);
      });
    })();
    return () => {
      cancelled = true;
      unsub?.();
    };
  }, [loadCloudVault]);

  // Flush owner-scoped offline outbox automatically when connectivity returns.
  useEffect(() => {
    if (!fbUser || syncProtocol !== 'v2') return;
    const onOnline = () => {
      void (async () => {
        const db = await getFirebaseDbAsync();
        if (!db) return;
        const { flushOutbox } = await loadVaultV2Sync();
        await flushOutbox(db, fbUser.uid);
      })().catch(() => {
        // Leave queued for the next retry/refresh
      });
    };
    window.addEventListener('online', onOnline);
    return () => window.removeEventListener('online', onOnline);
  }, [fbUser, syncProtocol]);

  const enterDemoMode = useCallback(() => {
    setDemoState((prev) => {
      const next: DemoState = { ...prev, signedIn: true };
      saveDemoState(next);
      return next;
    });
  }, []);

  const signInWithEmail = useCallback(async (email: string, password: string) => {
    const auth = await getFirebaseAuthAsync();
    if (!auth) throw new Error('Firebase Auth is not configured.');
    const { signInWithEmailAndPassword } = await loadAuthSdk();
    const cred = await signInWithEmailAndPassword(auth, email.trim(), password);
    setFbUser(cred.user);
    await loadCloudVault(cred.user);
  }, [loadCloudVault]);

  const signUpWithEmail = useCallback(async (email: string, password: string) => {
    const auth = await getFirebaseAuthAsync();
    if (!auth) throw new Error('Firebase Auth is not configured.');
    const db = await getFirebaseDbAsync();
    const { createUserWithEmailAndPassword } = await loadAuthSdk();
    const cred = await createUserWithEmailAndPassword(auth, email.trim(), password);
    setFbUser(cred.user);
    let token = generateInboundEmailToken();
    if (db) {
      try {
        const claimed = await claimUniqueInboundToken(db, cred.user.uid, null);
        token = claimed.token;
      } catch {
        // Keep generated CSPRNG token if registry write is unavailable
      }
    }
    const cleanEmail = cred.user.email ?? email.trim();
    const empty: VaultData = {
      profile: makeEmptyProfile(cred.user.uid, cleanEmail, token),
      assets: [],
      attachments: [],
      lifecycles: [],
      claims: [],
    };
    if (db) {
      try {
        const { writeV2Mutations, saveLocalV2Cache } = await loadVaultV2Sync();
        const profileDoc = createDefaultProfileDoc(cred.user.uid, cleanEmail, token);
        await writeV2Mutations(db, cred.user.uid, [
          { subcollection: 'profile', id: cred.user.uid, payload: profileDoc, queuedAtMs: Date.now() },
        ]);
        const snap: VaultV2Snapshot = {
          profile: profileDoc,
          assets: [],
          attachments: [],
          lifecycles: [],
          claims: [],
          analyzedProducts: [],
        };
        setFbV2Snapshot(snap);
        setFbVault(empty);
        setSyncProtocol('v2');
        saveLocalV2Cache(cred.user.uid, snap);
        setVaultLoaded(true);
        setVaultLoadError(null);
        return;
      } catch (err) {
        if (getFirebaseErrorCode(err) !== 'permission-denied') throw err;
      }
    }
    await persistCloudVault(cred.user.uid, empty);
    setFbV2Snapshot(null);
    setSyncProtocol('legacy_fallback');
    setFbVault(empty);
    setVaultLoaded(true);
    setVaultLoadError(null);
  }, [persistCloudVault]);

  const resetPassword = useCallback(async (email: string) => {
    const auth = await getFirebaseAuthAsync();
    if (!auth) throw new Error('Firebase Auth is not configured.');
    const { sendPasswordResetEmail } = await loadAuthSdk();
    await sendPasswordResetEmail(auth, email.trim());
  }, []);

  const signOut = useCallback(async () => {
    if (usingFirebase) {
      const auth = await getFirebaseAuthAsync();
      if (auth) {
        const { signOut: firebaseSignOut } = await loadAuthSdk();
        await firebaseSignOut(auth);
      }
      setFbUser(null);
      setFbVault(null);
      setFbV2Snapshot(null);
      setVaultLoaded(false);
      setVaultLoadError(null);
      return;
    }
    setDemoState((prev) => {
      const next = { ...prev, signedIn: false };
      saveDemoState(next);
      return next;
    });
  }, [usingFirebase]);

  const resetAndDeleteDemo = useCallback(() => {
    localStorage.removeItem(DEMO_STORAGE_KEY);
    setDemoState({ ...buildDemoSeed(), signedIn: false });
  }, []);

  const deleteAccountAndData = useCallback(async (password?: string) => {
    if (!usingFirebase || !fbUser) {
      resetAndDeleteDemo();
      return;
    }

    // 1. Re-authenticate FIRST before deleting any files or database records.
    const { EmailAuthProvider, deleteUser, reauthenticateWithCredential } = await loadAuthSdk();
    if (password && password.length > 0 && fbUser.email) {
      const credential = EmailAuthProvider.credential(fbUser.email, password);
      await reauthenticateWithCredential(fbUser, credential);
    } else if (!isRecentLogin(fbUser)) {
      const err = new Error(
        'Please enter your password to confirm account deletion before any data is removed.'
      ) as Error & { code?: string };
      err.code = REAUTH_REQUIRED_CODE;
      throw err;
    }

    const db = await getFirebaseDbAsync();
    const storage = await getFirebaseStorageAsync();
    const pathsToDelete = new Set<string>();
    let tokenToRelease: string | null = fbVault?.profile.inbound_email_token ?? null;

    // 2. Gather storage paths from both web and Android vault docs before deleting metadata.
    if (db) {
      const { doc, getDoc } = await loadFirestoreSdk();
      for (const col of [FIREBASE_WEB_VAULT_COLLECTION, FIREBASE_ANDROID_VAULT_COLLECTION]) {
        const snap = await getDoc(doc(db, col, fbUser.uid));
        if (snap.exists()) {
          const raw = snap.data().stateJson;
          for (const path of extractStoragePathsFromStateJson(raw)) {
            pathsToDelete.add(path);
          }
          if (col === FIREBASE_WEB_VAULT_COLLECTION && !tokenToRelease && typeof raw === 'string') {
            try {
              const parsed = JSON.parse(raw) as { profile?: { inbound_email_token?: string } };
              if (parsed.profile?.inbound_email_token) {
                tokenToRelease = parsed.profile.inbound_email_token;
              }
            } catch {
              // ignore unparseable JSON while still deleting storage prefix + doc
            }
          }
        }
      }
    }

    // 3. Delete all Firebase Storage objects belonging to this user.
    if (storage) {
      const { ref: storageRef } = await loadStorageSdk();
      try {
        const prefixRefs = await collectAllStorageRefs(
          storageRef(storage, `${FIREBASE_STORAGE_ROOT}/${fbUser.uid}`)
        );
        for (const item of prefixRefs) {
          pathsToDelete.add(item.fullPath);
        }
      } catch (err) {
        const code = getFirebaseErrorCode(err);
        if (code !== 'storage/object-not-found' && code !== 'storage/bucket-not-found') {
          throw new Error(
            'Could not verify stored bill files for deletion. No account data was deleted.'
          );
        }
      }

      for (const path of pathsToDelete) {
        if (!path.startsWith(`${FIREBASE_STORAGE_ROOT}/${fbUser.uid}/`)) continue;
        await deleteStorageObjectSafe(storage, path);
      }
    }

    // 4. Release inbound email token mapping (best-effort until rules are deployed) and delete v2 + legacy docs.
    if (db) {
      const { collection, deleteDoc, doc, getDocs } = await loadFirestoreSdk();
      if (tokenToRelease) {
        try {
          await deleteDoc(doc(db, FIREBASE_INBOUND_TOKENS_COLLECTION, tokenToRelease));
        } catch (err) {
          if (getFirebaseErrorCode(err) !== 'permission-denied') {
            throw err;
          }
        }
      }
      for (const sub of Object.values(VAULT_SUBCOLLECTIONS)) {
        try {
          const subSnap = await getDocs(collection(db, USERS_COLLECTION, fbUser.uid, sub));
          await Promise.all(subSnap.docs.map((d) => deleteDoc(d.ref)));
        } catch (err) {
          if (getFirebaseErrorCode(err) !== 'permission-denied') {
            throw err;
          }
        }
      }
      try {
        await deleteDoc(doc(db, USERS_COLLECTION, fbUser.uid));
      } catch (err) {
        if (getFirebaseErrorCode(err) !== 'permission-denied') {
          throw err;
        }
      }
      await deleteDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, fbUser.uid));
      await deleteDoc(doc(db, FIREBASE_ANDROID_VAULT_COLLECTION, fbUser.uid));
    }

    // 5. Delete the Firebase Auth user and wipe owner-scoped local cache/outbox.
    const deletedUid = fbUser.uid;
    await deleteUser(fbUser);
    const { clearLocalV2Cache } = await loadVaultV2Sync();
    clearLocalV2Cache(deletedUid);
    setFbUser(null);
    setFbVault(null);
    setFbV2Snapshot(null);
    setVaultLoaded(false);
    setVaultLoadError(null);
  }, [usingFirebase, fbUser, fbVault, resetAndDeleteDemo]);

  const refreshData = useCallback(async () => {
    if (fbUser) {
      setLoading(true);
      await loadCloudVault(fbUser);
      setLoading(false);
      return;
    }
    setDemoState(loadDemoState());
  }, [fbUser, loadCloudVault]);

  const updateVault = useCallback(
    async (updater: (current: VaultData) => VaultData): Promise<VaultData> => {
      if (usingFirebase && fbUser) {
        if (!vaultLoaded || !fbVault || vaultLoadError) {
          throw new Error(
            'Your cloud vault has not loaded safely yet. Please retry loading before making changes.'
          );
        }
        const next = updater(fbVault);
        if (syncProtocol === 'v2' && fbV2Snapshot) {
          const db = await getFirebaseDbAsync();
          if (!db) throw new Error('Firebase Firestore is not configured.');
          const {
            applyWebViewToV2,
            diffV2Snapshots,
            enqueueOutboxMutations,
            saveLocalV2Cache,
            v2ToWebView,
            writeV2Mutations,
          } = await loadVaultV2Sync();
          const nextV2Raw = applyWebViewToV2(fbV2Snapshot, next);
          const { nextWithMeta, mutations } = diffV2Snapshots(fbV2Snapshot, nextV2Raw);
          if (mutations.length > 0) {
            try {
              await writeV2Mutations(db, fbUser.uid, mutations);
            } catch (err) {
              if (getFirebaseErrorCode(err) === 'unavailable' || !navigator.onLine) {
                enqueueOutboxMutations(fbUser.uid, mutations);
              } else {
                throw err;
              }
            }
          }
          saveLocalV2Cache(fbUser.uid, nextWithMeta);
          setFbV2Snapshot(nextWithMeta);
          setFbVault(v2ToWebView(nextWithMeta));
          return next;
        }
        await persistCloudVault(fbUser.uid, next);
        setFbVault(next);
        return next;
      }
      let nextVault: VaultData = demoState;
      setDemoState((prev) => {
        const updated = updater(prev);
        nextVault = updated;
        const next: DemoState = { ...updated, signedIn: prev.signedIn };
        saveDemoState(next);
        return next;
      });
      return nextVault;
    },
    [
      usingFirebase,
      fbUser,
      fbVault,
      fbV2Snapshot,
      syncProtocol,
      vaultLoaded,
      vaultLoadError,
      persistCloudVault,
      demoState,
    ]
  );

  const activeVault: VaultData = usingFirebase && fbVault
    ? fbVault
    : usingFirebase && fbUser
      ? {
          profile: {
            user_id: fbUser.uid,
            email: fbUser.email ?? '',
            inbound_email_token: '',
            last_verification_code: null,
            last_verification_at: null,
            plan_tier: 'free',
            email_reminders: true,
            push_reminders: false,
            default_remind_days: [30, 7, 1],
            timezone: 'Asia/Kolkata',
          },
          assets: [],
          attachments: [],
          lifecycles: [],
          claims: [],
        }
      : demoState;

  const addAsset = useCallback(
    async (input: AddAssetInput): Promise<{ asset: AssetRecord; duplicateWarning: boolean }> => {
      const gstinCheck = input.gstin ? validateGstin(input.gstin) : null;
      const duplicateKey = buildDuplicateInvoiceKey({
        sellerName: input.seller_name,
        invoiceNumber: input.invoice_number,
        purchaseDate: input.purchase_date,
      });

      const duplicateWarning = Boolean(
        duplicateKey && activeVault.assets.some((a) => a.duplicate_key && a.duplicate_key === duplicateKey)
      );

      const userId = usingFirebase && fbUser ? fbUser.uid : demoState.profile.user_id;
      const asset: AssetRecord = {
        id: `asset-${crypto.randomUUID()}`,
        user_id: userId,
        name: input.name,
        brand: input.brand,
        category: input.category,
        seller_name: input.seller_name,
        invoice_number: input.invoice_number,
        duplicate_key: duplicateKey,
        gstin: gstinCheck?.normalized || null,
        gstin_valid: Boolean(gstinCheck?.valid),
        purchase_date: input.purchase_date,
        amount_paise: input.amount_paise,
        warranty_months: input.warranty_months,
        warranty_expires_on: input.warranty_expires_on,
        expected_lifespan_months: input.expected_lifespan_months,
        serial_number: input.serial_number,
        ingest_source: input.ingest_source,
        notes: input.notes,
        created_at: new Date().toISOString(),
      };

      let storagePath: string | undefined;
      const attId = `att-${crypto.randomUUID()}`;
      if (usingFirebase && fbUser && input.attachment) {
        const storage = await getFirebaseStorageAsync();
        if (storage && input.attachment.size_bytes <= 10 * 1024 * 1024) {
          const { ref: storageRef, uploadBytes } = await loadStorageSdk();
          const safeName = sanitizeStorageFileName(input.attachment.file_name);
          const candidatePath = `${FIREBASE_STORAGE_ROOT}/${fbUser.uid}/${asset.id}/${attId}-${safeName}`;
          try {
            await uploadBytes(storageRef(storage, candidatePath), input.attachment.file, {
              contentType: input.attachment.mime_type,
            });
            storagePath = candidatePath;
          } catch {
            // Storage bucket may not be initialized yet; keep metadata synced in Firestore
          }
        }
      }

      const newAtts: AttachmentRecord[] = input.attachment
        ? [
            {
              id: attId,
              asset_id: asset.id,
              file_name: input.attachment.file_name,
              mime_type: input.attachment.mime_type,
              size_bytes: input.attachment.size_bytes,
              data_url: usingFirebase ? undefined : input.attachment.data_url,
              storage_path: storagePath,
              kind: 'invoice',
              created_at: new Date().toISOString(),
            },
          ]
        : [];

      const newLcs: LifecycleRecord[] = [];
      if (asset.warranty_expires_on) {
        newLcs.push({
          id: `lc-${crypto.randomUUID()}`,
          asset_id: asset.id,
          kind: 'warranty',
          title: `${asset.name} warranty expires`,
          due_date: asset.warranty_expires_on,
          repeat_interval_days: null,
          last_completed_at: null,
          remind_days: activeVault.profile.default_remind_days,
          done_at: null,
        });
      }
      if (asset.purchase_date) {
        const d300 = addDays(asset.purchase_date, 300);
        if (d300 > getTodayIstIso()) {
          newLcs.push({
            id: `lc-${crypto.randomUUID()}`,
            asset_id: asset.id,
            kind: 'extended_warranty_cutoff',
            title: `Extended warranty cutoff (Day 300) — ${asset.name}`,
            due_date: d300,
            repeat_interval_days: null,
            last_completed_at: null,
            remind_days: [30, 7, 1],
            done_at: null,
          });
        }
      }
      for (const ex of input.extraLifecycles ?? []) {
        newLcs.push({
          id: `lc-${crypto.randomUUID()}`,
          asset_id: asset.id,
          kind: ex.kind,
          title: ex.title,
          due_date: ex.due_date,
          repeat_interval_days: ex.repeat_interval_days,
          last_completed_at: null,
          remind_days: ex.remind_days,
          done_at: null,
        });
      }

      await updateVault((prev) => ({
        ...prev,
        assets: [asset, ...prev.assets],
        attachments: [...newAtts, ...prev.attachments],
        lifecycles: [...newLcs, ...prev.lifecycles],
      }));

      return { asset, duplicateWarning };
    },
    [activeVault, usingFirebase, fbUser, demoState.profile.user_id, updateVault]
  );

  const deleteAsset = useCallback(
    async (id: string) => {
      if (usingFirebase && fbUser) {
        if (!vaultLoaded || !fbVault || vaultLoadError) {
          throw new Error(
            'Your cloud vault has not loaded safely yet. Please retry loading before deleting items.'
          );
        }
        const storage = await getFirebaseStorageAsync();
        const paths = fbVault.attachments
          .filter((a) => a.asset_id === id && typeof a.storage_path === 'string' && a.storage_path.trim())
          .map((a) => a.storage_path!.trim());
        if (storage && paths.length > 0) {
          for (const path of paths) {
            await deleteStorageObjectSafe(storage, path);
          }
        }
      }
      await updateVault((prev) => ({
        ...prev,
        assets: prev.assets.filter((a) => a.id !== id),
        attachments: prev.attachments.filter((a) => a.asset_id !== id),
        lifecycles: prev.lifecycles.filter((l) => l.asset_id !== id),
        claims: prev.claims.filter((c) => c.asset_id !== id),
      }));
    },
    [usingFirebase, fbUser, fbVault, vaultLoaded, vaultLoadError, updateVault]
  );

  const toggleLifecycleDone = useCallback(
    async (id: string) => {
      const nowIso = new Date().toISOString();
      await updateVault((prev) => ({
        ...prev,
        lifecycles: prev.lifecycles.map((l) => {
          if (l.id !== id) return l;
          if (l.repeat_interval_days && !l.done_at) {
            return {
              ...l,
              due_date: addDays(getTodayIstIso(), l.repeat_interval_days),
              last_completed_at: nowIso,
            };
          }
          return { ...l, done_at: l.done_at ? null : nowIso };
        }),
      }));
    },
    [updateVault]
  );

  const addLifecycle = useCallback(
    async (input: Omit<LifecycleRecord, 'id' | 'done_at' | 'last_completed_at'>) => {
      const created: LifecycleRecord = {
        ...input,
        id: `lc-${crypto.randomUUID()}`,
        last_completed_at: null,
        done_at: null,
      };
      await updateVault((prev) => ({ ...prev, lifecycles: [created, ...prev.lifecycles] }));
    },
    [updateVault]
  );

  const createClaim = useCallback(
    async (input: Omit<ClaimRecord, 'id' | 'created_at' | 'timeline_json' | 'tier'>): Promise<ClaimRecord> => {
      const timeline = [{ date: getTodayIstIso(), note: `Claim opened at ${input.stage.toUpperCase()} stage.` }];
      const claim: ClaimRecord = {
        ...input,
        id: `claim-${crypto.randomUUID()}`,
        tier: 'free',
        timeline_json: timeline,
        created_at: new Date().toISOString(),
      };
      await updateVault((prev) => ({ ...prev, claims: [claim, ...prev.claims] }));
      return claim;
    },
    [updateVault]
  );

  const updateClaimStage = useCallback(
    async (id: string, stage: ClaimRecord['stage'], note?: string) => {
      await updateVault((prev) => {
        const current = prev.claims.find((c) => c.id === id);
        if (!current) return prev;
        const timeline = [
          ...current.timeline_json,
          { date: getTodayIstIso(), note: note || `Moved to ${stage.toUpperCase()} stage.` },
        ];
        return {
          ...prev,
          claims: prev.claims.map((c) => (c.id === id ? { ...c, stage, timeline_json: timeline } : c)),
        };
      });
    },
    [updateVault]
  );

  const updateProfile = useCallback(
    async (patch: Partial<Pick<UserProfile, 'email_reminders' | 'push_reminders' | 'default_remind_days'>>) => {
      await updateVault((prev) => ({ ...prev, profile: { ...prev.profile, ...patch } }));
    },
    [updateVault]
  );

  const rotateInboundToken = useCallback(async (): Promise<{ serverEnforced: boolean }> => {
    let nextToken = generateInboundEmailToken();
    let serverEnforced = false;
    if (usingFirebase && fbUser) {
      const db = await getFirebaseDbAsync();
      if (db) {
        const claimed = await claimUniqueInboundToken(
          db,
          fbUser.uid,
          fbVault?.profile.inbound_email_token
        );
        nextToken = claimed.token;
        serverEnforced = claimed.serverEnforced;
      }
    }
    await updateVault((prev) => ({
      ...prev,
      profile: { ...prev.profile, inbound_email_token: nextToken, last_verification_code: null },
    }));
    return { serverEnforced };
  }, [usingFirebase, fbUser, fbVault?.profile.inbound_email_token, updateVault]);

  const restoreBackup = useCallback(
    async (backup: VaultJsonBackup) => {
      let addedAssets = 0;
      let addedLifecycles = 0;
      let addedClaims = 0;
      await updateVault((prev) => {
        const assetIds = new Set(prev.assets.map((a) => a.id));
        const attIds = new Set(prev.attachments.map((a) => a.id));
        const lcIds = new Set(prev.lifecycles.map((l) => l.id));
        const claimIds = new Set(prev.claims.map((c) => c.id));

        const newAssets = backup.assets.filter((a) => !assetIds.has(a.id));
        const newAtts = backup.attachments.filter((a) => !attIds.has(a.id));
        const newLcs = backup.lifecycles.filter((l) => !lcIds.has(l.id));
        const newClaims = backup.claims.filter((c) => !claimIds.has(c.id));

        addedAssets = newAssets.length;
        addedLifecycles = newLcs.length;
        addedClaims = newClaims.length;

        return {
          ...prev,
          assets: [...prev.assets, ...newAssets],
          attachments: [...prev.attachments, ...newAtts],
          lifecycles: [...prev.lifecycles, ...newLcs],
          claims: [...prev.claims, ...newClaims],
        };
      });
      return { addedAssets, addedLifecycles, addedClaims };
    },
    [updateVault]
  );

  useEffect(() => {
    if (!vaultLoaded || !activeVault.profile.push_reminders) return;
    dispatchDueWebNotifications(activeVault.profile, activeVault.lifecycles);
  }, [vaultLoaded, activeVault.profile, activeVault.lifecycles]);

  const submitFeedback = useCallback(
    async (entry: FeedbackEntry) => {
      if (usingFirebase && fbUser) {
        const db = await getFirebaseDbAsync();
        if (db) {
          const { addDoc, collection, serverTimestamp } = await loadFirestoreSdk();
          await addDoc(collection(db, FIREBASE_FEEDBACK_COLLECTION), {
            uid: fbUser.uid,
            category: entry.category,
            pagePath: entry.page_path.slice(0, 200),
            message: entry.message.slice(0, 2000),
            createdAt: serverTimestamp(),
          });
          return;
        }
      }
      const existing = JSON.parse(localStorage.getItem('billsafe_demo_feedback') ?? '[]') as unknown[];
      existing.push({ ...entry, created_at: new Date().toISOString() });
      localStorage.setItem('billsafe_demo_feedback', JSON.stringify(existing));
    },
    [usingFirebase, fbUser]
  );

  const value = useMemo<BillSafeContextValue>(
    () => ({
      mode: usingFirebase ? 'firebase' : 'demo',
      syncProtocol: usingFirebase ? syncProtocol : 'demo',
      loading,
      vaultLoaded: usingFirebase ? vaultLoaded : true,
      vaultLoadError: usingFirebase ? vaultLoadError : null,
      isAuthenticated: usingFirebase ? true : demoState.signedIn,
      profile: usingFirebase
        ? vaultLoaded
          ? activeVault.profile
          : null
        : demoState.signedIn
          ? demoState.profile
          : null,
      assets: activeVault.assets,
      attachments: activeVault.attachments,
      lifecycles: activeVault.lifecycles,
      claims: activeVault.claims,
      enterDemoMode,
      signInWithEmail,
      signUpWithEmail,
      resetPassword,
      signOut,
      deleteAccountAndData,
      refreshData,
      addAsset,
      deleteAsset,
      toggleLifecycleDone,
      addLifecycle,
      createClaim,
      updateClaimStage,
      updateProfile,
      rotateInboundToken,
      restoreBackup,
      submitFeedback,
      resetAndDeleteDemo,
    }),
    [
      usingFirebase,
      syncProtocol,
      loading,
      vaultLoaded,
      vaultLoadError,
      demoState,
      activeVault,
      enterDemoMode,
      signInWithEmail,
      signUpWithEmail,
      resetPassword,
      signOut,
      deleteAccountAndData,
      refreshData,
      addAsset,
      deleteAsset,
      toggleLifecycleDone,
      addLifecycle,
      createClaim,
      updateClaimStage,
      updateProfile,
      rotateInboundToken,
      restoreBackup,
      submitFeedback,
      resetAndDeleteDemo,
    ]
  );

  return <BillSafeContext.Provider value={value}>{children}</BillSafeContext.Provider>;
}

export function useBillSafe() {
  const ctx = useContext(BillSafeContext);
  if (!ctx) throw new Error('useBillSafe must be used inside BillSafeProvider');
  return ctx;
}
