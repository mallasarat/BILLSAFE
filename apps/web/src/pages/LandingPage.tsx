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

import { BRAND_GUIDES, validateGstin } from '@billsafe/core';
import { BrandMark } from '../components/BrandMark';
import { useBillSafe } from '../lib/store';
import {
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

const DARK_PILLARS = [
  {
    index: '01',
    icon: Camera,
    title: 'Save the receipt',
    body: 'File photos and PDFs by product, seller and date.',
  },
  {
    index: '02',
    icon: Bell,
    title: 'Check your coverage',
    body: 'Find warranty information in our Indian brand guides.',
  },
  {
    index: '03',
    icon: Scale,
    title: 'Prepare a claim',
    body: 'Turn your notes into a complaint letter you can review.',
  },
];

const BROKEN_FLOW = [
  {
    index: '01',
    title: 'Find the invoice',
    body: 'Open any item and zoom into the stored invoice at the shop or service counter — even in airplane mode.',
  },
  {
    index: '02',
    title: 'Choose your evidence',
    body: 'Check the documents in your evidence pack before sharing them with support.',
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

const STORY = [
  ['Receipt', 'Keep the invoice', 'Store a photo or PDF with the product.'],
  ['Warranty', '12 months of cover', 'Valid until 18 January 2027'],
  ['Claim', 'Ready for support', 'Invoice and ticket details together.'],
] as const;

function ReceiptVisual() {
  const [stage, setStage] = useState(0);
  const [started, setStarted] = useState(false);
  return (
    <div className="folio" role="group" aria-label="Interactive example of a purchase">
      <div className="folder" aria-hidden="true">
        <div className="folder-back" />
        <div className="paper">
          <div className="paper-heading"><b>Soundworks</b><span>INVOICE</span></div>
          <svg viewBox="0 0 220 175" width="100%" className="headphones" fill="none">
            <defs>
              <linearGradient id="shell" x1="0" y1="0" x2="1" y2=".15">
                <stop stopColor="#181818"/><stop offset=".32" stopColor="#535451"/><stop offset=".48" stopColor="#333432"/><stop offset="1" stopColor="#111210"/>
              </linearGradient>
              <linearGradient id="band" x1="0" y1="0" x2=".1" y2="1">
                <stop stopColor="#131411"/><stop offset=".18" stopColor="#484946"/><stop offset=".75" stopColor="#111210"/><stop offset="1" stopColor="#62625e"/>
              </linearGradient>
            </defs>
            <path d="M34 110C11 -17 208 -17 186 110" stroke="url(#band)" strokeWidth="18" strokeLinecap="round"/>
            <path d="M31 96C23 -6 196 -6 189 96" stroke="#777" strokeWidth="1.3"/>
            {[false,true].map(flip=><g key={String(flip)} transform={flip?'translate(220 0) scale(-1 1)':''}>
              <g transform="rotate(-21 50 127)">
                <rect x="22" y="85" width="44" height="78" rx="21" fill="url(#shell)"/>
                <rect x="52" y="82" width="34" height="86" rx="17" fill="url(#shell)" stroke="#111"/>
                <path d="M61 88Q55 90 55 100V149Q55 161 64 162" stroke="#777" strokeDasharray="1 2"/>
                <circle cx="36" cy="120" r="8" stroke="#777"/><circle cx="36" cy="120" r="4" fill="#f45b31"/>
              </g>
            </g>)}
          </svg>
          <div className="paper-heading"><b>Studio headphones</b><b>₹8,490</b></div>
          <div className="barcode"/>
        </div>
        <div className="folder-front"><BrandMark className="size-9" /><span>01 / AUDIO</span></div>
      </div>
      <div className={started ? "story-slip" : "story-slip first-slip"} key={stage} aria-live="polite" aria-atomic="true">
        {stage===0?<FileText/>:stage===1?<ShieldCheck/>:<Scale/>}
        <span><strong>{(STORY[stage] ?? STORY[0])[1]}</strong><small>{(STORY[stage] ?? STORY[0])[2]}</small></span>
      </div>
      <div className="story-controls">
        {STORY.map(([name],n)=><button key={name} type="button" aria-pressed={n===stage} onClick={()=>{setStarted(true);setStage(n)}}>{name}</button>)}
      </div>
      <small className="sample-note">Interactive example</small>
    </div>
  );
}

export function LandingPage() {
  const navigate = useNavigate();
  const { enterDemoMode, isAuthenticated } = useBillSafe();
  const [sampleGstin, setSampleGstin] = useState('29AABCA1234F1Z5');
  const gstinCheck = useMemo(() => validateGstin(sampleGstin), [sampleGstin]);


  return (
    <div className="bg-canvas text-ink overflow-x-clip">
      <section className="bs-intro">
        <div className="bs-copy">
          <p className="bs-kicker">Purchase protection for Indian homes</p>
          <h1><MaskRevealText>Every bill.</MaskRevealText>{' '}
            <MaskRevealText delay={0.07}>Every warranty.</MaskRevealText>{' '}
            <MaskRevealText delay={0.14}><span>One safe place.</span></MaskRevealText>
          </h1>
          <p className="bs-lead">Keep your receipts together, see when cover ends and find the right support when something breaks.</p>
          <div className="hero-actions">
            <Link className="bs-btn-primary" to={isAuthenticated?'/app/add':'/auth'}>Save a bill <ArrowRight size={17}/></Link>
            <Link className="bs-btn-secondary" to="/guides/warranties">Get claim help</Link>
          </div>
          <div className="trial"><span>Free to use</span>{!isAuthenticated && <button type="button" onClick={()=>{enterDemoMode();navigate('/app')}}>Explore the demo <ArrowRight size={14}/></button>}</div>
        </div>
        <ReceiptVisual />
      </section>
      <section className="bs-benefits" aria-label="What you can do">
        {DARK_PILLARS.map(({title,body,icon:Icon},n)=><Link key={title} to={[isAuthenticated?'/app/add':'/auth','/guides/warranties','/tools/complaint-letter'][n] ?? '/guides/warranties'}><Icon size={23}/><ArrowRight size={18}/><h2>{title}</h2><p>{body}</p></Link>)}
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
                04 · Android preview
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
            <p className="bs-eyebrow">Support directory</p>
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

        <div className="mx-auto flex flex-wrap max-w-6xl px-4 sm:px-6 lg:px-8 gap-2">
          {BRAND_GUIDES.map(b => <Link key={b.slug} to={`/guides/warranties/${b.slug}`} className="bs-btn-secondary">{b.brand}</Link>)}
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
                Review the personal details on each document before you share it. Optional PIN or biometric lock protects casual access.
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
