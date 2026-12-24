import type { WarrantyStatus } from '@billsafe/core';

export function WarrantyBadge({ status, label }: { status: WarrantyStatus; label: string }) {
  const styles: Record<WarrantyStatus, string> = {
    covered: 'bg-[#00DE94] text-[#061820] border-transparent',
    expiring_soon: 'bg-[#FFF2CC] text-[#8A4B00] border-[#E5C56D]',
    expired: 'bg-[#FCE8EA] text-[#9E1C28] border-[#F2BAC0]',
    unknown: 'bg-[#EBF4F7] text-[#2C4A57] border-[#CFE0E8]',
  };
  return (
    <span
      className={`inline-flex items-center rounded border px-2 py-0.5 text-[11px] font-bold whitespace-nowrap tabular-nums ${styles[status]}`}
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
    ready: 'bg-[#DCFAF0] text-[#006644] border-[#006644]/25',
    review: 'bg-[#FFF2CC] text-[#8A4B00] border-[#E5C56D]',
    at_risk: 'bg-[#FCE8EA] text-[#9E1C28] border-[#F2BAC0]',
  };
  const label = status === 'ready' ? 'Claim-ready' : status === 'review' ? 'Check bill' : 'Incomplete';
  return (
    <span
      className={`inline-flex items-center rounded border px-2 py-0.5 text-[11px] font-bold tabular-nums whitespace-nowrap ${styles[status]}`}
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
