import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import {
  buildDuplicateInvoiceKey,
  calculateCpaJurisdiction,
  computeGstinChecksum,
  findLikelyDuplicateAsset,
  getExtendedWarrantyCutoffRule,
  getWarrantySummary,
  normalizeDateInput,
  validateGstin,
  type AssetCategory,
} from '../src/index.js';

interface VectorsFile {
  gstinVectors: Array<{ base14: string; expectedChecksum: string; stateName: string; valid: boolean }>;
  dateVectors: Array<{ input: string; expected: string | null }>;
  cutoffVectors: Array<{ category: AssetCategory; brand: string; warrantyMonths: number; expectedDays: number | null }>;
  cpaVectors: Array<{ amountPaise: number; expectedLevel: string; expectedFeePaise: number }>;
  warrantySummaryVectors: Array<{
    purchaseDate: string | null;
    expiresOn: string | null;
    today: string;
    expectedStatus: string;
    expectedDaysRemaining: number | null;
  }>;
  duplicateKeyVectors: Array<{
    sellerName: string | null;
    invoiceNumber: string | null;
    purchaseDate: string | null;
    expectedKey: string | null;
  }>;
}

const vectorsPath = path.resolve(process.cwd(), 'data/sharedTestVectors.json');
const vectors = JSON.parse(fs.readFileSync(vectorsPath, 'utf8')) as VectorsFile;

describe('shared parity vectors (TypeScript core)', () => {
  it('matches GSTIN checksum and state vectors', () => {
    for (const v of vectors.gstinVectors) {
      const actualCheck = computeGstinChecksum(v.base14);
      expect(actualCheck).toBe(v.expectedChecksum);
      const res = validateGstin(`${v.base14}${actualCheck}`);
      expect(res.valid).toBe(v.valid);
      expect(res.stateName).toBe(v.stateName);
    }
  });

  it('matches date normalization vectors', () => {
    for (const v of vectors.dateVectors) {
      expect(normalizeDateInput(v.input)).toBe(v.expected);
    }
  });

  it('matches extended warranty cutoff vectors', () => {
    for (const v of vectors.cutoffVectors) {
      const rule = getExtendedWarrantyCutoffRule({
        category: v.category,
        brand: v.brand,
        warrantyMonths: v.warrantyMonths,
      });
      expect(rule?.days ?? null).toBe(v.expectedDays);
    }
  });

  it('matches CPA 2019 jurisdiction slab vectors', () => {
    for (const v of vectors.cpaVectors) {
      const j = calculateCpaJurisdiction(v.amountPaise);
      expect(j.level).toBe(v.expectedLevel);
      expect(j.filingFeePaise).toBe(v.expectedFeePaise);
    }
  });

  it('matches warranty summary vectors', () => {
    for (const v of vectors.warrantySummaryVectors) {
      const ws = getWarrantySummary(v.purchaseDate, v.expiresOn, v.today);
      expect(ws.status).toBe(v.expectedStatus);
      expect(ws.daysRemaining).toBe(v.expectedDaysRemaining);
    }
  });

  it('matches duplicate key and pre-save likely duplicate checks', () => {
    for (const v of vectors.duplicateKeyVectors) {
      expect(
        buildDuplicateInvoiceKey({
          sellerName: v.sellerName,
          invoiceNumber: v.invoiceNumber,
          purchaseDate: v.purchaseDate,
        })
      ).toBe(v.expectedKey);
    }

    const match = findLikelyDuplicateAsset({
      existingAssets: [
        {
          id: 'a-1',
          name: 'Bosch Washer',
          sellerName: 'Croma Retail',
          invoiceNumber: 'INV-7788',
          purchaseDate: '2026-10-12',
          amountPaise: 3499000,
        },
      ],
      sellerName: 'croma retail',
      invoiceNumber: 'inv 7788',
      purchaseDate: '2026-10-12',
      amountPaise: 3499000,
    });
    expect(match?.asset.id).toBe('a-1');
  });
});
