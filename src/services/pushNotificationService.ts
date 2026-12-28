import { arrayUnion, doc, updateDoc } from "firebase/firestore";
import { getMessaging, getToken, isSupported, onMessage, type MessagePayload } from "firebase/messaging";
import { getApp } from "firebase/app";
import { db } from "@/lib/firebase";
import { toast } from "sonner";
import { soundService } from "@/services/soundService";
import { isWithinQuietHours } from "@/lib/adherencePrefs";

const TOKEN_STORAGE_KEY = "dawa_web_fcm_token";
let cachedRegistration: ServiceWorkerRegistration | null = null;
let foregroundListenerAttached = false;

export interface WebPushStatus {
  supported: boolean;
  isIos: boolean;
  isStandalone: boolean;
  needsHomeScreenInstall: boolean;
  permission: NotificationPermission | "unsupported";
  swActive: boolean;
  vapidConfigured: boolean;
  tokenStored: boolean;
}

export function isIosDevice(): boolean {
  if (typeof navigator === "undefined") return false;
  const ua = navigator.userAgent || "";
  return /iPad|iPhone|iPod/.test(ua) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
}

export function isStandalonePwa(): boolean {
  if (typeof window === "undefined") return false;
  return (
    window.matchMedia?.("(display-mode: standalone)")?.matches === true ||
    (window.navigator as unknown as { standalone?: boolean }).standalone === true
  );
}

export async function registerAppServiceWorker(): Promise<ServiceWorkerRegistration | null> {
  if (typeof window === "undefined" || !("serviceWorker" in navigator)) return null;
  if (import.meta.env.DEV) return null;
  if (cachedRegistration) return cachedRegistration;
  try {
    const reg = await navigator.serviceWorker.register("/firebase-messaging-sw.js", {
      scope: "/",
      updateViaCache: "none",
    });
    if (reg.waiting) {
      reg.waiting.postMessage({ type: "SKIP_WAITING" });
    }
    reg.addEventListener("updatefound", () => {
      const installing = reg.installing;
      if (!installing) return;
      installing.addEventListener("statechange", () => {
        if (installing.state === "installed" && navigator.serviceWorker.controller) {
          installing.postMessage({ type: "SKIP_WAITING" });
        }
      });
    });
    void reg.update().catch(() => {});
    cachedRegistration = reg;
    return reg;
  } catch (err) {
    console.warn("[Push] Failed to register service worker:", err);
    return null;
  }
}

export async function getWebPushStatus(): Promise<WebPushStatus> {
  const isIos = isIosDevice();
  const isStandalone = isStandalonePwa();
  const supported =
    typeof window !== "undefined" &&
    "Notification" in window &&
    "serviceWorker" in navigator &&
    "PushManager" in window;
  const permission: NotificationPermission | "unsupported" =
    typeof window !== "undefined" && "Notification" in window
      ? Notification.permission
      : "unsupported";
  const vapidConfigured = Boolean(import.meta.env.VITE_FIREBASE_VAPID_KEY);
  let swActive = Boolean(cachedRegistration?.active);
  if (!swActive && typeof navigator !== "undefined" && "serviceWorker" in navigator) {
    try {
      const reg = await navigator.serviceWorker.getRegistration("/");
      swActive = Boolean(reg?.active);
    } catch {
      swActive = false;
    }
  }
  let tokenStored = false;
  try {
    tokenStored = Boolean(localStorage.getItem(TOKEN_STORAGE_KEY));
  } catch {
    tokenStored = false;
  }
  return {
    supported,
    isIos,
    isStandalone,
    needsHomeScreenInstall: isIos && !isStandalone,
    permission,
    swActive,
    vapidConfigured,
    tokenStored,
  };
}

function attachForegroundListener() {
  if (foregroundListenerAttached || typeof window === "undefined") return;
  foregroundListenerAttached = true;
  isSupported()
    .then((ok) => {
      if (!ok) return;
      const messaging = getMessaging(getApp());
      onMessage(messaging, (payload: MessagePayload) => {
        const title = payload.notification?.title || payload.data?.title || "Dawa Lens Reminder";
        const body = payload.notification?.body || payload.data?.body || "";
        const isCritical = payload.data?.type === "reminder" || payload.data?.type === "missed_alert";
        if (!isWithinQuietHours() || isCritical) {
          soundService.tryPlayForCategory(isCritical ? "medication" : "quotes");
        }
        toast.info(title, { description: body, duration: 10000 });
      });
    })
    .catch(() => {
      // ignore unsupported messaging environments
    });
}

/**
 * Registers push notifications after an explicit user gesture (e.g. clicking Enable in Settings).
 * Never call automatically on page load.
 */
export async function enableWebPushNotifications(userId: string | null): Promise<{
  ok: boolean;
  permission: NotificationPermission | "unsupported";
  token: string | null;
  reason?: string;
}> {
  if (typeof window === "undefined" || !("Notification" in window)) {
    return { ok: false, permission: "unsupported", token: null, reason: "unsupported" };
  }
  if (isIosDevice() && !isStandalonePwa()) {
    return {
      ok: false,
      permission: Notification.permission,
      token: null,
      reason: "ios_install_required",
    };
  }

  let permission = Notification.permission;
  if (permission === "default") {
    permission = await Notification.requestPermission();
  }
  if (permission !== "granted") {
    return { ok: false, permission, token: null, reason: "permission_denied" };
  }

  attachForegroundListener();
  const registration = (await registerAppServiceWorker()) ||
    (await navigator.serviceWorker?.getRegistration?.("/").catch(() => null)) ||
    null;

  const vapidKey = import.meta.env.VITE_FIREBASE_VAPID_KEY as string | undefined;
  if (!vapidKey || !registration) {
    return {
      ok: true,
      permission,
      token: null,
      reason: !vapidKey ? "vapid_not_configured" : "sw_not_ready",
    };
  }

  try {
    const supported = await isSupported();
    if (!supported) {
      return { ok: true, permission, token: null, reason: "fcm_unsupported" };
    }
    const messaging = getMessaging(getApp());
    const token = await getToken(messaging, {
      vapidKey,
      serviceWorkerRegistration: registration,
    });
    if (token) {
      try {
        localStorage.setItem(TOKEN_STORAGE_KEY, token);
      } catch {
        // ignore storage errors
      }
      if (userId) {
        await updateDoc(doc(db, "users", userId), {
          fcmTokens: arrayUnion(token),
          fcmUpdatedAt: new Date().toISOString(),
        }).catch((err) => {
          console.warn("[Push] Failed saving FCM token to Firestore:", err);
        });
      }
    }
    return { ok: true, permission, token: token || null };
  } catch (err) {
    console.warn("[Push] Failed to obtain FCM token:", err);
    return { ok: false, permission, token: null, reason: "token_error" };
  }
}

/**
 * Passive initializer for already-granted sessions (attaches foreground listener without prompting).
 */
export async function initPushNotifications(userId: string): Promise<string | null> {
  if (typeof window === "undefined") return null;
  await registerAppServiceWorker();
  if ("Notification" in window && Notification.permission === "granted") {
    attachForegroundListener();
    const vapidKey = import.meta.env.VITE_FIREBASE_VAPID_KEY as string | undefined;
    if (vapidKey && userId) {
      const stored = (() => {
        try {
          return localStorage.getItem(TOKEN_STORAGE_KEY);
        } catch {
          return null;
        }
      })();
      if (stored) return stored;
    }
  }
  return null;
}
