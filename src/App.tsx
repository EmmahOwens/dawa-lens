import { useEffect, useRef, useCallback, Suspense } from "react";
import { MotionConfig } from "framer-motion";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { Route, Routes, Navigate, Outlet, useLocation } from "react-router-dom";
import { lazyWithRetry } from "@/lib/lazyWithRetry";
import { Toaster } from "@/components/ui/sonner";
import { TooltipProvider } from "@/components/ui/tooltip";
import { AppProvider, useApp } from "@/contexts/AppContext";
import { checkMissedDoses } from "@/services/reminderService";
import AppShell from "@/components/AppShell";
import { preloadOCRModel } from "@/services/visionService";
import { deferToIdle } from "@/lib/idleCallback";
import { initLifecycle, hasNetwork } from "@/lib/appLifecycle";
import { ThemeProvider } from "@/components/ThemeProvider";
import DawaGPT from "@/components/DawaGPT";
import DawaGPTOfflineModal from "@/components/DawaGPTOfflineModal";
import SplashScreen from "@/components/SplashScreen";
import PageLoader from "@/components/PageLoader";
import PageTransition from "@/components/PageTransition";
import ErrorBoundary from "@/components/ErrorBoundary";
import { NotificationHandler } from "@/components/NotificationHandler";
import { warmUpApi } from "@/services/api";

// Lazy load pages with automatic retry resilience on deployment changes
const Dashboard = lazyWithRetry(() => import("@/pages/Dashboard"), "Dashboard");
const ScanPage = lazyWithRetry(() => import("@/pages/ScanPage"), "ScanPage");
const ResultsPage = lazyWithRetry(() => import("@/pages/ResultsPage"), "ResultsPage");
const MedicineInfoPage = lazyWithRetry(() => import("@/pages/MedicineInfoPage"), "MedicineInfoPage");
const AddReminderPage = lazyWithRetry(() => import("@/pages/AddReminderPage"), "AddReminderPage");
const RemindersPage = lazyWithRetry(() => import("@/pages/RemindersPage"), "RemindersPage");
const HistoryPage = lazyWithRetry(() => import("@/pages/HistoryPage"), "HistoryPage");
const SettingsPage = lazyWithRetry(() => import("@/pages/SettingsPage"), "SettingsPage");
const AuthPage = lazyWithRetry(() => import("@/pages/AuthPage"), "AuthPage");
const NotFound = lazyWithRetry(() => import("@/pages/NotFound"), "NotFound");
const InteractionsPage = lazyWithRetry(() => import("@/pages/InteractionsPage"), "InteractionsPage");
const VerifyEmailPage = lazyWithRetry(() => import("@/pages/VerifyEmailPage"), "VerifyEmailPage");
const OnboardingPage = lazyWithRetry(() => import("@/pages/OnboardingPage"), "OnboardingPage");
const WelcomePage = lazyWithRetry(() => import("@/pages/WelcomePage"), "WelcomePage");
const FamilyHubPage = lazyWithRetry(() => import("@/pages/FamilyHubPage"), "FamilyHubPage");
const TravelCompanionPage = lazyWithRetry(() => import("@/pages/TravelCompanionPage"), "TravelCompanionPage");
const WellnessPage = lazyWithRetry(() => import("@/pages/WellnessPage"), "WellnessPage");
const ReportPage = lazyWithRetry(() => import("@/pages/ReportPage"), "ReportPage");
const MedVaultPage = lazyWithRetry(() => import("@/pages/MedVaultPage"), "MedVaultPage");
const MedicationsPage = lazyWithRetry(() => import("@/pages/MedicationsPage"), "MedicationsPage");
const queryClient = new QueryClient();

// A wrapper to enforce onboarding redirect
function ProtectedRoute({ children }: { children: React.ReactNode }) {
  const { isLoggedIn, needsOnboarding, hasSeenWelcome, isInitializing } =
    useApp();
  const location = useLocation();

  if (isInitializing) {
    return <SplashScreen />;
  }

  if (!isLoggedIn) {
    if (!hasSeenWelcome) return <Navigate to="/welcome" replace />;
    return <Navigate to="/auth" replace />;
  }

  if (needsOnboarding) {
    return <Navigate to="/onboarding" replace />;
  }

  return <>{children}</>;
}

// A wrapper to enforce authentication redirect for onboarding
function OnboardingRoute({ children }: { children: React.ReactNode }) {
  const { isLoggedIn, needsOnboarding, isInitializing } = useApp();
  if (isInitializing) return <SplashScreen />;
  if (!isLoggedIn) return <Navigate to="/auth" replace />;
  if (!needsOnboarding) return <Navigate to="/" replace />;
  return <>{children}</>;
}

import { usePatientScope } from "@/hooks/usePatientScope";
import { useMoodTheme } from "@/hooks/useMoodTheme";
import { useNativeExperience } from "@/hooks/useNativeExperience";

function DawaGPTRoot() {
  const { isDawaGPTOfflineModalOpen, setIsDawaGPTOfflineModalOpen } = useApp();
  return (
    <>
      <DawaGPT />
      <DawaGPTOfflineModal
        isOpen={isDawaGPTOfflineModalOpen}
        onClose={() => setIsDawaGPTOfflineModalOpen(false)}
      />
    </>
  );
}

