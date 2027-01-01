import { useMemo, useState } from 'react';
import {
  ArrowRight,
  Bell,
  Camera,
  Check,
  FileText,
  Lock,
  Scale,
  ShieldCheck,
} from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { m, useReducedMotion } from 'framer-motion';
import { BRAND_GUIDES, validateGstin } from '@billsafe/core';
import { BrandMark } from '../components/BrandMark';
import { useBillSafe } from '../lib/store';
import {
  BS_EASE,
  DayReelCounter,
  MarqueeStrip,
  MaskRevealText,
  ScaleBar,
  ScrollReveal,
} from '../components/ui/MotionPrimitives';
import { SUPPORT_EMAIL } from '../lib/config';

const TESTER_MAILTO = `mailto:${SUPPORT_EMAIL}?subject=${encodeURIComponent(
  'BillSafe Android tester request'
)}&body=${encodeURIComponent(
  'Hi BillSafe team,\n\nI would like to test the BillSafe Android app.\nPhone model:\nAndroid version:\n'
)}`;

const TICKER_ITEMS = [
  'Save the bill',
  'Track the warranty',
  'Keep the proof',
  'Win the claim',
  'Offline-first on Android',
  'Zero ads or tracking',
];

const DARK_PILLARS = [
  {
    index: '01',
    icon: Camera,
    title: 'Scan & Store',
    body: 'Save PDFs, thermal photos, or share directly from Gmail and shopping apps into private storage.',
  },
  {
    index: '02',
    icon: Bell,
    title: 'Track Warranties',
    body: 'Keep verified end dates, Day-300 extended warranty cutoffs, and return windows in one calm queue.',
  },
  {
    index: '03',
    icon: Scale,
    title: 'Get Support',
    body: 'Reference 16 Indian brand support contacts and export warranty complaint notices in PDF.',
  },
];

const BROKEN_FLOW = [
  {
    index: '01',
    title: 'Proof in two taps',
    body: 'Open any item and zoom into the stored invoice at the shop or service counter — even in airplane mode.',
  },
  {
    index: '02',
    title: 'Redacted proof PDF',
    body: 'Export a clean proof sheet and hide your price, phone number, or address before sending it.',
  },
  {
    index: '03',
    title: 'Structured escalation',
    body: 'Track ticket numbers, promised reply dates, and escalate cleanly from Seller → Brand → Senior Support → Final Escalation.',
  },
];

const FAQS = [
  {
    q: 'Does BillSafe require an account or internet connection?',
    a: 'No. On Android, saving bills, reading English/Hindi/Telugu invoices, viewing proof, and local deadline reminders work offline without signing in.',
  },
  {
    q: 'Will BillSafe guess missing return or warranty dates?',
    a: 'Never. Sellers have different policies. When a date is absent or illegible, it stays marked unknown until you confirm it.',
  },
  {
    q: 'Where are my bills and personal details stored?',
    a: 'In private storage on your device by default, with optional encrypted cloud sync if you sign in on the web or Android app. No ads or tracking SDKs.',
  },
  {
    q: 'How do I join the Android testing group?',
    a: 'Select "Join as a tester" to email your phone model and Android version. Testing is free.',
  },
];

