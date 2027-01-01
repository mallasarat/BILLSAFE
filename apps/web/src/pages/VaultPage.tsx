import { useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ArrowUpDown, LayoutGrid, List, PackageOpen, Plus, Search, X } from 'lucide-react';
import {
  ASSET_BENCHMARKS,
  assessClaimReadiness,
  calculateAssetHealth,
  formatDisplayDate,
  formatInrFromPaise,
  getTodayIso,
  getWarrantySummary,
} from '@billsafe/core';
import { useBillSafe } from '../lib/store';
import { ReadinessBadge, WarrantyBadge } from '../components/Badges';
import { CategoryIcon } from '../components/CategoryIcon';
import { SlidingPillGroup } from '../components/ui/MotionPrimitives';

type FilterChip = 'all' | 'covered' | 'expiring' | 'expired' | 'needs_review' | 'missing_file';
type SortKey = 'date_desc' | 'date_asc' | 'amount_desc' | 'name_asc';

const VALID_FILTERS = new Set<FilterChip>([
  'all',
  'covered',
  'expiring',
  'expired',
  'needs_review',
  'missing_file',
]);

export function VaultPage() {
  const { assets, attachments, profile } = useBillSafe();
  const [searchParams, setSearchParams] = useSearchParams();
  const rawFilter = searchParams.get('filter') as FilterChip | null;
  const filter: FilterChip = rawFilter && VALID_FILTERS.has(rawFilter) ? rawFilter : 'all';
  const setFilter = (next: FilterChip) => {
    const params = new URLSearchParams(searchParams);
    if (next === 'all') {
      params.delete('filter');
    } else {
      params.set('filter', next);
    }
    setSearchParams(params, { replace: true });
  };
  const query = searchParams.get('q') ?? '';
  const setQuery = (next: string) => {
    const params = new URLSearchParams(searchParams);
    if (next) params.set('q', next);
    else params.delete('q');
    setSearchParams(params, { replace: true });
  };
  const [sortBy, setSortBy] = useState<SortKey>('date_desc');
  const [viewMode, setViewMode] = useState<'list' | 'grid'>('list');
  const [categoryFilter, setCategoryFilter] = useState<string>('all');
  const [brandFilter, setBrandFilter] = useState<string>('all');
  const hasFilters = Boolean(query || filter !== 'all' || categoryFilter !== 'all' || brandFilter !== 'all');
  const today = getTodayIso(new Date(), profile?.timezone);

  const availableCategories = useMemo(
    () => Array.from(new Set(assets.map((a) => a.category))).sort(),
    [assets]
  );
  const availableBrands = useMemo(
    () =>
      Array.from(
        new Set(assets.map((a) => a.brand?.trim()).filter((b): b is string => Boolean(b)))
      ).sort((a, b) => a.localeCompare(b)),
    [assets]
  );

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
        return { asset, ws, health, readiness, hasAttachment };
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
      missing_file: enriched.filter((e) => !e.hasAttachment).length,
    }),
    [enriched]
  );

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = enriched.filter(({ asset, ws, readiness, hasAttachment }) => {
      if (filter === 'covered' && ws.status !== 'covered') return false;
      if (filter === 'expiring' && ws.status !== 'expiring_soon') return false;
      if (filter === 'expired' && ws.status !== 'expired') return false;
      if (filter === 'needs_review' && readiness.status === 'ready') return false;
      if (filter === 'missing_file' && hasAttachment) return false;
      if (categoryFilter !== 'all' && asset.category !== categoryFilter) return false;
      if (brandFilter !== 'all' && (asset.brand ?? '').trim() !== brandFilter) return false;

      if (!q) return true;
      const categoryLabel = ASSET_BENCHMARKS[asset.category]?.label?.toLowerCase() ?? '';
      return (
        asset.name.toLowerCase().includes(q) ||
        (asset.brand ?? '').toLowerCase().includes(q) ||
        (asset.seller_name ?? '').toLowerCase().includes(q) ||
        (asset.invoice_number ?? '').toLowerCase().includes(q) ||
        (asset.serial_number ?? '').toLowerCase().includes(q) ||
        (asset.notes ?? '').toLowerCase().includes(q) ||
        categoryLabel.includes(q)
      );
    });

    return [...list].sort((a, b) => {
      if (sortBy === 'date_asc') {
        return (a.asset.purchase_date ?? '').localeCompare(b.asset.purchase_date ?? '');
      }
      if (sortBy === 'amount_desc') {
        return b.asset.amount_paise - a.asset.amount_paise;
      }
      if (sortBy === 'name_asc') {
        return a.asset.name.localeCompare(b.asset.name);
      }
      return (b.asset.purchase_date ?? '').localeCompare(a.asset.purchase_date ?? '');
    });
  }, [enriched, query, filter, sortBy, categoryFilter, brandFilter]);

  const filterItems: ReadonlyArray<{ value: FilterChip; label: string; count: number }> = [
    { value: 'all', label: 'All', count: counts.all },
    { value: 'covered', label: 'Covered', count: counts.covered },
    { value: 'expiring', label: '≤30d', count: counts.expiring },
    { value: 'expired', label: 'Expired', count: counts.expired },
    { value: 'needs_review', label: 'Review', count: counts.needs_review },
    { value: 'missing_file', label: 'No file', count: counts.missing_file },
  ];

  return (
    <div className="space-y-6">
      <div className="bs-page-heading flex flex-col sm:flex-row sm:items-end justify-between gap-4 border-b border-ink pb-5">
        <div>
          <p className="bs-eyebrow tabular-nums">{assets.length} archived</p>
          <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
            Bill vault
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Search across product, brand, seller, invoice number, and serial.
          </p>
        </div>
        <Link to="/app/add" className="bs-btn-accent shrink-0">
          <Plus className="h-4 w-4" strokeWidth={2.2} /> Add bill
        </Link>
      </div>

      {/* Search, Sort & Segmented Filter Bar */}
      <div className="space-y-3">
        <div className="flex flex-col sm:flex-row gap-3">
          <div className="relative flex-1">
            <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-ink-subtle" />
            <input
              type="search"
              aria-label="Search bills"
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
          <label className="relative inline-flex items-center shrink-0">
            <ArrowUpDown className="pointer-events-none absolute left-3 h-3.5 w-3.5 text-ink-muted" />
            <span className="sr-only">Sort bills</span>
            <select
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value as SortKey)}
              className="bs-input !pl-9 !pr-8 !text-xs font-semibold sm:w-44"
            >
              <option value="date_desc">Newest first</option>
              <option value="date_asc">Oldest first</option>
              <option value="amount_desc">Highest amount</option>
              <option value="name_asc">Name (A–Z)</option>
            </select>
          </label>
          <div className="hidden md:inline-flex rounded-[4px] border border-control-border bg-surface p-0.5 shrink-0" role="group" aria-label="View layout">
            <button
              type="button"
              onClick={() => setViewMode('list')}
              aria-pressed={viewMode === 'list'}
              className={`px-2.5 py-1.5 rounded-[2px] ${viewMode === 'list' ? 'bg-ink text-canvas' : 'text-ink-muted hover:text-ink'}`}
              aria-label="List view"
            >
              <List className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={() => setViewMode('grid')}
              aria-pressed={viewMode === 'grid'}
              className={`px-2.5 py-1.5 rounded-[2px] ${viewMode === 'grid' ? 'bg-ink text-canvas' : 'text-ink-muted hover:text-ink'}`}
              aria-label="Grid view"
            >
              <LayoutGrid className="h-4 w-4" />
            </button>
          </div>
        </div>

        {(availableCategories.length > 1 || availableBrands.length > 1) && (
          <div className="flex flex-wrap gap-2">
            {availableCategories.length > 1 && (
              <select
                aria-label="Filter by category"
                value={categoryFilter}
                onChange={(e) => setCategoryFilter(e.target.value)}
                className="bs-input !py-1.5 !min-h-[38px] !text-xs font-semibold w-auto"
              >
                <option value="all">All categories</option>
                {availableCategories.map((cat) => (
                  <option key={cat} value={cat}>
                    {ASSET_BENCHMARKS[cat]?.label ?? cat}
                  </option>
                ))}
              </select>
            )}
            {availableBrands.length > 1 && (
              <select
                aria-label="Filter by brand"
                value={brandFilter}
                onChange={(e) => setBrandFilter(e.target.value)}
                className="bs-input !py-1.5 !min-h-[38px] !text-xs font-semibold w-auto"
              >
                <option value="all">All brands</option>
                {availableBrands.map((b) => (
                  <option key={b} value={b}>
                    {b}
                  </option>
                ))}
              </select>
            )}
          </div>
        )}

        <div className="overflow-x-auto no-scrollbar">
          <SlidingPillGroup
            items={filterItems}
            value={filter}
            onChange={setFilter}
            ariaLabel="Filter assets by warranty status"
          />
        </div>
      </div>
      <p className="text-sm text-ink-muted" aria-live="polite">{filtered.length} of {assets.length} purchases</p>

      {filtered.length === 0 ? (
        <div className="rounded-[6px] border border-dashed border-line-strong bg-surface p-10 text-center">
          <PackageOpen className="mx-auto h-7 w-7 text-ink-muted" strokeWidth={1.5} />
          <p className="mt-3 font-display text-base font-semibold text-ink">No matching bills</p>
          <p className="mt-1 text-xs text-ink-muted">
            {hasFilters
              ? 'Try clearing your search or switching filters.'
              : 'Upload your first invoice to start tracking warranties.'}
          </p>
          <div className="mt-5 flex justify-center gap-2">
            {hasFilters && (
              <button
                type="button"
                onClick={() => {
                  setSearchParams({}, { replace: true });
                  setCategoryFilter('all');
                  setBrandFilter('all');
                }}
                className="bs-btn-secondary !text-xs !py-2"
              >
                Reset filters
              </button>
            )}
            <Link to="/app/add" className="bs-btn-accent !text-xs !py-2">
              <Plus className="h-3.5 w-3.5" /> Add bill
            </Link>
          </div>
        </div>
      ) : (
        <>
          {/* Desktop Swiss Data Table OR Grid Cards */}
          {viewMode === 'grid' ? (
            <div className="hidden md:grid gap-4 md:grid-cols-2 lg:grid-cols-3">
              {filtered.map(({ asset, ws, hasAttachment }) => (
                <Link
                  key={asset.id}
                  to={`/app/assets/${asset.id}`}
                  className="bento-card bento-interactive p-5 flex flex-col justify-between gap-4"
                >
                  <div className="flex items-start gap-3 min-w-0">
                    <CategoryIcon category={asset.category} size="sm" />
                    <div className="min-w-0">
                      <h2 className="font-display text-sm font-bold text-ink truncate">
                        {asset.name}
                      </h2>
                      <p className="text-xs text-ink-muted truncate">
                        {asset.brand ?? asset.seller_name ?? 'Unknown seller'}
                      </p>
                    </div>
                  </div>
                  <div className="space-y-2 border-t border-line pt-3">
                    <div className="flex items-baseline justify-between gap-2">
                      <span className="font-display text-base font-bold text-ink tabular-nums">
                        {asset.amount_paise > 0 ? formatInrFromPaise(asset.amount_paise) : 'Amount unknown'}
                      </span>
                      <span className="font-mono text-[11px] text-ink-muted">
                        {hasAttachment ? 'File linked' : 'No file'}
                      </span>
                    </div>
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <WarrantyBadge status={ws.status} label={ws.label} />
                      <span className="font-mono text-[11px] text-ink-muted tabular-nums">
                        {asset.warranty_expires_on ? formatDisplayDate(asset.warranty_expires_on) : 'No end date'}
                      </span>
                    </div>
                  </div>
                </Link>
              ))}
            </div>
          ) : (
            <div className="hidden md:block rounded-[16px] border border-line bg-surface overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-ink bg-surface-subtle">
                  <th className="py-3 pl-5 pr-3 bs-eyebrow whitespace-nowrap">Date</th>
                  <th className="py-3 px-3 bs-eyebrow">Item</th>
                  <th className="py-3 px-3 bs-eyebrow">Category</th>
                  <th className="py-3 px-3 bs-eyebrow text-right whitespace-nowrap">Amount</th>
                  <th className="py-3 px-3 bs-eyebrow whitespace-nowrap">Warranty</th>
                  <th className="py-3 pl-3 pr-5 bs-eyebrow text-right whitespace-nowrap">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line">
                {filtered.map(({ asset, ws, readiness }) => (
                  <tr
                    key={asset.id}
                    className="group hover:bg-surface-subtle transition-colors"
                  >
                    <td className="py-4 pl-5 pr-3 font-mono text-xs text-ink-muted tabular-nums whitespace-nowrap align-middle">
                      {asset.purchase_date ? formatDisplayDate(asset.purchase_date) : '—'}
                    </td>
                    <td className="py-4 px-3 align-middle max-w-[280px]">
                      <Link
                        to={`/app/assets/${asset.id}`}
                        className="flex items-center gap-3 group-hover:underline underline-offset-4"
                      >
                        <CategoryIcon category={asset.category} size="sm" />
                        <div className="min-w-0">
                          <div className="font-display text-[14px] font-semibold text-ink truncate">
                            {asset.name}
                          </div>
                          <div className="text-[11.5px] text-ink-muted truncate">
                            {asset.seller_name ?? 'Unknown seller'}
                            {asset.invoice_number ? ` · #${asset.invoice_number}` : ''}
                          </div>
                        </div>
                      </Link>
                    </td>
                    <td className="py-4 px-3 text-xs text-ink-muted whitespace-nowrap align-middle">
                      {ASSET_BENCHMARKS[asset.category]?.label ?? asset.category}
                    </td>
                    <td className="py-4 px-3 text-right font-display text-[14px] font-semibold text-ink tabular-nums whitespace-nowrap align-middle">
                      {asset.amount_paise > 0 ? formatInrFromPaise(asset.amount_paise) : 'Not recorded'}
                    </td>
                    <td className="py-4 px-3 font-mono text-xs text-ink-muted tabular-nums whitespace-nowrap align-middle">
                      {asset.warranty_expires_on ? formatDisplayDate(asset.warranty_expires_on) : 'Not set'}
                    </td>
                    <td className="py-4 pl-3 pr-5 text-right whitespace-nowrap align-middle">
                      <div className="inline-flex items-center justify-end gap-2">
                        <WarrantyBadge status={ws.status} label={ws.label} />
                        {readiness.status !== 'ready' && (
                          <span className="h-1.5 w-1.5 rounded-full bg-status-warn-text" title="Needs review" />
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          )}

          {/* Mobile Editorial List Rows */}
          <div className="md:hidden bg-surface border border-line rounded-[6px] divide-y divide-line overflow-hidden">
            {filtered.map(({ asset, ws, health, readiness }) => (
              <Link
                key={asset.id}
                to={`/app/assets/${asset.id}`}
                className="block p-4 hover:bg-surface-subtle transition-colors"
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-start gap-3 min-w-0">
                    <CategoryIcon category={asset.category} size="sm" />
                    <div className="min-w-0">
                      <div className="font-display text-[14.5px] font-semibold text-ink truncate">
                        {asset.name}
                      </div>
                      <p className="mt-0.5 text-xs text-ink-muted truncate">
                        {asset.seller_name ?? 'Unknown seller'}
                        {asset.purchase_date ? ` · ${formatDisplayDate(asset.purchase_date)}` : ''}
                      </p>
                    </div>
                  </div>
                  <span className="font-display text-sm font-semibold text-ink tabular-nums shrink-0">
                    {asset.amount_paise > 0 ? formatInrFromPaise(asset.amount_paise) : 'Not recorded'}
                  </span>
                </div>
                <div className="mt-3 flex flex-wrap items-center justify-between gap-2 pl-12">
                  <WarrantyBadge status={ws.status} label={ws.label} />
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-[11px] text-ink-muted tabular-nums">
                      {formatInrFromPaise(health.costPerDayPaise)}/d
                    </span>
                    <ReadinessBadge status={readiness.status} score={readiness.score} />
                  </div>
                </div>
              </Link>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
