import { useState, useMemo } from "react";
import { Activity, Heart, Trash2, Loader2, Thermometer, Scale } from "@/lib/icons";
import { Button } from "@/components/ui/button";
import ConfirmationDialog from "@/components/ConfirmationDialog";
import { toast } from "sonner";
import { format } from "date-fns";
import type { WellnessLog } from "@/contexts/AppContext";
import {
  calculateBmi,
  classifyBloodPressure,
  classifyBmi,
  classifyGlucose,
  classifyTemperature,
  extractVitalsFromLogs,
  mgDlToMmol,
  mmolToMgDl,
  type GlucoseUnit,
} from "@/lib/vitalsUtils";

interface VitalsPanelProps {
  wellnessLogs: WellnessLog[];
  onSaveVitals: (payload: {
    type: "vitals";
    notes?: string;
    data: Record<string, unknown>;
  }) => Promise<void>;
  onDeleteLog: (id: string) => Promise<void>;
}

const toneClass = (tone: "success" | "warning" | "danger" | "neutral") => {
  if (tone === "success") return "bg-emerald-500/12 text-emerald-700 dark:text-emerald-300 border-emerald-500/25";
  if (tone === "warning") return "bg-amber-500/12 text-amber-700 dark:text-amber-300 border-amber-500/25";
  if (tone === "danger") return "bg-rose-500/12 text-rose-700 dark:text-rose-300 border-rose-500/25";
  return "bg-secondary text-muted-foreground border-border";
};

