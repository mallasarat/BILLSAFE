import type { WarrantyStatus } from '@billsafe/core';

export function WarrantyBadge({ status, label }: { status: WarrantyStatus; label: string }) {
  const styles: Record<WarrantyStatus, { wrap: string; dot: string }> = {
    covered: {
      wrap: 'bg-status-ok-bg text-status-ok-text border-status-ok-border',
      dot: 'bg-ink',
    },
    expiring_soon: {
      wrap: 'bg-status-warn-bg text-status-warn-text border-status-warn-border',
      dot: 'bg-status-warn-text',
    },
    expired: {
      wrap: 'bg-status-error-bg text-status-error-text border-status-error-border',
      dot: 'bg-vermilion',
    },
    unknown: {
      wrap: 'bg-surface-muted text-ink-muted border-line',
      dot: 'bg-warm-grey',
    },
  };
  const s = styles[status];
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-[3px] border px-2 py-0.5 text-[10.5px] font-semibold uppercase tracking-[0.07em] whitespace-nowrap tabular-nums ${s.wrap}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full shrink-0 ${s.dot}`} aria-hidden="true" />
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
  const label = status === 'ready' ? 'Complete' : status === 'review' ? 'Review' : 'Incomplete';
  return (
    <span
      className={`inline-flex items-center rounded-[3px] border px-2 py-0.5 text-[10.5px] font-semibold uppercase tracking-[0.07em] tabular-nums whitespace-nowrap ${styles[status]}`}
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
