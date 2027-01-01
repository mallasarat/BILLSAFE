import { validateGstin } from './gstin.js';

export interface ClaimReadinessInput {
  sellerName?: string | null;
  invoiceNumber?: string | null;
  purchaseDate?: string | null;
  amountPaise?: number | null;
  gstin?: string | null;
  serialNumber?: string | null;
  hasAttachment?: boolean;
}

export interface ClaimRiskFlag {
  code:
    | 'missing_gstin'
    | 'invalid_gstin'
    | 'missing_invoice_number'
    | 'missing_purchase_date'
    | 'missing_amount'
    | 'missing_seller'
    | 'missing_serial'
    | 'missing_attachment';
  severity: 'high' | 'medium' | 'low';
  title: string;
  action: string;
}

export interface ClaimReadinessReport {
  score: number;
  status: 'ready' | 'review' | 'at_risk';
  flags: ClaimRiskFlag[];
}

/**
 * Evaluates whether an invoice has every field Indian service centers & consumer commissions check.
 */
export function assessClaimReadiness(input: ClaimReadinessInput): ClaimReadinessReport {
  const flags: ClaimRiskFlag[] = [];
  let score = 100;

  if (!input.hasAttachment) {
    flags.push({
      code: 'missing_attachment',
      severity: 'high',
      title: 'No invoice file attached',
      action: 'Attach the PDF or a clear photo — service centers reject warranty claims without proof of purchase.',
    });
    score -= 30;
  }

  if (!input.purchaseDate?.trim()) {
    flags.push({
      code: 'missing_purchase_date',
      severity: 'high',
      title: 'Missing purchase date',
      action: 'Enter the exact invoice date to calculate warranty expiry and Day-300 extended cover cutoff.',
    });
    score -= 20;
  }

  if (!input.invoiceNumber?.trim()) {
    flags.push({
      code: 'missing_invoice_number',
      severity: 'medium',
      title: 'Missing invoice number',
      action: 'Add the GST/Tax invoice number so brands can verify the order quickly.',
    });
    score -= 15;
  }

  const gstinRaw = input.gstin?.trim() ?? '';
  if (!gstinRaw) {
    flags.push({
      code: 'missing_gstin',
      severity: 'medium',
      title: 'GSTIN missing on bill',
      action: 'Check the full tax invoice PDF (not just the order summary) for the seller’s 15-character GSTIN.',
    });
    score -= 12;
  } else {
    const check = validateGstin(gstinRaw);
    if (!check.valid) {
      flags.push({
        code: 'invalid_gstin',
        severity: 'high',
        title: 'GSTIN checksum failed',
        action: check.issues[0] ?? 'Double-check the GSTIN digits against the invoice.',
      });
      score -= 18;
    }
  }

  if (!input.sellerName?.trim()) {
    flags.push({
      code: 'missing_seller',
      severity: 'low',
      title: 'Seller name not set',
      action: 'Add the seller entity name (important for Amazon/Flipkart marketplace invoices).',
    });
    score -= 8;
  }

  if (!input.amountPaise || input.amountPaise <= 0) {
    flags.push({
      code: 'missing_amount',
      severity: 'low',
      title: 'Amount not recorded',
      action: 'Needed to compute Cost-Per-Day, Repair vs. Replace, and CPA 2019 jurisdiction slab.',
    });
    score -= 8;
  }

  if (!input.serialNumber?.trim()) {
    flags.push({
      code: 'missing_serial',
      severity: 'low',
      title: 'Serial / IMEI not recorded',
      action: 'Optional, but speeds up claims and prevents denial if the sticker on the device fades.',
    });
    score -= 5;
  }

  const clamped = Math.max(0, score);
  const hasHigh = flags.some((f) => f.severity === 'high');
  const status: ClaimReadinessReport['status'] =
    clamped >= 85 && !hasHigh ? 'ready' : clamped >= 60 ? 'review' : 'at_risk';

  return {
    score: clamped,
    status,
    flags,
  };
}

/**
 * Generates a normalized key for duplicate invoice detection.
 */
export function buildDuplicateInvoiceKey(params: {
  sellerName?: string | null;
  invoiceNumber?: string | null;
  purchaseDate?: string | null;
}): string | null {
  const inv = (params.invoiceNumber ?? '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
  if (!inv) return null;
  const seller = (params.sellerName ?? '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase().slice(0, 24);
  const date = (params.purchaseDate ?? '').trim();
  return `${seller}::${inv}::${date}`;
}

export interface DuplicateCandidate {
  id: string;
  name: string;
  sellerName?: string | null;
  invoiceNumber?: string | null;
  duplicateKey?: string | null;
  purchaseDate?: string | null;
  amountPaise?: number | null;
}

export interface LikelyDuplicateMatch<T extends DuplicateCandidate> {
  asset: T;
  reason: string;
}

/**
 * Finds an existing bill that likely duplicates the draft being entered, matching either:
 * 1. Exact store + invoice number + purchase date key, OR
 * 2. Same store + purchase date + positive amount when no invoice number is recorded.
 */
export function findLikelyDuplicateAsset<T extends DuplicateCandidate>(params: {
  existingAssets: readonly T[];
  sellerName?: string | null;
  invoiceNumber?: string | null;
  purchaseDate?: string | null;
  amountPaise?: number | null;
  excludeAssetId?: string | null;
}): LikelyDuplicateMatch<T> | null {
  const sellerNorm = (params.sellerName ?? '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase().slice(0, 24);
  const dateNorm = (params.purchaseDate ?? '').trim();
  const invKey = buildDuplicateInvoiceKey({
    sellerName: params.sellerName,
    invoiceNumber: params.invoiceNumber,
    purchaseDate: dateNorm,
  });

  for (const existing of params.existingAssets) {
    if (params.excludeAssetId && existing.id === params.excludeAssetId) continue;

    if (invKey) {
      const existingKey =
        existing.duplicateKey ??
        buildDuplicateInvoiceKey({
          sellerName: existing.sellerName,
          invoiceNumber: existing.invoiceNumber,
          purchaseDate: existing.purchaseDate,
        });
      if (existingKey && existingKey === invKey) {
        return {
          asset: existing,
          reason: 'same store, bill number, and date',
        };
      }
    }

    const existingSeller = (existing.sellerName ?? '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase().slice(0, 24);
    const existingDate = (existing.purchaseDate ?? '').trim();
    const amountMatches =
      Boolean(params.amountPaise && params.amountPaise > 0) &&
      existing.amountPaise === params.amountPaise;
    if (
      sellerNorm &&
      dateNorm &&
      amountMatches &&
      existingSeller === sellerNorm &&
      existingDate === dateNorm
    ) {
      return {
        asset: existing,
        reason: 'same store, date, and amount',
      };
    }
  }

  return null;
}
