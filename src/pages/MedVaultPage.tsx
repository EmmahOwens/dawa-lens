import React, { useState, useMemo } from "react";
import { createPortal } from "react-dom";
import { motion, AnimatePresence } from "framer-motion";
import { useNavigate } from "react-router-dom";
import { useSwipeToDismiss } from "@/hooks/useSwipeToDismiss";
import {
  Package2,
  Plus,
  AlertTriangle,
  CheckCircle,
  RefreshCw,
  Pill,
  Syringe,
  Droplets,
  Tablets,
  ChevronRight,
  Info,
  Compass,
  Location,
  Navigation,
  MoreVertical,
  Clock,
  Search,
  X,
  ArrowRight,
} from "@/lib/icons";
import { useApp, Medicine } from "@/contexts/AppContext";
import { usePatientScope } from "@/hooks/usePatientScope";
import { useGeolocation } from "@/hooks/useGeolocation";
import { calculateRefillStatus } from "@/services/refillService";
import { evaluateExpiryStatus } from "@/lib/gs1Parser";
import { PharmacyFinderModal } from "@/components/pharmacy/PharmacyFinderModal";
import { NdaPharmacy } from "@/services/pharmacyService";
import PermissionRequest from "@/components/PermissionRequest";
import { useToast } from "@/hooks/use-toast";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { ScreenHeroImage } from "@/components/ScreenHeroImage";
import { SCREEN_MEDIA } from "@/lib/screenMedia";
import {
  EditorialEyebrow,
  EditorialMetricStrip,
  EditorialSectionHeader,
} from "@/components/editorial/EditorialPrimitives";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Label } from "@/components/ui/label";
import {
  ColorTheme,
  COLOR_THEMES,
  getMedicineTheme,
  iconMap,
} from "@/lib/medicineTheme";

// ─── Helpers ─────────────────────────────────────────────────────────────────

const UNITS = ["tablets", "capsules", "ml", "puffs", "drops", "units"];

const colorMap: Record<string, { ring: string; bg: string; text: string; border: string }> = Object.fromEntries(
  Object.entries(COLOR_THEMES).map(([k, v]) => [
    k,
    { ring: v.ring, bg: v.bgLight, text: v.text, border: v.border },
  ])
);

/** Animated circular SVG progress ring with calibrated dial ticks */
function StockRing({
  current,
  total,
  size = 76,
  strokeWidth = 4.5,
  color = "#3b82f6",
  critical = false,
  warning = false,
}: {
  current: number;
  total: number;
  size?: number;
  strokeWidth?: number;
  color?: string;
  critical?: boolean;
  warning?: boolean;
}) {
  const center = size / 2;
  const radius = (size - strokeWidth) / 2 - 4;
  const tickOuter = size / 2 - 0.5;
  const tickInner = tickOuter - 2.5;
  const circumference = 2 * Math.PI * radius;
  const pct = total > 0 ? Math.min(current / total, 1) : 0;
  const dashoffset = circumference * (1 - pct);

  const ringColor = critical ? "#e11d48" : warning ? "#d97706" : color;

  return (
    <svg width={size} height={size} className="rotate-[-90deg]" aria-hidden="true">
      {/* 12 subtle radial dial ticks */}
      {Array.from({ length: 12 }).map((_, i) => {
        const angle = (i * 30 * Math.PI) / 180;
        const x1 = center + Math.cos(angle) * tickInner;
        const y1 = center + Math.sin(angle) * tickInner;
        const x2 = center + Math.cos(angle) * tickOuter;
        const y2 = center + Math.sin(angle) * tickOuter;
        return (
          <line
            key={i}
            x1={x1}
            y1={y1}
            x2={x2}
            y2={y2}
            stroke="currentColor"
            strokeWidth={1}
            strokeOpacity={0.18}
            strokeLinecap="round"
          />
        );
      })}
      {/* Track */}
      <circle
        cx={center}
        cy={center}
        r={radius}
        fill="none"
        stroke="currentColor"
        strokeWidth={strokeWidth}
        className="text-muted/35"
      />
      {/* Progress */}
      <motion.circle
        cx={center}
        cy={center}
        r={radius}
        fill="none"
        stroke={ringColor}
        strokeWidth={strokeWidth}
        strokeLinecap="round"
        strokeDasharray={circumference}
        initial={{ strokeDashoffset: circumference }}
        animate={{ strokeDashoffset: dashoffset }}
        transition={{ duration: 0.9, ease: [0.22, 1, 0.36, 1], delay: 0.08 }}
      />
    </svg>
  );
}

// ─── Refill Sheet ─────────────────────────────────────────────────────────────

interface RefillSheetProps {
  medicine: Medicine;
  pharmacy?: NdaPharmacy | null;
  onClose: () => void;
  onSave: (qty: number, unit: string, perDose: number, total: number, frequencyPerDay?: number) => Promise<void>;
}

