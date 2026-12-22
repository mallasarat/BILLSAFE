import { strToU8, zipSync } from 'fflate';
import type { AssetRecord, AttachmentRecord, ClaimRecord, LifecycleRecord, UserProfile } from './types';

export function buildVaultExportZip(data: {
  profile: UserProfile | null;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
}): Blob {
  const files: Record<string, Uint8Array> = {
    'manifest.json': strToU8(
      JSON.stringify(
        {
          exported_at: new Date().toISOString(),
          source: 'BillSafe (DPDP Act 2023 Data Portability Export)',
          counts: {
            assets: data.assets.length,
            attachments: data.attachments.length,
            lifecycles: data.lifecycles.length,
            claims: data.claims.length,
          },
        },
        null,
        2
      )
    ),
    'profile.json': strToU8(JSON.stringify(data.profile, null, 2)),
    'assets.json': strToU8(JSON.stringify(data.assets, null, 2)),
    'lifecycles.json': strToU8(JSON.stringify(data.lifecycles, null, 2)),
    'claims.json': strToU8(JSON.stringify(data.claims, null, 2)),
    'attachments_index.json': strToU8(
      JSON.stringify(
        data.attachments.map(({ data_url: _omit, ...rest }) => rest),
        null,
        2
      )
    ),
  };

  // CSV summary for easy opening in Excel / Google Sheets
  const csvHeader = 'Name,Brand,Category,Seller,Invoice No,GSTIN,Purchase Date,Amount (INR),Warranty Expiry,Serial';
  const csvRows = data.assets.map((a) =>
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
  files['assets.csv'] = strToU8([csvHeader, ...csvRows].join('\n'));

  const zipped = zipSync(files, { level: 6 });
  const copy = new Uint8Array(zipped.byteLength);
  copy.set(zipped);
  return new Blob([copy], { type: 'application/zip' });
}
