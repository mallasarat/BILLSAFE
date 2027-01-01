import { describe, expect, it } from 'vitest';
import {
  ComplaintPdfError,
  findUnsupportedComplaintScriptFields,
  generateComplaintPdfBytes,
} from '../src/complaintPdf.js';

describe('findUnsupportedComplaintScriptFields', () => {
  it('allows plain English and safe WinAnsi-mapped symbols', () => {
    const fields = findUnsupportedComplaintScriptFields({
      consumerName: 'Arjun Rao',
      productName: 'LG 1.5T AC — ₹41,990',
      defectSummary: '“Cooling failed” → ticket raised.',
    });
    expect(fields).toEqual([]);
  });

  it('flags Telugu and Hindi fields that Helvetica WinAnsi would drop', () => {
    const fields = findUnsupportedComplaintScriptFields({
      consumerName: 'రమేష్ కుమార్',
      productName: 'Voltas AC',
      defectSummary: 'एसी ठंडा नहीं कर रहा है',
    });
    expect(fields).toEqual(['Your name', 'Defect description']);
  });
});

describe('generateComplaintPdfBytes guards', () => {
  it('blocks export when defect description is empty', async () => {
    await expect(
      generateComplaintPdfBytes({
        consumerName: 'Arjun Rao',
        recipientName: 'LG Grievance Officer',
        productName: 'LG Split AC',
        amountPaise: 3999000,
        defectSummary: '   ',
        requestedRemedy: 'repair',
      })
    ).rejects.toMatchObject({ code: 'MISSING_DEFECT' });
  });

  it('blocks export when non-Latin scripts would be dropped', async () => {
    await expect(
      generateComplaintPdfBytes({
        consumerName: 'రమేష్',
        recipientName: 'LG Grievance Officer',
        productName: 'LG Split AC',
        amountPaise: 3999000,
        defectSummary: 'Not cooling after 2 months',
        requestedRemedy: 'repair',
      })
    ).rejects.toBeInstanceOf(ComplaintPdfError);
  });

  it('generates a valid PDF when confirmed English facts are supplied', async () => {
    const bytes = await generateComplaintPdfBytes({
      consumerName: 'Arjun Rao',
      recipientName: 'LG Grievance Officer',
      productName: 'LG 1.5T Split AC',
      brand: 'LG',
      purchaseDate: '2026-01-15',
      amountPaise: 3999000,
      defectSummary: 'Compressor stopped cooling on 10 March 2026; ticket RN-101 remains unresolved.',
      requestedRemedy: 'repair',
    });
    expect(bytes.byteLength).toBeGreaterThan(500);
    expect(new TextDecoder().decode(bytes.slice(0, 5))).toBe('%PDF-');
  });
});
