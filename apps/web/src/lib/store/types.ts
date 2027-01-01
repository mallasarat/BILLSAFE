import type { VaultJsonBackup } from '../vaultBackup';
import type { RetrievedDocument } from '../documentRetrieval';
import type { BundledAttachmentFile, ClaimEvidenceZipResult, VaultZipExportResult } from '../zipExport';
import type {
  AssetRecord,
  AttachmentRecord,
  ClaimRecord,
  FeedbackEntry,
  LifecycleRecord,
  UserProfile,
} from '../types';

export interface VaultData {
  profile: UserProfile;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
}

export interface DemoState extends VaultData {
  signedIn: boolean;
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
    is_original?: boolean;
    digest_sha256?: string;
  };
  extraLifecycles?: Array<{
    kind: LifecycleRecord['kind'];
    title: string;
    due_date: string;
    repeat_interval_days: number | null;
    remind_days: number[];
  }>;
}

export interface RestoreBackupResult {
  addedAssets: number;
  addedAttachments: number;
  restoredFiles: number;
  missingFiles: number;
  failedFiles: number;
  skippedDuplicates: number;
  addedLifecycles: number;
  addedClaims: number;
}

export type SyncState =
  | 'local_demo'
  | 'saved_local'
  | 'pending'
  | 'syncing'
  | 'synced'
  | 'error';

export interface BillSafeContextValue {
  mode: 'supabase' | 'demo';
  syncProtocol: 'v2' | 'demo';
  syncState: SyncState;
  pendingOutboxCount: number;
  pendingAttachmentCount: number;
  lastSyncedAtIso: string | null;
  lastSyncError: string | null;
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
  retrySync: () => Promise<void>;
  addAsset: (input: AddAssetInput) => Promise<{ asset: AssetRecord; duplicateWarning: boolean }>;
  deleteAsset: (id: string) => Promise<void>;
  toggleLifecycleDone: (id: string) => Promise<void>;
  addLifecycle: (input: Omit<LifecycleRecord, 'id' | 'done_at' | 'last_completed_at'>) => Promise<void>;
  createClaim: (input: Omit<ClaimRecord, 'id' | 'created_at' | 'timeline_json' | 'tier'>) => Promise<ClaimRecord>;
  updateClaimStage: (id: string, stage: ClaimRecord['stage'], note?: string) => Promise<void>;
  updateProfile: (
    patch: Partial<Pick<UserProfile, 'email_reminders' | 'push_reminders' | 'default_remind_days' | 'timezone'>>
  ) => Promise<void>;
  rotateInboundToken: () => Promise<{ serverEnforced: boolean }>;
  exportVaultZip: () => Promise<VaultZipExportResult>;
  exportClaimEvidenceZip: (claimId: string) => Promise<ClaimEvidenceZipResult>;
  retrieveDocument: (attachment: AttachmentRecord) => Promise<RetrievedDocument | null>;
  restoreBackup: (
    backup: VaultJsonBackup,
    bundledFiles?: readonly BundledAttachmentFile[],
    missingFromArchive?: readonly string[]
  ) => Promise<RestoreBackupResult>;
  submitFeedback: (entry: FeedbackEntry) => Promise<void>;
  resetAndDeleteDemo: () => void;
}
