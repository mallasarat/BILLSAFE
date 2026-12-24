import type { AssetRecord, AttachmentRecord, ClaimRecord, LifecycleRecord, UserProfile } from './types';

export interface VaultJsonBackup {
  format: 'billsafe-backup';
  schemaVersion: 2;
  exportedAtIso: string;
  profile: UserProfile | null;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
}

export function buildVaultJsonBackup(data: {
  profile: UserProfile | null;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
}): Blob {
  const payload: VaultJsonBackup = {
    format: 'billsafe-backup',
    schemaVersion: 2,
    exportedAtIso: new Date().toISOString(),
    profile: data.profile,
    assets: data.assets,
    attachments: data.attachments,
    lifecycles: data.lifecycles,
    claims: data.claims,
  };
  return new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
}

export function parseVaultJsonBackup(rawText: string): VaultJsonBackup {
  let parsed: unknown;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    throw new Error('Selected file is not valid JSON.');
  }
  if (!parsed || typeof parsed !== 'object') {
    throw new Error('Backup file must contain a JSON object.');
  }
  const obj = parsed as Record<string, unknown>;
  const assets = Array.isArray(obj.assets) ? (obj.assets as AssetRecord[]) : [];
  const attachments = Array.isArray(obj.attachments) ? (obj.attachments as AttachmentRecord[]) : [];
  const lifecycles = Array.isArray(obj.lifecycles) ? (obj.lifecycles as LifecycleRecord[]) : [];
  const claims = Array.isArray(obj.claims) ? (obj.claims as ClaimRecord[]) : [];

  if (assets.length === 0 && attachments.length === 0 && lifecycles.length === 0 && claims.length === 0) {
    throw new Error('Backup file contains no BillSafe records to restore.');
  }

  return {
    format: 'billsafe-backup',
    schemaVersion: 2,
    exportedAtIso: typeof obj.exportedAtIso === 'string' ? obj.exportedAtIso : new Date().toISOString(),
    profile: obj.profile && typeof obj.profile === 'object' ? (obj.profile as UserProfile) : null,
    assets: assets.filter((a) => a && typeof a.id === 'string' && typeof a.name === 'string'),
    attachments: attachments.filter((a) => a && typeof a.id === 'string'),
    lifecycles: lifecycles.filter((l) => l && typeof l.id === 'string'),
    claims: claims.filter((c) => c && typeof c.id === 'string'),
  };
}
