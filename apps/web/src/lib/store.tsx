import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  createUserWithEmailAndPassword,
  deleteUser,
  onAuthStateChanged,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signOut as firebaseSignOut,
  type User as FirebaseUser,
} from 'firebase/auth';
import {
  addDoc,
  collection,
  deleteDoc,
  doc,
  getDoc,
  serverTimestamp,
  setDoc,
} from 'firebase/firestore';
import { ref as storageRef, uploadBytes } from 'firebase/storage';
import { addDays, buildDuplicateInvoiceKey, getTodayIstIso, validateGstin } from '@billsafe/core';
import { buildDemoSeed } from './demoData';
import {
  FIREBASE_FEEDBACK_COLLECTION,
  FIREBASE_STORAGE_ROOT,
  FIREBASE_WEB_VAULT_COLLECTION,
  getFirebaseAuth,
  getFirebaseDb,
  getFirebaseStorage,
  sanitizeStorageFileName,
} from './firebase';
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

function makeEmptyProfile(uid: string, email: string): UserProfile {
  return {
    user_id: uid,
    email,
    inbound_email_token: `bs-${uid.slice(0, 8).toLowerCase()}`,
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
  loading: boolean;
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
  deleteAccountAndData: () => Promise<void>;
  refreshData: () => Promise<void>;
  addAsset: (input: AddAssetInput) => Promise<{ asset: AssetRecord; duplicateWarning: boolean }>;
  deleteAsset: (id: string) => Promise<void>;
  toggleLifecycleDone: (id: string) => Promise<void>;
  addLifecycle: (input: Omit<LifecycleRecord, 'id' | 'done_at' | 'last_completed_at'>) => Promise<void>;
  createClaim: (input: Omit<ClaimRecord, 'id' | 'created_at' | 'timeline_json' | 'tier'>) => Promise<ClaimRecord>;
  updateClaimStage: (id: string, stage: ClaimRecord['stage'], note?: string) => Promise<void>;
  updateProfile: (patch: Partial<Pick<UserProfile, 'email_reminders' | 'push_reminders' | 'default_remind_days'>>) => Promise<void>;
  rotateInboundToken: () => Promise<void>;
  submitFeedback: (entry: FeedbackEntry) => Promise<void>;
  resetAndDeleteDemo: () => void;
}

const BillSafeContext = createContext<BillSafeContextValue | null>(null);

export function BillSafeProvider({ children }: { children: React.ReactNode }) {
  const [loading, setLoading] = useState(true);
  const [demoState, setDemoState] = useState<DemoState>(() => loadDemoState());
  const [fbUser, setFbUser] = useState<FirebaseUser | null>(null);
  const [fbVault, setFbVault] = useState<VaultData | null>(null);

  const usingFirebase = Boolean(fbUser);

  const loadCloudVault = useCallback(async (user: FirebaseUser) => {
    const db = getFirebaseDb();
    const fallback = makeEmptyCloudVault(user.uid, user.email ?? '');
    if (!db) {
      setFbVault(fallback);
      return;
    }

    try {
      const snap = await getDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, user.uid));
      if (snap.exists()) {
        const raw = snap.data().stateJson;
        if (typeof raw === 'string') {
          const parsed = JSON.parse(raw) as Partial<VaultData>;
          setFbVault({
            profile: parsed.profile ? { ...fallback.profile, ...parsed.profile, user_id: user.uid, email: user.email ?? parsed.profile.email } : fallback.profile,
            assets: Array.isArray(parsed.assets) ? parsed.assets : [],
            attachments: Array.isArray(parsed.attachments) ? parsed.attachments : [],
            lifecycles: Array.isArray(parsed.lifecycles) ? parsed.lifecycles : [],
            claims: Array.isArray(parsed.claims) ? parsed.claims : [],
          });
          return;
        }
      }
      setFbVault(fallback);
    } catch {
      setFbVault(fallback);
    }
  }, []);

  const persistCloudVault = useCallback(async (uid: string, next: VaultData) => {
    const db = getFirebaseDb();
    if (!db) throw new Error('Firebase Firestore is not configured.');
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
    const auth = getFirebaseAuth();
    if (!auth) {
      setLoading(false);
      return;
    }
    const unsub = onAuthStateChanged(auth, async (user) => {
      setFbUser(user);
      if (user) {
        await loadCloudVault(user);
      } else {
        setFbVault(null);
      }
      setLoading(false);
    });
    return () => unsub();
  }, [loadCloudVault]);

  const enterDemoMode = useCallback(() => {
    setDemoState((prev) => {
      const next: DemoState = { ...prev, signedIn: true };
      saveDemoState(next);
      return next;
    });
  }, []);

  const signInWithEmail = useCallback(async (email: string, password: string) => {
    const auth = getFirebaseAuth();
    if (!auth) throw new Error('Firebase Auth is not configured.');
    const cred = await signInWithEmailAndPassword(auth, email.trim(), password);
    setFbUser(cred.user);
    await loadCloudVault(cred.user);
  }, [loadCloudVault]);

  const signUpWithEmail = useCallback(async (email: string, password: string) => {
    const auth = getFirebaseAuth();
    if (!auth) throw new Error('Firebase Auth is not configured.');
    const cred = await createUserWithEmailAndPassword(auth, email.trim(), password);
    setFbUser(cred.user);
    const empty = makeEmptyCloudVault(cred.user.uid, cred.user.email ?? email.trim());
    setFbVault(empty);
    await persistCloudVault(cred.user.uid, empty);
  }, [persistCloudVault]);

  const resetPassword = useCallback(async (email: string) => {
    const auth = getFirebaseAuth();
    if (!auth) throw new Error('Firebase Auth is not configured.');
    await sendPasswordResetEmail(auth, email.trim());
  }, []);

  const signOut = useCallback(async () => {
    if (usingFirebase) {
      const auth = getFirebaseAuth();
      if (auth) await firebaseSignOut(auth);
      setFbUser(null);
      setFbVault(null);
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

  const deleteAccountAndData = useCallback(async () => {
    if (!usingFirebase || !fbUser) {
      resetAndDeleteDemo();
      return;
    }
    const db = getFirebaseDb();
    if (db) {
      await deleteDoc(doc(db, FIREBASE_WEB_VAULT_COLLECTION, fbUser.uid));
    }
    await deleteUser(fbUser);
    setFbUser(null);
    setFbVault(null);
  }, [usingFirebase, fbUser, resetAndDeleteDemo]);

  const refreshData = useCallback(async () => {
    if (fbUser) {
      await loadCloudVault(fbUser);
      return;
    }
    setDemoState(loadDemoState());
  }, [fbUser, loadCloudVault]);

  const updateVault = useCallback(
    async (updater: (current: VaultData) => VaultData): Promise<VaultData> => {
      if (usingFirebase && fbUser) {
        const base = fbVault ?? makeEmptyCloudVault(fbUser.uid, fbUser.email ?? '');
        const next = updater(base);
        setFbVault(next);
        await persistCloudVault(fbUser.uid, next);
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
    [usingFirebase, fbUser, fbVault, persistCloudVault, demoState]
  );

  const activeVault: VaultData = usingFirebase && fbVault
    ? fbVault
    : usingFirebase && fbUser
      ? makeEmptyCloudVault(fbUser.uid, fbUser.email ?? '')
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
        const storage = getFirebaseStorage();
        if (storage && input.attachment.size_bytes <= 10 * 1024 * 1024) {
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
      await updateVault((prev) => ({
        ...prev,
        assets: prev.assets.filter((a) => a.id !== id),
        attachments: prev.attachments.filter((a) => a.asset_id !== id),
        lifecycles: prev.lifecycles.filter((l) => l.asset_id !== id),
        claims: prev.claims.filter((c) => c.asset_id !== id),
      }));
    },
    [updateVault]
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

  const rotateInboundToken = useCallback(async () => {
    const token = `bs-${Math.random().toString(36).slice(2, 12)}`;
    await updateVault((prev) => ({
      ...prev,
      profile: { ...prev.profile, inbound_email_token: token, last_verification_code: null },
    }));
  }, [updateVault]);

  const submitFeedback = useCallback(
    async (entry: FeedbackEntry) => {
      if (usingFirebase && fbUser) {
        const db = getFirebaseDb();
        if (db) {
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
      loading,
      isAuthenticated: usingFirebase ? true : demoState.signedIn,
      profile: usingFirebase ? activeVault.profile : demoState.signedIn ? demoState.profile : null,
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
      submitFeedback,
      resetAndDeleteDemo,
    }),
    [
      usingFirebase,
      loading,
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
