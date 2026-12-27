import { describe, expect, it } from 'vitest';
import {
  addMonths,
  computeWarrantyExpiry,
  getExtendedWarrantyCutoffRule,
  getTodayIso,
  getWarrantySummary,
  isValidIsoDate,
  normalizeDateInput,
  parseIsoDate,
  parseIsoDateOrNull,
  resolveTimezone,
} from '../src/dates.js';

describe('Date & warranty helpers', () => {
  it('clamps month-end dates properly', () => {
    expect(addMonths('2025-01-31', 1)).toBe('2025-02-28');
    expect(addMonths('2024-02-29', 12)).toBe('2025-02-28');
  });

  it('strictly rejects invalid calendar dates and trailing garbage', () => {
    expect(isValidIsoDate('2026-02-31')).toBe(false);
    expect(isValidIsoDate('2026-04-31')).toBe(false);
    expect(isValidIsoDate('2025-02-29')).toBe(false);
    expect(isValidIsoDate('2026-13-01')).toBe(false);
    expect(isValidIsoDate('2026-02-01garbage')).toBe(false);
    expect(() => parseIsoDate('2026-02-31')).toThrow(/Invalid ISO date/);

    expect(parseIsoDateOrNull('2024-02-29')).not.toBeNull();
    expect(parseIsoDateOrNull('2026-02-01T10:00:00Z')).not.toBeNull();
  });

  it('normalizes valid ISO and Indian DMY dates and rejects impossible ones', () => {
    expect(normalizeDateInput('2026-08-14')).toBe('2026-08-14');
    expect(normalizeDateInput('14-08-2026')).toBe('2026-08-14');
    expect(normalizeDateInput('14/08/2026')).toBe('2026-08-14');
    expect(normalizeDateInput('14.08.2026')).toBe('2026-08-14');
    expect(normalizeDateInput('29-02-2024')).toBe('2024-02-29');
    expect(normalizeDateInput('31-02-2026')).toBeNull();
    expect(normalizeDateInput('31/04/2026')).toBeNull();
    expect(normalizeDateInput('29-02-2025')).toBeNull();
    expect(normalizeDateInput('not-a-date')).toBeNull();
  });

  it('applies brand/category extended-warranty cutoff rules and never guesses a universal Day-300', () => {
    const expiry = computeWarrantyExpiry('2026-01-01', 12);
    expect(expiry).toBe('2027-01-01');
    expect(computeWarrantyExpiry('2026-02-31', 12)).toBeNull();

    // Supported rules match Android MoneyAndDates.kt
    expect(getExtendedWarrantyCutoffRule({ category: 'laptop', brand: 'Apple', warrantyMonths: 12 })?.days).toBe(60);
    expect(getExtendedWarrantyCutoffRule({ category: 'smartphone', brand: 'Samsung', warrantyMonths: 12 })?.days).toBe(30);
    expect(getExtendedWarrantyCutoffRule({ category: 'ac', brand: 'LG', warrantyMonths: 12 })?.days).toBe(300);

    // Unsupported or long-warranty items return null (unknown — no universal cutoff!)
    expect(getExtendedWarrantyCutoffRule({ category: 'ac', brand: 'LG', warrantyMonths: 36 })).toBeNull();
    expect(getExtendedWarrantyCutoffRule({ category: 'ac', brand: 'LG', warrantyMonths: 0 })).toBeNull();
    expect(getExtendedWarrantyCutoffRule({ category: 'tyres', brand: 'MRF', warrantyMonths: 12 })).toBeNull();
    expect(getExtendedWarrantyCutoffRule({ category: 'other', brand: 'Generic', warrantyMonths: 12 })).toBeNull();

    // Omitting cutoffDays leaves extendedCutoffDate null instead of assuming Day 300
    const noCutoff = getWarrantySummary('2026-01-01', expiry, '2026-12-20');
    expect(noCutoff.status).toBe('expiring_soon');
    expect(noCutoff.daysRemaining).toBe(12);
    expect(noCutoff.extendedCutoffDate).toBeNull();

    // Passing explicit verified rule computes cutoff cleanly
    const rule = getExtendedWarrantyCutoffRule({ category: 'ac', brand: 'LG', warrantyMonths: 12 });
    const withRule = getWarrantySummary('2026-01-01', expiry, '2026-12-20', 30, rule?.days ?? null, rule?.label ?? null);
    expect(withRule.extendedCutoffDate).toBe('2026-10-28');
    expect(withRule.extendedCutoffDaysRemaining).toBeLessThan(0);

    const invalid = getWarrantySummary('2026-02-31', '2027-02-31', '2026-12-20', 30, 300);
    expect(invalid.status).toBe('unknown');
    expect(invalid.expiresOn).toBeNull();
    expect(invalid.extendedCutoffDate).toBeNull();
  });

  it('resolves valid IANA timezones and computes today consistently', () => {
    const instant = new Date('2026-12-24T20:00:00Z');
    expect(getTodayIso(instant, 'Asia/Kolkata')).toBe('2026-12-25');
    expect(getTodayIso(instant, 'UTC')).toBe('2026-12-24');
    expect(getTodayIso(instant, 'America/New_York')).toBe('2026-12-24');
    expect(resolveTimezone('Invalid/Zone')).toBe('Asia/Kolkata');
    expect(resolveTimezone('')).toBe('Asia/Kolkata');
    expect(getTodayIso(instant, 'Invalid/Zone')).toBe('2026-12-25');
  });
});
