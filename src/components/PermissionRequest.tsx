import React, { useEffect } from "react";
import { createPortal } from "react-dom";
import { motion, AnimatePresence } from "framer-motion";
import { LucideIcon, X, ArrowRight } from "@/lib/icons";
import { Button } from "@/components/ui/button";
import { NativeService, ImpactStyle } from "@/services/nativeService";

interface PermissionRequestProps {
  isOpen: boolean;
  onClose: () => void;
  onConfirm: () => void;
  title: string;
  description: string;
  icon: LucideIcon;
  permissionName: string;
}

const EDITORIAL_EASE = [0.22, 1, 0.36, 1] as const;

export default function PermissionRequest({
  isOpen,
  onClose,
  onConfirm,
  title,
  description,
  icon: Icon,
  permissionName,
}: PermissionRequestProps) {
  const prefersReduced =
    typeof window !== "undefined" && typeof window.matchMedia === "function"
      ? window.matchMedia("(prefers-reduced-motion: reduce)").matches
      : false;

  useEffect(() => {
    if (!isOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen) return null;

  const handleConfirm = () => {
    NativeService.haptics.impact(ImpactStyle.Heavy);
    onConfirm();
  };

  const modalContent = (
    <AnimatePresence>
      {isOpen && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={title}
          className="fixed inset-0 z-[100] flex items-center justify-center p-4 pointer-events-auto"
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: prefersReduced ? 0.01 : 0.18 }}
            onClick={onClose}
            className="fixed inset-0 bg-black/55 backdrop-blur-md"
          />

          <motion.div
            initial={prefersReduced ? { opacity: 1 } : { opacity: 0, scale: 0.96, y: 10 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={prefersReduced ? { opacity: 0 } : { opacity: 0, scale: 0.97, y: 6 }}
            transition={{ duration: prefersReduced ? 0.01 : 0.26, ease: EDITORIAL_EASE }}
            className="relative z-10 w-full max-w-[400px] ms-dialog-shell ms-dialog-shell--approval"
          >
            {/* Sapphire Jewel Editorial Header Band */}
            <div className="relative z-[2] ms-dialog-band--approval px-6 pt-6 pb-5 pr-14">
              <button
                type="button"
                onClick={onClose}
                aria-label="Close"
                className="absolute right-4 top-4 flex h-9 w-9 items-center justify-center rounded-full bg-white/10 text-white/80 hover:bg-white/20 hover:text-white transition-colors active:scale-95"
              >
                <X size={16} />
              </button>

              <div className="inline-flex items-center gap-2">
                <span className="h-1.5 w-1.5 rounded-full bg-sky-400 shrink-0" aria-hidden="true" />
                <span className="editorial-mono text-[10px] text-white/65 tracking-[0.16em]">
                  01 / PERMISSION
                </span>
              </div>

              <div className="mt-4 flex items-center gap-3.5">
                <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-[15px] bg-white/12 border border-white/20 text-white">
                  <Icon size={22} />
                </div>
                <h3 className="text-[20px] font-semibold tracking-[-0.025em] leading-[1.18] text-white">
                  {title}
                </h3>
              </div>
            </div>

            {/* Body & Actions */}
            <div className="relative z-[2] px-6 pt-5 pb-6">
              <p className="text-[13.5px] text-muted-foreground leading-[1.55] mb-6">
                {description}
              </p>

              <div className="flex flex-col gap-2.5">
                <Button
                  onClick={handleConfirm}
                  className="h-11 rounded-full pl-5 pr-1.5 text-[13px] font-semibold flex items-center justify-between active:scale-[0.97] transition-transform"
                >
                  <span>Allow {permissionName}</span>
                  <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-primary shrink-0">
                    <ArrowRight size={14} />
                  </span>
                </Button>
                <Button
                  variant="ghost"
                  onClick={onClose}
                  className="h-11 rounded-full text-[13px] text-muted-foreground font-semibold hover:bg-muted/60 active:scale-[0.97] transition-transform"
                >
                  Maybe later
                </Button>
              </div>

              <p className="mt-5 text-center editorial-mono text-[9.5px] text-muted-foreground/70 tracking-[0.16em]">
                NATIVE SYSTEM REQUEST FOLLOWS
              </p>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );

  return typeof document !== "undefined"
    ? createPortal(modalContent, document.body)
    : modalContent;
}
