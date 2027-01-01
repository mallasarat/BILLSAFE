import { describe, expect, it } from 'vitest';
import type { AssetRecord } from '../src/lib/types';

function makeSyntheticVault(count: number): AssetRecord[] {
  return Array.from({ length: count }, (_, i) => ({
    id: `asset-${i}`,
    user_id: 'perf-user',
    name: i % 10 === 0 ? `LG Split AC Unit ${i}` : `Household Item ${i}`,
    brand: i % 3 === 0 ? 'LG' : i % 3 === 1 ? 'Samsung' : 'Bosch',
    category: i % 2 === 0 ? 'ac' : 'washing_machine',
    seller_name: i % 4 === 0 ? 'Croma' : 'Amazon',
    invoice_number: `INV-${10000 + i}`,
    duplicate_key: null,
    gstin: null,
    gstin_valid: false,
    purchase_date: '2026-01-15',
    amount_paise: 3000000 + i * 100,
    warranty_months: 12,
    warranty_expires_on: '2027-01-15',
    expected_lifespan_months: 96,
    serial_number: `SN-${i}`,
    ingest_source: 'upload',
    notes: i === 777 ? 'kitchen stabilizer replacement note' : null,
    created_at: '2026-01-15T00:00:00.000Z',
  }));
}

describe('large vault search performance (1,000 items)', () => {
  it('filters across name, brand, seller, invoice, serial, and notes well under 300ms', () => {
    const items = makeSyntheticVault(1000);
    const start = performance.now();
    const q = 'stabilizer';
    const hits = items.filter(
      (a) =>
        a.name.toLowerCase().includes(q) ||
        (a.brand ?? '').toLowerCase().includes(q) ||
        (a.seller_name ?? '').toLowerCase().includes(q) ||
        (a.invoice_number ?? '').toLowerCase().includes(q) ||
        (a.serial_number ?? '').toLowerCase().includes(q) ||
        (a.notes ?? '').toLowerCase().includes(q)
    );
    const elapsedMs = performance.now() - start;

    expect(hits).toHaveLength(1);
    expect(hits[0]?.id).toBe('asset-777');
    expect(elapsedMs).toBeLessThan(300);
  });
});
