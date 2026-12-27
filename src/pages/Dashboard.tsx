import { useNavigate } from "react-router-dom";
import { motion } from "framer-motion";
import {
  Camera,
  Plus,
  History,
  Pill,
  Bell,
  AlertTriangle,
  Package2,
  Users,
  User,
  Plane,
  Heart,
  FileText,
  Sparkles,
  Sun,
  Moon,
  Cloud,
  Sunrise,
  ShieldAlert,
  ArrowRight,
  Info,
  Calendar,
} from "@/lib/icons";
import { useApp } from "@/contexts/AppContext";
import { usePatientScope } from "@/hooks/usePatientScope";
import { useTranslation } from "react-i18next";
import { useEffect, useState, useMemo } from "react";
import { toast } from "sonner";
import AchievementOverlay from "@/components/AchievementOverlay";
import { DashboardBanner } from "@/components/DashboardBanner";
import {
  computeHolidayRefillAdvisory,
  dismissSpecialDayToday,
  getSpecialDayPrefs,
  isSpecialDayDismissedToday,
  resolveSpecialDayForDate,
} from "@/services/specialDaysService";
import { FeatureSlideshow } from "@/components/FeatureSlideshow";
import { calculateRefillStatus, RefillStatus } from "@/services/refillService";
import { calculateNextDose } from "@/services/reminderService";
import { getAdherencePrefs } from "@/lib/adherencePrefs";
import { StatusHero } from "@/components/StatusHero";
import { calculateVitalitySummary } from "@/lib/vitalityUtils";
import { DailyTimeline } from "@/components/dashboard/DailyTimeline";
import { HealthWidgets } from "@/components/dashboard/HealthWidgets";
import { FamilyStatusDots } from "@/components/dashboard/FamilyStatusDots";
import { AIInsightCard } from "@/components/dashboard/AIInsightCard";
import {
  EDITORIAL_EASE,
  EditorialEyebrow,
  EditorialSectionHeader,
} from "@/components/editorial/EditorialPrimitives";

const formatCompactNumber = (num: number): string => {
  if (num >= 1000000) {
    return (num / 1000000).toFixed(1).replace(/\.0$/, "") + "M";
  }
  if (num >= 1000) {
    return (num / 1000).toFixed(1).replace(/\.0$/, "") + "K";
  }
  return num.toString();
};

const container = {
  hidden: {},
  show: { transition: { staggerChildren: 0.04 } },
};
const item = {
  hidden: { opacity: 0, y: 12 },
  show: { opacity: 1, y: 0, transition: { duration: 0.45, ease: EDITORIAL_EASE } },
};

