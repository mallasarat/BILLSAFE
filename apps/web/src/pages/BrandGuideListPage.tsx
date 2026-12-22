import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowUpRight, Search, ShieldCheck } from 'lucide-react';
import { BRAND_GUIDES } from '@billsafe/core';
import { StaggerItem } from '../components/ui/MotionPrimitives';

export function BrandGuideListPage() {
  const [query, setQuery] = useState('');
  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return BRAND_GUIDES;
    return BRAND_GUIDES.filter(
      (b) =>
        b.brand.toLowerCase().includes(q) ||
        b.categories.some((c) => c.toLowerCase().includes(q))
    );
  }, [query]);

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:py-14 sm:px-6 space-y-6">
      <div>
        <div className="inline-flex items-center gap-1.5 rounded-full border border-brand-200 bg-tint-mint px-3 py-1 text-xs font-bold text-brand-800">
          <ShieldCheck className="h-3.5 w-3.5 text-brand-600" /> {BRAND_GUIDES.length} Verified Indian Brands
        </div>
        <h1 className="mt-3 font-display text-3xl sm:text-4xl font-extrabold tracking-tight text-ink">
          Brand Warranty &amp; Escalation Guides
        </h1>
        <p className="mt-2 max-w-2xl text-sm text-ink-muted">
          Direct support numbers, Grievance Officer contacts, Day-300 extended warranty cutoffs, and common claim traps.
        </p>
      </div>

      <div className="relative max-w-md">
        <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-ink-subtle" />
        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Search brand or category (e.g., LG, AC, laptop)…"
          className="bs-input !pl-10 !py-3 !rounded-2xl"
        />
      </div>

      <div className="grid gap-3.5 sm:grid-cols-2 lg:grid-cols-3">
        {filtered.map((b, idx) => (
          <StaggerItem key={b.slug} index={idx}>
            <Link
              to={`/guides/warranties/${b.slug}`}
              className="group bento-card bento-interactive flex flex-col h-full p-5"
            >
              <div className="flex items-start justify-between gap-2">
                <h2 className="font-display text-lg font-extrabold text-ink group-hover:text-brand-700 transition-colors">
                  {b.brand}
                </h2>
                <ArrowUpRight className="h-4 w-4 text-ink-subtle shrink-0 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-brand-600" />
              </div>
              <p className="mt-1 text-xs font-semibold text-brand-700">{b.categories.join(' · ')}</p>
              <p className="mt-2.5 text-xs text-ink-muted leading-relaxed line-clamp-2 flex-1">
                {b.standardWarranty}
              </p>
              <div className="mt-4 pt-3 border-t border-line/80 flex items-center justify-between text-[11px] font-semibold">
                <span className="text-ink">Escalation ladder</span>
                <span className="text-ink-subtle tabular-nums">Verified {b.lastVerified}</span>
              </div>
            </Link>
          </StaggerItem>
        ))}
      </div>
    </div>
  );
}
