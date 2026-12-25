import { Link } from 'react-router-dom';
import {
  ArrowRight,
  ArrowUpRight,
  Calculator,
  CheckCircle2,
  FileText,
  Mail,
  Scale,
  ShieldCheck,
  Sparkles,
  TrendingUp,
} from 'lucide-react';
import { BRAND_GUIDES } from '@billsafe/core';
import { StaggerItem } from '../components/ui/MotionPrimitives';

export function LandingPage() {
  return (
    <div>
      {/* Hero */}
      <section className="relative overflow-hidden border-b border-line dot-grid">
        <div className="mx-auto max-w-6xl px-4 py-12 sm:px-6 sm:py-20">
          <div className="grid gap-10 lg:grid-cols-12 lg:items-center">
            <div className="lg:col-span-7">
              <StaggerItem index={0}>
                <div className="bs-sticker bg-pop-lime px-3.5 py-1.5 text-xs text-ink -rotate-1">
                  <Sparkles className="h-3.5 w-3.5 text-ink" />
                  India&apos;s Ownership OS · Zero Ads
                </div>
              </StaggerItem>

              <StaggerItem index={1}>
                <h1 className="mt-5 font-display text-4xl font-extrabold tracking-tight text-ink sm:text-6xl leading-[1.05]">
                  Protect what you buy.
                  <span className="mt-2 inline-block -rotate-1 rounded-2xl border border-control-border bg-primary px-3.5 py-0.5 text-ink">
                    Win every claim.
                  </span>
                </h1>
              </StaggerItem>

              <StaggerItem index={2}>
                <p className="mt-5 max-w-xl text-base sm:text-lg text-ink-muted leading-relaxed">
                  Forward any Amazon, Flipkart, Croma, or Apple bill to your private{' '}
                  <code className="rounded-lg bg-white px-2 py-0.5 text-sm font-bold text-ink border border-line">
                    @in.billsafe.in
                  </code>{' '}
                  inbox. Track true Cost-Per-Day, Day-300 cutoffs, and generate CPA 2019 complaint PDFs in seconds.
                </p>
              </StaggerItem>

              <StaggerItem index={3}>
                <div className="mt-7 flex flex-wrap gap-3">
                  <Link to="/auth" className="bs-btn-primary !px-6 !py-3.5">
                    Open Your Free Vault
                    <ArrowRight className="h-4 w-4 text-ink" />
                  </Link>
                  <Link to="/tools/complaint-letter" className="bs-btn-secondary !px-5 !py-3.5">
                    Free Complaint PDF
                  </Link>
                </div>

                <div className="mt-6 flex flex-wrap items-center gap-x-5 gap-y-2 text-xs font-semibold text-ink-muted">
                  <span className="inline-flex items-center gap-1.5">
                    <CheckCircle2 className="h-4 w-4 text-status-ok-text" /> ₹0 Core Vault
                  </span>
                  <span className="inline-flex items-center gap-1.5">
                    <CheckCircle2 className="h-4 w-4 text-status-ok-text" /> No Ads or Spam
                  </span>
                  <span className="inline-flex items-center gap-1.5">
                    <CheckCircle2 className="h-4 w-4 text-status-ok-text" /> DPDP Act Aligned
                  </span>
                </div>
              </StaggerItem>
            </div>

            {/* Light Glass preview card (no nested blur) */}
            <div className="lg:col-span-5">
              <StaggerItem index={2}>
                <div className="bento-card-dark p-5 sm:p-6">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-bold uppercase tracking-widest text-ink-muted">
                      Auto-Forward Preview
                    </span>
                    <span className="inline-flex items-center gap-1 rounded-full bg-primary border border-control-border px-2.5 py-0.5 text-[10px] font-extrabold text-ink uppercase tracking-wide">
                      0s upload
                    </span>
                  </div>

                  <div className="mt-4 rounded-xl border border-line bg-white p-3.5 flex items-center gap-2.5">
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-header border border-line text-ink">
                      <Mail className="h-4 w-4" />
                    </span>
                    <span className="truncate font-mono text-xs text-ink">
                      bs-7f9k2m@in.billsafe.in
                    </span>
                  </div>

                  <div className="mt-3 rounded-xl border border-line bg-white p-4 text-ink">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="font-display text-sm font-extrabold text-ink truncate">
                          LG 1.5 Ton Inverter AC
                        </p>
                        <p className="mt-0.5 text-xs text-ink-muted">
                          Appario Retail · <span className="tabular-nums font-semibold">₹39,990</span> · GSTIN ✓
                        </p>
                      </div>
                      <span className="rounded-md bg-status-warn-bg border border-status-warn-border px-2 py-0.5 text-[10px] font-bold text-status-warn-text whitespace-nowrap tabular-nums">
                        Day-300 · 18d
                      </span>
                    </div>

                    <div className="mt-3.5 grid grid-cols-3 gap-2">
                      <div className="rounded-xl bg-status-ok-bg border border-status-ok-border/50 p-2.5 text-center">
                        <div className="text-[10px] font-semibold text-ink-muted">Cost / Day</div>
                        <div className="font-display text-base font-extrabold tabular-nums text-ink">₹119</div>
                      </div>
                      <div className="rounded-xl bg-status-ok-bg border border-status-ok-border/50 p-2.5 text-center">
                        <div className="text-[10px] font-semibold text-ink-muted">Claim Score</div>
                        <div className="font-display text-base font-extrabold tabular-nums text-status-ok-text">100%</div>
                      </div>
                      <div className="rounded-xl bg-secondary border border-line p-2.5 text-center">
                        <div className="text-[10px] font-semibold text-ink-muted">Court Fee</div>
                        <div className="font-display text-base font-extrabold text-ink">NIL</div>
                      </div>
                    </div>
                  </div>

                  <p className="mt-3.5 text-[11px] text-ink-muted leading-relaxed">
                    Set one 30-second Gmail filter for Amazon, Flipkart, Croma &amp; insurance PDFs.
                  </p>
                </div>
              </StaggerItem>
            </div>
          </div>
        </div>
      </section>

      {/* 4 Neo-Bento Advantages */}
      <section className="mx-auto max-w-6xl px-4 py-14 sm:px-6 sm:py-16">
        <div className="max-w-2xl">
          <h2 className="font-display text-2xl font-extrabold tracking-tight text-ink sm:text-3xl">
            Not another dusty Drive folder.
          </h2>
          <p className="mt-2 text-sm sm:text-base text-ink-muted leading-relaxed">
            Google Drive stores files. BillSafe protects big household buys, nudges you before real money is lost, and turns rejected warranty claims into wins.
          </p>
        </div>

        <div className="mt-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[
            {
              icon: Mail,
              title: 'Auto-Forward Inbox',
              body: 'Forward receipts to @in.billsafe.in. PDF parsing, GSTIN checks & warranty timers kick in automatically.',
              iconWrap: 'bg-brand-50 text-brand-700',
              cardBg: 'bg-white',
            },
            {
              icon: TrendingUp,
              title: 'Cost-Per-Day Engine',
              body: 'Track ACs, RO filters, laptops, batteries & tyres. Know real ₹/day value and Repair vs. Replace score.',
              iconWrap: 'bg-pop-orange/12 text-pop-orange',
              cardBg: 'bg-tint-cream/60',
            },
            {
              icon: Scale,
              title: 'Claim Rescue Kit',
              body: 'Free complaint PDF, CPA 2019 fee slabs, and the Seller → Brand → 1915 → e-Jagriti roadmap.',
              iconWrap: 'bg-pop-violet/12 text-pop-violet',
              cardBg: 'bg-tint-violet/60',
            },
            {
              icon: ShieldCheck,
              title: 'Resale-Ready Proof',
              body: 'Verified GSTIN invoice history, serial numbers & service logs ready to boost resale quotes.',
              iconWrap: 'bg-ink text-mint',
              cardBg: 'bg-tint-mint/70',
            },
          ].map((card, i) => {
            const Icon = card.icon;
            return (
              <StaggerItem key={card.title} index={i}>
                <div className={`h-full rounded-3xl border border-line ${card.cardBg} p-5 transition-transform duration-200 hover:-translate-y-0.5`}>
                  <div className={`inline-flex h-11 w-11 items-center justify-center rounded-2xl ${card.iconWrap}`}>
                    <Icon className="h-5 w-5" />
                  </div>
                  <h3 className="mt-4 font-display text-base font-extrabold text-ink">{card.title}</h3>
                  <p className="mt-1.5 text-sm text-ink-muted leading-relaxed">{card.body}</p>
                </div>
              </StaggerItem>
            );
          })}
        </div>
      </section>

      {/* Free No-Login Tools */}
      <section className="mx-auto max-w-6xl px-4 pb-14 sm:px-6 sm:pb-16">
        <div className="bento-card p-6 sm:p-8">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-2">
            <div>
              <h2 className="font-display text-2xl font-extrabold tracking-tight text-ink">
                Free No-Login Consumer Tools
              </h2>
              <p className="mt-1 text-sm text-ink-muted">Runs 100% in your browser. Zero sign-up required.</p>
            </div>
            <span className="inline-flex w-fit items-center rounded-full bg-tint-mint px-3 py-1 text-[11px] font-bold text-brand-800">
              Instant &amp; Offline-Ready
            </span>
          </div>

          <div className="mt-6 grid gap-4 md:grid-cols-3">
            <Link
              to="/tools/complaint-letter"
              className="group bento-interactive rounded-3xl border border-line bg-tint-violet/50 p-5"
            >
              <div className="flex items-center justify-between">
                <span className="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-pop-violet/15 text-pop-violet">
                  <FileText className="h-5 w-5" />
                </span>
                <ArrowUpRight className="h-4 w-4 text-ink-subtle transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-pop-violet" />
              </div>
              <h3 className="mt-4 font-display text-base font-extrabold text-ink">
                Complaint Letter PDF
              </h3>
              <p className="mt-1.5 text-sm text-ink-muted">
                Build a formal grievance notice PDF and check District / State / National court fees.
              </p>
            </Link>

            <Link
              to="/tools/lifespan-analyzer"
              className="group bento-interactive rounded-3xl border border-line bg-tint-cream/60 p-5"
            >
              <div className="flex items-center justify-between">
                <span className="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-pop-orange/15 text-pop-orange">
                  <Calculator className="h-5 w-5" />
                </span>
                <ArrowUpRight className="h-4 w-4 text-ink-subtle transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-pop-orange" />
              </div>
              <h3 className="mt-4 font-display text-base font-extrabold text-ink">
                Repair vs. Replace
              </h3>
              <p className="mt-1.5 text-sm text-ink-muted">
                Decide objectively whether to fix or replace an AC, laptop, TV, fridge, or RO in seconds.
              </p>
            </Link>

            <Link
              to="/tools/gstin-check"
              className="group bento-interactive rounded-3xl border border-line bg-tint-mint/70 p-5"
            >
              <div className="flex items-center justify-between">
                <span className="inline-flex h-10 w-10 items-center justify-center rounded-2xl bg-brand-600/15 text-brand-700">
                  <ShieldCheck className="h-5 w-5" />
                </span>
                <ArrowUpRight className="h-4 w-4 text-ink-subtle transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-brand-700" />
              </div>
              <h3 className="mt-4 font-display text-base font-extrabold text-ink">
                GSTIN Checksum Check
              </h3>
              <p className="mt-1.5 text-sm text-ink-muted">
                Verify the 15-character GSTIN mod-36 checksum, state code, PAN &amp; entity type offline.
              </p>
            </Link>
          </div>

          <div className="mt-6 rounded-3xl border border-line bg-canvas p-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div>
                <h3 className="font-display text-sm font-extrabold text-ink">
                  Indian Brand Warranty &amp; Escalation Guides
                </h3>
                <p className="text-xs text-ink-muted mt-0.5">
                  Support numbers, Grievance Officer emails, Day-300 cutoffs &amp; claim traps.
                </p>
              </div>
              <Link
                to="/guides/warranties"
                className="inline-flex items-center gap-1 text-xs font-bold text-brand-700 hover:underline whitespace-nowrap"
              >
                View all {BRAND_GUIDES.length} brands <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
            <div className="mt-3.5 flex flex-wrap gap-2">
              {BRAND_GUIDES.slice(0, 12).map((b) => (
                <Link
                  key={b.slug}
                  to={`/guides/warranties/${b.slug}`}
                  className="rounded-full border border-line bg-white px-3 py-1 text-xs font-semibold text-ink transition-colors hover:border-brand-500 hover:bg-tint-mint hover:text-brand-800"
                >
                  {b.brand}
                </Link>
              ))}
            </div>
          </div>
        </div>
      </section>
    </div>
  );
}
