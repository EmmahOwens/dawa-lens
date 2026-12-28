import * as React from "react";
import { motion, AnimatePresence } from "framer-motion";
import * as DialogPrimitive from "@radix-ui/react-dialog";
import {
  Dialog,
  DialogTitle,
  DialogDescription,
  DialogPortal,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Trash2, ShieldCheck, AlertTriangle, ArrowRight } from "@/lib/icons";
import { cn } from "@/lib/utils";

// ─── Animation constants ───────────────────────────────────────────────────

const EDITORIAL_EASE = [0.22, 1, 0.36, 1] as const;

// ─── Props interface ───────────────────────────────────────────────────────

export interface ConfirmationDialogProps {
  /** Controls dialog visibility — parent owns this state */
  open: boolean;
  /** Called with false on cancel, overlay tap, or after confirm */
  onOpenChange: (open: boolean) => void;
  /** Dialog heading text */
  title: string;
  /** Body description text */
  description: string;
  /** Label for the confirm button. Defaults to "Confirm" */
  confirmLabel?: string;
  /** Label for the cancel button. Defaults to "Cancel" */
  cancelLabel?: string;
  /** Called when the confirm button is pressed */
  onConfirm: () => void | Promise<void>;
  /**
   * Optional list of items to display as a bulleted summary.
   * Used by the Clear All Data dialog to enumerate deleted data categories.
   */
  itemList?: string[];
  /**
   * Optional label rendered as a danger badge in the header.
   * e.g. "Irreversible" or "Permanent & Irreversible"
   */
  dangerBadgeLabel?: string;
  /** Optional custom mono eyebrow label */
  eyebrow?: string;
  /**
   * "default"  — standard destructive dialog (Delete Record)
   * "critical" — destructive-tinted header region (Clear All Data)
   * "approval" — calm clinical sapphire approval dialog
   * "warning"  — amber caution confirmation dialog
   */
  variant?: "default" | "critical" | "approval" | "warning";
}

// ─── Component ─────────────────────────────────────────────────────────────

