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
  const expiringSoonCount = assets.filter(
    (a) => getWarrantySummary(a.purchase_date, a.warranty_expires_on, today).status === 'expiring_soon'
  ).length;
  const expiredCount = assets.filter(
    (a) => getWarrantySummary(a.purchase_date, a.warranty_expires_on, today).status === 'expired'
  ).length;

  const allOpenLifecycles = lifecycles
    .filter((l) => !l.done_at)
    .sort((a, b) => a.due_date.localeCompare(b.due_date));
  const openLifecycles = showAllDeadlines ? allOpenLifecycles : allOpenLifecycles.slice(0, 6);

  const overdueCount = allOpenLifecycles.filter((l) => diffDays(today, l.due_date) < 0).length;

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

  const attentionTitle =
    overdueCount > 0
      ? `${overdueCount} deadline${overdueCount === 1 ? '' : 's'} overdue`
      : expiringSoonCount > 0
        ? `${expiringSoonCount} warrant${expiringSoonCount === 1 ? 'y' : 'ies'} expiring soon`
        : allOpenLifecycles.length > 0
          ? `${allOpenLifecycles.length} upcoming deadline${allOpenLifecycles.length === 1 ? '' : 's'}`
          : 'Everything is on track';

  const attentionBody =
    overdueCount > 0
      ? 'Review overdue reminders or update completed items below.'
      : expiringSoonCount > 0
        ? 'Check proof and decide on extended warranty before coverage ends.'
        : allOpenLifecycles.length > 0
          ? 'Your household deadlines and warranty cutoffs are organized below.'
          : 'No overdue reminders or expiring warranties right now.';

  return (
    <div className="bs-dashboard space-y-8">
      {/* Page Header */}
      <section className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 border-b border-ink pb-5">
        <div>
          <p className="bs-eyebrow tabular-nums">
            {formatDisplayDate(today)} · Household Overview
          </p>
          <h1 className="mt-1.5 font-display text-3xl sm:text-[34px] font-bold tracking-[-0.03em] leading-tight text-ink">
            Overview
          </h1>
        </div>
        <div className="flex flex-wrap gap-2.5 shrink-0">
          <Link to="/app/something-broke" className="bs-btn-secondary">
            Something broke
          </Link>
          <Link to="/app/add" className="bs-btn-accent">
            <Plus className="h-4 w-4" strokeWidth={2.2} /> Add bill
          </Link>
        </div>
      </section>

      {/* High-impact Dark Charcoal Attention Banner + Inline 3-Metric Row (Moodboard Dashboard) */}
      {assets.length > 0 && (
        <section className="grid gap-5 lg:grid-cols-12 lg:items-stretch">
          <div className="lg:col-span-7 relative overflow-hidden rounded-[6px] border border-dark bg-dark p-6 sm:p-7 text-ink-on-dark flex flex-col justify-between">
            <div
              aria-hidden="true"
              className="pointer-events-none absolute -right-6 -bottom-6 h-28 w-28 rotate-12 rounded-[6px] bg-vermilion/20"
            />
            <div className="relative z-10">
              <div className="inline-flex items-center gap-2 font-mono text-[10.5px] font-semibold uppercase tracking-[0.14em] text-[#B7B2A8]">
                <span
                  className={`h-1.5 w-1.5 rounded-full ${
                    overdueCount > 0 || expiringSoonCount > 0 ? 'bg-vermilion' : 'bg-[#D9D6CE]'
                  }`}
                  aria-hidden="true"
                />
                Attention needed
              </div>
              <h2 className="mt-3 font-display text-2xl sm:text-[26px] font-bold tracking-[-0.025em] leading-tight text-ink-on-dark">
                {attentionTitle}
              </h2>
              <p className="mt-2 max-w-md text-sm text-[#B7B2A8] leading-relaxed">
                {attentionBody}
              </p>
            </div>
            <div className="relative z-10 mt-5 flex flex-wrap gap-3">
              <Link
                to="/app/vault"
                className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-[0.08em] text-vermilion hover:text-white transition-colors"
              >
                Open vault <ArrowRight className="h-3.5 w-3.5" />
              </Link>
              {openClaimsCount > 0 && (
                <Link
                  to="/app/claims"
                  className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-[0.08em] text-[#D9D6CE] hover:text-white transition-colors"
                >
                  {openClaimsCount} open claim{openClaimsCount === 1 ? '' : 's'} →
                </Link>
              )}
            </div>
          </div>

          <dl className="lg:col-span-5 grid grid-cols-3 lg:grid-cols-1 gap-px bg-line border border-line rounded-[6px] overflow-hidden">
            <div className="bg-surface px-4 py-4 flex flex-col lg:flex-row lg:items-baseline lg:justify-between gap-1">
              <dt className="text-[11px] font-medium uppercase tracking-[0.08em] text-ink-muted">
                Total items
              </dt>
              <dd className="font-display text-2xl font-bold text-ink tabular-nums">
                {assets.length}
              </dd>
            </div>
            <div className="bg-surface px-4 py-4 flex flex-col lg:flex-row lg:items-baseline lg:justify-between gap-1">
              <dt className="text-[11px] font-medium uppercase tracking-[0.08em] text-ink-muted">
                Active cover
              </dt>
              <dd className="font-display text-2xl font-bold text-ink tabular-nums">
                {coveredCount}
              </dd>
            </div>
            <div className="bg-surface px-4 py-4 flex flex-col lg:flex-row lg:items-baseline lg:justify-between gap-1">
              <dt className="text-[11px] font-medium uppercase tracking-[0.08em] text-ink-muted">
                Expired
              </dt>
              <dd
                className={`font-display text-2xl font-bold tabular-nums ${
                  expiredCount > 0 ? 'text-vermilion-text' : 'text-ink'
                }`}
              >
                {expiredCount}
              </dd>
            </div>
          </dl>
        </section>
      )}

      {/* Empty State */}
      {assets.length === 0 ? (
        <section className="rounded-[6px] border border-line bg-surface p-8 sm:p-10">
          <p className="bs-eyebrow">Empty file</p>
          <h2 className="mt-2 font-display text-xl font-bold text-ink">No bills filed yet</h2>
          <p className="mt-2 text-sm text-ink-muted max-w-md leading-relaxed">
            Upload a receipt photo or invoice PDF to track warranty dates, Day-300 extended warranty cutoffs, and service reminders.
          </p>
          <div className="mt-6">
            <Link to="/app/add" className="bs-btn-accent">
              <Plus className="h-4 w-4" strokeWidth={2.2} /> Add your first bill
            </Link>
          </div>
        </section>
      ) : (
        /* Side-by-side Upcoming Deadlines + Recently Filed on Desktop */
        <div className="grid gap-8 lg:grid-cols-12">
          <section aria-labelledby="attention-heading" className="lg:col-span-7">
            <div className="flex items-baseline justify-between pb-2.5 border-b border-ink">
              <h2 id="attention-heading" className="bs-eyebrow">
                Upcoming deadlines
              </h2>
              <span className="font-mono text-xs text-ink-muted tabular-nums">
                {allOpenLifecycles.length} item{allOpenLifecycles.length === 1 ? '' : 's'}
              </span>
            </div>

            {openLifecycles.length === 0 ? (
              <div className="py-5 px-4 bg-surface border border-t-0 border-line rounded-b-[6px] flex items-center gap-2.5 text-sm text-ink-muted">
                <CheckCircle2 className="h-4 w-4 text-ink shrink-0" />
                <span>Nothing due right now. All tracked deadlines are up to date.</span>
              </div>
            ) : (
              <ul className="bg-surface border border-t-0 border-line rounded-b-[6px] divide-y divide-line overflow-hidden">
                {openLifecycles.map((lc) => {
                  const daysLeft = diffDays(today, lc.due_date);
                  const overdue = daysLeft < 0;
                  const soon = daysLeft <= 14;
                  const barColor = overdue
                    ? 'bg-vermilion'
                    : soon
                      ? 'bg-status-warn-text'
                      : 'bg-stone';
                  const badgeClass = overdue
                    ? 'bg-status-error-bg text-status-error-text border-status-error-border'
                    : soon
                      ? 'bg-status-warn-bg text-status-warn-text border-status-warn-border'
                      : 'bg-status-ok-bg text-status-ok-text border-status-ok-border';
                  const badgeLabel = overdue
                    ? `Overdue ${Math.abs(daysLeft)}d`
                    : daysLeft === 0
                      ? 'Due today'
                      : daysLeft <= 30
                        ? `In ${daysLeft}d`
                        : `${daysLeft}d left`;

                  return (
                    <li
                      key={lc.id}
                      className="relative flex items-start justify-between gap-4 py-4 pl-5 pr-4"
                    >
                      <span
                        aria-hidden="true"
                        className={`absolute inset-y-0 left-0 w-[3px] ${barColor}`}
                      />
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <Link
                            to={lc.asset_id ? `/app/assets/${lc.asset_id}` : '/app/vault'}
                            className="text-[14px] font-semibold text-ink hover:underline underline-offset-4 truncate"
                          >
                            {lc.title}
                          </Link>
                          <span
                            className={`inline-flex items-center rounded-[3px] border px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-[0.06em] tabular-nums whitespace-nowrap ${badgeClass}`}
                          >
                            {badgeLabel}
                          </span>
                        </div>
                        <p className="mt-1 font-mono text-[11px] text-ink-muted tabular-nums">
                          {lc.kind === 'extended_warranty_cutoff' ? 'Day-300 cutoff · ' : 'Due '}
                          {formatDisplayDate(lc.due_date)}
                          {lc.repeat_interval_days ? ` · every ${lc.repeat_interval_days}d` : ''}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => void handleToggle(lc.id, lc.title)}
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
                className="mt-3 text-xs font-semibold text-ink underline underline-offset-4"
              >
                {showAllDeadlines
                  ? 'Show fewer'
                  : `Show all ${allOpenLifecycles.length} deadlines`}
              </button>
            )}
          </section>

          <section aria-labelledby="recent-heading" className="lg:col-span-5">
            <div className="flex items-baseline justify-between pb-2.5 border-b border-ink">
              <h2 id="recent-heading" className="bs-eyebrow">
                Recently filed
              </h2>
              <Link
                to="/app/vault"
                className="inline-flex items-center gap-1 text-xs font-semibold text-ink hover:underline underline-offset-4"
              >
                View all {assets.length} <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
            <ul className="bg-surface border border-t-0 border-line rounded-b-[6px] divide-y divide-line overflow-hidden">
              {assets.slice(0, 5).map((a) => {
                const ws = getWarrantySummary(a.purchase_date, a.warranty_expires_on, today);
                const statusColor =
                  ws.status === 'expired'
                    ? 'text-vermilion-text'
                    : ws.status === 'expiring_soon'
                      ? 'text-status-warn-text'
                      : ws.status === 'covered'
                        ? 'text-ink'
                        : 'text-ink-muted';
                const statusPrefix =
                  ws.status === 'expired'
                    ? 'Expired'
                    : ws.status === 'expiring_soon'
                      ? 'Ending soon'
                      : ws.status === 'covered'
                        ? 'Covered'
                        : 'Needs details';
                return (
                  <li key={a.id}>
                    <Link
                      to={`/app/assets/${a.id}`}
                      className="flex items-center justify-between gap-3 py-3.5 px-4 hover:bg-surface-subtle transition-colors"
                    >
                      <div className="min-w-0">
                        <p className="text-[14px] font-semibold text-ink truncate">{a.name}</p>
                        <p className="mt-0.5 text-xs text-ink-muted tabular-nums">
                          <span className={`font-semibold ${statusColor}`}>{statusPrefix}</span>
                          {a.warranty_expires_on
                            ? ` · Ends ${formatDisplayDate(a.warranty_expires_on)}`
                            : ''}
                        </p>
                      </div>
                      <span className="font-display text-[14.5px] font-semibold text-ink tabular-nums shrink-0">
                        {formatInrFromPaise(a.amount_paise)}
                      </span>
                    </Link>
                  </li>
                );
              })}
            </ul>
          </section>
        </div>
      )}

      {/* Items needing additional details */}
      {atRiskEntries.length > 0 && (
        <section aria-labelledby="review-heading">
          <div className="flex items-baseline justify-between pb-2.5 border-b border-status-warn-border">
            <h2 id="review-heading" className="bs-eyebrow text-status-warn-text">
              Needs details
            </h2>
            <span className="font-mono text-xs text-status-warn-text tabular-nums">
              {atRiskEntries.length} incomplete
            </span>
          </div>
          <ul className="divide-y divide-status-warn-border border border-t-0 border-status-warn-border rounded-b-[6px] overflow-hidden bg-status-warn-row">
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
                  <span className="text-xs font-semibold text-status-warn-text shrink-0">
                    Review →
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}

      {/* Quiet Sync & Forwarding Bar */}
      <section className="rounded-[6px] border border-line bg-surface-subtle p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-xs font-semibold text-ink">
            <span
              className={`h-1.5 w-1.5 rounded-full shrink-0 ${
                mode === 'demo' ? 'bg-warm-grey' : 'bg-ink'
              }`}
              aria-hidden="true"
            />
            <span>
              {mode === 'demo' ? 'Local demo file' : 'Synced'} · {assets.length} item
              {assets.length === 1 ? '' : 's'}
            </span>
          </div>
          <p className="mt-1 font-mono text-[11.5px] text-ink-muted truncate">{inboundAddress}</p>
        </div>
        <button
          type="button"
          onClick={handleCopy}
          className="bs-btn-row !min-h-[38px] !px-3 shrink-0"
        >
          {copied ? <Check className="h-3.5 w-3.5 mr-1.5" /> : <Copy className="h-3.5 w-3.5 mr-1.5" />}
          {copied ? 'Copied' : 'Copy forwarding address'}
        </button>
      </section>
    </div>
  );
}
