/**
 * reminderService.ts — Pure medication scheduling, missed-dose reconciliation,
 * and next-dose calculation helpers for the web platform.
 * Native Capacitor alarm scheduling has been removed.
 */
import { notify } from "@/lib/notifications";
import type { Reminder, DoseLog, Medicine } from "@/contexts/AppContext";
import {
  addDays,
  isAfter,
  isBefore,
  startOfDay,
  endOfDay,
  setHours,
  setMinutes,
  setSeconds,
  setMilliseconds,
  getDay,
  addMinutes,
  subHours,
  parseISO,
  isSameDay,
} from "date-fns";
import { toDate } from "@/lib/utils";
import {
  parseReminderTimes,
  findSlotIndexForTime,
  getInterSlotInterval,
} from "@/lib/dynamicSchedule";

export const parseNotificationExtra = (rawExtra: unknown): Record<string, any> => {
  if (!rawExtra) return {};
  if (typeof rawExtra === "object") return rawExtra as Record<string, any>;
  if (typeof rawExtra === "string") {
    try {
      const parsed = JSON.parse(rawExtra);
      return typeof parsed === "object" && parsed !== null ? parsed : {};
    } catch {
      return {};
    }
  }
  return {};
};

/**
 * No-op on web (Android notification channel migration removed with Capacitor).
 */
export const migrateNotificationChannels = async (): Promise<void> => {};

/**
 * Computes how many minutes off today's most recent taken dose was from its scheduled time.
 * Returns 0 if no log exists today or deviation > 1440 min (24-hour cap).
 * Only `taken` actions count — snooze/skip do not shift the schedule.
 */
export function computeShiftOffset(
  reminder: Reminder,
  doseLogs: DoseLog[]
): number {
  const todayStart = startOfDay(new Date());
  const todayEnd = endOfDay(new Date());

  const todayTakenLog = [...doseLogs]
    .filter(
      (l) =>
        l.reminderId === reminder.id &&
        l.action === "taken" &&
        isAfter(toDate(l.actionTime), todayStart) &&
        isBefore(toDate(l.actionTime), todayEnd)
    )
    .sort(
      (a, b) => toDate(b.actionTime).getTime() - toDate(a.actionTime).getTime()
    )[0];

  if (!todayTakenLog) return 0;

  const offsetMinutes = Math.round(
    (toDate(todayTakenLog.actionTime).getTime() -
      toDate(todayTakenLog.scheduledTime).getTime()) /
      (1000 * 60)
  );

  if (Math.abs(offsetMinutes) > 1440) return 0;
  return offsetMinutes;
}

function getTodayTakenLog(
  reminderId: string,
  doseLogs: DoseLog[]
): DoseLog | undefined {
  const todayStart = startOfDay(new Date());
  const todayEnd = endOfDay(new Date());
  return [...doseLogs]
    .filter(
      (l) =>
        l.reminderId === reminderId &&
        l.action === "taken" &&
        isAfter(toDate(l.actionTime), todayStart) &&
        isBefore(toDate(l.actionTime), todayEnd)
    )
    .sort(
      (a, b) => toDate(b.actionTime).getTime() - toDate(a.actionTime).getTime()
    )[0];
}

function parseYyyyMmDd(dateStr?: string | null): Date | null {
  if (!dateStr) return null;
  const clean = dateStr.trim().slice(0, 10);
  const parts = clean.split("-");
  if (parts.length !== 3) return null;
  const [y, m, d] = parts.map(Number);
  if (!Number.isInteger(y) || !Number.isInteger(m) || !Number.isInteger(d) || m < 1 || m > 12 || d < 1 || d > 31) {
    return null;
  }
  return new Date(y, m - 1, d, 0, 0, 0, 0);
}

function daysBetweenLocalDays(start: Date, target: Date): number {
  const s = new Date(start.getFullYear(), start.getMonth(), start.getDate()).getTime();
  const t = new Date(target.getFullYear(), target.getMonth(), target.getDate()).getTime();
  return Math.round((t - s) / 86_400_000);
}

export interface PrnStatus {
  dosesTakenToday: number;
  maxDailyDoses: number | null;
  nextAllowedAt: Date | null;
  canTakeNow: boolean;
}