function ReceiptVisual() {
  const reduced = useReducedMotion();
  return (
    <div className="relative mx-auto w-full max-w-[330px] pt-4 pb-6">
      {/* Subtle architectural vermilion backing plane */}
      <div
        aria-hidden="true"
        className="absolute right-1 top-8 h-[82%] w-[86%] rounded-[6px] bg-vermilion"
      />
      <div
        aria-hidden="true"
        className="absolute -left-2 bottom-2 h-[42%] w-[52%] rounded-[6px] bg-dark"
      />

      <m.div
        initial={reduced ? undefined : { opacity: 0, y: 24, rotate: -3 }}
        animate={reduced ? undefined : { opacity: 1, y: 0, rotate: -2 }}
        whileHover={reduced ? undefined : { rotate: 0, y: -4 }}
        transition={{ duration: 0.68, delay: 0.18, ease: BS_EASE }}
        className="relative z-10 overflow-visible rounded-[4px] border border-dark bg-surface-pure"
      >
        <div className="p-6">
          <div className="flex items-start justify-between border-b border-dashed border-line-strong pb-4">
            <div className="flex items-center gap-2.5">
              <BrandMark className="h-7 w-7" />
              <div>
                <div className="font-mono text-[10px] font-semibold uppercase tracking-[0.14em] text-ink-muted">
                  Sample Record
                </div>
                <div className="font-display text-sm font-bold text-ink">TAX INVOICE</div>
              </div>
            </div>
            <span className="rounded-[3px] border border-line bg-surface-muted px-2 py-0.5 font-mono text-[10px] font-semibold uppercase tracking-[0.08em] text-ink">
              Filed
            </span>
          </div>

          <dl className="mt-4 space-y-2.5 text-xs">
            <div className="flex items-baseline justify-between gap-2">
              <dt className="text-ink-muted">Item</dt>
              <dd className="font-semibold text-ink text-right">1.5T Inverter Split AC</dd>
            </div>
            <div className="flex items-baseline justify-between gap-2">
              <dt className="text-ink-muted">GSTIN</dt>
              <dd className="font-mono text-[11px] text-ink">29AABCA1234F1Z5</dd>
            </div>
            <div className="flex items-baseline justify-between gap-2">
              <dt className="text-ink-muted">Day-300 cutoff</dt>
              <dd className="font-semibold text-vermilion-text tabular-nums">65 days early</dd>
            </div>
            <div className="flex items-baseline justify-between gap-2 border-t border-dashed border-line pt-3">
              <dt className="font-semibold uppercase tracking-[0.08em] text-[10px] text-ink-muted">
                Illustrative amount
              </dt>
              <dd className="font-display text-lg font-bold text-ink tabular-nums">₹41,990</dd>
            </div>
          </dl>

          {/* Circular Vermilion Seal — sits clear above the receipt header without covering amounts */}
          <div
            aria-hidden="true"
            className="absolute -right-5 -top-6 flex h-16 w-16 rotate-12 flex-col items-center justify-center rounded-full border-2 border-vermilion bg-surface-pure text-vermilion-text"
          >
            <span className="font-mono text-[8px] font-bold uppercase tracking-[0.12em]">
              Alert
            </span>
            <span className="font-display text-xs font-bold leading-none tabular-nums">
              DAY 300
            </span>
          </div>

          <div className="mt-5 pt-4 border-t border-dashed border-line">
            <div className="bs-barcode" aria-hidden="true" />
            <div className="mt-1.5 flex items-center justify-between font-mono text-[10px] text-ink-muted tabular-nums">
              <span>OFFLINE · PRIVATE</span>
              <span>EN · हि · తె</span>
            </div>
          </div>
        </div>
        {/* Subtle perforated bottom edge */}
        <div
          aria-hidden="true"
          className="h-2.5 w-full bg-canvas"
          style={{
            maskImage:
              'radial-gradient(circle at 7px 0, transparent 5px, black 5.5px)',
            maskSize: '14px 10px',
            maskRepeat: 'repeat-x',
          }}
        />
      </m.div>
    </div>
  );
}