export default function Dashboard() {
  const navigate = useNavigate();
  const {
    userProfile,
    isProfessionalMode,
    patients,
    selectedPatientId,
    logDose,
    deleteDoseLog,
    setSelectedPatientId,
    addWellnessLog,
  } = useApp();
  const { t } = useTranslation();
  const [showAchievement, setShowAchievement] = useState(false);
  const [specialDayDismissed, setSpecialDayDismissed] = useState(() => isSpecialDayDismissedToday());

  const {
    scopedMedicines,
    scopedReminders,
    scopedDoseLogs,
    scopedWellnessLogs,
  } = usePatientScope();

  const refillStatuses = useMemo(() => {
    return scopedMedicines
      .map((m) => calculateRefillStatus(m, scopedReminders))
      .filter((s): s is RefillStatus => s !== null && (s.isLow || s.isWarning));
  }, [scopedMedicines, scopedReminders]);

  const nextDose = useMemo(() => {
    return calculateNextDose(scopedReminders, scopedDoseLogs);
  }, [scopedReminders, scopedDoseLogs]);

  const totalPillsCount = useMemo(() => {
    return scopedMedicines
      .filter((m) => m.currentQuantity !== undefined)
      .reduce((sum, m) => sum + (m.currentQuantity ?? 0), 0);
  }, [scopedMedicines]);

  const greetingInfo = useMemo(() => {
    const hour = new Date().getHours();
    if (hour < 5)
      return { text: "Good late night", icon: Moon };
    if (hour < 12)
      return { text: t("dashboard.good_morning", "Good morning"), icon: Sunrise };
    if (hour < 17)
      return { text: t("dashboard.good_afternoon", "Good afternoon"), icon: Sun };
    if (hour < 21)
      return { text: t("dashboard.good_evening", "Good evening"), icon: Cloud };
    return { text: "Good night", icon: Moon };
  }, [t]);

  const formattedToday = useMemo(
    () =>
      new Date().toLocaleDateString(undefined, {
        weekday: "short",
        month: "short",
        day: "numeric",
      }),
    []
  );

  const specialDayPrefs = useMemo(() => getSpecialDayPrefs(), []);

  const todaySpecialDay = useMemo(() => {
    if (!specialDayPrefs.greetingsEnabled) return null;
    return resolveSpecialDayForDate({
      date: new Date(),
      userName: userProfile?.name,
      userDateOfBirth: userProfile?.dateOfBirth,
      patients,
      conditions: userProfile?.conditions,
      medicineNames: scopedMedicines.map((m) => `${m.name} ${m.genericName || ""}`),
      region: specialDayPrefs.region,
      customEvents: specialDayPrefs.customEvents,
    });
  }, [specialDayPrefs, userProfile, patients, scopedMedicines]);

  const holidayRefillAdvisory = useMemo(() => {
    if (!specialDayPrefs.greetingsEnabled) return null;
    return computeHolidayRefillAdvisory(scopedMedicines, scopedReminders, {
      region: specialDayPrefs.region,
      customEvents: specialDayPrefs.customEvents,
    });
  }, [specialDayPrefs, scopedMedicines, scopedReminders]);

  const activeBannerSpecialDay = specialDayDismissed ? null : todaySpecialDay;

  const quickActions = [
    { icon: Camera, label: t("dashboard.quick_scan"), to: "/scan" },
    {
      icon: Users,
      label: isProfessionalMode ? "Patient Hub" : "Family Hub",
      to: "/family",
    },
    { icon: Heart, label: "Wellness", to: "/wellness" },
    { icon: Plane, label: "Travel", to: "/travel" },
    { icon: ShieldAlert, label: "Safety Check", to: "/interactions" },
    { icon: Bell, label: "Reminders", to: "/reminders" },
    { icon: History, label: "History", to: "/history" },
    { icon: FileText, label: "Reports", to: "/report" },
    { icon: Package2, label: t("nav.medvault", "Med Vault"), to: "/medvault" },
    { icon: Pill, label: t("nav.medications", "Medications"), to: "/medications" },
  ];

  const todayReminders = useMemo(() => {
    const todayNum = new Date().getDay();
    const todayStr = new Date().toDateString();

    return scopedReminders.filter((r) => {
      if (!r.enabled) return false;

      if (r.repeatSchedule === "once") {
        const previousDayLog = scopedDoseLogs.some(
          (l) =>
            l.reminderId === r.id &&
            ["taken", "skipped", "missed"].includes(l.action) &&
            new Date(l.actionTime).toDateString() !== todayStr &&
            new Date(l.actionTime).getTime() < new Date().getTime()
        );
        if (previousDayLog) {
          const hasTodayLog = scopedDoseLogs.some(
            (l) =>
              l.reminderId === r.id &&
              new Date(l.actionTime).toDateString() === todayStr
          );
          if (!hasTodayLog) return false;
        }
      }

      if (r.repeatSchedule === "custom" && r.repeatDays && r.repeatDays.length > 0) {
        if (!r.repeatDays.includes(todayNum)) return false;
      }

      if (r.repeatSchedule === "weekly") {
        if (r.repeatDays && r.repeatDays.length > 0) {
          if (!r.repeatDays.includes(todayNum)) return false;
        } else {
          const createdDate = r.createdAt ? new Date(r.createdAt) : new Date();
          const createdDay = isNaN(createdDate.getTime())
            ? todayNum
            : createdDate.getDay();
          if (createdDay !== todayNum) return false;
        }
      }

      return true;
    });
  }, [scopedReminders, scopedDoseLogs]);

  const expectedDosesToday = useMemo(() => {
    return todayReminders.reduce(
      (sum, r) => sum + ((r?.time || "").split(",").filter(Boolean).length || 1),
      0
    );
  }, [todayReminders]);

  const takenToday = scopedDoseLogs.filter(
    (l) =>
      l.action === "taken" &&
      new Date(l.actionTime).toDateString() === new Date().toDateString()
  ).length;

  const adherencePercent = useMemo(() => {
    const chartData = calculateVitalitySummary(scopedDoseLogs, scopedWellnessLogs);
    return Math.round(chartData.reduce((acc, d) => acc + d.adherence, 0) / 7) || 0;
  }, [scopedDoseLogs, scopedWellnessLogs]);

  useEffect(() => {
    if (expectedDosesToday > 0 && takenToday >= expectedDosesToday) {
      const today = new Date().toDateString();
      const lastCelebrated = localStorage.getItem("last_celebration_date");

      if (lastCelebrated !== today) {
        setShowAchievement(true);
        localStorage.setItem("last_celebration_date", today);
      }
    }
  }, [takenToday, expectedDosesToday]);

  const handleAction = async (
    reminder: any,
    action: "taken" | "skipped",
    scheduledTime: string
  ) => {
    try {
      await logDose({
        reminderId: reminder.id,
        medicineName: reminder.medicineName,
        dose: reminder.dose,
        scheduledTime,
        action,
      });
      toast.success(action === "taken" ? "Dose logged!" : "Dose skipped.");
    } catch {
      toast.error("Failed to log dose");
    }
  };

  const firstName =
    userProfile?.name?.split(" ")[0] || t("dashboard.greeting_there");

  return (
    <div className="pt-2 sm:pt-4">
      <AchievementOverlay
        open={showAchievement}
        onClose={() => setShowAchievement(false)}
        title="Perfect Day!"
        subtitle="You've taken all your scheduled medications for today. Keep up the great work!"
        emoji="🏆"
      />

      {/* 1. Editorial Greeting Header */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.55, ease: EDITORIAL_EASE }}
        className="mb-7"
      >
        <div className="flex items-end justify-between gap-4 mb-4">
          <div className="min-w-0">
            <EditorialEyebrow
              label={
                todaySpecialDay
                  ? `${todaySpecialDay.emoji} ${todaySpecialDay.shortGreeting} · ${formattedToday}`
                  : `${greetingInfo.text} · ${formattedToday}`
              }
              dotColor={todaySpecialDay ? "bg-amber-500" : "bg-primary"}
              className="mb-2"
            />
            <h1 className="editorial-display text-[34px] sm:text-[44px] font-medium text-foreground leading-[0.98] tracking-[-0.038em] truncate">
              Hi,{" "}
              <em className="editorial-serif text-[1.09em] text-muted-foreground font-normal">
                {firstName}.
              </em>
            </h1>
          </div>

          {selectedPatientId ? (
            <button
              type="button"
              onClick={() => setSelectedPatientId(null)}
              className="inline-flex items-center gap-2 min-h-[38px] px-4 rounded-full border border-border bg-card hover:bg-secondary text-[12.5px] font-medium text-foreground active:scale-95 transition-all focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring shrink-0"
            >
              <User size={14} className="text-primary" aria-hidden="true" />
              <span>Switch Profile</span>
            </button>
          ) : (
            <div className="w-11 h-11 rounded-full bg-primary/10 border border-primary/20 flex items-center justify-center text-primary font-semibold text-[15px] shrink-0">
              {userProfile?.name?.charAt(0)?.toUpperCase() || "U"}
            </div>
          )}
        </div>

        {(isProfessionalMode || patients.length > 0) && (
          <FamilyStatusDots
            patients={patients}
            selectedId={selectedPatientId}
            onSelect={setSelectedPatientId}
          />
        )}
      </motion.div>

      {/* 2. Signature Obsidian Status Hero */}
      <StatusHero
        nextDose={nextDose}
        takenToday={takenToday}
        totalToday={expectedDosesToday}
        onNextDoseClick={() => navigate("/reminders")}
        onProgressClick={() => navigate("/history")}
      />

      {/* 3. AI Health Insight Card */}
      <AIInsightCard adherencePercent={adherencePercent} />

      {/* Pre-Holiday Refill & Pharmacy Closure Advisory */}
      {holidayRefillAdvisory && (
        <div className="mb-6 editorial-card border-amber-500/40 bg-amber-50/60 dark:bg-amber-950/20 p-4 sm:p-5 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3.5 min-w-0">
            <div className="w-10 h-10 rounded-xl bg-amber-500/15 border border-amber-500/30 flex items-center justify-center text-amber-600 dark:text-amber-400 shrink-0">
              <Calendar size={17} />
            </div>
            <div className="min-w-0">
              <p className="editorial-mono text-[10px] uppercase tracking-wider text-amber-700 dark:text-amber-400">
                {holidayRefillAdvisory.holidayEmoji} {holidayRefillAdvisory.holidayTitle} in {holidayRefillAdvisory.daysUntilHoliday}d
              </p>
              <p className="text-[13px] text-foreground truncate">
                Refill before holiday closures:{" "}
                {holidayRefillAdvisory.affectedMedicines.slice(0, 2).join(", ")}
                {holidayRefillAdvisory.affectedMedicines.length > 2
                  ? ` +${holidayRefillAdvisory.affectedMedicines.length - 2}`
                  : ""}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate("/medvault")}
            className="min-h-[36px] px-4 rounded-full bg-amber-600 hover:bg-amber-700 text-white text-[12px] font-medium active:scale-95 transition-all shrink-0"
          >
            Refill
          </button>
        </div>
      )}

      {/* 4. Critical Stock & Refill Alerts */}
      {refillStatuses.length > 0 && (
        <div className="mb-8 space-y-3">
          <EditorialSectionHeader
            index="02"
            label="Attention Required"
            title="Refill"
            accent="alerts"
          />
          {refillStatuses.map((status) => (
            <div
              key={status.medicineId}
              className="editorial-card border-amber-500/35 p-4 sm:p-5 flex items-center justify-between gap-4"
            >
              <div className="flex items-center gap-3.5 min-w-0">
                <div className="w-10 h-10 rounded-xl bg-amber-500/10 border border-amber-500/25 flex items-center justify-center text-amber-600 dark:text-amber-400 shrink-0">
                  <AlertTriangle size={17} />
                </div>
                <div className="min-w-0">
                  <p className="text-[15px] font-medium text-foreground truncate">
                    {status.medicineName}
                  </p>
                  <p className="text-[12.5px] text-muted-foreground editorial-tabular">
                    {status.currentQuantity === 0
                      ? "Out of stock"
                      : status.daysRemaining !== null
                        ? `~${status.daysRemaining} day${status.daysRemaining !== 1 ? "s" : ""} remaining · ${status.currentQuantity} units`
                        : `Low stock · ${status.currentQuantity} units`}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => navigate("/medvault")}
                className="min-h-[36px] px-4 rounded-full bg-amber-600 hover:bg-amber-700 text-white text-[12px] font-medium active:scale-95 transition-all shrink-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                Refill
              </button>
            </div>
          ))}
        </div>
      )}

      {/* 5. Daily Timeline */}
      <DailyTimeline
        reminders={todayReminders}
        doseLogs={scopedDoseLogs}
        onAction={handleAction}
        onSnooze={async (rem, scheduledTime) => {
          const mins = rem.snoozeMinutes ?? getAdherencePrefs().defaultSnoozeMinutes;
          const snoozeUntil = new Date(Date.now() + mins * 60_000).toISOString();
          await logDose({
            reminderId: rem.id,
            medicineName: rem.medicineName,
            dose: rem.dose,
            scheduledTime,
            action: "snoozed",
            isSnoozed: true,
            snoozeUntil,
            patientId: rem.patientId ?? null,
          });
          toast.info(`Snoozed ${rem.medicineName} for ${mins}m`);
        }}
        onUndo={async (logId) => {
          await deleteDoseLog(logId);
          toast.info("Dose entry undone");
        }}
        onTakeLate={async (rem, missedLogId, scheduledTime) => {
          await deleteDoseLog(missedLogId);
          await logDose({
            reminderId: rem.id,
            medicineName: rem.medicineName,
            dose: rem.dose,
            scheduledTime,
            action: "taken",
            patientId: rem.patientId ?? null,
          });
          toast.success(`Logged ${rem.medicineName} as taken late`);
        }}
      />

      {/* 6. Health Widgets (Mood / Energy) */}
      <HealthWidgets
        wellnessLogs={scopedWellnessLogs}
        onAddLog={(type, data) =>
          addWellnessLog({ type, data, patientId: selectedPatientId })
        }
      />

      {/* 7. Color-Tinted Editorial Bento Grid */}
      <div className="mb-10">
        <EditorialSectionHeader
          index="03"
          label="Clinical Suite"
          title="Tools &"
          accent="services"
        />

        <motion.div
          variants={container}
          initial="hidden"
          animate="show"
          className="grid grid-cols-2 sm:grid-cols-4 gap-3.5"
        >
          {/* Spotlight Tile: Optical Quick Scan (Luminous Clinical Sapphire) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate(quickActions[0].to)}
            className="col-span-2 editorial-panel-dark rounded-[24px] p-5 sm:p-6 min-h-[188px] sm:min-h-[204px] flex flex-col justify-between items-start text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="editorial-grain" aria-hidden="true" />
            <div className="absolute left-0 right-0 h-px bg-gradient-to-r from-transparent via-sky-300/80 to-transparent animate-bento-scanner pointer-events-none" />

            <div className="flex items-center justify-between w-full relative z-10">
              <div className="editorial-glass-dark w-10 h-10 rounded-full flex items-center justify-center text-white group-hover:scale-105 transition-transform">
                <Camera size={18} />
              </div>
              <span className="editorial-glass-dark rounded-full px-3 py-1 editorial-mono text-[9.5px] text-sky-100 flex items-center gap-1.5">
                <Sparkles size={10} className="text-sky-300" />
                Optical AI
              </span>
            </div>

            <div className="relative z-10 pt-5 w-full flex items-end justify-between gap-3">
              <div>
                <p className="editorial-mono text-[9.5px] text-sky-200/75 mb-1">
                  01 / Recognition
                </p>
                <h3 className="editorial-display text-[24px] sm:text-[26px] font-medium text-white leading-tight">
                  Quick{" "}
                  <em className="editorial-serif text-[1.08em] text-sky-200/90 font-normal">
                    Scan
                  </em>
                </h3>
                <p className="text-[13px] text-white/75 mt-1 leading-snug max-w-[16rem]">
                  Identify loose pills, blister strips, and prescriptions instantly
                </p>
              </div>
              <span className="w-8 h-8 rounded-full bg-white text-primary inline-flex items-center justify-center shrink-0 transition-transform duration-300 group-hover:-rotate-45 shadow-sm">
                <ArrowRight size={14} />
              </span>
            </div>
          </motion.button>

          {/* Metric Tile: Adherence (Botanical Emerald Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate("/history")}
            className="col-span-1 editorial-bento bg-gradient-to-br from-emerald-50/90 via-card to-emerald-50/35 dark:from-emerald-950/45 dark:via-card dark:to-emerald-950/20 border-emerald-500/25 hover:border-emerald-500/45 p-5 min-h-[148px] flex flex-col justify-between text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="flex items-center justify-between w-full">
              <div className="w-9 h-9 rounded-xl bg-emerald-500/15 border border-emerald-500/25 flex items-center justify-center text-emerald-600 dark:text-emerald-400">
                <History size={16} aria-hidden="true" />
              </div>
              <svg
                width="30"
                height="30"
                viewBox="0 0 36 36"
                className="-rotate-90 shrink-0"
                aria-hidden="true"
              >
                <circle
                  cx="18"
                  cy="18"
                  r="14"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2.5"
                  className="text-emerald-500/20"
                />
                <circle
                  cx="18"
                  cy="18"
                  r="14"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2.5"
                  strokeDasharray="88"
                  strokeDashoffset={
                    88 - (88 * Math.min(Math.max(adherencePercent, 0), 100)) / 100
                  }
                  strokeLinecap="round"
                  className="text-emerald-500 transition-all duration-700"
                />
              </svg>
            </div>
            <div className="pt-3">
              <p className="editorial-tabular text-[26px] font-light leading-none tracking-[-0.03em] text-emerald-700 dark:text-emerald-300">
                {adherencePercent}
                <span className="text-[13px] font-normal text-emerald-600/70 dark:text-emerald-400/70 ml-0.5">%</span>
              </p>
              <p className="editorial-mono text-[9.5px] text-emerald-700/75 dark:text-emerald-300/75 mt-2">
                Adherence
              </p>
            </div>
          </motion.button>

          {/* Metric Tile: Med Vault (Apothecary Teal Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate("/medvault")}
            className="col-span-1 editorial-bento bg-gradient-to-br from-teal-50/90 via-card to-cyan-50/35 dark:from-teal-950/45 dark:via-card dark:to-cyan-950/20 border-teal-500/25 hover:border-teal-500/45 p-5 min-h-[148px] flex flex-col justify-between text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="flex items-center justify-between w-full">
              <div className="w-9 h-9 rounded-xl bg-teal-500/15 border border-teal-500/25 flex items-center justify-center text-teal-600 dark:text-teal-400">
                <Package2 size={16} />
              </div>
              <span className="editorial-mono text-[9px] px-2 py-0.5 rounded-full bg-teal-500/10 text-teal-700 dark:text-teal-300 border border-teal-500/20">
                NDA
              </span>
            </div>
            <div className="pt-3">
              <p className="editorial-tabular text-[26px] font-light leading-none tracking-[-0.03em] text-teal-700 dark:text-teal-300">
                {formatCompactNumber(totalPillsCount)}
                <span className="text-[12px] font-normal text-teal-600/70 dark:text-teal-400/70 ml-1">
                  units
                </span>
              </p>
              <p className="editorial-mono text-[9.5px] text-teal-700/75 dark:text-teal-300/75 mt-2">
                Med Vault
              </p>
            </div>
          </motion.button>

          {/* Wide Tile: Family Hub (Sky Cobalt Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate(quickActions[1].to)}
            className="col-span-2 editorial-bento bg-gradient-to-br from-sky-50/90 via-card to-blue-50/40 dark:from-sky-950/40 dark:via-card dark:to-blue-950/20 border-sky-500/25 hover:border-sky-500/45 p-5 min-h-[92px] flex items-center gap-4 text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="w-10 h-10 rounded-xl bg-sky-500/15 border border-sky-500/25 flex items-center justify-center text-sky-600 dark:text-sky-400 shrink-0">
              <Users size={17} />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-[15px] font-medium leading-tight text-foreground truncate">
                {quickActions[1].label}
              </p>
              <p className="text-[12.5px] text-muted-foreground mt-0.5 flex items-center gap-1.5">
                <span className="w-1.5 h-1.5 rounded-full bg-emerald-500" />
                Circle of Care
              </p>
            </div>
            <div className="flex -space-x-2 shrink-0">
              {patients.slice(0, 3).map((p, idx) => (
                <div
                  key={p.id || idx}
                  className="w-7 h-7 rounded-full border-2 border-card bg-sky-600 text-white text-[11px] font-medium flex items-center justify-center uppercase"
                >
                  {p.name.charAt(0)}
                </div>
              ))}
              {patients.length === 0 && (
                <div className="w-7 h-7 rounded-full border border-dashed border-sky-500/40 bg-sky-500/10 text-sky-600 dark:text-sky-400 flex items-center justify-center">
                  <Plus size={12} />
                </div>
              )}
            </div>
          </motion.button>

          {/* Tile: Reminders (Royal Indigo Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate("/reminders")}
            className="col-span-1 editorial-bento bg-gradient-to-br from-indigo-50/90 via-card to-indigo-50/35 dark:from-indigo-950/45 dark:via-card dark:to-indigo-950/20 border-indigo-500/25 hover:border-indigo-500/45 p-5 min-h-[138px] flex flex-col justify-between text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="flex items-center justify-between w-full">
              <div className="w-9 h-9 rounded-xl bg-indigo-500/15 border border-indigo-500/25 flex items-center justify-center text-indigo-600 dark:text-indigo-400">
                <Bell size={16} />
              </div>
              <span className="editorial-mono editorial-tabular text-[10px] px-2 py-0.5 rounded-full bg-indigo-500/10 text-indigo-700 dark:text-indigo-300 border border-indigo-500/20">
                {takenToday}/{expectedDosesToday}
              </span>
            </div>
            <div className="pt-3">
              <p className="text-[15px] font-medium text-foreground leading-tight">
                Reminders
              </p>
              <p className="text-[12px] text-muted-foreground mt-1">
                {expectedDosesToday - takenToday <= 0
                  ? "All complete"
                  : `${expectedDosesToday - takenToday} remaining`}
              </p>
            </div>
          </motion.button>

          {/* Tile: Wellness (Warm Rose Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate(quickActions[2].to)}
            className="col-span-1 editorial-bento bg-gradient-to-br from-rose-50/90 via-card to-pink-50/35 dark:from-rose-950/40 dark:via-card dark:to-pink-950/20 border-rose-500/25 hover:border-rose-500/45 p-5 min-h-[138px] flex flex-col justify-between text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="flex items-center justify-between w-full">
              <div className="w-9 h-9 rounded-xl bg-rose-500/15 border border-rose-500/25 flex items-center justify-center text-rose-600 dark:text-rose-400">
                <Heart size={16} />
              </div>
              <span className="w-2 h-2 rounded-full bg-rose-500" />
            </div>
            <div className="pt-3">
              <p className="text-[15px] font-medium text-foreground leading-tight">
                Wellness
              </p>
              <p className="text-[12px] text-muted-foreground mt-1">
                Mood &amp; Nutrition
              </p>
            </div>
          </motion.button>

          {/* Tile: Medications Cabinet (Clinical Blue Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate("/medications")}
            className="col-span-1 editorial-bento bg-gradient-to-br from-blue-50/90 via-card to-sky-50/35 dark:from-blue-950/45 dark:via-card dark:to-sky-950/20 border-blue-500/25 hover:border-blue-500/45 p-5 min-h-[138px] flex flex-col justify-between text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="flex items-center justify-between w-full">
              <div className="w-9 h-9 rounded-xl bg-blue-500/15 border border-blue-500/25 flex items-center justify-center text-blue-600 dark:text-blue-400">
                <Pill size={16} />
              </div>
              <span className="editorial-mono editorial-tabular text-[10px] px-2 py-0.5 rounded-full bg-blue-500/10 text-blue-700 dark:text-blue-300 border border-blue-500/20">
                {scopedMedicines.length}
              </span>
            </div>
            <div className="pt-3">
              <p className="text-[15px] font-medium text-foreground leading-tight">
                Medications
              </p>
              <p className="text-[12px] text-muted-foreground mt-1">
                Active Cabinet
              </p>
            </div>
          </motion.button>

          {/* Tile: Travel (Violet Periwinkle Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate(quickActions[3].to)}
            className="col-span-1 editorial-bento bg-gradient-to-br from-violet-50/90 via-card to-indigo-50/35 dark:from-violet-950/40 dark:via-card dark:to-indigo-950/20 border-violet-500/25 hover:border-violet-500/45 p-5 min-h-[138px] flex flex-col justify-between text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="w-9 h-9 rounded-xl bg-violet-500/15 border border-violet-500/25 flex items-center justify-center text-violet-600 dark:text-violet-400">
              <Plane size={16} />
            </div>
            <div className="pt-3">
              <p className="text-[15px] font-medium text-foreground leading-tight">
                Travel
              </p>
              <p className="text-[12px] text-muted-foreground mt-1">
                Timezone Shield
              </p>
            </div>
          </motion.button>

          {/* Wide Tile: Safety Check (Warm Amber Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate(quickActions[4].to)}
            className="col-span-2 editorial-bento bg-gradient-to-br from-amber-50/90 via-card to-orange-50/35 dark:from-amber-950/40 dark:via-card dark:to-orange-950/20 border-amber-500/30 hover:border-amber-500/50 p-5 min-h-[92px] flex items-center gap-4 text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="w-10 h-10 rounded-xl bg-amber-500/15 border border-amber-500/30 flex items-center justify-center text-amber-600 dark:text-amber-400 shrink-0">
              <ShieldAlert size={17} />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-[15px] font-medium leading-tight text-foreground">
                Safety Check
              </p>
              <p className="text-[12.5px] text-muted-foreground mt-0.5">
                Rx Interactions &amp; Local Diet Matrix
              </p>
            </div>
            <span className="editorial-mono text-[10px] px-3 py-1.5 rounded-full border border-amber-500/30 bg-amber-500/15 text-amber-700 dark:text-amber-300 shrink-0 group-hover:bg-amber-500/25 transition-colors">
              Review
            </span>
          </motion.button>

          {/* Full-Span Tile: Medical Reports (Clinical Sapphire-Teal Tint) */}
          <motion.button
            type="button"
            variants={item}
            whileTap={{ scale: 0.985 }}
            onClick={() => navigate(quickActions[7].to)}
            className="col-span-2 sm:col-span-4 editorial-bento bg-gradient-to-r from-blue-50/90 via-card to-teal-50/60 dark:from-blue-950/40 dark:via-card dark:to-teal-950/25 border-primary/25 hover:border-primary/45 p-5 sm:p-6 min-h-[92px] flex items-center gap-4 text-left group focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
          >
            <div className="w-10 h-10 rounded-xl bg-primary/15 border border-primary/25 flex items-center justify-center text-primary shrink-0">
              <FileText size={17} />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-[15px] font-medium leading-tight text-foreground">
                Medical Reports
              </p>
              <p className="text-[12.5px] text-muted-foreground mt-0.5">
                Doctor-Ready Clinical PDF Export &amp; 7-Day Adherence Analytics
              </p>
            </div>
            <div className="hidden sm:block shrink-0 w-24 h-7 opacity-85 group-hover:opacity-100 transition-opacity">
              <svg className="w-full h-full" viewBox="0 0 70 22" fill="none" aria-hidden="true">
                <path
                  d="M2 18 C 12 18, 16 7, 26 12 C 36 17, 42 3, 52 8 C 60 12, 64 5, 68 4"
                  stroke="currentColor"
                  strokeWidth="1.75"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  className="text-primary"
                />
                <circle cx="68" cy="4" r="2.2" fill="currentColor" className="text-primary" />
              </svg>
            </div>
            <span className="editorial-mono text-[10px] px-3.5 py-1.5 rounded-full bg-primary text-primary-foreground shadow-sm shadow-primary/20 shrink-0">
              Export
            </span>
          </motion.button>
        </motion.div>
      </div>

      {/* 8. Wellness Pulse */}
      <DashboardBanner
        specialDay={activeBannerSpecialDay}
        onDismissSpecialDay={() => {
          dismissSpecialDayToday();
          setSpecialDayDismissed(true);
        }}
      />

      {/* 9. Discover & Learn */}
      <div className="mb-8">
        <EditorialSectionHeader
          index="06"
          label="Clinical Notes"
          title="Discover &"
          accent="learn"
        />
        <FeatureSlideshow />
      </div>

      {/* 10. Clinical Disclaimer */}
      <div className="mt-4 rounded-[20px] border border-border/75 bg-secondary/45 p-5 mb-8">
        <div className="flex items-start gap-3 text-[12px] text-muted-foreground leading-relaxed">
          <Info size={15} className="text-foreground/60 shrink-0 mt-0.5" />
          <span>{t("dashboard.disclaimer")}</span>
        </div>
      </div>
    </div>
  );
}
