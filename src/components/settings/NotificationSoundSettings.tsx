import React, { useState, useEffect } from "react";
import { motion, AnimatePresence } from "framer-motion";
import {
  Volume2,
  Volume1,
  VolumeX,
  Play,
  Square,
  RotateCcw,
  Sparkles,
  Droplets,
  Pill,
  CheckCircle2,
  AlertTriangle,
  Package,
  SkipForward,
  Music2,
  Sliders,
  Bell,
  BellOff,
  ChevronDown,
  LucideIcon,
} from "@/lib/icons";
import { Switch } from "@/components/ui/switch";
import { Slider } from "@/components/ui/slider";
import { Button } from "@/components/ui/button";
import {
  Select,
  SelectContent,
  SelectGroup,
  SelectItem,
  SelectLabel,
  SelectSeparator,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
  soundService,
  AVAILABLE_SOUNDS,
  SOUND_CATEGORIES,
  SoundCategoryKey,
  SoundPreferences,
} from "@/services/soundService";
import { useToast } from "@/hooks/use-toast";

const categoryIconMap: Record<SoundCategoryKey, LucideIcon> = {
  medication: Pill,
  hydration: Droplets,
  quotes: Sparkles,
  taken: CheckCircle2,
  skipped: SkipForward,
  missed: AlertTriangle,
  refill: Package,
};

const categoryToneMap: Record<SoundCategoryKey, { bg: string; text: string; border: string }> = {
  medication: {
    bg: "bg-primary/10",
    text: "text-primary",
    border: "border-primary/20",
  },
  hydration: {
    bg: "bg-teal-500/10",
    text: "text-teal-600 dark:text-teal-400",
    border: "border-teal-500/20",
  },
  quotes: {
    bg: "bg-amber-500/10",
    text: "text-amber-600 dark:text-amber-400",
    border: "border-amber-500/20",
  },
  taken: {
    bg: "bg-emerald-500/10",
    text: "text-emerald-600 dark:text-emerald-400",
    border: "border-emerald-500/20",
  },
  skipped: {
    bg: "bg-slate-500/10",
    text: "text-slate-600 dark:text-slate-400",
    border: "border-slate-500/20",
  },
  missed: {
    bg: "bg-rose-500/10",
    text: "text-rose-600 dark:text-rose-400",
    border: "border-rose-500/20",
  },
  refill: {
    bg: "bg-indigo-500/10",
    text: "text-indigo-600 dark:text-indigo-400",
    border: "border-indigo-500/20",
  },
};

const GENTLE_PRESET: Record<SoundCategoryKey, string> = {
  medication: "bell",
  hydration: "long-pop",
  quotes: "uplifting-flute",
  taken: "positive",
  skipped: "silent",
  missed: "bell",
  refill: "guitar",
};

