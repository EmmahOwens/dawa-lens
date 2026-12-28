import { useState, useEffect, useCallback, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { motion, AnimatePresence } from "framer-motion";
import {
  Trash2,
  Moon,
  Lock,
  User,
  Mail,
  Database,
  CheckCircle2,
  ShieldCheck,
  ShieldAlert,
  RefreshCw,
  Smartphone,
  Clock,
  Zap,
  ExternalLink,
  Play,
  ChevronDown,
  Sparkles,
  Droplets,
  Eye,
  Heart,
  Activity,
  ArrowRight,
  LogOut,
  Calendar,
  Upload,
  Plus,
} from "@/lib/icons";
import { toast as sonnerToast } from "sonner";
import { soundService } from "@/services/soundService";
import {
  getMovementQuote,
  getMindfulnessQuote,
  getNutritionQuote,
  getEyeRestQuote,
  getOutdoorResetQuote,
  getWindDownQuote,
  getHydrationQuote,
} from "@/services/quotesService";
import { Switch } from "@/components/ui/switch";
import { Button } from "@/components/ui/button";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useApp } from "@/contexts/AppContext";
import { useToast } from "@/hooks/use-toast";
import { useTranslation } from "react-i18next";
import { ThemeToggle } from "@/components/ThemeToggle";
import { useMoodTheme, MOOD_THEME_META, type MoodLevel } from "@/hooks/useMoodTheme";
import ConfirmationDialog from "@/components/ConfirmationDialog";
import { NativeService } from "@/services/nativeService";
import { NotificationSoundSettings } from "@/components/settings/NotificationSoundSettings";
import { ProfileAndBackupSection } from "@/components/settings/ProfileAndBackupSection";
import { getAdherencePrefs, saveAdherencePrefs, type AdherencePrefs } from "@/lib/adherencePrefs";
import {
  enableWebPushNotifications,
  getWebPushStatus,
  type WebPushStatus,
} from "@/services/pushNotificationService";
import {
  SPECIAL_DAY_REGION_OPTIONS,
  getSpecialDayPrefs,
  parseIcsCalendar,
  saveSpecialDayPrefs,
  type SpecialDayPrefs,
  type SpecialDayRegion,
} from "@/services/specialDaysService";
import {
  EDITORIAL_EASE,
  EditorialEyebrow,
} from "@/components/editorial/EditorialPrimitives";

type OemGuideKey = "transsion" | "xiaomi" | "samsung" | "standard";

const OEM_GUIDE_OPTIONS: Record<
  OemGuideKey,
  { label: string; intro: string; steps: string[] }
> = {
  transsion: {
    label: "Infinix / Tecno (XOS)",
    intro: "Keep offline dose alarms reliable inside Phone Master and Power Marathon:",
    steps: [
      "Open Auto-Start Settings and switch Dawa Lens ON inside Phone Master > Auto-start management.",
      "Open Recent Apps, swipe up and hold, then tap the Padlock above Dawa Lens to keep it pinned.",
      "In Settings > Battery Lab > Advanced Settings, turn OFF Screen off push block.",
    ],
  },
  xiaomi: {
    label: "Xiaomi / Redmi (HyperOS)",
    intro: "Prevent MIUI/HyperOS battery savers from delaying scheduled doses:",
    steps: [
      "Set Battery Saver to No restrictions under App info > Dawa Lens.",
      "Enable Autostart inside Security > Permissions > Autostart.",
      "Lock Dawa Lens in Recent Apps using the padlock icon.",
    ],
  },
  samsung: {
    label: "Samsung (One UI)",
    intro: "Exclude Dawa Lens from adaptive sleeping apps:",
    steps: [
      "Open Device care > Battery > Background usage limits > Never sleeping apps and add Dawa Lens.",
      "Set App info > Battery to Unrestricted.",
      "Confirm Alarms & reminders permission is allowed.",
    ],
  },
  standard: {
    label: "Standard Android",
    intro: "Keep scheduled medication reminders punctual during deep sleep:",
    steps: [
      "Select Unrestricted or No restrictions under App info > Battery.",
      "Verify exact Alarms & reminders permission is enabled.",
      "Keep Dawa Lens notification channels unmuted.",
    ],
  },
};

type WellnessTouchpointKey =
  | "hydration"
  | "movement"
  | "nutrition"
  | "eyerest"
  | "mindfulness"
  | "winddown";

const WELLNESS_TOUCHPOINTS: {
  key: WellnessTouchpointKey;
  window: string;
  label: string;
  benefit: string;
  category: "hydration" | "quotes";
  icon: typeof Droplets;
  accentClass: string;
  buildQuote: () => { title: string; body: string };
}[] = [
  {
    key: "hydration",
    window: "08:00 & 18:00",
    label: "Hydration & Metabolism",
    benefit: "Supports kidney clearance and smooth tablet dissolution twice daily.",
    category: "hydration",
    icon: Droplets,
    accentClass: "text-teal-600 dark:text-teal-400 bg-teal-500/10 border-teal-500/20",
    buildQuote: () => ({ title: "Hydration Reminder", body: getHydrationQuote(new Date(), 0) }),
  },
  {
    key: "movement",
    window: "10:00",
    label: "Movement & Posture",
    benefit: "Brief spinal decompression and gentle circulation reset mid-morning.",
    category: "quotes",
    icon: Activity,
    accentClass: "text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20",
    buildQuote: () => ({ title: "Posture & Movement Break", body: getMovementQuote() }),
  },
  {
    key: "nutrition",
    window: "12:00",
    label: "Balanced Fuel & Nutrition",
    benefit: "Protects stomach lining and keeps midday energy steady alongside doses.",
    category: "quotes",
    icon: Sparkles,
    accentClass: "text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/20",
    buildQuote: () => ({ title: "Balanced Fuel & Nutrition", body: getNutritionQuote() }),
  },
  {
    key: "eyerest",
    window: "14:00",
    label: "20-20-20 Eye Rest",
    benefit: "Relaxes ciliary eye muscles and reduces afternoon screen strain.",
    category: "quotes",
    icon: Eye,
    accentClass: "text-primary bg-primary/10 border-primary/20",
    buildQuote: () => ({ title: "20-20-20 Eye Rest Break", body: getEyeRestQuote() }),
  },
  {
    key: "mindfulness",
    window: "16:00",
    label: "Mindful Breath & Reset",
    benefit: "4-7-8 breathing cue and fresh air pause to regulate daily stress.",
    category: "quotes",
    icon: Zap,
    accentClass: "text-indigo-600 dark:text-indigo-400 bg-indigo-500/10 border-indigo-500/20",
    buildQuote: () => ({
      title: "Mindful Breath & Daylight Reset",
      body: `${getMindfulnessQuote()} ${getOutdoorResetQuote()}`,
    }),
  },
  {
    key: "winddown",
    window: "21:30",
    label: "Wind-Down & Sleep",
    benefit: "Gentle screen-dimming reminder and overnight recovery preparation.",
    category: "quotes",
    icon: Moon,
    accentClass: "text-slate-600 dark:text-slate-300 bg-slate-500/10 border-slate-500/20",
    buildQuote: () => ({ title: "Wind-Down & Sleep Preparation", body: getWindDownQuote() }),
  },
];

