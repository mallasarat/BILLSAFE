import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import type { User as SupabaseUser } from '@supabase/supabase-js';
import {
  addDays,
  buildDuplicateInvoiceKey,
  createDefaultProfileDoc,
  getExtendedWarrantyCutoffRule,
  getTodayIso,
  validateGstin,
  type VaultV2Snapshot,
} from '@billsafe/core';
import { buildDemoSeed } from './demoData';
import {
  deleteBillFromSupabase,
  getSupabaseClient,
  uploadBillToSupabase,
} from './supabase';
import {
  applyWebViewToV2,
  diffV2Snapshots,
  enqueueOutboxMutations,
  flushOutbox,
  loadOutbox,
  loadV2VaultFromSupabase,
  saveLocalV2Cache,
  v2ToWebView,
  writeV2Mutations,
} from './vaultV2Sync';
import type { VaultJsonBackup } from './vaultBackup';
import {
  buildClaimEvidenceZipAsync,
  buildVaultExportZipAsync,
  type BundledAttachmentFile,
  type ClaimEvidenceZipResult,
  type VaultZipExportResult,
} from './zipExport';
import {
  clearAttachmentQueue,
  enqueueAttachmentUpload,
  flushAttachmentUploadQueue,
  loadAttachmentQueue,
  removeAttachmentFromQueue,
} from './attachmentQueue';
import { retrieveAttachmentDocument, type RetrievedDocument } from './documentRetrieval';
import { computeSha256Hex } from './fileDigest';
import {
  deleteLocalBlob,
  deleteOwnerLocalBlobs,
  getLocalBlob,
  putLocalBlob,
} from './localBlobStore';
import { dispatchDueWebNotifications } from './notifications';
import type {
  AssetRecord,
  AttachmentRecord,
  ClaimRecord,
  FeedbackEntry,
  LifecycleRecord,
  UserProfile,
} from './types';
import {
  claimUniqueInboundTokenSupabase,
  deleteCloudAccountAndData,
} from './store/cloudAccountOps';
import {
  DEMO_STORAGE_KEY,
  REAUTH_REQUIRED_CODE,
  generateInboundEmailToken,
  isOfflineError,
  loadDemoState,
  makeEmptyProfile,
  saveDemoState,
} from './store/storeHelpers';
import type {
  AddAssetInput,
  BillSafeContextValue,
  DemoState,
  RestoreBackupResult,
  SyncState,
  VaultData,
} from './store/types';

export { REAUTH_REQUIRED_CODE, generateInboundEmailToken };
export type { AddAssetInput };

const BillSafeContext = createContext<BillSafeContextValue | null>(null);

