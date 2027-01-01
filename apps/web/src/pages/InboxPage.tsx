import { useMemo } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, FileWarning, Inbox, Plus, RefreshCw } from 'lucide-react';
import { assessClaimReadiness, formatDisplayDate, formatInrFromPaise } from '@billsafe/core';
import { useBillSafe } from '../lib/store';

export function InboxPage() {
  const [params] = useSearchParams();
  const { assets, attachments, syncState, pendingOutboxCount, pendingAttachmentCount, retrySync, mode } =
    useBillSafe();
  const savedId = params.get('saved');
  const savedAsset = assets.find(a => a.id === savedId);
  const totalPending = pendingOutboxCount + pendingAttachmentCount;

  const grouped = useMemo(() => {
    const dupCounts = new Map<string, number>();
    for (const a of assets) {
      if (a.duplicate_key) {
        dupCounts.set(a.duplicate_key, (dupCounts.get(a.duplicate_key) ?? 0) + 1);
      }
    }

    const needsReview: typeof assets = [];
    const missingFile: typeof assets = [];
    const duplicates: typeof assets = [];
    const ready: typeof assets = [];

    for (const a of assets) {
      const hasAtt = attachments.some((att) => att.asset_id === a.id);
      const isDup = Boolean(a.duplicate_key && (dupCounts.get(a.duplicate_key) ?? 0) > 1);
      const report = assessClaimReadiness({
        sellerName: a.seller_name,
        invoiceNumber: a.invoice_number,
        purchaseDate: a.purchase_date,
        amountPaise: a.amount_paise,
        gstin: a.gstin,
        serialNumber: a.serial_number,
        hasAttachment: hasAtt,
      });

      if (isDup) {
        duplicates.push(a);
      } else if (!hasAtt) {
        missingFile.push(a);
      } else if (report.status !== 'ready' || !a.purchase_date || a.amount_paise <= 0) {
        needsReview.push(a);
      } else {
        ready.push(a);
      }
    }

    return { needsReview, missingFile, duplicates, ready };
  }, [assets, attachments]);

  return (
    <div className="space-y-8">
      <section className="bs-page-heading flex flex-col sm:flex-row sm:items-end justify-between gap-4 border-b border-ink pb-5">
        <div>
          <p className="bs-eyebrow">Review Queue</p>
          <h1 className="mt-1.5 font-display text-3xl font-bold tracking-[-0.03em] text-ink">
            Inbox
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Quick-saved receipts, missing proof, and records awaiting details.
          </p>
        </div>
        <Link to="/app/add" className="bs-btn-accent shrink-0">
          <Plus className="h-4 w-4" strokeWidth={2.2} /> Add bill
        </Link>
      </section>

      {savedAsset && (
        <div
          role="status"
          className="rounded-[14px] border border-status-ok-border bg-status-ok-bg px-4 py-3 text-sm text-ink flex flex-wrap items-center justify-between gap-3"
        >
          <div>
            <strong>Saved on this device.</strong> Original file is stored privately offline. Review details anytime below.
          </div>
          <Link to={`/app/assets/${encodeURIComponent(savedAsset.id)}`} className="text-xs font-semibold underline underline-offset-4">
            Open invoice →
          </Link>
        </div>
      )}

      {mode === 'supabase' && (totalPending > 0 || syncState === 'error') && (
        <section className="rounded-[6px] border border-status-warn-border bg-status-warn-bg p-4 flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-status-warn-text">
            <strong>
              {syncState === 'error'
                ? 'Backup needs attention.'
                : `${totalPending} item${totalPending === 1 ? '' : 's'} waiting for internet.`}
            </strong>{' '}
            Local review stays available even while offline.
          </div>
          <button type="button" onClick={() => void retrySync()} className="bs-btn-secondary !min-h-[36px] !py-1.5 !px-3 !text-xs">
            <RefreshCw className="h-3.5 w-3.5" /> Retry backup
          </button>
        </section>
      )}

      {assets.length === 0 ? (
        <div className="rounded-[6px] border border-dashed border-line-strong bg-surface p-10 text-center space-y-2">
          <Inbox className="mx-auto h-7 w-7 text-ink-muted" strokeWidth={1.5} />
          <p className="font-display text-base font-semibold text-ink">Inbox is clear</p>
          <p className="text-xs text-ink-muted max-w-sm mx-auto">
            Use Quick Save at the shop counter to drop a receipt photo or PDF in seconds, then confirm details here later.
          </p>
        </div>
      ) : (
        <div className="space-y-6">
          {grouped.duplicates.length > 0 && (
            <InboxSection
              title="Possible duplicate"
              icon={<AlertTriangle className="h-4 w-4 text-status-warn-text" />}
              items={grouped.duplicates}
              badgeLabel="Check duplicate"
              badgeClass="bg-status-warn-bg text-status-warn-text border-status-warn-border"
            />
          )}

          {grouped.needsReview.length > 0 && (
            <InboxSection
              title="Needs review"
              icon={<Inbox className="h-4 w-4 text-vermilion-text" />}
              items={grouped.needsReview}
              badgeLabel="Confirm details"
              badgeClass="bg-status-warn-bg text-status-warn-text border-status-warn-border"
            />
          )}

          {grouped.missingFile.length > 0 && (
            <InboxSection
              title="Missing invoice file"
              icon={<FileWarning className="h-4 w-4 text-status-error-text" />}
              items={grouped.missingFile}
              badgeLabel="No file"
              badgeClass="bg-status-error-bg text-status-error-text border-status-error-border"
            />
          )}

          <InboxSection
            title="Ready"
            icon={<CheckCircle2 className="h-4 w-4 text-ink" />}
            items={grouped.ready}
            badgeLabel="Proof ready"
            badgeClass="bg-status-ok-bg text-status-ok-text border-status-ok-border"
          />
        </div>
      )}
    </div>
  );
}

