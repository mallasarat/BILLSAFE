import { planIstReminders, type PlannedReminder } from '@billsafe/core';
import type { LifecycleRecord, UserProfile } from './types';

const SENT_KEYS_STORAGE = 'billsafe_sent_reminders_v1';

function loadSentKeys(): Set<string> {
  try {
    const raw = localStorage.getItem(SENT_KEYS_STORAGE);
    if (!raw) return new Set();
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? new Set(parsed.filter((x): x is string => typeof x === 'string')) : new Set();
  } catch {
    return new Set();
  }
}

function saveSentKeys(keys: Set<string>): void {
  try {
    // Cap stored keys to most recent 400 so localStorage stays tiny.
    const trimmed = [...keys].slice(-400);
    localStorage.setItem(SENT_KEYS_STORAGE, JSON.stringify(trimmed));
  } catch {
    // Ignore quota errors
  }
}

export function isWebNotificationsSupported(): boolean {
  return typeof window !== 'undefined' && 'Notification' in window;
}

export async function requestWebNotificationPermission(): Promise<NotificationPermission | 'unsupported'> {
  if (!isWebNotificationsSupported()) return 'unsupported';
  try {
    return await Notification.requestPermission();
  } catch {
    return Notification.permission;
  }
}

export function computeDueWebReminders(
  profile: UserProfile | null,
  lifecycles: readonly LifecycleRecord[]
): PlannedReminder[] {
  if (!profile) return [];
  const sent = loadSentKeys();
  return planIstReminders({
    uid: profile.user_id,
    lifecycles: lifecycles.map((lc) => ({
      id: lc.id,
      assetId: lc.asset_id,
      kind: lc.kind,
      title: lc.title,
      dueDate: lc.due_date,
      remindDays: lc.remind_days,
      doneAtIso: lc.done_at,
      lastNotifiedDate: null,
    })),
    preferences: {
      emailReminders: false,
      pushReminders: profile.push_reminders,
      localPushReminders: profile.push_reminders,
      defaultRemindDays: profile.default_remind_days,
    },
    sentDedupeKeys: sent,
    channels: ['push'],
  });
}

/**
 * Triggers deduplicated IST browser notifications when the web app is open and permission is granted.
 * Note: background email/push delivery when the tab is closed requires deploying a scheduled backend function.
 */
export function dispatchDueWebNotifications(
  profile: UserProfile | null,
  lifecycles: readonly LifecycleRecord[]
): number {
  if (!isWebNotificationsSupported() || Notification.permission !== 'granted') return 0;
  const due = computeDueWebReminders(profile, lifecycles).slice(0, 3);
  if (due.length === 0) return 0;

  const sent = loadSentKeys();
  let count = 0;
  for (const r of due) {
    try {
      new Notification(r.title, {
        body: r.body,
        tag: r.dedupeKey,
      });
      sent.add(r.dedupeKey);
      count += 1;
    } catch {
      // Ignore environments that block direct Notification construction
    }
  }
  saveSentKeys(sent);
  return count;
}
