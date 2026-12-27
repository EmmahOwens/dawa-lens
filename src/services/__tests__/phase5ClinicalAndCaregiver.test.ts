import { describe, it, expect } from "vitest";
import {
  calculateBmi,
  classifyBloodPressure,
  classifyBmi,
  classifyGlucose,
  classifyTemperature,
  mgDlToMmol,
  mmolToMgDl,
  summarizeVitals,
} from "@/lib/vitalsUtils";
import {
  computeTravelSchedulePreview,
  resolveDestinationIanaTimezone,
  shiftTimeSlot,
  shiftTimeString,
} from "@/lib/travelTimezoneUtils";
import { decryptBackupPayload, encryptBackupPayload } from "@/lib/encryptedBackup";
import { isValidInviteCode, normalizeInviteCode } from "@/services/caregiverService";

describe("Phase 5 — Vitals Utilities", () => {
  it("converts glucose units accurately between mmol/L and mg/dL", () => {
    expect(mmolToMgDl(5.5)).toBe(99);
    expect(mgDlToMmol(108)).toBe(6.0);
  });

  it("calculates BMI and classifies clinical vitals thresholds", () => {
    expect(calculateBmi(70, 175)).toBe(22.9);
    expect(classifyBmi(22.9).label).toBe("Healthy");
    expect(classifyBloodPressure(118, 76).label).toBe("Normal");
    expect(classifyBloodPressure(145, 92).label).toBe("Stage 2 High");
    expect(classifyBloodPressure(185, 122).label).toBe("Crisis");
    expect(classifyGlucose(5.0, "mmol/L").label).toBe("Normal");
    expect(classifyGlucose(130, "mg/dL").label).toBe("High");
    expect(classifyTemperature(38.4).label).toBe("Fever");
  });

  it("summarizes vitals within a rolling window", () => {
    const nowIso = new Date().toISOString();
    const summary = summarizeVitals(
      [
        {
          id: "v1",
          type: "vitals",
          timestamp: nowIso,
          userId: "u1",
          data: { systolic: 120, diastolic: 80, glucose: 5.2, glucoseUnit: "mmol/L", heartRate: 70 },
        },
        {
          id: "v2",
          type: "vitals",
          timestamp: nowIso,
          userId: "u1",
          data: { systolic: 130, diastolic: 86, glucose: 108, glucoseUnit: "mg/dL", heartRate: 74, weightKg: 72, heightCm: 175 },
        },
      ],
      7
    );
    expect(summary.count).toBe(2);
    expect(summary.avgSystolic).toBe(125);
    expect(summary.avgDiastolic).toBe(83);
    expect(summary.avgGlucoseMmol).toBe(5.6);
    expect(summary.avgHeartRate).toBe(72);
    expect(summary.latestWeightKg).toBe(72);
    expect(summary.latestBmi).toBe(23.5);
  });
});

describe("Phase 5 — DST-Aware Travel Timezone Calculator", () => {
  it("resolves destination IANA timezones and wraps shifted times around midnight", () => {
    expect(resolveDestinationIanaTimezone("London")).toBe("Europe/London");
    expect(resolveDestinationIanaTimezone("Dubai")).toBe("Asia/Dubai");
    expect(shiftTimeSlot("01:00", -120)).toBe("23:00");
    expect(shiftTimeString("08:00, 20:00", 180)).toBe("11:00, 23:00");
  });

  it("accounts for DST differences between winter and summer in Europe/London vs Africa/Kampala", () => {
    const reminders: any[] = [
      { id: "r1", medicineName: "Metformin", dose: "500mg", time: "08:00, 20:00", repeatSchedule: "daily", enabled: true },
    ];
    const winter = computeTravelSchedulePreview(reminders, "Africa/Kampala", "Europe/London", new Date("2026-01-15T12:00:00Z"));
    const summer = computeTravelSchedulePreview(reminders, "Africa/Kampala", "Europe/London", new Date("2026-07-15T12:00:00Z"));
    expect(winter.deltaHours).toBe(-3);
    expect(summer.deltaHours).toBe(-2);
    expect(winter.reminders[0].shiftedTime).toBe("05:00, 17:00");
    expect(summer.reminders[0].shiftedTime).toBe("06:00, 18:00");
  });
});

describe("Phase 5 — AES-256-GCM Encrypted Backup & Caregiver Codes", () => {
  it("encrypts and decrypts backup payloads and rejects wrong passphrases", async () => {
    const sample = { app: "Dawa Lens", medicines: [{ name: "Panadol" }] };
    const encrypted = await encryptBackupPayload(sample, "StrongPass!23");
    const parsedEnvelope = JSON.parse(encrypted);
    expect(parsedEnvelope.format).toBe("dawa-lens-backup-v1");
    expect(encrypted.includes("Panadol")).toBe(false);

    const decrypted = await decryptBackupPayload<typeof sample>(encrypted, "StrongPass!23");
    expect(decrypted.medicines[0].name).toBe("Panadol");

    await expect(decryptBackupPayload(encrypted, "WrongPassword")).rejects.toThrow(/Wrong passphrase/i);
  });

  it("validates and normalizes caregiver invite codes", () => {
    expect(normalizeInviteCode(" k7m-9p2 ")).toBe("K7M9P2");
    expect(isValidInviteCode("k7m9p2")).toBe(true);
    expect(isValidInviteCode("12")).toBe(false);
  });
});
