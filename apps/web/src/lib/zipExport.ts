import { normalizeAttachmentDigest, normalizeDateInput, type AssetCategory } from '@billsafe/core';
import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate';
import type { VaultJsonBackup } from './vaultBackup';
import type { AssetRecord, AttachmentRecord, ClaimRecord, LifecycleRecord, UserProfile } from './types';

const MAX_ZIP_ENTRIES = 2000;
const MAX_UNCOMPRESSED_BYTES = 150 * 1024 * 1024; // 150 MB safety cap

const VALID_CATEGORIES = new Set<string>([
  'ac',
  'refrigerator',
  'washing_machine',
  'ro_purifier',
  'water_heater',
  'tv',
  'smartphone',
  'laptop',
  'tablet',
  'inverter_battery',
  'tyres',
  'vehicle',
  'audio',
  'microwave',
  'other',
]);

export interface BundledAttachmentFile {
  attachmentId?: string;
  bundlePath: string;
  fileName: string;
  mimeType: string;
  bytes: Uint8Array;
}

export interface VaultZipExportResult {
  blob: Blob;
  bundledFiles: number;
  missingFiles: string[];
  failedFiles: string[];
}

export interface ParsedVaultZipBackup {
  backup: VaultJsonBackup;
  bundledFiles: BundledAttachmentFile[];
  missingFiles: string[];
}

export interface VaultExportInput {
  profile: UserProfile | null;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
}

