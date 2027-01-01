import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Download, Scale } from 'lucide-react';
import {
  ComplaintPdfError,
  ESCALATION_LADDER,
  calculateCpaJurisdiction,
  findUnsupportedComplaintScriptFields,
  formatDisplayDate,
  formatInrFromPaise,
  generateComplaintPdfBytes,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { downloadBlob } from '../components/Badges';
import {
  MorphButton,
  SlidingPillGroup,
  StaggerItem,
  type MorphStatus,
} from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

type ClaimStage = 'seller' | 'brand' | 'nch' | 'ejagriti' | 'resolved';

const STAGE_ITEMS: ReadonlyArray<{ value: ClaimStage; label: string }> = [
  { value: 'seller', label: 'Seller' },
  { value: 'brand', label: 'Brand' },
  { value: 'nch', label: 'NCH 1915' },
  { value: 'ejagriti', label: 'e-Jagriti' },
  { value: 'resolved', label: 'Resolved' },
];

export function ClaimsPage() {
  const { claims, assets, profile, updateClaimStage } = useBillSafe();
  const { showToast } = useToast();
  const [pdfStatusById, setPdfStatusById] = useState<Record<string, MorphStatus>>({});

  const handleDownloadPdf = async (claimId: string) => {
    const claim = claims.find((c) => c.id === claimId);
    const asset = assets.find((a) => a.id === claim?.asset_id);
    if (!claim || !asset) return;
    setPdfStatusById((prev) => ({ ...prev, [claimId]: 'loading' }));
    try {
      const payload = {
        consumerName: profile?.email.split('@')[0] ?? 'Consumer',
        consumerEmail: profile?.email,
        recipientName: `${asset.brand ?? asset.seller_name ?? 'Brand'} Grievance Officer`,
        productName: asset.name,
        brand: asset.brand ?? undefined,
        serialNumber: asset.serial_number ?? undefined,
        invoiceNumber: asset.invoice_number ?? undefined,
        gstin: asset.gstin ?? undefined,
        purchaseDate: asset.purchase_date ?? undefined,
        amountPaise: asset.amount_paise,
        defectSummary: claim.defect_summary,
        priorTicketId: claim.prior_ticket_id ?? undefined,
        requestedRemedy: claim.requested_remedy,
      };
      const unsupportedFields = findUnsupportedComplaintScriptFields(payload);
      if (unsupportedFields.length > 0) {
        setPdfStatusById((prev) => ({ ...prev, [claimId]: 'idle' }));
        showToast({
          message: `PDF export blocked: non-English script in ${unsupportedFields.join(', ')} would appear blank. Edit the claim in English first.`,
          tone: 'error',
        });
        return;
      }
      const bytes = await generateComplaintPdfBytes(payload);
      const copy = new Uint8Array(bytes.byteLength);
      copy.set(bytes);
      downloadBlob(
        new Blob([copy], { type: 'application/pdf' }),
        `BillSafe_Claim_${asset.brand ?? 'Notice'}.pdf`
      );
      setPdfStatusById((prev) => ({ ...prev, [claimId]: 'success' }));
      showToast('Complaint Notice PDF downloaded!');
      window.setTimeout(() => {
        setPdfStatusById((prev) => ({ ...prev, [claimId]: 'idle' }));
      }, 2000);
    } catch (err) {
      setPdfStatusById((prev) => ({ ...prev, [claimId]: 'idle' }));
      showToast({
        message: err instanceof ComplaintPdfError ? err.message : 'Could not generate PDF',
        tone: 'error',
      });
    }
  };

  return (
    <div className="space-y-8">
      <div className="border-b border-ink pb-5">
        <p className="bs-eyebrow">Escalation &amp; Consumer Rights</p>
        <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
          Claims &amp; complaints
        </h1>
        <p className="mt-1 text-sm text-ink-muted">
          Track disputes from Seller → Brand → NCH 1915 → e-Jagriti with clear timestamps.
        </p>
      </div>

      {claims.length === 0 ? (
        <div className="rounded-[6px] border border-dashed border-line-strong bg-surface p-10 text-center">
          <Scale className="mx-auto h-7 w-7 text-ink-muted" strokeWidth={1.5} />
          <p className="mt-3 font-display text-base font-semibold text-ink">No active claims</p>
          <p className="mt-1 text-xs text-ink-muted max-w-sm mx-auto leading-relaxed">
            Open any item in your vault or use Get Claim Help to draft a notice and begin tracking.
          </p>
          <div className="mt-5 flex flex-wrap justify-center gap-2.5">
            <Link to="/app/something-broke" className="bs-btn-primary !text-xs">
              Get claim help
            </Link>
            <Link to="/app/vault" className="bs-btn-secondary !text-xs">
              Open vault
            </Link>
          </div>
        </div>
      ) : (
        <div className="space-y-5">
          {claims.map((claim, idx) => {
            const asset = assets.find((a) => a.id === claim.asset_id);
            const jurisdiction = calculateCpaJurisdiction(asset?.amount_paise ?? 0);
            const pdfStatus = pdfStatusById[claim.id] ?? 'idle';

            return (
              <StaggerItem key={claim.id} index={idx}>
                <div className="bento-card p-6 space-y-5">
                  <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                    <div className="min-w-0">
                      <h3 className="font-display text-lg font-semibold text-ink">
                        {asset?.name ?? 'Household Item'}
                      </h3>
                      <p className="mt-1 font-mono text-xs text-ink-muted tabular-nums">
                        {asset ? formatInrFromPaise(asset.amount_paise) : '—'} · Ticket:{' '}
                        {claim.prior_ticket_id ?? 'None yet'} · {jurisdiction.level.toUpperCase()} fee:{' '}
                        {jurisdiction.filingFeeLabel}
                      </p>
                    </div>
                    <MorphButton
                      status={pdfStatus}
                      idleLabel="Notice PDF"
                      loadingLabel="Building…"
                      successLabel="Ready"
                      idleIcon={<Download className="h-3.5 w-3.5" />}
                      onClick={() => handleDownloadPdf(claim.id)}
                      className="bs-btn-primary !text-xs !py-2 !px-3.5 shrink-0"
                    />
                  </div>

                  <p className="text-sm text-ink leading-relaxed">{claim.defect_summary}</p>

                  <div className="overflow-x-auto no-scrollbar">
                    <SlidingPillGroup
                      items={STAGE_ITEMS}
                      value={claim.stage}
                      size="xs"
                      ariaLabel="Claim escalation stage"
                      onChange={(stage) => {
                        void updateClaimStage(claim.id, stage)
                          .then(() => {
                            showToast(`Stage updated → ${stage === 'ejagriti' ? 'e-Jagriti' : stage}`);
                          })
                          .catch((err) => {
                            showToast({
                              message: err instanceof Error ? err.message : 'Could not update claim stage.',
                              tone: 'error',
                            });
                          });
                      }}
                    />
                  </div>

                  {claim.timeline_json.length > 0 && (
                    <div className="border-t border-line pt-4">
                      <div className="bs-eyebrow mb-2.5">Timeline</div>
                      <ul className="space-y-2 text-xs">
                        {claim.timeline_json.map((ev, i) => (
                          <li key={`${ev.date}-${i}`} className="flex gap-3">
                            <span className="font-mono text-ink-muted shrink-0 tabular-nums w-24">
                              {formatDisplayDate(ev.date)}
                            </span>
                            <span className="text-ink">{ev.note}</span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}
                </div>
              </StaggerItem>
            );
          })}
        </div>
      )}

      {/* 4-Step Escalation Ladder */}
      <section className="rounded-[6px] border border-line bg-surface p-6">
        <div className="border-b border-line pb-3">
          <h2 className="bs-eyebrow">Consumer escalation ladder (India · CPA 2019)</h2>
        </div>
        <div className="mt-4 grid gap-px bg-line border border-line sm:grid-cols-2 lg:grid-cols-4">
          {ESCALATION_LADDER.map((s) => (
            <div key={s.step} className="bg-surface p-4">
              <div className="font-mono text-[11px] font-semibold text-vermilion-text tabular-nums">
                0{s.step}
              </div>
              <div className="mt-2 font-display text-sm font-semibold text-ink">{s.title}</div>
              <p className="mt-1 text-xs text-ink-muted leading-relaxed">{s.channel}</p>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
