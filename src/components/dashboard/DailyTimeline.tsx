import React, { useMemo } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { Pill, Check, Clock, AlertCircle, RefreshCw } from "@/lib/icons";
import { Reminder, DoseLog } from "@/contexts/AppContext";
import confetti from "canvas-confetti";
import { isSameDay, isTomorrow } from "date-fns";
import { toDate } from "@/lib/utils";
import { getMedicineTheme, iconMap } from "@/lib/medicineTheme";
import {
  todayAt,
  getCircularDiffMinutes,
  computeDailyTimelineSlots,
} from "@/lib/timelineSchedule";
import { NativeService } from "@/services/nativeService";

export {
  todayAt,
  getCircularDiffMinutes,
};

interface DailyTimelineProps {
  reminders: Reminder[];
  doseLogs: DoseLog[];
  /** scheduledTime is the full ISO datetime for the specific slot being actioned */
  onAction: (reminder: Reminder, action: "taken" | "skipped", scheduledTime: string) => void;
  onSnooze?: (reminder: Reminder, scheduledTime: string) => void;
  onUndo?: (logId: string) => void;
  onTakeLate?: (reminder: Reminder, missedLogId: string, scheduledTime: string) => void;
}

export function DailyTimeline({
  reminders,
  doseLogs,
  onAction,
  onSnooze,
  onUndo,
  onTakeLate,
}: DailyTimelineProps) {
  const handleActionWithConfetti = (
    e: React.MouseEvent,
    r: Reminder,
    action: "taken" | "skipped",
    scheduledISO: string
  ) => {
    if (action === "taken") {
      void NativeService.haptics.success();
      const rect = e.currentTarget.getBoundingClientRect();
      const x = (rect.left + rect.width / 2) / (window.innerWidth || 1);
      const y = (rect.top + rect.height / 2) / (window.innerHeight || 1);
      confetti({
        particleCount: 25,
        spread: 50,
        origin: { x, y },
        colors: ["#0066cc", "#34c759", "#ff9500"],
        zIndex: 150,
      });
    } else {
      void NativeService.haptics.tap();
    }
    onAction(r, action, scheduledISO);
  };

  const { slots, overallNextSlot, activeSlotPerReminder } = useMemo(() => {
    return computeDailyTimelineSlots(reminders, doseLogs);
  }, [reminders, doseLogs]);

  return (
    <div className="mb-8 overflow-hidden">
      <div className="flex items-center justify-between mb-3">
        <h2 className="section-title mb-0 flex items-center gap-2">
          <Clock size={13} className="text-primary" />
          Daily Schedule
        </h2>
        <span className="text-[12px] font-medium text-muted-foreground bg-secondary/60 px-2.5 py-0.5 rounded-full border border-border/40">
          {new Date().toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" })}
        </span>
      </div>

      {slots.length === 0 ? (
        <div className="w-full py-8 px-4 text-center bg-gradient-to-b from-card to-card/60 rounded-[22px] border border-border/70 shadow-xs flex flex-col items-center justify-center gap-2">
          <div className="w-10 h-10 rounded-2xl bg-primary/10 border border-primary/20 flex items-center justify-center text-primary">
            <Clock size={18} />
          </div>
          <p className="text-[14px] font-semibold text-foreground">No reminders scheduled for today</p>
          <p className="text-[12px] text-muted-foreground">All caught up! Check back when your next dose is due.</p>
        </div>
      ) : (
        <div className="flex gap-3 overflow-x-auto pb-3 pt-1 no-scrollbar snap-x overscroll-x-contain">
          {slots.map((entry, index) => {
            const { reminder: r, displayTime, scheduledISO, offsetMinutes, log, slotIndex, isActioned } = entry;
            const theme = getMedicineTheme({ name: r.medicineName, id: r.id, color: r.color });
            const IconComp = iconMap[r.icon || "pill"] || Pill;

            const isTaken = log?.action === "taken";
            const isSkipped = log?.action === "skipped";
            const isMissed = log?.action === "missed";
            const hasShift = offsetMinutes !== 0 && entry.slotIndex > -1;

            const isActionable = !isActioned && (activeSlotPerReminder.get(r.id) === entry || entry === overallNextSlot);
            const isUpcoming = !isActioned && !isActionable;
            const isNextDose = !isActioned && entry === overallNextSlot;
            const isOtherDay = !isSameDay(entry.scheduledDate, new Date());
            const dateBadgeLabel = isOtherDay
              ? isTomorrow(entry.scheduledDate)
                ? "Tomorrow"
                : entry.scheduledDate.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" })
              : null;

            return (
              <motion.div
                key={`${r.id}-${slotIndex}`}
                initial={{ opacity: 0, x: 12 }}
                animate={{ opacity: 1, x: 0 }}
                transition={{ delay: Math.min(index * 0.03, 0.18), duration: 0.2, ease: [0.23, 1, 0.32, 1] }}
                className={`flex-shrink-0 w-48 snap-start rounded-[22px] p-4 border transition-[transform,border-color,opacity] duration-150 relative overflow-hidden ${
                  isNextDose
                    ? `neu-surface ${theme.border} ring-2 ring-primary/60 shadow-lg shadow-primary/10`
                    : isActionable
                      ? `neu-surface ${theme.border} hover:border-primary/60`
                      : isTaken
                        ? "neu-inset border-border/60 opacity-75"
                        : isActioned
                          ? "neu-inset border-border/50 opacity-65"
                          : `neu-surface ${theme.border}`
                }`}
              >
                {/* Ambient theme glow */}
                <div className={`absolute inset-0 bg-gradient-to-br ${theme.bgGlow} pointer-events-none opacity-60`} />

                {/* Left accent bar */}
                <div
                  className={`absolute left-0 top-3 bottom-3 w-1 rounded-r-full ${
                    isTaken ? "bg-emerald-500" : isMissed ? "bg-rose-500" : isSkipped ? "bg-muted-foreground/40" : theme.accentBar
                  }`}
                />

                <div className="relative z-10 flex flex-col gap-3 h-full justify-between">
                  <div>
                    <div className="flex items-center justify-between mb-2">
                      <div className={`w-8 h-8 rounded-xl flex items-center justify-center transition-all ${
                        isTaken
                          ? "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30"
                          : isMissed
                            ? "bg-rose-500/15 text-rose-600 dark:text-rose-400 border border-rose-500/30"
                            : isSkipped
                              ? "bg-muted text-muted-foreground border border-border/50"
                              : `bg-gradient-to-br ${theme.gradient} text-white shadow-sm border border-white/20`
                      }`}>
                        <AnimatePresence mode="wait" initial={false}>
                          <motion.div
                            key={isTaken ? "check" : isMissed ? "missed" : isSkipped ? "skipped" : "pill"}
                            initial={{ scale: 0.8, opacity: 0 }}
                            animate={{ scale: 1, opacity: 1 }}
                            exit={{ scale: 0.8, opacity: 0 }}
                            transition={{ duration: 0.15 }}
                          >
                            {isTaken ? (
                              <Check size={15} />
                            ) : isMissed || isSkipped ? (
                              <AlertCircle size={15} />
                            ) : (
                              <IconComp className="size-4 text-white" />
                            )}
                          </motion.div>
                        </AnimatePresence>
                      </div>

                      {isNextDose && (
                        <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-primary text-primary-foreground shadow-xs">
                          Next
                        </span>
                      )}
                    </div>

                    {/* Time display with date & shift badge */}
                    <div className="flex items-center gap-1 flex-wrap mb-1">
                      <p className={`text-[13px] font-semibold tracking-tight ${
                        isActionable ? "text-primary" : "text-muted-foreground"
                      }`}>
                        {displayTime}
                      </p>
                      {dateBadgeLabel && (
                        <span className="inline-flex items-center text-[9px] font-semibold px-1.5 py-0.5 rounded-full bg-indigo-500/12 text-indigo-600 dark:text-indigo-400 border border-indigo-500/25">
                          {dateBadgeLabel}
                        </span>
                      )}
                      {hasShift && (
                        <span className="inline-flex items-center gap-0.5 text-[9px] font-normal px-1.5 py-0.5 rounded-full bg-muted text-muted-foreground">
                          <RefreshCw size={8} />
                          {offsetMinutes > 0 ? "+" : ""}{offsetMinutes}m
                        </span>
                      )}
                    </div>

                    {r.patientName && (
                      <span className="inline-block text-[10px] text-muted-foreground truncate max-w-full mb-0.5">
                        {r.patientName}
                      </span>
                    )}

                    <h3 className="text-[14px] font-medium text-foreground leading-tight line-clamp-1">
                      {r.medicineName}
                    </h3>
                    <p className="text-[12px] text-muted-foreground mt-0.5">
                      {r.dose}
                    </p>
                  </div>

                  {isActionable ? (
                    <div className="flex gap-1.5 pt-2">
                      <button
                        onClick={(e) => handleActionWithConfetti(e, r, "taken", scheduledISO)}
                        className="flex-1 h-8 rounded-full bg-primary text-primary-foreground flex items-center justify-center hover:brightness-105 active:scale-[0.96] transition-[transform,filter] duration-150 ease-out"
                        title="Take dose"
                        aria-label="Take dose"
                      >
                        <Check size={14} />
                      </button>
                      {onSnooze && (
                        <button
                          onPointerDown={() => void NativeService.haptics.tap()}
                          onClick={() => onSnooze(r, scheduledISO)}
                          className="h-8 w-8 rounded-full border border-sky-500/30 bg-sky-500/10 flex items-center justify-center text-sky-600 dark:text-sky-400 hover:bg-sky-500/20 active:scale-[0.95] transition-[transform,background-color] duration-150 ease-out"
                          title="Snooze dose"
                          aria-label="Snooze dose"
                        >
                          <Clock size={13} />
                        </button>
                      )}
                      <button
                        onPointerDown={() => void NativeService.haptics.tap()}
                        onClick={() => onAction(r, "skipped", scheduledISO)}
                        className="h-8 w-8 rounded-full border border-border flex items-center justify-center text-muted-foreground hover:bg-muted active:scale-[0.95] transition-[transform,background-color] duration-150 ease-out"
                        title="Mark skipped"
                        aria-label="Mark skipped"
                      >
                        <AlertCircle size={14} />
                      </button>
                    </div>
                  ) : isUpcoming ? (
                    <div className="pt-2">
                      <div className="h-8 rounded-full bg-muted border border-border flex items-center justify-center gap-1.5 text-muted-foreground">
                        <Clock size={11} />
                        <span className="text-[11px] font-normal">Upcoming</span>
                      </div>
                    </div>
                  ) : (
                    <div className="pt-2 text-center space-y-1">
                      <div className="flex items-center justify-center gap-2">
                        <span className={`text-[11px] font-medium ${
                          isTaken ? "text-success" : isSkipped ? "text-muted-foreground" : "text-destructive"
                        }`}>
                          {isTaken ? "Taken" : isSkipped ? "Skipped" : "Missed"}
                        </span>
                        {isMissed && log && onTakeLate && (
                          <button
                            type="button"
                            onClick={() => onTakeLate(r, log.id, scheduledISO)}
                            className="text-[10px] font-semibold px-2 py-0.5 rounded-full bg-primary text-primary-foreground hover:brightness-105 active:scale-95 transition-all"
                          >
                            Take Late
                          </button>
                        )}
                        {(isTaken || isSkipped) && log && onUndo && (
                          <button
                            type="button"
                            onClick={() => onUndo(log.id)}
                            className="text-[10px] font-medium px-2 py-0.5 rounded-full border border-border text-muted-foreground hover:bg-muted active:scale-95 transition-all"
                          >
                            Undo
                          </button>
                        )}
                      </div>
                      {log && (
                        <p className="text-[10px] text-muted-foreground">
                          {toDate(log.actionTime).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
                        </p>
                      )}
                    </div>
                  )}
                </div>
              </motion.div>
            );
          })}
        </div>
      )}
    </div>
  );
}