function sanitizeZipFileName(fileName: string): string {
  const cleaned = fileName
    .trim()
    .replace(/[\\/\0:*?"<>|]+/g, '_')
    .replace(/\.{2,}/g, '.')
    .slice(0, 80);
  return cleaned || 'invoice.bin';
}

function isSafeZipEntryPath(entryPath: string): boolean {
  if (!entryPath || entryPath.length > 260) return false;
  if (entryPath.startsWith('/') || entryPath.startsWith('\\')) return false;
  if (/^[A-Za-z]:/.test(entryPath)) return false;
  const segments = entryPath.split(/[\\/]/);
  return segments.every((s) => s !== '..' && s !== '.');
}

function guessMimeFromName(fileName: string): string {
  const lower = fileName.toLowerCase();
  if (lower.endsWith('.pdf')) return 'application/pdf';
  if (lower.endsWith('.png')) return 'image/png';
  if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
  if (lower.endsWith('.webp')) return 'image/webp';
  return 'application/octet-stream';
}

export function dataUrlToBytes(dataUrl: string): { bytes: Uint8Array; mimeType: string } | null {
  const match = /^data:([^;,]+)?(?:;base64)?,(.*)$/s.exec(dataUrl.trim());
  if (!match) return null;
  const mimeType = match[1]?.trim() || 'application/octet-stream';
  const payload = match[2] ?? '';
  try {
    if (dataUrl.includes(';base64,')) {
      const binary = atob(payload);
      const bytes = new Uint8Array(binary.length);
      for (let i = 0; i < binary.length; i += 1) {
        bytes[i] = binary.charCodeAt(i);
      }
      return { bytes, mimeType };
    }
    return { bytes: strToU8(decodeURIComponent(payload)), mimeType };
  } catch {
    return null;
  }
}

export function bytesToDataUrl(bytes: Uint8Array, mimeType: string): string {
  let binary = '';
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const chunk = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode(...chunk);
  }
  return `data:${mimeType || 'application/octet-stream'};base64,${btoa(binary)}`;
}

function buildAssetsCsv(assets: readonly AssetRecord[]): string {
  const csvHeader =
    'Name,Brand,Category,Seller,Invoice No,GSTIN,Purchase Date,Amount (INR),Warranty Expiry,Serial';
  const csvRows = assets.map((a) =>
    [
      a.name,
      a.brand ?? '',
      a.category,
      a.seller_name ?? '',
      a.invoice_number ?? '',
      a.gstin ?? '',
      a.purchase_date ?? '',
      (a.amount_paise / 100).toFixed(2),
      a.warranty_expires_on ?? '',
      a.serial_number ?? '',
    ]
      .map((val) => `"${String(val).replace(/"/g, '""')}"`)
      .join(',')
  );
  return [csvHeader, ...csvRows].join('\n');
}

function packZipArchive(
  data: VaultExportInput,
  resolvedFiles: Map<string, { bytes: Uint8Array; mimeType: string }>,
  missingFiles: string[],
  failedFiles: string[]
): VaultZipExportResult {
  const files: Record<string, Uint8Array> = {};
  const addedBundlePaths = new Set<string>();
  const bundlePathByAttachmentId = new Map<string, string>();
  let bundledFiles = 0;

  for (const att of data.attachments) {
    const resolved = resolvedFiles.get(att.id);
    if (!resolved) continue;
    const safeName = sanitizeZipFileName(att.file_name);
    const safeId = sanitizeZipFileName(att.id);
    let bundlePath = `files/${safeId}-${safeName}`;
    let counter = 1;
    while (addedBundlePaths.has(bundlePath)) {
      bundlePath = `files/${safeId}-${counter}-${safeName}`;
      counter += 1;
    }
    addedBundlePaths.add(bundlePath);
    bundlePathByAttachmentId.set(att.id, bundlePath);
    files[bundlePath] = resolved.bytes;
    bundledFiles += 1;
  }

  const attachmentsMeta = data.attachments.map(({ data_url: _omit, ...rest }) => ({
    ...rest,
    bundle_path: bundlePathByAttachmentId.get(rest.id) ?? null,
  }));

  const exportedAt = new Date().toISOString();
  const vaultJson: VaultJsonBackup = {
    format: 'billsafe-backup',
    schemaVersion: 2,
    exportedAtIso: exportedAt,
    profile: data.profile,
    assets: data.assets,
    attachments: attachmentsMeta,
    lifecycles: data.lifecycles,
    claims: data.claims,
  };

  files['manifest.json'] = strToU8(
    JSON.stringify(
      {
        format: 'billsafe-backup',
        version: 2,
        exported_at: exportedAt,
        source: 'BillSafe Web Backup',
        counts: {
          assets: data.assets.length,
          attachments: data.attachments.length,
          bundled_files: bundledFiles,
          missing_files: missingFiles.length,
          failed_files: failedFiles.length,
          lifecycles: data.lifecycles.length,
          claims: data.claims.length,
        },
        missing_files: missingFiles,
        failed_files: failedFiles,
      },
      null,
      2
    )
  );
  files['vault.json'] = strToU8(JSON.stringify(vaultJson, null, 2));
  files['profile.json'] = strToU8(JSON.stringify(data.profile, null, 2));
  files['assets.json'] = strToU8(JSON.stringify(data.assets, null, 2));
  files['lifecycles.json'] = strToU8(JSON.stringify(data.lifecycles, null, 2));
  files['claims.json'] = strToU8(JSON.stringify(data.claims, null, 2));
  files['attachments_index.json'] = strToU8(JSON.stringify(attachmentsMeta, null, 2));
  files['assets.csv'] = strToU8(buildAssetsCsv(data.assets));

  const zipped = zipSync(files, { level: 6 });
  const copy = new Uint8Array(zipped.byteLength);
  copy.set(zipped);

  return {
    blob: new Blob([copy], { type: 'application/zip' }),
    bundledFiles,
    missingFiles,
    failedFiles,
  };
}

/**
 * Synchronous ZIP export that bundles any inline `data_url` documents (demo/offline mode).
 * Use `buildVaultExportZipAsync` when attachments live in Supabase Storage.
 */
export function buildVaultExportZip(data: VaultExportInput): Blob {
  const resolved = new Map<string, { bytes: Uint8Array; mimeType: string }>();
  const missingFiles: string[] = [];
  for (const att of data.attachments) {
    if (att.data_url) {
      const decoded = dataUrlToBytes(att.data_url);
      if (decoded) {
        resolved.set(att.id, decoded);
        continue;
      }
    }
    missingFiles.push(att.file_name);
  }
  return packZipArchive(data, resolved, missingFiles, []).blob;
}

/**
 * Full async ZIP export that fetches actual invoice PDFs/photos from Supabase Storage
 * (or inline `data_url`s) and reports any missing or failed files honestly.
 */
export async function buildVaultExportZipAsync(
  data: VaultExportInput,
  resolveAttachmentBytes?: (
    att: AttachmentRecord
  ) => Promise<{ bytes: Uint8Array; mimeType: string } | null>
): Promise<VaultZipExportResult> {
  const resolved = new Map<string, { bytes: Uint8Array; mimeType: string }>();
  const missingFiles: string[] = [];
  const failedFiles: string[] = [];

  for (const att of data.attachments) {
    if (att.data_url && (!resolveAttachmentBytes || !att.digest_sha256)) {
      const decoded = dataUrlToBytes(att.data_url);
      if (decoded) {
        resolved.set(att.id, decoded);
        continue;
      }
    }
    if (resolveAttachmentBytes) {
      try {
        const fetched = await resolveAttachmentBytes(att);
        if (fetched && fetched.bytes.byteLength > 0) {
          resolved.set(att.id, fetched);
          continue;
        }
        missingFiles.push(att.file_name);
      } catch {
        failedFiles.push(att.file_name);
      }
    } else {
      missingFiles.push(att.file_name);
    }
  }

  return packZipArchive(data, resolved, missingFiles, failedFiles);
}

// ==================== Reliable ZIP Restore (Web v2, legacy Web, & Android v2) ====================

function asStr(v: unknown): string | null {
  return typeof v === 'string' && v.trim().length > 0 ? v.trim() : null;
}

function asNum(v: unknown, fallback: number): number {
  return typeof v === 'number' && Number.isFinite(v) ? v : fallback;
}

function normalizeCategory(raw: unknown): AssetCategory {
  if (typeof raw === 'string') {
    const lower = raw.trim().toLowerCase();
    if (VALID_CATEGORIES.has(lower)) return lower as AssetCategory;
  }
  return 'other';
}

function normalizeAssetRecord(raw: unknown): AssetRecord | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const id = asStr(o.id);
  const name = asStr(o.name);
  if (!id || !name) return null;
  const rawSource = String(o.ingest_source ?? o.ingestSource ?? 'upload').toLowerCase();
  const ingest_source: AssetRecord['ingest_source'] =
    rawSource === 'email' || rawSource === 'share' || rawSource === 'camera' ? rawSource : 'upload';

  return {
    id,
    user_id: asStr(o.user_id ?? o.userId) ?? '',
    name,
    brand: asStr(o.brand),
    category: normalizeCategory(o.category),
    seller_name: asStr(o.seller_name ?? o.sellerName),
    invoice_number: asStr(o.invoice_number ?? o.invoiceNumber),
    duplicate_key: asStr(o.duplicate_key ?? o.duplicateKey),
    gstin: asStr(o.gstin),
    gstin_valid: Boolean(o.gstin_valid ?? o.gstinValid ?? false),
    purchase_date: normalizeDateInput(asStr(o.purchase_date ?? o.purchaseDate)),
    amount_paise: Math.max(0, Math.round(asNum(o.amount_paise ?? o.amountPaise, 0))),
    warranty_months: Math.max(0, Math.round(asNum(o.warranty_months ?? o.warrantyMonths, 0))),
    warranty_expires_on: normalizeDateInput(asStr(o.warranty_expires_on ?? o.warrantyExpiresOn)),
    expected_lifespan_months: Math.max(
      1,
      Math.round(asNum(o.expected_lifespan_months ?? o.expectedLifespanMonths, 60))
    ),
    serial_number: asStr(o.serial_number ?? o.serialNumber),
    ingest_source,
    notes: asStr(o.notes),
    created_at: asStr(o.created_at ?? o.createdAtIso) ?? new Date().toISOString(),
  };
}

