import type { WarrantyStatus } from '@billsafe/core';

export function WarrantyBadge({ status, label }: { status: WarrantyStatus; label: string }) {
  const styles: Record<WarrantyStatus, string> = {
    covered: 'bg-status-ok-bg text-status-ok-text border-status-ok-border',
    expiring_soon: 'bg-status-warn-bg text-status-warn-text border-status-warn-border',
    expired: 'bg-status-error-bg text-status-error-text border-status-error-border',
    unknown: 'bg-surface-muted text-ink-muted border-control-border',
  };
  return (
    <span
      className={`inline-flex items-center rounded-md border px-2 py-0.5 text-[11px] font-bold whitespace-nowrap tabular-nums ${styles[status]}`}
    >
      {label}
    </span>
  );
}

export function ReadinessBadge({
  status,
  score,
}: {
  status: 'ready' | 'review' | 'at_risk';
  score: number;
}) {
  const styles = {
    ready: 'bg-status-ok-bg text-status-ok-text border-status-ok-border',
    review: 'bg-status-warn-bg text-status-warn-text border-status-warn-border',
    at_risk: 'bg-status-error-bg text-status-error-text border-status-error-border',
  };
  const label = status === 'ready' ? 'Claim-ready' : status === 'review' ? 'Check bill' : 'Incomplete';
  return (
    <span
      className={`inline-flex items-center rounded-md border px-2 py-0.5 text-[11px] font-bold tabular-nums whitespace-nowrap ${styles[status]}`}
    >
      {label} · {score}%
    </span>
  );
}

export function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
