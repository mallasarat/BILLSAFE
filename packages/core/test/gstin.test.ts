import { describe, expect, it } from 'vitest';
import { computeGstinChecksum, validateGstin } from '../src/gstin.js';

describe('GSTIN validation', () => {
  it('validates a correctly checksummed Maharashtra GSTIN', () => {
    const base14 = '27AABCU9603R1Z';
    const check = computeGstinChecksum(base14);
    const result = validateGstin(`${base14}${check}`);
    expect(result.valid).toBe(true);
    expect(result.stateCode).toBe('27');
    expect(result.stateName).toBe('Maharashtra');
    expect(result.pan).toBe('AABCU9603R');
    expect(result.entityType).toBe('Company');
  });

  it('validates lowercase/spaced input and flags bad checksum', () => {
    const base14 = '29AAACA3950F1Z';
    const check = computeGstinChecksum(base14);
    const wrong = check === '0' ? '1' : '0';

    expect(validateGstin(`29 aaaca 3950 f1z${check}`).valid).toBe(true);
    const bad = validateGstin(`${base14}${wrong}`);
    expect(bad.valid).toBe(false);
    expect(bad.formatValid).toBe(true);
    expect(bad.checksumValid).toBe(false);
    expect(bad.expectedChecksum).toBe(check);
  });

  it('reports missing GSTIN cleanly', () => {
    const res = validateGstin('');
    expect(res.valid).toBe(false);
    expect(res.issues[0]).toMatch(/missing/i);
  });

  it('rejects invalid state code', () => {
    const base14 = '99AABCU9603R1Z';
    const check = computeGstinChecksum(base14);
    const res = validateGstin(`${base14}${check}`);
    expect(res.valid).toBe(false);
    expect(res.stateName).toBeNull();
  });
});