function InboxSection({
  title,
  icon,
  items,
  badgeLabel,
  badgeClass,
}: {
  title: string;
  icon: React.ReactNode;
  items: Array<{
    id: string;
    name: string;
    seller_name: string | null;
    purchase_date: string | null;
    amount_paise: number;
  }>;
  badgeLabel: string;
  badgeClass: string;
}) {
  return (
    <section>
      <div className="flex items-center justify-between pb-2.5 border-b border-ink">
        <h2 className="bs-eyebrow inline-flex items-center gap-2">
          {icon} {title}
        </h2>
        <span className="font-mono text-xs text-ink-muted tabular-nums">{items.length}</span>
      </div>
      {items.length === 0 ? (
        <p className="py-4 px-4 border border-t-0 border-line bg-surface rounded-b-[6px] text-xs text-ink-muted">
          Nothing in this group.
        </p>
      ) : (
        <ul className="divide-y divide-line border border-t-0 border-line bg-surface rounded-b-[6px]">
          {items.map((a) => (
            <li key={a.id}>
              <Link
                to={`/app/assets/${a.id}`}
                className="flex flex-wrap items-center justify-between gap-3 px-4 py-3.5 hover:bg-surface-subtle transition-colors"
              >
                <div className="min-w-0">
                  <p className="text-sm font-semibold text-ink truncate">{a.name}</p>
                  <p className="mt-0.5 text-xs text-ink-muted tabular-nums">
                    {a.seller_name ?? 'Seller not set'} ·{' '}
                    {a.purchase_date ? formatDisplayDate(a.purchase_date) : 'Date unknown'} ·{' '}
                    {a.amount_paise > 0 ? formatInrFromPaise(a.amount_paise) : 'Amount unknown'}
                  </p>
                </div>
                <span
                  className={`inline-flex items-center rounded-[3px] border px-2 py-0.5 text-[10px] font-semibold uppercase tracking-[0.06em] whitespace-nowrap ${badgeClass}`}
                >
                  {badgeLabel}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