export function VitalsPanel({ wellnessLogs, onSaveVitals, onDeleteLog }: VitalsPanelProps) {
  const [systolic, setSystolic] = useState("");
  const [diastolic, setDiastolic] = useState("");
  const [glucose, setGlucose] = useState("");
  const [glucoseUnit, setGlucoseUnit] = useState<GlucoseUnit>("mmol/L");
  const [heartRate, setHeartRate] = useState("");
  const [temperatureC, setTemperatureC] = useState("");
  const [weightKg, setWeightKg] = useState("");
  const [heightCm, setHeightCm] = useState("");
  const [notes, setNotes] = useState("");
  const [deleteVitalId, setDeleteVitalId] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const readings = useMemo(() => extractVitalsFromLogs(wellnessLogs), [wellnessLogs]);

  const parsedWeight = weightKg ? Number(weightKg) : null;
  const parsedHeight = heightCm ? Number(heightCm) : null;
  const liveBmi = calculateBmi(parsedWeight, parsedHeight);
  const bmiBadge = classifyBmi(liveBmi);

  const toggleGlucoseUnit = (nextUnit: GlucoseUnit) => {
    if (nextUnit === glucoseUnit) return;
    if (glucose.trim()) {
      const val = Number(glucose);
      if (Number.isFinite(val) && val > 0) {
        setGlucose(
          nextUnit === "mg/dL" ? String(mmolToMgDl(val)) : String(mgDlToMmol(val))
        );
      }
    }
    setGlucoseUnit(nextUnit);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const sys = systolic ? Number(systolic) : null;
    const dia = diastolic ? Number(diastolic) : null;
    const gluc = glucose ? Number(glucose) : null;
    const hr = heartRate ? Number(heartRate) : null;
    const temp = temperatureC ? Number(temperatureC) : null;

    if (sys == null && dia == null && gluc == null && hr == null && temp == null && parsedWeight == null) {
      toast.error("Enter at least one vital sign measurement.");
      return;
    }

    setSaving(true);
    try {
      await onSaveVitals({
        type: "vitals",
        notes: notes.trim() || undefined,
        data: {
          systolic: sys,
          diastolic: dia,
          glucose: gluc,
          glucoseUnit,
          heartRate: hr,
          temperatureC: temp,
          weightKg: parsedWeight,
          heightCm: parsedHeight,
          bmi: liveBmi,
          notes: notes.trim() || undefined,
        },
      });
      setSystolic("");
      setDiastolic("");
      setGlucose("");
      setHeartRate("");
      setTemperatureC("");
      setNotes("");
      toast.success("Vitals reading saved.");
    } catch {
      toast.error("Failed to save vitals reading.");
    } finally {
      setSaving(false);
    }
  };

  // Build simple SVG trend polyline for Blood Pressure (last 10 readings oldest->newest)
  const bpSeries = useMemo(
    () =>
      readings
        .filter((r) => r.systolic != null && r.diastolic != null)
        .slice(0, 10)
        .reverse(),
    [readings]
  );

  const glucSeries = useMemo(
    () =>
      readings
        .filter((r) => r.glucose != null)
        .slice(0, 10)
        .reverse()
        .map((r) => ({
          ...r,
          mmol: r.glucoseUnit === "mg/dL" ? mgDlToMmol(r.glucose!) : r.glucose!,
        })),
    [readings]
  );

  const renderLinePoints = (vals: number[], minV: number, maxV: number, w = 280, h = 76) => {
    if (vals.length === 0) return "";
    if (vals.length === 1) {
      const y = h - ((vals[0] - minV) / Math.max(1, maxV - minV)) * (h - 14) - 7;
      return `12,${y} ${w - 12},${y}`;
    }
    return vals
      .map((v, i) => {
        const x = 12 + (i / (vals.length - 1)) * (w - 24);
        const norm = Math.max(0, Math.min(1, (v - minV) / Math.max(1, maxV - minV)));
        const y = h - norm * (h - 14) - 7;
        return `${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(" ");
  };

  return (
    <div className="space-y-6">
      {/* Input Form */}
      <form onSubmit={handleSave} className="editorial-card p-6 sm:p-7 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <p className="text-[10px] font-bold uppercase tracking-[0.16em] text-primary">
              Clinical Vitals
            </p>
            <h3 className="text-lg font-bold tracking-[-0.02em] text-foreground mt-0.5">
              Log Biometrics
            </h3>
          </div>
          {liveBmi != null && (
            <span className={`text-[11px] font-semibold px-3 py-1 rounded-full border ${toneClass(bmiBadge.tone)}`}>
              BMI {liveBmi} · {bmiBadge.label}
            </span>
          )}
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <div className="space-y-1">
            <label className="text-[11px] font-medium text-muted-foreground">BP Systolic (mmHg)</label>
            <input
              type="number"
              inputMode="numeric"
              min={50}
              max={260}
              value={systolic}
              onChange={(e) => setSystolic(e.target.value)}
              placeholder="120"
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] font-medium text-muted-foreground">BP Diastolic (mmHg)</label>
            <input
              type="number"
              inputMode="numeric"
              min={30}
              max={180}
              value={diastolic}
              onChange={(e) => setDiastolic(e.target.value)}
              placeholder="80"
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>
          <div className="space-y-1 col-span-2 sm:col-span-2">
            <div className="flex items-center justify-between">
              <label className="text-[11px] font-medium text-muted-foreground">Blood Glucose</label>
              <div className="inline-flex rounded-full border border-border overflow-hidden text-[10px] font-semibold">
                {(["mmol/L", "mg/dL"] as GlucoseUnit[]).map((u) => (
                  <button
                    key={u}
                    type="button"
                    onClick={() => toggleGlucoseUnit(u)}
                    className={`px-2 py-0.5 transition-colors ${
                      glucoseUnit === u ? "bg-primary text-primary-foreground" : "bg-card text-muted-foreground"
                    }`}
                  >
                    {u}
                  </button>
                ))}
              </div>
            </div>
            <input
              type="number"
              step="0.1"
              inputMode="decimal"
              value={glucose}
              onChange={(e) => setGlucose(e.target.value)}
              placeholder={glucoseUnit === "mmol/L" ? "5.2" : "94"}
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>

          <div className="space-y-1">
            <label className="text-[11px] font-medium text-muted-foreground flex items-center gap-1">
              <Heart size={11} /> Heart Rate (bpm)
            </label>
            <input
              type="number"
              inputMode="numeric"
              min={30}
              max={240}
              value={heartRate}
              onChange={(e) => setHeartRate(e.target.value)}
              placeholder="72"
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] font-medium text-muted-foreground flex items-center gap-1">
              <Thermometer size={11} /> Temp (°C)
            </label>
            <input
              type="number"
              step="0.1"
              inputMode="decimal"
              min={32}
              max={43}
              value={temperatureC}
              onChange={(e) => setTemperatureC(e.target.value)}
              placeholder="36.6"
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] font-medium text-muted-foreground flex items-center gap-1">
              <Scale size={11} /> Weight (kg)
            </label>
            <input
              type="number"
              step="0.1"
              inputMode="decimal"
              min={1}
              max={400}
              value={weightKg}
              onChange={(e) => setWeightKg(e.target.value)}
              placeholder="70"
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>
          <div className="space-y-1">
            <label className="text-[11px] font-medium text-muted-foreground">Height (cm)</label>
            <input
              type="number"
              inputMode="numeric"
              min={40}
              max={250}
              value={heightCm}
              onChange={(e) => setHeightCm(e.target.value)}
              placeholder="170"
              className="w-full h-10 px-3 rounded-xl border border-border bg-secondary/40 text-sm text-foreground outline-none focus:border-primary"
            />
          </div>
        </div>

        <textarea
          rows={2}
          maxLength={600}
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          placeholder="Optional note (e.g. fasting reading, taken after morning walk)..."
          className="w-full p-3 rounded-xl border border-border bg-secondary/40 text-xs text-foreground outline-none focus:border-primary resize-none"
        />

        <Button
          type="submit"
          disabled={saving}
          className="w-full sm:w-auto rounded-full h-11 px-7 text-xs font-semibold bg-[#0066cc] dark:bg-[#0071e3] text-white"
        >
          {saving ? <Loader2 size={14} className="animate-spin mr-2" /> : <Activity size={14} className="mr-2" />}
          Save Vitals Reading
        </Button>
      </form>

      {/* Trend Charts */}
      {(bpSeries.length > 0 || glucSeries.length > 0) && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {bpSeries.length > 0 && (
            <div className="editorial-card p-5 space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="font-semibold text-foreground">Blood Pressure Trend</span>
                <span className="text-[10px] text-muted-foreground uppercase tracking-wider">
                  Last {bpSeries.length} readings
                </span>
              </div>
              <svg viewBox="0 0 280 76" className="w-full h-20 overflow-visible">
                <polyline
                  fill="none"
                  stroke="#0066cc"
                  strokeWidth="2.5"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  points={renderLinePoints(bpSeries.map((r) => r.systolic!), 70, 190)}
                />
                <polyline
                  fill="none"
                  stroke="#10b981"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  strokeDasharray="4 3"
                  points={renderLinePoints(bpSeries.map((r) => r.diastolic!), 40, 130)}
                />
              </svg>
              <div className="flex items-center gap-4 text-[10px] text-muted-foreground">
                <span className="flex items-center gap-1.5">
                  <span className="w-2.5 h-0.5 bg-[#0066cc] inline-block" /> Systolic
                </span>
                <span className="flex items-center gap-1.5">
                  <span className="w-2.5 h-0.5 bg-[#10b981] inline-block" /> Diastolic
                </span>
              </div>
            </div>
          )}

          {glucSeries.length > 0 && (
            <div className="editorial-card p-5 space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="font-semibold text-foreground">Blood Glucose Trend (mmol/L)</span>
                <span className="text-[10px] text-muted-foreground uppercase tracking-wider">
                  Last {glucSeries.length} readings
                </span>
              </div>
              <svg viewBox="0 0 280 76" className="w-full h-20 overflow-visible">
                <polyline
                  fill="none"
                  stroke="#f59e0b"
                  strokeWidth="2.5"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  points={renderLinePoints(glucSeries.map((r) => r.mmol), 2.5, 14)}
                />
              </svg>
              <p className="text-[10px] text-muted-foreground">
                Normal fasting range: 3.9–5.5 mmol/L (70–99 mg/dL)
              </p>
            </div>
          )}
        </div>
      )}

      {/* History List */}
      <div className="editorial-card p-6 space-y-3">
        <h4 className="text-[11px] font-bold uppercase tracking-wider text-muted-foreground">
          Recent Vitals History ({readings.length})
        </h4>
        {readings.length === 0 ? (
          <p className="text-xs text-muted-foreground py-4">
            No vitals readings logged yet. Record your blood pressure, glucose, heart rate, temperature, or weight above.
          </p>
        ) : (
          <div className="space-y-2.5">
            {readings.slice(0, 15).map((r) => {
              const bpBadge = classifyBloodPressure(r.systolic, r.diastolic);
              const gBadge = classifyGlucose(r.glucose, r.glucoseUnit);
              const tBadge = classifyTemperature(r.temperatureC);
              return (
                <div
                  key={r.id}
                  className="p-3.5 rounded-xl bg-secondary/35 border border-border flex items-start justify-between gap-3"
                >
                  <div className="space-y-1.5 min-w-0">
                    <p className="text-[11px] font-mono text-muted-foreground">
                      {format(new Date(r.timestamp), "MMM d, yyyy · HH:mm")}
                    </p>
                    <div className="flex flex-wrap items-center gap-2 text-xs">
                      {r.systolic != null && r.diastolic != null && (
                        <span className={`px-2.5 py-0.5 rounded-full border font-semibold ${toneClass(bpBadge.tone)}`}>
                          BP {r.systolic}/{r.diastolic} · {bpBadge.label}
                        </span>
                      )}
                      {r.glucose != null && (
                        <span className={`px-2.5 py-0.5 rounded-full border font-semibold ${toneClass(gBadge.tone)}`}>
                          Glucose {r.glucose} {r.glucoseUnit} · {gBadge.label}
                        </span>
                      )}
                      {r.heartRate != null && (
                        <span className="px-2.5 py-0.5 rounded-full border border-border bg-card text-foreground font-medium">
                          HR {r.heartRate} bpm
                        </span>
                      )}
                      {r.temperatureC != null && (
                        <span className={`px-2.5 py-0.5 rounded-full border font-semibold ${toneClass(tBadge.tone)}`}>
                          {r.temperatureC}°C · {tBadge.label}
                        </span>
                      )}
                      {r.weightKg != null && (
                        <span className="px-2.5 py-0.5 rounded-full border border-border bg-card text-foreground font-medium">
                          {r.weightKg} kg{r.bmi != null ? ` · BMI ${r.bmi}` : ""}
                        </span>
                      )}
                    </div>
                    {r.notes && (
                      <p className="text-xs text-muted-foreground italic">{r.notes}</p>
                    )}
                  </div>
                  <button
                    type="button"
                    aria-label="Delete vital reading"
                    onClick={() => setDeleteVitalId(r.id)}
                    className="p-2 rounded-full text-muted-foreground hover:text-destructive hover:bg-destructive/10 transition-colors shrink-0"
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <ConfirmationDialog
        open={!!deleteVitalId}
        onOpenChange={(open) => {
          if (!open) setDeleteVitalId(null);
        }}
        title="Delete Vital Reading?"
        description="This recorded vital sign measurement will be permanently deleted."
        dangerBadgeLabel="Irreversible"
        confirmLabel="Delete Reading"
        onConfirm={async () => {
          if (deleteVitalId) await onDeleteLog(deleteVitalId);
        }}
      />
    </div>
  );
}
