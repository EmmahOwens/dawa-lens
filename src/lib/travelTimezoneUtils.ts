import type { Reminder } from "@/contexts/AppContext";

const DESTINATION_IANA_MAP: Record<string, string> = {
  uganda: "Africa/Kampala",
  kampala: "Africa/Kampala",
  entebbe: "Africa/Kampala",
  kenya: "Africa/Nairobi",
  nairobi: "Africa/Nairobi",
  tanzania: "Africa/Dar_es_Salaam",
  rwanda: "Africa/Kigali",
  kigali: "Africa/Kigali",
  burundi: "Africa/Bujumbura",
  ethiopia: "Africa/Addis_Ababa",
  southafrica: "Africa/Johannesburg",
  johannesburg: "Africa/Johannesburg",
  capetown: "Africa/Johannesburg",
  nigeria: "Africa/Lagos",
  lagos: "Africa/Lagos",
  ghana: "Africa/Accra",
  egypt: "Africa/Cairo",
  cairo: "Africa/Cairo",
  morocco: "Africa/Casablanca",
  uae: "Asia/Dubai",
  dubai: "Asia/Dubai",
  qatar: "Asia/Qatar",
  doha: "Asia/Qatar",
  saudiarabia: "Asia/Riyadh",
  uk: "Europe/London",
  unitedkingdom: "Europe/London",
  london: "Europe/London",
  england: "Europe/London",
  ireland: "Europe/Dublin",
  france: "Europe/Paris",
  paris: "Europe/Paris",
  germany: "Europe/Berlin",
  berlin: "Europe/Berlin",
  netherlands: "Europe/Amsterdam",
  amsterdam: "Europe/Amsterdam",
  belgium: "Europe/Brussels",
  italy: "Europe/Rome",
  spain: "Europe/Madrid",
  switzerland: "Europe/Zurich",
  sweden: "Europe/Stockholm",
  turkey: "Europe/Istanbul",
  istanbul: "Europe/Istanbul",
  india: "Asia/Kolkata",
  mumbai: "Asia/Kolkata",
  delhi: "Asia/Kolkata",
  china: "Asia/Shanghai",
  beijing: "Asia/Shanghai",
  japan: "Asia/Tokyo",
  tokyo: "Asia/Tokyo",
  singapore: "Asia/Singapore",
  malaysia: "Asia/Kuala_Lumpur",
  thailand: "Asia/Bangkok",
  usa: "America/New_York",
  unitedstates: "America/New_York",
  newyork: "America/New_York",
  washington: "America/New_York",
  boston: "America/New_York",
  chicago: "America/Chicago",
  losangeles: "America/Los_Angeles",
  california: "America/Los_Angeles",
  sanfrancisco: "America/Los_Angeles",
  seattle: "America/Los_Angeles",
  canada: "America/Toronto",
  toronto: "America/Toronto",
  vancouver: "America/Vancouver",
  brazil: "America/Sao_Paulo",
  australia: "Australia/Sydney",
  sydney: "Australia/Sydney",
  newzealand: "Pacific/Auckland",
};

const BACKUP_STORAGE_KEY = "dawa_travel_shift_backup_v1";

export interface TravelShiftReminderPreview {
  reminderId: string;
  medicineName: string;
  dose: string;
  originalTime: string;
  shiftedTime: string;
}

export interface TravelSchedulePreview {
  homeTimezone: string;
  destinationTimezone: string;
  departureDate: string;
  homeOffsetMinutes: number;
  destOffsetMinutes: number;
  deltaMinutes: number;
  deltaHours: number;
  requiresGradualShift: boolean;
  advisory: string;
  reminders: TravelShiftReminderPreview[];
}

export interface TravelShiftBackup {
  appliedAt: string;
  destination: string;
  homeTimezone: string;
  destinationTimezone: string;
  originalTimes: Record<string, string>;
}

function normalizeLookupKey(raw: string): string {
  return raw.toLowerCase().replace(/[^a-z]/g, "");
}

export function resolveDestinationIanaTimezone(
  destination: string,
  fallbackUtcOffsetHours?: number | null
): string {
  const key = normalizeLookupKey(destination);
  if (DESTINATION_IANA_MAP[key]) return DESTINATION_IANA_MAP[key];
  for (const [k, tz] of Object.entries(DESTINATION_IANA_MAP)) {
    if (key.includes(k) || (key.length >= 4 && k.includes(key))) {
      return tz;
    }
  }
  if (typeof fallbackUtcOffsetHours === "number" && Number.isFinite(fallbackUtcOffsetHours)) {
    const rounded = Math.round(fallbackUtcOffsetHours);
    // Etc/GMT signs are inverted relative to standard UTC offsets
    const sign = rounded >= 0 ? "-" : "+";
    return `Etc/GMT${sign}${Math.abs(rounded)}`;
  }
  return "UTC";
}

