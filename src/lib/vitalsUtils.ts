import type { WellnessLog } from "@/contexts/AppContext";

export type GlucoseUnit = "mmol/L" | "mg/dL";

export interface VitalsReading {
  id: string;
  timestamp: string;
  systolic?: number | null;
  diastolic?: number | null;
  glucose?: number | null; // stored in mmol/L or converted
  glucoseUnit: GlucoseUnit;
  heartRate?: number | null;
  temperatureC?: number | null;
  weightKg?: number | null;
  heightCm?: number | null;
  bmi?: number | null;
  notes?: string | null;
}

export interface ClinicalBadge {
  label: string;
  tone: "success" | "warning" | "danger" | "neutral";
}

export interface VitalsWindowSummary {
  count: number;
  avgSystolic: number | null;
  avgDiastolic: number | null;
  avgGlucoseMmol: number | null;
  avgHeartRate: number | null;
  latestWeightKg: number | null;
  latestBmi: number | null;
  latestTemperatureC: number | null;
  readings: VitalsReading[];
}

export function mmolToMgDl(mmol: number): number {
  return Math.round(mmol * 18.0182);
}

export function mgDlToMmol(mgDl: number): number {
  return Number((mgDl / 18.0182).toFixed(1));
}

export function calculateBmi(weightKg?: number | null, heightCm?: number | null): number | null {
  if (!weightKg || !heightCm || weightKg <= 0 || heightCm <= 0) return null;
  const heightM = heightCm / 100;
  const bmi = weightKg / (heightM * heightM);
  if (!Number.isFinite(bmi) || bmi <= 0) return null;
  return Number(bmi.toFixed(1));
}

export function classifyBloodPressure(systolic?: number | null, diastolic?: number | null): ClinicalBadge {
  if (systolic == null || diastolic == null) {
    return { label: "Not Recorded", tone: "neutral" };
  }
  if (systolic >= 180 || diastolic >= 120) {
    return { label: "Crisis", tone: "danger" };
  }
  if (systolic >= 140 || diastolic >= 90) {
    return { label: "Stage 2 High", tone: "danger" };
  }
  if (systolic >= 130 || diastolic >= 80) {
    return { label: "Stage 1 High", tone: "warning" };
  }
  if (systolic >= 120 && diastolic < 80) {
    return { label: "Elevated", tone: "warning" };
  }
  if (systolic < 90 || diastolic < 60) {
    return { label: "Low", tone: "warning" };
  }
  return { label: "Normal", tone: "success" };
}

export function classifyGlucose(value?: number | null, unit: GlucoseUnit = "mmol/L"): ClinicalBadge {
  if (value == null) return { label: "Not Recorded", tone: "neutral" };
  const mmol = unit === "mg/dL" ? mgDlToMmol(value) : value;
  if (mmol < 3.9) return { label: "Low", tone: "danger" };
  if (mmol <= 5.5) return { label: "Normal", tone: "success" };
  if (mmol <= 6.9) return { label: "Elevated", tone: "warning" };
  if (mmol <= 11.0) return { label: "High", tone: "warning" };
  return { label: "Very High", tone: "danger" };
}

export function classifyBmi(bmi?: number | null): ClinicalBadge {
  if (bmi == null) return { label: "Not Recorded", tone: "neutral" };
  if (bmi < 18.5) return { label: "Underweight", tone: "warning" };
  if (bmi < 25) return { label: "Healthy", tone: "success" };
  if (bmi < 30) return { label: "Overweight", tone: "warning" };
  return { label: "Obese", tone: "danger" };
}

export function classifyTemperature(tempC?: number | null): ClinicalBadge {
  if (tempC == null) return { label: "Not Recorded", tone: "neutral" };
  if (tempC < 35.5) return { label: "Low", tone: "warning" };
  if (tempC <= 37.4) return { label: "Normal", tone: "success" };
  if (tempC < 38.0) return { label: "Low-Grade", tone: "warning" };
  return { label: "Fever", tone: "danger" };
}

function asNum(v: unknown): number | null {
  if (typeof v === "number" && Number.isFinite(v)) return v;
  if (typeof v === "string" && v.trim() !== "") {
    const n = Number(v);
    return Number.isFinite(n) ? n : null;
  }
  return null;
}

export function extractVitalsFromLogs(logs: WellnessLog[]): VitalsReading[] {
  return logs
    .filter((l) => l.type === "vitals")
    .map((l) => {
      const d = (l.data || {}) as Record<string, unknown>;
      const rawUnit = d.glucoseUnit === "mg/dL" ? "mg/dL" : "mmol/L";
      const weightKg = asNum(d.weightKg);
      const heightCm = asNum(d.heightCm);
      return {
        id: l.id,
        timestamp: l.timestamp || l.createdAt || new Date().toISOString(),
        systolic: asNum(d.systolic),
        diastolic: asNum(d.diastolic),
        glucose: asNum(d.glucose),
        glucoseUnit: rawUnit as GlucoseUnit,
        heartRate: asNum(d.heartRate),
        temperatureC: asNum(d.temperatureC),
        weightKg,
        heightCm,
        bmi: asNum(d.bmi) ?? calculateBmi(weightKg, heightCm),
        notes: (typeof l.notes === "string" ? l.notes : typeof d.notes === "string" ? d.notes : null),
      };
    })
    .sort((a, b) => new Date(b.timestamp).getTime() - new Date(a.timestamp).getTime());
}

export function summarizeVitals(logs: WellnessLog[], days = 7): VitalsWindowSummary {
  const cutoff = Date.now() - days * 24 * 60 * 60 * 1000;
  const readings = extractVitalsFromLogs(logs).filter(
    (r) => new Date(r.timestamp).getTime() >= cutoff
  );

  const avg = (arr: number[]) =>
    arr.length > 0 ? arr.reduce((a, b) => a + b, 0) / arr.length : null;

  const sysVals = readings.map((r) => r.systolic).filter((v): v is number => v != null);
  const diaVals = readings.map((r) => r.diastolic).filter((v): v is number => v != null);
  const glucVals = readings
    .filter((r) => r.glucose != null)
    .map((r) => (r.glucoseUnit === "mg/dL" ? mgDlToMmol(r.glucose!) : r.glucose!));
  const hrVals = readings.map((r) => r.heartRate).filter((v): v is number => v != null);

  const avgSys = avg(sysVals);
  const avgDia = avg(diaVals);
  const avgGluc = avg(glucVals);
  const avgHr = avg(hrVals);

  return {
    count: readings.length,
    avgSystolic: avgSys != null ? Math.round(avgSys) : null,
    avgDiastolic: avgDia != null ? Math.round(avgDia) : null,
    avgGlucoseMmol: avgGluc != null ? Number(avgGluc.toFixed(1)) : null,
    avgHeartRate: avgHr != null ? Math.round(avgHr) : null,
    latestWeightKg: readings.find((r) => r.weightKg != null)?.weightKg ?? null,
    latestBmi: readings.find((r) => r.bmi != null)?.bmi ?? null,
    latestTemperatureC: readings.find((r) => r.temperatureC != null)?.temperatureC ?? null,
    readings,
  };
}
