/**
 * GS1 Pharmaceutical Barcode & DataMatrix Application Identifier (AI) Parser.
 * Supports AI 01 (GTIN-14 + Modulo-10 check digit), AI 17 (Expiry YYMMDD, incl. DD=00 month-end),
 * AI 10 (Batch/Lot, variable length up to 20 chars), and AI 21 (Serial, variable length up to 20 chars).
 * Also normalizes plain EAN-13 / UPC-A barcodes into 14-digit GTINs.
 */

export type ExpiryStatus = "EXPIRED" | "EXPIRING_SOON" | "VALID" | "UNKNOWN";

export interface Gs1PackData {
  raw: string;
  gtin: string | null;
  gtinCheckDigitValid: boolean | null;
  expiryDate: string | null; // ISO YYYY-MM-DD
  batchNumber: string | null;
  serialNumber: string | null;
  isGs1: boolean;
}

export interface ExpiryStatusResult {
  status: ExpiryStatus;
  daysUntilExpiry: number | null;
  label: string;
}

const FNC1 = "\u001D";

/**
 * Validates the GS1 Modulo-10 check digit for a 14-digit GTIN.
 */
export function validateGtin14CheckDigit(gtin: string): boolean {
  if (!/^\d{14}$/.test(gtin)) return false;
  let sum = 0;
  for (let i = 0; i < 13; i++) {
    const digit = Number(gtin[i]);
    // From right to left excluding check digit: positions 1, 3, 5... get weight 3.
    // For 14-digit GTIN (indices 0..12): even indices get weight 3, odd get weight 1.
    sum += i % 2 === 0 ? digit * 3 : digit;
  }
  const expected = (10 - (sum % 10)) % 10;
  return expected === Number(gtin[13]);
}

function parseGs1ExpiryToIso(yymmdd: string): string | null {
  if (!/^\d{6}$/.test(yymmdd)) return null;
  const yy = Number(yymmdd.slice(0, 2));
  const mm = Number(yymmdd.slice(2, 4));
  const ddRaw = Number(yymmdd.slice(4, 6));
  if (mm < 1 || mm > 12) return null;

  // GS1 2-digit year pivot: 00..79 -> 2000..2079, 80..99 -> 1980..1999
  const year = yy <= 79 ? 2000 + yy : 1900 + yy;
  const lastDayOfMonth = new Date(Date.UTC(year, mm, 0)).getUTCDate();
  const day = ddRaw === 0 ? lastDayOfMonth : ddRaw;
  if (day < 1 || day > lastDayOfMonth) return null;

  return `${year.toString().padStart(4, "0")}-${mm.toString().padStart(2, "0")}-${day
    .toString()
    .padStart(2, "0")}`;
}

/**
 * Parses a raw barcode/DataMatrix string into structured GS1 pharmaceutical fields.
 */