export default function ConfirmationDialog({
  open,
  onOpenChange,
  title,
  description,
  confirmLabel = "Confirm",
  cancelLabel = "Cancel",
  onConfirm,
  itemList,
  dangerBadgeLabel,
  eyebrow,
  variant = "default",
}: ConfirmationDialogProps) {
  const prefersReduced =
    typeof window !== "undefined" && typeof window.matchMedia === "function"
      ? window.matchMedia("(prefers-reduced-motion: reduce)").matches
      : false;

  // Close dialog first (optimistic), then await the callback.
  // If onConfirm throws, the error propagates to the parent's existing try/catch.
  const handleConfirm = async () => {
    onOpenChange(false);
    await onConfirm();
  };

  const isApproval = variant === "approval";
  const isWarning = variant === "warning";
  const isCritical = variant === "critical";

  const resolvedEyebrow =
    eyebrow ??
    (isCritical
      ? "01 / IRREVERSIBLE ACTION"
      : isApproval
        ? "01 / APPROVAL"
        : isWarning
          ? "01 / CAUTION"
          : "01 / CONFIRM ACTION");

  const Icon = isApproval ? ShieldCheck : isWarning ? AlertTriangle : Trash2;
  const shellModifier = isApproval
    ? "ms-dialog-shell--approval"
    : isWarning
      ? "ms-dialog-shell--warning"
      : "ms-dialog-shell--error";

  const accentBarClass = isApproval
    ? "bg-primary"
    : isWarning
      ? "bg-amber-500"
      : "bg-destructive";

  const dotClass = isApproval
    ? "bg-primary"
    : isWarning
      ? "bg-amber-500"
      : "bg-destructive";

  const iconTileClass = isApproval
    ? "bg-primary/10 border-primary/20 text-primary"
    : isWarning
      ? "bg-amber-500/10 border-amber-500/20 text-amber-600 dark:text-amber-400"
      : "bg-destructive/[0.08] border-destructive/20 text-destructive";

  const dialogVariants = prefersReduced
    ? {
        hidden: { opacity: 0 },
        visible: { opacity: 1, transition: { duration: 0.01 } },
        exit: { opacity: 0, transition: { duration: 0.01 } },
      }
    : {
        hidden: { opacity: 0, scale: 0.96, y: 10 },
        visible: { opacity: 1, scale: 1, y: 0, transition: { duration: 0.24, ease: EDITORIAL_EASE } },
        exit: { opacity: 0, scale: 0.97, y: 4, transition: { duration: 0.14, ease: EDITORIAL_EASE } },
      };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogPortal>
        {/* Custom overlay with frosted blur */}
        <DialogPrimitive.Overlay className="fixed inset-0 z-[110] bg-black/55 backdrop-blur-md data-[state=open]:animate-in data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=open]:fade-in-0" />

        {/* Content shell — Radix positions this centered */}
        <DialogPrimitive.Content
          className={cn(
            "fixed left-[50%] top-[50%] z-[110] w-[calc(100%-2rem)] max-w-[400px] translate-x-[-50%] translate-y-[-50%]",
            "ms-dialog-shell p-0 overflow-hidden focus:outline-none",
            shellModifier,
          )}
        >
          <AnimatePresence>
            {open && (
              <motion.div
                key="confirmation-dialog-content"
                variants={dialogVariants}
                initial="hidden"
                animate="visible"
                exit="exit"
                className="relative z-[2]"
              >
                {/* Top semantic hairline */}
                <div className={cn("h-[3px] w-full", accentBarClass)} aria-hidden="true" />

                {/* ── Header region ── */}
                <div
                  className={cn(
                    "flex flex-col items-center text-center px-6 pt-6 pb-4",
                    isCritical && "bg-destructive/10",
                  )}
                >
                  {/* Mono status eyebrow */}
                  <div className="mb-4 inline-flex items-center gap-2">
                    <div className={cn("h-1.5 w-1.5 rounded-full shrink-0", dotClass)} aria-hidden="true" />
                    <span className="editorial-mono text-[10px] text-muted-foreground tracking-[0.16em]">
                      {resolvedEyebrow}
                    </span>
                  </div>

                  {/* Recessed glass icon tile */}
                  <div
                    className={cn(
                      "mb-3.5 flex h-12 w-12 items-center justify-center rounded-[15px] border",
                      iconTileClass,
                    )}
                  >
                    <Icon size={22} />
                  </div>

                  {/* Title */}
                  <DialogTitle className="text-[20px] font-semibold tracking-[-0.025em] leading-[1.18] text-foreground mb-2">
                    {title}
                  </DialogTitle>

                  {/* Danger badge — exact textContent preserved for contract tests */}
                  {dangerBadgeLabel && (
                    <span className="inline-flex items-center rounded-full bg-destructive/10 px-3 py-0.5 text-[10px] font-semibold uppercase tracking-[0.14em] text-destructive border border-destructive/25">
                      {dangerBadgeLabel}
                    </span>
                  )}
                </div>

                {/* ── Body region ── */}
                <div className="px-6 pt-1 pb-6 space-y-5">
                  {/* Description */}
                  <DialogDescription className="text-center text-[13px] text-muted-foreground leading-[1.55]">
                    {description}
                  </DialogDescription>

                  {/* Optional item list — li.textContent matches item string directly */}
                  {itemList && itemList.length > 0 && (
                    <ul className="rounded-[16px] border border-border/80 bg-secondary/45 divide-y divide-border/50 overflow-hidden">
                      {itemList.map((item) => (
                        <li
                          key={item}
                          className="flex items-center gap-2.5 px-4 py-2.5 text-[12.5px] font-medium text-foreground"
                        >
                          <Trash2
                            size={13}
                            aria-hidden="true"
                            className="shrink-0 text-destructive/70"
                          />
                          {item}
                        </li>
                      ))}
                    </ul>
                  )}

                  {/* ── Footer ── */}
                  <div className="flex flex-col gap-2.5 pt-1">
                    <Button
                      variant={isApproval ? "default" : "destructive"}
                      className={cn(
                        "w-full rounded-full font-semibold text-[13px] h-11 active:scale-[0.97] transition-transform",
                        isWarning && "bg-amber-600 hover:bg-amber-700 text-white",
                        isApproval && "pl-5 pr-1.5 flex items-center justify-between",
                      )}
                      onClick={handleConfirm}
                    >
                      <span>{confirmLabel}</span>
                      {isApproval && (
                        <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-primary shrink-0">
                          <ArrowRight size={14} />
                        </span>
                      )}
                    </Button>
                    <Button
                      variant="outline"
                      className="w-full rounded-full font-semibold text-[13px] h-11 border-border active:scale-[0.97] transition-transform"
                      onClick={() => onOpenChange(false)}
                    >
                      {cancelLabel}
                    </Button>
                  </div>
                </div>
              </motion.div>
            )}
          </AnimatePresence>
        </DialogPrimitive.Content>
      </DialogPortal>
    </Dialog>
  );
}
