/**
 * quotesService.ts — Engagement quotes and deterministic rotation helpers.
 * Native Capacitor alarm scheduling has been removed.
 */
import { notify } from "@/lib/notifications";
import { soundService } from "@/services/soundService";
import type { DoseLog, Reminder, WellnessLog } from "@/contexts/AppContext";
import {
  addDays,
  startOfDay,
  setHours,
  setMinutes,
  setSeconds,
  setMilliseconds,
  isAfter,
  subDays,
  parseISO,
} from "date-fns";

import {
  HEALTH_QUOTES,
  ENCOURAGEMENT_QUOTES,
  ADHERENCE_QUOTES,
  WELLNESS_QUOTES,
  MINDFULNESS_QUOTES,
  LIFESTYLE_QUOTES,
  INSPIRATION_QUOTES,
  getHealthQuoteAt,
} from "@/data/quotesData";
import {
  HYDRATION_MESSAGES,
  EVENING_CHECKIN_MESSAGES,
  WEEKLY_SUMMARY_MESSAGES,
  WELLNESS_NUDGE_MESSAGES,
  MOVEMENT_MESSAGES,
  MINDFULNESS_MESSAGES,
  NUTRITION_MESSAGES,
  EYE_REST_MESSAGES,
  OUTDOOR_RESET_MESSAGES,
  WIND_DOWN_MESSAGES,
} from "@/data/engagementQuotes";

export {
  HEALTH_QUOTES,
  ENCOURAGEMENT_QUOTES,
  ADHERENCE_QUOTES,
  WELLNESS_QUOTES,
  MINDFULNESS_QUOTES,
  LIFESTYLE_QUOTES,
  INSPIRATION_QUOTES,
  getHealthQuoteAt,
  HYDRATION_MESSAGES,
  EVENING_CHECKIN_MESSAGES,
  WEEKLY_SUMMARY_MESSAGES,
  WELLNESS_NUDGE_MESSAGES,
  MOVEMENT_MESSAGES,
  MINDFULNESS_MESSAGES,
  NUTRITION_MESSAGES,
  EYE_REST_MESSAGES,
  OUTDOOR_RESET_MESSAGES,
  WIND_DOWN_MESSAGES,
};

interface ScheduledLocalNotification {
  id: number;
  title: string;
  body: string;
  schedule: { at: Date; allowWhileIdle: boolean };
  channelId: string;
  sound?: string;
  extra: Record<string, unknown>;
}

interface ScheduledAlarmNotification {
  id: number;
  title: string;
  body: string;
  triggerAtMillis: number;
  extra: string;
}

const stringToHash = (str: string): number => {
  let hash = 0;
  for (let i = 0; i < str.length; i++) {
    const char = str.charCodeAt(i);
    hash = (hash << 5) - hash + char;
    hash = hash & hash;
  }
  const val = Math.abs(hash % 2147483647);
  return val === 0 ? 1 : val;
};

function setTime(date: Date, h: number, m: number, s = 0, ms = 0): Date {
  let d = setHours(new Date(date), h);
  d = setMinutes(d, m);
  d = setSeconds(d, s);
  d = setMilliseconds(d, ms);
  return d;
}

const ANCHOR_UTC = Date.UTC(2026, 0, 1);

export function getQuoteIndexForDate(date: Date = new Date()): number {
  if (!HEALTH_QUOTES || HEALTH_QUOTES.length === 0) return 0;
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  return ((dayOffset % HEALTH_QUOTES.length) + HEALTH_QUOTES.length) % HEALTH_QUOTES.length;
}

export function getDailyQuote(date: Date = new Date()): string {
  const index = getQuoteIndexForDate(date);
  return getHealthQuoteAt(index) || HEALTH_QUOTES[index] || "💊 Stay consistent with your health journey.";
}

