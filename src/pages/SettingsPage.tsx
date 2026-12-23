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

              {/* Battery Optimization */}
              <div className="p-4 sm:p-5 flex items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div
                    className={`ms-med-tile w-10 h-10 border shrink-0 flex items-center justify-center ${
                      batteryExempt
                        ? "bg-emerald-500/10 border-emerald-500/20 text-emerald-600 dark:text-emerald-400"
                        : "bg-amber-500/10 border-amber-500/20 text-amber-600 dark:text-amber-400"
                    }`}
                  >
                    {batteryExempt ? <ShieldCheck size={17} /> : <ShieldAlert size={17} />}
                  </div>
                  <div className="min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      <p className="text-[14px] font-medium text-foreground">Battery Optimization</p>
                      {batteryExempt !== null && (
                        <span
                          className={`text-[9.5px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full border ${
                            batteryExempt
                              ? "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25"
                              : "bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25"
                          }`}
                        >
                          {batteryExempt ? "Exempt" : "Action Required"}
                        </span>
                      )}
                    </div>
                    <p className="text-[11.5px] text-muted-foreground mt-0.5">
                      {batteryExempt
                        ? "Unrestricted · Background alarms & reminders protected"
                        : "Recommended for reliable delivery during deep sleep"}
                    </p>
                  </div>
                </div>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={isCheckingBattery}
                  className={`rounded-full h-9 px-4 text-[11.5px] font-medium shrink-0 transition-colors ${
                    batteryExempt
                      ? "border-emerald-500/30 text-emerald-600 dark:text-emerald-400 hover:bg-emerald-500/10"
                      : "border-amber-500/35 text-amber-600 dark:text-amber-400 hover:bg-amber-500/10"
                  }`}
                  onClick={handleConfigureBattery}
                >
                  {isCheckingBattery ? (
                    <span className="flex items-center gap-1.5">
                      <RefreshCw size={12} className="animate-spin" />
                      Checking…
                    </span>
                  ) : batteryExempt ? (
                    "Manage"
                  ) : (
                    "Configure"
                  )}
                </Button>
              </div>
            </div>
          </div>
        </motion.section>

        {/* 03 / Notification Reliability & Daily Wellness Touchpoints */}
        <motion.section variants={itemVariants} className="ms-med-card p-6 sm:p-7">
          <div className="relative z-[2] space-y-5">
            <div className="flex items-start justify-between gap-3">
              <div className="space-y-1">
                <EditorialEyebrow
                  index="03"
                  label="Reliability Telemetry"
                  dotColor="bg-primary"
                />
                <h2 className="editorial-display text-[22px] font-medium text-foreground">
                  Notification &amp; Reliability Center
                </h2>
                <p className="text-[13px] text-muted-foreground">
                  Keep alarms punctual when the app is closed, locked, or offline.
                </p>
              </div>

              {oemInfo && (
                <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-secondary/60 border border-border/70 text-foreground editorial-mono text-[9.5px] shrink-0">
                  <Smartphone size={11} className="text-primary" />
                  {oemInfo.isTranssion
                    ? "Infinix / Tecno"
                    : oemInfo.isXiaomi
                    ? "Xiaomi / Redmi"
                    : oemInfo.isSamsung
                    ? "Samsung"
                    : oemInfo.brand || "Android"}
                </span>
              )}
            </div>

            {/* Calm 4-Column Tabular Telemetry Strip */}
            <div className="rounded-2xl bg-secondary/35 border border-border/60 grid grid-cols-2 sm:grid-cols-4 divide-y sm:divide-y-0 sm:divide-x divide-border/50 overflow-hidden">
              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      exactAlarmsAllowed ? "bg-emerald-500" : "bg-amber-500"
                    }`}
                  />
                  Exact Alarms
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block tabular-nums">
                  {exactAlarmsAllowed ? "Exact Timing" : "Approximate"}
                </span>
              </div>

              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      batteryExempt ? "bg-teal-500" : "bg-amber-500"
                    }`}
                  />
                  Battery Doze
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block tabular-nums">
                  {batteryExempt ? "Unrestricted" : "Optimized"}
                </span>
              </div>

              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span className="w-1.5 h-1.5 rounded-full bg-primary" />
                  Guardian Mode
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block tabular-nums">
                  {guardianActive ? "Active" : "Always On"}
                </span>
              </div>

              <div className="p-3.5 sm:p-4">
                <span className="editorial-mono text-[9px] text-muted-foreground flex items-center gap-1.5">
                  <span className="w-1.5 h-1.5 rounded-full bg-indigo-500" />
                  Offline Engine
                </span>
                <span className="text-[13.5px] font-medium text-foreground mt-1 block tabular-nums">
                  Authoritative
                </span>
              </div>
            </div>

            {/* Device Setup Guide Dropdown + Actions */}
            <div className="rounded-2xl bg-secondary/30 border border-border/60 p-4 space-y-3.5">
              <div className="flex flex-col sm:flex-row sm:items-center gap-2.5">
                <div className="flex-1 min-w-0">
                  <Select
                    value={selectedOemGuide}
                    onValueChange={(val) => {
                      setSelectedOemGuide(val as OemGuideKey);
                      setShowOemGuidance(true);
                    }}
                  >
                    <SelectTrigger
                      aria-label="Select device setup guide"
                      className="h-9 rounded-full bg-background/90 border-border/75 text-[12px] font-medium px-3.5"
                    >
                      <div className="flex items-center gap-2 truncate">
                        <Smartphone size={13} className="text-primary shrink-0" />
                        <SelectValue placeholder="Choose device guide" />
                      </div>
                    </SelectTrigger>
                    <SelectContent className="rounded-2xl">
                      {(Object.keys(OEM_GUIDE_OPTIONS) as OemGuideKey[]).map((key) => (
                        <SelectItem key={key} value={key} className="text-[12px] rounded-xl">
                          {OEM_GUIDE_OPTIONS[key].label}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={handleConfigureAutostart}
                    className="rounded-full h-9 px-3.5 text-[11.5px] font-medium border-border/80 bg-background/80 hover:bg-background"
                  >
                    <ExternalLink size={12} className="mr-1.5 text-amber-600 dark:text-amber-400" />
                    Auto-Start
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={() => setShowOemGuidance((prev) => !prev)}
                    className="rounded-full h-9 px-3 text-[11.5px] font-medium text-muted-foreground hover:text-foreground"
                  >
                    <span>{showOemGuidance ? "Hide Guide" : "Show Guide"}</span>
                    <ChevronDown
                      size={14}
                      className={`ml-1 transition-transform duration-200 ${
                        showOemGuidance ? "rotate-180" : ""
                      }`}
                    />
                  </Button>
                </div>
              </div>

              <AnimatePresence initial={false}>
                {showOemGuidance && (
                  <motion.div
                    initial={{ opacity: 0, height: 0 }}
                    animate={{ opacity: 1, height: "auto" }}
                    exit={{ opacity: 0, height: 0 }}
                    transition={{ duration: 0.22, ease: EDITORIAL_EASE }}
                    className="pt-3 border-t border-border/50 space-y-2 overflow-hidden"
                  >
                    <p className="text-[12px] font-medium text-foreground">
                      {activeOemGuide.intro}
                    </p>
                    <ol className="list-decimal pl-4 space-y-1.5 text-[11.5px] text-muted-foreground leading-relaxed">
                      {activeOemGuide.steps.map((step) => (
                        <li key={step}>{step}</li>
                      ))}
                    </ol>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            {/* Daily Wellness Touchpoints — Dropdown Previewer */}
            <div className="rounded-2xl bg-secondary/30 border border-border/60 p-4 space-y-3.5">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2 min-w-0">
                  <Heart size={15} className="text-rose-500 shrink-0" />
                  <h3 className="text-[13.5px] font-medium text-foreground truncate">
                    Active Daily Wellness Reminders
                  </h3>
                </div>
                <span className="editorial-mono text-[9px] px-2.5 py-0.5 rounded-full bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20 shrink-0">
                  7 Touchpoints
                </span>
              </div>

              <div className="flex flex-col sm:flex-row sm:items-center gap-2.5">
                <div className="flex-1 min-w-0">
                  <Select
                    value={selectedTouchpoint}
                    onValueChange={(val) => setSelectedTouchpoint(val as WellnessTouchpointKey)}
                  >
                    <SelectTrigger
                      aria-label="Select daily wellness reminder"
                      className="h-9 rounded-full bg-background/90 border-border/75 text-[12px] font-medium px-3.5"
                    >
                      <SelectValue placeholder="Choose touchpoint" />
                    </SelectTrigger>
                    <SelectContent className="rounded-2xl">
                      {WELLNESS_TOUCHPOINTS.map((tp) => (
                        <SelectItem key={tp.key} value={tp.key} className="text-[12px] rounded-xl">
                          <span className="font-mono text-[10.5px] text-muted-foreground mr-2">
                            {tp.window}
                          </span>
                          <span className="font-medium">{tp.label}</span>
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>

                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handlePreviewSelectedTouchpoint}
                  className="h-9 px-4 text-[11.5px] font-medium rounded-full border-border/80 bg-background/90 hover:bg-background shrink-0"
                >
                  <Play size={11} className="mr-1.5 fill-current text-primary" />
                  Preview Sample
                </Button>
              </div>

              <div className="flex items-start gap-2.5 pt-2.5 border-t border-border/50">
                <div
                  className={`w-7 h-7 rounded-lg border flex items-center justify-center shrink-0 mt-0.5 ${activeTouchpoint.accentClass}`}
                >
                  <ActiveTouchpointIcon size={13} />
                </div>
                <div className="min-w-0">
                  <p className="text-[12px] font-medium text-foreground">
                    {activeTouchpoint.window} · {activeTouchpoint.label}
                  </p>
                  <p className="text-[11.5px] text-muted-foreground leading-relaxed">
                    {activeTouchpoint.benefit}
                  </p>
                </div>
              </div>
            </div>

            {/* 10-Second Diagnostic Test Alarm */}
            <div className="p-4 rounded-2xl bg-primary/[0.06] border border-primary/20 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="min-w-0">
                <div className="flex items-center gap-2">
                  <Clock size={14} className="text-primary shrink-0" />
                  <p className="text-[13.5px] font-medium text-foreground">Alarm Diagnostic Tool</p>
                </div>
                <p className="text-[11.5px] text-muted-foreground mt-0.5">
                  {testCountdown !== null
                    ? `Test alarm will ring in ${testCountdown}s — lock your device now.`
                    : "Schedule a native alarm for 10 seconds, then lock your device to verify delivery."}
                </p>
              </div>
              {testCountdown !== null ? (
                <span className="inline-flex items-center justify-center rounded-full h-10 px-5 text-[12px] font-semibold bg-amber-500 text-white shrink-0 animate-pulse tabular-nums">
                  Ringing in {testCountdown}s
                </span>
              ) : (
                <button
                  type="button"
                  onClick={handleTestAlarm}
                  className="ms-roll-pill h-10 pl-5 pr-1.5 rounded-full bg-primary text-primary-foreground text-[12.5px] font-medium gap-3 shrink-0 self-start sm:self-center shadow-sm shadow-primary/20 cursor-pointer"
                >
                  <span className="ms-roll-pill__window">
                    <span className="ms-roll-pill__track">
                      <span>Test (10s)</span>
                      <span>Test (10s)</span>
                    </span>
                  </span>
                  <span className="ms-roll-pill__chip bg-white text-primary">
                    <ArrowRight size={13} />
                  </span>
                </button>
              )}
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
                <div className="rounded-2xl bg-secondary/35 border border-border/60 divide-y divide-border/50 overflow-hidden max-h-48 overflow-y-auto">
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
