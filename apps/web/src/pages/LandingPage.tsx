import { ArrowRight, Bell, Camera, Check, Lock, ShieldCheck } from 'lucide-react';
import { Link } from 'react-router-dom';
import { SUPPORT_EMAIL } from '../lib/config';

const TESTER_MAILTO = `mailto:${SUPPORT_EMAIL}?subject=${encodeURIComponent(
  'BillSafe Android tester request'
)}&body=${encodeURIComponent(
  'Hi BillSafe team,\n\nI would like to test the BillSafe Android app.\nPhone model:\nAndroid version:\n'
)}`;

const STEPS = [
  {
    index: '01',
    icon: Camera,
    title: 'Capture the invoice',
    body: 'Photograph a paper slip, attach a PDF, or share directly from Gmail, shopping apps, or your gallery.',
  },
  {
    index: '02',
    icon: Check,
    title: 'Confirm only the facts',
    body: 'Scanned, confirmed, and unknown fields stay visibly separate. Missing warranty dates are never guessed.',
  },
  {
    index: '03',
    icon: Bell,
    title: 'Track real deadlines',
    body: 'Keep return windows, warranty end dates, and promised complaint reply dates in one calm schedule.',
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
    body: 'Reference 16 Indian brand support guides, track ticket numbers, and draft a CPA 2019 complaint notice.',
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

function PrimaryCta() {
  return (
    <a href={TESTER_MAILTO} className="bs-btn-primary !px-6 !py-3 text-sm w-full sm:w-auto">
      Join as a tester
      <ArrowRight className="h-4 w-4" />
    </a>
  );
}

export function LandingPage() {
  return (
    <div className="bg-canvas text-ink">
      {/* 01 · Hero — Asymmetric Swiss Editorial Grid */}
      <section className="mx-auto max-w-6xl px-4 pt-12 pb-16 sm:px-6 sm:pt-16 sm:pb-24 lg:px-8">
        <div className="grid gap-12 lg:grid-cols-12 lg:items-start">
          <div className="lg:col-span-7 lg:pt-8">
            <p className="bs-eyebrow">Household Ownership &amp; Warranty OS · India</p>
            <h1 className="mt-5 font-display text-4xl sm:text-5xl lg:text-[56px] font-bold tracking-[-0.03em] leading-[1.04] text-ink">
              Every bill ready when something breaks.
            </h1>
            <p className="mt-6 max-w-xl text-base sm:text-[17px] text-ink-muted leading-relaxed">
              A quiet, structured file for Indian household bills. Save invoices offline, verify warranty dates in seconds, and present clean proof at the service counter.
            </p>
            <div className="mt-9 flex flex-col sm:flex-row sm:items-center gap-3">
              <PrimaryCta />
              <Link to="/auth" className="bs-btn-secondary !px-6 !py-3 text-sm w-full sm:w-auto">
                Open web app
              </Link>
            </div>
            <dl className="mt-10 grid grid-cols-3 gap-4 border-t border-line pt-5 max-w-lg text-xs">
              <div>
                <dt className="text-ink-muted">Storage</dt>
                <dd className="mt-1 font-semibold text-ink">Offline-first</dd>
              </div>
              <div>
                <dt className="text-ink-muted">Scripts</dt>
                <dd className="mt-1 font-semibold text-ink">EN · हि · తె</dd>
              </div>
              <div>
                <dt className="text-ink-muted">Tracking</dt>
                <dd className="mt-1 font-semibold text-ink">None</dd>
              </div>
            </dl>
          </div>

          <div className="lg:col-span-5 flex flex-col items-center lg:items-end">
            <div className="w-full max-w-[290px] rounded-[6px] border border-ink bg-surface p-2">
              <img
                src="/screenshots/billsafe-guides.png"
                alt="BillSafe Android app showing offline brand contacts and warranty guides"
                width={1220}
                height={2712}
                className="w-full h-auto rounded-[2px] border border-line"
              />
            </div>
            <p className="mt-3 w-full max-w-[290px] text-[11px] font-mono text-ink-muted">
              FIG. 01 — Actual Android screen (offline brand contacts)
            </p>
          </div>
        </div>
      </section>

      {/* 02 · The Problem — Restrained Statement Band */}
      <section className="border-y border-line bg-surface">
        <div className="mx-auto max-w-6xl px-4 py-14 sm:px-6 lg:px-8 lg:py-20">
          <div className="grid gap-6 lg:grid-cols-12">
            <div className="lg:col-span-4">
              <p className="bs-eyebrow">The problem</p>
            </div>
            <div className="lg:col-span-8">
              <h2 className="font-display text-2xl sm:text-3xl font-bold leading-snug text-ink">
                When an appliance fails, the bill is rarely where you need it.
              </h2>
              <p className="mt-4 max-w-2xl text-sm sm:text-base text-ink-muted leading-relaxed">
                Thermal paper fades in drawers. PDFs disappear into old email threads. Warranty dates stay buried in fine print. BillSafe organizes the invoice, the verified end date, and the next escalation step before stress arrives.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* 03 · How It Works — Strict 3-Column Swiss Grid */}
      <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-24">
        <div className="flex items-end justify-between border-b border-ink pb-4">
          <h2 className="font-display text-2xl sm:text-3xl font-bold text-ink">How it works</h2>
          <span className="font-mono text-xs text-ink-muted tabular-nums">01 — 03</span>
        </div>
        <div className="grid gap-8 pt-8 md:grid-cols-3">
          {STEPS.map((item) => {
            const Icon = item.icon;
            return (
              <div key={item.index} className="border-t border-line pt-5">
                <div className="flex items-center justify-between">
                  <span className="font-mono text-xs font-semibold text-ink-muted tabular-nums">
                    {item.index}
                  </span>
                  <Icon className="h-4 w-4 text-ink" strokeWidth={1.75} />
                </div>
                <h3 className="mt-5 font-display text-lg font-semibold text-ink">{item.title}</h3>
                <p className="mt-2.5 text-sm text-ink-muted leading-relaxed">{item.body}</p>
              </div>
            );
          })}
        </div>
      </section>

      {/* 04 · When Something Breaks — Stone Beige Supporting Band */}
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

      {/* 05 · Privacy & Trust */}
      <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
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
      </section>

      {/* 06 · FAQ — Minimal Hairline Accordions */}
      <section className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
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

      {/* 07 · Final CTA */}
      <section className="mx-auto max-w-6xl px-4 pt-16 pb-8 sm:px-6 lg:px-8">
        <div className="rounded-[6px] border border-ink bg-surface p-8 sm:p-12 flex flex-col lg:flex-row lg:items-center justify-between gap-8">
          <div className="max-w-xl">
            <p className="bs-eyebrow">Early testing</p>
            <h2 className="mt-2 font-display text-2xl sm:text-3xl font-bold text-ink">
              Help test BillSafe on Android.
            </h2>
            <p className="mt-3 text-sm sm:text-base text-ink-muted leading-relaxed">
              We are inviting a small group of testers to try saving a bill, checking a warranty date, and using offline proof mode on real phones.
            </p>
          </div>
          <div className="shrink-0">
            <PrimaryCta />
          </div>
        </div>
      </section>
    </div>
  );
}