function AdaptiveMoodThemeCard() {
  const { toast } = useToast();
  const { moodThemeEnabled, setMoodThemeEnabled, moodMeta } = useMoodTheme();

  return (
    <div className="space-y-3.5">
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <div className="ms-med-tile w-10 h-10 bg-primary/10 border border-primary/20 text-primary flex items-center justify-center shrink-0">
            <Sparkles size={17} />
          </div>
          <div className="min-w-0">
            <div className="flex items-center gap-2 flex-wrap">
              <h3 className="text-[14.5px] font-medium text-foreground">Adaptive Mood Theme</h3>
              {moodThemeEnabled && moodMeta && (
                <span className="inline-flex items-center gap-1.5 text-[9.5px] font-semibold uppercase tracking-wider px-2.5 py-0.5 rounded-full bg-primary/10 text-primary border border-primary/20">
                  <span className={`w-1.5 h-1.5 rounded-full ${moodMeta.swatchClass}`} />
                  <span>{moodMeta.themeName}</span>
                </span>
              )}
            </div>
            <p className="text-[11.5px] text-muted-foreground mt-0.5">
              {moodThemeEnabled
                ? moodMeta
                  ? `Synced with today's "${moodMeta.label}" mood check-in`
                  : "Adapts UI surfaces softly to your daily mood check-in"
                : "Using standard Dawa Lens palette"}
            </p>
          </div>
        </div>
        <Switch
          id="adaptive-mood-theme-switch"
          aria-label="Toggle adaptive mood theme"
          checked={moodThemeEnabled}
          onCheckedChange={(enabled) => {
            setMoodThemeEnabled(enabled);
            toast({
              title: enabled ? "Adaptive Mood Theme Enabled" : "Adaptive Mood Theme Disabled",
              description: enabled
                ? "UI colors will adapt to your daily mood check-in."
                : "Restored standard Dawa Lens theme colors.",
            });
          }}
        />
      </div>

      <div className="flex items-center gap-1.5">
        {([1, 2, 3, 4, 5] as MoodLevel[]).map((level) => {
          const info = MOOD_THEME_META[level];
          const isActive = moodThemeEnabled && moodMeta?.val === level;
          return (
            <div
              key={level}
              className={`flex-1 flex items-center justify-center gap-1.5 py-1.5 px-2 rounded-full border text-[10px] font-medium transition-colors ${
                isActive
                  ? "bg-primary/10 border-primary/35 text-primary"
                  : "bg-secondary/45 border-border/50 text-muted-foreground"
              }`}
            >
              <span className={`w-2 h-2 rounded-full shrink-0 ${info.swatchClass}`} />
              <span className="truncate">{info.label}</span>
            </div>
          );
        })}
      </div>
    </div>
  );
}

