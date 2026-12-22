import { describe, expect, it } from 'vitest';
import { assessClaimReadiness, buildDuplicateInvoiceKey } from '../src/claimReadiness.js';
import { computeGstinChecksum } from '../src/gstin.js';

describe('Claim readiness & duplicate guard', () => {
  it('marks a complete verified invoice as ready', () => {
    const gstin = `27AABCU9603R1Z${computeGstinChecksum('27AABCU9603R1Z')}`;
    const report = assessClaimReadiness({
      sellerName: 'Croma',
      invoiceNumber: 'INV-1234',
      purchaseDate: '2026-01-15',
      amountPaise: 5499900,
      gstin,
      serialNumber: 'SN123456',
      hasAttachment: true,
    });
    expect(report.status).toBe('ready');
    expect(report.flags).toHaveLength(0);
  });

  it('flags missing attachment and invalid GSTIN as high severity', () => {
    const report = assessClaimReadiness({
      gstin: '27AABCU9603R1Z0',
      hasAttachment: false,
    });
    expect(report.status).toBe('at_risk');
    expect(report.flags.some((f) => f.code === 'missing_attachment' && f.severity === 'high')).toBe(true);
    expect(report.flags.some((f) => f.code === 'invalid_gstin' && f.severity === 'high')).toBe(true);
  });

  it('normalizes duplicate invoice keys', () => {
    const a = buildDuplicateInvoiceKey({
      sellerName: 'Appario Retail!',
      invoiceNumber: 'blr8 / 123',
      purchaseDate: '2026-01-10',
    });
    const b = buildDuplicateInvoiceKey({
      sellerName: 'Appario Retail',
      invoiceNumber: 'BLR8-123',
      purchaseDate: '2026-01-10',
    });
    expect(a).toBe(b);
  });
});