function normalizeAttachmentRecord(
  raw: unknown
): (AttachmentRecord & { bundle_path?: string | null; local_path?: string | null }) | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const id = asStr(o.id);
  const asset_id = asStr(o.asset_id ?? o.assetId);
  if (!id || !asset_id) return null;
  const file_name = asStr(o.file_name ?? o.fileName) ?? 'invoice.bin';
  const isOriginal = o.is_original ?? o.isOriginal;
  const rawKind = String(o.kind ?? 'invoice').toLowerCase();
  const kind: AttachmentRecord['kind'] =
    rawKind === 'warranty' || rawKind === 'service_bill' || rawKind === 'photo' ? rawKind : 'invoice';

  return {
    id,
    asset_id,
    file_name,
    mime_type: asStr(o.mime_type ?? o.mimeType) ?? guessMimeFromName(file_name),
    size_bytes: Math.max(0, Math.round(asNum(o.size_bytes ?? o.sizeBytes, 0))),
    data_url: typeof o.data_url === 'string' && o.data_url.startsWith('data:') ? o.data_url : undefined,
    storage_path: asStr(o.storage_path ?? o.storagePath) ?? undefined,
    digest_sha256: normalizeAttachmentDigest(o.digest_sha256 ?? o.digestSha256),
    is_original: typeof isOriginal === 'boolean' ? isOriginal : undefined,
    kind,
    created_at: asStr(o.created_at ?? o.createdAtIso) ?? new Date().toISOString(),
    bundle_path: asStr(o.bundle_path),
    local_path: asStr(o.localPath),
  };
}

