import type { Medicine, Patient, Reminder } from "@/contexts/AppContext";
import { calculateRefillStatus } from "@/services/refillService";

export type SpecialDayCategory =
  | "USER_BIRTHDAY"
  | "FAMILY_BIRTHDAY"
  | "MAJOR_HOLIDAY"
  | "NATIONAL_HOLIDAY"
  | "CULTURAL_OBSERVANCE"
  | "CALENDAR_EVENT"
  | "HEALTH_AWARENESS";

export type SpecialDayTone = "gold" | "crimson" | "sapphire" | "emerald" | "amber";

export type SpecialDayAction =
  | "NONE"
  | "REFILL_CHECK"
  | "INTERACTION_CHECK"
  | "TRAVEL_CHECK"
  | "ANNUAL_CHECKIN"
  | "FAMILY_BIRTHDAY";

export type SpecialDayRegion = "AUTO" | "UG" | "US" | "UK" | "GLOBAL";

export const SPECIAL_DAY_REGION_OPTIONS: { code: SpecialDayRegion; label: string }[] = [
  { code: "AUTO", label: "Auto" },
  { code: "UG", label: "Uganda" },
  { code: "US", label: "United States" },
  { code: "UK", label: "United Kingdom" },
  { code: "GLOBAL", label: "Global" },
];

export interface CustomSpecialDay {
  id: string;
  title: string;
  month: number; // 1..12
  day: number; // 1..31
  emoji?: string;
  isPublicHolidayClosure?: boolean;
}

export interface SpecialDayPrefs {
  greetingsEnabled: boolean;
  region: SpecialDayRegion;
  customEvents: CustomSpecialDay[];
}

export interface SpecialDayEvent {
  id: string;
  title: string;
  emoji: string;
  category: SpecialDayCategory;
  priority: number;
  tone: SpecialDayTone;
  shortGreeting: string;
  bannerMessage: string;
  notificationBody: string;
  isPublicHolidayClosure: boolean;
  action: SpecialDayAction;
  actionLabel?: string;
  secondaryTag?: string;
  relatedPatientId?: string;
  ageTurning?: number;
}

export interface HolidayRefillAdvisory {
  holidayTitle: string;
  holidayEmoji: string;
  daysUntilHoliday: number;
  affectedMedicines: string[];
}

const PREFS_STORAGE_KEY = "dawa_special_day_prefs_v1";
const DISMISS_STORAGE_KEY = "dawa_special_day_dismissed_day";

const DEFAULT_PREFS: SpecialDayPrefs = {
  greetingsEnabled: true,
  region: "AUTO",
  customEvents: [],
};

const PRIORITY: Record<SpecialDayCategory, number> = {
  USER_BIRTHDAY: 100,
  FAMILY_BIRTHDAY: 90,
  MAJOR_HOLIDAY: 80,
  NATIONAL_HOLIDAY: 70,
  CULTURAL_OBSERVANCE: 65,
  CALENDAR_EVENT: 60,
  HEALTH_AWARENESS: 50,
};

const RAMADAN_START: Array<[number, number, number]> = [
  [2025, 2, 28],
  [2026, 2, 18],
  [2027, 2, 8],
  [2028, 1, 28],
  [2029, 1, 16],
  [2030, 1, 5],
];

const EID_AL_FITR: Array<[number, number, number]> = [
  [2025, 3, 30],
  [2026, 3, 20],
  [2027, 3, 9],
  [2028, 2, 26],
  [2029, 2, 14],
  [2030, 2, 4],
];

const EID_AL_ADHA: Array<[number, number, number]> = [
  [2025, 6, 6],
  [2026, 5, 27],
  [2027, 5, 16],
  [2028, 5, 5],
  [2029, 4, 24],
  [2030, 4, 13],
];