export function getDstAwareOffsetMinutes(ianaTimezone: string, date: Date = new Date()): number {
  try {
    const parts = new Intl.DateTimeFormat("en-US", {
      timeZone: ianaTimezone,
      timeZoneName: "shortOffset",
    }).formatToParts(date);
    const tzPart = parts.find((p) => p.type === "timeZoneName")?.value || "GMT";
    if (tzPart === "GMT" || tzPart === "UTC") return 0;
    const match = tzPart.match(/GMT([+-])(\d{1,2})(?::?(\d{2}))?/i);
    if (!match) return 0;
    const sign = match[1] === "-" ? -1 : 1;
    const hours = parseInt(match[2], 10);
    const mins = match[3] ? parseInt(match[3], 10) : 0;
    return sign * (hours * 60 + mins);
  } catch {
    return 0;
  }
}

export function shiftTimeSlot(hhmm: string, deltaMinutes: number): string {
  const match = hhmm.trim().match(/^(\d{1,2}):(\d{2})$/);
  if (!match) return hhmm.trim();
  const h = parseInt(match[1], 10);
  const m = parseInt(match[2], 10);
  if (h < 0 || h > 23 || m < 0 || m > 59) return hhmm.trim();
  const total = ((h * 60 + m + deltaMinutes) % 1440 + 1440) % 1440;
  const nh = Math.floor(total / 60);
  const nm = total % 60;
  return `${String(nh).padStart(2, "0")}:${String(nm).padStart(2, "0")}`;
}

export function shiftTimeString(timeCsv: string, deltaMinutes: number): string {
  return timeCsv
    .split(",")
    .map((s) => shiftTimeSlot(s, deltaMinutes))
    .filter(Boolean)
    .join(", ");
}

export function computeTravelSchedulePreview(
  reminders: Reminder[],
  homeTimezone: string,
  destinationTimezone: string,
  departureDate: Date = new Date()
): TravelSchedulePreview {
  const homeOffsetMinutes = getDstAwareOffsetMinutes(homeTimezone, departureDate);
  const destOffsetMinutes = getDstAwareOffsetMinutes(destinationTimezone, departureDate);
  // Equivalent destination clock time for the same biological interval as home clock time
  const deltaMinutes = destOffsetMinutes - homeOffsetMinutes;
  const deltaHours = Number((deltaMinutes / 60).toFixed(1));
  const absHours = Math.abs(deltaHours);
  const requiresGradualShift = absHours >= 4;

  const advisory =
    deltaMinutes === 0
      ? "No clock shift detected between your home timezone and destination on this date."
      : requiresGradualShift
      ? `Large shift (${deltaHours > 0 ? "+" : ""}${deltaHours}h, DST-aware). For sensitive medications (insulin, antiretrovirals, blood thinners), shift doses gradually by 1–2 hours per day.`
      : `Moderate shift (${deltaHours > 0 ? "+" : ""}${deltaHours}h, DST-aware). You can safely adjust to local destination times upon arrival.`;

  const activeReminders = reminders.filter((r) => r.enabled && r.repeatSchedule !== "as_needed");
  const previews: TravelShiftReminderPreview[] = activeReminders.map((r) => ({
    reminderId: r.id,
    medicineName: r.medicineName,
    dose: r.dose,
    originalTime: r.time,
    shiftedTime: shiftTimeString(r.time, deltaMinutes),
  }));

  return {
    homeTimezone,
    destinationTimezone,
    departureDate: departureDate.toISOString().slice(0, 10),
    homeOffsetMinutes,
    destOffsetMinutes,
    deltaMinutes,
    deltaHours,
    requiresGradualShift,
    advisory,
    reminders: previews,
  };
}

export function saveTravelShiftBackup(backup: TravelShiftBackup): void {
  try {
    localStorage.setItem(BACKUP_STORAGE_KEY, JSON.stringify(backup));
  } catch {}
}

export function loadTravelShiftBackup(): TravelShiftBackup | null {
  try {
    const raw = localStorage.getItem(BACKUP_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as TravelShiftBackup;
    if (!parsed || typeof parsed.originalTimes !== "object") return null;
    return parsed;
  } catch {
    return null;
  }
}

export function clearTravelShiftBackup(): void {
  try {
    localStorage.removeItem(BACKUP_STORAGE_KEY);
  } catch {}
}
