import type { CSSProperties } from "react";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { AlertCircle, XCircle, ShieldAlert, RefreshCw, ArrowRight } from "@/lib/icons";
import { motion } from "framer-motion";
import { cn } from "@/lib/utils";

interface ErrorDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description: string;
  type?: "critical" | "warning" | "error";
  actionText?: string;
  onAction?: () => void;
  code?: string;
  cancelText?: string;
}

const EDITORIAL_EASE = [0.22, 1, 0.36, 1] as const;

export default function ErrorDialog({
  open,
  onOpenChange,
  title,
  description,
  type = "error",
  actionText = "Try Again",
  onAction,
  code,
  cancelText = "Cancel",
}: ErrorDialogProps) {
  const prefersReduced =
    typeof window !== "undefined" && typeof window.matchMedia === "function"
      ? window.matchMedia("(prefers-reduced-motion: reduce)").matches
      : false;
  const isWarning = type === "warning";
  const Icon = type === "critical" ? ShieldAlert : isWarning ? AlertCircle : XCircle;
  const ActionIcon = /retry|try again|reload|sync/i.test(actionText) ? RefreshCw : ArrowRight;

  const eyebrow =
    type === "critical" ? "SYS // CRITICAL" : isWarning ? "SYS // WARNING" : "SYS // ERROR";
  const dotColor = isWarning ? "bg-amber-400" : "bg-rose-400";

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent
        className={cn(
          "ms-dialog-shell w-[calc(100%-2rem)] max-w-[410px] p-0 gap-0 border-0 overflow-hidden",
          isWarning ? "ms-dialog-shell--warning" : "ms-dialog-shell--error",
          "[&>button]:text-white/75 [&>button:hover]:bg-white/15 [&>button:hover]:text-white [&>button]:top-4 [&>button]:right-4 [&>button]:z-[4]",
        )}
      >
        {/* Editorial Jewel Header Band */}
        <div
          className={cn(
            "relative z-[2] px-6 pt-6 pb-5 pr-14",
            isWarning ? "ms-dialog-band--warning" : "ms-dialog-band--error",
          )}
        >
          <div className="flex items-center justify-between gap-3">
            <div className="inline-flex items-center gap-2">
              <span className={cn("h-1.5 w-1.5 rounded-full shrink-0", dotColor)} aria-hidden="true" />
              <span className="editorial-mono text-[10px] text-white/65 tracking-[0.16em]">
                {eyebrow}
              </span>
            </div>
          </div>

          <div className="mt-4 flex items-start gap-3.5">
            <motion.div
              initial={prefersReduced ? false : { opacity: 0, scale: 0.9 }}
              animate={{ opacity: 1, scale: 1 }}
              transition={{ duration: prefersReduced ? 0 : 0.28, ease: EDITORIAL_EASE }}
              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/10 border border-white/15 text-white"
            >
              <Icon size={20} />
            </motion.div>
            <DialogTitle className="text-[21px] font-semibold tracking-[-0.025em] leading-[1.15] text-white pt-1">
              {title}
            </DialogTitle>
          </div>
        </div>

        {/* Calm Editorial Body & Tactile Pill Actions */}
        <div className="relative z-[2] px-6 pt-5 pb-6 space-y-5">
          <div
            className="space-y-3 ms-dialog-stagger"
            style={{ "--ms-d": "40ms" } as CSSProperties}
          >
            <DialogDescription className="text-[13.5px] leading-[1.55] text-muted-foreground">
              {description}
            </DialogDescription>

            {code && (
              <div className="inline-flex items-center rounded-full border border-border/80 bg-secondary/70 px-3 py-1">
                <span className="editorial-mono text-[10px] text-muted-foreground tracking-[0.14em]">
                  CODE: {code}
                </span>
              </div>
            )}
          </div>

          <div
            className="flex flex-col gap-2.5 pt-1 ms-dialog-stagger"
            style={{ "--ms-d": "80ms" } as CSSProperties}
          >
            <Button
              variant={isWarning ? "default" : "destructive"}
              className={cn(
                "w-full h-11 rounded-full pl-5 pr-1.5 text-[13px] font-semibold flex items-center justify-between active:scale-[0.97] transition-transform",
                isWarning && "bg-amber-600 hover:bg-amber-700 text-white",
              )}
              onClick={() => {
                onAction?.();
                onOpenChange(false);
              }}
            >
              <span>{actionText}</span>
              <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-foreground shrink-0">
                <ActionIcon size={14} className={isWarning ? "text-amber-700" : "text-destructive"} />
              </span>
            </Button>

            <Button
              variant="outline"
              className="w-full h-11 rounded-full text-[13px] font-semibold border-border active:scale-[0.97] transition-transform"
              onClick={() => onOpenChange(false)}
            >
              {cancelText}
            </Button>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  );
}