export function evaluatePrnStatus(
  reminder: Reminder,
  doseLogs: DoseLog[],
  now: Date = new Date()
): PrnStatus {
  const takenToday = doseLogs.filter(
    (l) => l.reminderId === reminder.id && l.action === "taken" && isSameDay(toDate(l.actionTime || l.scheduledTime), now)
  ).length;
  const maxDaily = reminder.prnMaxDailyDoses && reminder.prnMaxDailyDoses > 0 ? reminder.prnMaxDailyDoses : null;
  const minHours = reminder.prnMinIntervalHours && reminder.prnMinIntervalHours > 0 ? reminder.prnMinIntervalHours : null;

  let nextAllowedAt: Date | null = null;
  if (minHours !== null) {
    const latestMs = doseLogs
      .filter((l) => l.reminderId === reminder.id && l.action === "taken")
      .map((l) => toDate(l.actionTime || l.scheduledTime).getTime())
      .filter((ms) => Number.isFinite(ms))
      .sort((a, b) => b - a)[0];
    if (latestMs !== undefined) {
      const allowedMs = latestMs + minHours * 3_600_000;
      if (allowedMs > now.getTime()) {
        nextAllowedAt = new Date(allowedMs);
      }
    }
  }

  return {
    dosesTakenToday: takenToday,
    maxDailyDoses: maxDaily,
    nextAllowedAt,
    canTakeNow: (maxDaily === null || takenToday < maxDaily) && nextAllowedAt === null,
  };
}

/**
 * Helper to determine if a reminder is scheduled to occur on a given calendar date.
 */
export function isReminderScheduledOnDate(
  reminder: Reminder,
  targetDate: Date,
  doseLogs: DoseLog[] = []
): boolean {
  if (!reminder.enabled) return false;
  if (reminder.repeatSchedule === "as_needed") return false;

  const targetStart = startOfDay(targetDate);
  const startDate = parseYyyyMmDd(reminder.startDate);
  const endDate = parseYyyyMmDd(reminder.endDate);
  if (startDate && targetStart.getTime() < startDate.getTime()) return false;
  if (endDate && targetStart.getTime() > endDate.getTime()) return false;

  const reminderCreatedAt = reminder.createdAt ? parseISO(reminder.createdAt) : targetDate;
  const targetDayNum = getDay(targetDate);

  if (reminder.repeatSchedule === "once") {
    if (!isSameDay(targetDate, reminderCreatedAt)) {
      return false;
    }
    const alreadyActioned = doseLogs.some(
      (l) => l.reminderId === reminder.id && ["taken", "skipped", "missed"].includes(l.action)
    );
    if (alreadyActioned) {
      return false;
    }
    return true;
  }

  if (reminder.repeatSchedule === "interval") {
    const interval = reminder.intervalDays;
    if (!interval || interval < 1) return false;
    const anchor = startDate || startOfDay(reminderCreatedAt);
    const delta = daysBetweenLocalDays(anchor, targetStart);
    return delta >= 0 && delta % interval === 0;
  }

  if (reminder.repeatSchedule === "cyclic") {
    const onDays = reminder.cycleOnDays;
    const offDays = Math.max(0, reminder.cycleOffDays ?? 0);
    if (!onDays || onDays < 1) return false;
    const cycleLen = onDays + offDays;
    if (cycleLen <= 0) return false;
    const anchor = parseYyyyMmDd(reminder.cycleStartDate) || startDate || startOfDay(reminderCreatedAt);
    const delta = daysBetweenLocalDays(anchor, targetStart);
    return delta >= 0 && delta % cycleLen < onDays;
  }

  if (reminder.repeatSchedule === "custom" && reminder.repeatDays && reminder.repeatDays.length > 0) {
    return reminder.repeatDays.includes(targetDayNum);
  }

  if (reminder.repeatSchedule === "weekly") {
    if (reminder.repeatDays && reminder.repeatDays.length > 0) {
      return reminder.repeatDays.includes(targetDayNum);
    }
    return targetDayNum === getDay(reminderCreatedAt);
  }

  return true;
}

/**
 * Checks for missed doses in the last 24 hours.
 * A dose is "missed" if it was scheduled more than 2 hours ago and no log exists.
 */
