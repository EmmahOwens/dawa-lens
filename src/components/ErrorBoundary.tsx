import React, { Component, ErrorInfo, ReactNode, type CSSProperties } from "react";
import { Button } from "@/components/ui/button";
import { AlertCircle, RefreshCw, Home } from "@/lib/icons";
import { isChunkLoadError, clearChunkReloadFlags } from "@/lib/lazyWithRetry";
import { cn } from "@/lib/utils";

interface Props {
  children?: ReactNode;
  fallback?: ReactNode;
  name?: string;
  /** When this value changes, the error state is automatically cleared.
   *  Pass `location.pathname` to reset errors on navigation. */
  resetKey?: string;
}

interface State {
  hasError: boolean;
  error: Error | null;
}

class ErrorBoundary extends Component<Props, State> {
  public state: State = {
    hasError: false,
    error: null,
  };

  public static getDerivedStateFromError(error: Error): State {
    return { hasError: true, error };
  }

  public componentDidCatch(error: Error, errorInfo: ErrorInfo) {
    console.error(`Uncaught error in ${this.props.name || "ErrorBoundary"}:`, error, errorInfo);

    if (isChunkLoadError(error)) {
      const lastReload = Number(sessionStorage.getItem("error_boundary_chunk_reload_ts") || 0);
      const now = Date.now();
      if (now - lastReload > 10000 && (typeof navigator === "undefined" || navigator.onLine)) {
        sessionStorage.setItem("error_boundary_chunk_reload_ts", String(now));
        clearChunkReloadFlags();
        window.location.reload();
      }
    }
  }

  public componentDidUpdate(prevProps: Props) {
    if (this.state.hasError && prevProps.resetKey !== this.props.resetKey) {
      this.setState({ hasError: false, error: null });
    }
  }

  private handleReset = () => {
    this.setState({ hasError: false, error: null });
    clearChunkReloadFlags();
    window.location.reload();
  };

  private handleGoHome = () => {
    this.setState({ hasError: false, error: null });
    clearChunkReloadFlags();
    window.location.href = "/";
  };

  public render() {
    if (this.state.hasError) {
      if (this.props.fallback) {
        return this.props.fallback;
      }

      const isChunk = isChunkLoadError(this.state.error);

      return (
        <div className="flex min-h-[420px] w-full flex-col items-center justify-center p-5 sm:p-8">
          <div
            className={cn(
              "relative ms-dialog-shell ms-dialog-rise w-full max-w-[430px] text-left",
              isChunk ? "ms-dialog-shell--approval" : "ms-dialog-shell--error",
            )}
          >
            {/* Editorial Jewel Header Band */}
            <div
              className={cn(
                "relative z-[2] px-6 pt-6 pb-5",
                isChunk ? "ms-dialog-band--approval" : "ms-dialog-band--error",
              )}
            >
              <div className="flex items-center justify-between gap-3">
                <div className="inline-flex items-center gap-2">
                  <span
                    className={cn(
                      "h-1.5 w-1.5 rounded-full shrink-0",
                      isChunk ? "bg-sky-400" : "bg-rose-400",
                    )}
                    aria-hidden="true"
                  />
                  <span className="editorial-mono text-[10px] text-white/65 tracking-[0.16em]">
                    {isChunk ? "01 / APP UPDATE" : "SYS // RUNTIME ERROR"}
                  </span>
                </div>
                <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/10 border border-white/15 text-white">
                  {isChunk ? <RefreshCw size={18} /> : <AlertCircle size={19} />}
                </div>
              </div>

              <h2 className="mt-4 text-[22px] font-semibold tracking-[-0.025em] leading-[1.15] text-white">
                {isChunk ? "New Version Available" : "Something went wrong"}
              </h2>
            </div>

            {/* Body & Actions */}
            <div className="relative z-[2] px-6 pt-5 pb-6 space-y-5">
              <p
                className="text-[13.5px] leading-[1.55] text-muted-foreground ms-dialog-stagger"
                style={{ "--ms-d": "40ms" } as CSSProperties}
              >
                {isChunk
                  ? "A fresh update of Dawa Lens was just deployed. Please reload the app to get the latest features."
                  : this.state.error?.message || "An unexpected error occurred while rendering this page."}
              </p>

              <div
                className="flex flex-col gap-2.5 pt-1 ms-dialog-stagger"
                style={{ "--ms-d": "80ms" } as CSSProperties}
              >
                <Button
                  onClick={this.handleReset}
                  variant={isChunk ? "default" : "destructive"}
                  className="w-full h-11 rounded-full pl-5 pr-1.5 text-[13px] font-semibold flex items-center justify-between active:scale-[0.97] transition-transform"
                >
                  <span>{isChunk ? "Update & Reload" : "Reload Application"}</span>
                  <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white shrink-0">
                    <RefreshCw size={14} className={isChunk ? "text-primary" : "text-destructive"} />
                  </span>
                </Button>

                <Button
                  variant="outline"
                  onClick={this.handleGoHome}
                  className="w-full h-11 rounded-full text-[13px] font-semibold gap-2 border-border active:scale-[0.97] transition-transform"
                >
                  <Home size={15} />
                  <span>Return to Dashboard</span>
                </Button>
              </div>

              {import.meta.env.DEV && this.state.error?.stack && (
                <div className="p-3.5 rounded-[14px] bg-secondary/60 border border-border/80 text-left overflow-auto max-h-40 no-scrollbar">
                  <p className="editorial-mono text-[9.5px] text-muted-foreground mb-1.5">
                    STACK TRACE (DEV ONLY)
                  </p>
                  <pre className="text-[10.5px] text-destructive font-mono whitespace-pre-wrap leading-relaxed">
                    {this.state.error.stack}
                  </pre>
                </div>
              )}
            </div>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}

export default ErrorBoundary;
