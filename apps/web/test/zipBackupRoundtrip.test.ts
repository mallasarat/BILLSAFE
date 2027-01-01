import { describe, expect, it } from 'vitest';
import {
  buildClaimEvidenceZipAsync,
  buildVaultExportZipAsync,
  parseVaultBackupZip,
} from '../src/lib/zipExport';
import type { AssetRecord, AttachmentRecord, ClaimRecord, LifecycleRecord, UserProfile } from '../src/lib/types';

const sampleProfile: UserProfile = {
  user_id: 'u-1',
  email: 'test@example.com',
  inbound_email_token: 'bs-0123456789abcdef0123456789abcdef',
  last_verification_code: null,
  last_verification_at: null,
  plan_tier: 'free',
  email_reminders: false,
  push_reminders: true,
  default_remind_days: [30, 7, 1],
  timezone: 'Asia/Kolkata',
};

const sampleAsset: AssetRecord = {
  id: 'asset-1',
  user_id: 'u-1',
  name: 'LG 1.5T Dual Inverter AC',
  brand: 'LG',
  category: 'ac',
  seller_name: 'Croma',
  invoice_number: 'INV-9001',
  duplicate_key: 'CROMA::INV9001::2026-03-10',
  gstin: '29AABCA1234F1Z5',
  gstin_valid: true,
  purchase_date: '2026-03-10',
  amount_paise: 4199000,
  warranty_months: 12,
  warranty_expires_on: '2027-03-10',
  expected_lifespan_months: 96,
  serial_number: 'LG-SN-4411',
  ingest_source: 'upload',
  notes: 'Living room split unit',
  created_at: '2026-03-10T10:00:00.000Z',
};

const sampleAtt: AttachmentRecord = {
  id: 'att-1',
  asset_id: 'asset-1',
  file_name: 'lg-invoice.pdf',
  mime_type: 'application/pdf',
  size_bytes: 12,
  kind: 'invoice',
  created_at: '2026-03-10T10:00:00.000Z',
};

const sampleLc: LifecycleRecord = {
  id: 'lc-1',
  asset_id: 'asset-1',
  kind: 'warranty',
  title: 'LG AC warranty ends',
  due_date: '2027-03-10',
  repeat_interval_days: null,
  last_completed_at: null,
  remind_days: [30, 7, 1],
  done_at: null,
};

const sampleClaim: ClaimRecord = {
  id: 'claim-1',
  asset_id: 'asset-1',
  stage: 'brand',
  tier: 'free',
  defect_summary: 'Indoor fan stopped rotating after 2 weeks.',
  prior_ticket_id: 'TKT-7788',
  requested_remedy: 'repair',
  timeline_json: [{ date: '2026-04-01', note: 'Raised ticket with LG.' }],
  created_at: '2026-04-01T08:00:00.000Z',
};

describe('ZIP backup & claim evidence roundtrip', () => {
  it('exports and restores assets, documents, reminders, and claims with exact bytes', async () => {
    const fakePdf = new Uint8Array([37, 80, 68, 70, 45, 49, 46, 52, 10, 49, 50, 51]);
    const exported = await buildVaultExportZipAsync(
      {
        profile: sampleProfile,
        assets: [sampleAsset],
        attachments: [sampleAtt],
        lifecycles: [sampleLc],
        claims: [sampleClaim],
      },
      async () => ({ bytes: fakePdf, mimeType: 'application/pdf' })
    );

    expect(exported.bundledFiles).toBe(1);
    expect(exported.missingFiles).toEqual([]);
    expect(exported.failedFiles).toEqual([]);

    const parsed = await parseVaultBackupZip(exported.blob);
    expect(parsed.backup.assets).toHaveLength(1);
    expect(parsed.backup.assets[0]?.purchase_date).toBe('2026-03-10');
    expect(parsed.backup.lifecycles).toHaveLength(1);
    expect(parsed.backup.claims).toHaveLength(1);
    expect(parsed.missingFiles).toEqual([]);
    expect(parsed.bundledFiles).toHaveLength(1);
    expect(Array.from(parsed.bundledFiles[0]!.bytes)).toEqual(Array.from(fakePdf));
  });

  it('reports missing files honestly when attachment bytes are absent', async () => {
    const exported = await buildVaultExportZipAsync(
      {
        profile: sampleProfile,
        assets: [sampleAsset],
        attachments: [sampleAtt],
        lifecycles: [],
        claims: [],
      },
      async () => null
    );

    expect(exported.bundledFiles).toBe(0);
    expect(exported.missingFiles).toEqual(['lg-invoice.pdf']);

    const parsed = await parseVaultBackupZip(exported.blob);
    expect(parsed.backup.assets).toHaveLength(1);
    expect(parsed.missingFiles).toEqual(['lg-invoice.pdf']);
  });

  it('rejects empty and corrupt ZIP archives clearly', async () => {
    await expect(parseVaultBackupZip(new Uint8Array(0))).rejects.toThrow(/empty/i);
    await expect(parseVaultBackupZip(new Uint8Array([1, 2, 3, 4, 5]))).rejects.toThrow(/not a valid ZIP/i);
  });

  it('builds a claim evidence ZIP bundle containing summary, json, and proof bytes', async () => {
    const fakePdf = new Uint8Array([37, 80, 68, 70, 45, 49, 46, 52]);
    const evidence = await buildClaimEvidenceZipAsync({
      claim: sampleClaim,
      asset: sampleAsset,
      attachments: [sampleAtt],
      resolveAttachmentBytes: async () => ({ bytes: fakePdf, mimeType: 'application/pdf' }),
    });
    expect(evidence.bundledFiles).toBe(1);
    expect(evidence.missingFiles).toEqual([]);
    expect(evidence.blob.size).toBeGreaterThan(200);
  });
});
