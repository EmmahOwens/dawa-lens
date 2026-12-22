import { useEffect, useRef } from "react";
import { useApp } from "@/contexts/AppContext";
import { usePatientScope } from "@/hooks/usePatientScope";
import { isReminderScheduledOnDate } from "@/services/reminderService";
import { soundService } from "@/services/soundService";
import { toast } from "sonner";
import {
  addMinutes,
  isSameDay,
  startOfDay,
  setHours,
  setMinutes,
  setSeconds,
  setMilliseconds,
} from "date-fns";

export const NotificationHandler = () => {
  const { logDose, doseLogs, patients } = useApp();
  const { scopedReminders } = usePatientScope();

  const logDoseRef = useRef(logDose);
  const scopedRemindersRef = useRef(scopedReminders);
  const doseLogsRef = useRef(doseLogs);
  const patientsRef = useRef(patients);

  logDoseRef.current = logDose;
  scopedRemindersRef.current = scopedReminders;
  doseLogsRef.current = doseLogs;
  patientsRef.current = patients;

  // Request web notification permissions when supported
  useEffect(() => {
    if (typeof window !== "undefined" && "Notification" in window) {
      if (Notification.permission === "default") {
        Notification.requestPermission().catch(() => {});
      }
    }
  }, []);

  // Universal in-app due dose reminder engine
  useEffect(() => {
    const checkDueReminders = () => {
      const activeReminders = scopedRemindersRef.current.filter((r) => r.enabled);
      if (activeReminders.length === 0) return;

      const now = new Date();
      const nowTotalMin = now.getHours() * 60 + now.getMinutes();

      for (const r of activeReminders) {
        if (!isReminderScheduledOnDate(r, now, doseLogsRef.current)) {
          continue;
        }

        const times = r.time
          .split(",")
          .map((t) => t.trim())
          .filter((t) => {
            const parts = t.split(":");
            if (parts.length !== 2) return false;
            const [h, m] = parts.map(Number);
            return !isNaN(h) && !isNaN(m) && h >= 0 && h <= 23 && m >= 0 && m <= 59;
          });

        for (const timeStr of times) {
          const [h, m] = timeStr.split(":").map(Number);
          const slotTotalMin = h * 60 + m;
          const diffMinutes = nowTotalMin - slotTotalMin;

          if (diffMinutes < 0 || diffMinutes > 15) {
            continue;
          }

          let scheduledDate = setHours(startOfDay(now), h);
          scheduledDate = setMinutes(scheduledDate, m);
          scheduledDate = setSeconds(scheduledDate, 0);
          scheduledDate = setMilliseconds(scheduledDate, 0);

          const targetPatientId = r.patientId ?? null;
          const alreadyLogged = doseLogsRef.current.some((l) => {
            if ((l.patientId ?? null) !== targetPatientId) return false;
            const matchesMed =
              l.reminderId === r.id ||
              (Boolean(l.medicineName) &&
                Boolean(r.medicineName) &&
                l.medicineName.toLowerCase().trim() === r.medicineName.toLowerCase().trim());
            if (!matchesMed) return false;

            const logDate = new Date(l.scheduledTime || l.actionTime);
            if (!isSameDay(logDate, now)) return false;

            const logMin = logDate.getHours() * 60 + logDate.getMinutes();
            if (Math.abs(logMin - slotTotalMin) <= 15) {
              if (l.isSnoozed && l.snoozeUntil && new Date(l.snoozeUntil).getTime() > now.getTime()) {
                return true;
              }
              return true;
            }
            return false;
          });

          if (alreadyLogged) continue;

          const sessionKey = `dawa_inapp_alert_${r.id}_${now.toDateString()}_${timeStr}`;
          if (sessionStorage.getItem(sessionKey)) {
            continue;
          }
          sessionStorage.setItem(sessionKey, "1");

          const isOwner = !r.patientId;
          const resolvedPatientName =
            r.patientName ||
            (r.patientId ? patientsRef.current.find((p) => p.id === r.patientId)?.name : null);

          const title = isOwner
            ? `Personal Reminder: ${r.medicineName}`
            : `${resolvedPatientName || "Patient"}'s Reminder: ${r.medicineName}`;

          const description = isOwner
            ? `Time to take your ${r.dose} dose (${timeStr})`
            : `Time for ${resolvedPatientName || "patient"}'s ${r.dose} dose (${timeStr})`;

          soundService.tryPlayForCategory("medication");

          if (
            typeof window !== "undefined" &&
            "Notification" in window &&
            Notification.permission === "granted"
          ) {
            try {
              new Notification(title, {
                body: description,
                icon: "/icon-192.png",
                tag: sessionKey,
              });
            } catch {
              // ignore browser notification errors
            }
          }

          toast.info(title, {
            description,
            duration: 12000,
            action: {
              label: "Mark Taken",
              onClick: async () => {
                try {
                  await logDoseRef.current({
                    reminderId: r.id,
                    medicineName: r.medicineName,
                    dose: r.dose,
                    scheduledTime: scheduledDate.toISOString(),
                    patientId: targetPatientId,
                    action: "taken",
                  });
                  toast.success(`Logged: ${r.medicineName} taken.`);
                } catch (err) {
                  console.error("Failed to log dose from in-app alert:", err);
                }
              },
            },
            cancel: {
              label: "Snooze (15m)",
              onClick: async () => {
                try {
                  const snoozeTime = addMinutes(new Date(), 15);
                  await logDoseRef.current({
                    reminderId: r.id,
                    medicineName: r.medicineName,
                    dose: r.dose,
                    scheduledTime: scheduledDate.toISOString(),
                    patientId: targetPatientId,
                    action: "snoozed",
                    isSnoozed: true,
                    snoozeUntil: snoozeTime.toISOString(),
                  });
                  toast.info(`Snoozed ${r.medicineName} for 15 minutes.`);
                } catch (err) {
                  console.error("Failed to snooze dose from in-app alert:", err);
                }
              },
            },
          });
        }
      }
    };

    checkDueReminders();
    const intervalId = setInterval(checkDueReminders, 20_000);

    const handleVisibility = () => {
      if (document.visibilityState === "visible") {
        checkDueReminders();
      }
    };
    document.addEventListener("visibilitychange", handleVisibility);
    window.addEventListener("focus", handleVisibility);

    return () => {
      clearInterval(intervalId);
      document.removeEventListener("visibilitychange", handleVisibility);
      window.removeEventListener("focus", handleVisibility);
    };
  }, []);

  return null;
};
