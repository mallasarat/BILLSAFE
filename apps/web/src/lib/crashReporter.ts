export type CrashSource = 'window-error' | 'unhandled-rejection' | 'react-boundary' | 'manual';

export interface RedactedCrashReport {
  id: string;
  timestamp: string;
  source: CrashSource;
  name: string;
  message: string;
  stack: string;
  route: string;
}

export type CrashTransport = (report: RedactedCrashReport) => void | Promise<void>;

const STORAGE_KEY = 'billsafe_crash_reports_v1';
const OPT_IN_KEY = 'billsafe_crash_reporting_enabled_v1';
const MAX_REPORTS = 20;
const MAX_MESSAGE_CHARS = 320;
const MAX_STACK_CHARS = 1800;

let memoryReports: RedactedCrashReport[] = [];
let customTransport: CrashTransport | null = null;
let handlersInstalled = false;

/**
 * Scrubs emails, phone numbers, GSTINs, inbound/bearer tokens, invoice numbers,
 * data URLs, local paths, and long serial/order identifiers before storing or forwarding.
 */
export function redactPii(input: string): string {
  if (!input) return '';
  return input
    // Data URLs (may embed full bill images/PDFs)
    .replace(/data:[a-z0-9.+-]+\/[a-z0-9.+-]+;base64,[a-z0-9+/=]+/gi, '[redacted-data-url]')
    // Bearer / API keys
    .replace(/Bearer\s+[A-Za-z0-9\-._~+/]+=*/gi, 'Bearer [redacted-token]')
    .replace(/\bAIza[0-9A-Za-z\-_]{20,}\b/g, '[redacted-api-key]')
    // Inbound email tokens (bs-<hex>)
    .replace(/\bbs-[a-f0-9]{12,}\b/gi, 'bs-[redacted-token]')
    // Email addresses
    .replace(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}/gi, '[redacted-email]')
    // Indian GSTIN (15 chars)
    .replace(/\b\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]\b/gi, '[redacted-gstin]')
    // Explicit invoice / bill number assignments
    .replace(/\b(inv(?:oice)?|bill)(?:\s*(?:no|num|number))?[\s:=#]+[A-Z0-9/-]{4,}\b/gi, '$1 [redacted-invoice]')
    // Phone numbers (Indian & international)
    .replace(/(?:\+91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}\b/g, '[redacted-phone]')
    .replace(/\+\d{1,3}[\s-]?\d{6,12}\b/g, '[redacted-phone]')
    // Long numeric IDs (serial, IMEI, order numbers >= 8 digits)
    .replace(/\b\d{8,}\b/g, '[redacted-id]')
    // Windows and Unix user file paths
    .replace(/[A-Za-z]:\\Users\\[^\\\s]+(?:\\[^\s]+)*/gi, '[redacted-path]')
    .replace(/\/(?:Users|home|data\/user\/\d+)\/[^\s)]+/gi, '[redacted-path]');
}

export function sanitizeRoute(pathname: string): string {
  const withoutQuery = pathname.split('?')[0]?.split('#')[0] ?? '/';
  return withoutQuery
    .replace(/\/assets\/[^/]+/i, '/assets/:id')
    .replace(/\/claims\/[^/]+/i, '/claims/:id')
    .replace(/\/guides\/warranties\/[^/]+/i, '/guides/warranties/:brand')
    .slice(0, 120);
}

export function isCrashReportingEnabled(): boolean {
  try {
    return localStorage.getItem(OPT_IN_KEY) === 'true';
  } catch {
    return false;
  }
}

export function setCrashReportingEnabled(enabled: boolean): void {
  try {
    localStorage.setItem(OPT_IN_KEY, enabled ? 'true' : 'false');
    if (!enabled) {
      localStorage.removeItem(STORAGE_KEY);
      memoryReports = [];
    }
  } catch {
    // ignore storage errors
  }
}

/**
 * Registers an optional remote transport later (e.g., Sentry / Crashlytics / webhook)
 * once approved by the project owner. Never invoked unless crash reporting is enabled.
 */
export function registerCrashTransport(transport: CrashTransport | null): void {
  customTransport = transport;
}

export function buildCrashReport(
  err: unknown,
  source: CrashSource,
  route = typeof window !== 'undefined' ? window.location.pathname : '/'
): RedactedCrashReport {
  const name = err instanceof Error && err.name ? redactPii(err.name).slice(0, 80) : 'Error';
  const rawMessage =
    err instanceof Error
      ? err.message
      : typeof err === 'string'
        ? err
        : 'Unknown runtime error';
  const rawStack = err instanceof Error && typeof err.stack === 'string' ? err.stack : '';

  const id =
    typeof globalThis.crypto?.randomUUID === 'function'
      ? `cr-${globalThis.crypto.randomUUID()}`
      : `cr-${Date.now()}-${Math.floor(Math.random() * 1e6)}`;

  return {
    id,
    timestamp: new Date().toISOString(),
    source,
    name,
    message: redactPii(rawMessage).slice(0, MAX_MESSAGE_CHARS),
    stack: redactPii(rawStack).slice(0, MAX_STACK_CHARS),
    route: sanitizeRoute(route),
  };
}

function loadStoredReports(): RedactedCrashReport[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as RedactedCrashReport[]) : [];
  } catch {
    return [];
  }
}

export function getCrashReports(): RedactedCrashReport[] {
  if (memoryReports.length > 0) return [...memoryReports];
  return loadStoredReports();
}

export function clearCrashReports(): void {
  memoryReports = [];
  try {
    localStorage.removeItem(STORAGE_KEY);
  } catch {
    // ignore storage errors
  }
}

export function recordCrashReport(
  err: unknown,
  source: CrashSource,
  route?: string
): RedactedCrashReport | null {
  if (!isCrashReportingEnabled()) return null;

  const report = buildCrashReport(err, source, route);
  const next = [report, ...getCrashReports()].slice(0, MAX_REPORTS);
  memoryReports = next;
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // keep in memory only if localStorage quota is full
  }

  if (customTransport) {
    Promise.resolve(customTransport(report)).catch(() => {
      // Never throw from crash reporter
    });
  }
  return report;
}

export function installGlobalCrashHandlers(): void {
  if (handlersInstalled || typeof window === 'undefined') return;
  handlersInstalled = true;

  window.addEventListener('error', (event) => {
    recordCrashReport(event.error ?? event.message, 'window-error');
  });

  window.addEventListener('unhandledrejection', (event) => {
    recordCrashReport(event.reason, 'unhandled-rejection');
  });
}
