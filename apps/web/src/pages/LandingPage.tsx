import { ArrowRight, Bell, Camera, CheckCircle2, FileText, Lock, ShieldCheck, Smartphone } from 'lucide-react';
import { SUPPORT_EMAIL } from '../lib/config';

const TESTER_MAILTO = `mailto:${SUPPORT_EMAIL}?subject=${encodeURIComponent(
  'BillSafe Android tester request'
)}&body=${encodeURIComponent(
  'Hi BillSafe team,\n\nI would like to test the BillSafe Android app.\nPhone model:\nAndroid version:\n'
)}`;

const STEPS = [
  {
    icon: Camera,
    step: 'Step 1',
    title: 'Save the bill',
    body: 'Take a photo, pick a PDF, or share directly from Gmail, a shopping app or your gallery.',
  },
  {
    icon: CheckCircle2,
    step: 'Step 2',
    title: 'Check the basics',
    body: 'BillSafe separates scanned, confirmed and unknown details. If a date is unclear, it asks instead of guessing.',
  },
  {
    icon: Bell,
    step: 'Step 3',
    title: 'Get reminded before cover ends',
    body: 'Set return windows, warranty end dates and complaint reply dates. Notifications stay optional.',
  },
];

const BROKEN_FLOW = [
  {
    title: 'Show proof in two taps',
    body: 'Open the item and zoom into the saved bill at the shop or service counter — even in airplane mode.',
  },
  {
    title: 'Share only what is needed',
    body: 'Create a single PDF proof sheet and hide your price, phone number or address before sharing.',
  },
  {
    title: 'Keep one honest timeline',
    body: 'Find support contacts for 16 brands, log your ticket number and promised reply date, and build a complaint PDF if needed.',
  },
];

const FAQS = [
  {
    q: 'Does BillSafe need an account or internet?',
    a: 'No. Core features on Android — saving bills, reading English/Hindi/Telugu bills, showing proof and deadline reminders — work offline on your phone without signing in.',
  },
  {
    q: 'Will BillSafe guess missing warranty or return dates?',
    a: 'No. Sellers have different rules. If a date is not printed clearly on the bill, BillSafe marks it unknown and lets you enter or confirm it yourself.',
  },
  {
    q: 'What happens to my photos and personal details?',
    a: 'Your bills stay privately inside app storage on your phone. There are no ads and no tracking SDKs. You can export a full ZIP backup or clear local data anytime.',
  },
  {
    q: 'How do I join as a tester?',
    a: 'Tap "Join as a tester" to send a quick email with your phone model and Android version. Testing is free.',
  },
];

function TesterCtaButton() {
  return (
    <a href={TESTER_MAILTO} className="bs-btn-primary !px-6 !py-3.5 text-base w-full sm:w-auto">
      Join as a tester
      <ArrowRight className="h-4 w-4 text-ink" />
    </a>
  );
}

