import { addDays, addMonths, buildDuplicateInvoiceKey, computeGstinChecksum, getTodayIstIso } from '@billsafe/core';
import type { AssetRecord, AttachmentRecord, ClaimRecord, LifecycleRecord, UserProfile } from './types';

function makeValidGstin(base14: string): string {
  return `${base14}${computeGstinChecksum(base14)}`;
}

/** A small, intentionally non-official PDF so demo attachment flows are real.
 * All text is ASCII and the document is unmistakably labelled as sample data. */
function sampleDocument(asset: AssetRecord, id: string): AttachmentRecord {
  const escape = (s: string) => s.replace(/[^\x20-\x7e]/g, ' ').replace(/[\\()]/g, '\\$&');
  const lines = [
    'BILLSAFE DEMO - NOT AN INVOICE',
    'Synthetic example for testing the document vault.',
    `Product: ${asset.name}`,
    `Example purchase date: ${asset.purchase_date ?? 'unknown'}`,
    `Example amount: INR ${asset.amount_paise / 100}`,
    'This document is not proof of purchase.',
    'Do not submit this sample to a seller or brand.',
  ];
  const stream = ['BT /F1 18 Tf 48 760 Td', `(${escape(lines[0]!)}) Tj`, '/F1 12 Tf', ...lines.slice(1).map(s => `0 -28 Td (${escape(s)}) Tj`), 'ET'].join('\n');
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`,
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = [0];
  objects.forEach((object, n) => { offsets.push(pdf.length); pdf += `${n + 1} 0 obj\n${object}\nendobj\n`; });
  const xref = pdf.length;
  pdf += `xref\n0 ${offsets.length}\n0000000000 65535 f \n`;
  for (const offset of offsets.slice(1)) pdf += `${String(offset).padStart(10, '0')} 00000 n \n`;
  pdf += `trailer\n<< /Size ${offsets.length} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return { id, asset_id: asset.id, file_name: `BillSafe_Sample_${asset.category}.pdf`, mime_type: 'application/pdf',
    size_bytes: pdf.length, data_url: `data:application/pdf;base64,${btoa(pdf)}`, kind: 'invoice',
    created_at: new Date().toISOString() };
}