export const checkMissedDoses = async (
  reminders: Reminder[],
  doseLogs: DoseLog[],
  logDose: (log: Omit<DoseLog, "id" | "actionTime">) => Promise<void>,
  patientId?: string | null
) => {
  if (reminders.length === 0) return;

  const now = new Date();
  const twoHoursAgo = subHours(now, 2);
  const twentyFourHoursAgo = subHours(now, 24);

  const activeReminders = reminders.filter((r) => {
    if (!r.enabled || r.repeatSchedule === "as_needed") return false;
    if (patientId !== undefined) {
      const rPatientId = r.patientId ?? null;
      return rPatientId === (patientId ?? null);
    }
    return true;
  });

  if (activeReminders.length === 0) return;

  // Prune alert deduplication keys older than 48 hours
  try {
    const pruneCutoff = Date.now() - 48 * 60 * 60 * 1000;
    const toRemove: string[] = [];
    for (let i = 0; i < localStorage.length; i++) {
      const key = localStorage.key(i);
      if (key && key.startsWith("dawa_missed_alerted_")) {
        const parts = key.split("_");
        const ts = Number(parts[parts.length - 1]);
        if (!isNaN(ts) && ts < pruneCutoff) {
          toRemove.push(key);
        }
      }
    }
    toRemove.forEach((k) => localStorage.removeItem(k));
  } catch {
    // ignore storage errors
  }

  const newlyMissed: { reminder: Reminder; timeStr: string; scheduledDate: Date }[] = [];

  for (const r of activeReminders) {
    const reminderCreatedAt = r.createdAt ? parseISO(r.createdAt) : now;

    const times = r.time
      .split(",")
      .map((t) => t.trim())
      .filter((t) => {
        const parts = t.split(":");
        if (parts.length !== 2) return false;
        const [h, m] = parts.map(Number);
        return !isNaN(h) && !isNaN(m) && h >= 0 && h <= 23 && m >= 0 && m <= 59;
      });

    for (const timeStr of times) {
      const [hours, minutes] = timeStr.split(":").map(Number);

      for (let i = -1; i <= 0; i++) {
        let scheduledDate = addDays(startOfDay(now), i);
        scheduledDate = setHours(scheduledDate, hours);
        scheduledDate = setMinutes(scheduledDate, minutes);
        scheduledDate = setSeconds(scheduledDate, 0);
        scheduledDate = setMilliseconds(scheduledDate, 0);

        if (!isReminderScheduledOnDate(r, scheduledDate, doseLogs)) {
          continue;
        }

        if (
          !isAfter(scheduledDate, twentyFourHoursAgo) ||
          !isBefore(scheduledDate, twoHoursAgo)
        ) {
          continue;
        }

        if (!isAfter(scheduledDate, reminderCreatedAt)) {
          continue;
        }

        const shiftedScheduledDate = addMinutes(
          scheduledDate,
          computeShiftOffset(r, doseLogs)
        );
        const logExists = doseLogs.some((log) => {
          const matchesPatient = (log.patientId ?? null) === (r.patientId ?? null);
          if (!matchesPatient) return false;

          const matchesReminder =
            log.reminderId === r.id ||
            (Boolean(log.medicineName) &&
              Boolean(r.medicineName) &&
              log.medicineName.toLowerCase().trim() === r.medicineName.toLowerCase().trim());
          if (!matchesReminder) return false;

          if (
            log.scheduledTime === scheduledDate.toISOString() ||
            log.scheduledTime === shiftedScheduledDate.toISOString()
          ) {
            return true;
          }

          const logDate = toDate(log.scheduledTime || log.actionTime);
          if (isNaN(logDate.getTime())) return false;
          if (!isSameDay(logDate, scheduledDate)) return false;

          if (times.length <= 1) return true;

          const logMinutes = logDate.getHours() * 60 + logDate.getMinutes();
          const getDiff = (m1: number, m2: number) => {
            let diff = Math.abs(m1 - m2);
            if (diff > 12 * 60) diff = 24 * 60 - diff;
            return diff;
          };
          const thisSlotMinutes = hours * 60 + minutes;
          const thisSlotDiff = getDiff(thisSlotMinutes, logMinutes);

          return times.every((otherTimeStr) => {
            if (otherTimeStr === timeStr) return true;
            const [oH, oM] = otherTimeStr.split(":").map(Number);
            return thisSlotDiff <= getDiff(oH * 60 + oM, logMinutes);
          });
        });

        const alertKey = `dawa_missed_alerted_${r.id}_${scheduledDate.getTime()}`;
        const alreadyAlerted = localStorage.getItem(alertKey);

        if (!logExists && !alreadyAlerted) {
          localStorage.setItem(alertKey, "1");
          await logDose({
            reminderId: r.id,
            medicineName: r.medicineName,
            dose: r.dose,
            scheduledTime: scheduledDate.toISOString(),
            action: "missed",
            patientId: r.patientId ?? null,
          });

          newlyMissed.push({ reminder: r, timeStr, scheduledDate });
        }
      }
    }
  }

  if (newlyMissed.length === 0) return;

  if (newlyMissed.length === 1) {
    const single = newlyMissed[0];
    const r = single.reminder;
    const isOwner = !r.patientId;
    const missedTitle =
      !isOwner && r.patientName
        ? `⚠️ Missed Dose: ${r.patientName}'s ${r.medicineName}`
        : !isOwner && r.patientId
        ? `⚠️ Missed Dose: Family Member's ${r.medicineName}`
        : `⚠️ Missed Dose: Your ${r.medicineName}`;
    const missedBody =
      !isOwner && r.patientName
        ? `${r.patientName} missed their ${r.dose} dose scheduled at ${single.timeStr.trim()}. Please follow up.`
        : !isOwner && r.patientId
        ? `A family member missed their ${r.dose} dose scheduled at ${single.timeStr.trim()}. Please follow up.`
        : `You missed your ${r.dose} dose scheduled for ${single.timeStr.trim()}. Please stay on track!`;

    notify.error(missedTitle, missedBody);
  } else {
    const summaryTitle = `⚠️ Missed Doses (${newlyMissed.length} Medicines)`;
    const summaryBody = `You have ${newlyMissed.length} missed doses from earlier. Tap to review and update your schedule.`;
    notify.error(summaryTitle, summaryBody);
  }
};