function normalizeLifecycleRecord(raw: unknown): LifecycleRecord | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const id = asStr(o.id);
  const dueDate = normalizeDateInput(asStr(o.due_date ?? o.dueDate));
  if (!id || !dueDate) return null;
  const rawKind = String(o.kind ?? 'maintenance').toLowerCase();
  const kind: LifecycleRecord['kind'] =
    rawKind === 'warranty' ||
    rawKind === 'extended_warranty_cutoff' ||
    rawKind === 'consumable' ||
    rawKind === 'insurance'
      ? rawKind
      : 'maintenance';
  const rawRemind = o.remind_days ?? o.remindDays;
  const remind_days = Array.isArray(rawRemind)
    ? rawRemind.filter((x): x is number => typeof x === 'number' && Number.isFinite(x))
    : [30, 7, 1];

  return {
    id,
    asset_id: asStr(o.asset_id ?? o.assetId),
    kind,
    title: asStr(o.title) ?? 'Reminder',
    due_date: dueDate,
    repeat_interval_days:
      typeof (o.repeat_interval_days ?? o.repeatIntervalDays) === 'number'
        ? ((o.repeat_interval_days ?? o.repeatIntervalDays) as number)
        : null,
    last_completed_at: asStr(o.last_completed_at ?? o.lastCompletedAtIso),
    remind_days: remind_days.length > 0 ? remind_days : [30, 7, 1],
    done_at: asStr(o.done_at ?? o.doneAtIso),
  };
}

function normalizeClaimRecord(raw: unknown): ClaimRecord | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const id = asStr(o.id);
  const asset_id = asStr(o.asset_id ?? o.assetId);
  if (!id || !asset_id) return null;
  const rawStage = String(o.stage ?? 'seller').toLowerCase();
  const stage: ClaimRecord['stage'] =
    rawStage === 'brand' || rawStage === 'nch' || rawStage === 'ejagriti' || rawStage === 'resolved'
      ? rawStage
      : 'seller';
  const rawRemedy = String(o.requested_remedy ?? o.requestedRemedy ?? 'repair').toLowerCase();
  const requested_remedy: ClaimRecord['requested_remedy'] =
    rawRemedy === 'replacement' || rawRemedy === 'refund' ? rawRemedy : 'repair';
  const rawTimeline = o.timeline_json ?? o.timeline;
  const timeline_json = Array.isArray(rawTimeline)
    ? rawTimeline
        .filter((e): e is Record<string, unknown> => Boolean(e && typeof e === 'object'))
        .map((e) => ({
          date: normalizeDateInput(asStr(e.date)) ?? asStr(e.date) ?? '',
          note: asStr(e.note) ?? '',
        }))
        .filter((e) => e.date || e.note)
    : [];

  return {
    id,
    asset_id,
    stage,
    tier: o.tier === 'pro_paid' ? 'pro_paid' : 'free',
    defect_summary: asStr(o.defect_summary ?? o.defectSummary) ?? '',
    prior_ticket_id: asStr(o.prior_ticket_id ?? o.priorTicketId),
    requested_remedy,
    timeline_json,
    created_at: asStr(o.created_at ?? o.createdAtIso) ?? new Date().toISOString(),
  };
}