const AppContent = () => {
  const {
    logDose,
    isInitializing,
  } = useApp();
  const { scopedReminders, scopedDoseLogs } = usePatientScope();
  useMoodTheme();
  useNativeExperience();
  const lastMissedCheckRef = useRef<number>(0);

  const runMissedDoseReconciliation = useCallback(() => {
    if (!scopedReminders.some((r) => r.enabled)) {
      return;
    }
    const now = Date.now();
    // 10-minute cooldown to prevent repeating reconciliation loops when doseLogs change
    if (now - lastMissedCheckRef.current < 10 * 60 * 1000) {
      return;
    }
    lastMissedCheckRef.current = now;
    checkMissedDoses(scopedReminders, scopedDoseLogs, logDose);
  }, [scopedReminders, scopedDoseLogs, logDose]);

  useEffect(() => {
    if (isInitializing) return;

    runMissedDoseReconciliation();

    const handleVisibilityChange = () => {
      if (document.visibilityState === "visible") {
        runMissedDoseReconciliation();
      }
    };
    document.addEventListener("visibilitychange", handleVisibilityChange);
    window.addEventListener("focus", handleVisibilityChange);
    const intervalId = setInterval(() => {
      runMissedDoseReconciliation();
    }, 15 * 60 * 1000);

    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.removeEventListener("focus", handleVisibilityChange);
      clearInterval(intervalId);
    };
  }, [scopedReminders, scopedDoseLogs, logDose, isInitializing, runMissedDoseReconciliation]);

  return null;
};

const App = () => {
  const location = useLocation();

  useEffect(() => {
    const cleanup = initLifecycle();
    return () => {
      cleanup?.();
    };
  }, []);

  useEffect(() => {
    deferToIdle(preloadOCRModel);
    deferToIdle(() => {
      if (hasNetwork()) {
        warmUpApi();
      }
    });
  }, []);

  return (
    <ThemeProvider
      defaultTheme="system"
      storageKey="vite-ui-theme"
      attribute="class"
    >
      <QueryClientProvider client={queryClient}>
        <MotionConfig reducedMotion="user">
          <TooltipProvider>
            <AppProvider>
              <ErrorBoundary name="AppRoot" resetKey={location.pathname}>
                <AppContent />
                <NotificationHandler />
                <Toaster richColors closeButton position="top-center" />
                <ErrorBoundary name="DawaGPT">
                  <DawaGPTRoot />
                </ErrorBoundary>
                <Suspense fallback={<SplashScreen />}>
                  <Routes location={location}>
                    {/* Full-screen pages — no AppShell */}
                    <Route
                      path="/scan"
                      element={
                        <ProtectedRoute>
                          <PageTransition>
                            <ScanPage />
                          </PageTransition>
                        </ProtectedRoute>
                      }
                    />
                    <Route
                      path="/auth"
                      element={
                        <PageTransition>
                          <AuthPage />
                        </PageTransition>
                      }
                    />
                    <Route
                      path="/welcome"
                      element={
                        <PageTransition>
                          <WelcomePage />
                        </PageTransition>
                      }
                    />
                    <Route
                      path="/verify-email"
                      element={
                        <PageTransition>
                          <VerifyEmailPage />
                        </PageTransition>
                      }
                    />
                    <Route
                      path="/onboarding"
                      element={
                        <OnboardingRoute>
                          <PageTransition>
                            <OnboardingPage />
                          </PageTransition>
                        </OnboardingRoute>
                      }
                    />

                    {/* Layout route: all pages below share AppShell (bottom nav, sidebar) */}
                    <Route
                      element={
                        <ProtectedRoute>
                          <AppShell>
                            <ErrorBoundary name="ContentArea" resetKey={location.pathname}>
                              <Suspense fallback={<PageLoader />}>
                                <Outlet />
                              </Suspense>
                            </ErrorBoundary>
                          </AppShell>
                        </ProtectedRoute>
                      }
                    >
                      <Route path="/" element={<PageTransition><Dashboard /></PageTransition>} />
                      <Route path="/results" element={<PageTransition><ResultsPage /></PageTransition>} />
                      <Route path="/medicine/:name" element={<PageTransition><MedicineInfoPage /></PageTransition>} />
                      <Route path="/search" element={<PageTransition><MedicineInfoPage /></PageTransition>} />
                      <Route path="/reminders" element={<PageTransition><RemindersPage /></PageTransition>} />
                      <Route path="/reminders/new" element={<PageTransition><AddReminderPage /></PageTransition>} />
                      <Route path="/history" element={<PageTransition><HistoryPage /></PageTransition>} />
                      <Route path="/interactions" element={<PageTransition><InteractionsPage /></PageTransition>} />
                      <Route path="/family" element={<PageTransition><FamilyHubPage /></PageTransition>} />
                      <Route path="/travel" element={<PageTransition><TravelCompanionPage /></PageTransition>} />
                      <Route path="/wellness" element={<PageTransition><WellnessPage /></PageTransition>} />
                      <Route path="/report" element={<PageTransition><ReportPage /></PageTransition>} />
                      <Route path="/settings" element={<PageTransition><SettingsPage /></PageTransition>} />
                      <Route path="/medvault" element={<PageTransition><MedVaultPage /></PageTransition>} />
                      <Route path="/medications" element={<PageTransition><MedicationsPage /></PageTransition>} />
                      <Route path="*" element={<PageTransition><NotFound /></PageTransition>} />
                    </Route>
                  </Routes>
                </Suspense>
              </ErrorBoundary>
            </AppProvider>
          </TooltipProvider>
        </MotionConfig>
      </QueryClientProvider>
    </ThemeProvider>
  );
};

export default App;
