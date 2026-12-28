import { useState, useMemo, useEffect, useCallback, useRef } from "react";
import { motion, useReducedMotion } from "framer-motion";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import { useApp } from "@/contexts/AppContext";
import {
  Printer,
  Download,
  Activity,
  Sparkles,
  Loader2,
  Info,
  CheckCircle2,
  ArrowRight,
  Share2,
  Eye,
  Smile,
  Zap,
  Brain,
  Heart,
  RefreshCw,
  MoreVertical,
  Pill,
  ShieldCheck,
} from "@/lib/icons";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { aiApi } from "@/services/api";
import { generateLocalClinicalAssessment } from "@/services/clinicalAssessmentService";
import { VitalityTrends2D } from "@/components/wellness/VitalityTrends2D";
import { storage } from "@/lib/storage";
import { format, subDays, isSameDay } from "date-fns";
import { summarizeVitals } from "@/lib/vitalsUtils";
import { toDate } from "@/lib/utils";
import { calculateVitalitySummary, type VitalityDataPoint } from "@/lib/vitalityUtils";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { ScrollArea } from "@/components/ui/scroll-area";
import { MedicalReportContent } from "@/components/MedicalReportContent";
import { toast } from "sonner";
import { usePatientScope } from "@/hooks/usePatientScope";
import {
  precompileReport,
  downloadOrSharePdf,
  getPreparedReport,
} from "@/services/pdfReportService";
import { SCREEN_MEDIA } from "@/lib/screenMedia";
import { EDITORIAL_EASE, EditorialEyebrow } from "@/components/editorial/EditorialPrimitives";

const container = {
  hidden: {},
  show: { transition: { staggerChildren: 0.09 } },
};
const item = {
  hidden: { opacity: 0, y: 18 },
  show: { opacity: 1, y: 0, transition: { duration: 0.6, ease: EDITORIAL_EASE } },
};

function useCountUp(target: number, durationMs = 1150): number {
  const prefersReduced = useReducedMotion();
  const [display, setDisplay] = useState(target);

  useEffect(() => {
    if (prefersReduced) {
      setDisplay(target);
      return;
    }
    let rafId = 0;
    const start = performance.now();
    const from = 0;
    const step = (now: number) => {
      const t = Math.min(1, (now - start) / durationMs);
      const eased = 1 - Math.pow(1 - t, 3);
      setDisplay(Math.round(from + (target - from) * eased));
      if (t < 1) {
        rafId = requestAnimationFrame(step);
      }
    };
    setDisplay(0);
    rafId = requestAnimationFrame(step);
    return () => cancelAnimationFrame(rafId);
  }, [target, durationMs, prefersReduced]);

  return display;
}

function getTierColor(score: number): string {
  if (score >= 85) return "#34d399";
  if (score >= 65) return "#fbbf24";
  return "#fb7185";
}

function AdherenceChronoRing({
  score,
  days,
  patientName,
}: {
  score: number;
  days: VitalityDataPoint[];
  patientName: string;
}) {
  const prefersReduced = useReducedMotion();
  const count = useCountUp(score, 1200);
  const clamped = Math.max(0, Math.min(100, score));
  const radius = 84;
  const circumference = 2 * Math.PI * radius;
  const targetOffset = circumference * (1 - clamped / 100);
  const accentHex = getTierColor(score);
  const glowHex = score >= 85 ? "rgba(52, 211, 153, 0.35)" : score >= 65 ? "rgba(251, 191, 36, 0.32)" : "rgba(251, 113, 133, 0.35)";

  return (
    <div className="relative flex flex-col items-center justify-center shrink-0 self-center">
      <div className="relative w-[204px] h-[204px] sm:w-[224px] sm:h-[224px]">
        <svg
          viewBox="0 0 220 220"
          className="w-full h-full overflow-visible"
          role="img"
          aria-label={`7-day adherence score ${score} percent`}
        >
          <defs>
            <linearGradient id="dossierRingGrad" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor={score >= 85 ? "#6ee7b7" : score >= 65 ? "#fde68a" : "#fda4af"} />
              <stop offset="55%" stopColor={accentHex} />
              <stop offset="100%" stopColor={score >= 85 ? "#0d9488" : score >= 65 ? "#d97706" : "#e11d48"} />
            </linearGradient>
            <filter id="dossierRingGlow" x="-30%" y="-30%" width="160%" height="160%">
              <feDropShadow dx="0" dy="0" stdDeviation="4" floodColor={glowHex} />
            </filter>
          </defs>

          {/* Subtle outer compass bezel */}
          <circle
            cx="110"
            cy="110"
            r="102"
            fill="none"
            stroke="rgba(255,255,255,0.08)"
            strokeWidth="1"
            strokeDasharray="2 6"
          />

          {/* 7 radial day-status notches mapped from real 7-day data */}
          {days.slice(0, 7).map((d, idx) => {
            const angleDeg = -90 + (idx * 360) / 7;
            const rad = (angleDeg * Math.PI) / 180;
            const innerR = 96;
            const outerR = 105;
            const x1 = 110 + innerR * Math.cos(rad);
            const y1 = 110 + innerR * Math.sin(rad);
            const x2 = 110 + outerR * Math.cos(rad);
            const y2 = 110 + outerR * Math.sin(rad);
            const dayColor = getTierColor(d.adherence);
            return (
              <line
                key={d.name || idx}
                x1={x1}
                y1={y1}
                x2={x2}
                y2={y2}
                stroke={dayColor}
                strokeWidth="3"
                strokeLinecap="round"
                opacity="0.92"
              />
            );
          })}

          {/* Inner machined track ring */}
          <circle
            cx="110"
            cy="110"
            r={radius}
            fill="rgba(255,255,255,0.035)"
            stroke="rgba(255,255,255,0.12)"
            strokeWidth="8"
          />

          {/* Animated adherence sweep arc */}
          <motion.circle
            cx="110"
            cy="110"
            r={radius}
            fill="none"
            stroke="url(#dossierRingGrad)"
            strokeWidth="8.5"
            strokeLinecap="round"
            strokeDasharray={circumference}
            initial={{ strokeDashoffset: prefersReduced ? targetOffset : circumference }}
            animate={{ strokeDashoffset: targetOffset }}
            transition={{ duration: prefersReduced ? 0 : 1.2, ease: [0.16, 1, 0.3, 1], delay: 0.12 }}
            transform="rotate(-90 110 110)"
            filter="url(#dossierRingGlow)"
          />
        </svg>

        {/* Center optical readout */}
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center text-center px-6">
          <span className="editorial-mono text-[8.5px] text-white/55 tracking-[0.2em]">
            7-Day Score
          </span>
          <div className="editorial-tabular flex items-baseline justify-center leading-none mt-1">
            <span className="text-[48px] sm:text-[54px] font-light tracking-[-0.045em] text-white">
              {count}
            </span>
            <span className="text-[20px] font-light text-white/55 ml-0.5">%</span>
          </div>
          <span
            className="mt-2 inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-[9.5px] editorial-mono border"
            style={{
              color: accentHex,
              borderColor: `${accentHex}55`,
              background: `${accentHex}18`,
            }}
          >
            {score >= 85 ? "Optimal" : score >= 65 ? "Steady" : "Needs Focus"}
          </span>
        </div>
      </div>
      <div className="mt-2 text-center">
        <span className="editorial-mono text-[9px] text-white/55 tracking-[0.18em] block truncate max-w-[210px]">
          {patientName}
        </span>
      </div>
    </div>
  );
}