export function LandingPage() {
  return (
    <div className="bg-canvas text-ink">
      {/* 1. Promise with a real screenshot */}
      <section className="mx-auto max-w-5xl px-4 py-12 sm:px-6 sm:py-16">
        <div className="grid gap-10 lg:grid-cols-12 lg:items-center">
          <div className="lg:col-span-7">
            <h1 className="font-display text-4xl font-bold tracking-tight text-ink sm:text-5xl leading-[1.08]">
              Every bill ready when something breaks.
            </h1>
            <p className="mt-4 max-w-xl text-base sm:text-lg text-ink-muted leading-relaxed">
              Save bills offline on your Android phone, see your warranty date in seconds, and show clean proof at the counter without digging through email or paper.
            </p>
            <div className="mt-7 flex flex-col sm:flex-row gap-3">
              <TesterCtaButton />
            </div>
            <p className="mt-4 text-xs text-ink-muted">
              Early Android testing · Works offline · No ads
            </p>
          </div>

          <div className="lg:col-span-5 flex flex-col items-center">
            <div className="w-full max-w-[280px] rounded-[20px] border border-line bg-surface p-2 shadow-[0_10px_30px_rgba(35,48,41,0.09)]">
              <img
                src="/screenshots/billsafe-guides.png"
                alt="BillSafe Android app showing offline brand contacts and warranty tips"
                width={1220}
                height={2712}
                className="w-full h-auto rounded-[14px] border border-line"
              />
            </div>
            <p className="mt-3 max-w-[280px] text-center text-xs text-ink-muted">
              Actual Android screen — offline brand contacts while testing the new build.
            </p>
          </div>
        </div>
      </section>

      {/* 2. The lost-bill problem */}
      <section className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
        <div className="rounded-[20px] border border-line bg-surface p-6 sm:p-8 shadow-[0_6px_20px_rgba(35,48,41,0.05)]">
          <h2 className="font-display text-2xl sm:text-[28px] font-bold text-ink">
            When something breaks, the bill is always hard to find.
          </h2>
          <p className="mt-3 max-w-2xl text-sm sm:text-base text-ink-muted leading-relaxed">
            A faded paper slip in a drawer. A PDF buried in old email. A screenshot lost in WhatsApp. BillSafe puts the bill, the real warranty end date and the next step in one calm place before you need them.
          </p>
        </div>
      </section>

      {/* 3. Three steps */}
      <section className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
        <h2 className="font-display text-2xl sm:text-[28px] font-bold text-ink">
          How it works
        </h2>
        <div className="mt-6 grid gap-4 md:grid-cols-3">
          {STEPS.map((item) => {
            const Icon = item.icon;
            return (
              <div
                key={item.title}
                className="rounded-[20px] border border-line bg-surface p-6 shadow-[0_4px_16px_rgba(35,48,41,0.05)]"
              >
                <div className="inline-flex h-11 w-11 items-center justify-center rounded-2xl bg-primary text-ink">
                  <Icon className="h-5 w-5" />
                </div>
                <p className="mt-4 text-xs font-semibold text-ink-muted">{item.step}</p>
                <h3 className="mt-1 font-display text-lg font-bold text-ink">{item.title}</h3>
                <p className="mt-2 text-sm text-ink-muted leading-relaxed">{item.body}</p>
              </div>
            );
          })}
        </div>
      </section>

      {/* 4. What happens when something breaks */}
      <section className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
        <div className="rounded-[20px] border border-line bg-secondary/55 p-6 sm:p-8 shadow-[0_4px_16px_rgba(35,48,41,0.04)]">
          <div className="flex items-center gap-2 text-ink">
            <FileText className="h-5 w-5 shrink-0" />
            <h2 className="font-display text-2xl sm:text-[28px] font-bold">
              What happens when something breaks
            </h2>
          </div>
          <div className="mt-6 grid gap-4 md:grid-cols-3">
            {BROKEN_FLOW.map((item) => (
              <div
                key={item.title}
                className="rounded-[20px] border border-line bg-surface p-5"
              >
                <h3 className="font-display text-base font-bold text-ink">{item.title}</h3>
                <p className="mt-2 text-sm text-ink-muted leading-relaxed">{item.body}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* 5. Privacy */}
      <section className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
        <div className="rounded-[20px] border border-line bg-surface p-6 sm:p-8 shadow-[0_4px_16px_rgba(35,48,41,0.05)]">
          <div className="flex items-center gap-2.5">
            <ShieldCheck className="h-6 w-6 text-status-ok-text shrink-0" />
            <h2 className="font-display text-2xl sm:text-[28px] font-bold text-ink">
              Private by default
            </h2>
          </div>
          <div className="mt-5 grid gap-4 sm:grid-cols-3">
            <div className="flex gap-3">
              <Smartphone className="h-5 w-5 text-ink shrink-0 mt-0.5" />
              <p className="text-sm text-ink-muted leading-relaxed">
                Stored offline on your phone first. No account required to save bills or show proof.
              </p>
            </div>
            <div className="flex gap-3">
              <Lock className="h-5 w-5 text-ink shrink-0 mt-0.5" />
              <p className="text-sm text-ink-muted leading-relaxed">
                Hide your address, phone number or price before sharing a proof PDF. Optional device app lock included.
              </p>
            </div>
            <div className="flex gap-3">
              <CheckCircle2 className="h-5 w-5 text-status-ok-text shrink-0 mt-0.5" />
              <p className="text-sm text-ink-muted leading-relaxed">
                No ads and no tracking SDKs. Export your full ZIP backup or wipe local data anytime.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* 6. Short FAQ */}
      <section className="mx-auto max-w-5xl px-4 py-10 sm:px-6">
        <h2 className="font-display text-2xl sm:text-[28px] font-bold text-ink">FAQ</h2>
        <div className="mt-5 space-y-3">
          {FAQS.map((faq) => (
            <div
              key={faq.q}
              className="rounded-[20px] border border-line bg-surface p-5 shadow-[0_2px_10px_rgba(35,48,41,0.04)]"
            >
              <h3 className="font-display text-base font-bold text-ink">{faq.q}</h3>
              <p className="mt-2 text-sm text-ink-muted leading-relaxed">{faq.a}</p>
            </div>
          ))}
        </div>
      </section>

      {/* 7. Same call to action */}
      <section className="mx-auto max-w-5xl px-4 pt-6 pb-16 sm:px-6">
        <div className="rounded-[20px] border border-line bg-surface p-6 sm:p-10 text-center shadow-[0_8px_28px_rgba(35,48,41,0.06)]">
          <h2 className="font-display text-2xl sm:text-[28px] font-bold text-ink">
            Help test BillSafe on Android
          </h2>
          <p className="mt-2 max-w-lg mx-auto text-sm sm:text-base text-ink-muted">
            We are looking for a small group of testers to try saving a bill, finding a warranty date, and using proof mode on real phones.
          </p>
          <div className="mt-6 flex justify-center">
            <TesterCtaButton />
          </div>
        </div>
      </section>
    </div>
  );
}
