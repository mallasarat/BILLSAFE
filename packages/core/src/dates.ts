export const IST_TIMEZONE = 'Asia/Kolkata';

const MS_PER_DAY = 24 * 60 * 60 * 1000;
const ISO_DATE_PREFIX_RE = /^(\d{4})-(\d{2})-(\d{2})(?:$|[T\s])/;
const DMY_DATE_RE = /^(\d{1,2})[-/.](\d{1,2})[-/.]((?:19|20)\d{2})$/;

const TIMEZONE_ALIASES: Record<string, string> = {
  'Asia/Calcutta': IST_TIMEZONE,
  'Asia/Kolkata': IST_TIMEZONE,
};

/**
 * Validates an IANA timezone string, canonicalizes common aliases (e.g. Asia/Calcutta -> Asia/Kolkata),
 * and falls back to `Asia/Kolkata` (IST) when blank or invalid.
 */
export function resolveTimezone(timeZone?: string | null): string {
  const candidate = timeZone?.trim();
  if (!candidate) return IST_TIMEZONE;
  const canonical = TIMEZONE_ALIASES[candidate] ?? candidate;
  try {
    new Intl.DateTimeFormat('en-CA', { timeZone: canonical }).format(new Date(0));
    return canonical;
  } catch {
    return IST_TIMEZONE;
  }
}

/**
 * Returns today's date string (YYYY-MM-DD) in the given IANA timezone (default: Asia/Kolkata).
 */
export function getTodayIso(now: Date = new Date(), timeZone?: string | null): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: resolveTimezone(timeZone),
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(now);

  const y = parts.find((p) => p.type === 'year')?.value ?? '2026';
  const m = parts.find((p) => p.type === 'month')?.value ?? '01';
  const d = parts.find((p) => p.type === 'day')?.value ?? '01';
  return `${y}-${m}-${d}`;
}

/**
 * Returns today's date string (YYYY-MM-DD) in Asia/Kolkata (IST).
 */
export function getTodayIstIso(now: Date = new Date()): string {
  return getTodayIso(now, IST_TIMEZONE);
}

/**
 * Strictly parses an ISO date (YYYY-MM-DD, or full ISO timestamp prefix) without calendar rollover.
 * Returns null for invalid dates such as 2026-02-31, 2026-04-31, or 2025-02-29.
 */
export function parseIsoDateOrNull(iso: string | null | undefined): Date | null {
  if (!iso) return null;
  const match = ISO_DATE_PREFIX_RE.exec(iso.trim());
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  const parsed = new Date(Date.UTC(year, month - 1, day));
  if (
    parsed.getUTCFullYear() !== year ||
    parsed.getUTCMonth() !== month - 1 ||
    parsed.getUTCDate() !== day
  ) {
    return null;
  }
  return parsed;
}

export function isValidIsoDate(iso: string | null | undefined): boolean {
  return parseIsoDateOrNull(iso) !== null;
}

/**
 * Accepts either YYYY-MM-DD or Indian DD-MM-YYYY / DD/MM/YYYY / DD.MM.YYYY
 * and returns a strictly validated YYYY-MM-DD string, or null if invalid.
 */
