import { useMemo, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, FileText, Trash2 } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  BRAND_GUIDES,
  assessClaimReadiness,
  calculateAssetHealth,
  evaluateRepairVsReplace,
  formatDisplayDate,
  formatInrFromPaise,
  getExtendedWarrantyCutoffRule,
  getTodayIso,
  getWarrantySummary,
  rupeesToPaise,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { ReadinessBadge, WarrantyBadge } from '../components/Badges';
import { ConfirmModal } from '../components/ui/Modal';
import { ScaleBar, SlidingPillGroup } from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

type DetailTab = 'overview' | 'documents' | 'warranty';

export function AssetDetailPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { showToast } = useToast();
  const { assets, attachments, lifecycles, profile, deleteAsset, toggleLifecycleDone, createClaim } =
    useBillSafe();

  const asset = assets.find((a) => a.id === id);
  const [tab, setTab] = useState<DetailTab>('overview');
  const [repairQuoteRs, setRepairQuoteRs] = useState('8500');
  const [repeatFailure, setRepeatFailure] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const today = getTodayIso(new Date(), profile?.timezone);

  const assetAttachments = useMemo(
    () => attachments.filter((a) => a.asset_id === id),
    [attachments, id]
  );
  const assetLifecycles = useMemo(
    () => lifecycles.filter((l) => l.asset_id === id),
    [lifecycles, id]
  );

  if (!asset) {
    return (
      <div className="bento-card p-8">
        <p className="font-display text-base font-bold text-ink">Bill not found</p>
        <p className="mt-1 text-sm text-ink-muted">It may have been deleted or moved.</p>
        <Link to="/app/vault" className="mt-4 bs-btn-secondary !text-xs">
          <ArrowLeft className="h-3.5 w-3.5" /> All bills
        </Link>
      </div>
    );
  }

  const cutoffRule = getExtendedWarrantyCutoffRule({
    category: asset.category,
    brand: asset.brand,
    warrantyMonths: asset.warranty_months,
  });
  const ws = getWarrantySummary(
    asset.purchase_date,
    asset.warranty_expires_on,
    today,
    30,
    cutoffRule?.days ?? null,
    cutoffRule?.label ?? null
  );
  const health = calculateAssetHealth({
    amountPaise: asset.amount_paise,
    purchaseDate: asset.purchase_date,
    expectedLifespanMonths: asset.expected_lifespan_months,
    todayIso: today,
  });
  const readiness = assessClaimReadiness({
    sellerName: asset.seller_name,
    invoiceNumber: asset.invoice_number,
    purchaseDate: asset.purchase_date,
    amountPaise: asset.amount_paise,
    gstin: asset.gstin,
    serialNumber: asset.serial_number,
    hasAttachment: assetAttachments.length > 0,
  });

  const repairDecision = evaluateRepairVsReplace({
    replacementPricePaise: Math.max(asset.amount_paise, 100_000),
    repairQuotePaise: rupeesToPaise(repairQuoteRs),
    ageMonths: health.ageMonths,
    expectedLifespanMonths: asset.expected_lifespan_months,
    underWarranty: ws.status === 'covered' || ws.status === 'expiring_soon',
    repeatFailure,
  });

  const matchingGuide = BRAND_GUIDES.find(
    (g) => asset.brand && g.brand.toLowerCase().includes(asset.brand.toLowerCase())
  );

  const handleStartClaim = async () => {
    try {
      await createClaim({
        asset_id: asset.id,
        stage: 'seller',
        defect_summary: `Issue raised for ${asset.name}. Preparing written notice.`,
        prior_ticket_id: null,
        requested_remedy: 'repair',
      });
      showToast('Claim tracker opened');
      navigate('/app/claims');
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'Could not open claim tracker.',
        tone: 'error',
      });
    }
  };

  const handleDeleteConfirmed = async () => {
    const removedName = asset.name;
    try {
      await deleteAsset(asset.id);
      showToast({ message: `Deleted "${removedName}"`, tone: 'info' });
      navigate('/app/vault');
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'Could not delete bill.',
        tone: 'error',
      });
    }
  };

  const statusText =
    ws.status === 'expired'
      ? 'Ended'
      : ws.status === 'expiring_soon'
        ? 'Ending soon'
        : ws.status === 'covered'
          ? 'Active'
          : 'Unknown';

  const tabItems: ReadonlyArray<{ value: DetailTab; label: string; count?: number }> = [
    { value: 'overview', label: 'Overview' },
    { value: 'documents', label: 'Documents', count: assetAttachments.length },
    { value: 'warranty', label: 'Warranty', count: assetLifecycles.length },
  ];

  const timelineNodes = [
    {
      label: 'Purchased',
      date: asset.purchase_date ? formatDisplayDate(asset.purchase_date) : 'Not recorded',
      active: Boolean(asset.purchase_date),
      urgent: false,
    },
    {
      label: ws.extendedCutoffLabel ?? 'Extended warranty cutoff',
      date: ws.extendedCutoffDate ? formatDisplayDate(ws.extendedCutoffDate) : 'Unknown / varies by brand',
      active: Boolean(ws.extendedCutoffDate),
      urgent: false,
    },
    {
      label: 'Standard warranty ends',
      date: asset.warranty_expires_on ? formatDisplayDate(asset.warranty_expires_on) : 'Not set',
      active: Boolean(asset.warranty_expires_on),
      urgent: ws.status === 'expired' || ws.status === 'expiring_soon',
    },
  ];

  return (
    <div className="space-y-6">
      <ConfirmModal
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        onConfirm={handleDeleteConfirmed}
        title="Delete this bill?"
        description={`"${asset.name}" and its attached bills, reminders, and claims will be removed from your file.`}
        confirmLabel="Delete bill"
        cancelLabel="Keep it"
        destructive
      />

      {/* Editorial Header Anchor */}
      <section className="rounded-[6px] border border-line bg-surface p-6">
        <div className="flex items-center justify-between gap-3 border-b border-line pb-4">
          <Link
            to="/app/vault"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-ink-muted hover:text-ink"
          >
            <ArrowLeft className="h-3.5 w-3.5" /> Vault
          </Link>
          <button
            type="button"
            onClick={() => setConfirmDelete(true)}
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-vermilion-text hover:underline underline-offset-4"
          >
            <Trash2 className="h-3.5 w-3.5" /> Delete
          </button>
        </div>

        <div className="mt-5 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-bold tracking-[-0.03em] text-ink leading-snug">
              {asset.name}
            </h1>
            <div className="mt-2.5 flex flex-wrap items-center gap-3">
              <WarrantyBadge status={ws.status} label={statusText} />
              <span className="font-mono text-xs sm:text-sm font-medium text-ink tabular-nums">
                {asset.warranty_expires_on
                  ? `Ends ${formatDisplayDate(asset.warranty_expires_on)}`
                  : 'Warranty end date not set'}
              </span>
              <ReadinessBadge status={readiness.status} score={readiness.score} />
            </div>
          </div>

          <div className="sm:text-right shrink-0">
            <div className="bs-eyebrow">Cost per day</div>
            <div className="mt-1 font-display text-2xl font-bold text-ink tabular-nums">
              {formatInrFromPaise(health.costPerDayPaise)}
              <span className="text-sm font-medium text-ink-muted">/d</span>
            </div>
          </div>
        </div>

        <div className="mt-5 flex flex-wrap gap-2.5">
          <Link
            to={`/app/something-broke?assetId=${encodeURIComponent(asset.id)}`}
            className="bs-btn-accent"
          >
            Get claim help
          </Link>
          <button type="button" onClick={handleStartClaim} className="bs-btn-secondary">
            Open claim tracker
          </button>
          {matchingGuide && (
            <Link to={`/guides/warranties/${matchingGuide.slug}`} className="bs-btn-secondary">
              <FileText className="h-4 w-4" /> {matchingGuide.brand} contact
            </Link>
          )}
        </div>
      </section>

      {params.get('dup') === '1' && (
        <div className="rounded-[4px] border border-status-warn-border bg-status-warn-bg px-4 py-3 text-xs font-medium text-status-warn-text">
          Duplicate check: another bill shares the same seller, invoice number, and purchase date.
        </div>
      )}

      {/* Horizontal Moodboard Tabs: Overview / Documents / Warranty */}
      <SlidingPillGroup
        items={tabItems}
        value={tab}
        onChange={setTab}
        ariaLabel="Bill detail sections"
      />

      {tab === 'overview' && (
        <div className="space-y-6">
          {/* Hairline Key-Value Ledger */}
          <section aria-labelledby="details-heading">
            <h2 id="details-heading" className="pb-2.5 border-b border-ink bs-eyebrow">
              Bill details
            </h2>
            <dl className="divide-y divide-line border-b border-line border-x bg-surface">
              <LedgerRow label="Amount paid" value={formatInrFromPaise(asset.amount_paise)} strong />
              <LedgerRow label="Seller" value={asset.seller_name ?? 'Not recorded'} />
              <LedgerRow label="Purchased" value={formatDisplayDate(asset.purchase_date)} />
              <LedgerRow label="Warranty ends" value={formatDisplayDate(asset.warranty_expires_on)} />
              <LedgerRow
                label={ws.extendedCutoffLabel ?? 'Extended warranty cutoff'}
                value={ws.extendedCutoffDate ? formatDisplayDate(ws.extendedCutoffDate) : 'Unknown / varies by brand'}
              />
              <LedgerRow label="Invoice number" value={asset.invoice_number ?? 'Not set'} mono />
              <LedgerRow label="Serial / IMEI" value={asset.serial_number ?? 'Not set'} mono />
              <LedgerRow
                label="Seller GSTIN"
                value={
                  asset.gstin
                    ? `${asset.gstin} (${asset.gstin_valid ? 'Format valid' : 'Check'})`
                    : 'Missing'
                }
                mono
              />
              <LedgerRow
                label="Category"
                value={ASSET_BENCHMARKS[asset.category]?.label ?? asset.category}
              />
              <LedgerRow
                label="Cost per day so far"
                value={`${formatInrFromPaise(health.costPerDayPaise)}/day (${health.ageMonths} of ${asset.expected_lifespan_months} mo)`}
              />
            </dl>

            {readiness.flags.length > 0 && (
              <div className="mt-4 divide-y divide-status-warn-border border border-status-warn-border rounded-[4px] bg-status-warn-row">
                {readiness.flags.map((f) => (
                  <div key={f.code} className="p-3.5 text-xs">
                    <p className="font-bold text-status-warn-text">{f.title}</p>
                    <p className="text-ink-muted mt-0.5">{f.action}</p>
                  </div>
                ))}
              </div>
            )}
          </section>

          {/* Repair vs. Replace Quote Check */}
          <section className="bento-card p-5 space-y-4">
            <div>
              <h2 className="font-display text-base font-bold text-ink">
                Repair vs. replace check
              </h2>
              <p className="mt-0.5 text-xs text-ink-muted">
                Enter a service estimate to compare against age and replacement cost.
              </p>
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <label htmlFor="repair-quote" className="block text-xs font-semibold text-ink mb-1">
                  Repair quote (₹)
                </label>
                <input
                  id="repair-quote"
                  type="number"
                  value={repairQuoteRs}
                  onChange={(e) => setRepairQuoteRs(e.target.value)}
                  className="bs-input tabular-nums"
                />
              </div>
              <label className="flex items-center gap-2 text-xs font-semibold text-ink sm:pt-6 cursor-pointer">
                <input
                  type="checkbox"
                  checked={repeatFailure}
                  onChange={(e) => setRepeatFailure(e.target.checked)}
                  className="h-4 w-4 accent-ink"
                />
                Repeat failure inside 12 months
              </label>
            </div>

            <div
              className={`rounded-[4px] border p-4 space-y-2.5 ${
                repairDecision.verdict === 'repair'
                  ? 'bg-status-ok-bg border-status-ok-border text-ink'
                  : repairDecision.verdict === 'borderline'
                    ? 'bg-status-warn-row border-status-warn-border text-ink'
                    : 'bg-status-error-bg border-status-error-border text-ink'
              }`}
            >
              <div className="flex items-baseline justify-between gap-2">
                <span className="font-display text-sm font-bold">{repairDecision.headline}</span>
                <span className="font-display text-lg font-bold tabular-nums">
                  {repairDecision.score}/100
                </span>
              </div>
              <ScaleBar
                percent={repairDecision.score}
                heightClass="h-1.5"
                colorClass={
                  repairDecision.verdict === 'replace'
                    ? 'bg-vermilion'
                    : repairDecision.verdict === 'borderline'
                      ? 'bg-status-warn-text'
                      : 'bg-ink'
                }
                trackClass="bg-white/70"
              />
              <ul className="list-disc pl-4 text-xs text-ink-muted space-y-1">
                {repairDecision.reasons.map((r) => (
                  <li key={r}>{r}</li>
                ))}
              </ul>
            </div>
          </section>
        </div>
      )}

      {tab === 'documents' && (
        <section className="bento-card overflow-hidden">
          <div className="h-[2px] w-full bg-dark" aria-hidden="true" />
          <div className="p-6">
            <div className="flex items-baseline justify-between gap-3">
              <span className="bs-eyebrow">Tax invoice · Stored copy</span>
              <ReadinessBadge status={readiness.status} score={readiness.score} />
            </div>

            {assetAttachments.some((a) => a.data_url) ? (
              <div className="mt-4 space-y-3">
                {assetAttachments
                  .filter((a) => a.data_url)
                  .map((att) => (
                    <figure key={att.id} className="space-y-2">
                      <img
                        src={att.data_url}
                        alt={att.file_name}
                        className="max-h-96 w-full rounded-[4px] border border-line bg-canvas object-contain"
                      />
                      <figcaption className="text-xs text-ink-muted tabular-nums">
                        {att.file_name} · {(att.size_bytes / 1024).toFixed(0)} KB
                      </figcaption>
                    </figure>
                  ))}
              </div>
            ) : (
              <div className="mt-4 rounded-[4px] border border-line bg-canvas p-5">
                <p className="text-sm font-semibold text-ink">
                  {asset.seller_name ?? 'Seller not recorded'}
                </p>
                <p className="mt-1 font-mono text-xs text-ink-muted">
                  {asset.gstin
                    ? `GSTIN: ${asset.gstin} (${asset.gstin_valid ? 'Format valid' : 'Check digits'})`
                    : 'GSTIN not recorded'}
                </p>
                <div className="mt-3 pt-3 border-t border-line flex items-baseline justify-between gap-2 text-sm">
                  <span className="text-ink-muted truncate">{asset.name}</span>
                  <span className="font-bold text-ink tabular-nums shrink-0">
                    {formatInrFromPaise(asset.amount_paise)}
                  </span>
                </div>
                <p className="mt-2 text-xs text-ink-muted">
                  {assetAttachments.length > 0
                    ? `${assetAttachments.length} attachment(s) on file${assetAttachments[0]?.file_name ? ` (${assetAttachments[0].file_name})` : ''}.`
                    : 'No photo or PDF attached yet.'}
                </p>
              </div>
            )}
          </div>
        </section>
      )}

      {tab === 'warranty' && (
        <div className="space-y-6">
          {/* Vertical Warranty Timeline (Moodboard Screen 6) */}
          <section className="bento-card p-6">
            <h2 className="bs-eyebrow pb-3 border-b border-line">Warranty timeline</h2>
            <ol className="mt-5 relative space-y-5 pl-6 before:absolute before:left-[7px] before:top-2 before:bottom-2 before:w-[1.5px] before:bg-line-strong">
              {timelineNodes.map((node) => (
                <li key={node.label} className="relative flex flex-col sm:flex-row sm:items-baseline sm:justify-between gap-1">
                  <span
                    aria-hidden="true"
                    className={`absolute -left-6 top-1 h-3.5 w-3.5 rounded-full border-2 ${
                      node.urgent
                        ? 'border-vermilion bg-vermilion'
                        : node.active
                          ? 'border-dark bg-dark'
                          : 'border-line-strong bg-surface'
                    }`}
                  />
                  <span className="text-sm font-semibold text-ink">{node.label}</span>
                  <span className="font-mono text-xs text-ink-muted tabular-nums">{node.date}</span>
                </li>
              ))}
            </ol>
          </section>

          {/* Reminders & Cutoffs */}
          <section aria-labelledby="schedules-heading">
            <h2 id="schedules-heading" className="pb-2.5 border-b border-ink bs-eyebrow">
              Reminders &amp; cutoffs
            </h2>
            {assetLifecycles.length === 0 ? (
              <p className="py-4 px-4 border-b border-x border-line bg-surface text-sm text-ink-muted">
                No reminders attached yet.
              </p>
            ) : (
              <ul className="divide-y divide-line border-b border-x border-line bg-surface">
                {assetLifecycles.map((lc) => (
                  <li
                    key={lc.id}
                    className="flex items-center justify-between gap-3 py-3 px-4 text-sm"
                  >
                    <div className={lc.done_at ? 'line-through text-ink-muted' : 'text-ink'}>
                      <p className="font-semibold">{lc.title}</p>
                      <p className="text-xs text-ink-muted tabular-nums">
                        Due {formatDisplayDate(lc.due_date)}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        void toggleLifecycleDone(lc.id)
                          .then(() => {
                            showToast(lc.done_at ? 'Reminder reopened' : 'Reminder marked done');
                          })
                          .catch((err) => {
                            showToast({
                              message: err instanceof Error ? err.message : 'Could not update reminder.',
                              tone: 'error',
                            });
                          });
                      }}
                      className="bs-btn-row shrink-0"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5 inline mr-1" />
                      {lc.done_at ? 'Undo' : 'Done'}
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
      )}
    </div>
  );
}

function LedgerRow({
  label,
  value,
  mono = false,
  strong = false,
}: {
  label: string;
  value: string;
  mono?: boolean;
  strong?: boolean;
}) {
  return (
    <div className="flex items-baseline justify-between gap-4 py-3 px-4">
      <dt className="text-xs sm:text-sm text-ink-muted shrink-0">{label}</dt>
      <dd
        className={`text-right break-all tabular-nums ${
          mono ? 'font-mono text-xs sm:text-[13px]' : 'text-sm'
        } ${strong ? 'font-bold text-ink' : 'font-semibold text-ink'}`}
      >
        {value}
      </dd>
    </div>
  );
}
