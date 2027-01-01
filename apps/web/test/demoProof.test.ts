import { describe, expect, it } from 'vitest';
import { PDFDocument } from 'pdf-lib';
import { buildDemoSeed } from '../src/lib/demoData';
import { dataUrlToBytes } from '../src/lib/zipExport';

describe('demo proof documents', () => {
  it('provides labelled and readable synthetic PDFs, not fictitious real invoices', async () => {
    const seed = buildDemoSeed();
    expect(seed.attachments).toHaveLength(4);
    for (const attachment of seed.attachments) {
      expect(attachment.file_name).toMatch(/^BillSafe_Sample_.*\.pdf$/);
      const decoded = dataUrlToBytes(attachment.data_url!);
      expect(decoded).not.toBeNull();
      expect(decoded!.bytes.byteLength).toBe(attachment.size_bytes);
      expect(new TextDecoder().decode(decoded!.bytes)).toContain('NOT AN INVOICE');
      expect((await PDFDocument.load(decoded!.bytes)).getPageCount()).toBe(1);
    }
  });
});
