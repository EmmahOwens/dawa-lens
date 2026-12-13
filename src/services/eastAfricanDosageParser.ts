/**
 * East African / Ugandan Prescription Shorthand & Schedule Parser.
 *
 * Deterministically parses local handwritten/OCR dosing patterns offline:
 *   - AxB tablet x frequency: `2x3` (2 tablets, 3x/day), `3x1`, `1x2`, `1/2x2`
 *   - Morning+Afternoon+Evening slots: `1+0+1`, `1+1+1`, `2+0+2`
 *   - Clinical abbreviations: `OD`, `BD`, `BID`, `TDS`, `TID`, `QID`, `QDS`, `STAT`, `PRN`, `NOCTE`, `MANE`
 *   - Commonwealth duration fractions: `5/7`, `x5/7` (5 days), `2/52` (14 days), `1/12` (30 days)
 *   - Strengths & volumes: `500mg`, `250 mg`, `1g`, `5ml`, `100mcg`
 *
 * CLINICAL SAFETY GUARDRAIL:
 * Always returns `requiresConfirmation: true` with a plain-language `confirmationPrompt`
 * so patients explicitly verify or edit parsed dosing before alarms are scheduled.
 */

export interface ParsedScheduleHint {
  strength: string | null;
  shorthandCode: string | null;
  doseQty: number | null;
  timesPerDay: number | null;
  intervalHours: number | null;
  durationDays: number | null;
  slots: string[];
  frequencyLabel: string | null;
  confirmationPrompt: string | null;
  requiresConfirmation: true;
}

interface ShorthandSpec {
  timesPerDay: number | null;
  intervalHours: number | null;
  slots: string[];
  label: string;
}

const SHORTHAND_SPECS: Record<string, ShorthandSpec> = {
  OD: { timesPerDay: 1, intervalHours: 24, slots: ["morning"], label: "once daily" },
  BD: { timesPerDay: 2, intervalHours: 12, slots: ["morning", "evening"], label: "twice daily" },
  BID: { timesPerDay: 2, intervalHours: 12, slots: ["morning", "evening"], label: "twice daily" },
  TDS: { timesPerDay: 3, intervalHours: 8, slots: ["morning", "afternoon", "night"], label: "3 times daily" },
  TID: { timesPerDay: 3, intervalHours: 8, slots: ["morning", "afternoon", "night"], label: "3 times daily" },
  QID: { timesPerDay: 4, intervalHours: 6, slots: ["morning", "noon", "evening", "night"], label: "4 times daily" },
  QDS: { timesPerDay: 4, intervalHours: 6, slots: ["morning", "noon", "evening", "night"], label: "4 times daily" },
  STAT: { timesPerDay: 1, intervalHours: null, slots: ["now"], label: "immediately (single dose)" },
  PRN: { timesPerDay: null, intervalHours: null, slots: [], label: "as needed" },
  NOCTE: { timesPerDay: 1, intervalHours: 24, slots: ["night"], label: "once daily at night" },
  MANE: { timesPerDay: 1, intervalHours: 24, slots: ["morning"], label: "once daily in the morning" },
};

function defaultSlotsForFreq(timesPerDay: number | null): string[] {
  if (timesPerDay === 1) return ["morning"];
  if (timesPerDay === 2) return ["morning", "evening"];
  if (timesPerDay === 3) return ["morning", "afternoon", "night"];
  if (timesPerDay === 4) return ["morning", "noon", "evening", "night"];
  return [];
}

function formatQty(qty: number): string {
  if (qty === 0.5) return "half a tablet";
  if (qty === 1) return "1 tablet";
  return Number.isInteger(qty) ? `${qty} tablets` : `${qty} tablets`;
}

