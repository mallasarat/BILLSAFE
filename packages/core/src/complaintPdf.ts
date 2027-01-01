import type { PDFFont } from 'pdf-lib';
import { calculateCpaJurisdiction } from './cpa2019.js';
import { formatDisplayDate, getTodayIstIso } from './dates.js';

export interface ComplaintLetterInput {
  consumerName: string;
  consumerEmail?: string;
  consumerPhone?: string;
  consumerAddress?: string;
  recipientName: string; // Seller or Brand Grievance Officer
  recipientEmail?: string;
  productName: string;
  brand?: string;
  serialNumber?: string;
  invoiceNumber?: string;
  gstin?: string;
  purchaseDate?: string;
  amountPaise: number;
  defectSummary: string;
  priorTicketId?: string;
  requestedRemedy: 'repair' | 'replacement' | 'refund';
  deadlineDays?: number;
  letterDate?: string;
}

const SAFE_CONVERTED_RE = /[₹“”‘’–—→]/g;
const NON_ASCII_RE = /[^\x00-\x7F]/;

/**
 * Returns the list of field labels containing non-ASCII scripts (such as Telugu or Hindi)
 * that standard PDF Helvetica WinAnsi fonts cannot render and would replace with spaces.
 */
export function findUnsupportedComplaintScriptFields(
  input: Partial<ComplaintLetterInput>
): string[] {
  const candidates: Array<[string, string | undefined]> = [
    ['Your name', input.consumerName],
    ['Address', input.consumerAddress],
    ['Recipient / Officer', input.recipientName],
    ['Product name', input.productName],
    ['Brand', input.brand],
    ['Defect description', input.defectSummary],
    ['Invoice number', input.invoiceNumber],
    ['Serial / IMEI', input.serialNumber],
    ['Prior ticket ID', input.priorTicketId],
  ];
  const affected: string[] = [];
  for (const [label, value] of candidates) {
    if (!value) continue;
    const stripped = value.replace(SAFE_CONVERTED_RE, '');
    if (NON_ASCII_RE.test(stripped)) {
      affected.push(label);
    }
  }
  return affected;
}

function sanitizeWinAnsi(text: string): string {
  // Standard PDF Helvetica supports WinAnsi only; replace ₹ / smart quotes cleanly for free English PDFs.
  return text
    .replace(/₹/g, 'Rs. ')
    .replace(/[“”]/g, '"')
    .replace(/[‘’]/g, "'")
    .replace(/[–—]/g, '-')
    .replace(/→/g, '->')
    .replace(/[^\x20-\x7E\n]/g, ' ');
}

function wrapText(text: string, font: PDFFont, fontSize: number, maxWidth: number): string[] {
  const paragraphs = sanitizeWinAnsi(text).split('\n');
  const lines: string[] = [];

  for (const para of paragraphs) {
    const trimmed = para.trim();
    if (!trimmed) {
      lines.push('');
      continue;
    }
    const words = trimmed.split(/\s+/);
    let current = '';
    for (const word of words) {
      const next = current ? `${current} ${word}` : word;
      if (font.widthOfTextAtSize(next, fontSize) <= maxWidth) {
        current = next;
      } else {
        if (current) lines.push(current);
        current = word;
      }
    }
    if (current) lines.push(current);
  }
  return lines;
}

const REMEDY_TEXT: Record<ComplaintLetterInput['requestedRemedy'], string> = {
  repair: 'free-of-cost repair restoring the product to full working condition',
  replacement: 'free replacement with a new, defect-free unit of equivalent or higher specification',
  refund: 'full refund of the invoice amount paid to my original payment method',
};

export class ComplaintPdfError extends Error {
  readonly code: 'MISSING_DEFECT' | 'UNSUPPORTED_SCRIPT';
  readonly fields?: string[];

  constructor(
    code: 'MISSING_DEFECT' | 'UNSUPPORTED_SCRIPT',
    message: string,
    fields?: string[]
  ) {
    super(message);
    this.name = 'ComplaintPdfError';
    this.code = code;
    this.fields = fields;
  }
}

/**
 * Generates a free English Consumer Complaint Notice PDF using pdf-lib.
 * Blocks export if defect details are missing or if fields contain non-Latin scripts
 * that Helvetica WinAnsi would silently drop.
 */