export function formatDayKey(date: Date = new Date()): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function getSpecialDayPrefs(): SpecialDayPrefs {
  try {
    if (typeof window === "undefined" || !window.localStorage) return DEFAULT_PREFS;
    const raw = window.localStorage.getItem(PREFS_STORAGE_KEY);
    if (!raw) return DEFAULT_PREFS;
    const parsed = JSON.parse(raw) as Partial<SpecialDayPrefs>;
    const validRegion = SPECIAL_DAY_REGION_OPTIONS.some((o) => o.code === parsed.region)
      ? (parsed.region as SpecialDayRegion)
      : "AUTO";
    return {
      greetingsEnabled: typeof parsed.greetingsEnabled === "boolean" ? parsed.greetingsEnabled : true,
      region: validRegion,
      customEvents: Array.isArray(parsed.customEvents)
        ? parsed.customEvents.filter(
            (e): e is CustomSpecialDay =>
              Boolean(e && typeof e.title === "string" && e.month >= 1 && e.month <= 12 && e.day >= 1 && e.day <= 31)
          )
        : [],
    };
  } catch {
    return DEFAULT_PREFS;
  }
}

export function saveSpecialDayPrefs(prefs: SpecialDayPrefs): void {
  try {
    if (typeof window === "undefined" || !window.localStorage) return;
    window.localStorage.setItem(PREFS_STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage errors
  }
}

export function isSpecialDayDismissedToday(date: Date = new Date()): boolean {
  try {
    if (typeof window === "undefined" || !window.localStorage) return false;
    return window.localStorage.getItem(DISMISS_STORAGE_KEY) === formatDayKey(date);
  } catch {
    return false;
  }
}

export function dismissSpecialDayToday(date: Date = new Date()): void {
  try {
    if (typeof window === "undefined" || !window.localStorage) return;
    window.localStorage.setItem(DISMISS_STORAGE_KEY, formatDayKey(date));
  } catch {
    // ignore
  }
}

/** Anonymous Gregorian Computus returning [month 1..12, day 1..31]. */
export function computeEasterSunday(year: number): [number, number] {
  const a = year % 19;
  const b = Math.floor(year / 100);
  const c = year % 100;
  const d = Math.floor(b / 4);
  const e = b % 4;
  const f = Math.floor((b + 8) / 25);
  const g = Math.floor((b - f + 1) / 3);
  const h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4);
  const k = c % 4;
  const l = (32 + 2 * e + 2 * i - h - k) % 7;
  const m = Math.floor((a + 11 * h + 22 * l) / 451);
  const month = Math.floor((h + l - 7 * m + 114) / 31);
  const day = ((h + l - 7 * m + 114) % 31) + 1;
  return [month, day];
}

function nthWeekdayOfMonth(year: number, month1Based: number, dayOfWeek0Sun: number, nth: number): number {
  const firstDow = new Date(year, month1Based - 1, 1).getDay();
  const delta = (dayOfWeek0Sun - firstDow + 7) % 7;
  return 1 + delta + (nth - 1) * 7;
}

function lastWeekdayOfMonth(year: number, month1Based: number, dayOfWeek0Sun: number): number {
  const lastDay = new Date(year, month1Based, 0).getDate();
  const lastDow = new Date(year, month1Based - 1, lastDay).getDay();
  const delta = (lastDow - dayOfWeek0Sun + 7) % 7;
  return lastDay - delta;
}