export default function ReportPage() {
  const { selectedPatientId } = useApp();
  const [loading, setLoading] = useState(false);
  const [periodDays, setPeriodDays] = useState<7 | 14 | 30 | 90>(7);

  interface WellnessInsight {
    summary?: string;
    dosagePatterns?: string;
    lifestyleAnalysis?: string;
    insights?: string[];
    actionItems?: string[];
    source?: "local" | "ai";
  }
  const cacheKey = `dawa_clinical_assessment_${selectedPatientId || "default"}`;
  const [insights, setInsights] = useState<WellnessInsight | null>(() => {
    try {
      const cached = sessionStorage.getItem(cacheKey);
      return cached ? JSON.parse(cached) : null;
    } catch {
      return null;
    }
  });

  const {
    resolvedPatient,
    scopedDoseLogs,
    scopedWellnessLogs,
    scopedMedicines,
  } = usePatientScope();
  const patientName = resolvedPatient.name;
  const patientAge = resolvedPatient.age ? `${resolvedPatient.age} yrs` : "N/A";
  const patientGender = resolvedPatient.gender ?? "N/A";

  // Prepare Chart Data (Last 7 Days)
  const chartData = useMemo(() => {
    return calculateVitalitySummary(scopedDoseLogs, scopedWellnessLogs);
  }, [scopedDoseLogs, scopedWellnessLogs]);

  // Medicines that had at least one dose logged in the past 7 days
  const medicinesLast7Days = useMemo(() => {
    const last7 = Array.from({ length: 7 }).map((_, i) => subDays(new Date(), 6 - i));
    const doseLogsLast7 = scopedDoseLogs.filter((l) => {
      const d = new Date(l.scheduledTime || l.actionTime);
      return last7.some((day) => isSameDay(d, day));
    });
    const loggedNames = new Set(
      doseLogsLast7.map((l) => (l.medicineName || "").toLowerCase().trim())
    );
    const matched = scopedMedicines.filter((m) =>
      loggedNames.has((m.name || "").toLowerCase().trim())
    );
    // Fallback: derive from logs when no medicines match by name
    if (matched.length > 0) return matched;
    return doseLogsLast7.reduce((acc: typeof scopedMedicines, l) => {
      const name = (l.medicineName || "").trim();
      if (name && !acc.find((m) => m.name === name)) {
        acc.push({ id: l.reminderId || name, name, dosage: l.dose || "" } as any);
      }
      return acc;
    }, []);
  }, [scopedDoseLogs, scopedMedicines]);

  const adherenceScore = useMemo(() => {
    if (periodDays === 7) {
      return Math.round(chartData.reduce((acc, d) => acc + d.adherence, 0) / 7) || 0;
    }
    const cutoff = Date.now() - periodDays * 24 * 60 * 60 * 1000;
    const windowLogs = scopedDoseLogs.filter((l) => {
      const ts = l.scheduledTime || l.actionTime;
      return ts ? new Date(ts).getTime() >= cutoff : false;
    });
    const taken = windowLogs.filter((l) => l.action === "taken").length;
    const scored = windowLogs.filter((l) => l.action === "taken" || l.action === "missed" || l.action === "skipped").length;
    return scored > 0 ? Math.round((taken / scored) * 100) : 0;
  }, [chartData, periodDays, scopedDoseLogs]);

  const vitalsSummary = useMemo(
    () => summarizeVitals(scopedWellnessLogs, periodDays),
    [scopedWellnessLogs, periodDays]
  );

  // Emotional Wellness Statistics (last 7 days)
  const emotionalStats = useMemo(() => {
    const last7 = Array.from({ length: 7 }).map((_, i) =>
      subDays(new Date(), 6 - i)
    );
    const symptomLogs = scopedWellnessLogs.filter((l) => l.type === "symptom" || l.type === "mood");

    const logsLast7 = symptomLogs.filter((l) => {
      const d = toDate(l.timestamp);
      return last7.some((day) => isSameDay(d, day));
    });

    const daysWithData = last7.filter((day) =>
      symptomLogs.some((l) => isSameDay(toDate(l.timestamp), day))
    ).length;

    if (logsLast7.length === 0) return null;

    const avgMood =
      logsLast7.reduce((acc, l) => acc + (Number(l.data?.mood ?? l.mood) || 0), 0) /
      logsLast7.length;
    const avgEnergy =
      logsLast7.reduce((acc, l) => acc + (Number(l.data?.energy ?? l.energy) || 0), 0) /
      logsLast7.length;

    // Tally symptom frequency
    const symptomCount: Record<string, number> = {};
    logsLast7.forEach((l) => {
      const syms = (l.data?.symptoms ?? l.symptoms) as string[] | undefined;
      if (syms)
        syms.forEach((s) => {
          symptomCount[s] = (symptomCount[s] || 0) + 1;
        });
    });
    const topSymptoms = Object.entries(symptomCount)
      .sort((a, b) => b[1] - a[1])
      .slice(0, 4)
      .map(([name, count]) => ({ name, count }));

    const moodLabel =
      avgMood >= 3.5 ? "Positive" : avgMood >= 2.5 ? "Neutral" : "Low";
    const moodColor =
      avgMood >= 3.5
        ? "text-success"
        : avgMood >= 2.5
        ? "text-warning"
        : "text-destructive";
    const moodBg =
      avgMood >= 3.5
        ? "bg-success/10"
        : avgMood >= 2.5
        ? "bg-warning/10"
        : "bg-destructive/10";

    return {
      avgMood,
      avgEnergy,
      topSymptoms,
      daysWithData,
      moodLabel,
      moodColor,
      moodBg,
    };
  }, [scopedWellnessLogs]);

  const [showPreview, setShowPreview] = useState(false);
  const [selectedDayIdx, setSelectedDayIdx] = useState<number>(6);
  const previewContainerRef = useRef<HTMLDivElement | null>(null);
  const [previewScale, setPreviewScale] = useState(1);
  const [previewContentHeight, setPreviewContentHeight] = useState(2280);
  const previewContentRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!showPreview) return;
    const updateScale = () => {
      const containerEl = previewContainerRef.current;
      const contentEl = previewContentRef.current;
      if (containerEl) {
        const availableW = containerEl.clientWidth - 32;
        if (availableW > 0) {
          setPreviewScale(Math.min(1, availableW / 800));
        }
      }
      if (contentEl) {
        setPreviewContentHeight(contentEl.scrollHeight || 2280);
      }
    };
    const rafId = requestAnimationFrame(updateScale);
    const observer = typeof ResizeObserver !== "undefined" ? new ResizeObserver(updateScale) : null;
    if (observer && previewContainerRef.current) observer.observe(previewContainerRef.current);
    if (observer && previewContentRef.current) observer.observe(previewContentRef.current);
    window.addEventListener("resize", updateScale);
    return () => {
      cancelAnimationFrame(rafId);
      observer?.disconnect();
      window.removeEventListener("resize", updateScale);
    };
  }, [showPreview, insights, scopedDoseLogs.length, scopedWellnessLogs.length]);

  // Stable clinical dossier reference code (matches MedicalReportContent)
  const dossierRefCode = useMemo(() => {
    let hash = 0;
    const str = `${patientName}-${adherenceScore}-${scopedDoseLogs.length}`;
    for (let i = 0; i < str.length; i++) {
      hash = (hash << 5) - hash + str.charCodeAt(i);
      hash |= 0;
    }
    return `DL-${Math.abs(hash).toString(36).substring(0, 6).toUpperCase().padEnd(6, "X")}`;
  }, [patientName, adherenceScore, scopedDoseLogs.length]);

  const dateRangeLabel = useMemo(() => {
    return `${format(subDays(new Date(), 6), "MMM d")} – ${format(new Date(), "MMM d")}`.toUpperCase();
  }, []);

  const sevenDayDoseStats = useMemo(() => {
    const last7 = Array.from({ length: 7 }).map((_, i) => subDays(new Date(), 6 - i));
    const logs7 = scopedDoseLogs.filter((l) => {
      const d = toDate(l.scheduledTime || l.actionTime);
      return last7.some((day) => isSameDay(d, day));
    });
    const taken = logs7.filter((l) => l.action === "taken").length;
    return { taken, total: logs7.length };
  }, [scopedDoseLogs]);

  const activeRegimenList = useMemo(() => {
    return medicinesLast7Days.length > 0 ? medicinesLast7Days : scopedMedicines;
  }, [medicinesLast7Days, scopedMedicines]);

  const selectedDay = chartData[selectedDayIdx] ?? chartData[chartData.length - 1];

  const fetchInsights = useCallback(async (forceRefresh = false) => {
    if (!forceRefresh) {
      try {
        const item = sessionStorage.getItem(cacheKey);
        if (item) {
          setInsights(JSON.parse(item));
          return;
        }
      } catch {}

      try {
        const persistentItem = await storage.getItem<string | null>(cacheKey, null);
        if (persistentItem) {
          const parsed = JSON.parse(persistentItem);
          setInsights(parsed);
          try {
            sessionStorage.setItem(cacheKey, persistentItem);
          } catch {}
          return;
        }
      } catch {}
    }

    if (scopedDoseLogs.length === 0 && scopedMedicines.length === 0) {
      setLoading(false);
      return;
    }
    setLoading(true);

    const isOffline = typeof navigator !== "undefined" && !navigator.onLine;

    // When offline, execute the on-device clinical assessment immediately without waiting for network failure
    if (isOffline) {
      const local = generateLocalClinicalAssessment(
        scopedDoseLogs,
        scopedWellnessLogs,
        scopedMedicines.filter((m) => !m.isConflict),
        resolvedPatient
      );
      setInsights(local);
      try {
        const str = JSON.stringify(local);
        sessionStorage.setItem(cacheKey, str);
        await storage.setItem(cacheKey, str);
      } catch {}
      setLoading(false);
      return;
    }

    try {
      const res = await aiApi.getWellnessInsight({
        doseLogs: scopedDoseLogs.slice(0, 70),
        wellnessLogs: scopedWellnessLogs.slice(0, 50),
        medicines: scopedMedicines.filter((m) => !m.isConflict),
        patientContext: {
          name: resolvedPatient.name,
          age: resolvedPatient.age,
          gender: resolvedPatient.gender,
          type: resolvedPatient.type,
          conditions: resolvedPatient.conditions,
          allergies: resolvedPatient.allergies,
        },
      });
      if (res && typeof res === "object") {
        const enriched = { ...(res as any), source: "ai" as const };
        setInsights(enriched);
        try {
          const str = JSON.stringify(enriched);
          sessionStorage.setItem(cacheKey, str);
          await storage.setItem(cacheKey, str);
        } catch (e) {
          console.error("Failed to save clinical assessment to storage", e);
        }
      } else {
        const local = generateLocalClinicalAssessment(
          scopedDoseLogs,
          scopedWellnessLogs,
          scopedMedicines.filter((m) => !m.isConflict),
          resolvedPatient
        );
        setInsights(local);
        try {
          const str = JSON.stringify(local);
          sessionStorage.setItem(cacheKey, str);
          await storage.setItem(cacheKey, str);
        } catch {}
      }
    } catch (err) {
      console.warn("AI Clinical Assessment fetch failed, generating local assessment:", err);
      const local = generateLocalClinicalAssessment(
        scopedDoseLogs,
        scopedWellnessLogs,
        scopedMedicines.filter((m) => !m.isConflict),
        resolvedPatient
      );
      setInsights(local);
      try {
        const str = JSON.stringify(local);
        sessionStorage.setItem(cacheKey, str);
        await storage.setItem(cacheKey, str);
      } catch {}
    } finally {
      setLoading(false);
    }
  }, [cacheKey, scopedDoseLogs, scopedWellnessLogs, scopedMedicines, resolvedPatient]);

  useEffect(() => {
    let cancelled = false;
    async function loadInitial() {
      try {
        const item = sessionStorage.getItem(cacheKey);
        if (item) {
          setInsights(JSON.parse(item));
          return;
        }
      } catch {}

      try {
        const persistentItem = await storage.getItem<string | null>(cacheKey, null);
        if (persistentItem && !cancelled) {
          const parsed = JSON.parse(persistentItem);
          setInsights(parsed);
          try {
            sessionStorage.setItem(cacheKey, persistentItem);
          } catch {}
          return;
        }
      } catch {}

      if (!cancelled) {
        fetchInsights();
      }
    }
    loadInitial();
    return () => {
      cancelled = true;
    };
  }, [cacheKey, fetchInsights]);

  const handlePrint = () => {
    window.print();
  };

  const [downloading, setDownloading] = useState(false);

  const reportSignature = useMemo(() => {
    return [
      resolvedPatient.id || "default",
      patientName,
      periodDays,
      adherenceScore,
      scopedDoseLogs.length,
      medicinesLast7Days.length,
      vitalsSummary.count,
      insights?.summary ? insights.summary.slice(0, 30) : "no-insight",
      format(new Date(), "yyyyMMdd"),
    ].join("_");
  }, [
    resolvedPatient.id,
    patientName,
    periodDays,
    adherenceScore,
    scopedDoseLogs.length,
    medicinesLast7Days.length,
    vitalsSummary.count,
    insights?.summary,
  ]);

  const safePatientName = useMemo(() => {
    return patientName.replace(/[^a-z0-9]/gi, "-").replace(/-+/g, "-");
  }, [patientName]);

  const reportFileName = useMemo(() => {
    return `DawaLens-Report-${safePatientName}-${format(new Date(), "yyyyMMdd")}.pdf`;
  }, [safePatientName]);

  // Speculative Background Pre-compilation:
  // Prepares the PDF in memory while the user is viewing the report.
  // When the user taps Download, it delivers immediately with 0ms wait.
  useEffect(() => {
    let timer: NodeJS.Timeout;
    const triggerBackgroundPrecompile = () => {
      const element = document.getElementById("medical-report-content-download");
      if (!element) return;
      if (getPreparedReport(reportSignature)) return;

      if (typeof window !== "undefined" && "requestIdleCallback" in window) {
        (window as any).requestIdleCallback(
          () => {
            precompileReport(reportSignature, element, reportFileName);
          },
          { timeout: 1500 }
        );
      } else {
        timer = setTimeout(() => {
          precompileReport(reportSignature, element, reportFileName);
        }, 300);
      }
    };

    const initialTimer = setTimeout(triggerBackgroundPrecompile, 150);

    return () => {
      clearTimeout(initialTimer);
      if (timer) clearTimeout(timer);
    };
  }, [reportSignature, reportFileName]);

  const handleDownloadPDF = async () => {
    if (downloading) return;
    setDownloading(true);

    const isAlreadyPrepared = Boolean(getPreparedReport(reportSignature));
    let toastId: string | number | undefined;

    if (!isAlreadyPrepared) {
      toastId = toast.loading("Preparing Care Report...");
    }

    try {
      const element = document.getElementById("medical-report-content-download");
      if (!element) throw new Error("Report content not found");

      await downloadOrSharePdf({
        signature: reportSignature,
        container: element,
        fileName: reportFileName,
        patientName,
      });

      if (toastId) {
        toast.success("Care Report generated successfully!", { id: toastId });
      } else {
        toast.success("Care Report downloaded!");
      }
    } catch (err) {
      console.error("PDF generation failed", err);
      if (toastId) {
        toast.error("Failed to generate PDF report. Please try again.", {
          id: toastId,
        });
      } else {
        toast.error("Failed to generate PDF report. Please try again.");
      }
    } finally {
      setDownloading(false);
    }
  };

  const handleShare = async () => {
    const element = document.getElementById("medical-report-content-download");
    if (element && typeof navigator !== "undefined" && "share" in navigator) {
      try {
        await downloadOrSharePdf({
          signature: reportSignature,
          container: element,
          fileName: reportFileName,
          patientName,
          preferShare: true,
        });
        return;
      } catch (err) {
        console.warn("PDF Web Share failed, falling back to text share", err);
      }
    }

    if (!insights) return;
    const shareText =
      `Medical Report Summary for ${patientName} (${periodDays}-day window)\n` +
      `Date: ${format(new Date(), "MMMM do, yyyy")}\n` +
      `Adherence Score: ${adherenceScore}%\n\n` +
      `Summary: ${insights.summary}\n\n` +
      `Action Items:\n${
        insights.actionItems?.map((item: string) => `- ${item}`).join("\n") ||
        "None"
      }`;

    try {
      if (typeof navigator !== "undefined" && navigator.share) {
        await navigator.share({
          title: `Care Report - ${patientName}`,
          text: shareText,
        });
      } else {
        await navigator.clipboard.writeText(shareText);
        toast.success("Report summary copied to clipboard!");
      }
    } catch (err) {
      console.error("Share failed", err);
    }
  };

  const isOptimal = adherenceScore >= 85;
  const heroTierDot = isOptimal
    ? "bg-emerald-400"
    : adherenceScore >= 65
      ? "bg-amber-400"
      : "bg-rose-400";

  return (
    <div className="w-full min-w-0 pt-2 sm:pt-4 pb-12 print:p-0 print:m-0 print:bg-white print:text-black">
      {/* -------------------- WEB VIEW -------------------- */}
      <div className="print:hidden space-y-6">
        {/* ─── 01 / Cinematic Inset Clinical Dossier Hero Stage ─── */}
        <section
          className={`care-dossier-hero ${isOptimal ? "care-dossier-hero--emerald" : ""} rounded-[28px] p-5 sm:p-8 lg:p-10`}
        >
          {/* Atmospheric background photograph + directional edge-blend scrim */}
          <img
            src={SCREEN_MEDIA.careReport.src}
            alt="Doctor and patient reviewing a clinical health report together"
            className="care-dossier-bg-media pointer-events-none absolute inset-0 h-full w-full object-cover object-center opacity-35"
          />
          <div
            className="pointer-events-none absolute inset-0"
            style={{
              background: isOptimal
                ? "linear-gradient(108deg, rgba(6,28,23,0.95) 0%, rgba(7,37,30,0.82) 48%, rgba(6,28,23,0.88) 100%), linear-gradient(to bottom, rgba(6,28,23,0.4) 0%, transparent 45%, rgba(6,28,23,0.96) 100%)"
                : "linear-gradient(108deg, rgba(7,20,38,0.95) 0%, rgba(10,31,61,0.82) 48%, rgba(7,20,38,0.88) 100%), linear-gradient(to bottom, rgba(7,20,38,0.4) 0%, transparent 45%, rgba(7,20,38,0.96) 100%)",
            }}
            aria-hidden="true"
          />
          <div className="editorial-grain z-[1]" aria-hidden="true" />

          {/* Top Architectural Metadata Bar */}
          <div className="relative z-10 flex flex-wrap items-center justify-between gap-3 pb-6 border-b border-white/12">
            <div className="flex items-center gap-2.5 min-w-0">
              <span className={`h-2 w-2 rounded-full ${heroTierDot} shrink-0`} />
              <span className="editorial-mono text-[9.5px] sm:text-[10px] text-white/80 whitespace-nowrap">
                01 / Clinical Dossier<span className="hidden sm:inline"> · Physician Ready</span>
              </span>
            </div>
            <div className="editorial-glass-dark rounded-full px-3 py-1.5 flex items-center gap-2.5 shrink-0">
              <ShieldCheck size={12} className={isOptimal ? "text-emerald-300" : "text-sky-300"} />
              <span className="editorial-mono text-[9px] text-white/85">
                {dossierRefCode}
              </span>
              <span className="text-white/25 text-[10px]" aria-hidden="true">|</span>
              <span className="editorial-mono text-[9px] text-white/60">
                {dateRangeLabel}
              </span>
            </div>
          </div>

          {/* Asymmetric Hero Split */}
          <div className="relative z-10 grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-6 items-center py-7 sm:py-9">
            <div className="lg:col-span-7 space-y-5 min-w-0">
              <h1
                className="care-dossier-rise editorial-display text-[38px] sm:text-[50px] lg:text-[58px] font-medium text-white leading-[0.96] tracking-[-0.04em]"
                style={{ "--cd-delay": "60ms" } as React.CSSProperties}
              >
                <span className="block">Clinical Care</span>
                <span className="block">
                  <em className="editorial-serif text-[1.12em] text-white/68 font-normal">
                    Dossier.
                  </em>
                </span>
              </h1>

              <p
                className="care-dossier-rise text-[14px] sm:text-[15.5px] text-white/75 leading-[1.58] max-w-[30rem]"
                style={{ "--cd-delay": "150ms" } as React.CSSProperties}
              >
                {(() => {
                  const bioParts = [
                    patientAge !== "N/A" ? patientAge : null,
                    patientGender !== "N/A" ? patientGender : null,
                  ].filter(Boolean);
                  const subject = bioParts.length > 0
                    ? `${patientName} (${bioParts.join(" · ")})`
                    : patientName;
                  if (adherenceScore >= 90) {
                    return `Seven-day clinical summary for ${subject} — exceptional dose consistency and ready for physician review.`;
                  }
                  if (adherenceScore >= 70) {
                    return `Seven-day clinical summary for ${subject} — steady adherence with targeted intervals highlighted below.`;
                  }
                  return `Seven-day clinical summary for ${subject} — review missed intervals and recommended backup timing below.`;
                })()}
              </p>

              {/* Action Row: Text-Roll Primary + Liquid-Glass Secondary Controls */}
              <div
                className="care-dossier-rise flex flex-wrap items-center gap-2.5 pt-1"
                style={{ "--cd-delay": "240ms" } as React.CSSProperties}
              >
                <button
                  type="button"
                  onClick={handleDownloadPDF}
                  disabled={downloading}
                  className={`care-dossier-pill-primary ${isOptimal ? "care-dossier-pill-primary--emerald" : ""} disabled:opacity-60`}
                  title="Download PDF Report"
                >
                  <span className="care-dossier-roll-window">
                    <span className="care-dossier-roll-inner">
                      <span>{downloading ? "Preparing PDF…" : "Export PDF"}</span>
                      <span aria-hidden="true">{downloading ? "Preparing PDF…" : "Export PDF"}</span>
                    </span>
                  </span>
                  <span className="care-dossier-roll-chip" aria-hidden="true">
                    {downloading ? (
                      <Loader2 size={14} className="animate-spin" />
                    ) : (
                      <Download size={14} />
                    )}
                  </span>
                </button>

                <button
                  type="button"
                  onClick={() => setShowPreview(true)}
                  className="editorial-glass-dark h-11 px-4 rounded-full text-white text-[12.5px] font-medium inline-flex items-center gap-2 hover:bg-white/10 transition-colors active:scale-95"
                >
                  <Eye size={14} className="text-white/85" />
                  <span>Preview</span>
                </button>

                {/* Period Window Selector (7D / 14D / 30D / 90D) */}
                <div className="inline-flex items-center p-1 rounded-full bg-white/10 border border-white/15">
                  {([7, 14, 30, 90] as const).map((d) => (
                    <button
                      key={d}
                      type="button"
                      onClick={() => setPeriodDays(d)}
                      className={`px-2.5 h-8 rounded-full text-[11px] font-semibold transition-colors ${
                        periodDays === d
                          ? "bg-white text-[#071426]"
                          : "text-white/75 hover:text-white"
                      }`}
                    >
                      {d}D
                    </button>
                  ))}
                </div>

                <div className="hidden sm:flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleShare}
                    className="editorial-glass-dark w-11 h-11 rounded-full text-white inline-flex items-center justify-center hover:bg-white/10 transition-colors active:scale-95"
                    title="Share Report"
                    aria-label="Share Report"
                  >
                    <Share2 size={15} />
                  </button>
                  <button
                    type="button"
                    onClick={handlePrint}
                    className="editorial-glass-dark w-11 h-11 rounded-full text-white inline-flex items-center justify-center hover:bg-white/10 transition-colors active:scale-95"
                    title="Print Medical Report"
                    aria-label="Print Medical Report"
                  >
                    <Printer size={15} />
                  </button>
                </div>

                <div className="sm:hidden">
                  <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                      <button
                        type="button"
                        className="editorial-glass-dark w-11 h-11 rounded-full text-white inline-flex items-center justify-center active:scale-95"
                        aria-label="More report actions"
                      >
                        <MoreVertical size={16} />
                      </button>
                    </DropdownMenuTrigger>
                    <DropdownMenuContent
                      align="end"
                      className="rounded-2xl p-1.5 min-w-[170px] border-border bg-card"
                    >
                      <DropdownMenuItem
                        onClick={handleShare}
                        className="gap-2.5 font-medium text-xs rounded-xl p-2.5 cursor-pointer"
                      >
                        <Share2 size={15} />
                        Share Summary
                      </DropdownMenuItem>
                      <DropdownMenuSeparator className="my-1 bg-border/40" />
                      <DropdownMenuItem
                        onClick={handlePrint}
                        className="gap-2.5 font-medium text-xs rounded-xl p-2.5 cursor-pointer"
                      >
                        <Printer size={15} />
                        Print Report
                      </DropdownMenuItem>
                    </DropdownMenuContent>
                  </DropdownMenu>
                </div>
              </div>
            </div>

            {/* Right: Machined Orbital Clinical Adherence Chrono-Ring */}
            <div className="lg:col-span-5 flex justify-center lg:justify-end">
              <AdherenceChronoRing
                score={adherenceScore}
                days={chartData}
                patientName={patientName}
              />
            </div>
          </div>

          {/* Bottom Pipe-Separated Clinical Telemetry Strip */}
          <div className="relative z-10 grid grid-cols-2 md:grid-cols-4 md:divide-x divide-white/12 gap-y-5 md:gap-y-0 pt-5 border-t border-white/12">
            <div className="md:pr-5">
              <p className="editorial-mono text-[9px] text-white/50">7-Day Score</p>
              <p className="editorial-tabular text-[22px] sm:text-[24px] font-light text-white tracking-[-0.03em] mt-1">
                {adherenceScore}%
              </p>
            </div>
            <div className="md:px-5">
              <p className="editorial-mono text-[9px] text-white/50">Active Regimen</p>
              <p className="editorial-tabular text-[22px] sm:text-[24px] font-light text-white tracking-[-0.03em] mt-1">
                {activeRegimenList.length}{" "}
                <span className="text-[12px] text-white/55 font-normal">
                  {activeRegimenList.length === 1 ? "med" : "meds"}
                </span>
              </p>
            </div>
            <div className="md:px-5">
              <p className="editorial-mono text-[9px] text-white/50">Doses Logged</p>
              <p className="editorial-tabular text-[22px] sm:text-[24px] font-light text-white tracking-[-0.03em] mt-1">
                {sevenDayDoseStats.taken}
                <span className="text-[14px] text-white/45 font-normal">
                  /{sevenDayDoseStats.total}
                </span>
              </p>
            </div>
            <div className="md:pl-5">
              <p className="editorial-mono text-[9px] text-white/50">Wellness Days</p>
              <p className="editorial-tabular text-[22px] sm:text-[24px] font-light text-white tracking-[-0.03em] mt-1">
                {emotionalStats?.daysWithData ?? 0}
                <span className="text-[14px] text-white/45 font-normal">/7</span>
              </p>
            </div>
          </div>
        </section>

        <motion.div
          variants={container}
          initial="hidden"
          animate="show"
          className="space-y-6"
        >
          {/* ─── 02 / Vitality & Adherence Telemetry Chapter ─── */}
          <motion.section variants={item} className="editorial-card p-5 sm:p-7 space-y-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div className="space-y-1.5">
                <EditorialEyebrow
                  index="02"
                  label="Vitality & Adherence Telemetry"
                  dotColor="bg-primary"
                />
                <h2 className="editorial-display text-[26px] sm:text-[30px] font-medium text-foreground">
                  Seven-Day{" "}
                  <em className="editorial-serif text-[1.08em] text-muted-foreground font-normal">
                    Rhythm.
                  </em>
                </h2>
              </div>
              <div className="inline-flex items-center gap-2 rounded-full border border-border/80 bg-secondary/60 px-3 py-1.5">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 animate-pulse" />
                <span className="editorial-mono text-[9px] text-muted-foreground">
                  Live Telemetry
                </span>
              </div>
            </div>

            {/* Interactive 7-Day Adherence Pulse Strip */}
            <div className="space-y-3">
              <div className="grid grid-cols-7 gap-1.5 sm:gap-2.5">
                {chartData.map((d, idx) => {
                  const isSelected = idx === selectedDayIdx;
                  const pct = Math.max(0, Math.min(100, Math.round(d.adherence)));
                  const barColor =
                    pct >= 85
                      ? "bg-emerald-500"
                      : pct >= 65
                        ? "bg-amber-500"
                        : "bg-rose-500";
                  const shortDay = d.name.split(" ")[0]?.slice(0, 3) || d.name.slice(0, 3);
                  const numDay = d.name.split(" ")[1] || "";

                  return (
                    <button
                      key={d.name}
                      type="button"
                      onClick={() => setSelectedDayIdx(idx)}
                      className={`group flex flex-col items-center rounded-2xl border p-2 sm:p-2.5 transition-all active:scale-95 ${
                        isSelected
                          ? "border-primary/50 bg-primary/[0.08] shadow-sm"
                          : "border-border/70 bg-secondary/35 hover:border-primary/25 hover:bg-secondary/65"
                      }`}
                    >
                      <span className="editorial-tabular text-[10px] font-medium text-foreground">
                        {pct}%
                      </span>
                      <div className="relative my-2 h-14 w-2 sm:w-2.5 rounded-full bg-border/60 overflow-hidden">
                        <div
                          className={`absolute inset-x-0 bottom-0 rounded-full transition-all duration-500 ${barColor}`}
                          style={{ height: `${Math.max(pct, 6)}%` }}
                        />
                      </div>
                      <span className="editorial-mono text-[8.5px] sm:text-[9px] text-muted-foreground leading-none">
                        {shortDay}
                      </span>
                      {numDay && (
                        <span className="editorial-tabular text-[9px] text-muted-foreground/70 mt-0.5 leading-none">
                          {numDay}
                        </span>
                      )}
                    </button>
                  );
                })}
              </div>

              {selectedDay && (
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-border/70 bg-secondary/40 px-3.5 py-2.5">
                  <div className="flex items-center gap-2">
                    <span
                      className="h-2 w-2 rounded-full"
                      style={{ backgroundColor: getTierColor(selectedDay.adherence) }}
                    />
                    <span className="editorial-mono text-[9.5px] text-foreground">
                      {selectedDay.name}
                    </span>
                  </div>
                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-[11.5px] text-muted-foreground editorial-tabular">
                    <span>
                      Adherence{" "}
                      <strong className="text-foreground font-semibold">
                        {Math.round(selectedDay.adherence)}%
                      </strong>
                    </span>
                    <span>
                      Mood{" "}
                      <strong className="text-foreground font-semibold">
                        {selectedDay.mood != null ? `${(selectedDay.mood / 20).toFixed(1)}/5` : "—"}
                      </strong>
                    </span>
                    <span>
                      Energy{" "}
                      <strong className="text-foreground font-semibold">
                        {selectedDay.energy != null ? `${Math.round(selectedDay.energy)}%` : "—"}
                      </strong>
                    </span>
                  </div>
                </div>
              )}
            </div>

            <div className="pt-1">
              <VitalityTrends2D data={chartData} />
            </div>
          </motion.section>

          {/* ─── 03 / Asymmetric Clinical Bento: Active Regimen + Emotional Vitality ─── */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
            {/* 03A / Active Regimen & Stock Ledger (7 cols) */}
            <motion.section variants={item} className="lg:col-span-7 editorial-card p-5 sm:p-7 flex flex-col">
              <div className="flex items-start justify-between gap-3 mb-5">
                <div className="space-y-1.5">
                  <EditorialEyebrow
                    index="03A"
                    label="Active Regimen"
                    dotColor="bg-primary"
                  />
                  <h2 className="editorial-display text-[24px] sm:text-[26px] font-medium text-foreground">
                    Medication{" "}
                    <em className="editorial-serif text-[1.08em] text-muted-foreground font-normal">
                      Ledger.
                    </em>
                  </h2>
                </div>
                <span className="editorial-mono text-[9.5px] px-3 py-1 rounded-full bg-secondary border border-border/80 text-muted-foreground shrink-0">
                  {activeRegimenList.length} Active
                </span>
              </div>

              {activeRegimenList.length === 0 ? (
                <div className="flex-1 flex flex-col items-center justify-center rounded-2xl border border-dashed border-border bg-secondary/25 px-6 py-12 text-center">
                  <div className="w-11 h-11 rounded-2xl bg-primary/10 border border-primary/20 flex items-center justify-center text-primary mb-3">
                    <Pill size={18} />
                  </div>
                  <p className="text-[13.5px] font-medium text-foreground">
                    No active prescriptions recorded
                  </p>
                  <p className="text-[12px] text-muted-foreground mt-1 max-w-xs">
                    Add medications in your Med Vault to include dosage and stock telemetry in physician dossiers.
                  </p>
                </div>
              ) : (
                <div className="divide-y divide-border/75 border-t border-b border-border/75">
                  {activeRegimenList.map((med, idx) => {
                    const hasQty = typeof med.currentQuantity === "number";
                    const isLow = hasQty && (med.currentQuantity as number) <= 5;
                    return (
                      <div
                        key={med.id || `${med.name}-${idx}`}
                        className="group flex items-center gap-4 py-3.5 transition-colors"
                      >
                        <span className="editorial-mono text-[10px] text-muted-foreground/70 w-6 shrink-0">
                          {String(idx + 1).padStart(2, "0")}
                        </span>
                        <div className="min-w-0 flex-1">
                          <p className="text-[14.5px] font-medium text-foreground truncate">
                            {med.name}
                          </p>
                          <p className="text-[12px] text-muted-foreground truncate mt-0.5">
                            {med.dosage || "Standard dose"}
                            {med.frequencyPerDay ? ` · ${med.frequencyPerDay}× daily` : ""}
                          </p>
                        </div>
                        <span
                          className={`editorial-mono text-[9px] px-2.5 py-1 rounded-full border shrink-0 ${
                            isLow
                              ? "bg-rose-500/10 border-rose-500/25 text-rose-600 dark:text-rose-400"
                              : hasQty
                                ? "bg-emerald-500/10 border-emerald-500/25 text-emerald-600 dark:text-emerald-400"
                                : "bg-secondary border-border text-muted-foreground"
                          }`}
                        >
                          {hasQty
                            ? `${Math.round(med.currentQuantity as number)} ${med.unit || "units"}`
                            : "Logged 7d"}
                        </span>
                      </div>
                    );
                  })}
                </div>
              )}
            </motion.section>

            {/* 03B / Emotional Wellness & Symptom Signature (5 cols) */}
            <motion.section variants={item} className="lg:col-span-5 editorial-card p-5 sm:p-7 flex flex-col">
              <div className="flex items-start justify-between gap-3 mb-5">
                <div className="space-y-1.5">
                  <EditorialEyebrow
                    index="03B"
                    label="Emotional Vitality"
                    dotColor="bg-rose-500"
                  />
                  <h2 className="editorial-display text-[24px] sm:text-[26px] font-medium text-foreground">
                    Wellness{" "}
                    <em className="editorial-serif text-[1.08em] text-muted-foreground font-normal">
                      Signal.
                    </em>
                  </h2>
                </div>
                {emotionalStats && (
                  <span
                    className={`editorial-mono text-[9.5px] px-3 py-1 rounded-full shrink-0 ${emotionalStats.moodBg} ${emotionalStats.moodColor}`}
                  >
                    {emotionalStats.moodLabel}
                  </span>
                )}
              </div>

              {emotionalStats ? (
                <div className="space-y-4 flex-1 flex flex-col">
                  <div className="grid grid-cols-2 gap-3">
                    {/* Avg Mood */}
                    <div className="p-4 rounded-2xl bg-secondary/50 border border-border/75">
                      <div className="flex items-center gap-1.5 mb-2">
                        <Smile size={13} className="text-emerald-600 dark:text-emerald-400" />
                        <p className="editorial-mono text-[9px] text-muted-foreground">
                          Avg Mood
                        </p>
                      </div>
                      <p className="editorial-tabular text-[26px] font-light tracking-[-0.03em] text-foreground leading-none">
                        {emotionalStats.avgMood.toFixed(1)}
                        <span className="text-[11px] text-muted-foreground font-normal ml-1">
                          / 5
                        </span>
                      </p>
                      <div className="mt-3 flex gap-1">
                        {[1, 2, 3, 4, 5].map((n) => (
                          <div
                            key={n}
                            className={`flex-1 h-1 rounded-full ${
                              n <= Math.round(emotionalStats.avgMood)
                                ? "bg-emerald-500"
                                : "bg-border"
                            }`}
                          />
                        ))}
                      </div>
                    </div>

                    {/* Avg Energy */}
                    <div className="p-4 rounded-2xl bg-secondary/50 border border-border/75">
                      <div className="flex items-center gap-1.5 mb-2">
                        <Zap size={13} className="text-primary" />
                        <p className="editorial-mono text-[9px] text-muted-foreground">
                          Avg Energy
                        </p>
                      </div>
                      <p className="editorial-tabular text-[26px] font-light tracking-[-0.03em] text-foreground leading-none">
                        {emotionalStats.avgEnergy.toFixed(1)}
                        <span className="text-[11px] text-muted-foreground font-normal ml-1">
                          / 5
                        </span>
                      </p>
                      <div className="mt-3 flex gap-1">
                        {[1, 2, 3, 4, 5].map((n) => (
                          <div
                            key={n}
                            className={`flex-1 h-1 rounded-full ${
                              n <= Math.round(emotionalStats.avgEnergy)
                                ? "bg-primary"
                                : "bg-border"
                            }`}
                          />
                        ))}
                      </div>
                    </div>
                  </div>

                  {/* Consistency hairline bar */}
                  <div className="rounded-xl bg-secondary/40 border border-border/75 p-3.5 space-y-2">
                    <div className="flex items-center justify-between text-[11.5px]">
                      <span className="inline-flex items-center gap-1.5 text-muted-foreground font-medium">
                        <Brain size={13} className="text-muted-foreground/70" />
                        Logging Consistency
                      </span>
                      <span className="editorial-mono text-[9.5px] text-foreground">
                        {emotionalStats.daysWithData} / 7 Days
                      </span>
                    </div>
                    <div className="h-1.5 w-full rounded-full bg-border/70 overflow-hidden">
                      <div
                        className="h-full rounded-full bg-primary transition-all duration-700"
                        style={{ width: `${(emotionalStats.daysWithData / 7) * 100}%` }}
                      />
                    </div>
                  </div>

                  {emotionalStats.topSymptoms.length > 0 && (
                    <div className="pt-1">
                      <p className="editorial-mono text-[9.5px] text-muted-foreground mb-2.5">
                        Most Reported Symptoms
                      </p>
                      <div className="flex flex-wrap gap-2">
                        {emotionalStats.topSymptoms.map(({ name, count }) => (
                          <div
                            key={name}
                            className="flex items-center gap-1.5 px-3 py-1 rounded-full bg-secondary/70 border border-border/80"
                          >
                            <span className="text-[11.5px] font-medium text-foreground">
                              {name}
                            </span>
                            <span className="editorial-mono text-[9px] text-muted-foreground bg-background px-1.5 py-0.5 rounded-full">
                              {count}×
                            </span>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              ) : (
                <div className="flex-1 flex flex-col items-center justify-center rounded-2xl border border-dashed border-border bg-secondary/25 px-5 py-10 text-center">
                  <div className="w-11 h-11 rounded-2xl bg-rose-500/10 border border-rose-500/20 flex items-center justify-center text-rose-500 mb-3">
                    <Heart size={18} />
                  </div>
                  <p className="text-[13.5px] font-medium text-foreground">
                    No wellness check-ins yet
                  </p>
                  <p className="text-[12px] text-muted-foreground mt-1 max-w-[240px]">
                    Log daily mood, energy, or symptoms in the Wellness Hub to correlate how your regimen makes you feel.
                  </p>
                </div>
              )}
            </motion.section>
          </div>

          {/* ─── 04 / Physician Intelligence — Clinical Briefing ─── */}
          <motion.section variants={item} className="editorial-card p-5 sm:p-8">
            <div className="flex flex-wrap items-start justify-between gap-3 mb-6">
              <div className="space-y-1.5">
                <div className="flex items-center gap-2.5 flex-wrap">
                  <EditorialEyebrow
                    index="04"
                    label="Clinical Intelligence"
                    dotColor="bg-primary"
                  />
                  {insights && (
                    <span className="editorial-mono text-[9px] px-2.5 py-0.5 rounded-full bg-primary/10 text-primary border border-primary/20">
                      {insights.source === "local" ? "On-Device Engine" : "AI Clinical Engine"}
                    </span>
                  )}
                </div>
                <h2 className="editorial-display text-[26px] sm:text-[32px] font-medium text-foreground">
                  Physician{" "}
                  <em className="editorial-serif text-[1.08em] text-muted-foreground font-normal">
                    Briefing.
                  </em>
                </h2>
              </div>
              <button
                type="button"
                onClick={() => {
                  try {
                    sessionStorage.removeItem(cacheKey);
                    storage.removeItem(cacheKey);
                  } catch {}
                  fetchInsights(true);
                }}
                disabled={loading}
                className="inline-flex items-center gap-2 h-9 px-3.5 rounded-full border border-border bg-secondary/50 hover:bg-secondary text-foreground text-[12px] font-medium transition-colors active:scale-95 disabled:opacity-50"
                title="Refresh Assessment"
              >
                <RefreshCw size={13} className={loading ? "animate-spin text-primary" : ""} />
                <span>{loading ? "Analyzing…" : "Refresh"}</span>
              </button>
            </div>

            {insights ? (
              <div className="space-y-6">
                {/* Left-accented Executive Summary */}
                <div className="rounded-2xl border border-border/80 bg-secondary/35 p-5 sm:p-6 border-l-[3px] border-l-primary">
                  <p className="editorial-mono text-[9.5px] text-primary mb-2.5">
                    Executive Summary
                  </p>
                  <div className="text-[14px] font-normal text-foreground leading-[1.65] prose prose-sm dark:prose-invert max-w-none">
                    <ReactMarkdown
                      remarkPlugins={[remarkGfm]}
                      components={{
                        p: ({ children }) => (
                          <p className="mb-2 last:mb-0 leading-relaxed">{children}</p>
                        ),
                        strong: ({ children }) => (
                          <strong className="font-semibold text-foreground">{children}</strong>
                        ),
                        ul: ({ children }) => (
                          <ul className="list-disc ml-4 my-2 space-y-1">{children}</ul>
                        ),
                        ol: ({ children }) => (
                          <ol className="list-decimal ml-4 my-2 space-y-1">{children}</ol>
                        ),
                        li: ({ children }) => <li className="leading-relaxed">{children}</li>,
                        code: ({ children }) => (
                          <code className="bg-muted px-1.5 py-0.5 rounded text-primary text-xs font-mono">
                            {children}
                          </code>
                        ),
                        table: ({ children }) => (
                          <div className="overflow-x-auto no-scrollbar my-3 rounded-[12px] border border-border">
                            <table className="w-full text-xs text-left border-collapse">{children}</table>
                          </div>
                        ),
                        thead: ({ children }) => <thead className="bg-muted/50">{children}</thead>,
                        th: ({ children }) => (
                          <th className="px-3 py-2 border-b border-border font-bold whitespace-nowrap text-foreground">
                            {children}
                          </th>
                        ),
                        td: ({ children }) => (
                          <td className="px-3 py-2 border-b border-border/50 text-foreground">
                            {children}
                          </td>
                        ),
                      }}
                    >
                      {insights.summary}
                    </ReactMarkdown>
                  </div>
                </div>

                {/* Dosage Patterns & Lifestyle Sub-Briefs */}
                {(insights.dosagePatterns || insights.lifestyleAnalysis) && (
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    {insights.dosagePatterns && (
                      <div className="rounded-2xl border border-border/75 bg-card p-5 space-y-2">
                        <p className="editorial-mono text-[9.5px] text-muted-foreground">
                          Dosage Patterns
                        </p>
                        <div className="text-[13px] text-foreground/90 leading-relaxed prose prose-sm dark:prose-invert max-w-none">
                          <ReactMarkdown remarkPlugins={[remarkGfm]}>
                            {insights.dosagePatterns}
                          </ReactMarkdown>
                        </div>
                      </div>
                    )}
                    {insights.lifestyleAnalysis && (
                      <div className="rounded-2xl border border-border/75 bg-card p-5 space-y-2">
                        <p className="editorial-mono text-[9.5px] text-muted-foreground">
                          Lifestyle &amp; Symptoms
                        </p>
                        <div className="text-[13px] text-foreground/90 leading-relaxed prose prose-sm dark:prose-invert max-w-none">
                          <ReactMarkdown remarkPlugins={[remarkGfm]}>
                            {insights.lifestyleAnalysis}
                          </ReactMarkdown>
                        </div>
                      </div>
                    )}
                  </div>
                )}

                {/* 2-Column Split: Observed Patterns + Suggested Action Items */}
                {((insights.insights && insights.insights.length > 0) ||
                  (insights.actionItems && insights.actionItems.length > 0)) && (
                  <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 pt-1">
                    {insights.insights && insights.insights.length > 0 && (
                      <div className="space-y-2">
                        <p className="editorial-mono text-[9.5px] text-muted-foreground px-0.5 mb-2">
                          Observed Patterns
                        </p>
                        <div className="divide-y divide-border/75 border-t border-b border-border/75">
                          {insights.insights.map((pattern: string, idx: number) => (
                            <div key={idx} className="flex gap-3.5 items-start py-3.5">
                              <span className="editorial-mono text-[9.5px] w-6 h-6 rounded-full bg-primary/10 border border-primary/20 text-primary flex items-center justify-center shrink-0 mt-0.5">
                                {String(idx + 1).padStart(2, "0")}
                              </span>
                              <div className="text-[13px] text-foreground leading-relaxed prose prose-sm dark:prose-invert max-w-none">
                                <ReactMarkdown
                                  remarkPlugins={[remarkGfm]}
                                  components={{
                                    p: ({ children }) => <p className="m-0">{children}</p>,
                                    strong: ({ children }) => (
                                      <strong className="font-semibold text-foreground">{children}</strong>
                                    ),
                                  }}
                                >
                                  {pattern}
                                </ReactMarkdown>
                              </div>
                            </div>
                          ))}
                        </div>
                      </div>
                    )}

                    {insights.actionItems && insights.actionItems.length > 0 && (
                      <div className="space-y-2.5">
                        <p className="editorial-mono text-[9.5px] text-warning flex items-center gap-1.5 px-0.5 mb-2">
                          <Activity size={12} /> Suggested Action Items
                        </p>
                        {insights.actionItems.map((action: string, idx: number) => (
                          <div
                            key={idx}
                            className="group flex items-center justify-between gap-3 p-4 rounded-2xl bg-warning/[0.06] border border-warning/25 hover:border-warning/45 transition-colors"
                          >
                            <div className="text-[13px] font-medium text-foreground leading-snug prose prose-sm dark:prose-invert max-w-none">
                              <ReactMarkdown
                                remarkPlugins={[remarkGfm]}
                                components={{
                                  p: ({ children }) => <p className="m-0">{children}</p>,
                                  strong: ({ children }) => (
                                    <strong className="font-semibold text-foreground">{children}</strong>
                                  ),
                                }}
                              >
                                {action}
                              </ReactMarkdown>
                            </div>
                            <ArrowRight
                              size={15}
                              className="text-warning shrink-0 transition-transform duration-200 group-hover:translate-x-0.5"
                            />
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </div>
            ) : (
              <div className="py-14 text-center bg-secondary/25 rounded-2xl border border-dashed border-border p-6">
                <Info size={30} className="mx-auto mb-3 opacity-45 text-muted-foreground" />
                <p className="editorial-mono text-[9.5px] text-muted-foreground">
                  {loading
                    ? "Synthesizing Clinical Dossier..."
                    : scopedDoseLogs.length > 0 || scopedMedicines.length > 0
                      ? "Tap below to generate your physician briefing"
                      : "No Medication or Dose Data Available Yet"}
                </p>
                {!loading && (scopedDoseLogs.length > 0 || scopedMedicines.length > 0) && (
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => fetchInsights(true)}
                    className="mt-4 text-xs font-semibold rounded-full gap-2 border-border active:scale-95 transition-transform"
                  >
                    <Sparkles size={13} className="text-primary" />
                    Generate Clinical Briefing
                  </Button>
                )}
              </div>
            )}
          </motion.section>
        </motion.div>
      </div>

      {/* -------------------- PREVIEW DIALOG -------------------- */}
      <Dialog open={showPreview} onOpenChange={setShowPreview}>
        <DialogContent className="max-w-[96vw] sm:max-w-5xl w-full h-[92dvh] max-h-[94dvh] p-0 overflow-hidden flex flex-col gap-0 rounded-[24px] border border-border/80 bg-[#ECEAE4] dark:bg-[#0D1117] shadow-2xl">
          <DialogHeader className="px-4 sm:px-6 py-3.5 border-b border-black/[0.08] dark:border-white/[0.08] bg-white/85 dark:bg-[#0B1220]/85 backdrop-blur-xl flex-row items-center justify-between space-y-0 shrink-0">
            <div className="min-w-0 mr-3">
              <p className="font-mono text-[9.5px] uppercase tracking-[0.2em] text-muted-foreground leading-none">
                01 / Dossier Preview
              </p>
              <DialogTitle className="font-mono text-[11px] font-medium tracking-[0.12em] text-foreground truncate mt-1.5 uppercase">
                {dossierRefCode} · A4 · 2 Pages
              </DialogTitle>
            </div>
            <div className="flex items-center gap-2 pr-8 shrink-0">
              <button
                type="button"
                onClick={handleDownloadPDF}
                disabled={downloading}
                className="inline-flex items-center gap-1.5 h-9 px-4 rounded-full bg-[#0B1220] text-white dark:bg-white dark:text-[#0B1220] text-[12px] font-medium tracking-[-0.01em] hover:opacity-90 active:scale-[0.97] transition-[opacity,transform] disabled:opacity-60"
              >
                {downloading ? (
                  <Loader2 size={14} className="animate-spin" />
                ) : (
                  <Download size={14} />
                )}
                <span className="hidden sm:inline">Download PDF</span>
              </button>
              <Button
                variant="outline"
                size="sm"
                onClick={handleShare}
                className="h-9 px-3.5 gap-1.5 rounded-full bg-white/70 dark:bg-white/[0.06] border-black/10 dark:border-white/15 backdrop-blur-md active:scale-[0.97] transition-transform"
              >
                <Share2 size={14} />
                <span className="hidden sm:inline text-[12px] font-medium">Share</span>
              </Button>
              <Button
                variant="outline"
                size="sm"
                onClick={handlePrint}
                className="h-9 px-3.5 gap-1.5 rounded-full bg-white/70 dark:bg-white/[0.06] border-black/10 dark:border-white/15 backdrop-blur-md hidden sm:flex active:scale-[0.97] transition-transform"
              >
                <Printer size={14} />
                <span className="text-[12px] font-medium">Print</span>
              </Button>
            </div>
          </DialogHeader>
          <ScrollArea className="flex-1 bg-[#ECEAE4] dark:bg-[#0D1117]">
            <div
              ref={previewContainerRef}
              className="w-full py-6 sm:py-8 px-4 flex justify-center overflow-x-hidden"
            >
              <motion.div
                initial={{ opacity: 0, y: 16, scale: 0.985 }}
                animate={{ opacity: 1, y: 0, scale: 1 }}
                transition={{ duration: 0.45, ease: [0.22, 1, 0.36, 1] }}
                style={{
                  width: `${Math.round(800 * previewScale)}px`,
                  height: `${Math.round(previewContentHeight * previewScale)}px`,
                  position: "relative",
                }}
              >
                <div
                  ref={previewContentRef}
                  style={{
                    width: "800px",
                    transform: `scale(${previewScale})`,
                    transformOrigin: "top left",
                  }}
                >
                  <MedicalReportContent
                    patientName={patientName}
                    patientGender={patientGender}
                    patientAge={patientAge}
                    adherenceScore={adherenceScore}
                    doseLogs={scopedDoseLogs}
                    medicines={medicinesLast7Days}
                    insights={insights}
                    wellnessLogs={scopedWellnessLogs}
                    periodDays={periodDays}
                    vitalsSummary={vitalsSummary}
                  />
                </div>
              </motion.div>
            </div>
          </ScrollArea>
        </DialogContent>
      </Dialog>

      {/* -------------------- HIDDEN DOWNLOAD/PRINT TEMPLATE -------------------- */}
      {/* Off-screen container for PDF generation, with natural layout dimensions captured in a single fast pass */}
      <div
        className="fixed -left-[9999px] top-0 w-[800px] pointer-events-none bg-white opacity-0"
        id="medical-report-content-download"
        aria-hidden="true"
      >
        <MedicalReportContent
          patientName={patientName}
          patientGender={patientGender}
          patientAge={patientAge}
          adherenceScore={adherenceScore}
          doseLogs={scopedDoseLogs}
          medicines={medicinesLast7Days}
          insights={insights}
          wellnessLogs={scopedWellnessLogs}
          periodDays={periodDays}
          vitalsSummary={vitalsSummary}
        />
      </div>
    </div>
  );
}
