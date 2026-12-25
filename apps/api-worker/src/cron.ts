import {
  VAULT_SUBCOLLECTIONS,
  planIstReminders,
  type VaultLifecycleDoc,
} from '@billsafe/core';
import { logEvent } from './http.js';
import type { ApiEnv } from './types.js';

/**
 * Daily IST morning reminder sweep (scheduled at 03:30 UTC = 09:00 IST).
 * Records dedupe keys in D1 so outbound channels (Web Push / Email) can be attached later
 * without ever double-notifying users.
 */
export async function runDailyReminderSweep(env: ApiEnv, now: Date = new Date()): Promise<{
  usersChecked: number;
  remindersPlanned: number;
}> {
  if (!env.BILLSAFE_DB) {
    logEvent('warn', 'cron_skipped_no_db');
    return { usersChecked: 0, remindersPlanned: 0 };
  }

  const db = env.BILLSAFE_DB;
  const usersRes = await db
    .prepare('SELECT uid, email_reminders, push_reminders, local_push_reminders, default_remind_days_json FROM users')
    .all<{
      uid: string;
      email_reminders: number;
      push_reminders: number;
      local_push_reminders: number;
      default_remind_days_json: string;
    }>();

  const users = usersRes.results ?? [];
  let remindersPlanned = 0;

  for (const u of users) {
    const lcRes = await db
      .prepare('SELECT payload_json FROM vault_records WHERE uid = ? AND collection = ? AND deleted_at_ms IS NULL')
      .bind(u.uid, VAULT_SUBCOLLECTIONS.lifecycles)
      .all<{ payload_json: string }>();

    const lifecycles: VaultLifecycleDoc[] = [];
    for (const row of lcRes.results ?? []) {
      try {
        lifecycles.push(JSON.parse(row.payload_json) as VaultLifecycleDoc);
      } catch {
        // skip unreadable record
      }
    }
    if (lifecycles.length === 0) continue;

    const sentRes = await db
      .prepare('SELECT dedupe_key FROM reminder_dispatches WHERE uid = ?')
      .bind(u.uid)
      .all<{ dedupe_key: string }>();
    const sentKeys = new Set((sentRes.results ?? []).map((r) => r.dedupe_key));

    let defaultRemindDays = [30, 7, 1];
    try {
      const parsed = JSON.parse(u.default_remind_days_json) as unknown;
      if (Array.isArray(parsed) && parsed.length > 0) {
        defaultRemindDays = parsed.filter((n): n is number => typeof n === 'number');
      }
    } catch {
      // keep default
    }

    const planned = planIstReminders({
      uid: u.uid,
      now,
      preferences: {
        emailReminders: Boolean(u.email_reminders),
        pushReminders: Boolean(u.push_reminders),
        localPushReminders: Boolean(u.local_push_reminders),
        defaultRemindDays,
      },
      lifecycles,
      sentDedupeKeys: sentKeys,
    });

    if (planned.length > 0) {
      remindersPlanned += planned.length;
      const nowMs = now.getTime();
      await db.batch(
        planned.map((item) =>
          db
            .prepare(
              'INSERT OR IGNORE INTO reminder_dispatches (dedupe_key, uid, channel, sent_at_ms) VALUES (?, ?, ?, ?)'
            )
            .bind(item.dedupeKey, u.uid, item.channel, nowMs)
        )
      );
    }
  }

  logEvent('info', 'cron_reminder_sweep_done', {
    usersChecked: users.length,
    remindersPlanned,
  });
  return { usersChecked: users.length, remindersPlanned };
}
