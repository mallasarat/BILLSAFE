import { useMemo, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  FileText,
  Scale,
  Trash2,
  Wrench,
} from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  BRAND_GUIDES,
  assessClaimReadiness,
  calculateAssetHealth,
  evaluateRepairVsReplace,
  formatDisplayDate,
  formatInrFromPaise,
  getTodayIstIso,
  getWarrantySummary,
  rupeesToPaise,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { ReadinessBadge, WarrantyBadge } from '../components/Badges';
import { ConfirmModal } from '../components/ui/Modal';
import { ScaleBar } from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

export function AssetDetailPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { showToast } = useToast();
  const { assets, attachments, lifecycles, deleteAsset, toggleLifecycleDone, createClaim } =
    useBillSafe();

  const asset = assets.find((a) => a.id === id);
  const [repairQuoteRs, setRepairQuoteRs] = useState('8500');
  const [repeatFailure, setRepeatFailure] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const today = getTodayIstIso();

  const assetAttachments = useMemo(() => attachments.filter((a) => a.asset_id === id), [attachments, id]);
  const assetLifecycles = useMemo(() => lifecycles.filter((l) => l.asset_id === id), [lifecycles, id]);

  if (!asset) {
    return (
      <div className="bento-card p-10 text-center">
        <p className="font-display text-base font-extrabold text-ink">Asset not found</p>
        <Link to="/app/vault" className="mt-4 bs-btn-secondary !text-xs !py-2">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to Vault
        </Link>
      </div>
    );
  }

  const ws = getWarrantySummary(asset.purchase_date, asset.warranty_expires_on, today);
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
    await createClaim({
      asset_id: asset.id,
      stage: 'seller',
      defect_summary: `Issue raised for ${asset.name}. Preparing written notice.`,
      prior_ticket_id: null,
      requested_remedy: 'repair',
    });
    showToast('Claim tracker opened!');
    navigate('/app/claims');
  };

  const handleDeleteConfirmed = async () => {
    const removedName = asset.name;
    await deleteAsset(asset.id);
    showToast({ message: `Deleted "${removedName}"`, tone: 'info' });
    navigate('/app/vault');
  };

  return (
    <div className="space-y-5">
      <ConfirmModal
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        onConfirm={handleDeleteConfirmed}
        title="Delete this asset?"
        description={`"${asset.name}" and its attached bills, reminders, and claims will be removed from your vault.`}
        confirmLabel="Delete Asset"
        cancelLabel="Keep It"
        destructive
      />

      <div className="flex items-center justify-between gap-4">
        <Link
          to="/app/vault"
          className="inline-flex items-center gap-1.5 rounded-full border border-line bg-white px-3 py-1.5 text-xs font-bold text-ink-muted hover:text-ink transition-colors"
        >
          <ArrowLeft className="h-3.5 w-3.5" /> Vault
        </Link>
        <div className="flex flex-wrap items-center gap-2">
          <Link
            to={`/app/something-broke?assetId=${encodeURIComponent(asset.id)}`}
            className="inline-flex items-center gap-1.5 rounded-full border border-line bg-white px-3 py-1.5 text-xs font-bold text-ink hover:bg-canvas transition-colors"
          >
            Something broke?
          </Link>
          <button
            type="button"
            onClick={() => setConfirmDelete(true)}
            className="inline-flex items-center gap-1.5 rounded-full border border-rose-200 bg-tint-coral px-3 py-1.5 text-xs font-bold text-rose-700 hover:bg-rose-100 transition-colors active:scale-95"
          >
            <Trash2 className="h-3.5 w-3.5" /> Delete
          </button>
        </div>
      </div>

      {params.get('dup') === '1' && (
        <div className="rounded-2xl border border-amber-300/80 bg-tint-cream px-4 py-3 text-xs font-medium text-amber-950 flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 shrink-0 text-pop-butter" />
          Duplicate invoice guard: another asset shares the same seller, invoice number &amp; purchase date.
        </div>
      )}

      {/* Hero Bento Card */}
      <div className="bento-card p-5 sm:p-6">
        <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4">
          <div className="min-w-0">
            <div className="text-[10px] font-bold uppercase tracking-widest text-ink-subtle">
              {ASSET_BENCHMARKS[asset.category]?.label ?? asset.category} · added via {asset.ingest_source}
            </div>
            <h1 className="mt-1 font-display text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
              {asset.name}
            </h1>
            <p className="mt-1 text-sm text-ink-muted">
              {asset.seller_name ?? 'Unknown seller'} · Purchased {formatDisplayDate(asset.purchase_date)}
            </p>
          </div>
          <div className="flex flex-wrap gap-2 shrink-0">
            <WarrantyBadge status={ws.status} label={ws.label} />
            <ReadinessBadge status={readiness.status} score={readiness.score} />
          </div>
        </div>

        {/* 4 Metric Pills */}
        <div className="mt-5 grid gap-2.5 grid-cols-2 sm:grid-cols-4">
          <div className="rounded-2xl bg-canvas p-3.5">
            <div className="text-[11px] font-semibold text-ink-muted">Purchase Price</div>
            <div className="font-display text-lg sm:text-xl font-extrabold tabular-nums text-ink mt-0.5">
              {formatInrFromPaise(asset.amount_paise)}
            </div>
          </div>
          <div className="rounded-2xl bg-tint-mint p-3.5">
            <div className="text-[11px] font-semibold text-brand-800/80">Cost-Per-Day</div>
            <div className="font-display text-lg sm:text-xl font-extrabold tabular-nums text-brand-700 mt-0.5">
              {formatInrFromPaise(health.costPerDayPaise)}/d
            </div>
          </div>
          <div className="rounded-2xl bg-canvas p-3.5">
            <div className="text-[11px] font-semibold text-ink-muted">Age / Lifespan</div>
            <div className="font-display text-lg sm:text-xl font-extrabold tabular-nums text-ink mt-0.5">
              {health.ageMonths} / {asset.expected_lifespan_months}m
            </div>
          </div>
          <div className="rounded-2xl bg-canvas p-3.5">
            <div className="text-[11px] font-semibold text-ink-muted">Full-Life Cost</div>
            <div className="font-display text-lg sm:text-xl font-extrabold tabular-nums text-ink mt-0.5">
              {formatInrFromPaise(health.projectedDailyCostAtLifespanPaise)}/d
            </div>
          </div>
        </div>

        <div className="mt-4">
          <div className="flex justify-between text-xs font-semibold text-ink-muted mb-1.5">
            <span>Expected household lifespan used</span>
            <span className="tabular-nums text-ink">{health.lifespanUsedPercent}%</span>
          </div>
          <ScaleBar
            percent={health.lifespanUsedPercent}
            heightClass="h-2.5"
            trackClass="bg-canvas"
            colorClass={
              health.healthBand === 'past_expected'
                ? 'bg-pop-coral'
                : health.healthBand === 'aging'
                ? 'bg-pop-butter'
                : 'bg-brand-600'
            }
          />
        </div>

        <div className="mt-5 flex flex-wrap gap-2.5">
          <button type="button" onClick={handleStartClaim} className="bs-btn-dark !rounded-2xl">
            <Scale className="h-4 w-4 text-mint" /> Start / Escalate Claim
          </button>
          {matchingGuide && (
            <Link to={`/guides/warranties/${matchingGuide.slug}`} className="bs-btn-secondary !rounded-2xl">
              <FileText className="h-4 w-4" /> {matchingGuide.brand} Guide
            </Link>
          )}
        </div>
      </div>

      {/* Split Panels */}
      <div className="grid gap-4 lg:grid-cols-12">
        <div className="lg:col-span-6 space-y-4">
          <section className="bento-card p-5">
            <h2 className="font-display text-base font-extrabold text-ink">Invoice Metadata</h2>
            <dl className="mt-3 grid grid-cols-2 gap-3 text-sm">
              <MetaRow label="Invoice No." value={asset.invoice_number ?? '—'} />
              <MetaRow label="Serial / IMEI" value={asset.serial_number ?? 'Not set'} mono />
              <MetaRow
                label="GSTIN"
                value={asset.gstin ? `${asset.gstin} ${asset.gstin_valid ? '✓' : '⚠'}` : 'Missing'}
                mono
              />
              <MetaRow label="Warranty Expiry" value={formatDisplayDate(asset.warranty_expires_on)} />
              <MetaRow label="Day-300 Cutoff" value={formatDisplayDate(ws.extendedCutoffDate)} />
              <MetaRow label="Attachments" value={`${assetAttachments.length} file(s)`} />
            </dl>
            {readiness.flags.length > 0 && (
              <div className="mt-4 space-y-2 border-t border-line pt-4">
                <div className="text-[11px] font-bold uppercase tracking-widest text-amber-800">
                  Claim-Readiness Warnings
                </div>
                {readiness.flags.map((f) => (
                  <div
                    key={f.code}
                    className="rounded-2xl bg-tint-cream border border-amber-300/70 p-3 text-xs"
                  >
                    <div className="font-bold text-amber-950">{f.title}</div>
                    <div className="text-amber-900 mt-0.5">{f.action}</div>
                  </div>
                ))}
              </div>
            )}
          </section>

          <section className="bento-card p-5">
            <h2 className="font-display text-base font-extrabold text-ink flex items-center gap-2">
              <span className="inline-flex h-7 w-7 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                <Wrench className="h-4 w-4" />
              </span>
              Schedules &amp; Cutoffs
            </h2>
            {assetLifecycles.length === 0 ? (
              <p className="mt-3 text-xs text-ink-muted">No schedules attached yet.</p>
            ) : (
              <ul className="mt-3 space-y-2">
                {assetLifecycles.map((lc) => (
                  <li
                    key={lc.id}
                    className="rounded-2xl border border-line bg-canvas/50 px-3.5 py-2.5 flex items-center justify-between gap-2 text-sm"
                  >
                    <div className={lc.done_at ? 'line-through opacity-50' : ''}>
                      <div className="font-bold text-ink text-xs sm:text-sm">{lc.title}</div>
                      <div className="text-[11px] text-ink-muted">
                        Due {formatDisplayDate(lc.due_date)}
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => {
                        toggleLifecycleDone(lc.id);
                        showToast(lc.done_at ? 'Reminder reopened' : 'Reminder marked done!');
                      }}
                      className="rounded-xl border border-line bg-white px-2.5 py-1.5 text-xs font-bold hover:border-brand-500 hover:text-brand-700 active:scale-95 transition shrink-0"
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

        <section className="lg:col-span-6 bento-card p-5 self-start">
          <h2 className="font-display text-base font-extrabold text-ink">
            Repair vs. Replace Quote Check
          </h2>
          <p className="mt-1 text-xs text-ink-muted">
            Got a technician estimate? Check objectively if it&apos;s worth fixing.
          </p>

          <div className="mt-4 space-y-3">
            <div>
              <label className="block text-xs font-bold text-ink mb-1.5">Repair Quote (₹)</label>
              <input
                type="number"
                value={repairQuoteRs}
                onChange={(e) => setRepairQuoteRs(e.target.value)}
                className="bs-input tabular-nums"
              />
            </div>
            <label className="flex items-center gap-2 text-xs font-semibold text-ink cursor-pointer">
              <input
                type="checkbox"
                checked={repeatFailure}
                onChange={(e) => setRepeatFailure(e.target.checked)}
                className="accent-brand-700"
              />
              This is a repeat failure inside 12 months
            </label>
          </div>

          <div
            className={`mt-4 rounded-2xl border p-4 ${
              repairDecision.verdict === 'repair'
                ? 'bg-tint-mint border-brand-200 text-brand-950'
                : repairDecision.verdict === 'borderline'
                ? 'bg-tint-cream border-amber-300/80 text-amber-950'
                : 'bg-tint-coral border-rose-200 text-rose-950'
            }`}
          >
            <div className="flex items-baseline justify-between gap-2">
              <span className="font-display text-sm font-extrabold">{repairDecision.headline}</span>
              <span className="font-display text-xl font-extrabold tabular-nums">
                {repairDecision.score}/100
              </span>
            </div>
            <ul className="mt-2 list-disc pl-4 text-xs space-y-1">
              {repairDecision.reasons.map((r) => (
                <li key={r}>{r}</li>
              ))}
            </ul>
          </div>

          {assetAttachments.some((a) => a.data_url) && (
            <div className="mt-5 pt-4 border-t border-line">
              <div className="text-[11px] font-bold uppercase tracking-widest text-ink-subtle mb-2">
                Attached Receipt Preview
              </div>
              {assetAttachments
                .filter((a) => a.data_url)
                .map((att) => (
                  <img
                    key={att.id}
                    src={att.data_url}
                    alt={att.file_name}
                    className="max-h-60 rounded-2xl border border-line bg-canvas object-contain"
                  />
                ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

function MetaRow({ label, value, mono = false }: { label: string; value: string; mono?: boolean }) {
  return (
    <div className="rounded-xl bg-canvas/60 px-3 py-2">
      <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-subtle">{label}</dt>
      <dd className={`mt-0.5 font-bold text-ink break-all ${mono ? 'font-mono text-xs' : 'text-xs sm:text-sm'}`}>
        {value}
      </dd>
    </div>
  );
}