export default function SettingsPage() {
  const navigate = useNavigate();
  const {
    storageMode,
    clearAllData,
    isLoggedIn,
    logoutUser,
    userProfile,
    updateUserProfile,
    medicines,
    reminders,
    doseLogs,
    wellnessLogs,
    patients,
    rememberMe,
    setRememberMe,
    syncNow,
    lastSyncTimestamp,
    isOnline,
    pendingOfflineOps,
  } = useApp();
  const [isSyncingNow, setIsSyncingNow] = useState(false);
  const { toast } = useToast();
  const { t } = useTranslation();
  const [clearDialogOpen, setClearDialogOpen] = useState(false);
  const [batteryExempt, setBatteryExempt] = useState<boolean | null>(null);
  const [isCheckingBattery, setIsCheckingBattery] = useState(false);
  const batteryTimersRef = useRef<NodeJS.Timeout[]>([]);

  const [oemInfo, setOemInfo] = useState<{
    brand: string;
    manufacturer: string;
    isTranssion: boolean;
    isXiaomi: boolean;
    isSamsung: boolean;
  } | null>(null);
  const [selectedOemGuide, setSelectedOemGuide] = useState<OemGuideKey>("transsion");
  const [showOemGuidance, setShowOemGuidance] = useState(false);
  const [selectedTouchpoint, setSelectedTouchpoint] = useState<WellnessTouchpointKey>("hydration");
  const [guardianActive, setGuardianActive] = useState(false);
  const [exactAlarmsAllowed, setExactAlarmsAllowed] = useState(true);
  const [testCountdown, setTestCountdown] = useState<number | null>(null);
  const testTimerRef = useRef<NodeJS.Timeout | null>(null);
  const [adherencePrefs, setAdherencePrefsState] = useState<AdherencePrefs>(() => getAdherencePrefs());
  const [pushStatus, setPushStatus] = useState<WebPushStatus | null>(null);
  const [installPromptEvent, setInstallPromptEvent] = useState<any>(null);
  const [isEnablingPush, setIsEnablingPush] = useState(false);

  const updateAdherencePrefs = (partial: Partial<AdherencePrefs>) => {
    const next = saveAdherencePrefs(partial);
    setAdherencePrefsState(next);
  };

  useEffect(() => {
    void getWebPushStatus().then(setPushStatus);
    const onBeforeInstall = (e: Event) => {
      e.preventDefault();
      setInstallPromptEvent(e);
    };
    window.addEventListener("beforeinstallprompt", onBeforeInstall);
    return () => window.removeEventListener("beforeinstallprompt", onBeforeInstall);
  }, []);

  const checkBatteryStatus = useCallback(async () => {
    const isIgnored = await NativeService.isBatteryOptimizationIgnored();
    setBatteryExempt(isIgnored);
    return isIgnored;
  }, []);

  const fetchReliabilityData = useCallback(async () => {
    // Native Android reliability settings are not applicable on web.
  }, []);

  useEffect(() => {
    let isMounted = true;
    checkBatteryStatus();
    fetchReliabilityData();

    const onFocus = () => {
      if (isMounted) {
        checkBatteryStatus();
        fetchReliabilityData();
      }
    };
    window.addEventListener("focus", onFocus);
    document.addEventListener("visibilitychange", onFocus);

    return () => {
      isMounted = false;
      window.removeEventListener("focus", onFocus);
      document.removeEventListener("visibilitychange", onFocus);
      batteryTimersRef.current.forEach(clearTimeout);
      if (testTimerRef.current) clearInterval(testTimerRef.current);
    };
  }, [checkBatteryStatus, fetchReliabilityData]);

  const handleTestAlarm = async () => {
    if (testCountdown !== null) return;
    toast({
      title: "Test Alarm (Android Native)",
      description:
        "On Android, this schedules an authoritative native alarm for 10 seconds to verify lockscreen/background wakeups.",
    });
  };

  const handlePreviewSelectedTouchpoint = () => {
    const touchpoint =
      WELLNESS_TOUCHPOINTS.find((tp) => tp.key === selectedTouchpoint) || WELLNESS_TOUCHPOINTS[0];
    const sample = touchpoint.buildQuote();
    soundService.tryPlayForCategory(touchpoint.category);
    sonnerToast.info(sample.title, {
      description: sample.body,
      duration: 5000,
    });
  };

  const [specialDayPrefs, setSpecialDayPrefs] = useState<SpecialDayPrefs>(() => getSpecialDayPrefs());
  const [newEventTitle, setNewEventTitle] = useState("");
  const [newEventDate, setNewEventDate] = useState("");
  const icsInputRef = useRef<HTMLInputElement | null>(null);

  const updateSpecialDayPrefs = (next: SpecialDayPrefs) => {
    setSpecialDayPrefs(next);
    saveSpecialDayPrefs(next);
  };

  const handleImportIcs = async (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    try {
      const text = await file.text();
      const imported = parseIcsCalendar(text);
      if (imported.length === 0) {
        sonnerToast.warning("No calendar events found in this .ics file.");
        return;
      }
      const existingKeys = new Set(
        specialDayPrefs.customEvents.map((e) => `${e.title.toLowerCase()}-${e.month}-${e.day}`)
      );
      const uniqueNew = imported.filter(
        (e) => !existingKeys.has(`${e.title.toLowerCase()}-${e.month}-${e.day}`)
      );
      updateSpecialDayPrefs({
        ...specialDayPrefs,
        customEvents: [...specialDayPrefs.customEvents, ...uniqueNew],
      });
      sonnerToast.success(`Imported ${uniqueNew.length} local calendar event${uniqueNew.length === 1 ? "" : "s"}.`);
    } catch {
      sonnerToast.error("Could not read that .ics calendar file.");
    }
  };

  const handleAddCustomDate = () => {
    const title = newEventTitle.trim();
    if (!title || !newEventDate) return;
    const parts = newEventDate.split("-");
    if (parts.length < 3) return;
    const month = Number(parts[1]);
    const day = Number(parts[2]);
    if (!month || !day) return;
    updateSpecialDayPrefs({
      ...specialDayPrefs,
      customEvents: [
        ...specialDayPrefs.customEvents,
        { id: `custom-${Date.now()}`, title, month, day, emoji: "📅" },
      ],
    });
    setNewEventTitle("");
    setNewEventDate("");
  };

  const handleRemoveCustomDate = (id: string) => {
    updateSpecialDayPrefs({
      ...specialDayPrefs,
      customEvents: specialDayPrefs.customEvents.filter((e) => e.id !== id),
    });
  };

  const handleConfigureAutostart = async () => {
    toast({
      title: "Opening Auto-Start Settings",
      description:
        "Enable 'Auto-start' / 'Secondary launch' for Dawa Lens so reminders ring when the app is killed.",
    });
    const launched = await NativeService.openAutostartSettings();
    if (!launched) {
      await NativeService.openBatteryOptimizationSettings();
    }
  };

  const handleConfigureBattery = async () => {
    setIsCheckingBattery(true);
    batteryTimersRef.current.forEach(clearTimeout);
    batteryTimersRef.current = [];

    const isNativeAndroid = false;
    if (isNativeAndroid) {
      toast({
        title: "Device Battery Settings",
        description:
          "Select 'Unrestricted' or 'No restrictions' for Dawa Lens to ensure timely medication reminders.",
      });

      await NativeService.openBatteryOptimizationSettings();

      [800, 1600, 3000, 5000].forEach((delay, idx, arr) => {
        const timer = setTimeout(async () => {
          const ignored = await checkBatteryStatus();
          if (idx === arr.length - 1) {
            setIsCheckingBattery(false);
            if (ignored) {
              toast({
                title: "Battery Optimization Unrestricted",
                description: "Background alarms are now fully protected and reliable.",
              });
            }
          }
        }, delay);
        batteryTimersRef.current.push(timer);
      });
    } else {
      toast({
        title: "Battery Optimization (Android)",
        description:
          "On Android devices, this opens device settings to allow unrestricted background alarms and reminders.",
      });
      setIsCheckingBattery(false);
    }
  };

  const calculateAge = (dob: string | null) => {
    if (!dob) return null;
    try {
      const birthDate = new Date(dob);
      if (isNaN(birthDate.getTime())) return null;
      const diffMs = Date.now() - birthDate.getTime();
      const ageDt = new Date(diffMs);
      return Math.abs(ageDt.getUTCFullYear() - 1970);
    } catch {
      return null;
    }
  };

  const activeOemGuide = OEM_GUIDE_OPTIONS[selectedOemGuide];
  const activeTouchpoint =
    WELLNESS_TOUCHPOINTS.find((tp) => tp.key === selectedTouchpoint) || WELLNESS_TOUCHPOINTS[0];
  const ActiveTouchpointIcon = activeTouchpoint.icon;

  const containerVariants = {
    hidden: { opacity: 0 },
    show: {
      opacity: 1,
      transition: { staggerChildren: 0.05 },
    },
  };

  const itemVariants = {
    hidden: { opacity: 0, y: 10 },
    show: { opacity: 1, y: 0, transition: { duration: 0.4, ease: EDITORIAL_EASE } },
  };

  return (
    <div className="w-full pt-2 sm:pt-4 pb-12">
      {/* Editorial Header */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: EDITORIAL_EASE }}
        className="mb-6"
      >
        <EditorialEyebrow
          index="00"
          label="System Preferences"
          dotColor="bg-primary"
          className="mb-2"
        />
        <h1 className="editorial-display text-[32px] sm:text-[42px] font-medium text-foreground leading-[1.03] mb-2">
          {t("settings.title")}{" "}
          <span className="editorial-serif text-muted-foreground">&amp; studio</span>
        </h1>
        <p className="text-[14px] text-muted-foreground max-w-xl">
          Tailor your profile, visual mood theme, audio chimes, alarm reliability, and privacy controls.
        </p>
      </motion.div>

      <motion.div
        variants={containerVariants}
        initial="hidden"
        animate="show"
        className="space-y-5"
      >
        {/* Luminous Clinical Sapphire Profile Spotlight */}
        <motion.section
          variants={itemVariants}
          className="editorial-panel-dark rounded-[26px] p-6 sm:p-7 text-white"
        >
          <div className="editorial-grain" aria-hidden="true" />
          <div className="relative z-10">
            <div className="flex items-center gap-4 mb-6">
              <div className="editorial-glass-dark w-16 h-16 rounded-2xl flex items-center justify-center text-white shrink-0">
                <User size={28} />
              </div>
              <div className="min-w-0">
                <p className="editorial-mono text-[9.5px] text-sky-200/75 mb-1">
                  Active Health Profile
                </p>
                <h2 className="editorial-display text-[24px] sm:text-[28px] font-medium text-white truncate">
                  {userProfile?.name || "Anonymous User"}
                </h2>
                <div className="flex items-center gap-2 mt-1.5 flex-wrap">
                  <span className="editorial-mono text-[10px] text-white/70">
                    {calculateAge(userProfile?.dateOfBirth || null) !== null
                      ? `${calculateAge(userProfile?.dateOfBirth || null)} ${t("settings.years_old", { age: "" }).trim()}`
                      : "Age not set"}
                  </span>
                  {userProfile?.gender && (
                    <span className="editorial-glass-dark inline-flex items-center gap-1 text-[10px] font-medium uppercase tracking-wider px-2.5 py-0.5 rounded-full text-sky-100">
                      {userProfile.gender.toLowerCase() === "female"
                        ? "Female · Nyabo"
                        : "Male · Ssebo"}
                    </span>
                  )}
                </div>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 pt-4 border-t border-white/15">
              <div className="editorial-glass-dark rounded-2xl px-4 py-3">
                <p className="editorial-mono text-[9px] text-white/55 mb-1 flex items-center gap-1.5">
                  <User size={11} /> Gender
                </p>
                <p className="text-[13px] font-medium text-white capitalize truncate">
                  {userProfile?.gender
                    ? `${userProfile.gender} (${userProfile.gender.toLowerCase() === "female" ? "Nyabo" : "Ssebo"})`
                    : "Not specified"}
                </p>
              </div>
              <div className="editorial-glass-dark rounded-2xl px-4 py-3">
                <p className="editorial-mono text-[9px] text-white/55 mb-1 flex items-center gap-1.5">
                  <Mail size={11} /> Account
                </p>
                <p className="text-[13px] font-medium text-emerald-200 truncate">
                  {isLoggedIn ? "Synced with Cloud" : "Guest Session"}
                </p>
              </div>
              <div className="editorial-glass-dark rounded-2xl px-4 py-3">
                <p className="editorial-mono text-[9px] text-white/55 mb-1 flex items-center gap-1.5">
                  <Database size={11} /> Storage
                </p>
                <p className="text-[13px] font-medium text-white truncate">
                  {storageMode === "cloud" ? "Cloud Sync" : "Local Device Only"}
                </p>
              </div>
            </div>
          </div>
        </motion.section>

        {/* 01 / Appearance & Theme */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-5">
            <div className="space-y-1">
              <EditorialEyebrow index="01" label="Appearance" dotColor="bg-primary" />
              <h2 className="editorial-display text-[22px] font-medium text-foreground">
                {t("settings.appearance")}
              </h2>
            </div>

            <div className="rounded-2xl bg-secondary/35 border border-border/60 divide-y divide-border/50 overflow-hidden">
              <div className="p-4 sm:p-5 flex items-center justify-between gap-4">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="ms-med-tile w-10 h-10 bg-amber-500/10 border border-amber-500/20 text-amber-600 dark:text-amber-400 flex items-center justify-center shrink-0">
                    <Moon size={17} />
                  </div>
                  <div className="min-w-0">
                    <p className="text-[14.5px] font-medium text-foreground">Theme Mode</p>
                    <p className="text-[11.5px] text-muted-foreground mt-0.5">
                      Choose light, dark, or match your system preference.
                    </p>
                  </div>
                </div>
                <ThemeToggle id="theme-toggle" />
              </div>

              <div className="p-4 sm:p-5">
                <AdaptiveMoodThemeCard />
              </div>
            </div>
          </div>
        </motion.section>

        {/* 02 / Storage, Privacy & Battery */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-5">
            <div className="flex items-start justify-between gap-3">
              <div className="space-y-1">
                <EditorialEyebrow
                  index="02"
                  label="Storage & Privacy"
                  dotColor="bg-emerald-500"
                />
                <h2 className="editorial-display text-[22px] font-medium text-foreground">
                  {t("settings.storage_privacy", "Storage & Security")}
                </h2>
              </div>
              {isLoggedIn && (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-500/10 border border-emerald-500/20 text-emerald-600 dark:text-emerald-400 editorial-mono text-[9.5px] shrink-0">
                  <CheckCircle2 size={11} />
                  Protected
                </span>
              )}
            </div>

            <div className="rounded-2xl bg-secondary/35 border border-border/60 divide-y divide-border/50 overflow-hidden">
              {/* Remember Account */}
              <div className="p-4 sm:p-5 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="ms-med-tile w-10 h-10 bg-primary/10 border border-primary/20 text-primary flex items-center justify-center shrink-0">
                    <Lock size={16} />
                  </div>
                  <div className="min-w-0">
                    <p className="text-[14px] font-medium text-foreground">
                      {t("settings.remember_me", "Remember Account")}
                    </p>
                    <p className="text-[11.5px] text-muted-foreground mt-0.5">
                      Stay signed in across sessions on this device.
                    </p>
                  </div>
                </div>
                <Switch
                  checked={rememberMe}
                  onCheckedChange={(v) => {
                    setRememberMe(v);
                    toast({
                      title: v ? "Persistence Enabled" : "Persistence Disabled",
                      description: v
                        ? "You will stay logged in next time."
                        : "You will be logged out when the app closes.",
                    });
                  }}
                />
              </div>

              {/* Browser Notifications */}
              <div className="p-4 sm:p-5 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div
                    className={`ms-med-tile w-10 h-10 border shrink-0 flex items-center justify-center ${
                      typeof window !== "undefined" && "Notification" in window && Notification.permission === "granted"
                        ? "bg-emerald-500/10 border-emerald-500/20 text-emerald-600 dark:text-emerald-400"
                        : "bg-amber-500/10 border-amber-500/20 text-amber-600 dark:text-amber-400"
                    }`}
                  >
                    {typeof window !== "undefined" && "Notification" in window && Notification.permission === "granted" ? (
                      <ShieldCheck size={17} />
                    ) : (
                      <ShieldAlert size={17} />
                    )}
                  </div>
                  <div className="min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      <p className="text-[14px] font-medium text-foreground">Browser Notifications</p>
                      <span
                        className={`text-[9.5px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full border ${
                          typeof window !== "undefined" && "Notification" in window && Notification.permission === "granted"
                            ? "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25"
                            : "bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25"
                        }`}
                      >
                        {typeof window === "undefined" || !("Notification" in window)
                          ? "Unsupported"
                          : Notification.permission === "granted"
                            ? "Enabled"
                            : Notification.permission === "denied"
                              ? "Blocked"
                              : "Not Enabled"}
                      </span>
                    </div>
                    <p className="text-[11.5px] text-muted-foreground mt-0.5">
                      Receive dose reminders while this browser tab is open.
                    </p>
                  </div>
                </div>
                {typeof window !== "undefined" && "Notification" in window && Notification.permission !== "granted" && (
                  <Button
                    variant="outline"
                    size="sm"
                    className="rounded-full h-9 px-4 text-[11.5px] font-medium shrink-0 border-primary/30 text-primary hover:bg-primary/10"
                    onClick={async () => {
                      try {
                        const result = await Notification.requestPermission();
                        toast({
                          title: result === "granted" ? "Notifications Enabled" : "Notifications Not Enabled",
                          description:
                            result === "granted"
                              ? "Browser alerts are now active for open tabs."
                              : "Enable notifications in your browser site settings.",
                        });
                      } catch {
                        // ignore unsupported browser error
                      }
                    }}
                  >
                    Enable
                  </Button>
                )}
              </div>
            </div>
          </div>
        </motion.section>

        {/* 03 / Web Notifications & Offline Status */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-5">
            <div className="flex items-start justify-between gap-3">
              <div className="space-y-1">
                <EditorialEyebrow
                  index="03"
                  label="Web Platform Status"
                  dotColor="bg-primary"
                />
                <h2 className="editorial-display text-[22px] font-medium text-foreground">
                  Notifications &amp; Offline Status
                </h2>
                <p className="text-[13px] text-muted-foreground">
                  Browser alerts run while Dawa Lens is open. For lock-screen exact alarms when closed, use the Dawa Lens Android app.
                </p>
              </div>
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-secondary/60 border border-border/70 text-foreground editorial-mono text-[9.5px] shrink-0">
                <Smartphone size={11} className="text-primary" />
                Web App
              </span>
            </div>

            <div className="rounded-2xl bg-secondary/35 border border-border/60 grid grid-cols-2 sm:grid-cols-3 divide-y sm:divide-y-0 sm:divide-x divide-border/50 overflow-hidden">
              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      typeof window !== "undefined" && "Notification" in window && Notification.permission === "granted"
                        ? "bg-emerald-500"
                        : "bg-amber-500"
                    }`}
                  />
                  Browser Alerts
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block">
                  {typeof window === "undefined" || !("Notification" in window)
                    ? "Unavailable"
                    : Notification.permission === "granted"
                      ? "Granted"
                      : Notification.permission === "denied"
                        ? "Denied"
                        : "Default"}
                </span>
              </div>

              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      typeof navigator !== "undefined" && navigator.onLine ? "bg-emerald-500" : "bg-amber-500"
                    }`}
                  />
                  Connection
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block">
                  {typeof navigator !== "undefined" && navigator.onLine ? "Online" : "Offline"}
                </span>
              </div>

              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span className={`w-1.5 h-1.5 rounded-full ${pushStatus?.swActive ? "bg-emerald-500" : "bg-indigo-500"}`} />
                  PWA / Cache
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block">
                  {pushStatus?.swActive ? "Service Worker Active" : "IndexedDB Ready"}
                </span>
              </div>
            </div>

            {/* Web Push & PWA Install Controls */}
            <div className="p-4 rounded-2xl bg-secondary/40 border border-border/60 space-y-3">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-[13.5px] font-medium text-foreground">
                    Background Push &amp; Installable App
                  </p>
                  <p className="text-[11.5px] text-muted-foreground mt-0.5">
                    {pushStatus?.needsHomeScreenInstall
                      ? "On iPhone/iPad, tap Share → Add to Home Screen first to enable background medication alerts."
                      : "Register this device for background push reminders and offline caching."}
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0 flex-wrap">
                  {installPromptEvent && (
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      className="rounded-full h-9 px-4 text-[12px] font-medium"
                      onClick={async () => {
                        try {
                          await installPromptEvent.prompt();
                          setInstallPromptEvent(null);
                        } catch {
                          // ignore cancel
                        }
                      }}
                    >
                      Install App
                    </Button>
                  )}
                  <Button
                    type="button"
                    size="sm"
                    disabled={isEnablingPush}
                    className="rounded-full h-9 px-4 text-[12px] font-medium"
                    onClick={async () => {
                      setIsEnablingPush(true);
                      try {
                        const res = await enableWebPushNotifications(userProfile?.id ?? null);
                        setPushStatus(await getWebPushStatus());
                        if (res.reason === "ios_install_required") {
                          toast({
                            title: "Add to Home Screen First",
                            description: "iOS 16.4+ requires installing Dawa Lens to your Home Screen before enabling Web Push.",
                          });
                        } else if (res.ok && res.token) {
                          toast({
                            title: "Background Push Enabled",
                            description: "This device is now registered for FCM medication alerts.",
                          });
                        } else if (res.ok) {
                          toast({
                            title: "Browser Alerts Enabled",
                            description:
                              res.reason === "vapid_not_configured"
                                ? "Local alerts active. Configure VITE_FIREBASE_VAPID_KEY to enable server push."
                                : "Notification permission granted.",
                          });
                        } else {
                          toast({
                            title: "Notifications Blocked",
                            description: "Allow notifications in your browser site settings.",
                            variant: "destructive",
                          });
                        }
                      } finally {
                        setIsEnablingPush(false);
                      }
                    }}
                  >
                    {pushStatus?.tokenStored ? "Push Active" : isEnablingPush ? "Enabling..." : "Enable Push"}
                  </Button>
                </div>
              </div>
            </div>

            {/* Default Snooze Duration & Quiet Hours */}
            <div className="p-4 rounded-2xl bg-secondary/30 border border-border/60 space-y-4">
              <div className="space-y-2">
                <p className="text-[13px] font-medium text-foreground">Default Snooze Duration</p>
                <div className="grid grid-cols-5 gap-1.5">
                  {[5, 10, 15, 30, 60].map((mins) => {
                    const sel = adherencePrefs.defaultSnoozeMinutes === mins;
                    return (
                      <button
                        key={mins}
                        type="button"
                        onClick={() => updateAdherencePrefs({ defaultSnoozeMinutes: mins })}
                        className={`h-9 rounded-full text-[12px] font-semibold transition-all border ${
                          sel
                            ? "bg-primary text-primary-foreground border-primary"
                            : "bg-card text-muted-foreground border-border/70 hover:bg-secondary"
                        }`}
                      >
                        {mins}m
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="pt-3 border-t border-border/50 space-y-3">
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <p className="text-[13px] font-medium text-foreground">Quiet Hours</p>
                    <p className="text-[11px] text-muted-foreground">
                      {adherencePrefs.quietHoursStart} – {adherencePrefs.quietHoursEnd} · Silences non-critical chimes
                    </p>
                  </div>
                  <Switch
                    checked={adherencePrefs.quietHoursEnabled}
                    onCheckedChange={(checked) => updateAdherencePrefs({ quietHoursEnabled: checked })}
                  />
                </div>
                {adherencePrefs.quietHoursEnabled && (
                  <div className="space-y-2.5">
                    <div className="grid grid-cols-3 gap-2">
                      {[
                        ["21:00", "06:00"],
                        ["22:00", "07:00"],
                        ["23:00", "07:00"],
                      ].map(([st, en]) => {
                        const sel =
                          adherencePrefs.quietHoursStart === st &&
                          adherencePrefs.quietHoursEnd === en;
                        return (
                          <button
                            key={`${st}-${en}`}
                            type="button"
                            onClick={() => updateAdherencePrefs({ quietHoursStart: st, quietHoursEnd: en })}
                            className={`h-8 rounded-full text-[11px] font-medium border transition-all ${
                              sel
                                ? "bg-primary/15 text-primary border-primary/40"
                                : "bg-card text-muted-foreground border-border/70"
                            }`}
                          >
                            {st}–{en}
                          </button>
                        );
                      })}
                    </div>
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-[12px] text-foreground">Allow critical medication alarms</span>
                      <Switch
                        checked={adherencePrefs.quietHoursAllowCriticalMeds}
                        onCheckedChange={(checked) =>
                          updateAdherencePrefs({ quietHoursAllowCriticalMeds: checked })
                        }
                      />
                    </div>
                  </div>
                )}
              </div>
            </div>

            <div className="p-4 rounded-2xl bg-primary/[0.06] border border-primary/20 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="min-w-0">
                <div className="flex items-center gap-2">
                  <Clock size={14} className="text-primary shrink-0" />
                  <p className="text-[13.5px] font-medium text-foreground">Test Browser Notification</p>
                </div>
                <p className="text-[11.5px] text-muted-foreground mt-0.5">
                  Send a sample alert to verify sound and browser permission on this device.
                </p>
              </div>
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="rounded-full h-9 px-4 text-[12px] font-medium border-primary/30 text-primary hover:bg-primary/10 shrink-0"
                onClick={async () => {
                  soundService.tryPlayForCategory("medication");
                  if (typeof window !== "undefined" && "Notification" in window) {
                    const perm =
                      Notification.permission === "default"
                        ? await Notification.requestPermission()
                        : Notification.permission;
                    if (perm === "granted") {
                      new Notification("Dawa Lens Test Alert", {
                        body: "Browser notifications are working for this tab.",
                        icon: "/assets/icons/icon-192.webp",
                      });
                    }
                  }
                  sonnerToast.info("Dawa Lens Test Alert", {
                    description: "In-app alert chime and toast triggered successfully.",
                  });
                }}
              >
                Send Test Alert
              </Button>
            </div>
          </div>
        </motion.section>

        {/* Special Days, Birthdays & Local Calendar Sync */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-5">
            <div className="flex items-start justify-between gap-4">
              <div className="space-y-1">
                <EditorialEyebrow label="Special Days & Calendar" dotColor="bg-amber-500" />
                <h2 className="editorial-display text-[22px] font-medium text-foreground">
                  Holiday &amp; Birthday Wishes
                </h2>
                <p className="text-[12.5px] text-muted-foreground max-w-xl">
                  Personalize greetings, Family Hub birthday badges, and pre-holiday refill alerts using your local calendar and profile dates. Everything stays on-device.
                </p>
              </div>
              <Switch
                checked={specialDayPrefs.greetingsEnabled}
                onCheckedChange={(checked) =>
                  updateSpecialDayPrefs({ ...specialDayPrefs, greetingsEnabled: checked })
                }
                aria-label="Enable holiday and birthday wishes"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-3 border-t border-border/60">
              <div className="space-y-1.5">
                <label className="editorial-mono text-[10px] uppercase tracking-wider text-muted-foreground">
                  Holiday Region
                </label>
                <Select
                  value={specialDayPrefs.region}
                  onValueChange={(value) =>
                    updateSpecialDayPrefs({ ...specialDayPrefs, region: value as SpecialDayRegion })
                  }
                >
                  <SelectTrigger className="rounded-xl">
                    <SelectValue placeholder="Select region" />
                  </SelectTrigger>
                  <SelectContent>
                    {SPECIAL_DAY_REGION_OPTIONS.map((opt) => (
                      <SelectItem key={opt.code} value={opt.code}>
                        {opt.label}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-1.5">
                <label className="editorial-mono text-[10px] uppercase tracking-wider text-muted-foreground">
                  Import Local Calendar (.ics)
                </label>
                <input
                  ref={icsInputRef}
                  type="file"
                  accept=".ics,text/calendar"
                  onChange={handleImportIcs}
                  className="hidden"
                />
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => icsInputRef.current?.click()}
                  className="w-full justify-center gap-2 rounded-xl"
                >
                  <Upload size={14} />
                  <span>Import .ics File</span>
                </Button>
              </div>
            </div>

            <div className="space-y-3 pt-3 border-t border-border/60">
              <p className="editorial-mono text-[10px] uppercase tracking-wider text-muted-foreground flex items-center gap-1.5">
                <Calendar size={12} /> Personal Dates ({specialDayPrefs.customEvents.length})
              </p>
              <div className="flex flex-col sm:flex-row gap-2">
                <input
                  type="text"
                  value={newEventTitle}
                  onChange={(e) => setNewEventTitle(e.target.value)}
                  placeholder="e.g. Treatment Anniversary"
                  className="flex-1 h-10 rounded-xl border border-border bg-background px-3 text-[13px] focus:outline-none focus:ring-2 focus:ring-ring"
                />
                <input
                  type="date"
                  value={newEventDate}
                  onChange={(e) => setNewEventDate(e.target.value)}
                  className="h-10 rounded-xl border border-border bg-background px-3 text-[13px] focus:outline-none focus:ring-2 focus:ring-ring"
                />
                <Button
                  type="button"
                  onClick={handleAddCustomDate}
                  disabled={!newEventTitle.trim() || !newEventDate}
                  className="h-10 rounded-xl gap-1.5 shrink-0"
                >
                  <Plus size={14} />
                  <span>Add</span>
                </Button>
              </div>

              {specialDayPrefs.customEvents.length > 0 && (
                <div className="rounded-2xl bg-secondary/35 border border-border/60 divide-y divide-border/50 overflow-hidden max-h-48 overflow-y-auto no-scrollbar">
                  {specialDayPrefs.customEvents.map((ev) => (
                    <div key={ev.id} className="px-4 py-2.5 flex items-center justify-between gap-3">
                      <div className="min-w-0 flex items-center gap-2">
                        <span>{ev.emoji || "📅"}</span>
                        <span className="text-[13px] font-medium text-foreground truncate">{ev.title}</span>
                        <span className="editorial-mono text-[10px] text-muted-foreground shrink-0">
                          {String(ev.month).padStart(2, "0")}-{String(ev.day).padStart(2, "0")}
                        </span>
                      </div>
                      <button
                        type="button"
                        onClick={() => handleRemoveCustomDate(ev.id)}
                        aria-label={`Remove ${ev.title}`}
                        className="text-muted-foreground hover:text-destructive transition-colors p-1"
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </motion.section>

        {/* 04 / Notification Sounds & Audio Studio */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-4">
            <EditorialEyebrow index="04" label="Audio & Chimes" dotColor="bg-sky-500" />
            <NotificationSoundSettings />
          </div>
        </motion.section>

        {/* 05 / Account & Cloud Sync */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-4">
            <div className="space-y-1">
              <EditorialEyebrow index="05" label="Session & Sync" dotColor="bg-indigo-500" />
              <h2 className="editorial-display text-[22px] font-medium text-foreground">
                {t("settings.account")}
              </h2>
            </div>

            {isLoggedIn ? (
              <div className="rounded-2xl bg-secondary/35 border border-border/60 divide-y divide-border/50 overflow-hidden">
                <div className="p-4 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-[14px] font-medium text-foreground truncate">
                      {userProfile?.name?.split(" ")[0] || "User"}
                    </p>
                    <p className="text-[11.5px] text-muted-foreground">{t("settings.signed_in")}</p>
                  </div>
                  <Button
                    variant="outline"
                    size="sm"
                    className="rounded-full h-9 px-4 text-[12px] font-medium border-border/80 hover:bg-destructive/10 hover:text-destructive hover:border-destructive/30 transition-colors shrink-0 gap-1.5"
                    onClick={() => {
                      logoutUser();
                      toast({ title: t("settings.logout") });
                      navigate("/");
                    }}
                  >
                    <LogOut size={13} />
                    {t("settings.logout")}
                  </Button>
                </div>

                <div className="p-4 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-[13.5px] font-medium text-foreground flex items-center gap-2">
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${
                          isOnline ? "bg-emerald-500" : "bg-amber-500"
                        }`}
                      />
                      Cloud Sync {isOnline ? "· Online" : "· Offline"}
                    </p>
                    <p className="text-[11.5px] text-muted-foreground truncate mt-0.5">
                      {lastSyncTimestamp
                        ? `Last synced ${new Date(lastSyncTimestamp).toLocaleTimeString([], {
                            hour: "2-digit",
                            minute: "2-digit",
                          })}`
                        : "Waiting for first sync"}
                      {pendingOfflineOps > 0 ? ` · ${pendingOfflineOps} pending` : ""}
                    </p>
                  </div>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={isSyncingNow || !isOnline}
                    className="rounded-full h-9 px-4 text-[12px] font-medium border-border/80 shrink-0"
                    onClick={async () => {
                      setIsSyncingNow(true);
                      try {
                        await syncNow();
                      } finally {
                        setIsSyncingNow(false);
                      }
                    }}
                  >
                    <RefreshCw size={12} className={`mr-1.5 ${isSyncingNow ? "animate-spin" : ""}`} />
                    {isSyncingNow ? "Syncing…" : "Sync Now"}
                  </Button>
                </div>
              </div>
            ) : (
              <button
                type="button"
                onClick={() => navigate("/auth")}
                className="ms-roll-pill w-full h-11 pl-6 pr-1.5 rounded-full bg-primary text-primary-foreground text-[13.5px] font-medium justify-between shadow-sm shadow-primary/20 cursor-pointer"
              >
                <span className="ms-roll-pill__window">
                  <span className="ms-roll-pill__track">
                    <span>Sign In to Dawa Lens</span>
                    <span>Sign In to Dawa Lens</span>
                  </span>
                </span>
                <span className="ms-roll-pill__chip bg-white text-primary">
                  <ArrowRight size={14} />
                </span>
              </button>
            )}
          </div>
        </motion.section>

        {/* 05B / Clinical Profile, Encrypted Backup & Account Deletion */}
        <motion.section variants={itemVariants}>
          <ProfileAndBackupSection
            userProfile={userProfile}
            medicines={medicines}
            reminders={reminders}
            doseLogs={doseLogs}
            wellnessLogs={wellnessLogs}
            patients={patients}
            onUpdateProfile={updateUserProfile}
            onClearLocalData={clearAllData}
          />
        </motion.section>

        {/* 06 / Danger Zone */}
        <motion.section
          variants={itemVariants}
          className="ms-med-card ms-med-card--critical p-6 sm:p-7"
        >
          <div className="relative z-[2] space-y-4">
            <div className="flex items-center gap-3">
              <div className="ms-med-tile w-10 h-10 bg-destructive/10 border border-destructive/25 text-destructive flex items-center justify-center shrink-0">
                <Trash2 size={17} />
              </div>
              <div>
                <p className="editorial-mono text-[9px] text-destructive/80">Irreversible Action</p>
                <h2 className="editorial-display text-[20px] font-medium text-destructive leading-tight">
                  {t("settings.danger_zone")}
                </h2>
              </div>
            </div>

            <p className="text-[13px] text-muted-foreground leading-relaxed">
              Deleting your data is permanent. All medications, logs, and profile information stored on this device will be erased.
            </p>

            <Button
              variant="destructive"
              className="w-full rounded-full h-11 text-[13.5px] font-medium active:scale-[0.99] transition-transform"
              onClick={() => setClearDialogOpen(true)}
            >
              {t("settings.clear_data")}
            </Button>
          </div>
        </motion.section>
      </motion.div>

      <ConfirmationDialog
        open={clearDialogOpen}
        onOpenChange={setClearDialogOpen}
        title="Delete All Data"
        description="All your medications, dose logs, and profile information will be permanently deleted from this device. This cannot be undone."
        variant="critical"
        dangerBadgeLabel="Permanent & Irreversible"
        confirmLabel="Yes, Delete Everything"
        itemList={["All medications", "All dose logs", "Profile information"]}
        onConfirm={async () => {
          await clearAllData();
          toast({ title: t("settings.data_cleared"), variant: "destructive" });
        }}
      />

      <div className="mt-10 text-center">
        <p className="editorial-mono text-[9.5px] tracking-[0.22em] text-muted-foreground/45">
          Dawa Lens · Secure Health Data
        </p>
      </div>
    </div>
  );
}