export function buildDemoSeed(): {
  profile: UserProfile;
  assets: AssetRecord[];
  attachments: AttachmentRecord[];
  lifecycles: LifecycleRecord[];
  claims: ClaimRecord[];
} {
  const today = getTodayIstIso();
  const acPurchase = addMonths(today, -11); // expiring in ~1 month!
  const laptopPurchase = addDays(today, -282); // Day-300 cutoff in 18 days!
  const roPurchase = addMonths(today, -18); // past 1yr warranty, active filter cycle
  const tvPurchase = addMonths(today, -6);
  const phonePurchase = addMonths(today, -20);

  const acExpiry = addMonths(acPurchase, 12);
  const laptopExpiry = addMonths(laptopPurchase, 12);
  const roExpiry = addMonths(roPurchase, 12);
  const tvExpiry = addMonths(tvPurchase, 12);
  const phoneExpiry = addMonths(phonePurchase, 12);

  const userId = 'demo-user-india';
  const assets: AssetRecord[] = [
    {
      id: 'asset-lg-ac',
      user_id: userId,
      name: 'LG 1.5 Ton 5-Star AI Dual Inverter Split AC',
      brand: 'LG',
      category: 'ac',
      seller_name: 'Appario Retail Private Limited',
      invoice_number: 'BLR8-449021',
      duplicate_key: buildDuplicateInvoiceKey({
        sellerName: 'Appario Retail Private Limited',
        invoiceNumber: 'BLR8-449021',
        purchaseDate: acPurchase,
      }),
      gstin: makeValidGstin('29AABCA1234F1Z'),
      gstin_valid: true,
      purchase_date: acPurchase,
      amount_paise: 39_990 * 100,
      warranty_months: 12,
      warranty_expires_on: acExpiry,
      expected_lifespan_months: 120,
      serial_number: '408KPNT019284',
      ingest_source: 'email',
      notes: '10-year compressor warranty registered. Annual stabilizer check logged.',
      created_at: new Date().toISOString(),
    },
    {
      id: 'asset-macbook',
      user_id: userId,
      name: 'Apple MacBook Air 13" M3 (16GB / 512GB)',
      brand: 'Apple',
      category: 'laptop',
      seller_name: 'Croma (Infiniti Retail)',
      invoice_number: 'CRM-HYD-90218',
      duplicate_key: buildDuplicateInvoiceKey({
        sellerName: 'Croma (Infiniti Retail)',
        invoiceNumber: 'CRM-HYD-90218',
        purchaseDate: laptopPurchase,
      }),
      gstin: makeValidGstin('36AAACI4141M1Z'),
      gstin_valid: true,
      purchase_date: laptopPurchase,
      amount_paise: 1_19_900 * 100,
      warranty_months: 12,
      warranty_expires_on: laptopExpiry,
      expected_lifespan_months: 60,
      serial_number: 'C02YM4Q7LVDQ',
      ingest_source: 'share',
      notes: 'AppleCare+ window closed — check third-party extended cover before Day 300.',
      created_at: new Date().toISOString(),
    },
    {
      id: 'asset-kent-ro',
      user_id: userId,
      name: 'Kent Grand Plus RO + UV Water Purifier',
      brand: 'Kent',
      category: 'ro_purifier',
      seller_name: 'Reliance Digital',
      invoice_number: 'RD-VSK-11820',
      duplicate_key: buildDuplicateInvoiceKey({
        sellerName: 'Reliance Digital',
        invoiceNumber: 'RD-VSK-11820',
        purchaseDate: roPurchase,
      }),
      gstin: makeValidGstin('37AABCR0452C1Z'),
      gstin_valid: true,
      purchase_date: roPurchase,
      amount_paise: 16_499 * 100,
      warranty_months: 12,
      warranty_expires_on: roExpiry,
      expected_lifespan_months: 84,
      serial_number: 'KNT2025061892',
      ingest_source: 'camera',
      notes: 'Borewell TDS ~680 ppm; sediment filter replaced every 6 months.',
      created_at: new Date().toISOString(),
    },
    {
      id: 'asset-samsung-tv',
      user_id: userId,
      name: 'Samsung 55" Crystal 4K Smart LED TV',
      brand: 'Samsung',
      category: 'tv',
      seller_name: 'Flipkart',
      invoice_number: 'FKI-2026-77310',
      duplicate_key: buildDuplicateInvoiceKey({
        sellerName: 'Flipkart',
        invoiceNumber: 'FKI-2026-77310',
        purchaseDate: tvPurchase,
      }),
      gstin: makeValidGstin('29AACCO7573H1Z'),
      gstin_valid: true,
      purchase_date: tvPurchase,
      amount_paise: 46_990 * 100,
      warranty_months: 12,
      warranty_expires_on: tvExpiry,
      expected_lifespan_months: 84,
      serial_number: null,
      ingest_source: 'email',
      notes: 'Remember to photograph serial plate behind TV stand.',
      created_at: new Date().toISOString(),
    },
    {
      id: 'asset-oneplus',
      user_id: userId,
      name: 'OnePlus 12R 5G (256GB)',
      brand: 'OnePlus',
      category: 'smartphone',
      seller_name: 'Amazon India',
      invoice_number: 'IN-884210',
      duplicate_key: buildDuplicateInvoiceKey({
        sellerName: 'Amazon India',
        invoiceNumber: 'IN-884210',
        purchaseDate: phonePurchase,
      }),
      gstin: null,
      gstin_valid: false,
      purchase_date: phonePurchase,
      amount_paise: 39_999 * 100,
      warranty_months: 12,
      warranty_expires_on: phoneExpiry,
      expected_lifespan_months: 42,
      serial_number: '861920055431209',
      ingest_source: 'upload',
      notes: 'Saved order summary — upload full GST tax invoice PDF to boost claim readiness.',
      created_at: new Date().toISOString(),
    },
  ];

  const attachments: AttachmentRecord[] = assets.slice(0, 4).map((a, index) => sampleDocument(a, `att-${index + 1}`));

  const lifecycles: LifecycleRecord[] = [
    {
      id: 'lc-ac-warranty',
      asset_id: 'asset-lg-ac',
      kind: 'warranty',
      title: 'LG 1.5 Ton Split AC comprehensive warranty expires',
      due_date: acExpiry,
      repeat_interval_days: null,
      last_completed_at: null,
      remind_days: [30, 7, 1],
      done_at: null,
    },
    {
      id: 'lc-ac-service',
      asset_id: 'asset-lg-ac',
      kind: 'maintenance',
      title: 'AC Pre-Summer Coil & Filter Service',
      due_date: addDays(today, 22),
      repeat_interval_days: 365,
      last_completed_at: null,
      remind_days: [21, 7],
      done_at: null,
    },
    {
      id: 'lc-mac-day300',
      asset_id: 'asset-macbook',
      kind: 'extended_warranty_cutoff',
      title: 'Extended warranty cutoff (Day 300) — MacBook Air M3',
      due_date: addDays(laptopPurchase, 300),
      repeat_interval_days: null,
      last_completed_at: null,
      remind_days: [30, 7, 1],
      done_at: null,
    },
    {
      id: 'lc-ro-filter',
      asset_id: 'asset-kent-ro',
      kind: 'consumable',
      title: 'RO Sediment & Carbon Filter Change',
      due_date: addDays(today, 6),
      repeat_interval_days: 180,
      last_completed_at: null,
      remind_days: [14, 3],
      done_at: null,
    },
    {
      id: 'lc-tv-warranty',
      asset_id: 'asset-samsung-tv',
      kind: 'warranty',
      title: 'Samsung 55" Smart TV warranty expires',
      due_date: tvExpiry,
      repeat_interval_days: null,
      last_completed_at: null,
      remind_days: [30, 7, 1],
      done_at: null,
    },
  ];

  const claims: ClaimRecord[] = [
    {
      id: 'claim-1',
      asset_id: 'asset-lg-ac',
      stage: 'brand',
      tier: 'free',
      defect_summary: 'Intermittent cooling drop with CH05 communication error on indoor display unit.',
      prior_ticket_id: 'RNP26120491',
      requested_remedy: 'repair',
      timeline_json: [
        { date: addDays(today, -9), note: 'Raised service ticket RNP26120491 via LG app.' },
        { date: addDays(today, -4), note: 'Technician visited; verbally blamed voltage spike without multimeter log.' },
      ],
      created_at: new Date().toISOString(),
    },
  ];

  const profile: UserProfile = {
    user_id: userId,
    email: 'demo@billsafe.in',
    inbound_email_token: 'bs-7f9k2m4x8a',
    last_verification_code: null,
    last_verification_at: null,
    plan_tier: 'free',
    email_reminders: true,
    push_reminders: false,
    default_remind_days: [30, 7, 1],
    timezone: 'Asia/Kolkata',
  };

  return { profile, assets, attachments, lifecycles, claims };
}
