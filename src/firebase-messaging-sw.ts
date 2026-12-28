/// <reference lib="webworker" />
import { clientsClaim } from "workbox-core";
import { cleanupOutdatedCaches, precacheAndRoute, matchPrecache } from "workbox-precaching";
import { registerRoute, NavigationRoute } from "workbox-routing";
import { CacheFirst, StaleWhileRevalidate } from "workbox-strategies";
import { ExpirationPlugin } from "workbox-expiration";
import { initializeApp } from "firebase/app";
import { getMessaging, onBackgroundMessage } from "firebase/messaging/sw";

declare const self: ServiceWorkerGlobalScope & {
  __WB_MANIFEST: Array<{ url: string; revision: string | null }>;
};

void self.skipWaiting();
clientsClaim();
cleanupOutdatedCaches();
precacheAndRoute(self.__WB_MANIFEST || []);

// Offline SPA navigation fallback -> precached index.html or offline.html
registerRoute(
  new NavigationRoute(
    async () => {
      const cachedIndex = await matchPrecache("/index.html");
      if (cachedIndex) return cachedIndex;
      const cachedOffline = await matchPrecache("/offline.html");
      if (cachedOffline) return cachedOffline;
      return fetch("/index.html").catch(
        () => new Response("Offline — please reconnect to Dawa Lens.", { status: 503 })
      );
    },
    {
      denylist: [/^\/api\//, /^\/__/, /\.[a-zA-Z0-9]+$/],
    }
  )
);

// Cache notification chimes locally after first load
registerRoute(
  ({ url }) => url.pathname.startsWith("/notification_sounds/"),
  new CacheFirst({
    cacheName: "dawa-notification-sounds-v1",
    plugins: [new ExpirationPlugin({ maxEntries: 20, maxAgeSeconds: 60 * 60 * 24 * 90 })],
  })
);

// Cache Google Fonts stylesheets & webfonts
registerRoute(
  ({ url }) =>
    url.origin === "https://fonts.googleapis.com" ||
    url.origin === "https://fonts.gstatic.com",
  new StaleWhileRevalidate({
    cacheName: "dawa-fonts-v1",
    plugins: [new ExpirationPlugin({ maxEntries: 25, maxAgeSeconds: 60 * 60 * 24 * 60 })],
  })
);

// Firebase Cloud Messaging background push handler
const firebaseApp = initializeApp({
  apiKey: "AIzaSyC6oGg9qudi-L6umqGd9hoX-0OPvmTQHhU",
  authDomain: "dawalens.web.app",
  projectId: "medicine-d3ba2",
  storageBucket: "medicine-d3ba2.firebasestorage.app",
  messagingSenderId: "78961271210",
  appId: "1:78961271210:web:f3932e37f45259fbd28bd3",
});

try {
  const messaging = getMessaging(firebaseApp);
  onBackgroundMessage(messaging, (payload) => {
    const title = payload.notification?.title || payload.data?.title || "Dawa Lens Reminder";
    const body = payload.notification?.body || payload.data?.body || "You have a scheduled medication dose.";
    const reminderId = payload.data?.reminderId || "";
    const scheduledTime = payload.data?.scheduledTime || "";

    const options: NotificationOptions & {
      actions?: Array<{ action: string; title: string }>;
    } = {
      body,
      icon: "/assets/icons/icon-192.webp",
      badge: "/assets/icons/icon-96.webp",
      tag: payload.data?.tag || (reminderId ? `dawa_rem_${reminderId}` : "dawa_general"),
      data: {
        url: payload.data?.url || "/reminders",
        reminderId,
        scheduledTime,
      },
      actions: reminderId
        ? [
            { action: "take", title: "Mark Taken" },
            { action: "snooze", title: "Snooze" },
          ]
        : undefined,
    };

    self.registration.showNotification(title, options);
  });
} catch (err) {
  console.warn("[SW] FCM background messaging unavailable:", err);
}

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const data = (event.notification.data || {}) as {
    url?: string;
    reminderId?: string;
    scheduledTime?: string;
  };
  const params = new URLSearchParams();
  if (event.action) params.set("notifAction", event.action);
  if (data.reminderId) params.set("reminderId", data.reminderId);
  if (data.scheduledTime) params.set("scheduledTime", data.scheduledTime);
  const query = params.toString();
  const targetUrl = `${data.url || "/reminders"}${query ? `?${query}` : ""}`;

  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clientsArr) => {
      for (const client of clientsArr) {
        if ("focus" in client) {
          client.postMessage({ type: "DAWA_NOTIFICATION_ACTION", action: event.action, ...data });
          return client.focus();
        }
      }
      return self.clients.openWindow(targetUrl);
    })
  );
});

self.addEventListener("message", (event) => {
  if (event.data && event.data.type === "SKIP_WAITING") {
    self.skipWaiting();
  }
});
