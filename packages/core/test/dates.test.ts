import { describe, expect, it } from 'vitest';
import { addMonths, computeWarrantyExpiry, getWarrantySummary } from '../src/dates.js';

describe('Date & warranty helpers', () => {
  it('clamps month-end dates properly', () => {
    expect(addMonths('2025-01-31', 1)).toBe('2025-02-28');
    expect(addMonths('2024-02-29', 12)).toBe('2025-02-28');
  });

  it('computes warranty expiry and Day-300 extended cutoff', () => {
    const expiry = computeWarrantyExpiry('2026-01-01', 12);
    expect(expiry).toBe('2027-01-01');

    const summary = getWarrantySummary('2026-01-01', expiry, '2026-12-20');
    expect(summary.status).toBe('expiring_soon');
    expect(summary.daysRemaining).toBe(12);
    expect(summary.extendedCutoffDate).toBe('2026-10-28');
    expect(summary.extendedCutoffDaysRemaining).toBeLessThan(0);
  });
});
