import { useMemo } from "react";
import { format, subDays, isSameDay } from "date-fns";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import { ShieldCheck } from "@/lib/icons";

interface MedicalReportContentProps {
  patientName: string;
  patientGender: string;
  patientAge: string;
  adherenceScore: number;
  doseLogs: any[];
  medicines: any[];
  insights: any;
  wellnessLogs?: any[];
  periodDays?: number;
  vitalsSummary?: {
    count: number;
    avgSystolic: number | null;
    avgDiastolic: number | null;
    avgGlucoseMmol: number | null;
    avgHeartRate: number | null;
    latestWeightKg: number | null;
    latestBmi: number | null;
  } | null;
}

function cleanMarkdown(text?: string): string {
  if (!text) return "";
  return text
    .replace(/\\n/g, "\n")
    .replace(/\r\n/g, "\n")
    .trim();
}

export const MedicalReportContent = ({
  patientName,
  patientGender,
  patientAge,
  adherenceScore,
  doseLogs,
  medicines,
  insights,
  wellnessLogs = [],
  periodDays = 7,
  vitalsSummary = null,
}: MedicalReportContentProps) => {
  // Stable reference code
  const refCode = useMemo(() => {
    let hash = 0;
    const str = `${patientName}-${adherenceScore}-${doseLogs.length}`;
    for (let i = 0; i < str.length; i++) {
      hash = (hash << 5) - hash + str.charCodeAt(i);
      hash |= 0;
    }
    return Math.abs(hash).toString(36).substring(0, 6).toUpperCase().padEnd(6, "X");
  }, [patientName, adherenceScore, doseLogs.length]);

  const last7 = useMemo(() => {
    return Array.from({ length: 7 }).map((_, i) => subDays(new Date(), 6 - i));
  }, []);

  const symptomLogs = useMemo(() => {
    return wellnessLogs.filter((l: any) => l.type === "symptom" || l.type === "mood");
  }, [wellnessLogs]);

  const logsLast7 = useMemo(() => {
    return symptomLogs.filter((l: any) => {
      const d = new Date(l.timestamp);
      return last7.some((day) => isSameDay(d, day));
    });
  }, [symptomLogs, last7]);

  const hasPRO = logsLast7.length > 0;
  const avgMood = hasPRO
    ? logsLast7.reduce((acc: number, l: any) => acc + (Number(l.data?.mood ?? l.mood) || 0), 0) / logsLast7.length
    : 0;
  const avgEnergy = hasPRO
    ? logsLast7.reduce((acc: number, l: any) => acc + (Number(l.data?.energy ?? l.energy) || 0), 0) / logsLast7.length
    : 0;

  const symptomCount: Record<string, number> = {};
  logsLast7.forEach((l: any) => {
    const syms = (l.data?.symptoms ?? l.symptoms) as string[] | undefined;
    if (syms) {
      syms.forEach((s: string) => {
        symptomCount[s] = (symptomCount[s] || 0) + 1;
      });
    }
  });

  const topSymptoms = Object.entries(symptomCount)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 6);

  const daysWithData = last7.filter((day) =>
    symptomLogs.some((l: any) => isSameDay(new Date(l.timestamp), day))
  ).length;

  const moodLabel = !hasPRO ? "No Data" : avgMood >= 3.5 ? "Positive" : avgMood >= 2.5 ? "Neutral" : "Low";
  const energyLabel = !hasPRO ? "No Data" : avgEnergy >= 3.5 ? "High" : avgEnergy >= 2.5 ? "Moderate" : "Low";

  const doseLogsLast7 = useMemo(() => {
    return doseLogs.filter((l: any) => {
      const d = new Date(l.scheduledTime || l.actionTime);
      return last7.some((day) => isSameDay(d, day));
    });
  }, [doseLogs, last7]);

  const dailyAdherence = useMemo(() => {
    return last7.map((day) => {
      const dayLogs = doseLogsLast7.filter((l: any) => {
        const d = new Date(l.scheduledTime || l.actionTime);
        return isSameDay(d, day);
      });
      const hasTaken = dayLogs.some((l: any) => l.status !== "skipped" && l.status !== "missed" && l.action !== "skipped" && l.action !== "missed");
      const hasMissed = dayLogs.some((l: any) => l.status === "skipped" || l.status === "missed" || l.action === "skipped" || l.action === "missed");
      return {
        label: format(day, "EEE"),
        dateLabel: format(day, "d"),
        state: dayLogs.length === 0 ? "empty" : hasTaken ? "taken" : hasMissed ? "missed" : "empty",
      };
    });
  }, [last7, doseLogsLast7]);

  const doseCountByMedicine = useMemo(() => {
    const map: Record<string, number> = {};
    doseLogsLast7.forEach((l: any) => {
      const key = (l.medicineName || "").toLowerCase().trim();
      if (key) {
        map[key] = (map[key] || 0) + 1;
      }
    });
    return map;
  }, [doseLogsLast7]);

  const loggedMedicineNames = useMemo(() => {
    return new Set(doseLogsLast7.map((l: any) => (l.medicineName || "").toLowerCase().trim()));
  }, [doseLogsLast7]);

  const medicinesLogged = useMemo(() => {
    return medicines.filter((m: any) =>
      loggedMedicineNames.has((m.name || "").toLowerCase().trim())
    );
  }, [medicines, loggedMedicineNames]);

  const medicinesForReport: any[] = useMemo(() => {
    if (medicinesLogged.length > 0) return medicinesLogged;
    return doseLogsLast7.reduce((acc: any[], l: any) => {
      const name = (l.medicineName || "").trim();
      if (name && !acc.find((m: any) => m.name === name)) {
        acc.push({ id: l.reminderId || name, name, dosage: l.dose || "" });
      }
      return acc;
    }, []);
  }, [medicinesLogged, doseLogsLast7]);

  // Unified editorial clinical accent palette
  const clampedScore = Math.min(100, Math.max(0, adherenceScore));
  const isOptimal = clampedScore >= 80;
  const mastheadBg = isOptimal ? "#061C17" : "#071426";
  const adherenceColor = isOptimal ? "#059669" : clampedScore >= 50 ? "#0066CC" : "#D97706";
  const ringAccent = isOptimal ? "#34D399" : clampedScore >= 50 ? "#38BDF8" : "#FBBF24";
  const adherenceTint = isOptimal ? "#ECFDF5" : clampedScore >= 50 ? "#EFF6FF" : "#FFFBEB";
  const adherenceBorder = isOptimal ? "#A7F3D0" : clampedScore >= 50 ? "#BFDBFE" : "#FDE68A";
  const adherenceLabel = isOptimal ? "Optimal" : clampedScore >= 50 ? "Moderate" : "Needs Focus";

  const gaugeRadius = 35;
  const gaugeCircumference = 2 * Math.PI * gaugeRadius;
  const gaugeOffset = gaugeCircumference * (1 - clampedScore / 100);

  const generatedDate = format(new Date(), "MMM d, yyyy");
  const periodStart = format(last7[0], "MMM d");
  const periodEnd = format(last7[last7.length - 1], "MMM d, yyyy");

  return (
    <div
      id="medical-report-content"
      className="w-[800px] mx-auto text-[#0B1220] bg-transparent p-0 font-sans antialiased print:bg-white print:p-0"
      style={{ fontFeatureSettings: '"cv02", "cv03", "cv04", "cv11"' }}
    >
      {/* =========================================================================
          PAGE 1: Inset Dark Folio Masthead, 7-Day Cadence, Executive Summary & Regimen
          ========================================================================= */}
      <div className="pdf-page bg-white w-[800px] min-h-[1120px] mb-8 flex flex-col justify-between box-border overflow-hidden border border-[#E5E2DC] shadow-[0_24px_60px_-12px_rgba(11,18,32,0.22)] print:border-none print:shadow-none print:m-0 print:mb-0">
        <div className="p-8 space-y-6">
          {/* ─── Inset Dark Folio Masthead Card ─── */}
          <div
            className="pdf-block rounded-[20px] p-7 border border-white/10 text-white relative overflow-hidden"
            style={{ backgroundColor: mastheadBg }}
          >
            {/* Subtle architectural top sheen */}
            <div
              className="pointer-events-none absolute inset-x-0 top-0 h-px"
              style={{
                background:
                  "linear-gradient(90deg, rgba(255,255,255,0) 0%, rgba(255,255,255,0.28) 50%, rgba(255,255,255,0) 100%)",
              }}
            />

            {/* Top Micro-Label Bar */}
            <div className="flex items-center justify-between pb-5 border-b border-white/[0.12]">
              <div className="flex items-center gap-2.5">
                <span
                  className="inline-block w-2 h-2 rounded-full shrink-0"
                  style={{ backgroundColor: ringAccent }}
                />
                <span
                  className="text-[9.5px] uppercase tracking-[0.2em] text-white/75 font-medium"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  Dawa Lens &nbsp;·&nbsp; 01 / Clinical Dossier
                </span>
              </div>
              <div className="flex items-center gap-3">
                <span
                  className="text-[9.5px] uppercase tracking-[0.16em] text-white/60"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  {generatedDate}
                </span>
                <span
                  className="px-2.5 py-1 rounded-full bg-white/[0.08] border border-white/[0.16] text-[9.5px] font-medium uppercase tracking-[0.14em] text-white/90"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  REF · DL-{refCode}
                </span>
              </div>
            </div>

            {/* Masthead Split Row */}
            <div className="pt-6 flex flex-row items-center justify-between gap-6">
              <div className="min-w-0 flex-1 space-y-4">
                <div className="leading-[1.02]">
                  <h1 className="text-[32px] font-medium tracking-[-0.035em] text-white inline">
                    Clinical Care{" "}
                  </h1>
                  <span
                    className="italic font-normal text-[36px] tracking-[-0.02em] text-white/70"
                    style={{ fontFamily: '"Instrument Serif", Georgia, serif' }}
                  >
                    Dossier
                  </span>
                </div>

                <div className="space-y-1.5 pt-1">
                  <div className="flex items-center gap-2.5">
                    <p className="text-[15px] font-semibold text-white tracking-[-0.01em]">
                      {patientName}
                    </p>
                    <span className="inline-block w-1 h-1 rounded-full bg-white/30" />
                    <p className="text-[12px] text-white/70 capitalize">
                      {patientGender || "N/A"} &nbsp;·&nbsp; {patientAge || "N/A"}
                    </p>
                  </div>
                  <p
                    className="text-[10px] uppercase tracking-[0.16em] text-white/60"
                    style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                  >
                    Window: {periodStart} – {periodEnd}
                  </p>
                </div>
              </div>

              {/* Right: Adherence Chrono-Ring */}
              <div className="shrink-0 flex flex-col items-center gap-2.5 pl-6 border-l border-white/[0.12]">
                <div className="relative w-[86px] h-[86px]">
                  <svg width="86" height="86" viewBox="0 0 86 86">
                    <circle
                      cx="43"
                      cy="43"
                      r={gaugeRadius}
                      stroke="rgba(255,255,255,0.12)"
                      strokeWidth="5"
                      fill="none"
                    />
                    <circle
                      cx="43"
                      cy="43"
                      r={gaugeRadius}
                      stroke={ringAccent}
                      strokeWidth="5"
                      fill="none"
                      strokeDasharray={gaugeCircumference}
                      strokeDashoffset={gaugeOffset}
                      strokeLinecap="round"
                      transform="rotate(-90 43 43)"
                    />
                    <text
                      x="43"
                      y="49"
                      textAnchor="middle"
                      fontSize="21"
                      fontWeight="400"
                      fill="#FFFFFF"
                      fontFamily="Inter, system-ui, -apple-system, sans-serif"
                      style={{ fontVariantNumeric: "tabular-nums" }}
                    >
                      {clampedScore}%
                    </text>
                  </svg>
                </div>
                <span
                  className="px-2.5 py-0.5 rounded-full text-[9px] uppercase tracking-[0.18em] font-medium border"
                  style={{
                    color: ringAccent,
                    backgroundColor: "rgba(255,255,255,0.06)",
                    borderColor: "rgba(255,255,255,0.16)",
                    fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                  }}
                >
                  {adherenceLabel}
                </span>
              </div>
            </div>
          </div>

          {/* ─── 01 / 7-Day Adherence Cadence Strip ─── */}
          <div className="pdf-block bg-[#F7F5F0] border border-[#E5E2DC] rounded-[16px] px-5 py-4 flex items-center justify-between gap-4">
            <div className="space-y-1">
              <p
                className="text-[9.5px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
              >
                01 / 7-Day Cadence
              </p>
              <p
                className="text-[12px] font-medium text-[#0B1220]"
                style={{ fontVariantNumeric: "tabular-nums" }}
              >
                {doseLogsLast7.length} {doseLogsLast7.length === 1 ? "dose" : "doses"} logged (7d)
                <span className="text-[#94A3B8] mx-1.5">·</span>
                <span className="text-[#475569]">{doseLogs.length} total</span>
              </p>
            </div>

            <div className="flex items-center gap-2">
              {dailyAdherence.map((day, idx) => {
                const isTaken = day.state === "taken";
                const isMissed = day.state === "missed";
                return (
                  <div key={idx} className="flex flex-col items-center gap-1.5">
                    <span
                      className="text-[8.5px] uppercase tracking-[0.14em] text-[#64748B] font-medium"
                      style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                    >
                      {day.label.slice(0, 2)}
                    </span>
                    <div
                      className="w-8 h-8 rounded-[10px] border flex flex-col items-center justify-center relative"
                      style={{
                        backgroundColor: isTaken ? "#059669" : isMissed ? "#FEF3C7" : "#FFFFFF",
                        borderColor: isTaken ? "#047857" : isMissed ? "#F59E0B" : "#E5E2DC",
                        color: isTaken ? "#FFFFFF" : isMissed ? "#92400E" : "#94A3B8",
                        fontVariantNumeric: "tabular-nums",
                      }}
                    >
                      <span className="text-[10.5px] font-semibold leading-none">{day.dateLabel}</span>
                      {isTaken && (
                        <span className="absolute bottom-1 w-1 h-1 rounded-full bg-white/80" />
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {/* ─── 02 —— Executive Assessment ─── */}
          {insights?.summary && (
            <div
              className="pdf-block bg-[#F7F5F0] rounded-[16px] p-5 border border-[#E5E2DC] border-l-[3px]"
              style={{ borderLeftColor: adherenceColor }}
            >
              <div className="flex items-center justify-between mb-3">
                <p
                  className="text-[9.5px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  02 —— Executive Assessment
                </p>
                <span
                  className="px-2.5 py-0.5 rounded-full bg-white border border-[#E5E2DC] text-[8.5px] uppercase tracking-[0.14em] font-medium text-[#475569]"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  AI Clinical Synthesis
                </span>
              </div>
              <div className="text-[12.5px] font-normal text-[#1E293B] leading-[1.65]">
                <ReactMarkdown
                  remarkPlugins={[remarkGfm]}
                  components={{
                    p: ({ children }) => <p className="mb-1.5 last:mb-0">{children}</p>,
                    strong: ({ children }) => <strong className="font-semibold text-[#0B1220]">{children}</strong>,
                    b: ({ children }) => <b className="font-semibold text-[#0B1220]">{children}</b>,
                  }}
                >
                  {cleanMarkdown(insights.summary)}
                </ReactMarkdown>
              </div>
            </div>
          )}

          {/* ─── 03 —— Medication Regimen & Timing ─── */}
          <div className="pdf-block space-y-3.5">
            <div className="flex items-center justify-between border-b border-[#E5E2DC] pb-2.5">
              <p
                className="text-[9.5px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
              >
                03 —— Medication Regimen
              </p>
              <span
                className="px-2 py-0.5 rounded-full border text-[9px] uppercase tracking-[0.14em] font-medium"
                style={{
                  color: adherenceColor,
                  backgroundColor: adherenceTint,
                  borderColor: adherenceBorder,
                  fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                }}
              >
                {medicinesForReport.length} Active
              </span>
            </div>

            {medicinesForReport.length > 0 ? (
              <div className="grid grid-cols-2 gap-3">
                {medicinesForReport.slice(0, 6).map((med: any, idx: number) => {
                  const medKey = (med.name || "").toLowerCase().trim();
                  const medCount = doseCountByMedicine[medKey] || 0;
                  const idxLabel = String(idx + 1).padStart(2, "0");
                  return (
                    <div
                      key={med.id || idx}
                      className="p-3.5 rounded-[12px] bg-white border border-[#E5E2DC] flex items-center justify-between gap-3"
                    >
                      <div className="flex items-start gap-2.5 min-w-0">
                        <span
                          className="text-[9.5px] text-[#94A3B8] font-medium pt-0.5 shrink-0"
                          style={{
                            fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                            fontVariantNumeric: "tabular-nums",
                          }}
                        >
                          {idxLabel}
                        </span>
                        <div className="min-w-0">
                          <p className="text-[12.5px] font-semibold text-[#0B1220] truncate leading-snug">
                            {med.name}
                          </p>
                          <p className="text-[10.5px] text-[#64748B] truncate mt-0.5">
                            {med.genericName || "Prescribed therapy"}
                            {medCount > 0 ? ` · ${medCount}x (7d)` : ""}
                          </p>
                        </div>
                      </div>
                      <span
                        className="px-2.5 py-1 rounded-full bg-[#F7F5F0] border border-[#E5E2DC] text-[10px] font-medium text-[#0B1220] shrink-0"
                        style={{
                          fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                          fontVariantNumeric: "tabular-nums",
                        }}
                      >
                        {med.dosage || "Standard"}
                      </span>
                    </div>
                  );
                })}
              </div>
            ) : (
              <div className="bg-[#F7F5F0] rounded-[12px] p-5 border border-dashed border-[#D6D1C7] text-center">
                <p className="text-[12px] text-[#64748B] font-medium">
                  No active medication logs recorded in the past 7 days.
                </p>
              </div>
            )}

            {insights?.dosagePatterns && (
              <div className="p-4 rounded-[12px] bg-white border border-[#E5E2DC] space-y-1.5">
                <p
                  className="text-[9px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  Timing &amp; Dosage Patterns
                </p>
                <div className="text-[12px] text-[#475569] leading-[1.6]">
                  <ReactMarkdown
                    remarkPlugins={[remarkGfm]}
                    components={{
                      p: ({ children }) => <p className="mb-1.5 last:mb-0">{children}</p>,
                      strong: ({ children }) => <strong className="font-semibold text-[#0B1220]">{children}</strong>,
                      ul: ({ children }) => <ul className="list-disc ml-4 space-y-1 my-1">{children}</ul>,
                      li: ({ children }) => <li className="text-[11.5px] leading-relaxed">{children}</li>,
                    }}
                  >
                    {cleanMarkdown(insights.dosagePatterns)}
                  </ReactMarkdown>
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Page 1 Running Folio Footer */}
        <div className="px-9 py-4 border-t border-[#E5E2DC] bg-[#F7F5F0]/70 flex items-center justify-between">
          <span
            className="text-[9px] uppercase tracking-[0.16em] text-[#64748B]"
            style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
          >
            Dawa Lens Clinical Intelligence &nbsp;·&nbsp; Confidential
          </span>
          <span
            className="text-[9px] uppercase tracking-[0.16em] text-[#64748B]"
            style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
          >
            REF: DL-{refCode}
          </span>
          <span
            className="text-[9px] uppercase tracking-[0.16em] text-[#0B1220] font-semibold"
            style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
          >
            Page 01 / 02
          </span>
        </div>
      </div>

      {/* =========================================================================
          PAGE 2: Patient-Reported Outcomes, Clinical Patterns & Action Plan
          ========================================================================= */}
      <div className="pdf-page bg-white w-[800px] min-h-[1120px] mb-2 flex flex-col justify-between box-border overflow-hidden border border-[#E5E2DC] shadow-[0_24px_60px_-12px_rgba(11,18,32,0.22)] print:border-none print:shadow-none print:m-0 print:mb-0">
        <div className="p-8 space-y-6">
          {/* Compact Running Folio Header */}
          <div className="pdf-block flex items-center justify-between border-b border-[#E5E2DC] pb-3.5">
            <span
              className="text-[9.5px] uppercase tracking-[0.2em] text-[#64748B] font-medium"
              style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
            >
              02 / Outcomes &amp; Action Plan
            </span>
            <span
              className="text-[9.5px] uppercase tracking-[0.14em] text-[#64748B]"
              style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
            >
              <strong className="text-[#0B1220] font-semibold">{patientName}</strong>
              &nbsp;·&nbsp; DL-{refCode} &nbsp;·&nbsp; {periodStart} – {periodEnd}
            </span>
          </div>

          {/* ─── 04 —— Patient-Reported Outcomes ─── */}
          <div className="pdf-block space-y-4">
            <p
              className="text-[9.5px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
              style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
            >
              04 —— Patient-Reported Outcomes
            </p>

            <div className="grid grid-cols-4 gap-3">
              {[
                {
                  label: "Avg Mood",
                  value: hasPRO ? avgMood.toFixed(1) : "—",
                  max: hasPRO ? "/5" : "",
                  status: moodLabel,
                  accent: "#059669",
                },
                {
                  label: "Avg Energy",
                  value: hasPRO ? avgEnergy.toFixed(1) : "—",
                  max: hasPRO ? "/5" : "",
                  status: energyLabel,
                  accent: "#D97706",
                },
                {
                  label: "Days Tracked",
                  value: String(daysWithData),
                  max: "/7",
                  status: "Consistency",
                  accent: "#0066CC",
                },
                {
                  label: "Check-ins",
                  value: String(logsLast7.length),
                  max: "",
                  status: "Last 7 Days",
                  accent: "#0B1220",
                },
              ].map((stat, i) => (
                <div
                  key={i}
                  className="bg-[#F7F5F0] p-4 rounded-[14px] border border-[#E5E2DC] border-t-2 flex flex-col justify-between gap-3"
                  style={{ borderTopColor: stat.accent }}
                >
                  <p
                    className="text-[9px] uppercase tracking-[0.16em] text-[#64748B] font-medium"
                    style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                  >
                    {stat.label}
                  </p>
                  <div className="flex items-baseline gap-0.5" style={{ fontVariantNumeric: "tabular-nums" }}>
                    <span className="text-[28px] font-light tracking-[-0.03em] text-[#0B1220] leading-none">
                      {stat.value}
                    </span>
                    {stat.max && (
                      <span className="text-[11px] font-medium text-[#94A3B8]">{stat.max}</span>
                    )}
                  </div>
                  <span
                    className="self-start px-2 py-0.5 rounded-full bg-white border border-[#E5E2DC] text-[8.5px] uppercase tracking-[0.12em] font-medium text-[#475569]"
                    style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                  >
                    {stat.status}
                  </span>
                </div>
              ))}
            </div>

            {(topSymptoms.length > 0 || insights?.lifestyleAnalysis) && (
              <div className="grid grid-cols-2 gap-3.5">
                {topSymptoms.length > 0 && (
                  <div className="bg-white rounded-[14px] p-4 border border-[#E5E2DC] space-y-2.5">
                    <p
                      className="text-[9px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                      style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                    >
                      Primary Symptom Frequency
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {topSymptoms.map(([name, count]) => (
                        <div
                          key={name}
                          className="inline-flex items-center gap-1.5 px-2.5 py-1 bg-[#F7F5F0] rounded-full border border-[#E5E2DC]"
                        >
                          <span className="text-[11px] font-medium text-[#0B1220]">{name}</span>
                          <span
                            className="text-[9.5px] font-semibold text-[#64748B]"
                            style={{
                              fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                              fontVariantNumeric: "tabular-nums",
                            }}
                          >
                            {count}x
                          </span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}

                {insights?.lifestyleAnalysis && (
                  <div
                    className={`bg-white rounded-[14px] p-4 border border-[#E5E2DC] space-y-2 ${
                      topSymptoms.length === 0 ? "col-span-2" : ""
                    }`}
                  >
                    <p
                      className="text-[9px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                      style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                    >
                      Lifestyle &amp; Environment
                    </p>
                    <div className="text-[12px] text-[#475569] leading-[1.6]">
                      <ReactMarkdown
                        remarkPlugins={[remarkGfm]}
                        components={{
                          p: ({ children }) => <p className="mb-1 last:mb-0">{children}</p>,
                          strong: ({ children }) => <strong className="font-semibold text-[#0B1220]">{children}</strong>,
                        }}
                      >
                        {cleanMarkdown(insights.lifestyleAnalysis)}
                      </ReactMarkdown>
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* ─── 05 —— Observed Clinical Patterns ─── */}
          {insights?.insights && insights.insights.length > 0 && (
            <div className="pdf-block space-y-3">
              <div className="border-b border-[#E5E2DC] pb-2">
                <p
                  className="text-[9.5px] uppercase tracking-[0.18em] text-[#64748B] font-medium"
                  style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
                >
                  05 —— Observed Clinical Patterns
                </p>
              </div>
              <div className="grid grid-cols-2 gap-3">
                {insights.insights.slice(0, 4).map((insight: string, idx: number) => (
                  <div
                    key={idx}
                    className="flex items-start gap-3 bg-[#F7F5F0] p-3.5 rounded-[12px] border border-[#E5E2DC]"
                  >
                    <span
                      className="px-1.5 py-0.5 rounded bg-white border border-[#E5E2DC] text-[9px] font-semibold text-[#0B1220] shrink-0 mt-0.5"
                      style={{
                        fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                        fontVariantNumeric: "tabular-nums",
                      }}
                    >
                      {String(idx + 1).padStart(2, "0")}
                    </span>
                    <div className="text-[11.5px] font-normal text-[#334155] leading-[1.55]">
                      <ReactMarkdown
                        remarkPlugins={[remarkGfm]}
                        components={{
                          p: ({ children }) => <span className="m-0">{children}</span>,
                          strong: ({ children }) => <strong className="font-semibold text-[#0B1220]">{children}</strong>,
                        }}
                      >
                        {cleanMarkdown(insight)}
                      </ReactMarkdown>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* ─── 06 —— Priority Clinical Action Plan ─── */}
          {insights?.actionItems && insights.actionItems.length > 0 && (
            <div className="pdf-block bg-[#FAF7F0] rounded-[16px] p-5 border border-[#E7D7B1] border-l-[3px] border-l-[#D97706] space-y-3.5">
              <p
                className="text-[9.5px] uppercase tracking-[0.18em] text-[#92400E] font-semibold"
                style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
              >
                06 —— Priority Clinical Action Plan
              </p>
              <ul className="space-y-3">
                {insights.actionItems.slice(0, 3).map((action: string, idx: number) => (
                  <li key={idx} className="flex items-start gap-3">
                    <span
                      className="w-6 h-6 rounded-full bg-[#0B1220] text-white text-[9.5px] font-semibold flex items-center justify-center shrink-0 mt-0.5"
                      style={{
                        fontFamily: '"JetBrains Mono", ui-monospace, monospace',
                        fontVariantNumeric: "tabular-nums",
                      }}
                    >
                      {String(idx + 1).padStart(2, "0")}
                    </span>
                    <div className="text-[12.5px] font-medium text-[#0B1220] leading-[1.55]">
                      <ReactMarkdown
                        remarkPlugins={[remarkGfm]}
                        components={{
                          p: ({ children }) => <span className="m-0">{children}</span>,
                          strong: ({ children }) => <strong className="font-semibold text-[#0B1220]">{children}</strong>,
                        }}
                      >
                        {cleanMarkdown(action)}
                      </ReactMarkdown>
                    </div>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {vitalsSummary && vitalsSummary.count > 0 && (
            <div className="pdf-block px-9 py-4 border-t border-[#E5E2DC] bg-white">
              <p
                className="text-[8.5px] font-semibold uppercase tracking-[0.16em] text-[#64748B] mb-2"
                style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
              >
                Vitals Summary ({periodDays}-Day Window · {vitalsSummary.count} readings)
              </p>
              <div className="grid grid-cols-4 gap-2 text-[10px]">
                <div className="p-2 rounded-lg bg-[#F7F5F0] border border-[#E5E2DC]">
                  <div className="text-[#64748B] text-[8.5px] uppercase">Avg BP</div>
                  <div className="font-semibold text-[#0B1220]">
                    {vitalsSummary.avgSystolic != null && vitalsSummary.avgDiastolic != null
                      ? `${vitalsSummary.avgSystolic}/${vitalsSummary.avgDiastolic} mmHg`
                      : "—"}
                  </div>
                </div>
                <div className="p-2 rounded-lg bg-[#F7F5F0] border border-[#E5E2DC]">
                  <div className="text-[#64748B] text-[8.5px] uppercase">Avg Glucose</div>
                  <div className="font-semibold text-[#0B1220]">
                    {vitalsSummary.avgGlucoseMmol != null ? `${vitalsSummary.avgGlucoseMmol} mmol/L` : "—"}
                  </div>
                </div>
                <div className="p-2 rounded-lg bg-[#F7F5F0] border border-[#E5E2DC]">
                  <div className="text-[#64748B] text-[8.5px] uppercase">Avg HR</div>
                  <div className="font-semibold text-[#0B1220]">
                    {vitalsSummary.avgHeartRate != null ? `${vitalsSummary.avgHeartRate} bpm` : "—"}
                  </div>
                </div>
                <div className="p-2 rounded-lg bg-[#F7F5F0] border border-[#E5E2DC]">
                  <div className="text-[#64748B] text-[8.5px] uppercase">Latest BMI</div>
                  <div className="font-semibold text-[#0B1220]">
                    {vitalsSummary.latestBmi != null ? `${vitalsSummary.latestBmi}` : "—"}
                    {vitalsSummary.latestWeightKg != null ? ` (${vitalsSummary.latestWeightKg}kg)` : ""}
                  </div>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Compliance & Verification Footer */}
        <div className="pdf-block px-9 py-5 border-t border-[#E5E2DC] bg-[#F7F5F0] space-y-2.5">
          <div className="flex items-center justify-between">
            <div className="inline-flex items-center gap-1.5 px-2.5 py-1 bg-white rounded-full border border-[#E5E2DC]">
              <ShieldCheck size={12} className="text-[#059669]" />
              <span
                className="text-[8.5px] font-semibold text-[#0B1220] uppercase tracking-[0.16em]"
                style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
              >
                Confidential Patient Summary
              </span>
            </div>
            <span
              className="text-[8.5px] uppercase tracking-[0.18em] text-[#64748B]"
              style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
            >
              Dawa Lens &nbsp;·&nbsp; Clinical Intelligence
            </span>
          </div>
          <p className="text-[10px] text-[#64748B] leading-[1.55]">
            Generated by the Dawa Lens AI clinical engine from self-reported dosage logs and patient-reported wellness entries.
            <span className="text-[#0B1220] font-medium ml-1">
              Always consult a licensed healthcare provider before adjusting any prescribed medication regimen.
            </span>
          </p>
          <div className="flex items-center justify-between pt-1 border-t border-[#E5E2DC]/80">
            <span
              className="text-[9px] uppercase tracking-[0.16em] text-[#64748B]"
              style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
            >
              Dawa Lens &nbsp;·&nbsp; REF: DL-{refCode}
            </span>
            <span
              className="text-[9px] uppercase tracking-[0.16em] text-[#0B1220] font-semibold"
              style={{ fontFamily: '"JetBrains Mono", ui-monospace, monospace' }}
            >
              {periodDays}-Day Window · Page 02 / 02
            </span>
          </div>
        </div>
      </div>
    </div>
  );
};
