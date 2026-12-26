import { ShieldCheck } from 'lucide-react';
import { SUPPORT_EMAIL } from '../lib/config';

const SECTIONS = [
  {
    title: '1. What We Collect & Why',
    body: 'When you create a vault account, we store your email address, uploaded or forwarded invoices, extracted warranty metadata, maintenance schedules, and claim logs strictly to deliver warranty tracking, deadline alerts, and complaint document generation.',
  },
  {
    title: '2. Zero Ads, Zero Tracking SDKs',
    body: 'BillSafe does not include third-party advertising networks, behavioral trackers, or loan/credit cross-selling. Public tools (GSTIN check, Repair vs. Replace, Complaint PDF builder) run client-side in your browser with zero login required.',
  },
  {
    title: '3. Storage Security & Access Control',
    body: 'Your account is authenticated with Supabase Auth (email and password), your vault metadata is stored in Supabase Postgres, and uploaded bill PDFs and photos are stored privately in Supabase Storage. Every table and Storage bucket enforces owner-only Row Level Security tied to auth.uid(), with server-side storage limits. The web app is served from Cloudflare static hosting.',
  },
  {
    title: '4. Android Faulty Product Analyzer (Optional Online Feature)',
    body: 'Core Android features (Share to BillSafe, Show Proof, Deadline Guard) work offline without sign-in. If you choose to use the online Product Analyzer, only product category, brand, model, age, problem description, up to 3 follow-up answers, faulty part, and optional repair quote or replacement price are sent — previewed before sending. Names, addresses, phone numbers, saved bills, invoice numbers, and serial numbers are never sent, and label scans remove serial/IMEI and contact lines on the device. Requests are routed through our server to Google’s Gemini API (paid tier with Google Search grounding, which does not train on API prompts). Follow-up chat content is not logged; only anonymous daily usage counts are kept to enforce limits. Answers are AI-generated guidance, not a technician’s diagnosis.',
  },
  {
    title: '5. Your Rights: Export & Self-Serve Deletion',
    body: 'You can export your complete vault (JSON + CSV ZIP) or permanently delete your account, Postgres data, and all attached Storage files directly from Settings at any time.',
  },
];

export function PrivacyPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 py-12 sm:px-6">
      <div className="inline-flex items-center gap-1.5 rounded-full bg-tint-mint border border-brand-200 px-3 py-1 text-xs font-bold text-brand-800">
        <ShieldCheck className="h-3.5 w-3.5 text-brand-600" />
        DPDP Act, 2023 Aligned
      </div>
      <h1 className="mt-4 font-display text-3xl font-extrabold tracking-tight text-ink">
        Privacy Notice
      </h1>
      <p className="mt-2 text-sm text-ink-muted">
        Plain-language summary of how BillSafe keeps your household bills private.
      </p>

      <div className="mt-6 space-y-3">
        {SECTIONS.map((s) => (
          <section key={s.title} className="bento-card p-5 sm:p-6">
            <h2 className="font-display text-base font-extrabold text-ink">{s.title}</h2>
            <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">{s.body}</p>
          </section>
        ))}

        <section className="bento-card-dark p-5 sm:p-6">
          <h2 className="font-display text-base font-extrabold text-ink">
            6. Grievance &amp; Data Fiduciary Contact
          </h2>
          <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">
            Email us at{' '}
            <a className="font-bold text-status-ok-text hover:underline" href={`mailto:${SUPPORT_EMAIL}`}>
              {SUPPORT_EMAIL}
            </a>
            . Target response window: 2–3 business days (priority handling for DPDP erasure requests).
          </p>
        </section>
      </div>
    </div>
  );
}
