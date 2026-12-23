import React, { useState, useEffect, useMemo } from "react";
import { useNavigate } from "react-router-dom";
import { motion } from "framer-motion";
import { ArrowRight, X } from "@/lib/icons";
import { useApp } from "@/contexts/AppContext";
import { usePatientScope } from "@/hooks/usePatientScope";
import { subDays, isSameDay } from "date-fns";
import { toDate } from "@/lib/utils";
import { getNextWellnessPulseQuote } from "@/data/wellnessPulseQuotes";
import type { SpecialDayEvent, SpecialDayTone } from "@/services/specialDaysService";
import {
  EDITORIAL_EASE,
  EditorialEyebrow,
  EditorialMetricStrip,
} from "@/components/editorial/EditorialPrimitives";

interface DashboardBannerProps {
  specialDay?: SpecialDayEvent | null;
  onDismissSpecialDay?: () => void;
}

const TONE_CLASSES: Record<SpecialDayTone, { surface: string; dot: string; btn: string }> = {
  gold: {
    surface: "from-amber-50/90 via-card to-yellow-50/40 dark:from-amber-950/35 dark:via-card dark:to-yellow-950/20 border-amber-500/35 hover:border-amber-500/50",
    dot: "bg-amber-500",
    btn: "bg-amber-600 text-white hover:bg-amber-700 shadow-amber-500/20",
  },
  crimson: {
    surface: "from-rose-50/90 via-card to-red-50/40 dark:from-rose-950/35 dark:via-card dark:to-red-950/20 border-rose-500/35 hover:border-rose-500/50",
    dot: "bg-rose-500",
    btn: "bg-rose-600 text-white hover:bg-rose-700 shadow-rose-500/20",
  },
  sapphire: {
    surface: "from-sky-50/90 via-card to-indigo-50/40 dark:from-sky-950/35 dark:via-card dark:to-indigo-950/20 border-sky-500/35 hover:border-sky-500/50",
    dot: "bg-sky-500",
    btn: "bg-primary text-primary-foreground hover:bg-primary/90 shadow-primary/20",
  },
  emerald: {
    surface: "from-emerald-50/80 via-card to-teal-50/40 dark:from-emerald-950/35 dark:via-card dark:to-teal-950/20 border-emerald-500/25 hover:border-emerald-500/40",
    dot: "bg-emerald-500",
    btn: "bg-emerald-600 text-white hover:bg-emerald-700 shadow-emerald-500/20",
  },
  amber: {
    surface: "from-orange-50/85 via-card to-amber-50/40 dark:from-orange-950/35 dark:via-card dark:to-amber-950/20 border-orange-500/30 hover:border-orange-500/45",
    dot: "bg-orange-500",
    btn: "bg-amber-600 text-white hover:bg-amber-700 shadow-amber-500/20",
  },
};