export function parseEastAfricanDosage(text: string): ParsedScheduleHint {
  const input = (text || "").trim();

  const strengthMatch = input.match(/\b(\d+(?:\.\d+)?)\s*(mg|mcg|g|ml|iu)\b/i);
  const strength = strengthMatch
    ? `${strengthMatch[1]}${strengthMatch[2].toLowerCase()}`
    : null;

  // Duration: e.g., x5/7, 5/7 (days), 2/52 (weeks), 1/12 (months), or "5 days"
  let durationDays: number | null = null;
  const durFrac = input.match(/(?:^|[\s,xX*])(\d{1,2})\s*\/\s*(7|52|12)\b/);
  const durWord = input.match(/\b(\d{1,2})\s*(days?|weeks?|wks?)\b/i);
  if (durFrac) {
    const num = parseInt(durFrac[1], 10);
    const unit = parseInt(durFrac[2], 10);
    if (unit === 7) durationDays = num;
    else if (unit === 52) durationDays = num * 7;
    else if (unit === 12) durationDays = num * 30;
  } else if (durWord) {
    const num = parseInt(durWord[1], 10);
    durationDays = durWord[2].toLowerCase().startsWith("w") ? num * 7 : num;
  }

  let doseQty: number | null = null;
  let timesPerDay: number | null = null;
  let intervalHours: number | null = null;
  let slots: string[] = [];
  let frequencyLabel: string | null = null;
  let shorthandCode: string | null = null;

  const plusMatch = input.match(/\b(\d+)\s*\+\s*(\d+)\s*\+\s*(\d+)\b/);
  const axbMatch = input.match(/\b(1\/2|\d+(?:\.\d+)?)\s*[xX*]\s*([1-6])(?!\s*\/)\b/);
  const abbrMatch = input.match(/\b(OD|BD|BID|TDS|TID|QID|QDS|STAT|PRN|NOCTE|MANE)\b/i);

  if (plusMatch) {
    const mVal = parseInt(plusMatch[1], 10);
    const aVal = parseInt(plusMatch[2], 10);
    const eVal = parseInt(plusMatch[3], 10);
    const active: Array<[string, number]> = (
      [
        ["morning", mVal],
        ["afternoon", aVal],
        ["evening", eVal],
      ] as Array<[string, number]>
    ).filter(([, v]) => v > 0);

    slots = active.map(([name]) => name);
    timesPerDay = active.length;
    doseQty = active.length > 0 ? active[0][1] : null;
    intervalHours = timesPerDay > 0 ? Math.floor(24 / timesPerDay) : null;
    shorthandCode = `${mVal}+${aVal}+${eVal}`;
    if (timesPerDay > 0 && doseQty !== null) {
      frequencyLabel = `${formatQty(doseQty)}, ${timesPerDay}x daily (${slots.join(", ")})`;
    }
  } else if (axbMatch) {
    const rawQty = axbMatch[1];
    doseQty = rawQty === "1/2" ? 0.5 : parseFloat(rawQty);
    timesPerDay = parseInt(axbMatch[2], 10);
    intervalHours = Math.max(1, Math.floor(24 / timesPerDay));
    slots = defaultSlotsForFreq(timesPerDay);
    shorthandCode = `${rawQty}x${timesPerDay}`;
    const freqWords =
      timesPerDay === 1
        ? "once daily"
        : timesPerDay === 2
          ? "twice daily"
          : `${timesPerDay} times daily`;
    frequencyLabel = `${formatQty(doseQty)}, ${freqWords} (every ${intervalHours}h)`;
  } else if (abbrMatch) {
    const code = abbrMatch[1].toUpperCase();
    const spec = SHORTHAND_SPECS[code];
    timesPerDay = spec.timesPerDay;
    intervalHours = spec.intervalHours;
    slots = [...spec.slots];
    shorthandCode = code;
    frequencyLabel = `${code} (${spec.label})`;
  }

  const parts: string[] = [];
  if (strength) parts.push(strength);
  if (frequencyLabel) parts.push(frequencyLabel);
  if (durationDays !== null) parts.push(`for ${durationDays} days`);

  return {
    strength,
    shorthandCode,
    doseQty,
    timesPerDay,
    intervalHours,
    durationDays,
    slots,
    frequencyLabel,
    confirmationPrompt: parts.length > 0 ? parts.join(" — ") : null,
    requiresConfirmation: true,
  };
}
