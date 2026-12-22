import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, ShieldCheck } from 'lucide-react';
import { computeGstinChecksum, validateGstin } from '@billsafe/core';

const SAMPLE_GSTIN = `29AABCA1234F1Z${computeGstinChecksum('29AABCA1234F1Z')}`;

export function GstinToolPage() {
  const [value, setValue] = useState('');
  const result = useMemo(() => (value.trim() ? validateGstin(value) : null), [value]);

  return (
    <div className="mx-auto max-w-3xl px-4 py-10 sm:py-14 sm:px-6 space-y-6">
      <div>
        <div className="inline-flex items-center gap-1.5 rounded-full border border-brand-200 bg-tint-mint px-3 py-1 text-xs font-bold text-brand-800">
          <ShieldCheck className="h-3.5 w-3.5 text-brand-600" /> Free · Runs Offline in Browser
        </div>
        <h1 className="mt-3 font-display text-3xl sm:text-4xl font-extrabold tracking-tight text-ink">
          GSTIN Checksum Validator
        </h1>
        <p className="mt-2 text-sm text-ink-muted">
          Check whether a 15-character Indian GSTIN passes official mod-36 checksum validation before submitting a warranty claim.
        </p>
      </div>

      <div className="bento-card p-5 sm:p-6">
        <label htmlFor="gstin-input" className="block text-xs font-bold text-ink mb-2">
          Enter GSTIN from Tax Invoice
        </label>
        <div className="flex flex-col sm:flex-row gap-2.5">
          <input
            id="gstin-input"
            type="text"
            value={value}
            onChange={(e) => setValue(e.target.value.toUpperCase())}
            placeholder="e.g., 29AABCU9603R1ZM"
            maxLength={20}
            className="bs-input flex-1 font-mono text-base tracking-wider !py-3"
          />
          <button
            type="button"
            onClick={() => setValue(SAMPLE_GSTIN)}
            className="bs-btn-secondary shrink-0"
          >
            Try valid sample
          </button>
        </div>

        {result && (
          <div
            className={`mt-5 rounded-2xl border p-4 sm:p-5 ${
              result.valid
                ? 'border-brand-200 bg-tint-mint'
                : 'border-rose-200 bg-tint-coral'
            }`}
          >
            <div className="flex items-start gap-3">
              {result.valid ? (
                <CheckCircle2 className="h-5 w-5 text-brand-700 mt-0.5 shrink-0" />
              ) : (
                <AlertTriangle className="h-5 w-5 text-pop-coral mt-0.5 shrink-0" />
              )}
              <div className="min-w-0 flex-1">
                <p
                  className={`font-display text-sm font-extrabold ${
                    result.valid ? 'text-brand-900' : 'text-rose-900'
                  }`}
                >
                  {result.valid ? 'Valid GSTIN Structure & Checksum' : 'GSTIN Verification Failed'}
                </p>
                {result.issues.length > 0 && (
                  <ul className="mt-1.5 list-disc pl-4 text-xs text-rose-800 space-y-1">
                    {result.issues.map((issue) => (
                      <li key={issue}>{issue}</li>
                    ))}
                  </ul>
                )}

                <dl className="mt-4 grid grid-cols-2 gap-2.5 text-xs sm:grid-cols-4">
                  <div className="rounded-xl bg-white p-3 border border-line/70">
                    <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-subtle">
                      State
                    </dt>
                    <dd className="mt-0.5 font-bold text-ink">{result.stateName ?? 'Unknown'}</dd>
                  </div>
                  <div className="rounded-xl bg-white p-3 border border-line/70">
                    <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-subtle">
                      Code
                    </dt>
                    <dd className="mt-0.5 font-mono font-bold text-ink tabular-nums">
                      {result.stateCode ?? '—'}
                    </dd>
                  </div>
                  <div className="rounded-xl bg-white p-3 border border-line/70">
                    <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-subtle">
                      Embedded PAN
                    </dt>
                    <dd className="mt-0.5 font-mono font-bold text-ink">{result.pan ?? '—'}</dd>
                  </div>
                  <div className="rounded-xl bg-white p-3 border border-line/70">
                    <dt className="text-[10px] font-bold uppercase tracking-wider text-ink-subtle">
                      Entity
                    </dt>
                    <dd className="mt-0.5 font-bold text-ink">{result.entityType ?? '—'}</dd>
                  </div>
                </dl>
              </div>
            </div>
          </div>
        )}
      </div>

      <div className="bento-card-dark p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <p className="font-display text-sm font-extrabold text-white">
            Checksum validity confirms format, not active filing status.
          </p>
          <p className="text-xs text-white/65 mt-0.5">
            Save invoices inside BillSafe to run automatic claim-readiness checks on every bill.
          </p>
        </div>
        <Link
          to="/auth"
          className="inline-flex items-center justify-center rounded-2xl bg-mint px-4 py-2.5 text-xs font-extrabold text-ink hover:bg-mint-soft transition-colors whitespace-nowrap"
        >
          Track Bills Free
        </Link>
      </div>
    </div>
  );
}
