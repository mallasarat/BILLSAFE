import { describe, expect, it } from 'vitest';
import { findUnsupportedComplaintScriptFields } from '../src/complaintPdf.js';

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
