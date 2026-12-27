import { describe, expect, it } from 'vitest';
import { computeGstinChecksum } from '../src/gstin.js';
import { parseIndianInvoiceText } from '../src/invoiceParser.js';

describe('Indian invoice text parser', () => {
  it('extracts GSTIN, seller, invoice number, date, amount, brand, and category', () => {
    const base = '29AABCA1234F1Z';
    const gstin = `${base}${computeGstinChecksum(base)}`;

    const sample = `
      Tax Invoice / Bill of Supply
      Sold By: Appario Retail Private Limited
      GST Registration No: ${gstin}
      Invoice Number: BLR8-449021
      Invoice Date: 14.05.2025
      Description: LG 1.5 Ton 5 Star AI Dual Inverter Split AC
      Serial No: 408KPNT019284
      Grand Total: ₹39,990.00
    `;

    const parsed = parseIndianInvoiceText(sample);
    expect(parsed.gstin).toBe(gstin);
    expect(parsed.gstinValid).toBe(true);
    expect(parsed.sellerName).toBe('Appario Retail Private Limited');
    expect(parsed.invoiceNumber).toBe('BLR8-449021');
    expect(parsed.purchaseDate).toBe('2025-05-14');
    expect(parsed.amountPaise).toBe(39_990 * 100);
    expect(parsed.brand).toBe('LG');
    expect(parsed.category).toBe('ac');
    expect(parsed.serialNumber).toBe('408KPNT019284');
    expect(parsed.confidence).toBeGreaterThanOrEqual(90);
  });

  it('rejects impossible calendar dates and far-future invoice dates', () => {
    expect(parseIndianInvoiceText('Invoice Date: 31-02-2026\nTotal: Rs. 1,000').purchaseDate).toBeNull();
    expect(parseIndianInvoiceText('Invoice Date: 29-02-2025\nTotal: Rs. 1,000').purchaseDate).toBeNull();
    expect(parseIndianInvoiceText('Invoice Date: 31-04-2026\nTotal: Rs. 1,000').purchaseDate).toBeNull();
    expect(parseIndianInvoiceText('Invoice Date: 2099-01-01\nTotal: Rs. 1,000').purchaseDate).toBeNull();
    expect(parseIndianInvoiceText('Invoice Date: 29 Feb 2024\nTotal: Rs. 1,000').purchaseDate).toBe('2024-02-29');
  });
});