export function normalizeDateInput(raw: string | null | undefined): string | null {
  if (!raw) return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const isoParsed = parseIsoDateOrNull(trimmed);
  if (isoParsed) return toIsoDate(isoParsed);
  const dmy = DMY_DATE_RE.exec(trimmed);
  if (dmy) {
    const day = Number(dmy[1]);
    const month = Number(dmy[2]);
    const year = Number(dmy[3]);
    const candidate = `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
    const validated = parseIsoDateOrNull(candidate);
    if (validated) return toIsoDate(validated);
  }
  return null;
}

export function parseIsoDate(iso: string): Date {
  const parsed = parseIsoDateOrNull(iso);
  if (!parsed) {
    throw new Error(`Invalid ISO date: "${iso}"`);
  }
  return parsed;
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

export interface ExtendedWarrantyCutoffRule {
  days: number;
  label: string;
  source: string;
  ruleVersion: string;
}

const SUPPORTED_DAY300_CATEGORIES = new Set([
  'ac',
  'refrigerator',
  'washing_machine',
  'tv',
  'ro_purifier',
  'water_heater',
  'laptop',
  'tablet',
  'microwave',
  'smartphone',
]);

/**
 * Shared brand/category extended-warranty purchase cutoff policy (parity with Android MoneyAndDates.kt).
 * Returns null when no verified rule applies so callers never guess a universal Day-300 deadline.
 */
export function getExtendedWarrantyCutoffRule(input: {
  category?: string | null;
  brand?: string | null;
  warrantyMonths?: number | null;
}): ExtendedWarrantyCutoffRule | null {
  const warrantyMonths = Number(input.warrantyMonths ?? 0);
  if (!Number.isFinite(warrantyMonths) || warrantyMonths <= 0 || warrantyMonths >= 36) {
    return null;
  }
  const brand = (input.brand ?? '').trim().toLowerCase();
  const category = (input.category ?? '').trim().toLowerCase();

  if (brand.includes('apple')) {
    return {
      days: 60,
      label: 'AppleCare+ enrollment window (Day 60)',
      source: 'Apple India standard AppleCare+ policy (verify for exact model)',
      ruleVersion: '2026-12-v1',
    };
  }
  if (brand.includes('samsung') && category === 'smartphone') {
    return {
      days: 30,
      label: 'Samsung Care+ enrollment window (Day 30)',
      source: 'Samsung India standard Care+ window (verify for exact model)',
      ruleVersion: '2026-12-v1',
    };
  }
  if (SUPPORTED_DAY300_CATEGORIES.has(category)) {
    return {
      days: 300,
      label: 'Extended warranty cutoff (Day 300)',
      source: 'Common Indian retail extended-cover window (verify seller terms)',
      ruleVersion: '2026-12-v1',
    };
  }
  return null;
}

export interface WarrantySummary {
  status: WarrantyStatus;
  daysRemaining: number | null;
  expiresOn: string | null;
  extendedCutoffDate: string | null;
  extendedCutoffDaysRemaining: number | null;
  extendedCutoffLabel: string | null;
  label: string;
}

export function computeWarrantyExpiry(purchaseDate: string | null, warrantyMonths: number): string | null {
  const normalized = normalizeDateInput(purchaseDate);
  if (!normalized || !Number.isFinite(warrantyMonths) || warrantyMonths <= 0) return null;
  return addMonths(normalized, warrantyMonths);
}

/**
 * Computes warranty status and optional verified extended-warranty cutoff.
 * Pass `extendedCutoffDays` from `getExtendedWarrantyCutoffRule(...)`; omitted/null leaves cutoff unknown
 * instead of silently assuming Day 300 for every product.
 */
export function getWarrantySummary(
  purchaseDate: string | null,
  warrantyExpiresOn: string | null,
  todayIso: string = getTodayIstIso(),
  expiringWindowDays = 30,
  extendedCutoffDays: number | null = null,
  extendedCutoffLabel: string | null = null
): WarrantySummary {
  const validPurchase = normalizeDateInput(purchaseDate);
  const validExpiry = normalizeDateInput(warrantyExpiresOn);
  const validToday = normalizeDateInput(todayIso) ?? getTodayIstIso();
  const extendedCutoffDate =
    validPurchase && typeof extendedCutoffDays === 'number' && extendedCutoffDays > 0
      ? addDays(validPurchase, extendedCutoffDays)
      : null;
  const extendedCutoffDaysRemaining = extendedCutoffDate ? diffDays(validToday, extendedCutoffDate) : null;

  if (!validExpiry) {
    return {
      status: 'unknown',
      daysRemaining: null,
      expiresOn: null,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      extendedCutoffLabel: extendedCutoffDate ? extendedCutoffLabel : null,
      label: 'No expiry set',
    };
  }

  const daysRemaining = diffDays(validToday, validExpiry);
  if (daysRemaining < 0) {
    return {
      status: 'expired',
      daysRemaining,
      expiresOn: validExpiry,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      extendedCutoffLabel: extendedCutoffDate ? extendedCutoffLabel : null,
      label: `Expired ${Math.abs(daysRemaining)}d ago`,
    };
  }
  if (daysRemaining === 0) {
    return {
      status: 'expiring_soon',
      daysRemaining: 0,
      expiresOn: validExpiry,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      extendedCutoffLabel: extendedCutoffDate ? extendedCutoffLabel : null,
      label: 'Expires today',
    };
  }
  if (daysRemaining <= expiringWindowDays) {
    return {
      status: 'expiring_soon',
      daysRemaining,
      expiresOn: validExpiry,
      extendedCutoffDate,
      extendedCutoffDaysRemaining,
      extendedCutoffLabel: extendedCutoffDate ? extendedCutoffLabel : null,
      label: `Expiring in ${daysRemaining}d`,
    };
  }
  return {
    status: 'covered',
    daysRemaining,
    expiresOn: validExpiry,
    extendedCutoffDate,
    extendedCutoffDaysRemaining,
    extendedCutoffLabel: extendedCutoffDate ? extendedCutoffLabel : null,
    label: `Covered · ${daysRemaining}d left`,
  };
}
