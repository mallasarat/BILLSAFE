import type { WarrantyStatus } from '@billsafe/core';

export function WarrantyBadge({ status, label }: { status: WarrantyStatus; label: string }) {
  const styles: Record<WarrantyStatus, string> = {
    covered: 'bg-tint-mint text-brand-800 border-brand-200',
    expiring_soon: 'bg-tint-cream text-amber-950 border-pop-orange/40',
    expired: 'bg-tint-coral text-rose-900 border-pop-coral/35',
    unknown: 'bg-canvas text-ink-muted border-line',
  };
  const dots: Record<WarrantyStatus, string> = {
    covered: 'bg-brand-500',
    expiring_soon: 'bg-pop-orange',
    expired: 'bg-pop-coral',
    unknown: 'bg-ink-subtle',
  };
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-bold whitespace-nowrap ${styles[status]}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${dots[status]}`} aria-hidden="true" />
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
    ready: 'bg-tint-lime text-ink border-ink/20',
    review: 'bg-tint-cream text-amber-950 border-amber-300',
    at_risk: 'bg-tint-coral text-rose-900 border-pop-coral/35',
  };
  const label = status === 'ready' ? 'Claim-ready' : status === 'review' ? 'Review bill' : 'At risk';
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-bold tabular-nums ${styles[status]}`}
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