export async function getSpecialDayAwareDailyQuote(
  date: Date = new Date(),
  userProfile?: { name?: string | null; dateOfBirth?: string | null; conditions?: string[] } | null,
  patients?: Array<{ id: string; name: string; dateOfBirth?: string }>
): Promise<string> {
  try {
    const { getSpecialDayPrefs, resolveSpecialDayForDate } = await import("@/services/specialDaysService");
    const prefs = getSpecialDayPrefs();
    if (!prefs.greetingsEnabled) return getDailyQuote(date);
    const special = resolveSpecialDayForDate({
      date,
      userName: userProfile?.name,
      userDateOfBirth: userProfile?.dateOfBirth,
      patients,
      conditions: userProfile?.conditions,
      region: prefs.region,
      customEvents: prefs.customEvents,
    });
    return special ? `${special.emoji} ${special.notificationBody}` : getDailyQuote(date);
  } catch {
    return getDailyQuote(date);
  }
}

export function getQuoteForDayOffset(dayOffset: number, baseDate: Date = new Date()): string {
  return getDailyQuote(addDays(baseDate, dayOffset));
}

const recentEncouragementIndices: number[] = [];

export function getEncouragementQuote(): string {
  if (!ENCOURAGEMENT_QUOTES || ENCOURAGEMENT_QUOTES.length === 0) {
    return "💊 Dose logged! Consistency is your superpower.";
  }
  if (ENCOURAGEMENT_QUOTES.length <= 1) {
    return ENCOURAGEMENT_QUOTES[0];
  }
  const maxHistory = Math.min(30, Math.floor(ENCOURAGEMENT_QUOTES.length / 3));
  let index = Math.floor(Math.random() * ENCOURAGEMENT_QUOTES.length);
  let attempts = 0;
  while (recentEncouragementIndices.includes(index) && attempts < 15) {
    index = Math.floor(Math.random() * ENCOURAGEMENT_QUOTES.length);
    attempts++;
  }
  recentEncouragementIndices.push(index);
  if (recentEncouragementIndices.length > maxHistory) {
    recentEncouragementIndices.shift();
  }
  return ENCOURAGEMENT_QUOTES[index] as string;
}

export async function schedulePostDoseEncouragementNotification(medicineName: string): Promise<void> {
  const quote = getEncouragementQuote();
  notify.success(`💊 ${medicineName} — Logged!`, quote);
}

