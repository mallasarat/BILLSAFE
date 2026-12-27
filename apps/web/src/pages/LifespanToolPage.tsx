import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Calculator } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  type AssetCategory,
  evaluateRepairVsReplace,
  formatInr,
  rupeesToPaise,
} from '@billsafe/core';
import { AnimatedNumber } from '../components/ui/AnimatedNumber';
import { ScaleBar } from '../components/ui/MotionPrimitives';

export function LifespanToolPage() {
  const [category, setCategory] = useState<AssetCategory>('ac');
  const [replacementPrice, setReplacementPrice] = useState('42000');
  const [repairQuote, setRepairQuote] = useState('12500');
  const [ageMonths, setAgeMonths] = useState('48');
  const [underWarranty, setUnderWarranty] = useState(false);
  const [repeatFailure, setRepeatFailure] = useState(false);

  const benchmark = ASSET_BENCHMARKS[category];
  const result = useMemo(
    () =>
      evaluateRepairVsReplace({
        replacementPricePaise: rupeesToPaise(replacementPrice),
        repairQuotePaise: rupeesToPaise(repairQuote),
        ageMonths: Number(ageMonths) || 0,
        expectedLifespanMonths: benchmark.expectedLifespanMonths,
        underWarranty,
        repeatFailure,
      }),
    [replacementPrice, repairQuote, ageMonths, benchmark.expectedLifespanMonths, underWarranty, repeatFailure]
  );

  const dailyCostAtLifespan =
    rupeesToPaise(replacementPrice) / Math.max(1, Math.round(benchmark.expectedLifespanMonths * 30.4375)) / 100;

  const badgeTone =
    result.verdict === 'repair'
      ? 'bg-tint-mint border-brand-200 text-brand-950'
      : result.verdict === 'borderline'
      ? 'bg-tint-cream border-amber-300/80 text-amber-950'
      : 'bg-vermilion-soft border-vermilion-border text-ink';

  const barColor =
    result.verdict === 'repair'
      ? 'bg-brand-600'
      : result.verdict === 'borderline'
      ? 'bg-pop-butter'
      : 'bg-pop-coral';

  return (
    <div className="mx-auto max-w-4xl px-4 py-10 sm:py-14 sm:px-6 space-y-6">
      <div>
        <div className="inline-flex items-center gap-1.5 rounded-full border border-pop-orange/30 bg-tint-cream px-3 py-1 text-xs font-bold text-pop-orange">
          <Calculator className="h-3.5 w-3.5" /> Free Household Decision Tool
        </div>
        <h1 className="mt-3 font-display text-3xl sm:text-4xl font-extrabold tracking-tight text-ink">
          Repair vs. Replace &amp; Cost-Per-Day
        </h1>
        <p className="mt-2 text-sm text-ink-muted">
          Built for expensive Indian household hardware — ACs, laptops, smart TVs, RO purifiers, batteries &amp; appliances.
        </p>
      </div>

      <div className="grid gap-5 lg:grid-cols-12">
        <div className="lg:col-span-7 bento-card p-5 sm:p-6 space-y-4">
          <div>
            <label className="block text-xs font-bold text-ink mb-1.5">Asset Category</label>
            <select
              value={category}
              onChange={(e) => setCategory(e.target.value as AssetCategory)}
              className="bs-input"
            >
              {Object.values(ASSET_BENCHMARKS).map((b) => (
                <option key={b.category} value={b.category}>
                  {b.label} (expected ~{b.expectedLifespanMonths} mo)
                </option>
              ))}
            </select>
          </div>

          <div className="grid gap-3.5 sm:grid-cols-2">
            <div>
              <label className="block text-xs font-bold text-ink mb-1.5">Replacement Price (₹)</label>
              <input
                type="number"
                min={0}
                value={replacementPrice}
                onChange={(e) => setReplacementPrice(e.target.value)}
                className="bs-input tabular-nums"
              />
            </div>
            <div>
              <label className="block text-xs font-bold text-ink mb-1.5">Repair Quote (₹)</label>
              <input
                type="number"
                min={0}
                value={repairQuote}
                onChange={(e) => setRepairQuote(e.target.value)}
                className="bs-input tabular-nums"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-bold text-ink">
              Current Age:{' '}
              <span className="tabular-nums text-brand-700">{ageMonths} months</span>{' '}
              <span className="text-ink-subtle font-medium">(typical: {benchmark.expectedLifespanMonths} mo)</span>
            </label>
            <input
              type="range"
              min={1}
              max={benchmark.expectedLifespanMonths + 36}
              value={ageMonths}
              onChange={(e) => setAgeMonths(e.target.value)}
              className="mt-2.5 w-full accent-brand-600"
            />
          </div>

          <div className="flex flex-col sm:flex-row gap-2.5 pt-1">
            <label className="flex items-center gap-2 rounded-2xl border border-line bg-canvas/60 px-3.5 py-2.5 text-xs font-semibold text-ink cursor-pointer">
              <input
                type="checkbox"
                checked={underWarranty}
                onChange={(e) => setUnderWarranty(e.target.checked)}
                className="accent-brand-700"
              />
              Still under warranty
            </label>
            <label className="flex items-center gap-2 rounded-2xl border border-line bg-canvas/60 px-3.5 py-2.5 text-xs font-semibold text-ink cursor-pointer">
              <input
                type="checkbox"
                checked={repeatFailure}
                onChange={(e) => setRepeatFailure(e.target.checked)}
                className="accent-brand-700"
              />
              Repeat failure in last 12 mo
            </label>
          </div>
        </div>

        <div className="lg:col-span-5 space-y-4">
          <div className={`rounded-[6px] border p-5 sm:p-6 ${badgeTone}`}>
            <div className="text-[10px] font-bold uppercase tracking-widest opacity-75">
              Recommendation Score
            </div>
            <div className="mt-1 flex items-baseline gap-2">
              <AnimatedNumber
                value={result.score}
                className="font-display text-4xl font-extrabold"
              />
              <span className="text-xs font-semibold opacity-75">/ 100 (higher = repair)</span>
            </div>
            <div className="mt-3">
              <ScaleBar percent={result.score} colorClass={barColor} trackClass="bg-white/60" heightClass="h-2" />
            </div>
            <p className="mt-3 font-display text-base font-extrabold">{result.headline}</p>
            <ul className="mt-2.5 space-y-1.5 text-xs leading-relaxed list-disc pl-4">
              {result.reasons.map((r) => (
                <li key={r}>{r}</li>
              ))}
            </ul>
          </div>

          <div className="bento-card p-5 space-y-2.5 text-xs sm:text-sm">
            <div className="flex justify-between">
              <span className="text-ink-muted">Repair / Replacement ratio</span>
              <span className="font-bold tabular-nums text-ink">{result.repairRatioPercent}%</span>
            </div>
            <div className="flex justify-between">
              <span className="text-ink-muted">New item Cost-Per-Day</span>
              <span className="font-bold tabular-nums text-brand-700">
                {formatInr(dailyCostAtLifespan, 1)}/day
              </span>
            </div>
            <div className="flex justify-between">
              <span className="text-ink-muted">Typical maintenance</span>
              <span className="font-bold tabular-nums text-ink">
                {benchmark.annualMaintenanceHintPaise > 0
                  ? `${formatInr(benchmark.annualMaintenanceHintPaise / 100)}/yr`
                  : 'Minimal'}
              </span>
            </div>
            <p className="pt-2.5 border-t border-line text-xs text-ink-muted leading-relaxed">
              {benchmark.resaleNote}
            </p>
          </div>

          <Link to="/auth" className="bs-btn-dark w-full !py-3 !rounded-2xl">
            Track All Assets Automatically <ArrowRight className="h-4 w-4 text-mint" />
          </Link>
        </div>
      </div>
    </div>
  );
}
