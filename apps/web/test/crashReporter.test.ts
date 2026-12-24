import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  buildCrashReport,
  clearCrashReports,
  getCrashReports,
  isCrashReportingEnabled,
  recordCrashReport,
  redactPii,
  registerCrashTransport,
  sanitizeRoute,
  setCrashReportingEnabled,
} from '../src/lib/crashReporter';

const storageMap = new Map<string, string>();
const mockLocalStorage = {
  getItem: (k: string) => storageMap.get(k) ?? null,
  setItem: (k: string, v: string) => {
    storageMap.set(k, v);
  },
  removeItem: (k: string) => {
    storageMap.delete(k);
  },
  clear: () => {
    storageMap.clear();
  },
};

beforeEach(() => {
  storageMap.clear();
  vi.stubGlobal('localStorage', mockLocalStorage);
  registerCrashTransport(null);
  clearCrashReports();
  setCrashReportingEnabled(false);
});

describe('crashReporter', () => {
  it('redacts emails, phones, GSTINs, tokens, invoice numbers, paths, and data URLs', () => {
    const sample = [
      'user=alice.kumar@example.in',
      'phone=+91 98765 43210',
      'gst=29ABCDE1234F1Z5',
      'token=bs-0123456789abcdef0123456789abcdef',
      'Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig',
      'Invoice #INV-2026-9988',
      'serial=8901234567890',
      'file=C:\\Users\\malla\\Documents\\bill.pdf',
      'unix=/home/alice/secret.png',
      'img=data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==',
    ].join(' | ');

    const clean = redactPii(sample);
    expect(clean).not.toContain('alice.kumar@example.in');
    expect(clean).not.toContain('98765');
    expect(clean).not.toContain('29ABCDE1234F1Z5');
    expect(clean).not.toContain('0123456789abcdef');
    expect(clean).not.toContain('eyJhbGciOiJIUzI1NiJ9');
    expect(clean).not.toContain('INV-2026-9988');
    expect(clean).not.toContain('8901234567890');
    expect(clean).not.toContain('malla');
    expect(clean).not.toContain('/home/alice/secret.png');
    expect(clean).not.toContain('iVBORw0KGgo');
    expect(clean).toContain('[redacted-email]');
    expect(clean).toContain('[redacted-gstin]');
    expect(clean).toContain('[redacted-token]');
    expect(clean).toContain('[redacted-data-url]');
  });

  it('strips dynamic IDs and query strings from routes', () => {
    expect(sanitizeRoute('/app/assets/asset-1234-secret?foo=bar#top')).toBe('/app/assets/:id');
    expect(sanitizeRoute('/guides/warranties/lg?tab=service')).toBe('/guides/warranties/:brand');
  });

  it('stays disabled by default and caps stored reports at 20 when opted in', () => {
    expect(isCrashReportingEnabled()).toBe(false);
    expect(recordCrashReport(new Error('nope'), 'manual', '/app')).toBeNull();
    expect(getCrashReports()).toHaveLength(0);

    const transport = vi.fn();
    registerCrashTransport(transport);
    setCrashReportingEnabled(true);

    for (let i = 0; i < 25; i++) {
      recordCrashReport(new Error(`Crash ${i} alice@example.com`), 'window-error', '/app');
    }

    const stored = getCrashReports();
    expect(stored).toHaveLength(20);
    expect(stored[0]?.message).toContain('[redacted-email]');
    expect(transport).toHaveBeenCalledTimes(25);
  });

  it('builds bounded reports for non-Error values', () => {
    const report = buildCrashReport('plain failure alice@test.in', 'unhandled-rejection', '/auth');
    expect(report.name).toBe('Error');
    expect(report.message).toBe('plain failure [redacted-email]');
    expect(report.source).toBe('unhandled-rejection');
  });
});
