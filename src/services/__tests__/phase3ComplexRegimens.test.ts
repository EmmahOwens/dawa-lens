import { describe, it, expect } from "vitest";
import {
  isReminderScheduledOnDate,
  evaluatePrnStatus,
  checkMissedDoses,
} from "../reminderService";
import { computeDailyTimelineSlots } from "@/lib/timelineSchedule";
import { isTimeInQuietWindow } from "@/lib/adherencePrefs";
import type { Reminder, DoseLog } from "@/contexts/AppContext";

const baseReminder: Reminder = {
  id: "rem-1",
  medicineName: "Amoxicillin",
  dose: "500mg",
  time: "08:00",
  repeatSchedule: "daily",
  enabled: true,
  createdAt: "2026-12-01T00:00:00.000Z",
};

describe("Phase 3 Complex Regimens & Quiet Hours", () => {
  it("enforces course startDate and endDate boundaries", () => {
    const rem: Reminder = {
      ...baseReminder,
      startDate: "2026-12-10",
      endDate: "2026-12-14",
    };
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 9))).toBe(false);
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 10))).toBe(true);
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 14))).toBe(true);
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 15))).toBe(false);
  });

  it("handles intervalDays (every 3 days)", () => {
    const rem: Reminder = {
      ...baseReminder,
      repeatSchedule: "interval",
      intervalDays: 3,
      startDate: "2026-12-01",
    };
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 1))).toBe(true);
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 2))).toBe(false);
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 3))).toBe(false);
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 4))).toBe(true);
  });

  it("handles cyclic regimens (21 days on / 7 days off)", () => {
    const rem: Reminder = {
      ...baseReminder,
      repeatSchedule: "cyclic",
      cycleOnDays: 21,
      cycleOffDays: 7,
      cycleStartDate: "2026-12-01",
    };
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 1))).toBe(true);  // day 0
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 21))).toBe(true); // day 20
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 22))).toBe(false); // day 21 rest
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 28))).toBe(false); // day 27 rest
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 29))).toBe(true); // day 28 cycle 2
  });

  it("handles repeatDays for weekly schedules", () => {
    const rem: Reminder = {
      ...baseReminder,
      repeatSchedule: "weekly",
      repeatDays: [1, 3, 5], // Mon, Wed, Fri
    };
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 7))).toBe(true);  // Monday
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 8))).toBe(false); // Tuesday
    expect(isReminderScheduledOnDate(rem, new Date(2026, 11, 9))).toBe(true);  // Wednesday
  });

  it("excludes PRN (as_needed) reminders from fixed scheduling and missed-dose alerts", async () => {
    const prn: Reminder = {
      ...baseReminder,
      id: "prn-1",
      repeatSchedule: "as_needed",
      time: "",
      prnMaxDailyDoses: 4,
      prnMinIntervalHours: 4,
    };
    expect(isReminderScheduledOnDate(prn, new Date())).toBe(false);

    let logged = 0;
    await checkMissedDoses([prn], [], async () => {
      logged++;
    });
    expect(logged).toBe(0);
  });

  it("enforces PRN daily cap and minimum interval cooldown", () => {
    const now = new Date(2026, 11, 27, 14, 0, 0);
    const prn: Reminder = {
      ...baseReminder,
      id: "prn-1",
      repeatSchedule: "as_needed",
      prnMaxDailyDoses: 2,
      prnMinIntervalHours: 4,
    };

    const oneRecentLog: DoseLog[] = [
      {
        id: "l1",
        reminderId: "prn-1",
        medicineName: "Paracetamol",
        dose: "500mg",
        scheduledTime: new Date(2026, 11, 27, 12, 0, 0).toISOString(),
        actionTime: new Date(2026, 11, 27, 12, 0, 0).toISOString(),
        action: "taken",
      },
    ];
    const cooldownStatus = evaluatePrnStatus(prn, oneRecentLog, now);
    expect(cooldownStatus.dosesTakenToday).toBe(1);
    expect(cooldownStatus.canTakeNow).toBe(false);
    expect(cooldownStatus.nextAllowedAt).not.toBeNull();

    const twoOldLogs: DoseLog[] = [
      {
        ...oneRecentLog[0],
        id: "l1",
        actionTime: new Date(2026, 11, 27, 2, 0, 0).toISOString(),
      },
      {
        ...oneRecentLog[0],
        id: "l2",
        actionTime: new Date(2026, 11, 27, 8, 0, 0).toISOString(),
      },
    ];
    const cappedStatus = evaluatePrnStatus(prn, twoOldLogs, now);
    expect(cappedStatus.dosesTakenToday).toBe(2);
    expect(cappedStatus.canTakeNow).toBe(false);
  });

  it("evaluates overnight quiet hours windows accurately", () => {
    expect(isTimeInQuietWindow(22 * 60, "22:00", "07:00")).toBe(true);
    expect(isTimeInQuietWindow(2 * 60 + 30, "22:00", "07:00")).toBe(true);
    expect(isTimeInQuietWindow(6 * 60 + 59, "22:00", "07:00")).toBe(true);
    expect(isTimeInQuietWindow(7 * 60, "22:00", "07:00")).toBe(false);
    expect(isTimeInQuietWindow(15 * 60, "22:00", "07:00")).toBe(false);
    expect(isTimeInQuietWindow(13 * 60, "12:00", "14:00")).toBe(true);
  });

  it("keeps 23:00 today as Next Dose over 07:00 tomorrow (before due, during 2h due grace, and advances after taken)", () => {
    const rem: Reminder = {
      ...baseReminder,
      id: "rem-overnight",
      time: "23:00, 07:00",
      createdAt: "2026-12-27T08:00:00.000Z",
    };

    // 1. At 19:49 today: 23:00 today (Dec 27) MUST be next, NOT 07:00 tomorrow (Dec 28)
    const beforeDue = new Date(2026, 11, 27, 19, 49, 0);
    const tlBefore = computeDailyTimelineSlots([rem], [], beforeDue);
    expect(tlBefore.slots).toHaveLength(2);
    expect(tlBefore.slots[0].baseTime).toBe("23:00");
    expect(tlBefore.slots[0].scheduledDate.getDate()).toBe(27);
    expect(tlBefore.slots[1].baseTime).toBe("07:00");
    expect(tlBefore.slots[1].scheduledDate.getDate()).toBe(28);
    expect(tlBefore.overallNextSlot?.baseTime).toBe("23:00");
    expect(tlBefore.overallNextSlot?.scheduledDate.getDate()).toBe(27);

    // 2. At 23:05 today (untaken): STILL 23:00 today (inside 2h due grace window)
    const justPastDue = new Date(2026, 11, 27, 23, 5, 0);
    const tlDue = computeDailyTimelineSlots([rem], [], justPastDue);
    expect(tlDue.overallNextSlot?.baseTime).toBe("23:00");
    expect(tlDue.overallNextSlot?.scheduledDate.getDate()).toBe(27);

    // 3. After 23:00 today is taken: advances to 07:00 tomorrow (Dec 28)
    const taken2300: DoseLog = {
      id: "log-2300",
      reminderId: "rem-overnight",
      medicineName: "Amoxicillin",
      dose: "500mg",
      scheduledTime: new Date(2026, 11, 27, 23, 0, 0).toISOString(),
      actionTime: new Date(2026, 11, 27, 23, 6, 0).toISOString(),
      action: "taken",
    };
    const tlAfter = computeDailyTimelineSlots([rem], [taken2300], new Date(2026, 11, 27, 23, 6, 0));
    expect(tlAfter.overallNextSlot?.baseTime).toBe("07:00");
    expect(tlAfter.overallNextSlot?.scheduledDate.getDate()).toBe(28);
  });
});
