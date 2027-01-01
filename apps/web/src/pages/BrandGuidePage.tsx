import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { AlertTriangle, ArrowLeft, CheckCircle2, ExternalLink, FileText, Flag } from 'lucide-react';
import { ESCALATION_LADDER, getBrandContactSourceMeta, getBrandGuideBySlug } from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { useToast } from '../components/ui/Toast';

export function BrandGuidePage() {
  const { brand } = useParams();
  const guide = getBrandGuideBySlug(brand ?? '');
  const { submitFeedback, mode } = useBillSafe();
  const { showToast } = useToast();
  const [reported, setReported] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  if (!guide) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-16 text-center">
        <div className="bento-card p-10">
          <h1 className="font-display text-2xl font-extrabold text-ink">Brand guide not found</h1>
          <Link to="/guides/warranties" className="mt-4 bs-btn-secondary !text-xs">
            <ArrowLeft className="h-3.5 w-3.5" /> Browse all brand guides
          </Link>
        </div>
      </div>
    );
  }

  const handleReportOutdated = async () => {
    if (submitting || reported) return;
    setSubmitting(true);
    try {
      await submitFeedback({
        category: 'data_fix',
        page_path: `/guides/warranties/${guide.slug}`,
        message: `User flagged contact/warranty info as potentially outdated for ${guide.brand}.`,
      });
      setReported(true);
      showToast(
        mode === 'supabase'
          ? 'Thanks — flagged for review!'
          : 'Saved locally on this device — sign in to send to the team.'
      );
    } catch (err) {
      showToast({
        message: err instanceof Error ? err.message : 'Could not save report. Please try again.',
        tone: 'error',
      });
    } finally {
      setSubmitting(false);
    }
  };

  const sourceMeta = getBrandContactSourceMeta(guide);
  const complaintParams = new URLSearchParams({
    brand: guide.brand,
    recipient: `${guide.brand} Grievance Officer`,
    ...(guide.grievanceEmail ? { email: guide.grievanceEmail } : {}),
  });

  return (
    <div className="mx-auto max-w-4xl px-4 py-10 sm:py-12 sm:px-6 space-y-5">
      <Link
        to="/guides/warranties"
        className="inline-flex items-center gap-1.5 rounded-full border border-line bg-white px-3 py-1.5 text-xs font-bold text-ink-muted hover:text-ink transition-colors"
      >
        <ArrowLeft className="h-3.5 w-3.5" /> All Brand Guides
      </Link>

      <div className="bento-card p-5 sm:p-8 space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4">
          <div>
            <h1 className="font-display text-3xl font-extrabold tracking-tight text-ink">
              {guide.brand} Warranty &amp; Escalation Guide
            </h1>
            <p className="mt-1.5 text-sm font-semibold text-brand-700">
              {guide.categories.join(' · ')}
            </p>
          </div>
          <span className="inline-flex items-center self-start rounded-full border border-line bg-canvas px-3 py-1 text-[11px] font-bold text-ink-muted tabular-nums">
            Last recorded {guide.lastVerified}
          </span>
        </div>
        <p className="text-xs text-amber-800">
          Source:{' '}
          <a
            href={sourceMeta.sourceUrl}
            target="_blank"
            rel="noreferrer"
            className="underline hover:text-ink"
          >
            {sourceMeta.sourceLabel}
          </a>{' '}
          · Last recorded: {sourceMeta.lastVerified} — {sourceMeta.verificationNote}
        </p>

        <div className="grid gap-3.5 sm:grid-cols-2">
          <div className="rounded-2xl border border-line bg-canvas/70 p-4 text-sm">
            <div className="text-[10px] font-bold uppercase tracking-widest text-ink-subtle">
              Standard Coverage
            </div>
            <p className="mt-1.5 text-ink leading-relaxed">{guide.standardWarranty}</p>
          </div>
          <div className="rounded-2xl border border-pop-orange/30 bg-tint-cream p-4 text-sm">
            <div className="text-[10px] font-bold uppercase tracking-widest text-pop-orange">
              Extended Warranty Cutoff
            </div>
            <p className="mt-1.5 text-amber-950 leading-relaxed">{guide.extendedCutoff}</p>
          </div>
        </div>

        <div className="bento-card-dark p-5">
          <h2 className="font-display text-sm font-extrabold text-ink">
            Official Support &amp; Grievance Contacts
          </h2>
          <dl className="mt-3.5 grid gap-3 sm:grid-cols-2 text-sm">
            <div>
              <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-muted">Helpline</dt>
              <dd className="font-bold text-ink tabular-nums mt-0.5">{guide.supportPhone}</dd>
            </div>
            <div>
              <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-muted">Support Email</dt>
              <dd className="font-semibold text-ink break-all mt-0.5">{guide.supportEmail}</dd>
            </div>
            <div>
              <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-muted">
                Grievance / Nodal Officer
              </dt>
              <dd className="font-bold text-ink break-all mt-0.5">{guide.grievanceEmail}</dd>
            </div>
            <div>
              <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-muted">Official Portal</dt>
              <dd className="mt-0.5">
                <a
                  href={guide.officialPortal}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 font-bold text-status-ok-text hover:underline"
                >
                  Visit Support Site <ExternalLink className="h-3.5 w-3.5" />
                </a>
              </dd>
            </div>
          </dl>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="rounded-[6px] border border-vermilion-border bg-vermilion-soft p-5">
            <h3 className="flex items-center gap-2 font-display text-sm font-semibold text-vermilion-text">
              <AlertTriangle className="h-4 w-4 text-vermilion-text" /> Common Claim Traps
            </h3>
            <ul className="mt-3 space-y-2 text-xs sm:text-sm text-ink list-disc pl-4">
              {guide.commonClaimTraps.map((t) => (
                <li key={t}>{t}</li>
              ))}
            </ul>
          </div>
          <div className="rounded-[6px] border border-line bg-surface-muted p-5">
            <h3 className="flex items-center gap-2 font-display text-sm font-semibold text-ink">
              <CheckCircle2 className="h-4 w-4 text-ink" /> How to Win Your Claim
            </h3>
            <ul className="mt-3 space-y-2 text-xs sm:text-sm text-ink list-disc pl-4">
              {guide.winningTips.map((t) => (
                <li key={t}>{t}</li>
              ))}
            </ul>
          </div>
        </div>

        <div className="border-t border-line pt-6">
          <h2 className="font-display text-base font-extrabold text-ink">
            Escalation Path if {guide.brand} Rejects or Stalls
          </h2>
          <div className="mt-4 grid gap-3 sm:grid-cols-2">
            {ESCALATION_LADDER.map((step) => (
              <div key={step.step} className="rounded-2xl border border-line bg-canvas/70 p-4">
                <div className="inline-flex rounded-full bg-brand-50 px-2 py-0.5 text-[10px] font-bold text-brand-800">
                  Step {step.step} · {step.channel}
                </div>
                <div className="mt-2 font-display text-sm font-extrabold text-ink">{step.title}</div>
                <p className="mt-1 text-xs text-ink-muted leading-relaxed">{step.summary}</p>
              </div>
            ))}
          </div>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-t border-line pt-5">
          <div className="flex flex-wrap gap-2.5">
            <Link
              to={`/tools/complaint-letter?${complaintParams.toString()}`}
              className="bs-btn-dark !rounded-2xl !text-xs sm:!text-sm"
            >
              <FileText className="h-4 w-4 text-mint" /> Generate {guide.brand} PDF
            </Link>
            <Link to="/auth" className="bs-btn-secondary !rounded-2xl !text-xs sm:!text-sm">
              Save Invoice in Vault
            </Link>
          </div>

          <button
            type="button"
            onClick={() => void handleReportOutdated()}
            disabled={reported || submitting}
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-ink-muted hover:text-ink disabled:text-brand-700"
          >
            <Flag className="h-3.5 w-3.5" />
            {submitting
              ? 'Saving report…'
              : reported
                ? mode === 'supabase'
                  ? 'Thanks — flagged for review'
                  : 'Saved locally (sign in to submit)'
                : 'Info outdated? Report fix'}
          </button>
        </div>
      </div>
    </div>
  );
}
