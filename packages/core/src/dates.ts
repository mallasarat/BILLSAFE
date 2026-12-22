export const IST_TIMEZONE = 'Asia/Kolkata';

const MS_PER_DAY = 24 * 60 * 60 * 1000;

/**
 * Returns today's date string (YYYY-MM-DD) in Asia/Kolkata (IST).
 */
export function getTodayIstIso(now: Date = new Date()): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: IST_TIMEZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(now);

  const y = parts.find((p) => p.type === 'year')?.value ?? '2026';
  const m = parts.find((p) => p.type === 'month')?.value ?? '01';
  const d = parts.find((p) => p.type === 'day')?.value ?? '01';
  return `${y}-${m}-${d}`;
}

export function parseIsoDate(iso: string): Date {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso.trim());
  if (!match) {
    throw new Error(`Invalid ISO date: "${iso}"`);
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  return new Date(Date.UTC(year, month - 1, day));
}

export function toIsoDate(date: Date): string {
  const y = date.getUTCFullYear();
  const m = String(date.getUTCMonth() + 1).padStart(2, '0');
  const d = String(date.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function addDays(iso: string, days: number): string {
  const d = parseIsoDate(iso);
  d.setUTCDate(d.getUTCDate() + Math.round(days));
  return toIsoDate(d);
}

export function addMonths(iso: string, months: number): string {
  const d = parseIsoDate(iso);
  const targetDay = d.getUTCDate();
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() + Math.round(months));
  const lastDayOfTargetMonth = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
  d.setUTCDate(Math.min(targetDay, lastDayOfTargetMonth));
  return toIsoDate(d);
}

export function diffDays(fromIso: string, toIso: string): number {
  const from = parseIsoDate(fromIso).getTime();
  const to = parseIsoDate(toIso).getTime();
  return Math.round((to - from) / MS_PER_DAY);
}

export function formatDisplayDate(iso: string | null | undefined): string {
  if (!iso) return '—';
  try {
    const d = parseIsoDate(iso);
    return new Intl.DateTimeFormat('en-IN', {
      timeZone: 'UTC',
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    }).format(d);
  } catch {
    return iso;
  }
}

export type WarrantyStatus = 'covered' | 'expiring_soon' | 'expired' | 'unknown';

export interface WarrantySummary {
  status: WarrantyStatus;
  daysRemaining: number | null;
  expiresOn: string | null;
  extendedCutoffDate: string | null;
  extendedCutoffDaysRemaining: number | null;
  label: string;
}

export function computeWarrantyExpiry(purchaseDate: string | null, warrantyMonths: number): string | null {
  if (!purchaseDate || !Number.isFinite(warrantyMonths) || warrantyMonths <= 0) return null;
  return addMonths(purchaseDate, warrantyMonths);
}

/**
 * Computes warranty status and Indian retail Day-300 extended warranty eligibility cutoff.
 */
export function getWarrantySummary(
  purchaseDate: string | null,
  warrantyExpiresOn: string | null,
  todayIso: string = getTodayIstIso(),
  expiringWindowDays = 30
): WarrantySummary {
  const extendedCutoffDate = purchaseDate ? addDays(purchaseDate, 300) : null;
  const extendedCutoffDaysRemaining = extendedCutoffDate ? diffDays(todayIso, extendedCutoffDate) : null;

  if (!warrantyExpiresOn) {
    return {
      status: 'unknown',
      daysRemaining: null,
      expiresOn: null,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      label: 'No expiry set',
    };
  }

  const daysRemaining = diffDays(todayIso, warrantyExpiresOn);
  if (daysRemaining < 0) {
    return {
      status: 'expired',
      daysRemaining,
      expiresOn: warrantyExpiresOn,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      label: `Expired ${Math.abs(daysRemaining)}d ago`,
    };
  }
  if (daysRemaining === 0) {
    return {
      status: 'expiring_soon',
      daysRemaining: 0,
      expiresOn: warrantyExpiresOn,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      label: 'Expires today',
    };
  }
  if (daysRemaining <= expiringWindowDays) {
    return {
      status: 'expiring_soon',
      daysRemaining,
      expiresOn: warrantyExpiresOn,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      label: `Expiring in ${daysRemaining}d`,
    };
  }
  return {
    status: 'covered',
    daysRemaining,
    expiresOn: warrantyExpiresOn,
    extendedCutoffDate,
    extendedCutoffDaysRemaining,
    label: `Covered · ${daysRemaining}d left`,
  };
}
