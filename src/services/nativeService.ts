export enum ImpactStyle {
  Heavy = "HEAVY",
  Medium = "MEDIUM",
  Light = "LIGHT",
}

export enum NotificationType {
  Success = "SUCCESS",
  Warning = "WARNING",
  Error = "ERROR",
}

const triggerWebVibrate = (pattern: number | number[]) => {
  try {
    if (typeof navigator !== "undefined" && typeof navigator.vibrate === "function") {
      navigator.vibrate(pattern);
    }
  } catch {
    // Non-fatal on browsers without vibration support
  }
};

/**
 * Unified service to handle device features on the web platform.
 */
export const NativeService = {
  haptics: {
    tap: async () => {
      triggerWebVibrate(10);
    },
    impact: async (style: ImpactStyle = ImpactStyle.Medium) => {
      triggerWebVibrate(
        style === ImpactStyle.Heavy ? 25 : style === ImpactStyle.Light ? 8 : 15
      );
    },
    heavy: async () => {
      triggerWebVibrate(25);
    },
    success: async () => {
      triggerWebVibrate([10, 40, 15]);
    },
    warn: async () => {
      triggerWebVibrate([15, 40, 15]);
    },
    error: async () => {
      triggerWebVibrate([25, 40, 25]);
    },
    selection: async () => {
      triggerWebVibrate(5);
    },
    gesture: async (_phase: "start" | "end" = "start") => {
      triggerWebVibrate(8);
    },
    notification: async (type: NotificationType) => {
      if (type === NotificationType.Error) triggerWebVibrate([25, 40, 25]);
      else if (type === NotificationType.Warning) triggerWebVibrate([15, 40, 15]);
      else triggerWebVibrate([10, 40, 15]);
    },
    vibrate: async () => {
      triggerWebVibrate(20);
    },
  },

  system: {
    setSystemBarsStyle: async (_options: {
      isDark: boolean;
      statusBarColor?: string;
      navigationBarColor?: string;
    }): Promise<void> => {},
    moveToBackground: async (): Promise<boolean> => false,
    getPerformanceProfile: async () => null,
    openNativeMaps: async (_options: {
      lat: number;
      lng: number;
      label?: string;
      mode?: "driving" | "walking" | "boda_boda";
      fallbackUrl?: string;
    }): Promise<boolean> => false,
  },

  preferences: {
    set: async (key: string, value: unknown) => {
      const strVal = typeof value === "string" ? value : JSON.stringify(value);
      try {
        localStorage.setItem(key, strVal);
      } catch (err) {
        console.warn("[NativeService] localStorage.setItem failed:", err);
      }
    },
    get: async (key: string) => {
      try {
        const raw = localStorage.getItem(key);
        if (raw !== null && raw !== undefined) {
          try {
            return JSON.parse(raw);
          } catch {
            return raw;
          }
        }
      } catch (err) {
        console.warn("[NativeService] localStorage.getItem failed:", err);
      }
      return null;
    },
    remove: async (key: string) => {
      try {
        localStorage.removeItem(key);
      } catch (err) {
        console.warn("[NativeService] localStorage.removeItem failed:", err);
      }
    },
    clear: async () => {
      try {
        localStorage.clear();
      } catch (err) {
        console.warn("[NativeService] localStorage.clear failed:", err);
      }
    },
  },

  device: {
    getInfo: async () => ({
      platform: "web" as const,
      operatingSystem: "unknown" as const,
    }),
    getBatteryInfo: async () => {
      try {
        const nav = navigator as Navigator & {
          getBattery?: () => Promise<{ level: number; charging: boolean }>;
        };
        if (typeof nav !== "undefined" && typeof nav.getBattery === "function") {
          const battery = await nav.getBattery();
          return { batteryLevel: battery.level, isCharging: battery.charging };
        }
      } catch {
        // Ignore battery API errors
      }
      return { batteryLevel: 1, isCharging: true };
    },
    getLanguageCode: async () => ({
      value:
        typeof navigator !== "undefined" && navigator.language
          ? navigator.language.split("-")[0]
          : "en",
    }),
  },

  dialog: {
    alert: async (title: string, message: string) => {
      window.alert(`${title}\n\n${message}`);
    },
    confirm: async (title: string, message: string) => ({
      value: window.confirm(`${title}\n\n${message}`),
    }),
    prompt: async (title: string, message: string) => {
      const res = window.prompt(`${title}\n\n${message}`);
      return { value: res || "", cancelled: res === null };
    },
  },

  requestBatteryOptimizationExemption: async (_forceOpenSettings = false) => {},
  openBatteryOptimizationSettings: async (): Promise<boolean> => false,
  openAutostartSettings: async (): Promise<boolean> => false,
  isBatteryOptimizationIgnored: async (): Promise<boolean> => true,
  canScheduleExactAlarms: async (): Promise<boolean> => true,
  openExactAlarmSettings: async (): Promise<boolean> => false,
  checkAllPermissions: async () => ({
    batteryIgnored: true,
    exactAlarmCanSchedule: true,
    notificationsEnabled: true,
    isFullyCompliant: true,
  }),
  getDeviceOemInfo: async () => ({
    manufacturer: "generic",
    brand: "generic",
    model: "web",
    isTranssion: false,
    isXiaomi: false,
    isSamsung: false,
    isHuawei: false,
    isOppoRealme: false,
    isOnePlus: false,
    isVivo: false,
    isAsus: false,
  }),
  startGuardianService: async (): Promise<boolean> => false,
  stopGuardianService: async (): Promise<boolean> => false,
  isGuardianServiceRunning: async (): Promise<boolean> => false,
  scheduleTestAlarm: async (_delaySeconds: number = 10): Promise<boolean> => false,
  openAppInfoSettings: async (): Promise<boolean> => false,
  openNotificationSettings: async (): Promise<boolean> => false,
  checkReadiness: async () => ({
    notificationsEnabled: true,
    channelBlocked: false,
    exactAlarmCanSchedule: true,
    batteryIgnored: true,
    status: "ready_exact" as const,
    isFullyCompliant: true,
  }),
};
