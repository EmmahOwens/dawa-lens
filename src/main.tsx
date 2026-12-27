import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import App from "./App.tsx";
import "./index.css";
import "./lib/i18n";
import { initTheme } from "./hooks/useTheme";
import { registerAppServiceWorker } from "./services/pushNotificationService";

// Global handler for Vite dynamic import chunk loading failures after new deployments
if (typeof window !== "undefined") {
  window.addEventListener("vite:preloadError", (event) => {
    console.warn("Vite dynamic chunk preload failed. Refreshing for latest version...", event);
    event.preventDefault();
    const lastReload = Number(sessionStorage.getItem("vite_preload_reload_ts") || 0);
    const now = Date.now();
    // Prevent rapid reload loops (allow at most once every 10 seconds)
    if (now - lastReload > 10000 && navigator.onLine) {
      sessionStorage.setItem("vite_preload_reload_ts", String(now));
      window.location.reload();
    }
  });

  window.addEventListener("unhandledrejection", (event) => {
    console.warn("[GlobalSafety] Unhandled promise rejection intercepted:", event.reason);
  });

  window.addEventListener("error", (event) => {
    if (event.error) {
      console.error("[GlobalSafety] Uncaught window error:", event.error);
    }
  });
}

// Apply persisted theme before React renders to prevent flash
initTheme();
void registerAppServiceWorker();

createRoot(document.getElementById("root")!).render(
  <BrowserRouter>
    <App />
  </BrowserRouter>
);
