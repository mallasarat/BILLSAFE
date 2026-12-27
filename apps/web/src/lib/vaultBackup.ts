import { normalizeDateInput } from '@billsafe/core';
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
  const rawAssets = Array.isArray(obj.assets) ? (obj.assets as AssetRecord[]) : [];
  const rawAttachments = Array.isArray(obj.attachments) ? (obj.attachments as AttachmentRecord[]) : [];
  const rawLifecycles = Array.isArray(obj.lifecycles) ? (obj.lifecycles as LifecycleRecord[]) : [];
  const rawClaims = Array.isArray(obj.claims) ? (obj.claims as ClaimRecord[]) : [];

  const assets = rawAssets
    .filter((a) => a && typeof a.id === 'string' && typeof a.name === 'string')
    .map((a) => ({
      ...a,
      purchase_date: normalizeDateInput(a.purchase_date),
      warranty_expires_on: normalizeDateInput(a.warranty_expires_on),
    }));
  const attachments = rawAttachments.filter((a) => a && typeof a.id === 'string');
  const lifecycles = rawLifecycles
    .filter((l) => l && typeof l.id === 'string')
    .map((l) => {
      const due = normalizeDateInput(l.due_date);
      return due ? { ...l, due_date: due } : null;
    })
    .filter((l): l is LifecycleRecord => Boolean(l));
  const claims = rawClaims.filter((c) => c && typeof c.id === 'string');

  if (assets.length === 0 && attachments.length === 0 && lifecycles.length === 0 && claims.length === 0) {
    throw new Error('Backup file contains no BillSafe records to restore.');
  }

  return {
    format: 'billsafe-backup',
    schemaVersion: 2,
    exportedAtIso: typeof obj.exportedAtIso === 'string' ? obj.exportedAtIso : new Date().toISOString(),
    profile: obj.profile && typeof obj.profile === 'object' ? (obj.profile as UserProfile) : null,
    assets,
    attachments,
    lifecycles,
    claims,
  };
}