function isLeapYear(year: number): boolean {
  return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

export function parseBirthDate(raw?: string | null): { year: number | null; month: number; day: number } | null {
  if (!raw) return null;
  const match = /^(\d{4})-(\d{1,2})-(\d{1,2})/.exec(raw.trim().slice(0, 10));
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (!month || !day || month < 1 || month > 12 || day < 1 || day > 31) return null;
  return { year: Number.isFinite(year) ? year : null, month, day };
}

function birthdayMatches(
  parsed: { year: number | null; month: number; day: number },
  year: number,
  month: number,
  day: number
): boolean {
  if (parsed.month === 2 && parsed.day === 29 && !isLeapYear(year)) {
    return month === 2 && day === 28;
  }
  return parsed.month === month && parsed.day === day;
}

export function isBirthdayOnDate(dateOfBirth?: string | null, date: Date = new Date()): boolean {
  const parsed = parseBirthDate(dateOfBirth);
  if (!parsed) return false;
  return birthdayMatches(parsed, date.getFullYear(), date.getMonth() + 1, date.getDate());
}

export function resolveEffectiveRegion(region: SpecialDayRegion, timeZone?: string, locale?: string): SpecialDayRegion {
  if (region !== "AUTO") return region;
  const tz = (timeZone ?? (typeof Intl !== "undefined" ? Intl.DateTimeFormat().resolvedOptions().timeZone : "") ?? "").toLowerCase();
  const loc = (locale ?? (typeof navigator !== "undefined" ? navigator.language : "") ?? "").toUpperCase();
  if (tz.includes("kampala") || loc.endsWith("-UG")) return "UG";
  if (loc.endsWith("-US")) return "US";
  if (loc.endsWith("-GB") || tz.includes("london")) return "UK";
  return "GLOBAL";
}

function matchesDateList(list: Array<[number, number, number]>, year: number, month: number, day: number): boolean {
  return list.some(([y, m, d]) => y === year && m === month && d === day);
}

/**
 * Parses standard `.ics` VEVENT blocks locally in-browser into CustomSpecialDay entries.
 * Never uploads calendar contents anywhere.
 */
export function parseIcsCalendar(icsText: string): CustomSpecialDay[] {
  const unfolded = icsText.replace(/\r?\n[ \t]/g, "");
  const blocks = unfolded.split(/BEGIN:VEVENT/i).slice(1);
  const results: CustomSpecialDay[] = [];
  const seen = new Set<string>();

  for (const block of blocks) {
    const endIdx = block.search(/END:VEVENT/i);
    const body = endIdx >= 0 ? block.slice(0, endIdx) : block;
    const summaryMatch = /^SUMMARY(?:;[^:]*)?:(.+)$/im.exec(body);
    const dtStartMatch = /^DTSTART(?:;[^:]*)?:(\d{4})(\d{2})(\d{2})/im.exec(body);
    if (!summaryMatch || !dtStartMatch) continue;

    const title = summaryMatch[1].replace(/\\,/g, ",").replace(/\\;/g, ";").replace(/\\n/gi, " ").trim();
    const month = Number(dtStartMatch[2]);
    const day = Number(dtStartMatch[3]);
    if (!title || month < 1 || month > 12 || day < 1 || day > 31) continue;

    const key = `${title.toLowerCase()}-${month}-${day}`;
    if (seen.has(key)) continue;
    seen.add(key);

    results.push({
      id: `ics-${month}-${day}-${results.length}`,
      title,
      month,
      day,
      emoji: /birthday/i.test(title) ? "🎂" : "📅",
      isPublicHolidayClosure: /holiday/i.test(title),
    });
  }
  return results;
}

export interface ResolveSpecialDayInput {
  date?: Date;
  userName?: string | null;
  userDateOfBirth?: string | null;
  patients?: Array<Pick<Patient, "id" | "name" | "dateOfBirth">>;
  conditions?: string[];
  medicineNames?: string[];
  region?: SpecialDayRegion;
  customEvents?: CustomSpecialDay[];
  timeZone?: string;
  locale?: string;
}

export function collectSpecialDaysForDate(input: ResolveSpecialDayInput): SpecialDayEvent[] {
  const date = input.date ?? new Date();
  const year = date.getFullYear();
  const month = date.getMonth() + 1;
  const day = date.getDate();
  const effectiveRegion = resolveEffectiveRegion(input.region ?? "AUTO", input.timeZone, input.locale);
  const safeFirst = input.userName?.trim().split(/\s+/)[0] || null;

  const events: SpecialDayEvent[] = [];

  // 1. User birthday
  const userParsed = parseBirthDate(input.userDateOfBirth);
  if (userParsed && birthdayMatches(userParsed, year, month, day)) {
    const age = userParsed.year && userParsed.year >= 1900 && userParsed.year < year ? year - userParsed.year : undefined;
    const ageLine = age ? `Wishing you a healthy, joyful year ${age}.` : "Wishing you a bright, healthy year ahead.";
    events.push({
      id: `user_birthday_${year}`,
      title: "Your Birthday",
      emoji: "🎂",
      category: "USER_BIRTHDAY",
      priority: PRIORITY.USER_BIRTHDAY,
      tone: "gold",
      shortGreeting: safeFirst ? `Happy Birthday, ${safeFirst}` : "Happy Birthday",
      bannerMessage: `${ageLine} Your birthday is a calm moment to confirm your profile and medicines stay up to date.`,
      notificationBody: `${ageLine} Take a minute today to celebrate — and review your health profile whenever you're ready.`,
      isPublicHolidayClosure: false,
      action: "ANNUAL_CHECKIN",
      actionLabel: "Annual Health Check-In",
      ageTurning: age,
    });
  }

  // 2. Family Hub birthdays
  for (const member of input.patients ?? []) {
    const parsed = parseBirthDate(member.dateOfBirth);
    if (!parsed || !birthdayMatches(parsed, year, month, day)) continue;
    const memberFirst = member.name?.trim().split(/\s+/)[0] || "your loved one";
    const age = parsed.year && parsed.year >= 1900 && parsed.year < year ? year - parsed.year : undefined;
    const pediatricHint = age !== undefined && age < 18
      ? ` Consider updating ${memberFirst}'s weight for accurate dosing context.`
      : "";
    events.push({
      id: `family_birthday_${member.id}_${year}`,
      title: `${memberFirst}'s Birthday`,
      emoji: "🎉",
      category: "FAMILY_BIRTHDAY",
      priority: PRIORITY.FAMILY_BIRTHDAY,
      tone: "gold",
      shortGreeting: `${memberFirst}'s Birthday`,
      bannerMessage: `Happy Birthday to ${memberFirst}!${pediatricHint}`,
      notificationBody: `It's ${memberFirst}'s birthday today!${pediatricHint}`,
      isPublicHolidayClosure: false,
      action: "FAMILY_BIRTHDAY",
      actionLabel: "Open Family Hub",
      relatedPatientId: member.id,
      ageTurning: age,
    });
  }

  // 3. Fixed global holidays
  if (month === 1 && day === 1) {
    events.push({
      id: `new_years_day_${year}`,
      title: "New Year's Day",
      emoji: "✨",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "sapphire",
      shortGreeting: "Happy New Year",
      bannerMessage: `Wishing you steady health and calm routines in ${year}. Note that pharmacies may run reduced hours today.`,
      notificationBody: `Happy New Year ${year}! Start strong with steady hydration and on-time doses.`,
      isPublicHolidayClosure: true,
      action: "INTERACTION_CHECK",
      actionLabel: "Safety Check",
    });
  } else if (month === 2 && day === 14) {
    events.push({
      id: `valentines_day_${year}`,
      title: "Valentine's Day",
      emoji: "❤️",
      category: "CULTURAL_OBSERVANCE",
      priority: PRIORITY.CULTURAL_OBSERVANCE,
      tone: "crimson",
      shortGreeting: "Happy Valentine's Day",
      bannerMessage: "Caring for your heart and staying consistent with your health is a gift to everyone who loves you.",
      notificationBody: "Happy Valentine's Day! Take a moment for your heart health today.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  } else if (month === 3 && day === 8) {
    events.push({
      id: `womens_day_${year}`,
      title: "International Women's Day",
      emoji: "💐",
      category: "CULTURAL_OBSERVANCE",
      priority: PRIORITY.CULTURAL_OBSERVANCE,
      tone: "emerald",
      shortGreeting: "International Women's Day",
      bannerMessage: "Celebrating women's health, resilience, and care leadership everywhere today.",
      notificationBody: "Happy International Women's Day! Prioritize your wellness today.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  } else if (month === 12 && day === 24) {
    events.push({
      id: `christmas_eve_${year}`,
      title: "Christmas Eve",
      emoji: "🎄",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "emerald",
      shortGreeting: "Happy Christmas Eve",
      bannerMessage: "Celebrating tonight? Keep medicines on schedule and review any food or alcohol precautions.",
      notificationBody: "Warm wishes this Christmas Eve! Keep regular dose times steady amid celebrations.",
      isPublicHolidayClosure: false,
      action: "INTERACTION_CHECK",
      actionLabel: "Holiday Precautions",
    });
  } else if (month === 12 && day === 25) {
    events.push({
      id: `christmas_day_${year}`,
      title: "Christmas Day",
      emoji: "🎄",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "crimson",
      shortGreeting: "Merry Christmas",
      bannerMessage: "Wishing you peace, warmth, and good health this Christmas. Enjoy the day while keeping essential doses on track.",
      notificationBody: `Merry Christmas${safeFirst ? `, ${safeFirst}` : ""}! Wishing you warmth, rest, and steady health today.`,
      isPublicHolidayClosure: true,
      action: "INTERACTION_CHECK",
      actionLabel: "Safety Check",
    });
  } else if (month === 12 && day === 26) {
    events.push({
      id: `boxing_day_${year}`,
      title: "Boxing Day",
      emoji: "🎁",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "emerald",
      shortGreeting: "Happy Boxing Day",
      bannerMessage: "Enjoy a restful Boxing Day. Some clinics and pharmacies may operate on holiday hours today.",
      notificationBody: "Happy Boxing Day! Take time to rest, hydrate, and stay steady with your routine.",
      isPublicHolidayClosure: true,
      action: "NONE",
    });
  } else if (month === 12 && day === 31) {
    events.push({
      id: `new_years_eve_${year}`,
      title: "New Year's Eve",
      emoji: "🥂",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "gold",
      shortGreeting: "Happy New Year's Eve",
      bannerMessage: "Heading into a late night? Check if any of your medications interact with alcohol or shifted sleep schedules.",
      notificationBody: "Happy New Year's Eve! Celebrate safely and double-check any precautions before tonight.",
      isPublicHolidayClosure: false,
      action: "INTERACTION_CHECK",
      actionLabel: "Safety Check",
    });
  }

  // 4. Movable global holidays
  const [easterMonth, easterDay] = computeEasterSunday(year);
  const goodFriday = new Date(year, easterMonth - 1, easterDay - 2);
  if (month === goodFriday.getMonth() + 1 && day === goodFriday.getDate()) {
    events.push({
      id: `good_friday_${year}`,
      title: "Good Friday",
      emoji: "🌿",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "sapphire",
      shortGreeting: "Good Friday",
      bannerMessage: "Traveling for the long weekend? Double-check your medication travel kit and refill supply.",
      notificationBody: "Good Friday. Clinics and pharmacies may close early today — stay stocked and on schedule.",
      isPublicHolidayClosure: true,
      action: "TRAVEL_CHECK",
      actionLabel: "Travel Checklist",
    });
  }
  if (month === easterMonth && day === easterDay) {
    events.push({
      id: `easter_sunday_${year}`,
      title: "Easter Sunday",
      emoji: "🌸",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "emerald",
      shortGreeting: "Happy Easter",
      bannerMessage: "Wishing you renewal, joy, and lasting health this Easter Sunday.",
      notificationBody: `Happy Easter${safeFirst ? `, ${safeFirst}` : ""}! Enjoy the celebration and keep your daily care steady.`,
      isPublicHolidayClosure: true,
      action: "TRAVEL_CHECK",
      actionLabel: "Travel Checklist",
    });
  }

  const thanksgivingDay = nthWeekdayOfMonth(year, 11, 4, 4);
  if (month === 11 && day === thanksgivingDay && (effectiveRegion === "US" || effectiveRegion === "GLOBAL")) {
    events.push({
      id: `thanksgiving_${year}`,
      title: "Thanksgiving",
      emoji: "🍂",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "amber",
      shortGreeting: "Happy Thanksgiving",
      bannerMessage: "Wishing you gratitude and good health today. Check meal-timing precautions for your medications if feasting.",
      notificationBody: "Happy Thanksgiving! Enjoy the meal and keep medication timing comfortable and steady.",
      isPublicHolidayClosure: true,
      action: "INTERACTION_CHECK",
      actionLabel: "Safety Check",
    });
  }

  if (month === 5 && day === nthWeekdayOfMonth(year, 5, 0, 2)) {
    events.push({
      id: `mothers_day_${year}`,
      title: "Mother's Day",
      emoji: "🌷",
      category: "CULTURAL_OBSERVANCE",
      priority: PRIORITY.CULTURAL_OBSERVANCE,
      tone: "crimson",
      shortGreeting: "Happy Mother's Day",
      bannerMessage: "Honoring the mothers and caregivers who keep families healthy every day.",
      notificationBody: "Happy Mother's Day! Celebrate the caregivers in your life today.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  }

  if (month === 6 && day === nthWeekdayOfMonth(year, 6, 0, 3)) {
    events.push({
      id: `fathers_day_${year}`,
      title: "Father's Day",
      emoji: "👔",
      category: "CULTURAL_OBSERVANCE",
      priority: PRIORITY.CULTURAL_OBSERVANCE,
      tone: "sapphire",
      shortGreeting: "Happy Father's Day",
      bannerMessage: "Honoring fathers and mentors today — and encouraging steady preventive care.",
      notificationBody: "Happy Father's Day! Wishing strength, balance, and lasting health today.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  }

  // 5. Regional holidays
  if (effectiveRegion === "UG") {
    const ugHolidays: Array<[number, number, string]> = [
      [1, 26, "Liberation Day"],
      [2, 16, "Janani Luwum Day"],
      [5, 1, "Labour Day"],
      [6, 3, "Martyrs' Day"],
      [6, 9, "Heroes' Day"],
      [10, 9, "Independence Day"],
    ];
    const match = ugHolidays.find(([m, d]) => m === month && d === day);
    if (match) {
      const title = match[2];
      const isIndep = title.includes("Independence");
      events.push({
        id: `ug_${title.toLowerCase().replace(/[^a-z]+/g, "_")}_${year}`,
        title,
        emoji: isIndep ? "🇺🇬" : "✨",
        category: "NATIONAL_HOLIDAY",
        priority: PRIORITY.NATIONAL_HOLIDAY,
        tone: isIndep ? "gold" : "amber",
        shortGreeting: `Happy ${title}`,
        bannerMessage: `Wishing you a safe and restful ${title}. Local pharmacies may run reduced hours today.`,
        notificationBody: `Happy ${title}! Stay hydrated and keep your scheduled doses steady.`,
        isPublicHolidayClosure: true,
        action: isIndep ? "TRAVEL_CHECK" : "NONE",
        actionLabel: isIndep ? "Travel Checklist" : undefined,
      });
    }
  } else if (effectiveRegion === "US") {
    if (month === 1 && day === nthWeekdayOfMonth(year, 1, 1, 3)) {
      events.push({
        id: `us_mlk_${year}`,
        title: "MLK Jr. Day",
        emoji: "🕊️",
        category: "NATIONAL_HOLIDAY",
        priority: PRIORITY.NATIONAL_HOLIDAY,
        tone: "sapphire",
        shortGreeting: "MLK Jr. Day",
        bannerMessage: "A day of service and reflection. Many pharmacies operate on modified hours today.",
        notificationBody: "Honoring Dr. Martin Luther King Jr. today. Stay well and on schedule.",
        isPublicHolidayClosure: true,
        action: "NONE",
      });
    }
    if (month === 7 && day === 4) {
      events.push({
        id: `us_independence_${year}`,
        title: "Independence Day",
        emoji: "🎆",
        category: "NATIONAL_HOLIDAY",
        priority: PRIORITY.NATIONAL_HOLIDAY,
        tone: "sapphire",
        shortGreeting: "Happy 4th of July",
        bannerMessage: "Celebrating safely today? Keep medications out of heat and review alcohol precautions if celebrating.",
        notificationBody: "Happy Independence Day! Stay hydrated in the heat and keep essential doses on time.",
        isPublicHolidayClosure: true,
        action: "TRAVEL_CHECK",
        actionLabel: "Travel Checklist",
      });
    }
  } else if (effectiveRegion === "UK") {
    if (month === 5 && day === lastWeekdayOfMonth(year, 5, 1)) {
      events.push({
        id: `uk_spring_bank_${year}`,
        title: "Spring Bank Holiday",
        emoji: "🌼",
        category: "NATIONAL_HOLIDAY",
        priority: PRIORITY.NATIONAL_HOLIDAY,
        tone: "emerald",
        shortGreeting: "Spring Bank Holiday",
        bannerMessage: "Enjoy the bank holiday. Remember some UK pharmacies may run holiday opening hours.",
        notificationBody: "Happy Spring Bank Holiday! Rest well and keep your medications on track.",
        isPublicHolidayClosure: true,
        action: "NONE",
      });
    }
  }

  // 6. Lunar observances (2025-2030)
  if (matchesDateList(RAMADAN_START, year, month, day)) {
    events.push({
      id: `ramadan_start_${year}`,
      title: "Ramadan Begins",
      emoji: "🌙",
      category: "CULTURAL_OBSERVANCE",
      priority: PRIORITY.CULTURAL_OBSERVANCE,
      tone: "emerald",
      shortGreeting: "Ramadan Mubarak",
      bannerMessage: "Fasting this month? Review safe dose-timing adjustments with your clinician or pharmacist.",
      notificationBody: "Ramadan Mubarak! If fasting, review medication timing with your doctor or pharmacist.",
      isPublicHolidayClosure: false,
      action: "INTERACTION_CHECK",
      actionLabel: "Safety Check",
    });
  }
  if (matchesDateList(EID_AL_FITR, year, month, day)) {
    events.push({
      id: `eid_fitr_${year}`,
      title: "Eid al-Fitr",
      emoji: "🌙",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "gold",
      shortGreeting: "Eid Mubarak",
      bannerMessage: "Wishing you peace, joy, and good health this Eid al-Fitr. Some pharmacies may observe holiday hours.",
      notificationBody: "Eid Mubarak! Wishing you warmth, celebration, and steady health today.",
      isPublicHolidayClosure: true,
      action: "NONE",
    });
  }
  if (matchesDateList(EID_AL_ADHA, year, month, day)) {
    events.push({
      id: `eid_adha_${year}`,
      title: "Eid al-Adha",
      emoji: "🌙",
      category: "MAJOR_HOLIDAY",
      priority: PRIORITY.MAJOR_HOLIDAY,
      tone: "gold",
      shortGreeting: "Eid al-Adha Mubarak",
      bannerMessage: "Wishing you blessings and lasting wellness this Eid al-Adha.",
      notificationBody: "Eid Mubarak! Enjoy time with loved ones while keeping essential doses on track.",
      isPublicHolidayClosure: true,
      action: "NONE",
    });
  }

  // 7. Condition-matched health awareness days
  const haystack = [...(input.conditions ?? []), ...(input.medicineNames ?? [])].join(" ").toLowerCase();
  if (month === 4 && day === 25 && /malaria|artemether|lumefantrine|coartem|quinine|artesunate/.test(haystack)) {
    events.push({
      id: `world_malaria_day_${year}`,
      title: "World Malaria Day",
      emoji: "🦟",
      category: "HEALTH_AWARENESS",
      priority: PRIORITY.HEALTH_AWARENESS,
      tone: "emerald",
      shortGreeting: "World Malaria Day",
      bannerMessage: "Always complete full antimalarial courses and sleep under a treated net to protect your household.",
      notificationBody: "World Malaria Day: finishing full prescribed courses protects you and your community.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  }
  if (month === 5 && day === 17 && /hypertension|blood pressure|amlodipine|losartan|lisinopril|atenolol|nifedipine|hydrochlorothiazide/.test(haystack)) {
    events.push({
      id: `world_hypertension_day_${year}`,
      title: "World Hypertension Day",
      emoji: "💓",
      category: "HEALTH_AWARENESS",
      priority: PRIORITY.HEALTH_AWARENESS,
      tone: "crimson",
      shortGreeting: "World Hypertension Day",
      bannerMessage: "A gentle reminder to check your blood pressure trend and keep daily doses evenly spaced.",
      notificationBody: "World Hypertension Day: consistent daily dosing protects long-term heart and kidney health.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  }
  if (month === 10 && day === 10 && /anxiety|depression|mental|sleep|insomnia|sertraline|fluoxetine|escitalopram|amitriptyline/.test(haystack)) {
    events.push({
      id: `world_mental_health_day_${year}`,
      title: "World Mental Health Day",
      emoji: "🧠",
      category: "HEALTH_AWARENESS",
      priority: PRIORITY.HEALTH_AWARENESS,
      tone: "sapphire",
      shortGreeting: "World Mental Health Day",
      bannerMessage: "Pause for three slow breaths today — steady rest, hydration, and medication consistency support calm.",
      notificationBody: "World Mental Health Day: be kind to yourself and check in on your mood today.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  }
  if (month === 11 && day === 14 && /diabetes|insulin|metformin|glimepiride|gliclazide|empagliflozin|sitagliptin|glucose/.test(haystack)) {
    events.push({
      id: `world_diabetes_day_${year}`,
      title: "World Diabetes Day",
      emoji: "💙",
      category: "HEALTH_AWARENESS",
      priority: PRIORITY.HEALTH_AWARENESS,
      tone: "sapphire",
      shortGreeting: "World Diabetes Day",
      bannerMessage: "Consistent meal and medication timing helps keep blood glucose steadier through the day.",
      notificationBody: "World Diabetes Day: small daily habits make a big difference for glucose balance.",
      isPublicHolidayClosure: false,
      action: "NONE",
    });
  }

  // 8. Custom / imported local `.ics` calendar events
  for (const ev of input.customEvents ?? []) {
    if (ev.month === month && ev.day === day) {
      events.push({
        id: `custom_${ev.id}_${year}`,
        title: ev.title,
        emoji: ev.emoji || "📅",
        category: "CALENDAR_EVENT",
        priority: PRIORITY.CALENDAR_EVENT,
        tone: "amber",
        shortGreeting: ev.title,
        bannerMessage: `From your local calendar: ${ev.title}. Stay steady with your care routine today.`,
        notificationBody: `Reminder from your local calendar: ${ev.title}.`,
        isPublicHolidayClosure: Boolean(ev.isPublicHolidayClosure),
        action: "NONE",
      });
    }
  }

  return events;
}

export function resolveSpecialDayForDate(input: ResolveSpecialDayInput): SpecialDayEvent | null {
  const events = collectSpecialDaysForDate(input);
  if (events.length === 0) return null;
  const sorted = [...events].sort((a, b) => b.priority - a.priority);
  const primary = sorted[0];
  const secondaryHoliday = sorted
    .slice(1)
    .find((e) => e.category === "MAJOR_HOLIDAY" || e.category === "NATIONAL_HOLIDAY");

  if (
    secondaryHoliday &&
    (primary.category === "USER_BIRTHDAY" || primary.category === "FAMILY_BIRTHDAY")
  ) {
    return {
      ...primary,
      shortGreeting: `${primary.shortGreeting} & ${secondaryHoliday.shortGreeting}`,
      secondaryTag: `${secondaryHoliday.emoji} ${secondaryHoliday.title}`,
      isPublicHolidayClosure: primary.isPublicHolidayClosure || secondaryHoliday.isPublicHolidayClosure,
    };
  }
  return primary;
}

export function computeHolidayRefillAdvisory(
  medicines: Medicine[],
  reminders: Reminder[],
  options?: {
    date?: Date;
    region?: SpecialDayRegion;
    customEvents?: CustomSpecialDay[];
    lookaheadDays?: number;
    timeZone?: string;
    locale?: string;
  }
): HolidayRefillAdvisory | null {
  if (!medicines.length) return null;
  const base = options?.date ?? new Date();
  const lookahead = options?.lookaheadDays ?? 5;

  let upcoming: { daysUntil: number; holiday: SpecialDayEvent } | null = null;
  for (let offset = 1; offset <= lookahead; offset++) {
    const probe = new Date(base);
    probe.setDate(probe.getDate() + offset);
    const dayEvents = collectSpecialDaysForDate({
      date: probe,
      region: options?.region ?? "AUTO",
      customEvents: options?.customEvents ?? [],
      timeZone: options?.timeZone,
      locale: options?.locale,
    });
    const closure = dayEvents.find((e) => e.isPublicHolidayClosure);
    if (closure) {
      upcoming = { daysUntil: offset, holiday: closure };
      break;
    }
  }

  if (!upcoming) return null;
  const threshold = upcoming.daysUntil + 2;
  const affected: string[] = [];
  for (const med of medicines) {
    const status = calculateRefillStatus(med, reminders);
    if (status && status.daysRemaining !== null && status.daysRemaining <= threshold) {
      if (!affected.includes(med.name)) affected.push(med.name);
    }
  }

  if (affected.length === 0) return null;
  return {
    holidayTitle: upcoming.holiday.title,
    holidayEmoji: upcoming.holiday.emoji,
    daysUntilHoliday: upcoming.daysUntil,
    affectedMedicines: affected,
  };
}
