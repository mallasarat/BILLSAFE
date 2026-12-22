import { describe, expect, it } from 'vitest';
import { calculateCpaJurisdiction, ESCALATION_LADDER } from '../src/cpa2019.js';

describe('CPA 2019 jurisdiction & fee engine', () => {
  it('assigns District Commission with NIL fee up to Rs. 5 lakh', () => {
    const res = calculateCpaJurisdiction(5_00_000 * 100);
    expect(res.level).toBe('district');
    expect(res.filingFeePaise).toBe(0);
    expect(res.portalUrl).toBe('https://e-jagriti.gov.in');
  });

  it('calculates District fees above Rs. 5 lakh up to Rs. 50 lakh', () => {
    expect(calculateCpaJurisdiction(6_50_000 * 100).filingFeePaise).toBe(200 * 100);
    expect(calculateCpaJurisdiction(15_00_000 * 100).filingFeePaise).toBe(400 * 100);
    expect(calculateCpaJurisdiction(45_00_000 * 100).filingFeePaise).toBe(1000 * 100);
  });

  it('assigns State Commission above Rs. 50 lakh up to Rs. 2 crore', () => {
    const res = calculateCpaJurisdiction(80_00_000 * 100);
    expect(res.level).toBe('state');
    expect(res.filingFeePaise).toBe(2000 * 100);
  });

  it('assigns National Commission above Rs. 2 crore', () => {
    const res = calculateCpaJurisdiction(3_00_00_000 * 100);
    expect(res.level).toBe('national');
    expect(res.filingFeePaise).toBe(3000 * 100);
  });

  it('orders escalation ladder Seller -> Brand -> NCH -> e-Jagriti', () => {
    expect(ESCALATION_LADDER.map((s) => s.stage)).toEqual(['seller', 'brand', 'nch', 'ejagriti']);
  });
});
