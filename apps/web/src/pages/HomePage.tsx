import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  ArrowRight,
  Check,
  CheckCircle2,
  Copy,
  Mail,
  Plus,
  ShieldAlert,
  TrendingUp,
} from 'lucide-react';
import {
  assessClaimReadiness,
  diffDays,
  formatDisplayDate,
  formatInrFromPaise,
  getTodayIstIso,
  getWarrantySummary,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { INBOUND_EMAIL_DOMAIN } from '../lib/config';
import { WarrantyBadge } from '../components/Badges';
import { CategoryIcon } from '../components/CategoryIcon';
import { AnimatedNumber } from '../components/ui/AnimatedNumber';
import { MorphButton, StaggerItem, type MorphStatus } from '../components/ui/MotionPrimitives';
import { useToast } from '../components/ui/Toast';

export function HomePage() {
  const { profile, assets, attachments, lifecycles, claims, toggleLifecycleDone } = useBillSafe();
  const { showToast } = useToast();
  const [copyStatus, setCopyStatus] = useState<MorphStatus>('idle');
  const [showAllDeadlines, setShowAllDeadlines] = useState(false);

  const today = getTodayIstIso();
  const inboundAddress = `${profile?.inbound_email_token ?? 'bs-demo'}@${INBOUND_EMAIL_DOMAIN}`;

  const totalProtectedPaise = assets.reduce((sum, a) => sum + a.amount_paise, 0);
  const coveredCount = assets.filter(
    (a) => getWarrantySummary(a.purchase_date, a.warranty_expires_on, today).status !== 'expired'
  ).length;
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

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(inboundAddress);
      setCopyStatus('success');
      showToast('Forwarding address copied!');
      window.setTimeout(() => setCopyStatus('idle'), 2000);
    } catch {
      showToast({ message: 'Could not copy automatically', tone: 'error' });
    }
  };

  const handleToggle = (id: string, title: string) => {
    toggleLifecycleDone(id);
    showToast({
      message: `Marked done: ${title}`,
      actionLabel: 'Undo',
      onAction: () => toggleLifecycleDone(id),
    });
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight text-ink">
            Ownership Hub
          </h1>
          <p className="mt-0.5 text-sm text-ink-muted">
            Money-saving alerts, warranty cutoffs &amp; claim readiness at a glance.
          </p>
        </div>
        <div className="flex flex-wrap gap-2 shrink-0">
          <Link to="/app/something-broke" className="bs-btn-secondary !rounded-2xl">
            Something broke
          </Link>
          <Link to="/app/add" className="bs-btn-primary !rounded-2xl">
            <Plus className="h-4 w-4" strokeWidth={2.75} /> Add Bill
          </Link>
        </div>
      </div>

      {/* High-contrast Dark Bento Forwarding Inbox */}
      <StaggerItem index={0}>
        <div className="bento-card-dark p-5 sm:p-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-start gap-3.5 min-w-0">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-mint/15 border border-mint/25 text-mint">
                <Mail className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="font-display text-sm sm:text-base font-extrabold text-white">
                    Auto-Forward Invoice Inbox
                  </h2>
                  <span className="rounded-full bg-amber-300 px-2.5 py-0.5 text-[10px] font-extrabold uppercase tracking-wide text-ink">
                    Setup Needed
                  </span>
                </div>
                <p className="mt-1 text-xs text-white/65 leading-relaxed">
                  Forward Amazon, Flipkart, Croma, or Apple emails here — PDFs &amp; warranties log automatically.
                </p>
                <div className="mt-3 inline-flex max-w-full items-center gap-2 rounded-xl border border-white/15 bg-white/10 px-3 py-1.5 font-mono text-xs sm:text-sm font-semibold text-mint-soft">
                  <span className="truncate">{inboundAddress}</span>
                </div>
              </div>
            </div>

            <MorphButton
              status={copyStatus}
              idleLabel="Copy Address"
              successLabel="Copied!"
              idleIcon={<Copy className="h-3.5 w-3.5" />}
              onClick={handleCopy}
              className="bs-btn-lime !rounded-2xl shrink-0"
            />
          </div>
        </div>
      </StaggerItem>

      {/* Neo-Bento KPI Grid with Animated Count-Up */}
      <div className="grid grid-cols-2 gap-3 sm:gap-4 lg:grid-cols-4">
        <StaggerItem index={1}>
          <div className="bento-card !border-ink/15 bg-tint-lime p-4 sm:p-5 h-full">
            <div className="text-[11px] font-extrabold uppercase tracking-wider text-ink/70">
              Protected Value
            </div>
            <div className="mt-1.5 font-display text-2xl sm:text-[26px] font-extrabold text-ink leading-tight">
              <AnimatedNumber
                value={totalProtectedPaise}
                format={(n) => formatInrFromPaise(Math.round(n))}
              />
            </div>
            <div className="mt-1 text-[11px] font-semibold text-ink-muted">
              {assets.length} household asset{assets.length === 1 ? '' : 's'}
            </div>
          </div>
        </StaggerItem>

        <StaggerItem index={2}>
          <div className="bento-card bg-tint-mint/70 p-4 sm:p-5 h-full">
            <div className="text-[11px] font-extrabold uppercase tracking-wider text-brand-800/80">
              Covered
            </div>
            <div className="mt-1.5 font-display text-2xl sm:text-[26px] font-extrabold text-brand-700 leading-tight">
              <AnimatedNumber value={coveredCount} />
            </div>
            <div className="mt-1 text-[11px] font-semibold text-ink-muted">Active warranties</div>
          </div>
        </StaggerItem>

        <StaggerItem index={3}>
          <div className="bento-card bg-tint-cream/80 p-4 sm:p-5 h-full">
            <div className="text-[11px] font-extrabold uppercase tracking-wider text-pop-orange">
              Upcoming
            </div>
            <div className="mt-1.5 font-display text-2xl sm:text-[26px] font-extrabold text-ink leading-tight">
              <AnimatedNumber value={allOpenLifecycles.length} />
            </div>
            <div className="mt-1 text-[11px] font-semibold text-ink-muted">Alerts &amp; cutoffs</div>
          </div>
        </StaggerItem>

        <StaggerItem index={4}>
          <div className="bento-card bg-tint-violet/80 p-4 sm:p-5 h-full">
            <div className="text-[11px] font-extrabold uppercase tracking-wider text-pop-violet">
              Active Claims
            </div>
            <div className="mt-1.5 font-display text-2xl sm:text-[26px] font-extrabold text-ink leading-tight">
              <AnimatedNumber value={claims.filter((c) => c.stage !== 'resolved').length} />
            </div>
            <div className="mt-1 text-[11px] font-semibold text-ink-muted">
              {atRiskEntries.length} bill{atRiskEntries.length === 1 ? '' : 's'} to review
            </div>
          </div>
        </StaggerItem>
      </div>

      {/* Main Split Bento */}
      <div className="grid gap-4 lg:grid-cols-12">
        <section className="lg:col-span-7 bento-card p-5">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-base font-extrabold text-ink flex items-center gap-2">
              <span className="inline-flex h-7 w-7 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                <AlertCircle className="h-4 w-4" />
              </span>
              Actionable Deadlines
            </h2>
            <span className="text-[11px] font-semibold text-ink-subtle">By urgency</span>
          </div>

          {openLifecycles.length === 0 ? (
            <div className="mt-5 rounded-2xl border border-dashed border-line bg-canvas/60 p-8 text-center">
              <span className="mx-auto flex h-11 w-11 items-center justify-center rounded-2xl bg-brand-50 text-brand-700">
                <CheckCircle2 className="h-5 w-5" />
              </span>
              <p className="mt-3 font-display text-sm font-bold text-ink">All caught up!</p>
              <p className="mt-1 text-xs text-ink-muted">
                Add a bill to start tracking warranties &amp; Day-300 cutoffs automatically.
              </p>
              <Link to="/app/add" className="mt-4 bs-btn-secondary !text-xs !py-2">
                Add First Bill
              </Link>
            </div>
          ) : (
            <ul className="mt-4 space-y-2.5">
              {openLifecycles.map((lc) => {
                const daysLeft = diffDays(today, lc.due_date);
                const urgent = daysLeft <= 14;
                const isDay300 = lc.kind === 'extended_warranty_cutoff';
                const kindLabel = isDay300
                  ? 'Day-300'
                  : lc.kind === 'consumable'
                  ? 'Consumable'
                  : lc.kind === 'maintenance'
                  ? 'Service'
                  : lc.kind === 'insurance'
                  ? 'Insurance'
                  : 'Warranty';
                return (
                  <li
                    key={lc.id}
                    className={`rounded-2xl border p-3.5 flex items-start justify-between gap-3 transition-colors ${
                      isDay300
                        ? 'border-pop-orange/30 bg-tint-cream/60'
                        : 'border-line bg-canvas/45 hover:bg-white'
                    }`}
                  >
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span
                          className={`rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide ${
                            isDay300
                              ? 'bg-pop-orange/15 text-pop-orange'
                              : 'bg-white text-ink-muted border border-line'
                          }`}
                        >
                          {kindLabel}
                        </span>
                        <span
                          className={`text-xs font-bold tabular-nums ${
                            urgent ? 'text-pop-coral' : 'text-ink-muted'
                          }`}
                        >
                          {daysLeft < 0
                            ? `Overdue ${Math.abs(daysLeft)}d`
                            : daysLeft === 0
                            ? 'Due today'
                            : `In ${daysLeft}d`}
                        </span>
                      </div>
                      <Link
                        to={lc.asset_id ? `/app/assets/${lc.asset_id}` : '/app/vault'}
                        className="mt-1.5 block font-display text-sm font-bold text-ink hover:text-brand-700 truncate"
                      >
                        {lc.title}
                      </Link>
                      <p className="text-[11px] text-ink-muted mt-0.5">
                        Due {formatDisplayDate(lc.due_date)}
                        {lc.repeat_interval_days ? ` · every ${lc.repeat_interval_days}d` : ''}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => handleToggle(lc.id, lc.title)}
                      className="inline-flex items-center gap-1 rounded-xl border border-line bg-white px-2.5 py-1.5 text-xs font-bold text-ink-muted hover:border-brand-500 hover:text-brand-700 active:scale-95 transition shrink-0"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" /> Done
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
              className="mt-3 w-full rounded-2xl border border-dashed border-line-strong py-2 text-xs font-bold text-ink-muted hover:border-ink hover:bg-canvas hover:text-ink transition-colors"
            >
              {showAllDeadlines
                ? 'Show less'
                : `Show all ${allOpenLifecycles.length} deadlines`}
            </button>
          )}
        </section>

        {/* Right Bento Rail */}
        <div className="lg:col-span-5 space-y-4">
          <section className="bento-card p-5">
            <h2 className="font-display text-base font-extrabold text-ink flex items-center gap-2">
              <span className="inline-flex h-7 w-7 items-center justify-center rounded-xl bg-tint-cream text-pop-orange border border-pop-orange/25">
                <ShieldAlert className="h-4 w-4" />
              </span>
              Bills Needing Review
            </h2>
            {atRiskEntries.length === 0 ? (
              <div className="mt-3 flex items-center gap-2 rounded-2xl bg-tint-lime border border-ink/15 px-3.5 py-3 text-xs font-bold text-ink">
                <Check className="h-4 w-4 text-brand-700" /> Every invoice is claim-ready!
              </div>
            ) : (
              <ul className="mt-3 space-y-2">
                {atRiskEntries.map(({ asset: a, report }) => (
                  <li key={a.id}>
                    <Link
                      to={`/app/assets/${a.id}`}
                      className="bento-interactive flex items-center justify-between gap-2 rounded-2xl border border-amber-300/70 bg-tint-cream/70 px-3.5 py-2.5 text-sm"
                    >
                      <div className="min-w-0">
                        <p className="font-bold text-ink truncate text-xs sm:text-sm">{a.name}</p>
                        <p className="text-[11px] font-medium text-amber-900 truncate">
                          {report.flags[0]?.title ?? 'Review claim fields'}
                        </p>
                      </div>
                      <span className="rounded-full bg-white border border-ink/20 px-2.5 py-0.5 text-[11px] font-extrabold text-ink shrink-0">
                        Fix
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="bento-card p-5">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-base font-extrabold text-ink flex items-center gap-2">
                <span className="inline-flex h-7 w-7 items-center justify-center rounded-xl bg-tint-mint text-brand-700 border border-brand-200">
                  <TrendingUp className="h-4 w-4" />
                </span>
                Recent Assets
              </h2>
              <Link
                to="/app/vault"
                className="inline-flex items-center gap-0.5 text-xs font-bold text-brand-700 hover:underline"
              >
                All <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
            <ul className="mt-3 space-y-2">
              {assets.slice(0, 3).map((a) => {
                const ws = getWarrantySummary(a.purchase_date, a.warranty_expires_on, today);
                return (
                  <li key={a.id}>
                    <Link
                      to={`/app/assets/${a.id}`}
                      className="bento-interactive flex items-center justify-between gap-3 rounded-2xl border border-line bg-canvas/40 p-3"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <CategoryIcon category={a.category} size="sm" />
                        <div className="min-w-0">
                          <p className="text-sm font-bold text-ink truncate">{a.name}</p>
                          <p className="text-xs font-semibold text-ink-muted tabular-nums">
                            {formatInrFromPaise(a.amount_paise)}
                          </p>
                        </div>
                      </div>
                      <WarrantyBadge status={ws.status} label={ws.label} />
                    </Link>
                  </li>
                );
              })}
            </ul>
          </section>
        </div>
      </div>
    </div>
  );
}