export const NotificationSoundSettings: React.FC = () => {
  const { toast } = useToast();
  const [preferences, setPreferences] = useState<SoundPreferences>(() =>
    soundService.getPreferences()
  );
  const [activePreview, setActivePreview] = useState<{
    category: SoundCategoryKey | "volume_test";
    soundId: string;
  } | null>(null);

  useEffect(() => {
    const unsubscribe = soundService.subscribe((newPrefs) => {
      setPreferences(newPrefs);
      const currentlyPlaying = soundService.getCurrentlyPlayingId();
      if (!currentlyPlaying) {
        setActivePreview(null);
      }
    });

    return () => {
      unsubscribe();
      soundService.stopSound();
    };
  }, []);

  const handleToggleEnabled = (enabled: boolean) => {
    soundService.setEnabled(enabled);
    if (!enabled) {
      soundService.stopSound();
      setActivePreview(null);
    }
    toast({
      title: enabled ? "Notification Sounds Enabled" : "Notification Sounds Muted",
      description: enabled
        ? "Alert chimes will play for reminders, doses, and milestones."
        : "All audio tones are now muted.",
    });
  };

  const handleVolumeChange = (values: number[]) => {
    soundService.setVolume(values[0]);
  };

  const handleSoundSelect = (category: SoundCategoryKey, soundId: string) => {
    soundService.setCategorySound(category, soundId);
    if (soundId !== "silent") {
      setActivePreview({ category, soundId });
      soundService.playSound(soundId);
    } else {
      soundService.stopSound();
      setActivePreview(null);
    }
  };

  const handlePreviewToggle = async (
    category: SoundCategoryKey | "volume_test",
    soundId: string
  ) => {
    if (activePreview?.category === category && activePreview?.soundId === soundId) {
      soundService.stopSound();
      setActivePreview(null);
      return;
    }

    setActivePreview({ category, soundId });
    const played = await soundService.playSound(soundId, preferences.volume);
    if (!played) {
      setActivePreview(null);
    }
  };

  const handleResetDefaults = () => {
    soundService.resetToDefaults();
    soundService.stopSound();
    setActivePreview(null);
    toast({
      title: "Audio Defaults Restored",
      description: "All notification chimes have been reset to recommended sounds.",
    });
  };

  const handleApplyGentlePreset = () => {
    soundService.setEnabled(true);
    (Object.keys(GENTLE_PRESET) as SoundCategoryKey[]).forEach((key) => {
      soundService.setCategorySound(key, GENTLE_PRESET[key]);
    });
    soundService.stopSound();
    setActivePreview(null);
    toast({
      title: "Gentle & Minimal Preset Applied",
      description: "Soft chimes enabled for reminders; skipped-dose cues silenced.",
    });
  };

  const getSoundLabel = (soundId: string) => {
    if (soundId === "silent") return "Silent";
    if (soundId === "default") return "System Default";
    const found = AVAILABLE_SOUNDS.find((s) => s.id === soundId);
    return found ? found.name : "Custom Tone";
  };

  return (
    <div className="space-y-4">
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <div className="ms-med-tile w-10 h-10 bg-primary/10 border border-primary/20 text-primary flex items-center justify-center shrink-0">
            <Music2 size={18} />
          </div>
          <div className="min-w-0">
            <h3 className="editorial-display text-[20px] sm:text-[22px] font-medium text-foreground leading-tight">
              Notification Sounds &amp; Audio Alerts
            </h3>
            <p className="text-[12.5px] text-muted-foreground mt-0.5">
              Customize chimes for reminders, hydration, wellness nudges, and dose confirmations.
            </p>
          </div>
        </div>

        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="rounded-full h-9 px-3.5 text-[12px] font-medium border-border/80 bg-secondary/40 hover:bg-secondary shrink-0 gap-1.5"
              aria-label="Audio presets"
            >
              <Sliders size={13} className="text-primary" />
              <span className="hidden sm:inline">Presets</span>
              <ChevronDown size={13} className="text-muted-foreground" />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end" className="w-56 rounded-2xl p-1.5">
            <div className="text-[10px] uppercase tracking-wider text-muted-foreground font-semibold px-2.5 py-1.5">
              Chime Profiles
            </div>
            <DropdownMenuItem
              onClick={handleResetDefaults}
              className="rounded-xl text-[12.5px] gap-2.5 cursor-pointer py-2"
            >
              <Bell size={14} className="text-primary" />
              <div className="min-w-0">
                <p className="font-medium leading-none">Recommended Clinical</p>
                <p className="text-[10.5px] text-muted-foreground mt-0.5">Balanced default chimes</p>
              </div>
            </DropdownMenuItem>
            <DropdownMenuItem
              onClick={handleApplyGentlePreset}
              className="rounded-xl text-[12.5px] gap-2.5 cursor-pointer py-2"
            >
              <Sparkles size={14} className="text-emerald-600 dark:text-emerald-400" />
              <div className="min-w-0">
                <p className="font-medium leading-none">Gentle &amp; Minimal</p>
                <p className="text-[10.5px] text-muted-foreground mt-0.5">Soft tones, skips silenced</p>
              </div>
            </DropdownMenuItem>
            <DropdownMenuItem
              onClick={() => handleToggleEnabled(false)}
              className="rounded-xl text-[12.5px] gap-2.5 cursor-pointer py-2"
            >
              <BellOff size={14} className="text-muted-foreground" />
              <div className="min-w-0">
                <p className="font-medium leading-none">Mute All Alerts</p>
                <p className="text-[10.5px] text-muted-foreground mt-0.5">Silence every notification</p>
              </div>
            </DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem
              onClick={handleResetDefaults}
              className="rounded-xl text-[12.5px] gap-2.5 cursor-pointer py-2 text-muted-foreground focus:text-foreground"
            >
              <RotateCcw size={14} />
              <span>Reset to Defaults</span>
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      </div>

      {/* Master Audio Enable + Volume Tray */}
      <div className="rounded-2xl bg-secondary/35 border border-border/60 divide-y divide-border/50 overflow-hidden">
        <div className="px-4 py-3.5 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div
              className={`ms-med-tile w-9 h-9 border shrink-0 flex items-center justify-center transition-colors ${
                preferences.enabled
                  ? "bg-primary/10 border-primary/20 text-primary"
                  : "bg-muted border-border text-muted-foreground"
              }`}
            >
              {preferences.enabled ? <Volume2 size={16} /> : <VolumeX size={16} />}
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-2 flex-wrap">
                <p className="text-[14px] font-medium text-foreground">Audio Notifications</p>
                <span
                  className={`inline-flex items-center gap-1.5 text-[9.5px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full border ${
                    preferences.enabled
                      ? "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/20"
                      : "bg-muted text-muted-foreground border-border"
                  }`}
                >
                  <span
                    className={`w-1.5 h-1.5 rounded-full ${
                      preferences.enabled ? "bg-emerald-500" : "bg-muted-foreground/60"
                    }`}
                  />
                  {preferences.enabled ? "Active" : "Muted"}
                </span>
              </div>
              <p className="text-[11.5px] text-muted-foreground mt-0.5">
                {preferences.enabled
                  ? "Distinct chimes play for scheduled alarms and dose actions."
                  : "All reminder and confirmation sounds are silenced."}
              </p>
            </div>
          </div>
          <Switch
            checked={preferences.enabled}
            onCheckedChange={handleToggleEnabled}
            aria-label="Toggle notification sounds"
          />
        </div>

        <AnimatePresence initial={false}>
          {preferences.enabled && (
            <motion.div
              initial={{ opacity: 0, height: 0 }}
              animate={{ opacity: 1, height: "auto" }}
              exit={{ opacity: 0, height: 0 }}
              transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
              className="px-4 py-3.5 space-y-2.5"
            >
              <div className="flex items-center justify-between text-xs">
                <span className="editorial-mono text-[9.5px] text-muted-foreground">
                  Notification Volume
                </span>
                <div className="flex items-center gap-2">
                  <span className="font-mono tabular-nums text-[12px] text-foreground font-medium">
                    {Math.round(preferences.volume * 100)}%
                  </span>
                  {(() => {
                    const primarySoundId =
                      preferences.categories.medication !== "silent" &&
                      preferences.categories.medication !== "default"
                        ? preferences.categories.medication
                        : "positive";
                    const isVolumeTesting = activePreview?.category === "volume_test";
                    return (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => handlePreviewToggle("volume_test", primarySoundId)}
                        className="h-7 px-2.5 text-[11px] font-medium rounded-full border-border/80 bg-background/80 hover:bg-background"
                      >
                        {isVolumeTesting ? (
                          <Square size={10} className="mr-1.5 fill-current text-primary" />
                        ) : (
                          <Play size={10} className="mr-1.5 fill-current text-primary" />
                        )}
                        {isVolumeTesting ? "Stop" : "Test"}
                      </Button>
                    );
                  })()}
                </div>
              </div>

              <div className="flex items-center gap-3">
                <Volume1 size={15} className="text-muted-foreground shrink-0" />
                <Slider
                  value={[preferences.volume]}
                  min={0}
                  max={1}
                  step={0.05}
                  onValueChange={handleVolumeChange}
                  className="flex-1"
                  aria-label="Notification volume"
                />
                <Volume2 size={15} className="text-foreground shrink-0" />
              </div>
            </motion.div>
          )}
        </AnimatePresence>
      </div>

      {/* Hairline-Divided Sound Category Studio */}
      <div className="rounded-2xl border border-border/60 bg-secondary/20 divide-y divide-border/50 overflow-hidden">
        {SOUND_CATEGORIES.map((cat) => {
          const Icon = categoryIconMap[cat.key];
          const tone = categoryToneMap[cat.key];
          const selectedSoundId = preferences.categories[cat.key] || cat.defaultSoundId;
          const isPlaying =
            activePreview?.category === cat.key &&
            activePreview?.soundId === selectedSoundId &&
            selectedSoundId !== "silent";

          return (
            <div
              key={cat.key}
              className={`px-4 py-3.5 transition-colors ${
                isPlaying ? "bg-primary/[0.06]" : "hover:bg-secondary/35"
              }`}
            >
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0 flex-1">
                  <div
                    className={`ms-med-tile w-9 h-9 shrink-0 border flex items-center justify-center ${tone.bg} ${tone.text} ${tone.border}`}
                  >
                    <Icon size={15} />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2 flex-wrap">
                      <h4 className="text-[13.5px] font-medium text-foreground tracking-tight">
                        {cat.label}
                      </h4>
                      {selectedSoundId === "silent" && (
                        <span className="text-[9px] font-semibold uppercase tracking-wider px-1.5 py-0.5 rounded-full bg-muted text-muted-foreground border border-border/60">
                          Silent
                        </span>
                      )}
                    </div>
                    <p className="text-[11.5px] text-muted-foreground line-clamp-1 mt-0.5">
                      {cat.description}
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2 shrink-0 w-full sm:w-auto">
                  <div className="flex-1 sm:w-52">
                    <Select
                      value={selectedSoundId}
                      onValueChange={(val) => handleSoundSelect(cat.key, val)}
                      disabled={!preferences.enabled}
                    >
                      <SelectTrigger className="h-9 rounded-full text-[12px] font-medium bg-background/90 border-border/75 px-3.5">
                        <SelectValue placeholder="Select tone">
                          {getSoundLabel(selectedSoundId)}
                        </SelectValue>
                      </SelectTrigger>
                      <SelectContent className="max-h-72 rounded-2xl">
                        <SelectGroup>
                          <SelectLabel className="text-[10px] uppercase font-semibold text-muted-foreground tracking-wider">
                            Standard Options
                          </SelectLabel>
                          <SelectItem value="default" className="text-[12px] font-medium rounded-xl">
                            <span className="inline-flex items-center gap-2">
                              <Bell size={13} className="text-primary" />
                              System Default Tone
                            </span>
                          </SelectItem>
                          <SelectItem
                            value="silent"
                            className="text-[12px] font-medium text-muted-foreground rounded-xl"
                          >
                            <span className="inline-flex items-center gap-2">
                              <BellOff size={13} />
                              Silent (No Sound)
                            </span>
                          </SelectItem>
                        </SelectGroup>

                        <SelectSeparator />

                        <SelectGroup>
                          <SelectLabel className="text-[10px] uppercase font-semibold text-muted-foreground tracking-wider">
                            Custom Tones ({AVAILABLE_SOUNDS.length})
                          </SelectLabel>
                          {AVAILABLE_SOUNDS.map((sound) => (
                            <SelectItem key={sound.id} value={sound.id} className="text-[12px] rounded-xl">
                              <div className="flex items-center justify-between w-full gap-3">
                                <span className="font-medium">{sound.name}</span>
                                <span className="text-[9.5px] px-2 py-0.5 rounded-full bg-secondary text-muted-foreground">
                                  {sound.categoryTag}
                                </span>
                              </div>
                            </SelectItem>
                          ))}
                        </SelectGroup>
                      </SelectContent>
                    </Select>
                  </div>

                  <Button
                    type="button"
                    variant={isPlaying ? "default" : "outline"}
                    size="icon"
                    disabled={!preferences.enabled || selectedSoundId === "silent"}
                    onClick={() => handlePreviewToggle(cat.key, selectedSoundId)}
                    className={`h-9 w-9 rounded-full shrink-0 transition-transform active:scale-95 ${
                      isPlaying
                        ? "bg-primary text-primary-foreground shadow-sm shadow-primary/25"
                        : "border-border/75 bg-background/90 hover:bg-secondary text-muted-foreground hover:text-foreground"
                    }`}
                    title={isPlaying ? "Stop audio preview" : "Listen to audio preview"}
                    aria-label={
                      isPlaying
                        ? `Stop ${getSoundLabel(selectedSoundId)}`
                        : `Play ${getSoundLabel(selectedSoundId)}`
                    }
                  >
                    {isPlaying ? (
                      <Square size={12} className="fill-current" />
                    ) : (
                      <Play size={12} className="fill-current ml-0.5" />
                    )}
                  </Button>
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