export interface NextDoseInfo {
  reminder: Reminder;
  timeUntil: string;
  scheduledAt: Date;
}

const getNextOccurrence = (
  reminder: Reminder,
  fromDate: Date,
  doseLogs: DoseLog[]
): Date | null => {
  if (reminder.repeatSchedule === "as_needed") return null;
  const times = parseReminderTimes(reminder.time);
  if (times.length === 0) return null;

  const occurrences: Date[] = [];
  const now = new Date();
  const todayStart = startOfDay(now);
  const horizonDays = Math.max(
    30,
    (reminder.intervalDays ?? 0) * 2 + 2,
    (reminder.cycleOnDays ?? 0) + (reminder.cycleOffDays ?? 0) + 7
  );

  const takenLog = getTodayTakenLog(reminder.id, doseLogs);
  const offsetMinutes = computeShiftOffset(reminder, doseLogs);

  let takenSlotIndex = -1;
  if (takenLog) {
    takenSlotIndex = findSlotIndexForTime(
      times,
      takenLog.scheduledTime || takenLog.actionTime
    );
  }

  times.forEach((timeStr, index) => {
    const [hours, minutes] = timeStr.split(":").map(Number);
    let checkDate = new Date(fromDate);
    checkDate = setHours(checkDate, hours);
    checkDate = setMinutes(checkDate, minutes);
    checkDate = setSeconds(checkDate, 0);
    checkDate = setMilliseconds(checkDate, 0);

    for (let i = 0; i < horizonDays; i++) {
      let candidate = addDays(checkDate, i);
      const isToday = startOfDay(candidate).getTime() === todayStart.getTime();
      const candStart = startOfDay(candidate);
      const startD = parseYyyyMmDd(reminder.startDate);
      const endD = parseYyyyMmDd(reminder.endDate);
      if (startD && candStart.getTime() < startD.getTime()) continue;
      if (endD && candStart.getTime() > endD.getTime()) break;

      if (isToday && takenLog && takenSlotIndex !== -1) {
        if (index <= takenSlotIndex) {
          continue;
        }
        const actualTakeTime = toDate(takenLog.actionTime);
        let cumulativeInterval = 0;
        for (let s = takenSlotIndex; s < index; s++) {
          cumulativeInterval += getInterSlotInterval(times, s, s + 1);
        }
        candidate = addMinutes(actualTakeTime, cumulativeInterval);
      }

      if (reminder.repeatSchedule === "once") {
        const createdDate = reminder.createdAt ? parseISO(reminder.createdAt) : candidate;
        if (!isSameDay(candidate, createdDate)) {
          break;
        }
        if (!isBefore(candidate, fromDate)) {
          occurrences.push(candidate);
          break;
        }
        continue;
      }

      if (isBefore(candidate, fromDate)) continue;

      const candDayStart = startOfDay(candidate);
      const candDayEnd = endOfDay(candidate);
      const candMins = candidate.getHours() * 60 + candidate.getMinutes();

      const terminalLog = doseLogs.find((log) => {
        if (log.reminderId !== reminder.id) return false;
        if (!["taken", "skipped", "missed"].includes(log.action)) return false;
        if (log.scheduledTime === candidate.toISOString()) return true;

        const actionD = toDate(log.actionTime);
        const schedD = log.scheduledTime ? toDate(log.scheduledTime) : actionD;

        if (isAfter(schedD, candDayStart) && isBefore(schedD, candDayEnd)) {
          const logMins = schedD.getHours() * 60 + schedD.getMinutes();
          let diff = Math.abs(logMins - candMins);
          if (diff > 12 * 60) diff = 24 * 60 - diff;
          if (diff <= 30) return true;
        }
        return false;
      });

      if (terminalLog) continue;

      const snoozedLog = doseLogs
        .sort(
          (a, b) =>
            toDate(b.actionTime).getTime() - toDate(a.actionTime).getTime()
        )
        .find(
          (log) =>
            log.reminderId === reminder.id &&
            log.scheduledTime === candidate.toISOString() &&
            log.action === "snoozed"
        );
      if (snoozedLog && snoozedLog.snoozeUntil) {
        candidate = new Date(snoozedLog.snoozeUntil);
        if (isBefore(candidate, fromDate)) continue;
      }

      const refDate =
        isToday && offsetMinutes !== 0
          ? addMinutes(candidate, -offsetMinutes)
          : candidate;

      if (reminder.repeatSchedule === "interval" || reminder.repeatSchedule === "cyclic") {
        if (isReminderScheduledOnDate(reminder, refDate, doseLogs)) {
          occurrences.push(candidate);
          break;
        }
        continue;
      }

      if (
        reminder.repeatSchedule === "daily" ||
        reminder.repeatSchedule === "custom" ||
        !reminder.repeatSchedule
      ) {
        if (
          reminder.repeatSchedule === "custom" &&
          reminder.repeatDays &&
          reminder.repeatDays.length > 0
        ) {
          if (reminder.repeatDays.includes(getDay(refDate))) {
            occurrences.push(candidate);
            break;
          }
        } else {
          occurrences.push(candidate);
          break;
        }
      }

      if (reminder.repeatSchedule === "weekly") {
        if (!reminder.repeatDays || reminder.repeatDays.length === 0) {
          if (getDay(refDate) === getDay(new Date(reminder.createdAt))) {
            occurrences.push(candidate);
            break;
          }
        } else if (reminder.repeatDays.includes(getDay(refDate))) {
          occurrences.push(candidate);
          break;
        }
      }
    }
  });

  if (occurrences.length === 0) return null;
  occurrences.sort((a, b) => a.getTime() - b.getTime());
  return occurrences[0];
};

