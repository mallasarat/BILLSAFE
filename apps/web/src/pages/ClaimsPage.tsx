import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Download, Scale, Sparkles } from 'lucide-react';
import {
  ESCALATION_LADDER,
  calculateCpaJurisdiction,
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
      const bytes = await generateComplaintPdfBytes({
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
      });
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
    } catch {
      setPdfStatusById((prev) => ({ ...prev, [claimId]: 'idle' }));
      showToast({ message: 'Could not generate PDF', tone: 'error' });
    }
  };

  return (
    <div className="space-y-5">
      <div>
        <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
          Claims &amp; Escalation
        </h1>
        <p className="mt-0.5 text-sm text-ink-muted">
          Move disputes from Seller → Brand → NCH 1915 → e-Jagriti with zero guesswork.
        </p>
      </div>

      {/* Soft Violet Claim Rescue Pro Card */}
      <StaggerItem index={0}>
        <div className="rounded-2xl border border-control-border bg-secondary p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-start gap-3">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-ink text-primary">
              <Sparkles className="h-5 w-5" />
            </span>
            <div>
              <h2 className="font-display text-sm font-extrabold text-ink">
                Claim Rescue Pro{' '}
                <span className="font-sans text-xs font-bold text-ink-muted">
                  · ₹299 one-time UPI
                </span>
              </h2>
              <p className="mt-0.5 text-xs text-ink-muted leading-relaxed">
                Free users get the Complaint Notice PDF below. Pro adds an e-Jagriti Filing Bundle:
                List of Dates, paginated Annexures &amp; follow-up scripts.
              </p>
            </div>
          </div>
          <span className="self-start sm:self-center rounded-full border border-pop-violet/30 bg-white px-3 py-1 text-[11px] font-bold text-pop-violet whitespace-nowrap">
            Coming in v1.1
          </span>
        </div>
      </StaggerItem>

      {claims.length === 0 ? (
        <div className="bento-card border-dashed p-10 text-center">
          <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-tint-violet text-pop-violet">
            <Scale className="h-6 w-6" />
          </span>
          <p className="mt-3 font-display text-base font-extrabold text-ink">No active claims</p>
          <p className="mt-1 text-xs text-ink-muted">
            Open any asset inside Vault and tap “Start / Escalate Claim”.
          </p>
          <Link to="/app/vault" className="mt-4 bs-btn-secondary !text-xs !py-2">
            Open Vault
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {claims.map((claim, idx) => {
            const asset = assets.find((a) => a.id === claim.asset_id);
            const jurisdiction = calculateCpaJurisdiction(asset?.amount_paise ?? 0);
            const pdfStatus = pdfStatusById[claim.id] ?? 'idle';

            return (
              <StaggerItem key={claim.id} index={idx + 1}>
                <div className="bento-card p-5 sm:p-6 space-y-4">
                  <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                    <div className="min-w-0">
                      <h3 className="font-display text-lg font-extrabold text-ink">
                        {asset?.name ?? 'Household Asset'}
                      </h3>
                      <p className="mt-0.5 text-xs font-medium text-ink-muted tabular-nums">
                        {asset ? formatInrFromPaise(asset.amount_paise) : '—'} · Ticket:{' '}
                        {claim.prior_ticket_id ?? 'None yet'} ·{' '}
                        <span className="font-bold text-pop-violet">
                          {jurisdiction.level.toUpperCase()} fee: {jurisdiction.filingFeeLabel}
                        </span>
                      </p>
                    </div>
                    <MorphButton
                      status={pdfStatus}
                      idleLabel="Notice PDF"
                      loadingLabel="Building…"
                      successLabel="PDF Ready!"
                      idleIcon={<Download className="h-3.5 w-3.5" />}
                      onClick={() => handleDownloadPdf(claim.id)}
                      className="bs-btn-dark !text-xs !py-2 !px-3.5 !rounded-2xl shrink-0"
                    />
                  </div>

                  <p className="text-sm text-ink leading-relaxed">{claim.defect_summary}</p>

                  {/* Silky Sliding Escalation Stage Stepper */}
                  <div className="overflow-x-auto no-scrollbar -mx-1 px-1">
                    <SlidingPillGroup
                      items={STAGE_ITEMS}
                      value={claim.stage}
                      size="xs"
                      pillClassName="bg-brand-700 shadow-xs"
                      className="bg-canvas w-full sm:w-auto"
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
                    <div className="border-t border-line pt-3.5">
                      <div className="text-[10px] font-bold uppercase tracking-widest text-ink-subtle mb-2">
                        Timeline
                      </div>
                      <ul className="space-y-1.5 text-xs">
                        {claim.timeline_json.map((ev, i) => (
                          <li key={`${ev.date}-${i}`} className="flex gap-2.5">
                            <span className="font-mono font-semibold text-ink-subtle shrink-0 tabular-nums">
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

      {/* Ladder Reference */}
      <div className="bento-card p-5 sm:p-6">
        <h2 className="font-display text-sm font-extrabold text-ink">
          4-Step Consumer Escalation Ladder (India)
        </h2>
        <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {ESCALATION_LADDER.map((s) => (
            <div key={s.step} className="rounded-2xl bg-canvas p-4 border border-line/80">
              <div className="inline-flex rounded-full bg-brand-50 px-2 py-0.5 text-[10px] font-bold text-brand-800">
                Step {s.step}
              </div>
              <div className="mt-2 font-display text-sm font-extrabold text-ink">{s.title}</div>
              <p className="mt-1 text-xs text-ink-muted">{s.channel}</p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