export async function generateComplaintPdfBytes(input: ComplaintLetterInput): Promise<Uint8Array> {
  if (!input.defectSummary?.trim()) {
    throw new ComplaintPdfError(
      'MISSING_DEFECT',
      'Please describe the defect or issue in your own words before generating the complaint PDF.'
    );
  }
  const unsupportedFields = findUnsupportedComplaintScriptFields(input);
  if (unsupportedFields.length > 0) {
    throw new ComplaintPdfError(
      'UNSUPPORTED_SCRIPT',
      `PDF export is blocked because non-English characters in ${unsupportedFields.join(', ')} cannot be rendered by this font. Please write those fields in English so no text is dropped.`,
      unsupportedFields
    );
  }

  const { PDFDocument, StandardFonts, rgb } = await import('pdf-lib');
  const pdfDoc = await PDFDocument.create();
  const pageWidth = 595.28; // A4
  const pageHeight = 841.89;
  const margin = 50;
  const contentWidth = pageWidth - margin * 2;

  const fontRegular = await pdfDoc.embedFont(StandardFonts.Helvetica);
  const fontBold = await pdfDoc.embedFont(StandardFonts.HelveticaBold);

  const ink = rgb(0.08, 0.14, 0.13);
  const muted = rgb(0.36, 0.43, 0.42);
  const emerald = rgb(0.04, 0.42, 0.36);
  const lineCol = rgb(0.84, 0.88, 0.87);

  let page = pdfDoc.addPage([pageWidth, pageHeight]);
  let y = pageHeight - margin;

  const ensureSpace = (needed: number) => {
    if (y - needed < margin + 36) {
      page = pdfDoc.addPage([pageWidth, pageHeight]);
      y = pageHeight - margin;
    }
  };

  const drawWrapped = (text: string, font: PDFFont, size: number, color = ink, lineHeight = size * 1.42) => {
    const lines = wrapText(text, font, size, contentWidth);
    for (const line of lines) {
      ensureSpace(lineHeight);
      if (line) {
        page.drawText(line, { x: margin, y, size, font, color });
      }
      y -= lineHeight;
    }
  };

  const letterDate = input.letterDate ?? getTodayIstIso();
  const deadlineDays = input.deadlineDays ?? 7;
  const hasAmount = Number.isFinite(input.amountPaise) && input.amountPaise > 0;
  const amountRs = hasAmount ? (input.amountPaise / 100).toLocaleString('en-IN') : null;
  const purchaseDateLabel = input.purchaseDate ? formatDisplayDate(input.purchaseDate) : 'Not provided';
  const jurisdiction = hasAmount ? calculateCpaJurisdiction(input.amountPaise) : null;

  // Header accent bar
  page.drawRectangle({
    x: 0,
    y: pageHeight - 8,
    width: pageWidth,
    height: 8,
    color: emerald,
  });

  page.drawText('FORMAL CONSUMER GRIEVANCE NOTICE', {
    x: margin,
    y,
    size: 16,
    font: fontBold,
    color: emerald,
  });
  y -= 16;
  page.drawText(`Date: ${formatDisplayDate(letterDate)}  |  Generated via BillSafe (Informational Notice Template)`, {
    x: margin,
    y,
    size: 9,
    font: fontRegular,
    color: muted,
  });
  y -= 14;

  page.drawLine({ start: { x: margin, y }, end: { x: pageWidth - margin, y }, thickness: 1, color: lineCol });
  y -= 20;

  // To block
  drawWrapped('TO:', fontBold, 10, emerald, 14);
  drawWrapped(
    [
      input.recipientName || 'The Grievance / Nodal Officer',
      input.recipientEmail ? `Email: ${input.recipientEmail}` : '',
    ]
      .filter(Boolean)
      .join('\n'),
    fontRegular,
    10.5
  );
  y -= 10;

  // Subject
  drawWrapped(
    `SUBJECT: Formal Complaint & Request for ${input.requestedRemedy.toUpperCase()} - ${input.productName}${
      input.invoiceNumber ? ` (Invoice No: ${input.invoiceNumber})` : ''
    }`,
    fontBold,
    11,
    ink,
    15
  );
  y -= 10;

  // Purchase Summary Box
  const detailsRows = [
    ['Product / Asset', `${input.productName}${input.brand ? ` (${input.brand})` : ''}`],
    ['Purchase Date', purchaseDateLabel],
    ['Amount Paid', amountRs ? `Rs. ${amountRs}` : 'Not provided'],
    ['Invoice Number', input.invoiceNumber || 'Not specified'],
    ['Seller GSTIN', input.gstin || 'Not provided'],
    ['Serial / IMEI', input.serialNumber || 'Not provided'],
    ['Prior Ticket ID', input.priorTicketId || 'First formal notice'],
  ];

  const boxHeight = detailsRows.length * 16 + 18;
  ensureSpace(boxHeight + 10);
  page.drawRectangle({
    x: margin,
    y: y - boxHeight + 6,
    width: contentWidth,
    height: boxHeight,
    color: rgb(0.95, 0.98, 0.97),
    borderColor: lineCol,
    borderWidth: 0.75,
  });

  let rowY = y - 10;
  for (const [label, value] of detailsRows) {
    page.drawText(sanitizeWinAnsi(label ?? ''), { x: margin + 12, y: rowY, size: 9, font: fontBold, color: muted });
    page.drawText(sanitizeWinAnsi(value ?? ''), { x: margin + 140, y: rowY, size: 9.5, font: fontRegular, color: ink });
    rowY -= 16;
  }
  y -= boxHeight + 16;

  // Body
  drawWrapped('Dear Sir / Madam,', fontRegular, 10.5);
  y -= 6;
  drawWrapped(
    `I, ${input.consumerName.trim() || 'the undersigned consumer'}, purchased the above-mentioned product` +
      (input.purchaseDate ? ` on ${purchaseDateLabel}` : '') +
      (amountRs ? ` for a consideration of Rs. ${amountRs}` : '') +
      '. This notice is being issued in respect of the issue described below.',
    fontRegular,
    10.5
  );
  y -= 8;

  drawWrapped('SUMMARY OF DEFECT / ISSUE:', fontBold, 10, emerald, 14);
  drawWrapped(input.defectSummary.trim(), fontRegular, 10.5);
  y -= 8;

  drawWrapped('REMEDY SOUGHT:', fontBold, 10, emerald, 14);
  drawWrapped(
    `Under the Consumer Protection Act, 2019, I kindly request you to provide a ${REMEDY_TEXT[input.requestedRemedy]} within ${deadlineDays} days of receiving this notice, along with written confirmation of the resolution.`,
    fontRegular,
    10.5
  );
  y -= 8;

  drawWrapped('NEXT ESCALATION STEPS IF UNRESOLVED:', fontBold, 10, emerald, 14);
  drawWrapped(
    `If this grievance is not satisfactorily resolved within ${deadlineDays} days, I reserve the right to escalate the matter without further notice to:\n` +
      `1. National Consumer Helpline (NCH) - Call 1915 or register online at consumerhelpline.gov.in\n` +
      (jurisdiction
        ? `2. ${jurisdiction.commissionName} via the e-Jagriti Portal (e-jagriti.gov.in).\n` +
          `Reference: ${jurisdiction.slabLabel}; indicative statutory e-filing fee: ${jurisdiction.filingFeeLabel} (verify current portal fee before filing).`
        : `2. The appropriate Consumer Disputes Redressal Commission via e-Jagriti Portal (e-jagriti.gov.in).`),
    fontRegular,
    9.8,
    ink,
    14
  );
  y -= 10;

  drawWrapped('SUPPORTING ANNEXURES (attach copies when sending):', fontBold, 9.5, muted, 13);
  drawWrapped(
    '- Copy of Tax Invoice / Receipt\n' +
      '- Photos / short video showing the defect or error code\n' +
      '- Service-center job sheets / prior support ticket emails (if any)\n' +
      '- Warranty terms / extended coverage document (if applicable)',
    fontRegular,
    9.5,
    muted,
    13
  );
  y -= 14;

  // Sign-off
  drawWrapped('Sincerely,', fontRegular, 10.5);
  y -= 4;
  drawWrapped(input.consumerName || '____________________________', fontBold, 10.5);
  if (input.consumerPhone) drawWrapped(`Phone: ${input.consumerPhone}`, fontRegular, 9.5, muted, 13);
  if (input.consumerEmail) drawWrapped(`Email: ${input.consumerEmail}`, fontRegular, 9.5, muted, 13);
  if (input.consumerAddress) drawWrapped(`Address: ${input.consumerAddress}`, fontRegular, 9.5, muted, 13);

  // Footer across all pages
  const pages = pdfDoc.getPages();
  pages.forEach((p, idx) => {
    p.drawLine({
      start: { x: margin, y: 34 },
      end: { x: pageWidth - margin, y: 34 },
      thickness: 0.5,
      color: lineCol,
    });
    p.drawText(
      `BillSafe Consumer Protection Notice  |  Informational template, not legal advice  |  Page ${idx + 1} of ${pages.length}`,
      { x: margin, y: 21, size: 7.5, font: fontRegular, color: muted }
    );
  });

  return pdfDoc.save();
}
