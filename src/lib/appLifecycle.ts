/**
 * App Lifecycle Manager — tracks foreground/background state and network
 * connectivity on web using standard browser events.
 */
type LifecycleCallback = () => void;

interface ConnectionStatus {
  connected: boolean;
  connectionType: string;
}

let networkStatus: ConnectionStatus = {
  connected: typeof navigator !== "undefined" ? navigator.onLine : true,
  connectionType: "unknown",
};

const onForegroundCallbacks: LifecycleCallback[] = [];
const onNetworkChangeCallbacks: ((connected: boolean) => void)[] = [];

export function hasNetwork(): boolean {
  return networkStatus.connected;
}

export function onForeground(cb: LifecycleCallback): () => void {
  onForegroundCallbacks.push(cb);
  return () => {
    const idx = onForegroundCallbacks.indexOf(cb);
    if (idx !== -1) onForegroundCallbacks.splice(idx, 1);
  };
}

export function onNetworkChange(cb: (connected: boolean) => void): () => void {
  onNetworkChangeCallbacks.push(cb);
  return () => {
    const idx = onNetworkChangeCallbacks.indexOf(cb);
    if (idx !== -1) onNetworkChangeCallbacks.splice(idx, 1);
  };
}

export function initLifecycle(): () => void {
  networkStatus = {
    connected: typeof navigator !== "undefined" ? navigator.onLine : true,
    connectionType: "unknown",
  };

  const handleWebOnline = () => {
    const wasConnected = networkStatus.connected;
    networkStatus = { connected: true, connectionType: "unknown" };
    if (!wasConnected) {
      onNetworkChangeCallbacks.forEach((cb) => {
        try {
          cb(true);
        } catch (e) {
          console.warn("[Lifecycle] network callback error:", e);
        }
      });
    }
  };

  const handleWebOffline = () => {
    const wasConnected = networkStatus.connected;
    networkStatus = { connected: false, connectionType: "unknown" };
    if (wasConnected) {
      onNetworkChangeCallbacks.forEach((cb) => {
        try {
          cb(false);
        } catch (e) {
          console.warn("[Lifecycle] network callback error:", e);
        }
      });
    }
  };

  window.addEventListener("online", handleWebOnline);
  window.addEventListener("offline", handleWebOffline);

  let lastWebForegroundMs = Date.now();
  const fireWebForeground = () => {
    const now = Date.now();
    if (now - lastWebForegroundMs < 5000) return;
    lastWebForegroundMs = now;
    onForegroundCallbacks.forEach((cb) => {
      try {
        cb();
      } catch (e) {
        console.warn("[Lifecycle] foreground callback error:", e);
      }
    });
  };

  const handleVisibilityChange = () => {
    if (document.visibilityState === "visible") {
      fireWebForeground();
    }
  };

  const handleWindowFocus = () => {
    fireWebForeground();
  };

  document.addEventListener("visibilitychange", handleVisibilityChange);
  window.addEventListener("focus", handleWindowFocus);

  return () => {
    window.removeEventListener("online", handleWebOnline);
    window.removeEventListener("offline", handleWebOffline);
    document.removeEventListener("visibilitychange", handleVisibilityChange);
    window.removeEventListener("focus", handleWindowFocus);
    onForegroundCallbacks.length = 0;
    onNetworkChangeCallbacks.length = 0;
  };
}