export function BillSafeProvider({ children }: { children: React.ReactNode }) {
  const [loading, setLoading] = useState(true);
  const [vaultLoaded, setVaultLoaded] = useState(false);
  const [vaultLoadError, setVaultLoadError] = useState<string | null>(null);
  const [demoState, setDemoState] = useState<DemoState>(() => loadDemoState());
  const demoStateRef = useRef<DemoState>(demoState);
  useEffect(() => {
    demoStateRef.current = demoState;
  }, [demoState]);
  const [sbUser, setSbUser] = useState<SupabaseUser | null>(null);
  const [sbVault, setSbVault] = useState<VaultData | null>(null);
  const [sbV2Snapshot, setSbV2Snapshot] = useState<VaultV2Snapshot | null>(null);
  const [syncState, setSyncState] = useState<SyncState>('local_demo');
  const [pendingOutboxCount, setPendingOutboxCount] = useState(0);
  const [pendingAttachmentCount, setPendingAttachmentCount] = useState(0);
  const [lastSyncedAtIso, setLastSyncedAtIso] = useState<string | null>(null);
  const [lastSyncError, setLastSyncError] = useState<string | null>(null);

  const usingSupabase = Boolean(sbUser);

  const syncPendingCounts = useCallback((uid: string) => {
    const outboxCount = loadOutbox(uid).length;
    const attCount = loadAttachmentQueue(uid).length;
    setPendingOutboxCount(outboxCount);
    setPendingAttachmentCount(attCount);
    return { outboxCount, attCount, total: outboxCount + attCount };
  }, []);

  const loadCloudVault = useCallback(async (user: SupabaseUser): Promise<void> => {
    setVaultLoadError(null);
    setSyncState('syncing');
    const supabase = getSupabaseClient();
    if (!supabase) {
      setVaultLoaded(false);
      setSyncState('error');
      setLastSyncError('Supabase is not configured.');
      setVaultLoadError('Supabase is not configured. Writes are paused to protect your data.');
      return;
    }

    try {
      // Resume queued attachment uploads first when online so storage_path pointers stay accurate.
      let uploadedPaths = new Map<string, string>();
      if (typeof navigator === 'undefined' || navigator.onLine) {
        const flushedAtts = await flushAttachmentUploadQueue({
          uid: user.id,
          readLocalBlob: (attId) => getLocalBlob(user.id, attId),
          uploadBlob: async (item, blob) => {
            const file = new Blob([blob.bytes.slice()], { type: blob.mimeType || item.mimeType });
            return uploadBillToSupabase(user, {
              assetId: item.assetId,
              attachmentId: item.attachmentId,
              fileName: item.fileName,
              mimeType: blob.mimeType || item.mimeType,
              file,
              sizeBytes: blob.bytes.byteLength,
            });
          },
        });
        uploadedPaths = flushedAtts.uploadedPaths;
        for (const orphanPath of flushedAtts.deletedDuringUploadPaths) {
          await deleteBillFromSupabase(user, orphanPath).catch(() => {});
        }
      }

      const v2 = await loadV2VaultFromSupabase({
        supabase,
        uid: user.id,
        email: user.email ?? '',
        generateInboundToken: generateInboundEmailToken,
      });

      let finalSnap = v2.snapshot;
      if (uploadedPaths.size > 0) {
        const patchedAtts = finalSnap.attachments.map((att) => {
          const uploadedPath = uploadedPaths.get(att.id);
          return uploadedPath ? { ...att, storagePath: uploadedPath } : att;
        });
        const { nextWithMeta, mutations } = diffV2Snapshots(finalSnap, {
          ...finalSnap,
          attachments: patchedAtts,
        });
        if (mutations.length > 0) {
          await writeV2Mutations(supabase, user.id, mutations).catch(() => {
            enqueueOutboxMutations(user.id, mutations);
          });
        }
        finalSnap = nextWithMeta;
        saveLocalV2Cache(user.id, finalSnap);
      }

      setSbV2Snapshot(finalSnap);
      setSbVault(v2ToWebView(finalSnap));
      setVaultLoaded(true);
      setVaultLoadError(null);
      const counts = syncPendingCounts(user.id);
      if (counts.total > 0) {
        setSyncState('pending');
        setLastSyncError(
          `${counts.total} pending backup item${counts.total === 1 ? '' : 's'} waiting for internet.`
        );
      } else {
        setSyncState('synced');
        setLastSyncedAtIso(new Date().toISOString());
        setLastSyncError(null);
      }
    } catch (err) {
      const message =
        err instanceof Error && err.message
          ? err.message
          : 'Could not load your cloud vault. Check your connection and retry.';
      setVaultLoaded(false);
      syncPendingCounts(user.id);
      setSyncState('error');
      setLastSyncError(message);
      setVaultLoadError(`${message} Saving is paused so existing cloud data cannot be overwritten.`);
    }
  }, [syncPendingCounts]);

  useEffect(() => {
    const supabase = getSupabaseClient();
    if (!supabase) {
      setLoading(false);
      return;
    }

    let cancelled = false;
    void supabase.auth.getSession().then(async ({ data }) => {
      if (cancelled) return;
      const user = data.session?.user ?? null;
      setSbUser(user);
      if (user) {
        await loadCloudVault(user);
      }
      if (!cancelled) setLoading(false);
    });

    const { data: subscription } = supabase.auth.onAuthStateChange((_event, session) => {
      const user = session?.user ?? null;
      setSbUser(user);
      if (user) {
        setLoading(true);
        void loadCloudVault(user).finally(() => {
          if (!cancelled) setLoading(false);
        });
      } else {
        setSbVault(null);
        setSbV2Snapshot(null);
        setVaultLoaded(false);
        setVaultLoadError(null);
        setPendingOutboxCount(0);
        setPendingAttachmentCount(0);
        setLastSyncedAtIso(null);
        setLastSyncError(null);
        setSyncState('local_demo');
        setLoading(false);
      }
    });

    return () => {
      cancelled = true;
      subscription.subscription.unsubscribe();
    };
  }, [loadCloudVault]);

  const retrySync = useCallback(async () => {
    if (!sbUser) return;
    const supabase = getSupabaseClient();
    if (!supabase) return;
    setSyncState('syncing');
    setLastSyncError(null);
    try {
      const attResult = await flushAttachmentUploadQueue({
        uid: sbUser.id,
        forceAll: true,
        readLocalBlob: (attId) => getLocalBlob(sbUser.id, attId),
        uploadBlob: async (item, blob) => {
          const file = new Blob([blob.bytes.slice()], { type: blob.mimeType || item.mimeType });
          return uploadBillToSupabase(sbUser, {
            assetId: item.assetId,
            attachmentId: item.attachmentId,
            fileName: item.fileName,
            mimeType: blob.mimeType || item.mimeType,
            file,
            sizeBytes: blob.bytes.byteLength,
          });
        },
      });
      if (attResult.deletedDuringUploadPaths.length > 0) {
        for (const orphanPath of attResult.deletedDuringUploadPaths) {
          await deleteBillFromSupabase(sbUser, orphanPath).catch(() => {});
        }
      }
      if (attResult.uploadedPaths.size > 0 && sbV2Snapshot) {
        const patchedAtts = sbV2Snapshot.attachments.map((att) => {
          const uploadedPath = attResult.uploadedPaths.get(att.id);
          return uploadedPath ? { ...att, storagePath: uploadedPath } : att;
        });
        const { nextWithMeta, mutations } = diffV2Snapshots(sbV2Snapshot, {
          ...sbV2Snapshot,
          attachments: patchedAtts,
        });
        if (mutations.length > 0) {
          await writeV2Mutations(supabase, sbUser.id, mutations).catch(() => {
            enqueueOutboxMutations(sbUser.id, mutations);
          });
        }
        saveLocalV2Cache(sbUser.id, nextWithMeta);
        setSbV2Snapshot(nextWithMeta);
        setSbVault(v2ToWebView(nextWithMeta));
      }
      await flushOutbox(supabase, sbUser.id);
      const counts = syncPendingCounts(sbUser.id);
      if (counts.total > 0) {
        setSyncState('pending');
        setLastSyncError(
          `${counts.total} item${counts.total === 1 ? '' : 's'} still waiting to back up.`
        );
      } else {
        await loadCloudVault(sbUser);
      }
    } catch (err) {
      const counts = syncPendingCounts(sbUser.id);
      const msg = err instanceof Error ? err.message : 'Backup failed. Retry when online.';
      setSyncState(isOfflineError(err) || counts.total > 0 ? 'pending' : 'error');
      setLastSyncError(msg);
    }
  }, [sbUser, sbV2Snapshot, syncPendingCounts, loadCloudVault]);

  // Flush owner-scoped offline outbox & attachment queue automatically when connectivity returns.
  useEffect(() => {
    if (!sbUser) return;
    const onOnline = () => {
      void retrySync();
    };
    const onOffline = () => {
      const counts = syncPendingCounts(sbUser.id);
      setSyncState(counts.total > 0 ? 'pending' : 'saved_local');
    };
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, [sbUser, retrySync, syncPendingCounts]);

  const enterDemoMode = useCallback(() => {
    setDemoState((prev) => {
      const next: DemoState = { ...prev, signedIn: true };
      saveDemoState(next);
      return next;
    });
  }, []);

  const signInWithEmail = useCallback(
    async (email: string, password: string) => {
      const supabase = getSupabaseClient();
      if (!supabase) throw new Error('Supabase Auth is not configured.');
      const { data, error } = await supabase.auth.signInWithPassword({
        email: email.trim(),
        password,
      });
      if (error || !data.user) {
        throw new Error(error?.message || 'Sign-in failed.');
      }
      setSbUser(data.user);
      await loadCloudVault(data.user);
    },
    [loadCloudVault]
  );

  const signUpWithEmail = useCallback(async (email: string, password: string) => {
    const supabase = getSupabaseClient();
    if (!supabase) throw new Error('Supabase Auth is not configured.');
    const cleanEmail = email.trim();
    const { data, error } = await supabase.auth.signUp({
      email: cleanEmail,
      password,
    });
    if (error || !data.user) {
      throw new Error(error?.message || 'Account creation failed.');
    }
    if (!data.session) {
      throw new Error(
        'Account created! Please check your email and click the confirmation link before signing in.'
      );
    }

    setSbUser(data.user);
    const token = generateInboundEmailToken();
    const profileDoc = createDefaultProfileDoc(data.user.id, data.user.email ?? cleanEmail, token);
    const empty: VaultData = {
      profile: makeEmptyProfile(data.user.id, data.user.email ?? cleanEmail, token),
      assets: [],
      attachments: [],
      lifecycles: [],
      claims: [],
    };
    try {
      await loadCloudVault(data.user);
    } catch {
      const snap: VaultV2Snapshot = {
        profile: profileDoc,
        assets: [],
        attachments: [],
        lifecycles: [],
        claims: [],
      };
      setSbV2Snapshot(snap);
      setSbVault(empty);
      saveLocalV2Cache(data.user.id, snap);
      setVaultLoaded(true);
      setVaultLoadError(null);
    }
  }, [loadCloudVault]);

  const resetPassword = useCallback(async (email: string) => {
    const supabase = getSupabaseClient();
    if (!supabase) throw new Error('Supabase Auth is not configured.');
    const { error } = await supabase.auth.resetPasswordForEmail(email.trim(), {
      redirectTo: `${window.location.origin}/auth`,
    });
    if (error) throw new Error(error.message);
  }, []);

  const signOut = useCallback(async () => {
    if (usingSupabase) {
      const supabase = getSupabaseClient();
      if (supabase) {
        await supabase.auth.signOut();
      }
      setSbUser(null);
      setSbVault(null);
      setSbV2Snapshot(null);
      setVaultLoaded(false);
      setVaultLoadError(null);
      return;
    }
    setDemoState((prev) => {
      const next = { ...prev, signedIn: false };
      saveDemoState(next);
      return next;
    });
  }, [usingSupabase]);

  const resetAndDeleteDemo = useCallback(() => {
    void deleteOwnerLocalBlobs(demoStateRef.current.profile.user_id);
    localStorage.removeItem(DEMO_STORAGE_KEY);
    setDemoState({ ...buildDemoSeed(), signedIn: false });
  }, []);

  const deleteAccountAndData = useCallback(
    async (password?: string) => {
      if (!usingSupabase || !sbUser) {
        resetAndDeleteDemo();
        return;
      }
      await deleteCloudAccountAndData({
        user: sbUser,
        password,
      });
      await deleteOwnerLocalBlobs(sbUser.id);
      clearAttachmentQueue(sbUser.id);
      setSbUser(null);
      setSbVault(null);
      setSbV2Snapshot(null);
      setVaultLoaded(false);
      setVaultLoadError(null);
    },
    [usingSupabase, sbUser, resetAndDeleteDemo]
  );

  const refreshData = useCallback(async () => {
    if (sbUser) {
      setLoading(true);
      await loadCloudVault(sbUser);
      setLoading(false);
      return;
    }
    setDemoState(loadDemoState());
  }, [sbUser, loadCloudVault]);

  const updateVault = useCallback(
    async (updater: (current: VaultData) => VaultData): Promise<VaultData> => {
      if (usingSupabase && sbUser) {
        if (!vaultLoaded || !sbVault || !sbV2Snapshot || vaultLoadError) {
          throw new Error(
            'Your cloud vault has not loaded safely yet. Please retry loading before making changes.'
          );
        }
        const supabase = getSupabaseClient();
        if (!supabase) throw new Error('Supabase is not configured.');
        const next = updater(sbVault);
        const nextV2Raw = applyWebViewToV2(sbV2Snapshot, next);
        const { nextWithMeta, mutations } = diffV2Snapshots(sbV2Snapshot, nextV2Raw);
        if (mutations.length > 0) {
          setSyncState('syncing');
          try {
            await writeV2Mutations(supabase, sbUser.id, mutations);
            const counts = syncPendingCounts(sbUser.id);
            if (counts.total > 0) {
              setSyncState('pending');
              setLastSyncError(
                `${counts.total} pending backup item${counts.total === 1 ? '' : 's'} waiting for internet.`
              );
            } else {
              setSyncState('synced');
              setLastSyncedAtIso(new Date().toISOString());
              setLastSyncError(null);
            }
          } catch (err) {
            if (isOfflineError(err)) {
              enqueueOutboxMutations(sbUser.id, mutations);
              const counts = syncPendingCounts(sbUser.id);
              setSyncState('pending');
              setLastSyncError(
                `Saved on this device. ${counts.total} item${counts.total === 1 ? '' : 's'} waiting for internet.`
              );
            } else {
              setSyncState('error');
              setLastSyncError(err instanceof Error ? err.message : 'Backup failed. Retry.');
              throw err;
            }
          }
        }
        saveLocalV2Cache(sbUser.id, nextWithMeta);
        setSbV2Snapshot(nextWithMeta);
        setSbVault(v2ToWebView(nextWithMeta));
        return next;
      }
      let nextVault: VaultData;
      const prevDemo = demoStateRef.current;
      const updated = updater(prevDemo);
      nextVault = updated;
      const next: DemoState = { ...updated, signedIn: prevDemo.signedIn };
      // Persist synchronously BEFORE mutating React state so failures never show fake success.
      saveDemoState(next);
      demoStateRef.current = next;
      setDemoState(next);
      return nextVault;
    },
    [usingSupabase, sbUser, sbVault, sbV2Snapshot, vaultLoaded, vaultLoadError]
  );

  const activeVault: VaultData =
    usingSupabase && sbVault
      ? sbVault
      : usingSupabase && sbUser
        ? {
            profile: {
              user_id: sbUser.id,
              email: sbUser.email ?? '',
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
        duplicateKey &&
          activeVault.assets.some((a) => a.duplicate_key && a.duplicate_key === duplicateKey)
      );

      const userId = usingSupabase && sbUser ? sbUser.id : demoState.profile.user_id;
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
      let digestSha256: string | undefined = input.attachment?.digest_sha256;
      const attId = `att-${crypto.randomUUID()}`;
      if (input.attachment) {
        const rawBytes = new Uint8Array(await input.attachment.file.arrayBuffer());
        if (!digestSha256) {
          digestSha256 = (await computeSha256Hex(rawBytes)) ?? undefined;
        }
        // Persist original bytes in both demo and synced modes, before metadata or any upload.
        const savedLocally = await putLocalBlob({
          ownerUid: userId,
          attachmentId: attId,
          fileName: input.attachment.file_name,
          mimeType: input.attachment.mime_type,
          bytes: rawBytes,
        });
        if (!savedLocally) {
          throw new Error('Could not save this invoice file on your device storage. Free up browser space and try again.');
        }
        if (usingSupabase && sbUser) {
          try {
            storagePath = await uploadBillToSupabase(sbUser, {
              assetId: asset.id,
              attachmentId: attId,
              fileName: input.attachment.file_name,
              mimeType: input.attachment.mime_type,
              file: input.attachment.file,
              sizeBytes: rawBytes.byteLength,
            });
          } catch (err) {
            const reason = err instanceof Error ? err.message : 'Upload interrupted';
            enqueueAttachmentUpload(
              {
                ownerUid: sbUser.id,
                assetId: asset.id,
                attachmentId: attId,
                fileName: input.attachment.file_name,
                mimeType: input.attachment.mime_type,
                sizeBytes: rawBytes.byteLength,
              },
              reason
            );
            syncPendingCounts(sbUser.id);
            setSyncState('pending');
            setLastSyncError(
              isOfflineError(err)
                ? 'File saved on this device. Waiting for internet to back up.'
                : `File saved locally. Backup queued to retry (${reason}).`
            );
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
              data_url: undefined,
              storage_path: storagePath,
              digest_sha256: digestSha256,
              is_original: input.attachment.is_original ?? true,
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
        const cutoffRule = getExtendedWarrantyCutoffRule({
          category: asset.category,
          brand: asset.brand,
          warrantyMonths: asset.warranty_months,
        });
        if (cutoffRule) {
          const cutoffDate = addDays(asset.purchase_date, cutoffRule.days);
          if (cutoffDate > getTodayIso(new Date(), activeVault.profile.timezone)) {
            newLcs.push({
              id: `lc-${crypto.randomUUID()}`,
              asset_id: asset.id,
              kind: 'extended_warranty_cutoff',
              title: `${cutoffRule.label} — ${asset.name}`,
              due_date: cutoffDate,
              repeat_interval_days: null,
              last_completed_at: null,
              remind_days: [30, 7, 1],
              done_at: null,
            });
          }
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

      try {
        await updateVault((prev) => ({
          ...prev,
          assets: [asset, ...prev.assets],
          attachments: [...newAtts, ...prev.attachments],
          lifecycles: [...newLcs, ...prev.lifecycles],
        }));
      } catch (err) {
        if (usingSupabase && sbUser) {
          if (storagePath) {
            await deleteBillFromSupabase(sbUser, storagePath).catch(() => {
              // Best-effort cleanup if database persistence fails after file upload.
            });
          }
          if (input.attachment) {
            await deleteLocalBlob(sbUser.id, attId);
            removeAttachmentFromQueue(sbUser.id, [attId]);
            syncPendingCounts(sbUser.id);
          }
        }
        if (!usingSupabase && input.attachment) await deleteLocalBlob(userId, attId);
        throw err;
      }

      return { asset, duplicateWarning };
    },
    [activeVault, usingSupabase, sbUser, demoState.profile.user_id, updateVault, syncPendingCounts]
  );

  const deleteAsset = useCallback(
    async (id: string) => {
      if (usingSupabase && sbUser) {
        if (!vaultLoaded || !sbVault || vaultLoadError) {
          throw new Error(
            'Your cloud vault has not loaded safely yet. Please retry loading before deleting items.'
          );
        }
        const attIds = sbVault.attachments.filter((a) => a.asset_id === id).map((a) => a.id);
        for (const attId of attIds) {
          await deleteLocalBlob(sbUser.id, attId);
        }
        removeAttachmentFromQueue(sbUser.id, attIds);
        syncPendingCounts(sbUser.id);
        const paths = sbVault.attachments
          .filter(
            (a) => a.asset_id === id && typeof a.storage_path === 'string' && a.storage_path.trim()
          )
          .map((a) => a.storage_path!.trim());
        for (const path of paths) {
          try {
            await deleteBillFromSupabase(sbUser, path);
          } catch {
            // Proceed to tombstone metadata even if remote file was already removed
          }
        }
      }
      if (!usingSupabase) {
        const snapshot = demoStateRef.current;
        for (const att of snapshot.attachments.filter(a => a.asset_id === id)) {
          await deleteLocalBlob(snapshot.profile.user_id, att.id);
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
    [usingSupabase, sbUser, sbVault, vaultLoaded, vaultLoadError, updateVault]
  );

  const toggleLifecycleDone = useCallback(
    async (id: string) => {
      const nowIso = new Date().toISOString();
      const today = getTodayIso(new Date(), activeVault.profile.timezone);
      await updateVault((prev) => ({
        ...prev,
        lifecycles: prev.lifecycles.map((l) => {
          if (l.id !== id) return l;
          if (l.repeat_interval_days && !l.done_at) {
            return {
              ...l,
              due_date: addDays(today, l.repeat_interval_days),
              last_completed_at: nowIso,
            };
          }
          return { ...l, done_at: l.done_at ? null : nowIso };
        }),
      }));
    },
    [activeVault.profile.timezone, updateVault]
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
    async (
      input: Omit<ClaimRecord, 'id' | 'created_at' | 'timeline_json' | 'tier'>
    ): Promise<ClaimRecord> => {
      const today = getTodayIso(new Date(), activeVault.profile.timezone);
      const timeline = [
        { date: today, note: `Claim opened at ${input.stage.toUpperCase()} stage.` },
      ];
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
    [activeVault.profile.timezone, updateVault]
  );

  const updateClaimStage = useCallback(
    async (id: string, stage: ClaimRecord['stage'], note?: string) => {
      const today = getTodayIso(new Date(), activeVault.profile.timezone);
      await updateVault((prev) => {
        const current = prev.claims.find((c) => c.id === id);
        if (!current) return prev;
        const timeline = [
          ...current.timeline_json,
          { date: today, note: note || `Moved to ${stage.toUpperCase()} stage.` },
        ];
        return {
          ...prev,
          claims: prev.claims.map((c) => (c.id === id ? { ...c, stage, timeline_json: timeline } : c)),
        };
      });
    },
    [activeVault.profile.timezone, updateVault]
  );

  const updateProfile = useCallback(
    async (
      patch: Partial<
        Pick<UserProfile, 'email_reminders' | 'push_reminders' | 'default_remind_days' | 'timezone'>
      >
    ) => {
      await updateVault((prev) => ({ ...prev, profile: { ...prev.profile, ...patch } }));
    },
    [updateVault]
  );

  const rotateInboundToken = useCallback(async (): Promise<{ serverEnforced: boolean }> => {
    let nextToken = generateInboundEmailToken();
    let serverEnforced = false;
    if (usingSupabase && sbUser) {
      const claimed = await claimUniqueInboundTokenSupabase(sbUser.id);
      nextToken = claimed.token;
      serverEnforced = claimed.serverEnforced;
    }
    await updateVault((prev) => ({
      ...prev,
      profile: { ...prev.profile, inbound_email_token: nextToken, last_verification_code: null },
    }));
    return { serverEnforced };
  }, [usingSupabase, sbUser, updateVault]);

  const retrieveDocument = useCallback(
    async (attachment: AttachmentRecord): Promise<RetrievedDocument | null> =>
      retrieveAttachmentDocument({
        attachment,
        ownerUid: usingSupabase && sbUser ? sbUser.id : demoState.profile.user_id,
        supabaseUser: usingSupabase && sbUser ? sbUser : null,
      }),
    [usingSupabase, sbUser, demoState.profile.user_id]
  );

  const exportVaultZip = useCallback(async (): Promise<VaultZipExportResult> => {
    const data = {
      profile: activeVault.profile,
      assets: activeVault.assets,
      attachments: activeVault.attachments,
      lifecycles: activeVault.lifecycles,
      claims: activeVault.claims,
    };
    return buildVaultExportZipAsync(data, retrieveDocument);
  }, [activeVault, retrieveDocument]);

  const exportClaimEvidenceZip = useCallback(
    async (claimId: string): Promise<ClaimEvidenceZipResult> => {
      const claim = activeVault.claims.find((c) => c.id === claimId);
      const asset = activeVault.assets.find((a) => a.id === claim?.asset_id);
      if (!claim || !asset) {
        throw new Error('Claim or product record not found.');
      }
      const linked = activeVault.attachments.filter((a) => a.asset_id === asset.id);
      return buildClaimEvidenceZipAsync({
        claim,
        asset,
        attachments: linked,
        resolveAttachmentBytes: retrieveDocument,
      });
    },
    [activeVault, retrieveDocument]
  );

  const restoreBackup = useCallback(
    async (
      backup: VaultJsonBackup,
      bundledFiles: readonly BundledAttachmentFile[] = [],
      missingFromArchive: readonly string[] = []
    ): Promise<RestoreBackupResult> => {
      const currentSnap = usingSupabase && sbVault ? sbVault : demoStateRef.current;
      const assetIds = new Set(currentSnap.assets.map((a) => a.id));
      const attIds = new Set(currentSnap.attachments.map((a) => a.id));
      const lcIds = new Set(currentSnap.lifecycles.map((l) => l.id));
      const claimIds = new Set(currentSnap.claims.map((c) => c.id));

      const newAssets = backup.assets.filter((a) => !assetIds.has(a.id));
      const rawNewAtts = backup.attachments.filter((a) => !attIds.has(a.id));
      const newLcs = backup.lifecycles.filter((l) => !lcIds.has(l.id));
      const newClaims = backup.claims.filter((c) => !claimIds.has(c.id));

      const skippedDuplicates =
        backup.assets.length -
        newAssets.length +
        (backup.attachments.length - rawNewAtts.length) +
        (backup.lifecycles.length - newLcs.length) +
        (backup.claims.length - newClaims.length);

      const fileByAttId = new Map<string, BundledAttachmentFile>();
      for (const f of bundledFiles) {
        if (f.attachmentId) fileByAttId.set(f.attachmentId, f);
      }

      let restoredFiles = 0;
      let failedFiles = 0;
      const preparedAttachments: AttachmentRecord[] = [];

      for (const att of rawNewAtts) {
        const bundled = fileByAttId.get(att.id);
        if (bundled) {
          if (att.digest_sha256 && (await computeSha256Hex(bundled.bytes)) !== att.digest_sha256.toLowerCase()) {
            failedFiles += 1;
            preparedAttachments.push({ ...att, storage_path: undefined, data_url: undefined });
            continue;
          }
          if (usingSupabase && sbUser) {
            try {
              const blob = new Blob([bundled.bytes.slice()], {
                type: bundled.mimeType || att.mime_type,
              });
              const storagePath = await uploadBillToSupabase(sbUser, {
                assetId: att.asset_id,
                attachmentId: att.id,
                fileName: bundled.fileName || att.file_name,
                mimeType: bundled.mimeType || att.mime_type,
                file: blob,
                sizeBytes: bundled.bytes.byteLength,
              });
              preparedAttachments.push({
                ...att,
                size_bytes: bundled.bytes.byteLength,
                storage_path: storagePath,
                data_url: undefined,
              });
              restoredFiles += 1;
            } catch {
              failedFiles += 1;
              preparedAttachments.push({ ...att, storage_path: undefined, data_url: undefined });
            }
          } else {
            const restored = await putLocalBlob({
              ownerUid: currentSnap.profile.user_id,
              attachmentId: att.id,
              fileName: bundled.fileName || att.file_name,
              mimeType: bundled.mimeType || att.mime_type,
              bytes: bundled.bytes,
            });
            preparedAttachments.push({
              ...att,
              size_bytes: bundled.bytes.byteLength,
              data_url: undefined,
              storage_path: undefined,
            });
            if (restored) restoredFiles += 1;
            else failedFiles += 1;
          }
        } else {
          // Never keep another user's foreign storage_path pointer.
          preparedAttachments.push({
            ...att,
            storage_path: undefined,
          });
        }
      }

      await updateVault((prev) => ({
        ...prev,
        assets: [...prev.assets, ...newAssets],
        attachments: [...prev.attachments, ...preparedAttachments],
        lifecycles: [...prev.lifecycles, ...newLcs],
        claims: [...prev.claims, ...newClaims],
      }));

      return {
        addedAssets: newAssets.length,
        addedAttachments: preparedAttachments.length,
        restoredFiles,
        missingFiles: missingFromArchive.length,
        failedFiles,
        skippedDuplicates,
        addedLifecycles: newLcs.length,
        addedClaims: newClaims.length,
      };
    },
    [usingSupabase, sbUser, sbVault, updateVault]
  );

  useEffect(() => {
    if (!vaultLoaded || !activeVault.profile.push_reminders) return;
    dispatchDueWebNotifications(activeVault.profile, activeVault.lifecycles);
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') {
        dispatchDueWebNotifications(activeVault.profile, activeVault.lifecycles);
      }
    };
    // Re-check hourly while tab stays open across a midnight date boundary.
    const intervalId = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        dispatchDueWebNotifications(activeVault.profile, activeVault.lifecycles);
      }
    }, 60 * 60 * 1000);
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => {
      window.clearInterval(intervalId);
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [vaultLoaded, activeVault.profile, activeVault.lifecycles]);

  const submitFeedback = useCallback(
    async (entry: FeedbackEntry) => {
      if (usingSupabase && sbUser) {
        const supabase = getSupabaseClient();
        if (supabase) {
          const { error } = await supabase.from('feedback').insert({
            user_id: sbUser.id,
            category: entry.category,
            page_path: entry.page_path.slice(0, 200),
            message: entry.message.slice(0, 2000),
          });
          if (error) throw new Error(error.message);
          return;
        }
      }
      let existing: unknown[] = [];
      try {
        const raw = JSON.parse(localStorage.getItem('billsafe_demo_feedback') ?? '[]');
        if (Array.isArray(raw)) existing = raw;
      } catch {
        existing = [];
      }
      existing.push({ ...entry, created_at: new Date().toISOString() });
      localStorage.setItem('billsafe_demo_feedback', JSON.stringify(existing));
    },
    [usingSupabase, sbUser]
  );

  const value = useMemo<BillSafeContextValue>(
    () => ({
      mode: usingSupabase ? 'supabase' : 'demo',
      syncProtocol: usingSupabase ? 'v2' : 'demo',
      syncState: usingSupabase ? syncState : 'local_demo',
      pendingOutboxCount: usingSupabase ? pendingOutboxCount : 0,
      pendingAttachmentCount: usingSupabase ? pendingAttachmentCount : 0,
      lastSyncedAtIso: usingSupabase ? lastSyncedAtIso : null,
      lastSyncError: usingSupabase ? lastSyncError : null,
      loading,
      vaultLoaded: usingSupabase ? vaultLoaded : true,
      vaultLoadError: usingSupabase ? vaultLoadError : null,
      isAuthenticated: usingSupabase ? true : demoState.signedIn,
      profile: usingSupabase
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
      retrySync,
      addAsset,
      deleteAsset,
      toggleLifecycleDone,
      addLifecycle,
      createClaim,
      updateClaimStage,
      updateProfile,
      rotateInboundToken,
      exportVaultZip,
      exportClaimEvidenceZip,
      retrieveDocument,
      restoreBackup,
      submitFeedback,
      resetAndDeleteDemo,
    }),
    [
      usingSupabase,
      syncState,
      pendingOutboxCount,
      pendingAttachmentCount,
      lastSyncedAtIso,
      lastSyncError,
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
      retrySync,
      addAsset,
      deleteAsset,
      toggleLifecycleDone,
      addLifecycle,
      createClaim,
      updateClaimStage,
      updateProfile,
      rotateInboundToken,
      exportVaultZip,
      exportClaimEvidenceZip,
      retrieveDocument,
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

