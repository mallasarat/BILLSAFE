import { useMemo, useState } from 'react';
import { Download, ExternalLink, FileText, Scale } from 'lucide-react';
import {
  calculateCpaJurisdiction,
  ESCALATION_LADDER,
  findUnsupportedComplaintScriptFields,
  generateComplaintPdfBytes,
  getTodayIstIso,
  rupeesToPaise,
} from '@billsafe/core';
import { downloadBlob } from '../components/Badges';
import { MorphButton, type MorphStatus } from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

export function ComplaintToolPage() {
  const { showToast } = useToast();
  const [consumerName, setConsumerName] = useState('');
  const [consumerEmail, setConsumerEmail] = useState('');
  const [consumerPhone, setConsumerPhone] = useState('');
  const [recipientName, setRecipientName] = useState('');
  const [recipientEmail, setRecipientEmail] = useState('');
  const [productName, setProductName] = useState('');
  const [brand, setBrand] = useState('');
  const [invoiceNumber, setInvoiceNumber] = useState('');
  const [gstin, setGstin] = useState('');
  const [serialNumber, setSerialNumber] = useState('');
  const [purchaseDate, setPurchaseDate] = useState(getTodayIstIso());
  const [amountRs, setAmountRs] = useState('39990');
  const [priorTicketId, setPriorTicketId] = useState('');
  const [remedy, setRemedy] = useState<'repair' | 'replacement' | 'refund'>('replacement');
  const [defectSummary, setDefectSummary] = useState('');
  const [pdfStatus, setPdfStatus] = useState<MorphStatus>('idle');

  const amountPaise = rupeesToPaise(amountRs);
  const jurisdiction = useMemo(() => calculateCpaJurisdiction(amountPaise), [amountPaise]);
  const unsupportedScriptFields = useMemo(
    () =>
      findUnsupportedComplaintScriptFields({
        consumerName,
        recipientName,
        productName,
        brand,
        invoiceNumber,
        serialNumber,
        priorTicketId,
        defectSummary,
      }),
    [consumerName, recipientName, productName, brand, invoiceNumber, serialNumber, priorTicketId, defectSummary]
  );

  const handleDownload = async (e: React.FormEvent) => {
    e.preventDefault();
    setPdfStatus('loading');
    try {
      const bytes = await generateComplaintPdfBytes({
        consumerName: consumerName || 'Consumer',
        consumerEmail,
        consumerPhone,
        recipientName: recipientName || `${brand || 'Seller'} Grievance Officer`,
        recipientEmail,
        productName: productName || 'Defective Product',
        brand,
        invoiceNumber,
        gstin,
        serialNumber,
        purchaseDate,
        amountPaise,
        defectSummary:
          defectSummary ||
          'Product stopped working properly within the warranty period and service support has delayed resolution.',
        priorTicketId,
        requestedRemedy: remedy,
      });
      const copy = new Uint8Array(bytes.byteLength);
      copy.set(bytes);
      downloadBlob(
        new Blob([copy], { type: 'application/pdf' }),
        `BillSafe_Complaint_Notice_${(brand || 'Product').replace(/\s+/g, '_')}.pdf`
      );
      setPdfStatus('success');
      showToast('Complaint Notice PDF downloaded!');
      window.setTimeout(() => setPdfStatus('idle'), 2000);
    } catch {
      setPdfStatus('idle');
      showToast({ message: 'Could not generate PDF', tone: 'error' });
    }
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:py-14 sm:px-6 space-y-6">
      <div>
        <div className="inline-flex items-center gap-1.5 rounded-[2px] border border-line bg-surface-muted px-2.5 py-1 text-[11px] font-semibold uppercase tracking-[0.08em] text-ink">
          <FileText className="h-3.5 w-3.5" /> Free PDF Generator + CPA 2019 Calculator
        </div>
        <h1 className="mt-3 font-display text-3xl sm:text-4xl font-extrabold tracking-tight text-ink">
          Consumer Complaint Letter Builder
        </h1>
        <p className="mt-2 max-w-2xl text-sm text-ink-muted">
          Generate a formal Grievance Notice PDF directly in your browser (nothing leaves your device) with automatic CPA 2019 jurisdiction and e-Jagriti filing fees.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-12">
        <form onSubmit={handleDownload} className="lg:col-span-7 bento-card p-5 sm:p-6 space-y-4">
          <h2 className="font-display text-base font-extrabold text-ink">Notice Details</h2>

          <div className="grid gap-3.5 sm:grid-cols-2">
            <Field label="Your Full Name *" value={consumerName} onChange={setConsumerName} placeholder="Arjun Rao" required />
            <Field label="Your Phone" value={consumerPhone} onChange={setConsumerPhone} placeholder="+91 98XXXXXXXX" />
            <Field label="Your Email" value={consumerEmail} onChange={setConsumerEmail} placeholder="arjun@email.com" type="email" />
            <Field label="Amount Paid (₹) *" value={amountRs} onChange={setAmountRs} placeholder="39990" type="number" required />
          </div>

          <div className="grid gap-3.5 sm:grid-cols-2">
            <Field label="Product Name *" value={productName} onChange={setProductName} placeholder="LG 1.5 Ton Split AC" required />
            <Field label="Brand" value={brand} onChange={setBrand} placeholder="LG India" />
            <Field label="Seller / Grievance Officer" value={recipientName} onChange={setRecipientName} placeholder="LG Grievance Officer" />
            <Field label="Recipient Email" value={recipientEmail} onChange={setRecipientEmail} placeholder="grievance.officer@lge.com" type="email" />
          </div>

          <div className="grid gap-3.5 sm:grid-cols-3">
            <Field label="Purchase Date" value={purchaseDate} onChange={setPurchaseDate} type="date" />
            <Field label="Invoice Number" value={invoiceNumber} onChange={setInvoiceNumber} placeholder="BLR8-449021" />
            <Field label="Serial / IMEI" value={serialNumber} onChange={setSerialNumber} placeholder="Optional" />
          </div>

          <div className="grid gap-3.5 sm:grid-cols-3">
            <Field label="Seller GSTIN" value={gstin} onChange={(v) => setGstin(v.toUpperCase())} placeholder="29AABCA..." />
            <Field label="Prior Ticket ID" value={priorTicketId} onChange={setPriorTicketId} placeholder="RNP123456" />
            <div>
              <label className="block text-xs font-bold text-ink mb-1.5">Remedy Requested</label>
              <select
                value={remedy}
                onChange={(e) => setRemedy(e.target.value as 'repair' | 'replacement' | 'refund')}
                className="bs-input"
              >
                <option value="repair">Free Repair</option>
                <option value="replacement">Replacement</option>
                <option value="refund">Full Refund</option>
              </select>
            </div>
          </div>

          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Summary of Defect / Denial *</label>
            <textarea
              rows={4}
              value={defectSummary}
              onChange={(e) => setDefectSummary(e.target.value)}
              placeholder="Describe when the defect started, service visits, and why the seller/brand response is unsatisfactory."
              className="bs-input"
            />
          </div>

          {unsupportedScriptFields.length > 0 && (
            <div
              role="alert"
              className="rounded-[4px] border border-status-warn-border bg-status-warn-bg px-4 py-3 text-xs font-medium text-status-warn-text leading-relaxed"
            >
              <strong>English-only PDF font:</strong> Non-Latin characters (such as Hindi or Telugu) in{' '}
              <strong>{unsupportedScriptFields.join(', ')}</strong> will appear blank in the downloaded PDF. Please transliterate or write those fields in English before generating.
            </div>
          )}

          <MorphButton
            type="submit"
            status={pdfStatus}
            idleLabel="Download Free Complaint Notice PDF"
            loadingLabel="Generating PDF…"
            successLabel="PDF Downloaded!"
            idleIcon={<Download className="h-4 w-4" />}
            className="bs-btn-dark w-full !py-3.5 !rounded-2xl"
          />
          <p className="text-[11px] text-ink-subtle text-center">
            Informational template only — not legal advice. Generated 100% locally in your browser.
          </p>
        </form>

        <div className="lg:col-span-5 space-y-4">
          <div className="bento-card-dark p-5 sm:p-6">
            <div className="flex items-center gap-2 text-ink font-display font-extrabold text-sm">
              <Scale className="h-4 w-4 text-status-ok-text" /> CPA 2019 Jurisdiction &amp; Fees
            </div>
            <p className="mt-1.5 text-xs text-ink-muted tabular-nums">
              Based on consideration paid (₹{Number(amountRs || 0).toLocaleString('en-IN')}).
            </p>
            <div className="mt-4 rounded-xl bg-white border border-line p-4 text-ink space-y-3 text-sm">
              <div>
                <div className="text-[10px] font-bold uppercase tracking-widest text-ink-muted">
                  Commission
                </div>
                <div className="font-display font-extrabold text-ink mt-0.5">
                  {jurisdiction.commissionName}
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3 pt-2.5 border-t border-line">
                <div>
                  <div className="text-[10px] font-bold uppercase tracking-widest text-ink-muted">
                    Statutory Fee
                  </div>
                  <div className="font-display font-extrabold tabular-nums text-status-ok-text mt-0.5">
                    {jurisdiction.filingFeeLabel}
                  </div>
                </div>
                <div>
                  <div className="text-[10px] font-bold uppercase tracking-widest text-ink-muted">
                    Limitation
                  </div>
                  <div className="font-display font-extrabold text-ink mt-0.5">
                    {jurisdiction.limitationYears} yrs (Sec. 69)
                  </div>
                </div>
              </div>
              <a
                href={jurisdiction.portalUrl}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1 text-xs font-bold text-ink hover:underline pt-1"
              >
                Open e-Jagriti Portal <ExternalLink className="h-3 w-3" />
              </a>
            </div>
            <p className="mt-3 text-[11px] text-ink-muted">
              Source: {jurisdiction.sourceLabel} · Last recorded: {jurisdiction.lastVerified}
            </p>
            <p className="mt-1 text-[11px] font-semibold text-status-warn-text">{jurisdiction.feeVerificationNote}</p>
          </div>

          <div className="bento-card p-5 sm:p-6">
            <h3 className="font-display text-sm font-extrabold text-ink">
              4-Step Indian Escalation Ladder
            </h3>
            <ol className="mt-4 space-y-3.5">
              {ESCALATION_LADDER.map((s) => (
                <li key={s.step} className="flex gap-3 text-xs">
                  <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-lg bg-primary border border-control-border text-[11px] font-extrabold text-ink">
                    {s.step}
                  </span>
                  <div>
                    <div className="font-display font-bold text-ink">{s.title}</div>
                    <div className="text-brand-700 font-semibold mt-0.5">
                      {s.channel} · wait ~{s.waitDays}d
                    </div>
                    <p className="mt-0.5 text-ink-muted leading-relaxed">{s.summary}</p>
                  </div>
                </li>
              ))}
            </ol>
          </div>
        </div>
      </div>
    </div>
  );
}

function Field({
  label,
  value,
  onChange,
  placeholder,
  type = 'text',
  required = false,
}: {
  label: string;
  value: string;
  onChange: (val: string) => void;
  placeholder?: string;
  type?: string;
  required?: boolean;
}) {
  return (
    <div>
      <label className="block text-xs font-bold text-ink mb-1.5">{label}</label>
      <input
        type={type}
        value={value}
        required={required}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="bs-input"
      />
    </div>
  );
}
