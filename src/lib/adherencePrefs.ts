export interface AdherencePrefs {
  defaultSnoozeMinutes: number;
  quietHoursEnabled: boolean;
  quietHoursStart: string;
  quietHoursEnd: string;
  quietHoursAllowCriticalMeds: boolean;
}

const STORAGE_KEY = "dawa_adherence_prefs";

export const DEFAULT_ADHERENCE_PREFS: AdherencePrefs = {
  defaultSnoozeMinutes: 15,
  quietHoursEnabled: false,
  quietHoursStart: "22:00",
  quietHoursEnd: "07:00",
  quietHoursAllowCriticalMeds: true,
};

export function getAdherencePrefs(): AdherencePrefs {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { ...DEFAULT_ADHERENCE_PREFS };
    const parsed = JSON.parse(raw) as Partial<AdherencePrefs>;
    const snooze = Number(parsed.defaultSnoozeMinutes);
    return {
      defaultSnoozeMinutes:
        Number.isFinite(snooze) && snooze >= 1 && snooze <= 120
          ? Math.round(snooze)
          : DEFAULT_ADHERENCE_PREFS.defaultSnoozeMinutes,
      quietHoursEnabled: Boolean(parsed.quietHoursEnabled),
      quietHoursStart:
        typeof parsed.quietHoursStart === "string" && /^\d{2}:\d{2}$/.test(parsed.quietHoursStart)
          ? parsed.quietHoursStart
          : DEFAULT_ADHERENCE_PREFS.quietHoursStart,
      quietHoursEnd:
        typeof parsed.quietHoursEnd === "string" && /^\d{2}:\d{2}$/.test(parsed.quietHoursEnd)
          ? parsed.quietHoursEnd
          : DEFAULT_ADHERENCE_PREFS.quietHoursEnd,
      quietHoursAllowCriticalMeds:
        parsed.quietHoursAllowCriticalMeds !== undefined
          ? Boolean(parsed.quietHoursAllowCriticalMeds)
          : DEFAULT_ADHERENCE_PREFS.quietHoursAllowCriticalMeds,
    };
  } catch {
    return { ...DEFAULT_ADHERENCE_PREFS };
  }
}

export function saveAdherencePrefs(partial: Partial<AdherencePrefs>): AdherencePrefs {
  const next: AdherencePrefs = { ...getAdherencePrefs(), ...partial };
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // ignore storage quota errors
  }
  return next;
}

function parseHhMm(hhmm: string): number | null {
  const parts = hhmm.trim().split(":");
  if (parts.length !== 2) return null;
  const h = Number(parts[0]);
  const m = Number(parts[1]);
  if (!Number.isInteger(h) || !Number.isInteger(m) || h < 0 || h > 23 || m < 0 || m > 59) {
    return null;
  }
  return h * 60 + m;
}

export function isTimeInQuietWindow(
  currentMinutes: number,
  startHhMm: string,
  endHhMm: string
): boolean {
  const start = parseHhMm(startHhMm);
  const end = parseHhMm(endHhMm);
  if (start === null || end === null || start === end) return false;
  if (start < end) {
    return currentMinutes >= start && currentMinutes < end;
  }
  // Overnight wraparound (e.g. 22:00 -> 07:00)
  return currentMinutes >= start || currentMinutes < end;
}

export function isWithinQuietHours(
  now: Date = new Date(),
  prefs: AdherencePrefs = getAdherencePrefs()
): boolean {
  if (!prefs.quietHoursEnabled) return false;
  const mins = now.getHours() * 60 + now.getMinutes();
  return isTimeInQuietWindow(mins, prefs.quietHoursStart, prefs.quietHoursEnd);
}
