import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Check, CheckCircle2, Copy, Plus } from 'lucide-react';
import {
  assessClaimReadiness,
  diffDays,
  formatDisplayDate,
  formatInrFromPaise,
  getTodayIso,
  getWarrantySummary,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { INBOUND_EMAIL_DOMAIN } from '../lib/config';
import { useToast } from '../components/ui/Toast';

export function HomePage() {
  const { profile, assets, attachments, lifecycles, claims, toggleLifecycleDone, mode } =
    useBillSafe();
  const { showToast } = useToast();
  const [copied, setCopied] = useState(false);
  const [showAllDeadlines, setShowAllDeadlines] = useState(false);

  const today = getTodayIso(new Date(), profile?.timezone);
  const inboundAddress = `${profile?.inbound_email_token ?? 'bs-demo'}@${INBOUND_EMAIL_DOMAIN}`;

  const coveredCount = assets.filter((a) => {
    const status = getWarrantySummary(a.purchase_date, a.warranty_expires_on, today).status;
    return status === 'covered' || status === 'expiring_soon';
  }).length;
  const allOpenLifecycles = lifecycles
    .filter((l) => !l.done_at)
    .sort((a, b) => a.due_date.localeCompare(b.due_date));
  const openLifecycles = showAllDeadlines ? allOpenLifecycles : allOpenLifecycles.slice(0, 6);

  const atRiskEntries = assets
    .map((asset) => {
      const hasAtt = attachments.some((att) => att.asset_id === asset.id);
      const report = assessClaimReadiness({
        sellerName: asset.seller_name,
        invoiceNumber: asset.invoice_number,
        purchaseDate: asset.purchase_date,
        amountPaise: asset.amount_paise,
        gstin: asset.gstin,
        serialNumber: asset.serial_number,
        hasAttachment: hasAtt,
      });
      return { asset, report };
    })
    .filter(({ report }) => report.status !== 'ready');

  const openClaimsCount = claims.filter((c) => c.stage !== 'resolved').length;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(inboundAddress);
      setCopied(true);
      showToast('Forwarding address copied');
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      showToast({ message: 'Could not copy automatically', tone: 'error' });
    }
  };

  const handleToggle = async (id: string, title: string) => {
    try {
      await toggleLifecycleDone(id);
      showToast({
        message: `Marked done: ${title}`,
        actionLabel: 'Undo',
        onAction: () => {
          void toggleLifecycleDone(id).catch((err) => {
            showToast({
              message: err instanceof Error ? err.message : 'Could not undo reminder update.',
              tone: 'error',
            });
          });
        },
      });
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'Could not update reminder.',
        tone: 'error',
      });
    }
  };

  return (
    <div className="bs-dashboard space-y-6">
      {/* Light Glass Summary Card (blurred, NO nested blur inside) */}
      <section className="bs-glass rounded-2xl p-5 sm:p-6">
        <p className="text-[11px] font-bold uppercase tracking-widest text-ink-muted tabular-nums">
          {formatDisplayDate(today)} · Household File
        </p>
        <div className="mt-2 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <h1 className="font-display text-2xl sm:text-[28px] font-bold leading-tight text-ink">
              What needs attention
            </h1>
            <p className="mt-1 text-sm text-ink-muted tabular-nums">
              {allOpenLifecycles.length} upcoming · {coveredCount} active warrant
              {coveredCount === 1 ? 'y' : 'ies'}
              {openClaimsCount > 0 ? ` · ${openClaimsCount} open claim${openClaimsCount === 1 ? '' : 's'}` : ''}
            </p>
          </div>
          <div className="flex flex-wrap gap-2 shrink-0">
            <Link to="/app/something-broke" className="bs-btn-secondary">
              Something broke?
            </Link>
            <Link to="/app/add" className="bs-btn-primary">
              <Plus className="h-4 w-4" strokeWidth={2.5} /> Add bill
            </Link>
          </div>
        </div>
      </section>

      {/* Empty State */}
      {assets.length === 0 ? (
        <section className="bento-card p-6 sm:p-8">
          <h2 className="font-display text-lg font-bold text-ink">No bills filed yet</h2>
          <p className="mt-1.5 text-sm text-ink-muted max-w-md">
            Add a bill photo or PDF to track warranty dates, Day-300 extended warranty cutoffs, and service reminders in IST.
          </p>
          <div className="mt-5">
            <Link to="/app/add" className="bs-btn-primary">
              <Plus className="h-4 w-4" strokeWidth={2.5} /> Add bill
            </Link>
          </div>
        </section>
      ) : (
        <>
          {/* Attention List — nearly solid surface, NO blur */}
          <section aria-labelledby="attention-heading">
            <div className="flex items-baseline justify-between pb-2 border-b border-control-border">
              <h2
                id="attention-heading"
                className="text-[11px] font-bold uppercase tracking-widest text-ink-muted"
              >
                Due &amp; Upcoming
              </h2>
              <span className="text-xs font-semibold text-ink-muted tabular-nums">
                {allOpenLifecycles.length} item{allOpenLifecycles.length === 1 ? '' : 's'}
              </span>
            </div>

            {openLifecycles.length === 0 ? (
              <div className="py-5 px-4 bs-list-surface rounded-t-none border-t-0 flex items-center gap-2.5 text-sm font-medium text-status-ok-text">
                <CheckCircle2 className="h-4 w-4 shrink-0" />
                <span>Nothing due right now. All saved bills are up to date.</span>
              </div>
            ) : (
              <ul className="bs-list-surface rounded-t-none border-t-0 divide-y divide-line">
                {openLifecycles.map((lc) => {
                  const daysLeft = diffDays(today, lc.due_date);
                  const overdue = daysLeft < 0;
                  const soon = daysLeft <= 14;
                  const barColor = overdue
                    ? 'bg-status-error-text'
                    : soon
                    ? 'bg-status-warn-text'
                    : 'bg-status-ok-text';
                  const pillClass = overdue
                    ? 'bg-status-error-bg text-status-error-text border-status-error-border'
                    : soon
                    ? 'bg-status-warn-bg text-status-warn-text border-status-warn-border'
                    : 'bg-status-ok-bg text-status-ok-text border-status-ok-border';
                  const pillLabel = overdue
                    ? `Overdue ${Math.abs(daysLeft)}d`
                    : daysLeft === 0
                    ? 'Due today'
                    : daysLeft <= 30
                    ? `In ${daysLeft} days`
                    : `${daysLeft} days left`;

                  return (
                    <li
                      key={lc.id}
                      className="relative flex items-start justify-between gap-3 py-3.5 pl-4 pr-3 sm:pr-4"
                    >
                      <span
                        aria-hidden="true"
                        className={`absolute inset-y-0 left-0 w-[4px] ${barColor}`}
                      />
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <Link
                            to={lc.asset_id ? `/app/assets/${lc.asset_id}` : '/app/vault'}
                            className="text-[15px] font-semibold text-ink hover:underline truncate"
                          >
                            {lc.title}
                          </Link>
                          <span
                            className={`inline-flex items-center rounded-md border px-2 py-0.5 text-[11px] font-bold tabular-nums whitespace-nowrap ${pillClass}`}
                          >
                            {pillLabel}
                          </span>
                        </div>
                        <p className="mt-1 text-xs text-ink-muted tabular-nums">
                          {lc.kind === 'extended_warranty_cutoff' ? 'Day-300 cutoff · ' : 'Due '}
                          {formatDisplayDate(lc.due_date)}
                          {lc.repeat_interval_days ? ` · every ${lc.repeat_interval_days} days` : ''}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => handleToggle(lc.id, lc.title)}
                        className="bs-btn-row shrink-0"
                      >
                        Mark done
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}

            {allOpenLifecycles.length > 6 && (
              <button
                type="button"
                onClick={() => setShowAllDeadlines((v) => !v)}
                className="mt-3 text-xs font-bold text-ink hover:underline"
              >
                {showAllDeadlines
                  ? 'Show fewer'
                  : `Show all ${allOpenLifecycles.length} deadlines`}
              </button>
            )}
          </section>

          {/* Recently Filed — nearly solid list, Space Grotesk amounts */}
          <section aria-labelledby="recent-heading">
            <div className="flex items-baseline justify-between pb-2 border-b border-control-border">
              <h2
                id="recent-heading"
                className="text-[11px] font-bold uppercase tracking-widest text-ink-muted"
              >
                Recently filed
              </h2>
              <Link
                to="/app/vault"
                className="inline-flex items-center gap-1 text-xs font-bold text-ink hover:underline"
              >
                All {assets.length} bills <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
            <ul className="bs-list-surface rounded-t-none border-t-0 divide-y divide-line">
              {assets.slice(0, 5).map((a) => {
                const ws = getWarrantySummary(a.purchase_date, a.warranty_expires_on, today);
                const statusColor =
                  ws.status === 'expired'
                    ? 'text-status-error-text'
                    : ws.status === 'expiring_soon'
                    ? 'text-status-warn-text'
                    : ws.status === 'covered'
                    ? 'text-status-ok-text'
                    : 'text-ink-muted';
                const statusPrefix =
                  ws.status === 'expired'
                    ? 'Ended'
                    : ws.status === 'expiring_soon'
                    ? 'Ending soon'
                    : ws.status === 'covered'
                    ? 'Active'
                    : 'Needs details';
                return (
                  <li key={a.id}>
                    <Link
                      to={`/app/assets/${a.id}`}
                      className="flex items-center justify-between gap-3 py-3.5 px-3 sm:px-4 hover:bg-header/40 transition-colors"
                    >
                      <div className="min-w-0">
                        <p className="text-[15px] font-semibold text-ink truncate">{a.name}</p>
                        <p className="mt-0.5 text-xs text-ink-muted tabular-nums">
                          <span className={`font-semibold ${statusColor}`}>{statusPrefix}</span>
                          {a.warranty_expires_on
                            ? ` · Warranty ends ${formatDisplayDate(a.warranty_expires_on)}`
                            : ''}
                        </p>
                      </div>
                      <span className="font-display text-[15px] font-bold text-ink tabular-nums shrink-0">
                        {formatInrFromPaise(a.amount_paise)}
                      </span>
                    </Link>
                  </li>
                );
              })}
            </ul>
          </section>

          {/* Bills Needing Details — distinct amber status tint */}
          {atRiskEntries.length > 0 && (
            <section aria-labelledby="review-heading">
              <div className="flex items-baseline justify-between pb-2 border-b border-status-warn-border">
                <h2
                  id="review-heading"
                  className="text-[11px] font-bold uppercase tracking-widest text-status-warn-text"
                >
                  Bills to check
                </h2>
                <span className="text-xs font-semibold text-status-warn-text tabular-nums">
                  {atRiskEntries.length} incomplete
                </span>
              </div>
              <ul className="divide-y divide-status-warn-border border border-t-0 border-status-warn-border rounded-b-[14px] overflow-hidden bg-status-warn-row">
                {atRiskEntries.slice(0, 4).map(({ asset: a, report }) => (
                  <li key={a.id}>
                    <Link
                      to={`/app/assets/${a.id}`}
                      className="flex items-center justify-between gap-3 py-3 px-4 hover:bg-status-warn-bg transition-colors"
                    >
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-ink truncate">{a.name}</p>
                        <p className="text-xs text-status-warn-text truncate">
                          {report.flags[0]?.title ?? 'Add missing invoice fields'}
                        </p>
                      </div>
                      <span className="text-xs font-bold text-status-warn-text shrink-0">Review →</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </>
      )}

      {/* Glass Sync & Forwarding Summary Card (NO nested blur) */}
      <section className="bs-glass rounded-2xl p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-xs font-bold text-ink">
            <span className="h-2 w-2 rounded-full bg-status-ok-text shrink-0" aria-hidden="true" />
            <span>
              {mode === 'demo' ? 'Local demo file' : 'Synced'} · {assets.length} item
              {assets.length === 1 ? '' : 's'} on file · All dates IST
            </span>
          </div>
          <p className="mt-1 font-mono text-xs text-ink-muted truncate">{inboundAddress}</p>
        </div>
        <button
          type="button"
          onClick={handleCopy}
          className="bs-btn-secondary !min-h-[40px] !py-1.5 !px-3 !text-xs shrink-0"
        >
          {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
          {copied ? 'Copied' : 'Copy forwarding address'}
        </button>
      </section>
    </div>
  );
}
