import { describe, expect, it } from 'vitest';
import { calculateAssetHealth, evaluateRepairVsReplace } from '../src/lifespan.js';

describe('Lifespan & Repair vs. Replace engine', () => {
  it('computes Cost-Per-Day and lifespan used percentage accurately', () => {
    const metrics = calculateAssetHealth({
      amountPaise: 36_500 * 100, // Rs. 36,500
      purchaseDate: '2025-12-20',
      expectedLifespanMonths: 60,
      todayIso: '2026-12-20', // 365 days later
    });
    expect(metrics.ageDays).toBe(365);
    expect(metrics.costPerDayPaise).toBe(10_000); // Rs. 100/day
    expect(metrics.lifespanUsedPercent).toBeGreaterThanOrEqual(19);
    expect(metrics.lifespanUsedPercent).toBeLessThanOrEqual(21);
    expect(metrics.healthBand).toBe('prime');
  });

  it('tells user to claim warranty first when under warranty', () => {
    const res = evaluateRepairVsReplace({
      replacementPricePaise: 45_000 * 100,
      repairQuotePaise: 12_000 * 100,
      ageMonths: 8,
      expectedLifespanMonths: 120,
      underWarranty: true,
    });
    expect(res.verdict).toBe('repair');
    expect(res.headline).toMatch(/warranty/i);
  });

  it('recommends replace for costly repair on aging repeat-failure asset', () => {
    const res = evaluateRepairVsReplace({
      replacementPricePaise: 40_000 * 100,
      repairQuotePaise: 24_000 * 100, // 60%
      ageMonths: 78,
      expectedLifespanMonths: 84,
      repeatFailure: true,
    });
    expect(res.verdict).toBe('replace');
    expect(res.score).toBeLessThan(38);
  });

  it('recommends repair for modest quote on young appliance', () => {
    const res = evaluateRepairVsReplace({
      replacementPricePaise: 42_000 * 100,
      repairQuotePaise: 4_500 * 100, // ~11%
      ageMonths: 20,
      expectedLifespanMonths: 120,
    });
    expect(res.verdict).toBe('repair');
    expect(res.score).toBeGreaterThanOrEqual(60);
  });
});
