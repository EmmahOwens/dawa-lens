import { describe, it, expect } from "vitest";
import {
  parseGs1Barcode,
  validateGtin14CheckDigit,
  evaluateExpiryStatus,
} from "../gs1Parser";

describe("gs1Parser", () => {
  it("validates GTIN-14 Modulo-10 check digits accurately", () => {
    // 03453120000011 -> valid GS1 example
    expect(validateGtin14CheckDigit("03453120000011")).toBe(true);
    expect(validateGtin14CheckDigit("03453120000012")).toBe(false);
    expect(validateGtin14CheckDigit("12345")).toBe(false);
  });

  it("parses full GS1 DataMatrix payload with AI 01, 17, 10, FNC1, and 21", () => {
    const raw = "]d201034531200000111728123110BATCH42\u001D21SN998877";
    const parsed = parseGs1Barcode(raw);
    expect(parsed).not.toBeNull();
    expect(parsed?.isGs1).toBe(true);
    expect(parsed?.gtin).toBe("03453120000011");
    expect(parsed?.gtinCheckDigitValid).toBe(true);
    expect(parsed?.expiryDate).toBe("2028-12-31");
    expect(parsed?.batchNumber).toBe("BATCH42");
    expect(parsed?.serialNumber).toBe("SN998877");
  });

  it("resolves DD='00' expiry dates to the last day of the month", () => {
    const raw = "01034531200000111728020010LOT99"; // 2028 is a leap year -> Feb 29
    const parsed = parseGs1Barcode(raw);
    expect(parsed?.expiryDate).toBe("2028-02-29");
    expect(parsed?.batchNumber).toBe("LOT99");
  });

  it("handles plain EAN-13 retail barcodes", () => {
    const parsed = parseGs1Barcode("4006381333931");
    expect(parsed).not.toBeNull();
    expect(parsed?.isGs1).toBe(false);
    expect(parsed?.gtin).toBe("04006381333931");
    expect(parsed?.gtinCheckDigitValid).toBe(true);
  });

  it("evaluates expiry status buckets correctly", () => {
    const ref = new Date("2026-12-27T12:00:00Z");
    expect(evaluateExpiryStatus("2026-12-20", ref).status).toBe("EXPIRED");
    expect(evaluateExpiryStatus("2027-01-10", ref).status).toBe("EXPIRING_SOON");
    expect(evaluateExpiryStatus("2028-06-30", ref).status).toBe("VALID");
    expect(evaluateExpiryStatus(null, ref).status).toBe("UNKNOWN");
  });
});