export const calculateNextDose = (
  reminders: Reminder[],
  doseLogs: DoseLog[]
): NextDoseInfo | null => {
  if (reminders.length === 0) return null;

  const now = new Date();
  const activeReminders = reminders.filter((r) => r.enabled);
  if (activeReminders.length === 0) return null;

  const upcoming: { reminder: Reminder; scheduledAt: Date }[] = [];

  activeReminders.forEach((r) => {
    const next = getNextOccurrence(r, now, doseLogs);
    if (next) {
      upcoming.push({ reminder: r, scheduledAt: next });
    }
  });

  if (upcoming.length === 0) return null;

  upcoming.sort((a, b) => a.scheduledAt.getTime() - b.scheduledAt.getTime());
  const next = upcoming[0];

  const diffMs = next.scheduledAt.getTime() - now.getTime();
  const diffMins = Math.floor(diffMs / (1000 * 60));
  const h = Math.floor(diffMins / 60);
  const m = diffMins % 60;

  let timeUntil = h > 0 ? `${h}h ` : "";
  timeUntil += `${m}m`;

  return {
    reminder: next.reminder,
    timeUntil,
    scheduledAt: next.scheduledAt,
  };
};

export const registerNotificationActions = async () => {};

export const stringToHash = (str: string): number => {
  let hash = 0;
  for (let i = 0; i < str.length; i++) {
    const char = str.charCodeAt(i);
    hash = (hash << 5) - hash + char;
    hash = hash & hash;
  }
  const val = Math.abs(hash % 2147483647);
  return val === 0 ? 1 : val;
};

export const scheduleAdjustmentNotification = async (_params: {
  reminderId: string;
  medicineName: string;
  patientId?: string | null;
  patientName?: string | null;
  adjustedTimesLabel: string;
  absDiff: number;
  direction: "earlier" | "later";
  hasSubsequentSlots: boolean;
}): Promise<void> => {};

export const scheduleReminders = async (
  _reminders: Reminder[],
  _doseLogs: DoseLog[],
  _medicines?: Medicine[]
): Promise<void> => {};

export const cancelSingleReminder = async (_reminderId: string): Promise<void> => {};
