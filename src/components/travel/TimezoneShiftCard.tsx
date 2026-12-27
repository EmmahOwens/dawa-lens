import { useState, useMemo } from "react";
import { Clock, RotateCcw, CheckCircle2, ArrowRight, FileDown } from "@/lib/icons";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import type { Medicine, Reminder, UserProfile } from "@/contexts/AppContext";
import {
  clearTravelShiftBackup,
  computeTravelSchedulePreview,
  loadTravelShiftBackup,
  resolveDestinationIanaTimezone,
  saveTravelShiftBackup,
} from "@/lib/travelTimezoneUtils";
import { generateTravelCustomsLetterPdf } from "@/services/pdfReportService";

interface TimezoneShiftCardProps {
  destination: string;
  destinationUtcFallback?: number | null;
  customsNotes?: string;
  reminders: Reminder[];
  medicines: Medicine[];
  userProfile: UserProfile | null;
  patientName: string;
  onUpdateReminder: (id: string, updates: Partial<Reminder>) => Promise<void>;
}

export function TimezoneShiftCard({
  destination,
  destinationUtcFallback,
  customsNotes,
  reminders,
  medicines,
  userProfile,
  patientName,
  onUpdateReminder,
}: TimezoneShiftCardProps) {
  const homeTz = useMemo(() => {
    try {
      return Intl.DateTimeFormat().resolvedOptions().timeZone || "Africa/Kampala";
    } catch {
      return "Africa/Kampala";
    }
  }, []);

  const [departureDate, setDepartureDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [applying, setApplying] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [backup, setBackup] = useState(() => loadTravelShiftBackup());

  const destTz = useMemo(
    () => resolveDestinationIanaTimezone(destination, destinationUtcFallback),
    [destination, destinationUtcFallback]
  );

  const preview = useMemo(
    () =>
      computeTravelSchedulePreview(
        reminders,
        homeTz,
        destTz,
        new Date(`${departureDate}T12:00:00Z`)
      ),
    [reminders, homeTz, destTz, departureDate]
  );

  const handleApplyShift = async () => {
    if (preview.reminders.length === 0) {
      toast.info("No active scheduled reminders to shift.");
      return;
    }
    setApplying(true);
    try {
      const originalTimes: Record<string, string> = {};
      for (const r of preview.reminders) {
        originalTimes[r.reminderId] = r.originalTime;
      }
      saveTravelShiftBackup({
        appliedAt: new Date().toISOString(),
        destination,
        homeTimezone: homeTz,
        destinationTimezone: destTz,
        originalTimes,
      });

      await Promise.all(
        preview.reminders.map((r) => onUpdateReminder(r.reminderId, { time: r.shiftedTime }))
      );
      setBackup(loadTravelShiftBackup());
      toast.success(`Shifted ${preview.reminders.length} reminder(s) for ${destination}.`);
    } catch {
      toast.error("Failed to update reminder times.");
    } finally {
      setApplying(false);
    }
  };

  const handleRevertShift = async () => {
    const activeBackup = backup || loadTravelShiftBackup();
    if (!activeBackup) return;
    setApplying(true);
    try {
      const entries = Object.entries(activeBackup.originalTimes);
      await Promise.all(entries.map(([id, time]) => onUpdateReminder(id, { time })));
      clearTravelShiftBackup();
      setBackup(null);
      toast.success("Restored original home reminder schedule.");
    } catch {
      toast.error("Failed to revert reminder times.");
    } finally {
      setApplying(false);
    }
  };

  const handleExportCustomsLetter = async () => {
    setExporting(true);
    try {
      await generateTravelCustomsLetterPdf({
        patientName: patientName || userProfile?.name || "Traveler",
        destination,
        departureDate,
        medicines,
        customsNote: customsNotes,
      });
      toast.success("Airport Customs Medication Letter PDF ready.");
    } catch {
      toast.error("Could not generate customs letter PDF.");
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className="md:col-span-2 p-6 rounded-[18px] bg-card border border-border space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="w-10 h-10 rounded-xl bg-primary/10 flex items-center justify-center text-primary shrink-0">
            <Clock size={20} />
          </div>
          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-primary">
              DST-Aware Dose Shift Calculator
            </h3>
            <p className="text-xs text-muted-foreground mt-0.5">
              {homeTz} <ArrowRight size={11} className="inline mx-0.5" /> {destTz} ·{" "}
              <span className="font-semibold text-foreground">
                {preview.deltaHours >= 0 ? `+${preview.deltaHours}h` : `${preview.deltaHours}h`}
              </span>
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <label className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
            Departure
          </label>
          <input
            type="date"
            value={departureDate}
            onChange={(e) => setDepartureDate(e.target.value)}
            className="h-9 px-3 rounded-full border border-border bg-secondary/40 text-xs text-foreground outline-none focus:border-primary"
          />
        </div>
      </div>

      <p
        className={`text-xs leading-relaxed p-3.5 rounded-xl border ${
          preview.requiresGradualShift
            ? "bg-amber-500/10 border-amber-500/25 text-amber-800 dark:text-amber-300"
            : "bg-secondary/40 border-border text-foreground/85"
        }`}
      >
        {preview.advisory}
      </p>

      {preview.reminders.length > 0 && (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
          {preview.reminders.slice(0, 8).map((r) => (
            <div
              key={r.reminderId}
              className="flex items-center justify-between gap-2 px-3.5 py-2.5 rounded-xl bg-secondary/30 border border-border text-xs"
            >
              <div className="min-w-0">
                <p className="font-semibold text-foreground truncate">{r.medicineName}</p>
                <p className="text-[10px] text-muted-foreground truncate">{r.dose}</p>
              </div>
              <div className="font-mono text-[11px] shrink-0 flex items-center gap-1.5">
                <span className="text-muted-foreground">{r.originalTime}</span>
                <ArrowRight size={11} className="text-primary" />
                <span className="font-bold text-primary">{r.shiftedTime}</span>
              </div>
            </div>
          ))}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2.5 pt-1">
        <Button
          type="button"
          onClick={handleApplyShift}
          disabled={applying || preview.reminders.length === 0 || preview.deltaMinutes === 0}
          className="rounded-full h-10 px-5 text-xs font-semibold bg-[#0066cc] dark:bg-[#0071e3] text-white gap-1.5"
        >
          <CheckCircle2 size={14} />
          Apply Travel Times
        </Button>

        {backup && (
          <Button
            type="button"
            variant="outline"
            onClick={handleRevertShift}
            disabled={applying}
            className="rounded-full h-10 px-5 text-xs font-semibold gap-1.5"
          >
            <RotateCcw size={14} />
            Revert Home Schedule
          </Button>
        )}

        <Button
          type="button"
          variant="outline"
          onClick={handleExportCustomsLetter}
          disabled={exporting}
          className="rounded-full h-10 px-5 text-xs font-semibold gap-1.5 ml-auto"
        >
          <FileDown size={14} />
          {exporting ? "Generating..." : "Airport Customs Letter (PDF)"}
        </Button>
      </div>
    </div>
  );
}