export function DashboardBanner({ specialDay, onDismissSpecialDay }: DashboardBannerProps = {}) {
  const navigate = useNavigate();
  const { userProfile } = useApp();
  const { scopedDoseLogs } = usePatientScope();

  const firstName = userProfile?.name?.split(" ")[0];
  const [quote, setQuote] = useState<string>(() => getNextWellnessPulseQuote(firstName));

  useEffect(() => {
    setQuote(getNextWellnessPulseQuote(firstName));
  }, [firstName]);

  const adherencePercent = useMemo(() => {
    const days = Array.from({ length: 7 }).map((_, i) => subDays(new Date(), i));
    const dayScores = days.map((date) => {
      const dayLogs = scopedDoseLogs.filter((l) => isSameDay(toDate(l.actionTime), date));
      const taken = dayLogs.filter((l) => l.action === "taken").length;
      const total = dayLogs.length;
      return total > 0 ? (taken / total) * 100 : 100;
    });

    return Math.round(dayScores.reduce((acc, score) => acc + score, 0) / 7);
  }, [scopedDoseLogs]);

  const streak = useMemo(() => {
    if (scopedDoseLogs.length === 0) return 0;

    let currentStreak = 0;
    const oldestLogTimestamp = Math.min(
      ...scopedDoseLogs.map((l) => toDate(l.actionTime).getTime())
    );
    const oldestDate = new Date(oldestLogTimestamp);
    oldestDate.setHours(0, 0, 0, 0);

    for (let i = 0; i < 100; i++) {
      const date = subDays(new Date(), i);
      const comparisonDate = new Date(date);
      comparisonDate.setHours(0, 0, 0, 0);

      if (comparisonDate < oldestDate) break;

      const dayLogs = scopedDoseLogs.filter((l) =>
        isSameDay(toDate(l.scheduledTime || l.actionTime), date)
      );

      if (dayLogs.length === 0) {
        currentStreak++;
        continue;
      }

      const total = dayLogs.length;
      const taken = dayLogs.filter((l) => l.action === "taken").length;
      const failed = dayLogs.filter(
        (l) => l.action === "missed" || l.action === "skipped"
      ).length;

      if (failed > 0) break;

      if (taken === total) {
        currentStreak++;
      } else {
        if (i === 0) {
          currentStreak++;
        } else {
          break;
        }
      }
    }
    return currentStreak;
  }, [scopedDoseLogs]);

  const toneStyles = specialDay ? TONE_CLASSES[specialDay.tone] : TONE_CLASSES.emerald;

  const handleAction = () => {
    if (!specialDay) {
      navigate("/report");
      return;
    }
    switch (specialDay.action) {
      case "REFILL_CHECK":
        navigate("/medvault");
        break;
      case "INTERACTION_CHECK":
        navigate("/interactions");
        break;
      case "TRAVEL_CHECK":
        navigate("/travel");
        break;
      case "ANNUAL_CHECKIN":
        navigate("/settings");
        break;
      case "FAMILY_BIRTHDAY":
        navigate("/family");
        break;
      default:
        navigate("/report");
    }
  };

  return (
    <motion.section
      initial={{ opacity: 0, y: 12 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.55, ease: EDITORIAL_EASE }}
      className={`editorial-bento relative mb-8 p-6 sm:p-8 overflow-hidden bg-gradient-to-br ${toneStyles.surface}`}
    >
      <div className="relative z-10 flex flex-col md:flex-row md:items-end justify-between gap-7">
        <div className="space-y-5 max-w-xl w-full">
          <div className="flex items-center justify-between gap-3">
            <EditorialEyebrow
              index="05"
              label={specialDay ? `${specialDay.emoji} ${specialDay.title}` : "Wellness Pulse"}
              dotColor={toneStyles.dot}
            />
            {specialDay && onDismissSpecialDay && (
              <button
                type="button"
                onClick={onDismissSpecialDay}
                aria-label="Dismiss special day greeting"
                className="w-7 h-7 rounded-full border border-border/70 bg-card/80 flex items-center justify-center text-muted-foreground hover:text-foreground transition-colors"
              >
                <X size={13} />
              </button>
            )}
          </div>

          {specialDay ? (
            <div className="space-y-2">
              <h2 className="editorial-serif text-[26px] sm:text-[32px] leading-[1.12] text-foreground max-w-lg">
                {specialDay.shortGreeting}
              </h2>
              <p className="text-[14px] leading-relaxed text-muted-foreground max-w-lg">
                {specialDay.bannerMessage}
              </p>
              {specialDay.secondaryTag && (
                <p className="text-[12px] font-medium text-foreground/80">
                  Also today: {specialDay.secondaryTag}
                </p>
              )}
            </div>
          ) : (
            quote && (
              <h2 className="editorial-serif text-[26px] sm:text-[32px] leading-[1.12] text-foreground max-w-lg">
                &ldquo;{quote}&rdquo;
              </h2>
            )
          )}

          <div className="pt-2 border-t border-border/70">
            <EditorialMetricStrip
              items={[
                {
                  label: "7-Day Consistency",
                  value: adherencePercent,
                  unit: "%",
                  tone: "success",
                },
                {
                  label: "Success Streak",
                  value: streak,
                  unit: streak === 1 ? "day" : "days",
                  tone: "default",
                },
              ]}
            />
          </div>
        </div>

        <button
          type="button"
          onClick={handleAction}
          className={`btn-editorial-roll self-start md:self-end h-11 pl-5 pr-2 shadow-sm text-[13px] font-medium shrink-0 ${
            specialDay && specialDay.actionLabel ? toneStyles.btn : "bg-primary text-primary-foreground hover:bg-primary/90 shadow-primary/20"
          }`}
        >
          <span>{specialDay?.actionLabel || "Detailed Report"}</span>
          <span className="roll-chip w-7 h-7 bg-white text-foreground">
            <ArrowRight size={13} />
          </span>
        </button>
      </div>
    </motion.section>
  );
}