export function getEveningCheckInQuote(date: Date = new Date()): string {
  if (!EVENING_CHECKIN_MESSAGES || EVENING_CHECKIN_MESSAGES.length === 0) {
    return "🌙 Have you logged all your medications today? A quick check keeps your health on track.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % EVENING_CHECKIN_MESSAGES.length) + EVENING_CHECKIN_MESSAGES.length) % EVENING_CHECKIN_MESSAGES.length;
  return EVENING_CHECKIN_MESSAGES[index] ?? EVENING_CHECKIN_MESSAGES[0];
}

export function getHydrationQuote(date: Date = new Date(), hourSlotIndex: number = 0): string {
  if (!HYDRATION_MESSAGES || HYDRATION_MESSAGES.length === 0) {
    return "💧 Time to hydrate! A glass of water now keeps fatigue away.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const slot = dayOffset * 6 + hourSlotIndex;
  const index = ((slot % HYDRATION_MESSAGES.length) + HYDRATION_MESSAGES.length) % HYDRATION_MESSAGES.length;
  return HYDRATION_MESSAGES[index] ?? HYDRATION_MESSAGES[0];
}

export async function scheduleHydrationReminders(
  localBatch: ScheduledLocalNotification[],
  alarmBatch: ScheduledAlarmNotification[],
  ids: number[]
): Promise<void> {
  const now = new Date();
  const hydrationHours = [8, 10, 12, 14, 16, 18];
  for (let i = 0; i < 7; i++) {
    for (let hIdx = 0; hIdx < hydrationHours.length; hIdx++) {
      const hour = hydrationHours[hIdx];
      const fireDate = setTime(startOfDay(addDays(now, i)), hour, 0);
      if (fireDate <= now) continue;
      const dateKey = `${startOfDay(addDays(now, i)).toISOString()}_${hour}`;
      const id = stringToHash("dawa_hydration_" + dateKey);
      const body = getHydrationQuote(fireDate, hIdx);
      localBatch.push({
        id,
        title: "💧 Hydration Reminder",
        body,
        schedule: { at: fireDate, allowWhileIdle: true },
        channelId: soundService.getChannelIdForCategory("hydration"),
        sound: soundService.getCapacitorSound("hydration"),
        extra: { type: "hydration", route: "/", soundName: soundService.getAndroidResourceForCategory("hydration") },
      });
      alarmBatch.push({ id, title: "💧 Hydration Reminder", body, triggerAtMillis: fireDate.getTime(), extra: JSON.stringify({ type: "hydration" }) });
      ids.push(id);
    }
  }
}

export function getMovementQuote(date: Date = new Date()): string {
  if (!MOVEMENT_MESSAGES || MOVEMENT_MESSAGES.length === 0) {
    return "🚶 Time to move! Stand up, stretch, and get your blood circulating.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % MOVEMENT_MESSAGES.length) + MOVEMENT_MESSAGES.length) % MOVEMENT_MESSAGES.length;
  return MOVEMENT_MESSAGES[index] ?? MOVEMENT_MESSAGES[0];
}

export function getMindfulnessQuote(date: Date = new Date()): string {
  if (!MINDFULNESS_MESSAGES || MINDFULNESS_MESSAGES.length === 0) {
    return "🧘 Mindful pause: Close your eyes, drop your shoulders, and take three deep breaths.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % MINDFULNESS_MESSAGES.length) + MINDFULNESS_MESSAGES.length) % MINDFULNESS_MESSAGES.length;
  return MINDFULNESS_MESSAGES[index] ?? MINDFULNESS_MESSAGES[0];
}

export function getNutritionQuote(date: Date = new Date()): string {
  if (!NUTRITION_MESSAGES || NUTRITION_MESSAGES.length === 0) {
    return "🥗 Fuel your body: Nourish your cells with wholesome, colorful foods today.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % NUTRITION_MESSAGES.length) + NUTRITION_MESSAGES.length) % NUTRITION_MESSAGES.length;
  return NUTRITION_MESSAGES[index] ?? NUTRITION_MESSAGES[0];
}

export function getEyeRestQuote(date: Date = new Date()): string {
  if (!EYE_REST_MESSAGES || EYE_REST_MESSAGES.length === 0) {
    return "👁️ 20-20-20 Eye break: Look 20 feet away for 20 seconds to ease digital eye strain.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % EYE_REST_MESSAGES.length) + EYE_REST_MESSAGES.length) % EYE_REST_MESSAGES.length;
  return EYE_REST_MESSAGES[index] ?? EYE_REST_MESSAGES[0];
}

export function getOutdoorResetQuote(date: Date = new Date()): string {
  if (!OUTDOOR_RESET_MESSAGES || OUTDOOR_RESET_MESSAGES.length === 0) {
    return "☀️ Daylight pause: Step outside or open a window for fresh air and natural sunlight.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % OUTDOOR_RESET_MESSAGES.length) + OUTDOOR_RESET_MESSAGES.length) % OUTDOOR_RESET_MESSAGES.length;
  return OUTDOOR_RESET_MESSAGES[index] ?? OUTDOOR_RESET_MESSAGES[0];
}

export function getWindDownQuote(date: Date = new Date()): string {
  if (!WIND_DOWN_MESSAGES || WIND_DOWN_MESSAGES.length === 0) {
    return "🌙 Wind-down time: Dim screens, relax your muscles, and prepare for restorative sleep.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % WIND_DOWN_MESSAGES.length) + WIND_DOWN_MESSAGES.length) % WIND_DOWN_MESSAGES.length;
  return WIND_DOWN_MESSAGES[index] ?? WIND_DOWN_MESSAGES[0];
}

export async function scheduleDailyWellnessReminders(
  localBatch: ScheduledLocalNotification[],
  alarmBatch: ScheduledAlarmNotification[],
  ids: number[]
): Promise<void> {
  const now = new Date();
  for (let i = 0; i < 7; i++) {
    const dayStart = startOfDay(addDays(now, i));
    const dayIndex = i;

    const slots = [
      {
        hour: 8,
        minute: 0,
        type: "hydration",
        title: "💧 Morning Hydration",
        getBody: (d: Date) => getHydrationQuote(d, 0),
        channel: soundService.getChannelIdForCategory("hydration"),
        sound: soundService.getCapacitorSound("hydration"),
        soundRes: soundService.getAndroidResourceForCategory("hydration"),
        route: "/",
      },
      {
        hour: 10,
        minute: 0,
        type: dayIndex % 2 === 0 ? "movement" : "outdoor_reset",
        title: dayIndex % 2 === 0 ? "🚶 Posture & Movement Break" : "☀️ Daylight & Fresh Air Pause",
        getBody: (d: Date) => (dayIndex % 2 === 0 ? getMovementQuote(d) : getOutdoorResetQuote(d)),
        channel: soundService.getChannelIdForCategory("quotes"),
        sound: soundService.getCapacitorSound("quotes"),
        soundRes: soundService.getAndroidResourceForCategory("quotes"),
        route: "/wellness",
      },
      {
        hour: 12,
        minute: 0,
        type: "nutrition",
        title: "🥗 Balanced Fuel & Nutrition",
        getBody: (d: Date) => getNutritionQuote(d),
        channel: soundService.getChannelIdForCategory("quotes"),
        sound: soundService.getCapacitorSound("quotes"),
        soundRes: soundService.getAndroidResourceForCategory("quotes"),
        route: "/wellness",
      },
      {
        hour: 14,
        minute: 0,
        type: "eye_rest",
        title: "👁️ 20-20-20 Eye Rest Break",
        getBody: (d: Date) => getEyeRestQuote(d),
        channel: soundService.getChannelIdForCategory("quotes"),
        sound: soundService.getCapacitorSound("quotes"),
        soundRes: soundService.getAndroidResourceForCategory("quotes"),
        route: "/wellness",
      },
      {
        hour: 16,
        minute: 0,
        type: "mindfulness",
        title: "🧘 Mindful Breath & Stress Reset",
        getBody: (d: Date) => getMindfulnessQuote(d),
        channel: soundService.getChannelIdForCategory("quotes"),
        sound: soundService.getCapacitorSound("quotes"),
        soundRes: soundService.getAndroidResourceForCategory("quotes"),
        route: "/wellness",
      },
      {
        hour: 18,
        minute: 0,
        type: dayIndex % 2 === 0 ? "hydration" : "movement",
        title: dayIndex % 2 === 0 ? "💧 Evening Hydration" : "🚶 Movement & Posture Break",
        getBody: (d: Date) => (dayIndex % 2 === 0 ? getHydrationQuote(d, 5) : getMovementQuote(d)),
        channel: dayIndex % 2 === 0 ? soundService.getChannelIdForCategory("hydration") : soundService.getChannelIdForCategory("quotes"),
        sound: dayIndex % 2 === 0 ? soundService.getCapacitorSound("hydration") : soundService.getCapacitorSound("quotes"),
        soundRes: dayIndex % 2 === 0 ? soundService.getAndroidResourceForCategory("hydration") : soundService.getAndroidResourceForCategory("quotes"),
        route: dayIndex % 2 === 0 ? "/" : "/wellness",
      },
      {
        hour: 21,
        minute: 30,
        type: "wind_down",
        title: "🌙 Wind-Down & Sleep Preparation",
        getBody: (d: Date) => getWindDownQuote(d),
        channel: soundService.getChannelIdForCategory("quotes"),
        sound: soundService.getCapacitorSound("quotes"),
        soundRes: soundService.getAndroidResourceForCategory("quotes"),
        route: "/wellness",
      },
    ];

    for (const slot of slots) {
      const fireDate = setTime(dayStart, slot.hour, slot.minute);
      if (fireDate <= now) continue;
      const dateKey = `${dayStart.toISOString()}_${slot.hour}_${slot.minute}_${slot.type}`;
      const id = stringToHash("dawa_wellness_" + dateKey);
      const body = slot.getBody(fireDate);

      localBatch.push({
        id,
        title: slot.title,
        body,
        schedule: { at: fireDate, allowWhileIdle: true },
        channelId: slot.channel,
        sound: slot.sound,
        extra: {
          type: slot.type,
          route: slot.route,
          soundName: slot.soundRes,
        },
      });

      alarmBatch.push({
        id,
        title: slot.title,
        body,
        triggerAtMillis: fireDate.getTime(),
        extra: JSON.stringify({ type: slot.type, route: slot.route }),
      });

      ids.push(id);
    }
  }
}

export function getWeeklySummaryQuote(weekOffset: number = 0, date: Date = new Date()): string {
  if (!WEEKLY_SUMMARY_MESSAGES || WEEKLY_SUMMARY_MESSAGES.length === 0) {
    return "📊 How did you do with your medications this week? Tap to see your adherence report and keep up the momentum!";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const weekIndex = Math.floor(localDayUtc / (86400000 * 7)) + weekOffset;
  const index = ((weekIndex % WEEKLY_SUMMARY_MESSAGES.length) + WEEKLY_SUMMARY_MESSAGES.length) % WEEKLY_SUMMARY_MESSAGES.length;
  return WEEKLY_SUMMARY_MESSAGES[index] ?? WEEKLY_SUMMARY_MESSAGES[0];
}

export function computeCurrentStreak(doseLogs: DoseLog[], reminders: Reminder[]): number {
  const activeReminders = reminders.filter((r) => r.enabled && !r.patientId);
  if (activeReminders.length === 0) return 0;
  const today = startOfDay(new Date());
  let streak = 0;
  for (let i = 0; i < 365; i++) {
    const dayStart = startOfDay(subDays(today, i));
    const dayEnd = new Date(dayStart.getTime() + 86400000);
    const allTaken = activeReminders.every((r) =>
      doseLogs.some(
        (log) =>
          log.reminderId === r.id &&
          log.action === "taken" &&
          isAfter(parseISO(log.actionTime), dayStart) &&
          !isAfter(parseISO(log.actionTime), dayEnd)
      )
    );
    if (!allTaken) {
      if (i > 0) break;
    } else {
      streak++;
    }
  }
  return streak;
}

export async function scheduleStreakNotification(streak: number): Promise<void> {
  const MILESTONES = [3, 7, 14, 30, 60, 90, 180, 365];
  if (!MILESTONES.includes(streak)) return;
  const todayKey = new Date().toDateString();
  const dedupeKey = `dawa_streak_${streak}_${todayKey}`;
  if (localStorage.getItem(dedupeKey)) return;

  const streakMessages: Record<number, string> = {
    3: `🔥 3-Day Streak! You have taken every dose for 3 days in a row. Keep the momentum going!`,
    7: `🔥 7-Day Streak! One full week of perfect medication adherence. You are on fire!`,
    14: `🏆 2-Week Streak! 14 days of consistent medication. This is incredible dedication!`,
    30: `🌟 30-Day Streak! A full month of perfect adherence! You are a health champion!`,
    60: `💎 60-Day Streak! Two months of consistent medication — extraordinary commitment!`,
    90: `👑 90-Day Streak! 3 months of perfect adherence. You are a legend!`,
    180: `🚀 180-Day Streak! Half a year of consistent health management. Phenomenal!`,
    365: `🎉 365-Day Streak! One full year of perfect adherence — you are an inspiration!`,
  };
  const body = streakMessages[streak] ?? `🔥 ${streak}-Day Streak! Amazing consistency with your medication!`;

  notify.success(`🔥 ${streak}-Day Medication Streak!`, body);
  localStorage.setItem(dedupeKey, "1");
}

export function getWellnessNudgeQuote(date: Date = new Date()): string {
  if (!WELLNESS_NUDGE_MESSAGES || WELLNESS_NUDGE_MESSAGES.length === 0) {
    return "🩺 It has been a few days since your last wellness log. How are you feeling? Log a symptom or mood update to stay on top of your health.";
  }
  const d = new Date(date);
  const localDayUtc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
  const dayOffset = Math.round((localDayUtc - ANCHOR_UTC) / 86400000);
  const index = ((dayOffset % WELLNESS_NUDGE_MESSAGES.length) + WELLNESS_NUDGE_MESSAGES.length) % WELLNESS_NUDGE_MESSAGES.length;
  return WELLNESS_NUDGE_MESSAGES[index] ?? WELLNESS_NUDGE_MESSAGES[0];
}

export async function scheduleEngagementNotifications(
  _doseLogs: DoseLog[],
  _reminders: Reminder[],
  _wellnessLogs: WellnessLog[]
): Promise<void> {}