export function parseGs1Barcode(rawInput: string): Gs1PackData | null {
  if (!rawInput || typeof rawInput !== "string") return null;
  const raw = rawInput.trim();
  if (!raw) return null;

  // Strip leading GS1 symbology identifiers (]d2, ]C1, ]Q3, ]E0)
  let payload = raw.replace(/^\](?:d2|C1|Q3|E0)/i, "");
  // Strip human-readable parentheses format if scanned from QR/text e.g. (01)...(17)...(10)...
  if (/^\(\d{2}\)/.test(payload)) {
    payload = payload.replace(/\((01|17|10|21)\)/g, (_, ai) => `${FNC1}${ai}`).replace(/^\u001D/, "");
  }
  // Normalize alternate GS1 control characters (ASCII 30/31) to FNC1 (ASCII 29)
  payload = payload.replace(/[\u001E\u001F]/g, FNC1);
  // Strip leading FNC1 if present
  while (payload.startsWith(FNC1)) {
    payload = payload.slice(1);
  }

  // Plain EAN-13, UPC-A, or EAN-8 numeric retail barcodes
  if (/^\d{8}$|^\d{12}$|^\d{13}$/.test(payload)) {
    const padded = payload.padStart(14, "0");
    return {
      raw,
      gtin: padded,
      gtinCheckDigitValid: validateGtin14CheckDigit(padded),
      expiryDate: null,
      batchNumber: null,
      serialNumber: null,
      isGs1: false,
    };
  }

  let gtin: string | null = null;
  let gtinCheckDigitValid: boolean | null = null;
  let expiryDate: string | null = null;
  let batchNumber: string | null = null;
  let serialNumber: string | null = null;
  let matchedAnyAi = false;

  let i = 0;
  while (i < payload.length) {
    if (payload[i] === FNC1) {
      i++;
      continue;
    }

    if (payload.startsWith("01", i) && i + 16 <= payload.length && /^\d{14}$/.test(payload.slice(i + 2, i + 16))) {
      gtin = payload.slice(i + 2, i + 16);
      gtinCheckDigitValid = validateGtin14CheckDigit(gtin);
      matchedAnyAi = true;
      i += 16;
      continue;
    }

    if (payload.startsWith("17", i) && i + 8 <= payload.length && /^\d{6}$/.test(payload.slice(i + 2, i + 8))) {
      const parsed = parseGs1ExpiryToIso(payload.slice(i + 2, i + 8));
      if (parsed) {
        expiryDate = parsed;
        matchedAnyAi = true;
      }
      i += 8;
      continue;
    }

    if (payload.startsWith("10", i)) {
      const start = i + 2;
      const sepIdx = payload.indexOf(FNC1, start);
      const end = sepIdx === -1 ? Math.min(payload.length, start + 20) : Math.min(sepIdx, start + 20);
      const val = payload.slice(start, end).trim();
      if (val) {
        batchNumber = val;
        matchedAnyAi = true;
      }
      i = sepIdx === -1 ? end : sepIdx + 1;
      continue;
    }

    if (payload.startsWith("21", i)) {
      const start = i + 2;
      const sepIdx = payload.indexOf(FNC1, start);
      const end = sepIdx === -1 ? Math.min(payload.length, start + 20) : Math.min(sepIdx, start + 20);
      const val = payload.slice(start, end).trim();
      if (val) {
        serialNumber = val;
        matchedAnyAi = true;
      }
      i = sepIdx === -1 ? end : sepIdx + 1;
      continue;
    }

    // Avoid looping indefinitely on unknown AIs; advance to next FNC1 or +1
    const nextSep = payload.indexOf(FNC1, i);
    if (nextSep !== -1) {
      i = nextSep + 1;
    } else {
      break;
    }
  }

  if (!matchedAnyAi) {
    return null;
  }

  return {
    raw,
    gtin,
    gtinCheckDigitValid,
    expiryDate,
    batchNumber,
    serialNumber,
    isGs1: true,
  };
}

/**
 * Evaluates a YYYY-MM-DD expiry date string against a reference date (defaults to today UTC midnight).
 */
export function evaluateExpiryStatus(
  expiryDateIso: string | null | undefined,
  referenceDate: Date = new Date()
): ExpiryStatusResult {
  if (!expiryDateIso || typeof expiryDateIso !== "string") {
    return { status: "UNKNOWN", daysUntilExpiry: null, label: "No expiry set" };
  }
  const match = expiryDateIso.trim().match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (!match) {
    return { status: "UNKNOWN", daysUntilExpiry: null, label: "Invalid expiry date" };
  }
  const expiryUtc = Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  const todayUtc = Date.UTC(
    referenceDate.getFullYear(),
    referenceDate.getMonth(),
    referenceDate.getDate()
  );
  const days = Math.round((expiryUtc - todayUtc) / 86_400_000);

  if (days < 0) {
    return {
      status: "EXPIRED",
      daysUntilExpiry: days,
      label: days === -1 ? "Expired yesterday" : `Expired ${Math.abs(days)}d ago`,
    };
  }
  if (days <= 30) {
    return {
      status: "EXPIRING_SOON",
      daysUntilExpiry: days,
      label: days === 0 ? "Expires today" : `Expires in ${days}d`,
    };
  }
  return {
    status: "VALID",
    daysUntilExpiry: days,
    label: `Exp ${match[1]}-${match[2]}-${match[3]}`,
  };
}
