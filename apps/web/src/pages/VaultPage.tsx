import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { PackageOpen, Plus, Search, X } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  assessClaimReadiness,
  calculateAssetHealth,
  formatInrFromPaise,
  getTodayIso,
  getWarrantySummary,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { ReadinessBadge, WarrantyBadge } from '../components/Badges';
import { CategoryIcon } from '../components/CategoryIcon';
import { ScaleBar, SlidingPillGroup, StaggerItem } from '../components/ui/MotionPrimitives';

type FilterChip = 'all' | 'covered' | 'expiring' | 'expired' | 'needs_review';

export function VaultPage() {
  const { assets, attachments, profile } = useBillSafe();
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState<FilterChip>('all');
  const today = getTodayIso(new Date(), profile?.timezone);

  const enriched = useMemo(
    () =>
      assets.map((asset) => {
        const ws = getWarrantySummary(asset.purchase_date, asset.warranty_expires_on, today);
        const health = calculateAssetHealth({
          amountPaise: asset.amount_paise,
          purchaseDate: asset.purchase_date,
          expectedLifespanMonths: asset.expected_lifespan_months,
          todayIso: today,
        });
        const hasAttachment = attachments.some((att) => att.asset_id === asset.id);
        const readiness = assessClaimReadiness({
          sellerName: asset.seller_name,
          invoiceNumber: asset.invoice_number,
          purchaseDate: asset.purchase_date,
          amountPaise: asset.amount_paise,
          gstin: asset.gstin,
          serialNumber: asset.serial_number,
          hasAttachment,
        });
        return { asset, ws, health, readiness };
      }),
    [assets, attachments, today]
  );

  const counts = useMemo(
    () => ({
      all: enriched.length,
      covered: enriched.filter((e) => e.ws.status === 'covered').length,
      expiring: enriched.filter((e) => e.ws.status === 'expiring_soon').length,
      expired: enriched.filter((e) => e.ws.status === 'expired').length,
      needs_review: enriched.filter((e) => e.readiness.status !== 'ready').length,
    }),
    [enriched]
  );

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return enriched.filter(({ asset, ws, readiness }) => {
      if (filter === 'covered' && ws.status !== 'covered') return false;
      if (filter === 'expiring' && ws.status !== 'expiring_soon') return false;
      if (filter === 'expired' && ws.status !== 'expired') return false;
      if (filter === 'needs_review' && readiness.status === 'ready') return false;

      if (!q) return true;
      return (
        asset.name.toLowerCase().includes(q) ||
        (asset.brand ?? '').toLowerCase().includes(q) ||
        (asset.seller_name ?? '').toLowerCase().includes(q) ||
        (asset.invoice_number ?? '').toLowerCase().includes(q) ||
        (asset.serial_number ?? '').toLowerCase().includes(q)
      );
    });
  }, [enriched, query, filter]);

  const filterItems: ReadonlyArray<{ value: FilterChip; label: string; count: number }> = [
    { value: 'all', label: 'All', count: counts.all },
    { value: 'covered', label: 'Covered', count: counts.covered },
    { value: 'expiring', label: '≤30d', count: counts.expiring },
    { value: 'expired', label: 'Expired', count: counts.expired },
    { value: 'needs_review', label: 'Review', count: counts.needs_review },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 border-b border-ink pb-5">
        <div>
          <p className="bs-eyebrow tabular-nums">{assets.length} archived</p>
          <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
            Bill vault
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Search across product, brand, seller, invoice number, and serial.
          </p>
        </div>
        <Link to="/app/add" className="bs-btn-primary shrink-0">
          <Plus className="h-4 w-4" strokeWidth={2} /> Add bill
        </Link>
      </div>

      {/* Search & Segmented Filter Bar */}
      <div className="space-y-3">
        <div className="relative">
          <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-ink-subtle" />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search LG AC, MacBook, invoice #, serial…"
            className="bs-input !pl-10 !pr-9"
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              aria-label="Clear search"
              className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-ink-subtle hover:text-ink"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>

        <div className="overflow-x-auto no-scrollbar">
          <SlidingPillGroup
            items={filterItems}
            value={filter}
            onChange={setFilter}
            ariaLabel="Filter assets by warranty status"
          />
        </div>
      </div>

      {filtered.length === 0 ? (
        <div className="rounded-[6px] border border-dashed border-line-strong bg-surface p-10 text-center">
          <PackageOpen className="mx-auto h-7 w-7 text-ink-muted" strokeWidth={1.5} />
          <p className="mt-3 font-display text-base font-semibold text-ink">No matching bills</p>
          <p className="mt-1 text-xs text-ink-muted">
            {query || filter !== 'all'
              ? 'Try clearing your search or switching filters.'
              : 'Upload your first invoice to start tracking warranties.'}
          </p>
          <div className="mt-5 flex justify-center gap-2">
            {(query || filter !== 'all') && (
              <button
                type="button"
                onClick={() => {
                  setQuery('');
                  setFilter('all');
                }}
                className="bs-btn-secondary !text-xs !py-2"
              >
                Reset filters
              </button>
            )}
            <Link to="/app/add" className="bs-btn-primary !text-xs !py-2">
              <Plus className="h-3.5 w-3.5" /> Add bill
            </Link>
          </div>
        </div>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {filtered.map(({ asset, ws, health, readiness }, idx) => (
            <StaggerItem key={asset.id} index={idx}>
              <Link
                to={`/app/assets/${asset.id}`}
                className="group bento-card bento-interactive block p-5 h-full"
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-start gap-3 min-w-0">
                    <CategoryIcon category={asset.category} size="md" />
                    <div className="min-w-0">
                      <div className="font-mono text-[10px] font-medium uppercase tracking-[0.08em] text-ink-subtle truncate">
                        {ASSET_BENCHMARKS[asset.category]?.label ?? asset.category} · {asset.ingest_source}
                      </div>
                      <h2 className="mt-0.5 font-display text-[15.5px] font-semibold text-ink truncate group-hover:underline underline-offset-4">
                        {asset.name}
                      </h2>
                      <p className="mt-0.5 text-xs text-ink-muted truncate">
                        {asset.seller_name ?? 'Unknown seller'}
                        {asset.invoice_number ? ` · #${asset.invoice_number}` : ''}
                      </p>
                    </div>
                  </div>
                  <WarrantyBadge status={ws.status} label={ws.label} />
                </div>

                <div className="mt-4">
                  <ScaleBar
                    percent={health.lifespanUsedPercent}
                    heightClass="h-1"
                    delay={Math.min(idx * 0.03, 0.15)}
                    colorClass={
                      health.healthBand === 'past_expected'
                        ? 'bg-vermilion'
                        : health.healthBand === 'aging'
                          ? 'bg-status-warn-text'
                          : 'bg-ink'
                    }
                    trackClass="bg-surface-muted"
                  />
                </div>

                <div className="mt-3.5 flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-line">
                  <div className="flex items-center gap-4 text-xs tabular-nums">
                    <span>
                      <span className="text-ink-subtle">Paid </span>
                      <strong className="font-semibold text-ink">{formatInrFromPaise(asset.amount_paise)}</strong>
                    </span>
                    <span>
                      <span className="text-ink-subtle">Cost </span>
                      <strong className="font-semibold text-ink">
                        {formatInrFromPaise(health.costPerDayPaise)}/d
                      </strong>
                    </span>
                  </div>
                  <ReadinessBadge status={readiness.status} score={readiness.score} />
                </div>
              </Link>
            </StaggerItem>
          ))}
        </div>
      )}
    </div>
  );
}
