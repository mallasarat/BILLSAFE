import { IST_TIMEZONE, diffDays, formatDisplayDate, getTodayIso, isValidIsoDate } from './dates.js';

export type ReminderChannel = 'email' | 'push' | 'local_push';
export type ReminderLifecycleKind =
  | 'warranty'
  | 'extended_warranty_cutoff'
  | 'maintenance'
  | 'consumable'
  | 'insurance';

export interface ReminderLifecycleInput {
  id: string;
  assetId: string | null;
  kind: ReminderLifecycleKind;
  title: string;
  dueDate: string;
  remindDays: number[];
  doneAtIso: string | null;
  lastNotifiedDate: string | null;
}

export interface ReminderPreferences {
  emailReminders: boolean;
  pushReminders: boolean;
  localPushReminders: boolean;
  defaultRemindDays?: number[];
}

export interface PlannedReminder {
  dedupeKey: string;
  uid: string;
  lifecycleId: string;
  assetId: string | null;
  kind: ReminderLifecycleKind;
  channel: ReminderChannel;
  daysLeft: number;
  dueDate: string;
  dateIst: string;
  title: string;
  body: string;
}

/**
 * Pure IST reminder planner shared by server scheduler, Web notifications, and tests.
 * Covers warranty expiry, Day-300 extended warranty cutoff, and maintenance/consumables/insurance.
 * Generates deterministic dedupe keys so no reminder is ever sent twice for the same user, item,
 * channel, and IST calendar day.
 */
export function planIstReminders(params: {
  uid: string;
  lifecycles: readonly ReminderLifecycleInput[];
  preferences: ReminderPreferences;
  sentDedupeKeys?: ReadonlySet<string>;
  now?: Date;
  channels?: readonly ReminderChannel[];
  overdueGraceDays?: number;
  timeZone?: string | null;
}): PlannedReminder[] {
  const {
    uid,
    lifecycles,
    preferences,
    sentDedupeKeys = new Set<string>(),
    now = new Date(),
    overdueGraceDays = 7,
    timeZone = IST_TIMEZONE,
  } = params;

  const todayIst = getTodayIso(now, timeZone);
  const enabledChannels: ReminderChannel[] = (params.channels ?? ['email', 'push', 'local_push']).filter(
    (ch) => {
      if (ch === 'email') return preferences.emailReminders;
      if (ch === 'push') return preferences.pushReminders;
      return preferences.localPushReminders;
    }
  );
  if (enabledChannels.length === 0) return [];

  const planned: PlannedReminder[] = [];

  for (const lc of lifecycles) {
    if (lc.doneAtIso) continue;
    if (!isValidIsoDate(lc.dueDate)) continue;

    const daysLeft = diffDays(todayIst, lc.dueDate);
    const remindDays =
      lc.remindDays && lc.remindDays.length > 0
        ? lc.remindDays
        : preferences.defaultRemindDays ?? [30, 7, 1];

    const shouldNotify =
      daysLeft === 0 ||
      (daysLeft < 0 && daysLeft >= -overdueGraceDays) ||
      (daysLeft > 0 && daysLeft <= 60 && remindDays.includes(daysLeft));

    if (!shouldNotify) continue;

    const dueLabel = formatDisplayDate(lc.dueDate);
    const { title, body } = buildReminderCopy(lc, daysLeft, dueLabel);

    for (const channel of enabledChannels) {
      if (channel === 'local_push' && lc.lastNotifiedDate === todayIst) continue;
      const dedupeKey = `${uid}:${lc.id}:${lc.kind}:${channel}:${todayIst}:${daysLeft}`;
      if (sentDedupeKeys.has(dedupeKey)) continue;
      planned.push({
        dedupeKey,
        uid,
        lifecycleId: lc.id,
        assetId: lc.assetId,
        kind: lc.kind,
        channel,
        daysLeft,
        dueDate: lc.dueDate,
        dateIst: todayIst,
        title,
        body,
      });
    }
  }

  return planned.sort((a, b) => a.daysLeft - b.daysLeft || a.title.localeCompare(b.title));
}

function buildReminderCopy(
  lc: ReminderLifecycleInput,
  daysLeft: number,
  dueLabel: string
): { title: string; body: string } {
  if (lc.kind === 'warranty') {
    if (daysLeft < 0) {
      return {
        title: `Warranty ended ${dueLabel}`,
        body: `${lc.title}. Keep the invoice saved for paid service or repair quotes.`,
      };
    }
    if (daysLeft === 0) {
      return {
        title: `Warranty ends today (${dueLabel})`,
        body: `${lc.title}. Report any fault to the seller or brand today in writing.`,
      };
    }
    return {
      title: `Warranty ends ${dueLabel} (${daysLeft}d left)`,
      body: `${lc.title}. Inspect the item now and keep your bill ready if anything feels off.`,
    };
  }

  if (lc.kind === 'extended_warranty_cutoff') {
    if (daysLeft < 0) {
      return {
        title: `Extended warranty cutoff passed (${dueLabel})`,
        body: `${lc.title}. The estimated cutoff window passed ${-daysLeft} day(s) ago — check your brand or seller portal to confirm eligibility.`,
      };
    }
    if (daysLeft === 0) {
      return {
        title: `Extended warranty cutoff today (${dueLabel})`,
        body: `${lc.title}. Verify your brand or seller portal today if you plan to add extended cover.`,
      };
    }
    return {
      title: `Extended warranty cutoff in ${daysLeft}d (${dueLabel})`,
      body: `${lc.title}. Verify seller terms and decide whether to buy extended cover before the window closes.`,
    };
  }

  if (daysLeft < 0) {
    return {
      title: `${lc.title} (${-daysLeft}d overdue)`,
      body: `Due ${dueLabel}. Mark done once serviced to schedule the next IST reminder.`,
    };
  }
  if (daysLeft === 0) {
    return {
      title: `${lc.title} — due today`,
      body: `Scheduled for ${dueLabel}.`,
    };
  }
  return {
    title: `${lc.title} — due ${dueLabel}`,
    body: `${daysLeft} day(s) remaining.`,
  };
}