function RefillSheet({ medicine, pharmacy, onClose, onSave }: RefillSheetProps) {
  const [qty, setQty] = useState(medicine.currentQuantity?.toString() ?? "");
  const [perDose, setPerDose] = useState(medicine.dosagePerDose?.toString() ?? "1");
  const [frequencyPerDay, setFrequencyPerDay] = useState(medicine.frequencyPerDay?.toString() ?? "1");
  const [total, setTotal] = useState(medicine.totalQuantity?.toString() ?? "");
  const [unit, setUnit] = useState(medicine.unit ?? "tablets");
  const [isSaving, setIsSaving] = useState(false);
  const parsedQty = parseFloat(qty);
  const parsedTotal = parseFloat(total);
  const parsedPerDose = parseFloat(perDose) || 1;
  const parsedFreq = parseFloat(frequencyPerDay) || 1;
  const isOverCapacity =
    !isNaN(parsedQty) && !isNaN(parsedTotal) && parsedTotal > 0 && parsedQty > parsedTotal;
  const isNegativeQty = !isNaN(parsedQty) && parsedQty < 0;
  const isInvalid = !qty || isNaN(parsedQty) || isOverCapacity || isNegativeQty;

  const handleSave = async () => {
    if (isNaN(parsedQty) || parsedQty < 0 || isOverCapacity) return;
    setIsSaving(true);
    try {
      const finalTotal = !isNaN(parsedTotal) && parsedTotal > 0 ? parsedTotal : parsedQty;
      await onSave(parsedQty, unit, parsedPerDose, finalTotal, parsedFreq);
      onClose();
    } finally {
      setIsSaving(false);
    }
  };

  const swipe = useSwipeToDismiss(onClose);

  return createPortal(
    <motion.div
      role="dialog"
      aria-modal="true"
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0 }}
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/40 backdrop-blur-sm"
      onClick={(e) => e.target === e.currentTarget && onClose()}
    >
      <motion.div
        initial={{ y: "100%" }}
        animate={{ y: 0 }}
        exit={{ y: "100%" }}
        transition={{ type: "spring", damping: 30, stiffness: 300 }}
        className="w-full max-w-lg bg-card rounded-t-[28px] md:rounded-[24px] shadow-2xl border border-border max-h-[90dvh] flex flex-col overflow-hidden"
      >
        {/* Drag handle — swipe this area to dismiss */}
        <motion.div
          drag="y"
          dragConstraints={{ top: 0, bottom: 0 }}
          dragElastic={{ top: 0.05, bottom: 0.3 }}
          onDragEnd={(_e, info) => {
            if (info.offset.y > 80) onClose();
          }}
          className="flex-shrink-0 pt-4 pb-2 px-6 cursor-grab active:cursor-grabbing touch-pan-x select-none"
          {...swipe}
        >
          <div className="w-10 h-1 rounded-full bg-muted-foreground/30 hover:bg-muted-foreground/40 mx-auto transition-colors" />
        </motion.div>

        {/* Scrollable form body */}
        <div className="overflow-y-auto no-scrollbar touch-auto overscroll-contain flex-1 px-6 pb-8">
          <h3 className="text-2xl font-bold tracking-[-0.022em] text-foreground mb-1">Update Stock & Frequency</h3>
          <p className="text-xs text-muted-foreground mb-6">
            {medicine.name} · Current: {medicine.currentQuantity ?? "—"} {medicine.unit ?? "units"}
          </p>

          {pharmacy && (
            <div className="mb-5 p-3.5 rounded-[16px] bg-muted/30 border border-border flex items-center justify-between gap-3 text-xs">
              <div className="min-w-0">
                <div className="flex items-center gap-1.5 text-primary font-semibold text-[10px] uppercase tracking-wider">
                  <CheckCircle className="size-3.5 text-primary" />
                  <span>Verified Refill Outlet</span>
                </div>
                <p className="font-bold text-foreground truncate mt-0.5">{pharmacy.name}</p>
                <p className="text-[10px] text-muted-foreground truncate">
                  NDA Lic: {pharmacy.premiseNo} · {pharmacy.district}
                </p>
              </div>
              <span className="text-[10px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full bg-primary/10 text-primary border border-primary/20 shrink-0">
                NDA Uganda
              </span>
            </div>
          )}

        <div className="space-y-4">
          <div className="space-y-1.5">
            <Label className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              Pills / Units you have right now
            </Label>
            <Input
              type="number"
              inputMode="numeric"
              value={qty}
              onChange={(e) => setQty(e.target.value)}
              placeholder="e.g. 30"
              className={`h-11 rounded-full text-base font-semibold ${
                isOverCapacity ? "border-destructive focus-visible:ring-destructive" : ""
              }`}
              autoFocus
            />
            {isOverCapacity && (
              <p className="text-xs font-semibold text-destructive flex items-center gap-1.5 mt-1.5 animate-in fade-in slide-in-from-top-1">
                <AlertTriangle className="size-3.5 flex-shrink-0" />
                Remaining stock ({parsedQty}) cannot exceed total capacity ({parsedTotal}).
              </p>
            )}
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div className="space-y-1.5">
              <Label className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                Pills per dose
              </Label>
              <Input
                type="number"
                inputMode="numeric"
                value={perDose}
                onChange={(e) => setPerDose(e.target.value)}
                placeholder="1"
                className="h-11 rounded-full font-semibold text-sm"
              />
            </div>
            <div className="space-y-1.5">
              <Label className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">Unit</Label>
              <Select value={unit} onValueChange={setUnit}>
                <SelectTrigger className="h-11 rounded-full">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent className="rounded-[18px] border-border bg-card">
                  {UNITS.map((u) => (
                    <SelectItem key={u} value={u}>
                      {u}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>

          {/* Daily Frequency (Doses per day) */}
          <div className="space-y-2 pt-1">
            <div className="flex items-center justify-between">
              <Label className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
                Daily Frequency (Times / Doses taken per day)
              </Label>
              <span className="text-[10px] font-semibold text-primary bg-primary/10 px-2.5 py-0.5 rounded-full">
                {parsedFreq} dose{parsedFreq !== 1 ? "s" : ""}/day
              </span>
            </div>

            <div className="grid grid-cols-4 gap-2">
              {[
                { label: "1x / day", sub: "Once", value: 1 },
                { label: "2x / day", sub: "Twice", value: 2 },
                { label: "3x / day", sub: "3 times", value: 3 },
                { label: "4x / day", sub: "4 times", value: 4 },
              ].map((preset) => (
                <button
                  type="button"
                  key={preset.value}
                  onClick={() => setFrequencyPerDay(preset.value.toString())}
                  className={`p-2.5 rounded-[14px] text-center border transition-all active:scale-95 ${
                    parsedFreq === preset.value
                      ? "bg-primary text-primary-foreground border-primary shadow-sm"
                      : "bg-muted/30 border-border text-muted-foreground hover:bg-muted/50"
                  }`}
                >
                  <span className="block text-xs font-bold leading-tight">{preset.label}</span>
                  <span className="block text-[9px] opacity-80 leading-none mt-0.5">{preset.sub}</span>
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-1.5">
            <Label className="text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
              Total when full (original pack size)
            </Label>
            <Input
              type="number"
              inputMode="numeric"
              value={total}
              onChange={(e) => setTotal(e.target.value)}
              placeholder="e.g. 60"
              className="h-11 rounded-full font-semibold text-sm"
            />
          </div>

          {/* Live Dose vs Day Breakdown Preview */}
          {!isNaN(parsedQty) && parsedQty >= 0 && (
            <div className="p-4 rounded-[18px] bg-muted/30 border border-border text-foreground space-y-2">
              <div className="flex items-center justify-between text-xs font-semibold text-foreground">
                <span>Daily Dosage:</span>
                <span className="text-muted-foreground">
                  {(parsedPerDose * parsedFreq).toFixed(
                    Number.isInteger(parsedPerDose * parsedFreq) ? 0 : 1
                  )}{" "}
                  {unit}/day ({parsedPerDose} {unit}/dose × {parsedFreq} {parsedFreq === 1 ? "dose" : "doses"}/day)
                </span>
              </div>
              <div className="grid grid-cols-2 gap-3 pt-2 border-t border-border">
                <div className="bg-card p-3 rounded-[14px] border border-border">
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">Doses Remaining</p>
                  <p className="text-base font-bold text-foreground mt-0.5">
                    {Math.floor(parsedQty / parsedPerDose)} <span className="text-xs font-semibold text-muted-foreground">doses</span>
                  </p>
                </div>
                <div className="bg-card p-3 rounded-[14px] border border-border">
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">Days of Supply</p>
                  <p className="text-base font-bold text-foreground mt-0.5">
                    ~{Math.floor(parsedQty / (parsedPerDose * parsedFreq))} <span className="text-xs font-semibold text-muted-foreground">days</span>
                  </p>
                </div>
              </div>
            </div>
          )}
        </div>

        <div className="flex gap-3 mt-8">
          <Button variant="outline" onClick={onClose} className="flex-1 rounded-full h-11 border-border font-semibold text-xs active:scale-95 transition-transform">
            Cancel
          </Button>
          <Button
            onClick={handleSave}
            disabled={isSaving || isInvalid}
            className="flex-1 rounded-full h-11 font-semibold text-xs bg-primary hover:bg-primary/90 text-primary-foreground active:scale-95 transition-transform"
          >
            {isSaving ? "Saving…" : "Save Stock"}
          </Button>
        </div>
        </div>
      </motion.div>
    </motion.div>,
    document.body
  );
}

// ─── Stock Card ───────────────────────────────────────────────────────────────

interface StockCardProps {
  index: number;
  medicine: Medicine;
  daysRemaining: number | null;
  dosesRemaining: number | null;
  dailyDoseTotal?: number;
  isLow: boolean;
  isWarning: boolean;
  isOutOfStock: boolean;
  onRefill: () => void;
  onFindPharmacy: () => void;
}

function StockCard({
  index,
  medicine,
  daysRemaining,
  dosesRemaining,
  dailyDoseTotal,
  isLow,
  isWarning,
  isOutOfStock,
  onRefill,
  onFindPharmacy,
}: StockCardProps) {
  const theme = getMedicineTheme(medicine);
  const IconComp = iconMap[medicine.icon || "pill"] || Pill;
  const total = medicine.totalQuantity || medicine.currentQuantity || 1;
  const current = medicine.currentQuantity ?? 0;
  const pct = total > 0 ? Math.min(100, Math.max(0, Math.round((current / total) * 100))) : 0;
  const isCritical = isLow || isOutOfStock;

  const statusLabel = isOutOfStock
    ? { text: "Out of Stock", cls: "bg-rose-500/10 text-rose-600 dark:text-rose-400 border-rose-500/25", dot: "bg-rose-500" }
    : isLow
    ? { text: "Critical Supply", cls: "bg-rose-500/10 text-rose-600 dark:text-rose-400 border-rose-500/25", dot: "bg-rose-500" }
    : isWarning
    ? { text: "Running Low", cls: "bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25", dot: "bg-amber-500" }
    : { text: "In Stock", cls: "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25", dot: "bg-emerald-500" };

  const cardStateCls = isCritical
    ? "ms-med-card--critical"
    : isWarning
    ? "ms-med-card--warning"
    : "";

  const falloffColor = isCritical
    ? "rgba(225, 29, 72, 0.09)"
    : isWarning
    ? "rgba(217, 119, 6, 0.09)"
    : "rgba(13, 148, 136, 0.07)";

  const dailyLabel =
    dailyDoseTotal && dailyDoseTotal > 0
      ? `${Number.isInteger(dailyDoseTotal) ? dailyDoseTotal : dailyDoseTotal.toFixed(1)}/day`
      : "schedule";

  return (
    <motion.article
      layout
      initial={{ opacity: 0, y: 14 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0, scale: 0.97 }}
      transition={{
        duration: 0.42,
        delay: Math.min(index * 0.045, 0.28),
        ease: [0.22, 1, 0.36, 1],
      }}
      className={`ms-med-card ${cardStateCls} group p-5 sm:p-6`}
    >
      {/* Subtle corner light falloff */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -top-24 -left-20 h-60 w-60 rounded-full"
        style={{
          background: `radial-gradient(circle, ${falloffColor} 0%, transparent 72%)`,
        }}
      />

      <div className="relative z-[3]">
        {/* Row 0: Precision Index Strip */}
        <div className="flex items-center justify-between gap-3 pb-3.5 mb-4 border-b border-border/50">
          <div className="flex items-center gap-2 min-w-0">
            <span className="editorial-mono text-[10px] text-muted-foreground/75 shrink-0">
              {String(index + 1).padStart(2, "0")} // VAULT
            </span>
            {medicine.dosage && (
              <span className="editorial-mono text-[9.5px] px-2.5 py-0.5 rounded-full bg-secondary/80 border border-border/70 text-foreground/80 truncate max-w-[140px]">
                {medicine.dosage}
              </span>
            )}
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {medicine.expiryDate && (() => {
              const exp = evaluateExpiryStatus(medicine.expiryDate);
              if (exp.status !== "EXPIRED" && exp.status !== "EXPIRING_SOON") return null;
              const cls =
                exp.status === "EXPIRED"
                  ? "bg-rose-500/15 text-rose-600 dark:text-rose-400 border-rose-500/30"
                  : "bg-amber-500/15 text-amber-600 dark:text-amber-400 border-amber-500/30";
              return (
                <span className={`editorial-mono text-[9px] px-2 py-0.5 rounded-full border ${cls} shrink-0`}>
                  {exp.label}
                </span>
              );
            })()}
            <span
              className={`editorial-mono text-[9px] px-2.5 py-1 rounded-full border ${statusLabel.cls} inline-flex items-center gap-1.5 shrink-0`}
            >
              <span className={`size-1.5 rounded-full ${statusLabel.dot}`} />
              {statusLabel.text}
            </span>
          </div>
        </div>

        {/* Row 1: Orbital Ring + Identity */}
        <div className="flex items-center gap-4">
          <div className="relative flex-shrink-0">
            <StockRing
              current={current}
              total={total}
              size={76}
              strokeWidth={4.5}
              color={isCritical ? "#e11d48" : isWarning ? "#d97706" : theme.ring}
              critical={isCritical}
              warning={isWarning}
            />
            <div className="absolute inset-0 flex items-center justify-center">
              <div
                className={`ms-med-tile w-10 h-10 flex items-center justify-center ${theme.bgLight} ${theme.text} border ${theme.border}`}
              >
                <IconComp className="size-[18px]" />
              </div>
            </div>
          </div>

          <div className="flex-1 min-w-0">
            <h3 className="text-[19.5px] font-medium tracking-[-0.03em] leading-[1.15] text-foreground truncate">
              {medicine.name}
            </h3>
            {medicine.genericName && (
              <p className="editorial-serif text-[14.5px] text-muted-foreground truncate mt-0.5">
                {medicine.genericName}
              </p>
            )}
            <p className="text-[11.5px] text-muted-foreground/80 mt-1 editorial-tabular truncate">
              {isOutOfStock
                ? "Depleted · refill required"
                : `${medicine.frequencyPerDay || 1} dose${(medicine.frequencyPerDay || 1) !== 1 ? "s" : ""}/day · ${medicine.dosagePerDose || 1} ${medicine.unit || "unit"}/dose`}
            </p>
          </div>
        </div>

        {/* Row 2: 3-Column Hairline-Divided Tabular Telemetry Strip */}
        <div className="mt-4 grid grid-cols-3 divide-x divide-border/60 rounded-2xl bg-secondary/35 border border-border/50 py-3">
          <div className="px-3 text-center">
            <p className="editorial-mono text-[8.5px] text-muted-foreground/80 tracking-[0.16em]">
              Supply
            </p>
            <p
              className={`editorial-tabular text-[26px] font-light tracking-[-0.03em] leading-tight mt-0.5 ${
                isCritical
                  ? "text-rose-600 dark:text-rose-400"
                  : isWarning
                    ? "text-amber-600 dark:text-amber-400"
                    : "text-foreground"
              }`}
            >
              {current}
            </p>
            <p className="editorial-mono text-[8.5px] text-muted-foreground/75 truncate">
              {medicine.unit || "units"}
            </p>
          </div>

          <div className="px-3 text-center">
            <p className="editorial-mono text-[8.5px] text-muted-foreground/80 tracking-[0.16em]">
              Doses
            </p>
            <p className="editorial-tabular text-[22px] font-normal tracking-[-0.025em] leading-[31px] text-foreground mt-0.5">
              {dosesRemaining ?? "—"}
            </p>
            <p className="editorial-mono text-[8.5px] text-muted-foreground/75">
              Remaining
            </p>
          </div>

          <div className="px-3 text-center">
            <p className="editorial-mono text-[8.5px] text-muted-foreground/80 tracking-[0.16em]">
              Runway
            </p>
            <p
              className={`editorial-tabular text-[22px] font-normal tracking-[-0.025em] leading-[31px] mt-0.5 ${
                isCritical
                  ? "text-rose-600 dark:text-rose-400"
                  : isWarning
                    ? "text-amber-600 dark:text-amber-400"
                    : "text-foreground"
              }`}
            >
              {isOutOfStock ? "0d" : daysRemaining !== null ? `~${daysRemaining}d` : "—"}
            </p>
            <p className="editorial-mono text-[8.5px] text-muted-foreground/75 truncate">
              {dailyLabel}
            </p>
          </div>
        </div>

        {/* Row 3: Calibrated Supply Track */}
        <div className="mt-4 flex items-center gap-3">
          <div className="relative h-1 flex-1 bg-secondary rounded-full overflow-hidden">
            <div
              className={`h-full rounded-full transition-[width] duration-600 ease-out ${
                isCritical ? "bg-rose-500" : isWarning ? "bg-amber-500" : "bg-emerald-500"
              }`}
              style={{ width: `${Math.min(100, Math.max(3, pct))}%` }}
            />
            <span aria-hidden="true" className="absolute left-1/4 top-0 h-full w-px bg-background/70" />
            <span aria-hidden="true" className="absolute left-1/2 top-0 h-full w-px bg-background/70" />
            <span aria-hidden="true" className="absolute left-3/4 top-0 h-full w-px bg-background/70" />
          </div>
          <span className="editorial-mono editorial-tabular text-[9.5px] text-muted-foreground shrink-0">
            {pct}%
          </span>
        </div>

        {/* Row 4: Desktop Actions */}
        <div className="hidden sm:flex mt-4 items-center justify-between pt-3.5 border-t border-border/55 gap-3 flex-wrap">
          <a
            href={`/medicine/${encodeURIComponent(medicine.name)}`}
            className="group/link inline-flex items-center gap-1.5 text-[12px] font-medium text-muted-foreground hover:text-foreground transition-colors"
          >
            <Info className="size-3.5 text-primary" />
            <span>FDA Safety & Storage</span>
            <ArrowRight className="size-3 transition-transform duration-200 group-hover/link:translate-x-0.5" />
          </a>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onFindPharmacy}
              title="Find nearest NDA-licensed pharmacies to refill"
              className="inline-flex items-center gap-1.5 text-[12.5px] font-medium px-4 min-h-[40px] rounded-full border border-border/75 bg-secondary/50 hover:bg-secondary text-foreground transition-colors active:scale-[0.97]"
            >
              <Compass className="size-3.5 text-teal-600 dark:text-teal-400" />
              <span>Find NDA Pharmacy</span>
            </button>

            <button
              type="button"
              onClick={onRefill}
              className={`ms-roll-pill min-h-[40px] ${
                isCritical
                  ? "bg-rose-500 text-white hover:bg-rose-600"
                  : "bg-foreground text-background hover:brightness-105"
              }`}
            >
              <span className="ms-roll-pill__window">
                <span className="ms-roll-pill__track">
                  <span>Refill Stock</span>
                  <span aria-hidden="true">Refill Stock</span>
                </span>
              </span>
              <span
                className={`ms-roll-pill__chip ${
                  isCritical ? "bg-white text-rose-500" : "bg-background text-foreground"
                }`}
                aria-hidden="true"
              >
                <ArrowRight size={13} />
              </span>
            </button>
          </div>
        </div>

        {/* Row 4: Mobile Actions */}
        <div className="sm:hidden mt-4 flex items-center gap-2.5 pt-3.5 border-t border-border/55">
          <button
            type="button"
            onClick={onRefill}
            className={`ms-roll-pill flex-1 min-h-[46px] ${
              isCritical
                ? "bg-rose-500 text-white"
                : "bg-foreground text-background"
            }`}
          >
            <span className="ms-roll-pill__window">
              <span className="ms-roll-pill__track">
                <span>Refill Stock</span>
                <span aria-hidden="true">Refill Stock</span>
              </span>
            </span>
            <span
              className={`ms-roll-pill__chip ${
                isCritical ? "bg-white text-rose-500" : "bg-background text-foreground"
              }`}
              aria-hidden="true"
            >
              <ArrowRight size={13} />
            </span>
          </button>

          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button
                type="button"
                className="rounded-full text-muted-foreground hover:text-foreground hover:bg-secondary/80 border border-border/70 transition-colors active:scale-95 h-[46px] w-[46px] shrink-0 flex items-center justify-center"
                aria-label="Stock options"
              >
                <MoreVertical size={18} />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-52">
              <DropdownMenuItem
                onClick={onFindPharmacy}
                className="text-xs font-medium gap-2 py-2 text-teal-700 dark:text-teal-300 focus:text-teal-700"
              >
                <Compass className="size-3.5 text-teal-600 dark:text-teal-400" />
                <span>Find NDA Pharmacy</span>
              </DropdownMenuItem>
              <DropdownMenuItem asChild className="text-xs font-medium gap-2 py-2">
                <a
                  href={`/medicine/${encodeURIComponent(medicine.name)}`}
                  className="flex items-center gap-2 w-full"
                >
                  <Info className="size-3.5 text-primary" />
                  <span>FDA Safety & Storage</span>
                </a>
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </div>
    </motion.article>
  );
}

// ─── Untracked Card ───────────────────────────────────────────────────────────

function UntrackedCard({ medicine, onSetup }: { medicine: Medicine; onSetup: () => void }) {
  const theme = getMedicineTheme(medicine);
  const IconComp = iconMap[medicine.icon || "pill"] || Pill;

  return (
    <motion.article
      layout
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.36, ease: [0.22, 1, 0.36, 1] }}
      className="ms-med-card group rounded-[20px] p-4"
    >
      <div className="relative z-[3] flex items-center gap-3.5">
        <div
          className={`ms-med-tile flex-shrink-0 w-[42px] h-[42px] flex items-center justify-center ${theme.bgLight} ${theme.text} border ${theme.border}`}
        >
          <IconComp className="size-[18px]" />
        </div>
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <p className="text-[15px] font-medium tracking-[-0.02em] text-foreground truncate">
              {medicine.name}
            </p>
            {medicine.dosage && (
              <span className="editorial-mono text-[9px] px-2 py-0.5 rounded-full bg-secondary/80 border border-border/70 text-foreground/75">
                {medicine.dosage}
              </span>
            )}
          </div>
          <p className="text-[11.5px] text-muted-foreground mt-0.5">
            Not calibrated in Med Vault
          </p>
        </div>
        <button
          type="button"
          onClick={onSetup}
          className="group/setup inline-flex items-center gap-1.5 text-[11.5px] font-medium text-teal-700 dark:text-teal-300 bg-teal-500/10 border border-teal-500/25 hover:bg-teal-500/18 px-3.5 min-h-[38px] rounded-full flex-shrink-0 transition-colors active:scale-[0.97]"
        >
          <span>Track Stock</span>
          <ArrowRight className="size-3 transition-transform duration-200 group-hover/setup:translate-x-0.5" />
        </button>
      </div>
    </motion.article>
  );
}

// ─── Main Page ────────────────────────────────────────────────────────────────

const container = {
  hidden: {},
  show: { transition: { staggerChildren: 0.07 } },
};

export default function MedVaultPage() {
  const navigate = useNavigate();
  const { updateMedicine, isInitializing } = useApp();
  const { scopedMedicines, scopedReminders } = usePatientScope();
  const { toast } = useToast();

  const [refillTarget, setRefillTarget] = useState<Medicine | null>(null);
  const [refillPharmacy, setRefillPharmacy] = useState<NdaPharmacy | null>(null);
  const [pharmacyFinderMedicine, setPharmacyFinderMedicine] = useState<Medicine | null | undefined>(undefined);
  const [showLocationPermission, setShowLocationPermission] = useState(false);
  const [pendingPharmacyMedicine, setPendingPharmacyMedicine] = useState<Medicine | null | undefined>(undefined);
  const [searchQuery, setSearchQuery] = useState("");
  const [filter, setFilter] = useState<"all" | "in-stock" | "low-stock" | "critical" | "untracked">("all");

  const { status: geoStatus, requestLocation } = useGeolocation({ autoRequest: false });

  const handleOpenPharmacyFinder = (medicine: Medicine | null = null) => {
    if (geoStatus === "granted") {
      setPharmacyFinderMedicine(medicine);
    } else {
      setPendingPharmacyMedicine(medicine);
      setShowLocationPermission(true);
    }
  };

  // Compute refill status for all medicines
  const medicineStatuses = useMemo(() => {
    return scopedMedicines.map((med) => {
      const status = calculateRefillStatus(med, scopedReminders);
      return { medicine: med, status };
    });
  }, [scopedMedicines, scopedReminders]);

  // Split: tracked (has currentQuantity) vs untracked
  const tracked = useMemo(() => {
    return medicineStatuses.filter(
      ({ medicine }) => medicine.currentQuantity !== undefined
    );
  }, [medicineStatuses]);

  const untracked = useMemo(() => {
    return medicineStatuses.filter(
      ({ medicine }) => medicine.currentQuantity === undefined
    );
  }, [medicineStatuses]);

  // Summary stats
  const totalTablets = tracked.reduce(
    (sum, { medicine }) => sum + (medicine.currentQuantity ?? 0),
    0
  );
  const criticalCount = tracked.filter(
    ({ medicine, status }) => (medicine.currentQuantity === 0) || (status && status.isLow)
  ).length;
  const warningCount = tracked.filter(
    ({ medicine, status }) => (medicine.currentQuantity ?? 0) > 0 && status && status.isWarning && !status.isLow
  ).length;
  const inStockCount = tracked.filter(
    ({ medicine, status }) => (medicine.currentQuantity ?? 0) > 0 && !status?.isLow && !status?.isWarning
  ).length;

  // Filtered lists
  const filteredTracked = useMemo(() => {
    if (filter === "untracked") return [];
    return tracked.filter(({ medicine, status }) => {
      const q = searchQuery.toLowerCase().trim();
      if (q) {
        const matchesName = medicine.name.toLowerCase().includes(q);
        const matchesGeneric = medicine.genericName?.toLowerCase().includes(q) ?? false;
        if (!matchesName && !matchesGeneric) return false;
      }
      if (filter === "in-stock") {
        return (medicine.currentQuantity ?? 0) > 0 && !status?.isLow && !status?.isWarning;
      }
      if (filter === "low-stock") {
        return (medicine.currentQuantity ?? 0) > 0 && status?.isWarning && !status?.isLow;
      }
      if (filter === "critical") {
        return (medicine.currentQuantity ?? 0) === 0 || (status && status.isLow);
      }
      return true;
    });
  }, [tracked, searchQuery, filter]);

  const filteredUntracked = useMemo(() => {
    if (filter !== "all" && filter !== "untracked") return [];
    return untracked.filter(({ medicine }) => {
      const q = searchQuery.toLowerCase().trim();
      if (q) {
        const matchesName = medicine.name.toLowerCase().includes(q);
        const matchesGeneric = medicine.genericName?.toLowerCase().includes(q) ?? false;
        if (!matchesName && !matchesGeneric) return false;
      }
      return true;
    });
  }, [untracked, searchQuery, filter]);

  const handleRefillSave = async (
    qty: number,
    unit: string,
    perDose: number,
    total: number,
    frequencyPerDay: number = 1
  ) => {
    if (!refillTarget) return;
    try {
      const pharmacyNote = refillPharmacy
        ? `Refilled via ${refillPharmacy.name} (NDA Lic: ${refillPharmacy.premiseNo}, ${refillPharmacy.district}) on ${new Date().toLocaleDateString()}.`
        : "";
      const updatedNotes = pharmacyNote
        ? (refillTarget.notes ? `${refillTarget.notes}\n${pharmacyNote}` : pharmacyNote)
        : refillTarget.notes;

      await updateMedicine(refillTarget.id, {
        currentQuantity: qty,
        totalQuantity: total,
        dosagePerDose: perDose,
        frequencyPerDay,
        unit,
        ...(updatedNotes !== undefined ? { notes: updatedNotes } : {}),
      });
      const doses = Math.floor(qty / perDose);
      toast({
        title: "Stock updated ✅",
        description: refillPharmacy
          ? `${refillTarget.name}: ${qty} ${unit} logged via ${refillPharmacy.name}.`
          : `${refillTarget.name}: ${qty} ${unit} logged (${doses} dose${doses !== 1 ? "s" : ""}).`,
      });
    } catch {
      toast({
        title: "Failed to update stock",
        variant: "destructive",
      });
    }
  };

  return (
    <div className="w-full pt-2 sm:pt-4 pb-10">
      {/* Unified Editorial Split Hero + Actions */}
      <ScreenHeroImage
        asH1
        indexLabel="01"
        src={SCREEN_MEDIA.medVault.src}
        lqip={SCREEN_MEDIA.medVault.lqip}
        alt="Organized smart medicine cabinet and pill bottles"
        eyebrow="Smart Inventory · Med Vault"
        title="Track every refill before it runs low"
        accentWord="runs low"
        subtitle="Monitor live pill counts, projected days remaining, and 1,800+ verified NDA Uganda pharmacies."
        actions={
          <>
            <button
              type="button"
              onClick={() => handleOpenPharmacyFinder(null)}
              className="inline-flex items-center gap-2 h-9 px-4 rounded-full bg-primary text-primary-foreground hover:bg-primary/90 shadow-sm shadow-primary/20 text-[12.5px] font-medium transition-all active:scale-95"
            >
              <Compass className="size-3.5" />
              <span>NDA Pharmacies</span>
            </button>
            <button
              type="button"
              onClick={() => navigate("/medications")}
              className="inline-flex items-center gap-2 h-9 px-4 rounded-full border border-border bg-card hover:bg-secondary text-foreground text-[12.5px] font-medium transition-colors active:scale-95"
            >
              <Pill className="size-3.5 text-primary" />
              <span>All Medications</span>
            </button>
          </>
        }
      />

      {/* Deep Apothecary Teal Inventory Telemetry Panel */}
      <div className="editorial-panel-teal rounded-[26px] p-6 sm:p-7 mb-7 text-white">
        <div className="editorial-grain" aria-hidden="true" />
        <div className="relative z-10 space-y-5">
          <div className="flex items-center justify-between gap-3">
            <EditorialEyebrow
              index="02"
              label="Live Inventory Overview"
              dotColor={criticalCount > 0 ? "bg-rose-400" : "bg-emerald-400"}
              onDark
            />

            <button
              type="button"
              onClick={() => handleOpenPharmacyFinder(null)}
              className="hidden sm:inline-flex items-center gap-1.5 editorial-glass-dark h-8 px-3.5 rounded-full text-white text-[11.5px] font-medium hover:bg-white/10 transition-colors active:scale-95"
            >
              <Compass size={12} />
              <span>Nearby Pharmacies</span>
            </button>
          </div>

          <EditorialMetricStrip
            onDark
            items={[
              { label: "Tracked Meds", value: tracked.length },
              { label: "Total Units", value: totalTablets },
              {
                label: "Critical Needs",
                value: criticalCount,
                tone: criticalCount > 0 ? "danger" : "default",
              },
            ]}
          />

          {(criticalCount > 0 || warningCount > 0) && (
            <div className="flex flex-wrap items-center justify-between gap-3 pt-4 border-t border-white/10">
              <div className="flex items-center gap-2 text-[12.5px] text-white/80">
                <AlertTriangle
                  size={14}
                  className={criticalCount > 0 ? "text-rose-400" : "text-amber-300"}
                />
                <span>
                  {criticalCount > 0
                    ? `${criticalCount} medicine${criticalCount > 1 ? "s" : ""} critically low or depleted`
                    : `${warningCount} medicine${warningCount > 1 ? "s" : ""} running low on supply`}
                </span>
              </div>

              <button
                type="button"
                onClick={() => handleOpenPharmacyFinder(null)}
                className="editorial-glass-dark h-8 px-4 rounded-full text-white text-[12px] font-medium hover:bg-white/10 transition-colors active:scale-95 inline-flex items-center gap-1.5"
              >
                <Compass size={13} />
                <span>Find NDA Pharmacy</span>
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Search Bar */}
      <div className="relative mb-3.5">
        <Search
          size={15}
          className="absolute left-4 top-1/2 -translate-y-1/2 text-muted-foreground pointer-events-none"
        />
        <Input
          type="text"
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          placeholder="Search inventory by medicine or generic name..."
          className="h-11 rounded-full border-border/80 bg-card pl-11 pr-10 text-[14px] focus:border-primary transition-colors"
        />
        {searchQuery && (
          <button
            type="button"
            onClick={() => setSearchQuery("")}
            className="absolute right-3.5 top-1/2 -translate-y-1/2 p-1 rounded-full text-muted-foreground hover:text-foreground transition-colors"
          >
            <X size={14} />
          </button>
        )}
      </div>

      {/* Filter Chips */}
      <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1 mb-6">
        {[
          { id: "all", label: "All Inventory", count: tracked.length },
          { id: "in-stock", label: "Good Supply", count: inStockCount, dot: "bg-emerald-500" },
          { id: "low-stock", label: "Running Low", count: warningCount, dot: "bg-amber-500" },
          { id: "critical", label: "Critical", count: criticalCount, dot: "bg-rose-500" },
          { id: "untracked", label: "Untracked", count: untracked.length, dot: "bg-muted-foreground/50" },
        ].map((tab) => {
          const isActive = filter === tab.id;
          return (
            <button
              type="button"
              key={tab.id}
              onClick={() => setFilter(tab.id as typeof filter)}
              className={`inline-flex items-center gap-2 px-4 py-1.5 rounded-full text-[12.5px] font-medium whitespace-nowrap transition-all active:scale-95 border ${
                isActive
                  ? "bg-primary text-primary-foreground border-primary shadow-sm shadow-primary/20"
                  : "bg-card border-border/80 text-muted-foreground hover:text-foreground hover:border-primary/30"
              }`}
            >
              {tab.dot && <span className={`size-1.5 rounded-full ${tab.dot}`} />}
              <span>{tab.label}</span>
              <span
                className={`editorial-tabular text-[11px] ${
                  isActive ? "text-primary-foreground/80" : "text-muted-foreground"
                }`}
              >
                {tab.count}
              </span>
            </button>
          );
        })}
      </div>

      {/* Loading */}
      {isInitializing ? (
        <div className="space-y-4">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-36 rounded-3xl bg-muted/40 animate-pulse" />
          ))}
        </div>
      ) : tracked.length === 0 && untracked.length === 0 ? (
        /* Empty state */
        <motion.div
          initial={{ opacity: 0, scale: 0.96 }}
          animate={{ opacity: 1, scale: 1 }}
          className="flex flex-col items-center justify-center py-20 rounded-3xl border border-dashed border-border/50 bg-accent/10 text-center gap-4 px-6"
        >
          <div className="w-16 h-16 rounded-2xl bg-teal-500/10 flex items-center justify-center text-teal-500">
            <Package2 size={28} />
          </div>
          <div>
            <p className="text-base font-black text-foreground mb-1">Med Vault is empty</p>
            <p className="text-sm text-muted-foreground max-w-[240px]">
              Add your medicines with pill counts to start tracking your stock.
            </p>
          </div>
          <button
            onClick={() => navigate("/medications")}
            className="flex items-center gap-2 bg-teal-600 text-white px-5 py-2.5 rounded-2xl text-xs font-bold uppercase tracking-wider shadow-lg shadow-teal-500/20 mt-1"
          >
            <Plus size={14} /> Manage Medications
          </button>
        </motion.div>
      ) : filteredTracked.length === 0 && filteredUntracked.length === 0 ? (
        /* No matches for search/filter */
        <motion.div
          initial={{ opacity: 0, scale: 0.96 }}
          animate={{ opacity: 1, scale: 1 }}
          className="flex flex-col items-center justify-center py-16 rounded-3xl border border-dashed border-border/50 bg-accent/10 text-center gap-3 px-6"
        >
          <div className="w-14 h-14 rounded-2xl bg-teal-500/10 flex items-center justify-center text-teal-600">
            <Package2 size={24} />
          </div>
          <p className="text-base font-bold text-foreground">No matching medications</p>
          <p className="text-xs text-muted-foreground max-w-[260px]">
            No items match your filter or search query. Try clearing filters or searching with a different name.
          </p>
          <button
            onClick={() => {
              setSearchQuery("");
              setFilter("all");
            }}
            className="mt-2 text-xs font-bold text-teal-600 dark:text-teal-400 hover:underline"
          >
            Reset Filters
          </button>
        </motion.div>
      ) : (
        <>
          {/* Tracked medicines */}
          {filteredTracked.length > 0 && (
            <div className="mb-8">
              <EditorialSectionHeader
                index="03"
                label={`Tracked Inventory · ${filteredTracked.length}`}
                title="Active"
                accent="supply"
              />
              <motion.div
                variants={container}
                initial="hidden"
                animate="show"
                className="space-y-4"
              >
                <AnimatePresence>
                  {/* Critical first, then warning, then OK */}
                  {[...filteredTracked]
                    .sort((a, b) => {
                      const getOrder = (item: typeof a) => {
                        if ((item.medicine.currentQuantity ?? 0) === 0) return 0;
                        if (item.status?.isLow) return 1;
                        if (item.status?.isWarning) return 2;
                        return 3;
                      };
                      const orderA = getOrder(a);
                      const orderB = getOrder(b);
                      if (orderA !== orderB) return orderA - orderB;
                      return (a.medicine.currentQuantity ?? 0) - (b.medicine.currentQuantity ?? 0);
                    })
                    .map(({ medicine, status }, idx) => {
                      const days = status?.daysRemaining ?? null;
                      const isCritical = (medicine.currentQuantity ?? 0) === 0 || (status?.isLow ?? false);
                      const isWarn = status?.isWarning ?? false;
                      const isOut = (medicine.currentQuantity ?? 0) === 0;
                      return (
                        <StockCard
                          key={medicine.id}
                          index={idx}
                          medicine={medicine}
                          daysRemaining={days}
                          dosesRemaining={status?.dosesRemaining ?? null}
                          dailyDoseTotal={status?.dailyDoseTotal}
                          isLow={isCritical}
                          isWarning={isWarn}
                          isOutOfStock={isOut}
                          onRefill={() => setRefillTarget(medicine)}
                          onFindPharmacy={() => handleOpenPharmacyFinder(medicine)}
                        />
                      );
                    })}
                </AnimatePresence>
              </motion.div>
            </div>
          )}

          {/* Untracked medicines */}
          {filteredUntracked.length > 0 && (
            <div>
              <h2 className="text-[11px] font-black uppercase tracking-widest text-muted-foreground mb-3 flex items-center gap-2">
                <Info size={12} />
                Not Tracked in Med Vault ({filteredUntracked.length})
              </h2>
              <p className="text-xs text-muted-foreground mb-4">
                Add pill counts to these medicines to enable stock tracking and automatic refill alerts.
              </p>
              <div className="space-y-2.5">
                {filteredUntracked.map(({ medicine }) => (
                  <UntrackedCard
                    key={medicine.id}
                    medicine={medicine}
                    onSetup={() => setRefillTarget(medicine)}
                  />
                ))}
              </div>
            </div>
          )}
        </>
      )}

      {/* Info footer */}
      {(tracked.length > 0 || untracked.length > 0) && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          transition={{ delay: 0.5 }}
          className="mt-8 p-4 rounded-2xl bg-teal-500/5 border border-teal-500/15 flex items-start gap-3"
        >
          <Package2 size={15} className="text-teal-500 flex-shrink-0 mt-0.5" />
          <p className="text-xs text-muted-foreground leading-relaxed">
            Med Vault automatically decreases your pill count each time you log a
            dose. You'll get a notification when you have 2 days of supply left.
          </p>
        </motion.div>
      )}

      {/* Refill Sheet */}
      <AnimatePresence>
        {refillTarget && (
          <RefillSheet
            medicine={refillTarget}
            pharmacy={refillPharmacy}
            onClose={() => {
              setRefillTarget(null);
              setRefillPharmacy(null);
            }}
            onSave={handleRefillSave}
          />
        )}
      </AnimatePresence>

      {/* Nearby NDA Licensed Pharmacy Finder Modal */}
      <AnimatePresence>
        {pharmacyFinderMedicine !== undefined && (
          <PharmacyFinderModal
            medicine={pharmacyFinderMedicine}
            onClose={() => setPharmacyFinderMedicine(undefined)}
            onRefillLogged={(med, pharmacy) => {
              setPharmacyFinderMedicine(undefined);
              setRefillTarget(med);
              setRefillPharmacy(pharmacy ?? null);
            }}
          />
        )}
      </AnimatePresence>

      {/* Location Permission Modal */}
      <PermissionRequest
        isOpen={showLocationPermission}
        onClose={() => {
          setShowLocationPermission(false);
          setPendingPharmacyMedicine(undefined);
        }}
        onConfirm={async () => {
          setShowLocationPermission(false);
          const target = pendingPharmacyMedicine ?? null;
          setPendingPharmacyMedicine(undefined);
          try {
            await requestLocation();
          } catch (err) {
            console.warn("Location request failed:", err);
          }
          setPharmacyFinderMedicine(target);
        }}
        title="Enable Location Services"
        description="Allow Dawa Lens to access your device location to discover the nearest NDA-licensed pharmacies in Uganda and display real-time walking and driving routes."
        icon={Navigation}
        permissionName="Location"
      />
    </div>
  );
}