function parseJsonEntry<T>(entries: Record<string, Uint8Array>, key: string): T | null {
  const bytes = entries[key];
  if (!bytes) return null;
  try {
    return JSON.parse(strFromU8(bytes)) as T;
  } catch {
    throw new Error(`Backup entry "${key}" contains invalid JSON.`);
  }
}

function baseNameOfPath(path: string): string {
  const parts = path.split(/[\\/]/);
  return parts[parts.length - 1] ?? path;
}

/**
 * Parses a BillSafe backup ZIP (Web v2, legacy Web split-JSON, or Android v2 backup),
 * validating paths and extracting bundled invoice documents for reliable restoration.
 */
export async function parseVaultBackupZip(
  input: Blob | ArrayBuffer | Uint8Array
): Promise<ParsedVaultZipBackup> {
  const rawBytes =
    input instanceof Uint8Array
      ? input
      : input instanceof ArrayBuffer
        ? new Uint8Array(input)
        : new Uint8Array(await input.arrayBuffer());

  if (rawBytes.byteLength === 0) {
    throw new Error('Selected ZIP file is empty.');
  }

  let totalBytes = 0;
  let entryCount = 0;
  let entries: Record<string, Uint8Array>;
  try {
    entries = unzipSync(rawBytes, {
      filter(file) {
        entryCount += 1;
        if (entryCount > MAX_ZIP_ENTRIES) {
          throw new Error('Backup ZIP contains too many files.');
        }
        if (!isSafeZipEntryPath(file.name)) {
          throw new Error(`Backup ZIP contains an unsafe path: "${file.name}".`);
        }
        if (file.originalSize > 0) {
          totalBytes += file.originalSize;
          if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
            throw new Error('Backup ZIP exceeds the 150 MB safety limit.');
          }
        }
        return !file.name.endsWith('/');
      },
    });
  } catch (err) {
    if (err instanceof Error && /too many|unsafe path|safety limit/i.test(err.message)) {
      throw err;
    }
    throw new Error('Selected file is not a valid ZIP archive.');
  }

  const vaultObj = parseJsonEntry<Record<string, unknown>>(entries, 'vault.json');
  const rawProfile = vaultObj
    ? (vaultObj.profile as Record<string, unknown> | null | undefined)
    : parseJsonEntry<Record<string, unknown>>(entries, 'profile.json');
  const rawAssets = vaultObj
    ? vaultObj.assets
    : parseJsonEntry<unknown[]>(entries, 'assets.json');
  const rawAttachments = vaultObj
    ? vaultObj.attachments
    : parseJsonEntry<unknown[]>(entries, 'attachments_index.json');
  const rawLifecycles = vaultObj
    ? vaultObj.lifecycles
    : parseJsonEntry<unknown[]>(entries, 'lifecycles.json');
  const rawClaims = vaultObj
    ? vaultObj.claims
    : parseJsonEntry<unknown[]>(entries, 'claims.json');

  if (!vaultObj && !rawAssets && !rawAttachments && !rawLifecycles && !rawClaims) {
    throw new Error('This ZIP does not look like a BillSafe backup (missing vault.json or assets.json).');
  }

  const assets = (Array.isArray(rawAssets) ? rawAssets : [])
    .map(normalizeAssetRecord)
    .filter((a): a is AssetRecord => Boolean(a));
  const rawNormalizedAtts = (Array.isArray(rawAttachments) ? rawAttachments : [])
    .map(normalizeAttachmentRecord)
    .filter((a): a is NonNullable<typeof a> => Boolean(a));
  const lifecycles = (Array.isArray(rawLifecycles) ? rawLifecycles : [])
    .map(normalizeLifecycleRecord)
    .filter((l): l is LifecycleRecord => Boolean(l));
  const claims = (Array.isArray(rawClaims) ? rawClaims : [])
    .map(normalizeClaimRecord)
    .filter((c): c is ClaimRecord => Boolean(c));

  if (assets.length === 0 && rawNormalizedAtts.length === 0 && lifecycles.length === 0 && claims.length === 0) {
    throw new Error('Backup ZIP contains no BillSafe records to restore.');
  }

  // Index all binary files inside `files/` by exact path and basename (supports Web + Android ZIP layouts).
  const fileEntriesByPath = new Map<string, Uint8Array>();
  const fileEntriesByBaseName = new Map<string, { path: string; bytes: Uint8Array }>();
  for (const [entryPath, bytes] of Object.entries(entries)) {
    if (entryPath.startsWith('files/') && bytes.byteLength > 0) {
      fileEntriesByPath.set(entryPath, bytes);
      fileEntriesByBaseName.set(baseNameOfPath(entryPath), { path: entryPath, bytes });
    }
  }

  const bundledFiles: BundledAttachmentFile[] = [];
  const missingFiles: string[] = [];
  const attachments: AttachmentRecord[] = [];

  for (const att of rawNormalizedAtts) {
    const { bundle_path, local_path, ...cleanAtt } = att;
    let matchedPath: string | null = null;
    let matchedBytes: Uint8Array | null = null;

    if (bundle_path && fileEntriesByPath.has(bundle_path)) {
      matchedPath = bundle_path;
      matchedBytes = fileEntriesByPath.get(bundle_path)!;
    } else if (local_path) {
      const hit = fileEntriesByBaseName.get(baseNameOfPath(local_path));
      if (hit) {
        matchedPath = hit.path;
        matchedBytes = hit.bytes;
      }
    } else {
      const prefix = `files/${sanitizeZipFileName(cleanAtt.id)}-`;
      for (const [entryPath, bytes] of fileEntriesByPath.entries()) {
        if (entryPath.startsWith(prefix)) {
          matchedPath = entryPath;
          matchedBytes = bytes;
          break;
        }
      }
    }

    if (matchedPath && matchedBytes) {
      bundledFiles.push({
        attachmentId: cleanAtt.id,
        bundlePath: matchedPath,
        fileName: cleanAtt.file_name,
        mimeType: cleanAtt.mime_type || guessMimeFromName(cleanAtt.file_name),
        bytes: matchedBytes,
      });
      attachments.push({
        ...cleanAtt,
        size_bytes: cleanAtt.size_bytes || matchedBytes.byteLength,
      });
    } else if (cleanAtt.data_url) {
      attachments.push(cleanAtt);
    } else {
      missingFiles.push(cleanAtt.file_name);
      attachments.push(cleanAtt);
    }
  }

  const exportedAtIso =
    (vaultObj && typeof vaultObj.exportedAtIso === 'string' && vaultObj.exportedAtIso) ||
    new Date().toISOString();

  return {
    backup: {
      format: 'billsafe-backup',
      schemaVersion: 2,
      exportedAtIso,
      profile: rawProfile && typeof rawProfile === 'object' ? (rawProfile as unknown as UserProfile) : null,
      assets,
      attachments,
      lifecycles,
      claims,
    },
    bundledFiles,
    missingFiles,
  };
}

