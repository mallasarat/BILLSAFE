import { describe, expect, it } from 'vitest';
import { planIstReminders } from '../src/reminders.js';

describe('planIstReminders', () => {
  it('computes dates in IST (UTC+05:30) and prevents duplicate reminders', () => {
    // 2026-12-24T20:00:00Z == 2026-12-25 01:30 IST
    const nowUtc = new Date('2026-12-24T20:00:00Z');
    const lifecycles = [
      {
        id: 'lc-warr',
        assetId: 'a-1',
        kind: 'warranty' as const,
        title: 'Voltas AC',
        dueDate: '2027-01-01', // 7 days from 2026-12-25 IST
        remindDays: [30, 7, 1],
        doneAtIso: null,
        lastNotifiedDate: null,
      },
      {
        id: 'lc-300',
        assetId: 'a-1',
        kind: 'extended_warranty_cutoff' as const,
        title: 'Voltas AC Day-300',
        dueDate: '2026-12-25', // today in IST
        remindDays: [30, 7, 1],
        doneAtIso: null,
        lastNotifiedDate: null,
      },
      {
        id: 'lc-maint',
        assetId: 'a-2',
        kind: 'maintenance' as const,
        title: 'RO Filter Service',
        dueDate: '2026-12-26', // 1 day from 2026-12-25 IST
        remindDays: [7, 1],
        doneAtIso: null,
        lastNotifiedDate: '2026-12-25', // already pushed locally today
      },
      {
        id: 'lc-done',
        assetId: 'a-2',
        kind: 'maintenance' as const,
        title: 'Already completed',
        dueDate: '2026-12-25',
        remindDays: [1],
        doneAtIso: '2026-12-20T00:00:00Z',
        lastNotifiedDate: null,
      },
    ];

    const first = planIstReminders({
      uid: 'u1',
      lifecycles,
      preferences: { emailReminders: true, pushReminders: true, localPushReminders: true },
      now: nowUtc,
    });

    // lc-warr: 3 channels, lc-300: 3 channels, lc-maint: email+push only (local skipped)
    expect(first.every((r) => r.dateIst === '2026-12-25')).toBe(true);
    expect(first.filter((r) => r.lifecycleId === 'lc-done')).toHaveLength(0);
    expect(first.filter((r) => r.lifecycleId === 'lc-maint')).toHaveLength(2);
    expect(first).toHaveLength(8);
    expect(first.some((r) => r.title.includes('Extended warranty cutoff today'))).toBe(true);
    expect(first.some((r) => r.title.includes('Warranty ends'))).toBe(true);

    // Overdue extended-warranty cutoff must NOT claim "today"
    const overdue = planIstReminders({
      uid: 'u1',
      lifecycles: [
        {
          id: 'lc-300-overdue',
          assetId: 'a-1',
          kind: 'extended_warranty_cutoff',
          title: 'Voltas AC cutoff',
          dueDate: '2026-12-23', // 2 days before 2026-12-25 IST
          remindDays: [30, 7, 1],
          doneAtIso: null,
          lastNotifiedDate: null,
        },
      ],
      preferences: { emailReminders: false, pushReminders: false, localPushReminders: true },
      now: nowUtc,
    });
    expect(overdue).toHaveLength(1);
    expect(overdue[0]!.title).toContain('passed');
    expect(overdue[0]!.title).not.toContain('today');

    // Re-running with all dedupe keys recorded yields zero duplicates
    const sent = new Set(first.map((r) => r.dedupeKey));
    const second = planIstReminders({
      uid: 'u1',
      lifecycles,
      preferences: { emailReminders: true, pushReminders: true, localPushReminders: true },
      sentDedupeKeys: sent,
      now: nowUtc,
    });
    expect(second).toHaveLength(0);
  });

  it('respects explicit timeZone and ignores invalid due dates', () => {
    const nowUtc = new Date('2026-12-24T20:00:00Z');
    const planned = planIstReminders({
      uid: 'u2',
      timeZone: 'UTC',
      now: nowUtc,
      preferences: { emailReminders: false, pushReminders: true, localPushReminders: false },
      lifecycles: [
        {
          id: 'lc-utc',
          assetId: 'a-1',
          kind: 'warranty',
          title: 'Laptop',
          dueDate: '2026-12-24',
          remindDays: [7, 1],
          doneAtIso: null,
          lastNotifiedDate: null,
        },
        {
          id: 'lc-bad-date',
          assetId: 'a-1',
          kind: 'warranty',
          title: 'Bad Date Item',
          dueDate: '2026-02-31',
          remindDays: [7, 1],
          doneAtIso: null,
          lastNotifiedDate: null,
        },
      ],
    });

    expect(planned).toHaveLength(1);
    expect(planned[0]!.dateIst).toBe('2026-12-24');
    expect(planned[0]!.daysLeft).toBe(0);
  });
});
