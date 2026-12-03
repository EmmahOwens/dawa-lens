import { Capacitor, registerPlugin } from "@capacitor/core";

export interface NativeCrashlyticsPlugin {
  log(options: { message: string }): Promise<void>;
  setCustomKey(options: { key: string; value: string | number | boolean }): Promise<void>;
  setUserId(options: { userId: string }): Promise<void>;
  recordException(options: {
    message: string;
    name?: string;
    stack?: string;
    source?: string;
  }): Promise<void>;
  setCrashlyticsCollectionEnabled(options: { enabled: boolean }): Promise<void>;
  forceTestCrash(options?: { delayMs?: number }): Promise<void>;
}

const NativeCrashlytics = registerPlugin<NativeCrashlyticsPlugin>("NativeCrashlytics");

const isAndroidNative = () =>
  Capacitor.isNativePlatform() && Capacitor.getPlatform() === "android";

/**
 * Safe JS wrapper for Android Firebase Crashlytics.
 * All methods gracefully no-op on web or if the native bridge is unavailable.
 */
export const crashlytics = {
  log: async (message: string): Promise<void> => {
    if (!isAndroidNative()) return;
    try {
      await NativeCrashlytics.log({ message });
    } catch {
      // Ignore bridge failures to never cascade errors
    }
  },

  setCustomKey: async (key: string, value: string | number | boolean): Promise<void> => {
    if (!isAndroidNative()) return;
    try {
      await NativeCrashlytics.setCustomKey({ key, value });
    } catch {
      // Ignore bridge failures
    }
  },

  setUserId: async (userId: string): Promise<void> => {
    if (!isAndroidNative()) return;
    try {
      await NativeCrashlytics.setUserId({ userId });
    } catch {
      // Ignore bridge failures
    }
  },

  recordError: async (error: unknown, source?: string): Promise<void> => {
    if (!isAndroidNative()) return;
    try {
      if (error instanceof Error) {
        await NativeCrashlytics.recordException({
          name: error.name || "Error",
          message: error.message || String(error),
          stack: error.stack,
          source,
        });
      } else {
        await NativeCrashlytics.recordException({
          name: "NonErrorRejection",
          message: typeof error === "string" ? error : JSON.stringify(error) ?? String(error),
          source,
        });
      }
    } catch {
      // Ignore bridge failures
    }
  },

  setCollectionEnabled: async (enabled: boolean): Promise<void> => {
    if (!isAndroidNative()) return;
    try {
      await NativeCrashlytics.setCrashlyticsCollectionEnabled({ enabled });
    } catch {
      // Ignore bridge failures
    }
  },

  forceTestCrash: async (delayMs = 250): Promise<void> => {
    if (!isAndroidNative()) return;
    await NativeCrashlytics.forceTestCrash({ delayMs });
  },
};

export { NativeCrashlytics };