export interface ClaimEvidenceZipResult {
  blob: Blob;
  bundledFiles: number;
  missingFiles: string[];
  failedFiles: string[];
}

/**
 * Bundles a claim's chronological summary, structured record, and attached proof files
 * into a single user-prepared Evidence Pack ZIP.
 */
export async function buildClaimEvidenceZipAsync(params: {
  claim: ClaimRecord;
  asset: AssetRecord;
  attachments: readonly AttachmentRecord[];
  resolveAttachmentBytes?: (
    att: AttachmentRecord
  ) => Promise<{ bytes: Uint8Array; mimeType: string } | null>;
}): Promise<ClaimEvidenceZipResult> {
  const { claim, asset, attachments, resolveAttachmentBytes } = params;
  const files: Record<string, Uint8Array> = {};
  const addedPaths = new Set<string>();
  const missingFiles: string[] = [];
  const failedFiles: string[] = [];
  let bundledFiles = 0;

  for (const att of attachments) {
    let resolved: { bytes: Uint8Array; mimeType: string } | null = null;
    if (att.data_url && (!resolveAttachmentBytes || !att.digest_sha256)) {
      resolved = dataUrlToBytes(att.data_url);
    }
    if (!resolved && resolveAttachmentBytes) {
      try {
        resolved = await resolveAttachmentBytes(att);
      } catch {
        failedFiles.push(att.file_name);
        continue;
      }
    }
    if (!resolved || resolved.bytes.byteLength === 0) {
      missingFiles.push(att.file_name);
      continue;
    }
    const safeName = sanitizeZipFileName(att.file_name);
    let entryPath = `files/${sanitizeZipFileName(att.id)}-${safeName}`;
    let counter = 1;
    while (addedPaths.has(entryPath)) {
      entryPath = `files/${sanitizeZipFileName(att.id)}-${counter}-${safeName}`;
      counter += 1;
    }
    addedPaths.add(entryPath);
    files[entryPath] = resolved.bytes;
    bundledFiles += 1;
  }

  const lines = [
    'BILLSAFE CLAIM EVIDENCE PACK (USER-PREPARED RECORD)',
    '====================================================',
    `Exported at: ${new Date().toISOString()}`,
    '',
    'PRODUCT DETAILS',
    `Item: ${asset.name}`,
    `Brand: ${asset.brand ?? 'Not recorded'}`,
    `Seller: ${asset.seller_name ?? 'Not recorded'}`,
    `Invoice #: ${asset.invoice_number ?? 'Not recorded'}`,
    `GSTIN: ${asset.gstin ?? 'Not recorded'}`,
    `Purchase Date: ${asset.purchase_date ?? 'Not recorded'}`,
    `Warranty End: ${asset.warranty_expires_on ?? 'Not recorded'}`,
    `Amount Paid: ${asset.amount_paise > 0 ? `Rs. ${(asset.amount_paise / 100).toLocaleString('en-IN')}` : 'Not provided'}`,
    `Serial / IMEI: ${asset.serial_number ?? 'Not recorded'}`,
    '',
    'CLAIM SUMMARY',
    `Stage: ${claim.stage.toUpperCase()}`,
    `Prior Ticket ID: ${claim.prior_ticket_id ?? 'None recorded'}`,
    `Requested Remedy: ${claim.requested_remedy.toUpperCase()}`,
    `Issue Description: ${claim.defect_summary || 'Not provided'}`,
    '',
    'TIMELINE',
    ...(claim.timeline_json.length > 0
      ? claim.timeline_json.map((ev) => `- ${ev.date}: ${ev.note}`)
      : ['- No timeline entries recorded yet.']),
    '',
    `ATTACHED PROOF FILES: ${bundledFiles}`,
    ...(missingFiles.length > 0 ? [`MISSING FILES: ${missingFiles.join(', ')}`] : []),
    ...(failedFiles.length > 0 ? [`FAILED TO FETCH: ${failedFiles.join(', ')}`] : []),
    '',
    'Review and remove any sensitive details before sharing. Informational record only — not legal advice.',
  ];

  files['claim_summary.txt'] = strToU8(lines.join('\n'));
  files['claim.json'] = strToU8(
    JSON.stringify(
      {
        exported_at: new Date().toISOString(),
        claim,
        asset,
        bundled_files: bundledFiles,
        missing_files: missingFiles,
        failed_files: failedFiles,
      },
      null,
      2
    )
  );

  const zipped = zipSync(files, { level: 6 });
  const copy = new Uint8Array(zipped.byteLength);
  copy.set(zipped);
  return {
    blob: new Blob([copy], { type: 'application/zip' }),
    bundledFiles,
    missingFiles,
    failedFiles,
  };
}
