import { useMemo, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import {
  calculateCpaJurisdiction,
  ComplaintPdfError,
  findBrandGuideByName,
  findUnsupportedComplaintScriptFields,
  formatDisplayDate,
  formatInr,
  generateComplaintPdfBytes,
  getBrandContactSourceMeta,
  getWarrantySummary,
} from '@billsafe/core';
import { Copy, Download, ExternalLink, FileText, Mail, Phone, ShieldAlert } from 'lucide-react';
import { useBillSafe } from '../lib/store';
import { useI18n } from '../lib/i18n';
import { downloadBlob, WarrantyBadge } from '../components/Badges';
import { useToast } from '../components/ui/Toast';

export function SomethingBrokePage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { showToast } = useToast();
  const { t } = useI18n();
  const { assets, attachments, profile, createClaim } = useBillSafe();

  const initialId = params.get('assetId') ?? assets[0]?.id ?? '';
  const [selectedId, setSelectedId] = useState(initialId);
  const [defectSummary, setDefectSummary] = useState('');
  const [priorTicketId, setPriorTicketId] = useState('');
  const [remedy, setRemedy] = useState<'repair' | 'replacement' | 'refund'>('repair');
  const [savingClaim, setSavingClaim] = useState(false);
  const [draftError, setDraftError] = useState<string | null>(null);

  const selectedAsset = useMemo(
    () => assets.find((a) => a.id === selectedId) ?? assets[0] ?? null,
    [assets, selectedId]
  );

  const assetAttachments = useMemo(
    () => (selectedAsset ? attachments.filter((att) => att.asset_id === selectedAsset.id) : []),
    [attachments, selectedAsset]
  );

  const warranty = useMemo(
    () => getWarrantySummary(selectedAsset?.purchase_date ?? null, selectedAsset?.warranty_expires_on ?? null),
    [selectedAsset]
  );

  const brandGuide = useMemo(
    () => findBrandGuideByName(selectedAsset?.brand ?? selectedAsset?.name ?? null),
    [selectedAsset]
  );

  const sourceMeta = useMemo(
    () => (brandGuide ? getBrandContactSourceMeta(brandGuide) : null),
    [brandGuide]
  );

  const jurisdiction = useMemo(
    () => calculateCpaJurisdiction(selectedAsset?.amount_paise ?? 0),
    [selectedAsset]
  );

  const draftPayload = useMemo(() => {
    if (!selectedAsset) return null;
    return {
      consumerName: profile?.email?.split('@')[0] || 'Customer',
      consumerEmail: profile?.email,
      recipientName: brandGuide ? `${brandGuide.brand} Grievance Officer` : `${selectedAsset.seller_name ?? 'Seller'} Support`,
      recipientEmail: brandGuide?.grievanceEmail ?? undefined,
      productName: selectedAsset.name,
      brand: selectedAsset.brand ?? undefined,
      serialNumber: selectedAsset.serial_number ?? undefined,
      invoiceNumber: selectedAsset.invoice_number ?? undefined,
      gstin: selectedAsset.gstin ?? undefined,
      purchaseDate: selectedAsset.purchase_date ?? undefined,
      amountPaise: selectedAsset.amount_paise,
      defectSummary: defectSummary.trim(),
      priorTicketId: priorTicketId.trim() || undefined,
      requestedRemedy: remedy,
    };
  }, [selectedAsset, brandGuide, defectSummary, priorTicketId, remedy, profile?.email]);

  const unsupportedScriptFields = useMemo(
    () => (draftPayload ? findUnsupportedComplaintScriptFields(draftPayload) : []),
    [draftPayload]
  );

  const draftText = useMemo(() => {
    if (!selectedAsset) return '';
    const recipient = brandGuide ? `${brandGuide.brand} Grievance Officer` : `${selectedAsset.seller_name ?? 'Seller'} / Brand Support`;
    const summary = defectSummary.trim() || '[Describe the issue in your own words above before sending]';
    const lines = [
      `To: ${recipient}`,
      brandGuide?.grievanceEmail ? `Email: ${brandGuide.grievanceEmail}` : null,
      '',
      `Subject: Warranty Service Request — ${selectedAsset.name}${selectedAsset.invoice_number ? ` (Invoice #${selectedAsset.invoice_number})` : ''}`,
      '',
      `Product: ${selectedAsset.name}${selectedAsset.brand ? ` (${selectedAsset.brand})` : ''}`,
      `Purchase date: ${selectedAsset.purchase_date ? formatDisplayDate(selectedAsset.purchase_date) : 'Not recorded'}`,
      `Amount paid: ${formatInr(selectedAsset.amount_paise)}`,
      selectedAsset.invoice_number ? `Invoice number: ${selectedAsset.invoice_number}` : null,
      selectedAsset.serial_number ? `Serial / IMEI: ${selectedAsset.serial_number}` : null,
      selectedAsset.warranty_expires_on ? `Warranty end date: ${formatDisplayDate(selectedAsset.warranty_expires_on)}` : null,
      priorTicketId.trim() ? `Prior service ticket ID: ${priorTicketId.trim()}` : null,
      '',
      `Issue description:`,
      summary,
      '',
      `Requested remedy: ${remedy.toUpperCase()}`,
      `Please provide a written ticket ID and resolution timeline within 7 days.`,
      '',
      `Regards,`,
      profile?.email || 'Customer',
    ];
    return lines.filter((line): line is string => line !== null).join('\n');
  }, [selectedAsset, brandGuide, defectSummary, priorTicketId, remedy, profile?.email]);

  const handleCopyDraft = async () => {
    try {
      await navigator.clipboard.writeText(draftText);
      showToast('Complaint draft copied');
    } catch {
      showToast({ message: 'Could not copy draft', tone: 'error' });
    }
  };

  const handleDownloadPdf = async () => {
    if (!selectedAsset || !draftPayload) return;
    setDraftError(null);
    if (!defectSummary.trim()) {
      setDraftError('Describe what went wrong in your own words before exporting a complaint PDF.');
      return;
    }
    if (unsupportedScriptFields.length > 0) {
      setDraftError(
        `PDF download is blocked because non-Latin characters in ${unsupportedScriptFields.join(', ')} would appear blank in this English-only font.`
      );
      return;
    }
    try {
      const bytes = await generateComplaintPdfBytes(draftPayload);
      const copy = new Uint8Array(bytes.byteLength);
      copy.set(bytes);
      downloadBlob(
        new Blob([copy], { type: 'application/pdf' }),
        `BillSafe_Complaint_${selectedAsset.name.replace(/\s+/g, '_').slice(0, 32)}.pdf`
      );
      showToast('Complaint PDF downloaded');
    } catch (err) {
      const msg = err instanceof ComplaintPdfError ? err.message : 'Could not generate PDF';
      setDraftError(msg);
      showToast({ message: msg, tone: 'error' });
    }
  };

  const handleSaveClaim = async () => {
    if (!selectedAsset) return;
    setDraftError(null);
    if (!defectSummary.trim()) {
      setDraftError('Describe what went wrong before saving this claim.');
      return;
    }
    setSavingClaim(true);
    try {
      await createClaim({
        asset_id: selectedAsset.id,
        stage: brandGuide ? 'brand' : 'seller',
        defect_summary: defectSummary.trim(),
        prior_ticket_id: priorTicketId.trim() || null,
        requested_remedy: remedy,
      });
      showToast('Added to Claims tracker');
      navigate('/app/claims');
    } catch {
      showToast({ message: 'Could not save claim', tone: 'error' });
    } finally {
      setSavingClaim(false);
    }
  };

  if (assets.length === 0) {
    return (
      <div className="max-w-2xl space-y-4">
        <h1 className="font-display text-2xl font-extrabold text-ink">{t('broke.title')}</h1>
        <p className="text-sm text-ink-muted">Add a bill first so BillSafe can pull up warranty dates, receipts, and brand support details.</p>
        <Link to="/app/add" className="bs-btn-primary inline-flex">
          {t('home.addBill')}
        </Link>
      </div>
    );
  }

  return (
    <div className="max-w-4xl space-y-6">
      <div className="space-y-1">
        <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
          {t('broke.title')}
        </h1>
        <p className="text-sm text-ink-muted">{t('broke.subtitle')}</p>
      </div>

      {/* Item Picker */}
      <div className="border-b border-line pb-5 space-y-2">
        <label htmlFor="broke-asset-select" className="block text-xs font-bold uppercase tracking-wider text-ink-muted">
          {t('broke.selectItem')}
        </label>
        <select
          id="broke-asset-select"
          value={selectedAsset?.id ?? ''}
          onChange={(e) => setSelectedId(e.target.value)}
          className="bs-input max-w-xl"
        >
          {assets.map((a) => (
            <option key={a.id} value={a.id}>
              {a.name}
              {a.brand ? ` · ${a.brand}` : ''}
              {a.warranty_expires_on ? ` (Warranty ends ${formatDisplayDate(a.warranty_expires_on)})` : ''}
            </option>
          ))}
        </select>
      </div>

      {selectedAsset && (
        <div className="grid gap-6 lg:grid-cols-2">
          {/* Left column: Warranty status + Bill + Brand Contact */}
          <div className="space-y-6">
            <section className="space-y-2 border-b border-line pb-5">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-bold text-ink">{t('broke.warrantyStatus')}</h2>
                <WarrantyBadge status={warranty.status} label={warranty.label} />
              </div>
              <p className="text-sm text-ink">
                {selectedAsset.warranty_expires_on
                  ? `Warranty ends ${formatDisplayDate(selectedAsset.warranty_expires_on)}`
                  : 'Warranty end date is not recorded.'}
              </p>
              <p className="text-xs text-ink-muted">
                Jurisdiction if escalated: {jurisdiction.commissionName} · Filing fee: {jurisdiction.filingFeeLabel}
              </p>
              <p className="text-[11px] text-ink-muted">
                Source:{' '}
                <a
                  href={jurisdiction.sourceUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="underline hover:text-ink"
                >
                  {jurisdiction.sourceLabel}
                </a>{' '}
                · Last recorded: {jurisdiction.lastVerified}
              </p>
              <p className="text-[11px] text-status-warn-text">{jurisdiction.feeVerificationNote}</p>
            </section>

            <section className="space-y-2 border-b border-line pb-5">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-bold text-ink">{t('broke.bill')}</h2>
                <Link to={`/app/assets/${selectedAsset.id}`} className="text-xs font-semibold underline text-ink">
                  Open item page
                </Link>
              </div>
              <dl className="grid grid-cols-2 gap-y-1.5 text-xs">
                <dt className="text-ink-muted">Amount paid</dt>
                <dd className="font-semibold tabular-nums text-ink">{formatInr(selectedAsset.amount_paise)}</dd>
                <dt className="text-ink-muted">Invoice #</dt>
                <dd className="font-mono text-ink">{selectedAsset.invoice_number ?? 'Not saved'}</dd>
                <dt className="text-ink-muted">Purchase date</dt>
                <dd className="text-ink">{selectedAsset.purchase_date ? formatDisplayDate(selectedAsset.purchase_date) : 'Not saved'}</dd>
                <dt className="text-ink-muted">Seller GSTIN</dt>
                <dd className="font-mono text-ink">{selectedAsset.gstin ?? 'Not saved'}</dd>
              </dl>
              {assetAttachments.length > 0 ? (
                <div className="pt-2 space-y-1.5">
                  {assetAttachments.map((att) => (
                    <div key={att.id} className="flex items-center justify-between text-xs text-ink">
                      <span className="inline-flex items-center gap-1.5 truncate">
                        <FileText className="h-3.5 w-3.5 shrink-0 text-ink-muted" />
                        {att.file_name}
                      </span>
                      {att.data_url && (
                        <a
                          href={att.data_url}
                          download={att.file_name}
                          className="font-semibold underline shrink-0"
                        >
                          Download
                        </a>
                      )}
                    </div>
                  ))}
                </div>
              ) : (
                <p className="text-xs text-status-warn-text pt-1 inline-flex items-center gap-1.5">
                  <ShieldAlert className="h-3.5 w-3.5" /> No bill file attached yet. Upload one on the item page.
                </p>
              )}
            </section>

            <section className="space-y-2">
              <h2 className="text-sm font-bold text-ink">{t('broke.brandContact')}</h2>
              {brandGuide && sourceMeta ? (
                <div className="space-y-2 text-xs">
                  <p className="font-semibold text-ink">{brandGuide.brand}</p>
                  <p className="flex items-center gap-2 text-ink">
                    <Phone className="h-3.5 w-3.5 text-ink-muted" /> {brandGuide.supportPhone}
                  </p>
                  <p className="flex items-center gap-2 text-ink">
                    <Mail className="h-3.5 w-3.5 text-ink-muted" /> Support: {brandGuide.supportEmail}
                  </p>
                  <p className="text-ink">Grievance: {brandGuide.grievanceEmail}</p>
                  <div className="pt-1 space-y-1 text-[11px] text-ink-muted">
                    <p>
                      Source:{' '}
                      <a
                        href={sourceMeta.sourceUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1 underline hover:text-ink"
                      >
                        {sourceMeta.sourceLabel} <ExternalLink className="h-3 w-3" />
                      </a>{' '}
                      · Last recorded: {sourceMeta.lastVerified}
                    </p>
                    <p className="text-status-warn-text">{sourceMeta.verificationNote}</p>
                  </div>
                </div>
              ) : (
                <p className="text-xs text-ink-muted">
                  No brand contact entry found for “{selectedAsset.brand || selectedAsset.name}”. Check your invoice or the manufacturer’s official support site. BillSafe does not invent contact details.
                </p>
              )}
            </section>
          </div>

          {/* Right column: Complaint Draft */}
          <section className="space-y-4">
            <h2 className="text-sm font-bold text-ink">{t('broke.complaintDraft')}</h2>
            <div className="grid gap-3 sm:grid-cols-2">
              <label className="block space-y-1 text-xs">
                <span className="font-semibold text-ink-muted">Prior Ticket ID (optional)</span>
                <input
                  value={priorTicketId}
                  onChange={(e) => setPriorTicketId(e.target.value)}
                  placeholder="e.g. RN-2026-4412"
                  className="bs-input"
                />
              </label>
              <label className="block space-y-1 text-xs">
                <span className="font-semibold text-ink-muted">Requested remedy</span>
                <select
                  value={remedy}
                  onChange={(e) => setRemedy(e.target.value as 'repair' | 'replacement' | 'refund')}
                  className="bs-input"
                >
                  <option value="repair">Repair</option>
                  <option value="replacement">Replacement</option>
                  <option value="refund">Refund</option>
                </select>
              </label>
            </div>
            <label className="block space-y-1 text-xs">
              <span className="font-semibold text-ink-muted">What went wrong? *</span>
              <textarea
                rows={3}
                value={defectSummary}
                onChange={(e) => {
                  setDefectSummary(e.target.value);
                  setDraftError(null);
                }}
                placeholder="Describe the defect, when it started, and what support said."
                className="bs-input"
              />
            </label>
            {unsupportedScriptFields.length > 0 && (
              <div
                role="alert"
                className="rounded-[4px] border border-status-error-border bg-status-error-bg px-3.5 py-2.5 text-xs font-medium text-status-error-text"
              >
                PDF export blocked: non-Latin script in <strong>{unsupportedScriptFields.join(', ')}</strong> cannot render in this English-only font. You can still copy the draft or use English text for the PDF.
              </div>
            )}
            {draftError && unsupportedScriptFields.length === 0 && (
              <p role="alert" className="text-xs font-semibold text-status-error-text">
                {draftError}
              </p>
            )}
            <pre className="max-h-72 overflow-y-auto whitespace-pre-wrap rounded-[4px] border border-line bg-surface-subtle p-3.5 font-mono text-xs leading-relaxed text-ink">
              {draftText}
            </pre>
            <div className="flex flex-wrap gap-2">
              <button type="button" onClick={() => void handleCopyDraft()} className="bs-btn-secondary inline-flex items-center gap-1.5 text-xs">
                <Copy className="h-3.5 w-3.5" /> {t('broke.copyDraft')}
              </button>
              <button
                type="button"
                disabled={unsupportedScriptFields.length > 0}
                onClick={() => void handleDownloadPdf()}
                className="bs-btn-secondary inline-flex items-center gap-1.5 text-xs disabled:opacity-50 disabled:cursor-not-allowed"
              >
                <Download className="h-3.5 w-3.5" /> {t('broke.downloadPdf')}
              </button>
              <button type="button" disabled={savingClaim} onClick={() => void handleSaveClaim()} className="bs-btn-primary text-xs">
                {savingClaim ? 'Saving…' : t('broke.saveClaim')}
              </button>
            </div>
            {brandGuide?.grievanceEmail?.includes('@') && (
              <a
                href={`mailto:${brandGuide.grievanceEmail}?subject=${encodeURIComponent(`Warranty Request: ${selectedAsset.name}`)}&body=${encodeURIComponent(draftText)}`}
                className="inline-flex items-center gap-1.5 text-xs font-semibold underline text-ink"
              >
                <Mail className="h-3.5 w-3.5" /> Open draft in email app
              </a>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