export function LandingPage() {
  const navigate = useNavigate();
  const { enterDemoMode } = useBillSafe();
  const [sampleGstin, setSampleGstin] = useState('29AABCA1234F1Z5');
  const gstinCheck = useMemo(() => validateGstin(sampleGstin), [sampleGstin]);

  const brandsRowA = useMemo(() => BRAND_GUIDES.slice(0, 8).map((b) => b.brand), []);
  const brandsRowB = useMemo(() => BRAND_GUIDES.slice(8).map((b) => b.brand), []);

  return (
    <div className="bg-canvas text-ink overflow-x-clip">
      {/* 01 · Hero — Japanese-Swiss Editorial Wordmark & Split Composition */}
      <section className="mx-auto max-w-6xl px-4 pt-8 pb-16 sm:px-6 sm:pt-12 sm:pb-24 lg:px-8">
        <div className="border-b border-line pb-5 flex items-center justify-between gap-4">
          <div className="font-display text-[13px] sm:text-sm font-bold uppercase tracking-[0.22em] text-ink">
            <MaskRevealText duration={0.56}>BILLSAFE</MaskRevealText>
          </div>
          <span className="font-mono text-[11px] uppercase tracking-[0.12em] text-ink-muted">
            Household File · India
          </span>
        </div>

        <div className="mt-10 grid gap-12 lg:grid-cols-12 lg:items-center">
          <div className="lg:col-span-7">
            <p className="bs-eyebrow flex items-center gap-2">
              <span className="h-1.5 w-1.5 rounded-full bg-vermilion" aria-hidden="true" />
              Your purchases deserve a longer memory
            </p>
            <h1 className="mt-5 font-display text-[40px] sm:text-[54px] lg:text-[62px] font-bold tracking-[-0.038em] leading-[1.02] text-ink">
              <MaskRevealText delay={0.04} duration={0.62}>
                Every bill.
              </MaskRevealText>
              <br />
              <MaskRevealText delay={0.12} duration={0.62}>
                Every warranty.
              </MaskRevealText>
              <br />
              <MaskRevealText delay={0.2} duration={0.62}>
                <span className="text-vermilion">One safe place.</span>
              </MaskRevealText>
            </h1>
            <p className="mt-6 max-w-xl text-base sm:text-[17px] text-ink-muted leading-relaxed">
              Store your invoices, track warranty deadlines, and get help when a brand refuses your claim — built offline-first for Indian households.
            </p>
            <div className="mt-9 flex flex-col sm:flex-row sm:flex-wrap sm:items-center gap-3">
              <Link to="/auth" className="bs-btn-accent !px-6 !py-3 text-sm w-full sm:w-auto">
                Save My First Bill
                <ArrowRight className="h-4 w-4" />
              </Link>
              <Link to="/guides/warranties" className="bs-btn-secondary !px-6 !py-3 text-sm w-full sm:w-auto">
                Get Claim Help
              </Link>
              <button
                type="button"
                onClick={() => {
                  enterDemoMode();
                  navigate('/app');
                }}
                className="text-sm font-semibold text-ink underline underline-offset-4 hover:text-vermilion-text transition-colors sm:ml-2"
              >
                Explore a demo →
              </button>
            </div>
            {/* Strictly real capabilities — no invented ratings or user counts */}
            <dl className="mt-10 grid grid-cols-2 sm:grid-cols-4 gap-5 border-t border-line pt-5 text-xs">
              <div>
                <dt className="text-ink-muted">Contacts</dt>
                <dd className="mt-1 font-display text-sm font-bold text-ink tabular-nums">
                  {BRAND_GUIDES.length} Brand Guides
                </dd>
              </div>
              <div>
                <dt className="text-ink-muted">Storage</dt>
                <dd className="mt-1 font-display text-sm font-bold text-ink">Offline-first</dd>
              </div>
              <div>
                <dt className="text-ink-muted">OCR Scripts</dt>
                <dd className="mt-1 font-display text-sm font-bold text-ink">EN · हि · తె</dd>
              </div>
              <div>
                <dt className="text-ink-muted">Privacy</dt>
                <dd className="mt-1 font-display text-sm font-bold text-ink">Zero Ads</dd>
              </div>
            </dl>
          </div>

          <div className="lg:col-span-5">
            <ReceiptVisual />
          </div>
        </div>
      </section>

      {/* 02 · Deep Charcoal Marquee Ticker with Vermilion Dots */}
      <div className="bg-dark border-y border-dark py-3.5 text-ink-on-dark">
        <MarqueeStrip
          items={TICKER_ITEMS}
          itemClassName="font-display text-xs sm:text-[13px] font-semibold uppercase tracking-[0.14em]"
          separator={
            <span
              aria-hidden="true"
              className="mx-6 h-1.5 w-1.5 rounded-full bg-vermilion shrink-0"
            />
          }
        />
      </div>

      {/* 03 · Dark Architectural Pillar Strip — Everything you own, safe and sorted */}
      <section className="bs-dark-band border-b border-dark-border">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
          <ScrollReveal>
            <div className="grid gap-10 lg:grid-cols-12 lg:items-start">
              <div className="lg:col-span-4">
                <p className="bs-eyebrow-dark">Built for Indian homes</p>
                <h2 className="mt-3 font-display text-2xl sm:text-3xl font-bold leading-tight text-ink-on-dark">
                  Everything you own, safe and sorted.
                </h2>
              </div>
              <div className="lg:col-span-8 grid gap-8 sm:grid-cols-3">
                {DARK_PILLARS.map((item) => {
                  const Icon = item.icon;
                  return (
                    <div key={item.index} className="border-t border-dark-border pt-5">
                      <div className="flex items-center justify-between">
                        <span className="font-mono text-[11px] font-semibold text-vermilion tabular-nums">
                          {item.index}
                        </span>
                        <Icon className="h-4 w-4 text-ink-on-dark" strokeWidth={1.75} />
                      </div>
                      <h3 className="mt-4 font-display text-base font-semibold text-ink-on-dark">
                        {item.title}
                      </h3>
                      <p className="mt-2 text-sm text-[#B7B2A8] leading-relaxed">{item.body}</p>
                    </div>
                  );
                })}
              </div>
            </div>
          </ScrollReveal>
        </div>
      </section>

      {/* 04 · Animated Day-300 Reel Counter */}
      <section className="border-b border-line bg-surface">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-24">
          <div className="grid gap-10 lg:grid-cols-12 lg:items-center">
            <div className="lg:col-span-5">
              <div className="inline-flex items-baseline gap-3">
                <span className="font-mono text-xs font-semibold uppercase tracking-[0.14em] text-vermilion-text">
                  Day
                </span>
                <DayReelCounter
                  digits={['3', '0', '0']}
                  className="text-[76px] sm:text-[96px] tracking-[-0.04em] text-ink"
                />
              </div>
              <p className="mt-3 font-mono text-[11px] uppercase tracking-[0.1em] text-ink-muted">
                65 days before standard 1-year warranty ends
              </p>
            </div>
            <ScrollReveal delay={0.08} className="lg:col-span-7">
              <h2 className="font-display text-2xl sm:text-3xl font-bold leading-snug text-ink">
                Most extended warranty plans close before your first year runs out.
              </h2>
              <p className="mt-4 max-w-2xl text-sm sm:text-base text-ink-muted leading-relaxed">
                Thermal paper fades in drawers. PDFs disappear into old email threads. BillSafe flags Day 300 automatically — giving you room to decide, inspect, or file a claim without hunting for proof under stress.
              </p>
              <div className="mt-6 max-w-md space-y-2">
                <div className="flex justify-between font-mono text-[11px] text-ink-muted tabular-nums">
                  <span>Day 1 · Purchased</span>
                  <span className="text-vermilion-text font-semibold">Day 300</span>
                  <span>Day 365</span>
                </div>
                <div className="relative">
                  <ScaleBar
                    percent={82}
                    heightClass="h-1.5"
                    colorClass="bg-vermilion"
                    trackClass="bg-surface-muted"
                    inView
                  />
                </div>
              </div>
            </ScrollReveal>
          </div>
        </div>
      </section>

      {/* 05 · Editorial Feature Showcase (Zero lime/blue — strictly Charcoal / Paper / Vermilion) */}
      <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-24 space-y-8">
        <div className="flex items-end justify-between border-b border-ink pb-4">
          <h2 className="font-display text-2xl sm:text-3xl font-bold text-ink">
            Practical tools inside every file
          </h2>
          <span className="font-mono text-xs text-ink-muted tabular-nums">01 — 04</span>
        </div>

        <div className="grid gap-6 lg:grid-cols-12">
          {/* Card 01: Cost per day */}
          <ScrollReveal className="lg:col-span-6 bento-card p-7 flex flex-col justify-between">
            <div>
              <div className="flex items-center justify-between">
                <span className="font-mono text-[11px] font-semibold uppercase tracking-[0.12em] text-ink-muted">
                  01 · Ownership Cost
                </span>
                <span className="font-mono text-[11px] text-ink-muted">Example</span>
              </div>
              <h3 className="mt-4 font-display text-2xl font-bold text-ink">
                Know what each appliance costs per day.
              </h3>
              <p className="mt-2.5 text-sm text-ink-muted leading-relaxed">
                Calculated from your verified purchase price, age, and expected lifespan — no guesswork or invented depreciation curves.
              </p>
            </div>
            <div className="mt-8 rounded-[4px] border border-line bg-canvas p-5">
              <div className="flex items-baseline justify-between">
                <span className="text-xs font-medium text-ink-muted">Illustrative · ₹48,000 laptop</span>
                <span className="font-display text-3xl font-bold text-ink tabular-nums">
                  ₹44<span className="text-base font-medium text-ink-muted">/day</span>
                </span>
              </div>
              <div className="mt-4">
                <ScaleBar
                  percent={31}
                  heightClass="h-1.5"
                  colorClass="bg-dark"
                  trackClass="bg-stone"
                  inView
                />
                <div className="mt-2 flex justify-between font-mono text-[10.5px] text-ink-muted tabular-nums">
                  <span>36 mo (1,095 days)</span>
                  <span>Illustrative math</span>
                </div>
              </div>
            </div>
          </ScrollReveal>

          {/* Card 02: Repair vs. Replace */}
          <ScrollReveal delay={0.08} className="lg:col-span-6 bento-card p-7 flex flex-col justify-between">
            <div>
              <div className="flex items-center justify-between">
                <span className="font-mono text-[11px] font-semibold uppercase tracking-[0.12em] text-ink-muted">
                  02 · Service Decision
                </span>
                <Link
                  to="/tools/lifespan-analyzer"
                  className="text-xs font-semibold text-ink hover:underline underline-offset-4"
                >
                  Open tool →
                </Link>
              </div>
              <h3 className="mt-4 font-display text-2xl font-bold text-ink">
                Compare a repair quote before saying yes.
              </h3>
              <p className="mt-2.5 text-sm text-ink-muted leading-relaxed">
                Weigh quote price against replacement cost, remaining warranty, and repeat failure history in seconds.
              </p>
            </div>
            <div className="mt-8 rounded-[4px] border border-line bg-dark p-5 text-ink-on-dark">
              <div className="flex items-baseline justify-between gap-2">
                <span className="text-xs text-[#B7B2A8]">Repair score threshold</span>
                <span className="font-display text-2xl font-bold tabular-nums text-ink-on-dark">
                  50% Rule
                </span>
              </div>
              <div className="mt-4">
                <ScaleBar
                  percent={68}
                  heightClass="h-2"
                  colorClass="bg-vermilion"
                  trackClass="bg-dark-border"
                  inView
                />
                <div className="mt-2.5 flex justify-between font-mono text-[10.5px] text-[#B7B2A8]">
                  <span>Repair</span>
                  <span>Borderline</span>
                  <span className="text-vermilion">Replace</span>
                </div>
              </div>
            </div>
          </ScrollReveal>

          {/* Card 03: Interactive Live GSTIN Checksum */}
          <ScrollReveal className="lg:col-span-7 bento-card p-7 flex flex-col justify-between">
            <div>
              <div className="flex items-center justify-between">
                <span className="font-mono text-[11px] font-semibold uppercase tracking-[0.12em] text-ink-muted">
                  03 · Live Tax Invoice Check
                </span>
                <Link
                  to="/tools/gstin-check"
                  className="text-xs font-semibold text-ink hover:underline underline-offset-4"
                >
                  Full validator →
                </Link>
              </div>
              <h3 className="mt-4 font-display text-2xl font-bold text-ink">
                Verify seller GSTIN checksum digits live.
              </h3>
              <p className="mt-2.5 text-sm text-ink-muted leading-relaxed">
                Try editing the 15-character GSTIN below. Runs the exact mod-36 checksum engine from BillSafe locally in your browser.
              </p>
            </div>
            <div className="mt-7 space-y-3">
              <label htmlFor="landing-gstin-input" className="sr-only">
                Test GSTIN number
              </label>
              <input
                id="landing-gstin-input"
                type="text"
                maxLength={15}
                value={sampleGstin}
                onChange={(e) => setSampleGstin(e.target.value.toUpperCase())}
                className="bs-input font-mono tracking-[0.1em] text-base"
                placeholder="29AABCA1234F1Z5"
              />
              <div
                className={`rounded-[4px] border px-4 py-3 text-xs font-medium flex flex-wrap items-center justify-between gap-2 ${
                  gstinCheck.valid
                    ? 'border-status-ok-border bg-status-ok-bg text-ink'
                    : 'border-vermilion-border bg-vermilion-soft text-vermilion-text'
                }`}
              >
                <span className="inline-flex items-center gap-1.5 font-semibold">
                  {gstinCheck.valid && <Check className="h-3.5 w-3.5" strokeWidth={2.5} />}
                  {gstinCheck.valid
                    ? `Format & checksum valid · ${gstinCheck.stateName}`
                    : gstinCheck.issues[0] ?? 'Check GSTIN digits'}
                </span>
                <span className="font-mono text-[11px] tabular-nums">
                  {gstinCheck.entityType ? gstinCheck.entityType : `Expected: ${gstinCheck.expectedChecksum || '—'}`}
                </span>
              </div>
            </div>
          </ScrollReveal>

          {/* Card 04: Real Android App Screen */}
          <ScrollReveal delay={0.08} className="lg:col-span-5 bento-card p-7 flex flex-col items-center justify-between">
            <div className="w-full flex items-center justify-between">
              <span className="font-mono text-[11px] font-semibold uppercase tracking-[0.12em] text-ink-muted">
                04 · Android Proof
              </span>
              <FileText className="h-4 w-4 text-ink" strokeWidth={1.75} />
            </div>
            <div className="mt-5 w-full max-w-[230px] rounded-[6px] border border-dark bg-surface-pure p-1.5">
              <img
                src="/screenshots/billsafe-guides.png"
                alt="BillSafe Android app showing offline brand contacts and warranty guides"
                width={1220}
                height={2712}
                loading="lazy"
                className="w-full h-auto rounded-[2px] border border-line"
              />
            </div>
            <p className="mt-3 w-full max-w-[230px] font-mono text-[10.5px] text-ink-muted text-center">
              FIG. 01 — Actual Android screen (offline)
            </p>
          </ScrollReveal>
        </div>
      </section>

      {/* 06 · When Something Breaks */}
      <section className="border-y border-stone bg-surface-muted">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
          <div className="max-w-2xl">
            <p className="bs-eyebrow flex items-center gap-2">
              <span className="h-1.5 w-1.5 rounded-full bg-vermilion" aria-hidden="true" />
              When something breaks
            </p>
            <h2 className="mt-3 font-display text-2xl sm:text-3xl font-bold text-ink">
              Move calmly from proof to resolution.
            </h2>
          </div>
          <div className="mt-10 grid gap-px bg-line border border-line md:grid-cols-3">
            {BROKEN_FLOW.map((item) => (
              <div key={item.index} className="bg-surface p-6 sm:p-7">
                <span className="font-mono text-[11px] font-semibold text-vermilion-text tabular-nums">
                  {item.index}
                </span>
                <h3 className="mt-4 font-display text-base font-semibold text-ink">{item.title}</h3>
                <p className="mt-2 text-sm text-ink-muted leading-relaxed">{item.body}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* 07 · Dual Opposing Marquee of the 16 Real Indian Brand Guides */}
      <section className="border-b border-line bg-surface py-14 sm:py-16">
        <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8 mb-8 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
          <div>
            <p className="bs-eyebrow">Official Escalation Directory</p>
            <h2 className="mt-2 font-display text-2xl sm:text-3xl font-bold text-ink">
              {BRAND_GUIDES.length} Indian brand warranty guides.
            </h2>
          </div>
          <Link
            to="/guides/warranties"
            className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-[0.08em] text-ink hover:underline underline-offset-4 shrink-0"
          >
            Browse all guides <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>

        <div className="space-y-3">
          <MarqueeStrip
            items={brandsRowA}
            itemClassName="px-4 py-2 mx-2 rounded-[4px] border border-line bg-canvas font-display text-sm font-semibold text-ink whitespace-nowrap"
          />
          <MarqueeStrip
            items={brandsRowB}
            reverse
            itemClassName="px-4 py-2 mx-2 rounded-[4px] border border-line bg-canvas font-display text-sm font-semibold text-ink whitespace-nowrap"
          />
        </div>
      </section>

      {/* 08 · Privacy & Minimal Hairline FAQ */}
      <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20 space-y-16">
        <div className="grid gap-10 lg:grid-cols-12">
          <div className="lg:col-span-4">
            <div className="inline-flex items-center gap-2 text-ink">
              <ShieldCheck className="h-5 w-5" strokeWidth={1.75} />
              <p className="bs-eyebrow">Privacy</p>
            </div>
            <h2 className="mt-3 font-display text-2xl font-bold text-ink">
              Private by default.
            </h2>
          </div>
          <div className="lg:col-span-8 divide-y divide-line border-t border-b border-line">
            <div className="grid sm:grid-cols-12 gap-2 py-5">
              <dt className="sm:col-span-4 text-sm font-semibold text-ink">Device-first storage</dt>
              <dd className="sm:col-span-8 text-sm text-ink-muted leading-relaxed">
                Android keeps your bills, photos, and reminders offline inside private app storage without requiring an account.
              </dd>
            </div>
            <div className="grid sm:grid-cols-12 gap-2 py-5">
              <dt className="sm:col-span-4 text-sm font-semibold text-ink flex items-center gap-1.5">
                <Lock className="h-3.5 w-3.5 shrink-0" /> Selective sharing
              </dt>
              <dd className="sm:col-span-8 text-sm text-ink-muted leading-relaxed">
                Hide price, phone number, or address when exporting a proof PDF. Optional PIN or biometric lock protects casual access.
              </dd>
            </div>
            <div className="grid sm:grid-cols-12 gap-2 py-5">
              <dt className="sm:col-span-4 text-sm font-semibold text-ink">Full portability</dt>
              <dd className="sm:col-span-8 text-sm text-ink-muted leading-relaxed">
                Export your vault and actual invoice documents in one ZIP archive, or delete your account and stored files anytime.
              </dd>
            </div>
          </div>
        </div>

        <div className="grid gap-10 lg:grid-cols-12">
          <div className="lg:col-span-4">
            <p className="bs-eyebrow">Questions</p>
            <h2 className="mt-3 font-display text-2xl font-bold text-ink">FAQ</h2>
          </div>
          <div className="lg:col-span-8 divide-y divide-line border-t border-b border-line">
            {FAQS.map((faq) => (
              <details key={faq.q} className="group py-5">
                <summary className="flex cursor-pointer list-none items-center justify-between gap-4 font-display text-[15px] font-semibold text-ink">
                  <span>{faq.q}</span>
                  <span className="font-mono text-base text-ink-muted transition-transform duration-150 group-open:rotate-45">
                    +
                  </span>
                </summary>
                <p className="mt-3 max-w-2xl text-sm text-ink-muted leading-relaxed">{faq.a}</p>
              </details>
            ))}
          </div>
        </div>
      </section>

      {/* 09 · Dramatic Vermilion Final CTA Band */}
      <section className="bg-vermilion text-white">
        <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-24">
          <ScrollReveal>
            <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-8">
              <div className="max-w-2xl">
                <p className="font-mono text-[11px] font-semibold uppercase tracking-[0.14em] text-white/90">
                  Own it · Track it · Protect it
                </p>
                <h2 className="mt-3 font-display text-3xl sm:text-5xl font-bold tracking-[-0.03em] leading-[1.04] text-white">
                  Find the bill before you need it.
                </h2>
                <p className="mt-4 max-w-xl text-sm sm:text-base text-white/90 leading-relaxed">
                  Try the web app locally with sample data, sign in for cloud sync, or join our free Android testing group.
                </p>
              </div>
              <div className="flex flex-col sm:flex-row gap-3 shrink-0">
                <Link
                  to="/auth"
                  className="inline-flex items-center justify-center gap-2 rounded-[4px] border border-dark bg-dark px-6 py-3 text-sm font-semibold text-ink-on-dark min-h-[44px] hover:bg-ink-hover transition-colors"
                >
                  Open web app
                  <ArrowRight className="h-4 w-4" />
                </Link>
                <a
                  href={TESTER_MAILTO}
                  className="inline-flex items-center justify-center gap-2 rounded-[4px] border border-white/70 bg-transparent px-6 py-3 text-sm font-semibold text-white min-h-[44px] hover:bg-white/10 transition-colors"
                >
                  Join as a tester
                </a>
              </div>
            </div>
          </ScrollReveal>
        </div>
      </section>
    </div>
  );
}
