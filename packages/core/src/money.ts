/**
 * Formats an integer amount in paise as Indian Rupee display string (en-IN grouping).
 */
export function formatInrFromPaise(amountPaise: number, options?: { decimals?: number }): string {
  const safePaise = Number.isFinite(amountPaise) ? amountPaise : 0;
  const rupees = safePaise / 100;
  const decimals = options?.decimals ?? (safePaise % 100 === 0 ? 0 : 2);
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  }).format(rupees);
}

export function formatInr(rupees: number, decimals = 0): string {
  const safe = Number.isFinite(rupees) ? rupees : 0;
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  }).format(safe);
}

export function rupeesToPaise(rupees: number | string): number {
  const cleaned = typeof rupees === 'string' ? rupees.replace(/[₹,\s]/g, '') : String(rupees);
  const parsed = Number.parseFloat(cleaned);
  if (!Number.isFinite(parsed) || parsed < 0) return 0;
  return Math.round(parsed * 100);
}

export function paiseToRupees(paise: number): number {
  if (!Number.isFinite(paise)) return 0;
  return paise / 100;
}
