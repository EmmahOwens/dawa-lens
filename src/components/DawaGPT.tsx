import React, { useState, useRef, useEffect, useCallback } from "react";
import { motion, AnimatePresence, useDragControls } from "framer-motion";
import { X, Send, Bot, Sparkles, ChevronDown, RotateCcw, WifiOff, Navigation, AlertTriangle, Square, Trash2 } from "@/lib/icons";
import { Button } from "@/components/ui/button";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { useApp } from "@/contexts/AppContext";
import { useToast } from "@/hooks/use-toast";
import { ChatMessage, chatWithDawaGPTStream, generateDawaGPTResponse, resolveHonorific, extractDeterministicAction, normalizeAIAction, userRequestedReminder } from "@/services/aiAssistantService";
import { useAIActions } from "@/hooks/useAIActions";
import { usePatientScope } from "@/hooks/usePatientScope";
import { calculateVitalitySummary } from "@/lib/vitalityUtils";
import MessageRenderer from "@/components/MessageRenderer";
import { useTypewriterPlaceholder } from "@/hooks/useTypewriterPlaceholder";
import { calculateRefillStatus } from "@/services/refillService";
import { useSwipeToDismiss } from "@/hooks/useSwipeToDismiss";
import { useNetworkStatus } from "@/hooks/useNetworkStatus";
import { getContextualSuggestions, isGenericBoilerplate } from "@/lib/contextualSuggestions";
import { PharmacyFinderModal } from "@/components/pharmacy/PharmacyFinderModal";
import PermissionRequest from "@/components/PermissionRequest";
import ConfirmationDialog from "@/components/ConfirmationDialog";
import { useGeolocation } from "@/hooks/useGeolocation";
import { Medicine } from "@/contexts/AppContext";
import { NativeService } from "@/services/nativeService";

const SAMPLE_PROMPTS = [
  "Does Panadol interact with Ibuprofen?",
  "What food or drinks go well with my medicine?",
  "What chewables or soft foods can a child take with this?",
  "How many days of meds do I have left?",
  "Add a medicine reminder for 8:00 AM...",
  "Is it safe to take my pills with milk?",
  "Log my morning dose of Metformin...",
  "Open my Med Vault",
  "Refill my Metformin stock to 30",
  "Contact support for Uganda",
  "What are the side effects of Amoxicillin?",
  "I'm feeling dizzy after taking my medicine...",
];

export interface VisibilityCheckParams {
  containerScrollHeight: number;
  containerScrollTop: number;
  containerClientHeight: number;
  containerRect: { top: number; bottom: number; height: number };
  latestRect: { top: number; bottom: number; height: number };
}

/**
 * Determines whether the latest message is in view / being read by the user.
 * Returns true if the user is reading or viewing the latest message,
 * and false if the user is reading older messages and the latest message is below the viewport.
 */
export function isLatestMessageInView({
  containerScrollHeight,
  containerScrollTop,
  containerClientHeight,
  containerRect,
  latestRect,
}: VisibilityCheckParams): boolean {
  // 1. If user is at or near the very bottom of the scroll container
  const isNearBottom =
    containerScrollHeight - containerScrollTop - containerClientHeight < 40;
  if (isNearBottom) {
    return true;
  }

  if (containerRect.height <= 0 || latestRect.height <= 0) return true;

  // Visible height of the latest message within the container viewport
  const visibleTop = Math.max(containerRect.top, latestRect.top);
  const visibleBottom = Math.min(containerRect.bottom, latestRect.bottom);
  const visibleHeight = Math.max(0, visibleBottom - visibleTop);

  // If completely or almost completely below the viewport
  if (latestRect.top >= containerRect.bottom - 15) {
    return false;
  }

  const visibleRatio = visibleHeight / latestRect.height;

  // In view / being read if:
  // 1. At least 50% of the message is visible
  // 2. Or a substantial block (at least 180px or 35% of container height) is visible
  // 3. Or user is scrolled inside the message body (message spans across the top of viewport)
  const isSubstantiallyVisible =
    visibleRatio >= 0.5 ||
    visibleHeight >= Math.min(180, containerRect.height * 0.35);

  const isInsideMessageBody =
    latestRect.top <= containerRect.top + 60 &&
    latestRect.bottom >= containerRect.top + 60;

  return isSubstantiallyVisible || isInsideMessageBody;
}

export default function DawaGPT() {
  const { t } = useTranslation();
  const location = useLocation();
  const { isOnline } = useNetworkStatus();
  const {
    userProfile,
    isDawaGPTOpen: isOpen,
    setIsDawaGPTOpen: setIsOpen,
    setIsDawaGPTOfflineModalOpen,
    dawaGPTInitialPrompt,
    setDawaGPTInitialPrompt,
    patients,
    medicines: allMedicines,
    reminders: allReminders,
    doseLogs: allDoseLogs,
    wellnessLogs: allWellnessLogs,
  } = useApp();

  const {
    scopedMedicines: medicines,
    scopedReminders: reminders,
    scopedDoseLogs: doseLogs,
    scopedWellnessLogs: wellnessLogs,
    resolvedPatient,
  } = usePatientScope();

  // Calculate 7-day vitality summary for DawaGPT context
  const vitalitySummary = React.useMemo(() => {
    return calculateVitalitySummary(doseLogs, wellnessLogs);
  }, [doseLogs, wellnessLogs]);

  // Filter active/recent medicines (with reminders or logged in the past 7 days)
  const activeMedicines = React.useMemo(() => {
    if (!medicines) return [];
    const now = new Date();
    const sevenDaysAgo = new Date();
    sevenDaysAgo.setDate(now.getDate() - 7);

    // 1. Medicines with reminders
    const reminderNames = new Set(
      reminders.map((r) => r.medicineName?.toLowerCase().trim())
    );
    const reminderIds = new Set(
      reminders.map((r) => r.medicineId).filter(Boolean)
    );

    // 2. Featured in reminders in the past 7 days (via dose logs)
    const recentLogNames = new Set<string>();
    doseLogs.forEach((log) => {
      if (log.actionTime || log.scheduledTime) {
        const logDate = new Date(log.actionTime || log.scheduledTime);
        if (logDate >= sevenDaysAgo && logDate <= now) {
          if (log.medicineName) {
            recentLogNames.add(log.medicineName.toLowerCase().trim());
          }
        }
      }
    });

    return medicines.filter((m) => {
      const nameLower = m.name?.toLowerCase().trim();
      const genericLower = m.genericName?.toLowerCase().trim();
      const hasReminder = reminderIds.has(m.id) || reminderNames.has(nameLower) || (genericLower && reminderNames.has(genericLower));
      const featuredRecently = recentLogNames.has(nameLower) || (genericLower && recentLogNames.has(genericLower));
      return hasReminder || featuredRecently;
    });
  }, [medicines, reminders, doseLogs]);

  const { toast } = useToast();
  const { dispatchAIAction } = useAIActions();
  const dragControls = useDragControls();
  const panelSwipe = useSwipeToDismiss(() => setIsOpen(false), 60);

  const chatStorageKey = `dawa_gpt_history_${userProfile?.id || "anon"}_${resolvedPatient.id || "self"}`;
  const [messages, setMessages] = useState<ChatMessage[]>(() => {
    try {
      const raw = localStorage.getItem(`dawa_gpt_history_${userProfile?.id || "anon"}_${resolvedPatient.id || "self"}`);
      if (!raw) return [];
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed.slice(-40) : [];
    } catch {
      return [];
    }
  });
  const messagesRef = useRef(messages);
  const abortControllerRef = useRef<AbortController | null>(null);
  const [confirmClearOpen, setConfirmClearOpen] = useState(false);
  useEffect(() => {
    messagesRef.current = messages;
    try {
      if (messages.length > 0) {
        localStorage.setItem(chatStorageKey, JSON.stringify(messages.slice(-40)));
      }
    } catch {}
  }, [messages, chatStorageKey]);

  const handleStopStreaming = useCallback(() => {
    if (abortControllerRef.current) {
      abortControllerRef.current.abort();
      abortControllerRef.current = null;
    }
    setIsTyping(false);
  }, []);

  const handleClearChat = useCallback(() => {
    handleStopStreaming();
    try {
      localStorage.removeItem(chatStorageKey);
    } catch {}
    setMessages([]);
    setPendingConfirmAction(null);
    setActionMissingBotId(null);
  }, [chatStorageKey, handleStopStreaming]);
  const [inputValue, setInputValue] = useState("");
  const [isTyping, setIsTyping] = useState(false);
  const [isFocused, setIsFocused] = useState(false);
  // Track which bot message ID needs the visible "Retry Action" button
  const [actionMissingBotId, setActionMissingBotId] = useState<string | null>(null);
  // Human-in-the-loop confirmation for destructive or high-risk AI actions
  const [pendingConfirmAction, setPendingConfirmAction] = useState<{ botId: string; action: any } | null>(null);
  // Store the original user message text for the retry
  const retryUserTextRef = useRef<string | null>(null);

  // NDA Pharmacy Locator modal state for DawaGPT
  const [pharmacyModalMed, setPharmacyModalMed] = useState<Medicine | null>(null);
  const [isPharmacyModalOpen, setIsPharmacyModalOpen] = useState(false);
  const [showLocationPermission, setShowLocationPermission] = useState(false);
  const [pendingPharmacyMed, setPendingPharmacyMed] = useState<Medicine | null>(null);

  const { status: geoStatus, requestLocation } = useGeolocation({ autoRequest: false });

  const handleTriggerPharmacyModal = useCallback((med: Medicine | null) => {
    if (geoStatus === "granted") {
      setPharmacyModalMed(med);
      setIsPharmacyModalOpen(true);
    } else {
      setPendingPharmacyMed(med);
      setShowLocationPermission(true);
    }
  }, [geoStatus]);

  useEffect(() => {
    const handleOpenPharmacy = (e: Event) => {
      const customEvent = e as CustomEvent<{ medicineName?: string }>;
      const medName = customEvent.detail?.medicineName;
      const matched = medName ? allMedicines.find(m => m.name.toLowerCase().includes(medName.toLowerCase())) : (allMedicines[0] || null);
      handleTriggerPharmacyModal(matched || ({ name: medName || "Medication", dosage: "" } as any));
    };
    window.addEventListener("open-pharmacy-modal", handleOpenPharmacy);
    return () => window.removeEventListener("open-pharmacy-modal", handleOpenPharmacy);
  }, [allMedicines, handleTriggerPharmacyModal]);

  const placeholder = useTypewriterPlaceholder(SAMPLE_PROMPTS, {
    isPaused: isFocused || inputValue !== "" || isTyping
  });

  const scrollRef = useRef<HTMLDivElement>(null);
  const latestMessageRef = useRef<HTMLDivElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const [showScrollBottom, setShowScrollBottom] = useState(false);
  const shouldAutoScrollRef = useRef(true);
  const isScrollingToLatestRef = useRef(false);

  // Check if the latest message is the one currently in view / being read
  const checkIfLatestMessageInView = useCallback((): boolean => {
    if (!scrollRef.current || !latestMessageRef.current || messages.length === 0) {
      return true;
    }

    const container = scrollRef.current;
    const latestEl = latestMessageRef.current;

    return isLatestMessageInView({
      containerScrollHeight: container.scrollHeight,
      containerScrollTop: container.scrollTop,
      containerClientHeight: container.clientHeight,
      containerRect: container.getBoundingClientRect(),
      latestRect: latestEl.getBoundingClientRect(),
    });
  }, [messages.length]);

  const handleScroll = () => {
    if (!scrollRef.current) return;
    if (isScrollingToLatestRef.current) return;

    const inView = checkIfLatestMessageInView();
    setShowScrollBottom(!inView && messages.length > 0);

    const isNearBottom =
      scrollRef.current.scrollHeight - scrollRef.current.scrollTop - scrollRef.current.clientHeight < 40;
    if (isNearBottom) {
      shouldAutoScrollRef.current = true;
    } else if (!inView) {
      shouldAutoScrollRef.current = false;
    }
  };

  const scrollToLatestMessage = () => {
    setShowScrollBottom(false);
    shouldAutoScrollRef.current = true;
    isScrollingToLatestRef.current = true;

    if (latestMessageRef.current) {
      latestMessageRef.current.scrollIntoView({
        behavior: "smooth",
        block: "start",
      });
    } else if (scrollRef.current) {
      scrollRef.current.scrollTo({
        top: scrollRef.current.scrollHeight,
        behavior: "smooth",
      });
    }

    // Reset smooth scroll flag after animation completes
    setTimeout(() => {
      isScrollingToLatestRef.current = false;
      if (scrollRef.current) {
        const inView = checkIfLatestMessageInView();
        setShowScrollBottom(!inView && messages.length > 0);
      }
    }, 500);
  };

  useEffect(() => {
    if (textareaRef.current) {
      textareaRef.current.style.height = "auto";
      const nextHeight = Math.min(textareaRef.current.scrollHeight, 200);
      textareaRef.current.style.height = `${nextHeight}px`;
    }
  }, [inputValue]);

  useEffect(() => {
    if (!scrollRef.current) return;
    if (shouldAutoScrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
      setShowScrollBottom(false);
    } else {
      const inView = checkIfLatestMessageInView();
      setShowScrollBottom(!inView && messages.length > 0);
    }
  }, [messages, isTyping, checkIfLatestMessageInView]);

  useEffect(() => {
    if (isOpen) {
      shouldAutoScrollRef.current = true;
      const timer = setTimeout(() => {
        if (scrollRef.current) {
          scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
          setShowScrollBottom(false);
        }
      }, 100);
      return () => clearTimeout(timer);
    }
  }, [isOpen]);

  useEffect(() => {
    const handleResize = () => {
      if (scrollRef.current) {
        const inView = checkIfLatestMessageInView();
        setShowScrollBottom(!inView && messages.length > 0);
      }
    };
    window.addEventListener("resize", handleResize);
    return () => window.removeEventListener("resize", handleResize);
  }, [checkIfLatestMessageInView, messages.length]);

  useEffect(() => {
    if (isOpen && messages.length === 0 && !dawaGPTInitialPrompt) {
      const name = resolvedPatient?.name || userProfile?.name || 'you';
      const reminderCount = reminders?.length || 0;
      const nextReminder = reminders?.[0];

      // Variety & Time-aware Greeting (45+ creative options)
      const hour = new Date().getHours();
      const day = new Date().getDay();
      const targetGender = resolvedPatient?.gender || userProfile?.gender;
      const honorific = resolveHonorific(targetGender);
      const rawName = resolvedPatient?.name || userProfile?.name;
      const firstName = rawName ? rawName.split(" ")[0] : "";
      const greetingName = honorific
        ? (firstName ? `${honorific} ${firstName}` : honorific)
        : (firstName || "there");

      // Day-specific creative greetings
      const dayGreetings: Record<number, string[]> = {
        0: [
          `Sunday vibes, ${greetingName}! ☀️ Let's set a peaceful, healthy tone for the upcoming week.`,
          `Happy Sunday, ${greetingName}! Time to recharge and relax your body and mind. 🍃`,
        ],
        1: [
          `Monday motivation time, ${greetingName}! 💪 Let's set the bar high for our health this week.`,
          `Happy Monday, ${greetingName}! A fresh week to smash those wellness goals. Let's do this!`,
        ],
        2: [
          `Happy Tuesday, ${greetingName}! Hope your week is flowin' beautifully. How are we doing? 🌊`,
          `Tuesday checkout, ${greetingName}! Let's make sure our health habits are keeping pace with the week.`,
        ],
        3: [
          `Happy Wednesday, ${greetingName}! You're officially over the hump. Keep up that health momentum! 🌟`,
          `Mid-week check-in, ${greetingName}! Let's take a quick breather and check on your wellness stats.`,
        ],
        4: [
          `Happy Thursday, ${greetingName}! Weekend is in sight, let's keep our wellness routine sharp.`,
          `Thursday check, ${greetingName}! Almost there—let's finish the week strong and healthy!`,
        ],
        5: [
          `Happy Friday, ${greetingName}! 🎉 Let's wrap up the week with healthy choices.`,
          `Friday feels, ${greetingName}! Let's make sure your health routine is fully set for the weekend.`,
        ],
        6: [
          `Happy Saturday, ${greetingName}! 🍃 Time to rest, recover, and focus on your peace of mind.`,
          `Saturday check, ${greetingName}! Wishing you a peaceful, recharging weekend. How's the body feeling?`,
        ],
      };

      // Time-of-day specific professional clinical greetings
      const morningGreetings = [
        `Good morning, ${greetingName}. Let's review your morning schedule and reminders.`,
        `Good morning, ${greetingName}. What can I help you coordinate with your medications today?`,
        `Good morning, ${greetingName}. Ready for your morning medication review?`,
      ];
      const afternoonGreetings = [
        `Good afternoon, ${greetingName}. A good time to check on your midday doses and schedule.`,
        `Good afternoon, ${greetingName}. How are your medications and routine going today?`,
        `Good afternoon, ${greetingName}. Here to assist with any prescription or safety questions.`,
      ];
      const eveningGreetings = [
        `Good evening, ${greetingName}. Let's ensure your evening doses are confirmed and up to date.`,
        `Good evening, ${greetingName}. Ready to review your daily adherence and nightly reminders?`,
        `Good evening, ${greetingName}. How can I assist with your health routine tonight?`,
      ];
      const nightGreetings = [
        `Good night, ${greetingName}. Confirming your night doses helps ensure peace of mind.`,
        `Good night, ${greetingName}. Remember to check off any remaining scheduled doses before resting.`,
        `Good night, ${greetingName}. I am available whenever you need to check or log a medication.`,
      ];

      const timeGreetings =
        hour < 5
          ? nightGreetings
          : hour < 12
            ? morningGreetings
            : hour < 17
              ? afternoonGreetings
              : hour < 22
                ? eveningGreetings
                : nightGreetings;

      // General professional clinical greetings
      const generalGreetings = [
        `Welcome back, ${greetingName}. Ready for your medication and schedule review?`,
        `Checking in on your health routine, ${greetingName}. How can I assist you right now?`,
        `Consistency is key for your treatments, ${greetingName}. Let's review your scheduled doses.`,
        `I'm here to assist with medication safety, dose scheduling, and interaction checks, ${greetingName}. How can I help?`,
        `Hello ${greetingName}. What can I help you log or verify today?`,
      ];

      // Pool all valid greetings for this exact moment
      const currentDayGreetings = dayGreetings[day] || [];
      const greetingPool = [...currentDayGreetings, ...timeGreetings, ...generalGreetings];

      // Pick one randomly
      const randomGreeting = greetingPool[Math.floor(Math.random() * greetingPool.length)];

      let opening = `${randomGreeting} I'm DawaGPT, your health companion.`;

      if (reminderCount > 0 && nextReminder) {
        const reminderPhrases = [
          ` I see ${name === 'you' || name === 'You' ? 'you have' : `${name} has`} ${reminderCount} reminder${reminderCount > 1 ? 's' : ''} set up. I'm here to help you stay on track!`,
          ` Just a quick check-in: ${name === 'you' || name === 'You' ? 'you have' : `${name} has`} ${reminderCount} reminder${reminderCount > 1 ? 's' : ''} waiting. Shall we take a look?`,
          ` Don't forget, ${name === 'you' || name === 'You' ? 'you have' : `${name} has`} ${reminderCount} medicine reminder${reminderCount > 1 ? 's' : ''} today. Consistency is key!`
        ];
        opening += reminderPhrases[Math.floor(Math.random() * reminderPhrases.length)];
      }

      // Generate first suggestions based on actual state and active route/context
      const firstSuggestions = getContextualSuggestions({
        messages: [],
        assistantText: opening,
        medicines: activeMedicines || [],
        reminders: reminders || [],
        userProfile,
        activePatient: resolvedPatient,
        currentPage: location.pathname,
      });

      setMessages([{
        id: "welcome",
        role: "assistant",
        text: opening,
        suggestions: firstSuggestions.slice(0, 3),
        source: "System",
      }]);
    }
  }, [isOpen, messages.length, reminders, userProfile?.name, userProfile?.gender, resolvedPatient, activeMedicines, patients, dawaGPTInitialPrompt, location.pathname]);

  const handleSend = async (text: string) => {
    if (!text.trim() || isTyping) return;

    shouldAutoScrollRef.current = true;
    setShowScrollBottom(false);

    const userMsg: ChatMessage = { id: Date.now().toString(), role: "user", text };
    const botId = (Date.now() + 1).toString();
    const initialBotMsg: ChatMessage = { id: botId, role: "assistant", text: "", source: "Gemini" };

    setMessages(prev => [...prev, userMsg, initialBotMsg]);
    setInputValue("");
    if (textareaRef.current) {
      textareaRef.current.style.height = "auto";
    }
    setIsTyping(true);

    try {
      const rawHistory = messagesRef.current.length > 0 ? messagesRef.current : messages;
      const history = rawHistory.filter(m => !m.text?.includes("[SYSTEM RETRY"));
      const targetAge = resolvedPatient.isOwner
        ? resolvedPatient.age
        : (userProfile?.dateOfBirth
            ? new Date().getFullYear() - new Date(userProfile.dateOfBirth).getFullYear()
            : (userProfile as any)?.age);

      const enrichedUserProfile = userProfile
        ? { ...userProfile, age: targetAge ?? undefined }
        : null;

      let pendingStreamedText: string | null = null;
      let rafId: number | null = null;

      if (!isOnline || !navigator.onLine) {
        const offlineResp = await generateDawaGPTResponse(
          text,
          allMedicines,
          enrichedUserProfile,
          allDoseLogs,
          allReminders,
          allWellnessLogs,
          vitalitySummary,
          patients,
          resolvedPatient.id,
          [...history, userMsg],
          location.pathname
        );
        const offlineMsg: ChatMessage = {
          ...offlineResp,
          id: botId,
          source: offlineResp.source || "System",
        };
        setMessages((prev) => prev.map((msg) => (msg.id === botId ? offlineMsg : msg)));
        if (offlineMsg.action) {
          const normalized = normalizeAIAction(offlineMsg.action);
          if (normalized) {
            await dispatchAIAction(normalized, botId);
          }
        }
        setIsTyping(false);
        return;
      }

      const controller = new AbortController();
      abortControllerRef.current = controller;

      const response = await chatWithDawaGPTStream(
        [...history, userMsg],
        allMedicines,
        enrichedUserProfile,
        allDoseLogs,
        allReminders,
        allWellnessLogs,
        vitalitySummary,
        patients,
        resolvedPatient.id,
        (streamedText) => {
          pendingStreamedText = streamedText;
          if (rafId === null) {
            rafId = requestAnimationFrame(() => {
              rafId = null;
              if (pendingStreamedText !== null) {
                const textToRender = pendingStreamedText;
                setMessages(prev => prev.map(msg =>
                  msg.id === botId ? { ...msg, text: textToRender } : msg
                ));
              }
            });
          }
        },
        location.pathname,
        controller.signal
      );
      abortControllerRef.current = null;

      if (rafId !== null) {
        cancelAnimationFrame(rafId);
        rafId = null;
      }

      setMessages(prev => prev.map(msg =>
        msg.id === botId ? response : msg
      ));

      const normalizedAction = normalizeAIAction(response.action);
      let effectiveAction = normalizedAction;
      if (effectiveAction?.type === "ADD_REMINDER" && !userRequestedReminder(text, history)) {
        console.warn("[DawaGPT] Discarding unsolicited ADD_REMINDER action because user did not ask for a reminder");
        effectiveAction = null;
      }

      const isPastTenseClaim = response.text &&
        /\b(i've|i have|done|added|logged|set up|created|updated|removed|deleted|scheduled|recorded|saved|refilled|discontinued)\b/i.test(response.text);

      if (!effectiveAction) {
        const fromUserText = extractDeterministicAction(text, allMedicines, allReminders, patients, [...history, userMsg]);
        if (fromUserText) {
          if (fromUserText.type !== "ADD_REMINDER" || userRequestedReminder(text, history)) {
            effectiveAction = normalizeAIAction(fromUserText);
          }
        }
      }
      if (!effectiveAction && response.text && isPastTenseClaim && !/\b(side effects?|what is|what are|can i take|should i take|how do i|interact)\b/i.test(text)) {
        const fromAiText = extractDeterministicAction(response.text, allMedicines, allReminders, patients, [...history, userMsg]);
        if (fromAiText) {
          if (fromAiText.type !== "ADD_REMINDER" || userRequestedReminder(text, history)) {
            effectiveAction = normalizeAIAction(fromAiText);
          }
        }
      }

      const DESTRUCTIVE_ACTIONS = new Set([
        "REMOVE_MEDICINE", "DELETE_MEDICINE",
        "DISCONTINUE_MEDICINE",
        "REMOVE_REMINDER", "DELETE_REMINDER",
        "REMOVE_PATIENT", "DELETE_PATIENT"
      ]);
      const userExplicitlyRequestedDestructive = /\b(delete|remove|discontinue|stop taking|cancel|drop|clear|purge)\b/i.test(text);

      if (effectiveAction && DESTRUCTIVE_ACTIONS.has(effectiveAction.type) && !userExplicitlyRequestedDestructive) {
        console.warn("[DawaGPT] Discarding unsolicited destructive action:", effectiveAction.type);
        effectiveAction = null;
      }

      if (effectiveAction && DESTRUCTIVE_ACTIONS.has(effectiveAction.type)) {
        // Enforce explicit user confirmation before executing destructive mutations
        setPendingConfirmAction({ botId, action: effectiveAction });
      } else if (effectiveAction) {
        try {
          await dispatchAIAction(effectiveAction);
          // Visually confirm the action was performed — no text change needed (toast handles it)
          setActionMissingBotId(null);
        } catch (actionErr: any) {
          // The action dispatch failed (e.g. medicine not found, ID null, etc.)
          // Show the real error message in the chat rather than a generic network error.
          const actionErrMsg = actionErr?.message || "The action could not be completed. Please try rephrasing or do it manually.";
          console.error("[DawaGPT] Action dispatch failed:", actionErrMsg);
          setMessages(prev => prev.map(msg =>
            msg.id === botId
              ? {
                  ...msg,
                  text: `${msg.text}\n\n⚠️ **Action failed**: ${actionErrMsg}\n\nYou can perform this manually in [My Medications](/medications) or [Med Vault](/medvault).`,
                  source: "System" as const,
                }
              : msg
          ));
          // Show retry button so user can try again
          retryUserTextRef.current = text;
          setActionMissingBotId(botId);
        }
      } else if (isPastTenseClaim) {
        // Neither LLM nor local extractor produced an action, but LLM text claimed success.
        // Update the message so DawaGPT is truthful and does not deceive the user!
          console.warn(
            "[DawaGPT] ⚠️ AI claimed an action but returned no action object and local extraction found none.",
            response.text.slice(0, 200)
          );
          setMessages(prev => prev.map(msg =>
            msg.id === botId
              ? {
                  ...msg,
                  text: `${msg.text}\n\n⚠️ **Action note**: I was unable to automatically apply this change to your account. Please verify details or perform it directly in [My Medications](/medications) or [Med Vault](/medvault).`,
                  source: "System" as const,
                }
              : msg
          ));
        // Store the original user text so the retry button can re-send it
        retryUserTextRef.current = text;
        setActionMissingBotId(botId);
      }

    } catch (e: any) {
      abortControllerRef.current = null;
      if (e?.name === "AbortError" && !String(e?.message || "").toLowerCase().includes("timeout")) {
        // User intentionally stopped streaming — keep partial response intact.
        return;
      }
      // Determine the most helpful error message based on error type
      let errorText: string;

      const isOffline = !navigator.onLine;
      const isNetworkError =
        e?.name === "TypeError" ||
        e?.message?.toLowerCase().includes("failed to fetch") ||
        e?.message?.toLowerCase().includes("network") ||
        e?.message?.toLowerCase().includes("net::err");
      const isTimeout =
        e?.name === "AbortError" ||
        e?.message?.toLowerCase().includes("timeout") ||
        e?.statusCode === 408;
      const isAuthError = e?.statusCode === 401 || e?.statusCode === 403;
      const isRateLimit = e?.statusCode === 429;
      const isServerError =
        e?.statusCode >= 500 || e?.message?.toLowerCase().includes("server");

      if (isOffline) {
        errorText =
          "You appear to be offline. Please check your internet connection and try again. 📡";
      } else if (isNetworkError) {
        errorText =
          "I couldn't reach the server. Please check your connection and try again.";
      } else if (isTimeout) {
        errorText =
          "The request timed out — the server took too long to respond. Please try again in a moment.";
      } else if (isAuthError) {
        errorText =
          "Your session may have expired. Please refresh the page and sign in again.";
      } else if (isRateLimit) {
        errorText =
          "I'm receiving too many requests right now. Please wait a moment and try again. ⏳";
      } else if (isServerError) {
        errorText =
          "Something went wrong on our end. Our team has been notified. Please try again in a moment.";
      } else {
        errorText =
          "Something unexpected happened. Please try again — if it keeps failing, refresh the page.";
      }

      setMessages(prev =>
        prev.map(msg =>
          msg.id === botId
            ? {
                ...msg,
                text: errorText,
                source: "System",
                suggestions: getContextualSuggestions({
                  messages: prev,
                  userQuery: text,
                  assistantText: errorText,
                  medicines: activeMedicines || medicines,
                  reminders,
                  userProfile,
                  activePatient: resolvedPatient,
                  currentPage: location.pathname,
                  existingSuggestions: ["Try again", "Contact NDA Uganda"]
                })
              }
            : msg
        )
      );
    } finally {
      setIsTyping(false);
    }
  };

  /**
   * FIX (Bug 3): Handles the visible "Retry Action" button click.
   * Re-sends the original user message so the server-side deterministic extraction
   * and LLM produce a proper action object this time.
   */
  const handleRetryAction = useCallback(() => {
    const originalText = retryUserTextRef.current;
    if (!originalText) return;
    setActionMissingBotId(null);
    retryUserTextRef.current = null;
    handleSend(originalText);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Auto-send initial prompt if provided when DawaGPT is opened
  useEffect(() => {
    if (isOpen && dawaGPTInitialPrompt) {
      const promptToSend = dawaGPTInitialPrompt;
      setDawaGPTInitialPrompt(null);
      handleSend(promptToSend);
    }
  }, [isOpen, dawaGPTInitialPrompt]);

  // Focus textarea when DawaGPT is opened without an initial prompt
  useEffect(() => {
    if (isOpen && !dawaGPTInitialPrompt) {
      const timer = setTimeout(() => {
        textareaRef.current?.focus();
      }, 150);
      return () => clearTimeout(timer);
    }
  }, [isOpen, dawaGPTInitialPrompt]);

  // Smart Fallback Suggestions logic grounded in active conversation context
  const getSmartFallbacks = useCallback(() => {
    return getContextualSuggestions({
      messages,
      medicines: activeMedicines || medicines,
      reminders,
      userProfile,
      activePatient: resolvedPatient,
      currentPage: location.pathname,
    });
  }, [messages, activeMedicines, medicines, reminders, userProfile, resolvedPatient, location.pathname]);

  const hiddenPaths = ["/welcome", "/auth", "/onboarding", "/verify-email", "/scan"];
  if (hiddenPaths.includes(location.pathname)) return null;

  const lastMsg = messages[messages.length - 1];
  const rawLastSuggestions = lastMsg?.suggestions && Array.isArray(lastMsg.suggestions) ? lastMsg.suggestions : [];
  const lastUserText =
    [...messages].reverse().find((m) => m.role === "user")?.content || "";
  const lastAssistantText =
    lastMsg?.role === "assistant" ? lastMsg.content || "" : "";

  const activeSuggestions = getContextualSuggestions({
    messages,
    userQuery: lastUserText,
    assistantText: lastAssistantText,
    existingSuggestions: rawLastSuggestions,
    medicines: activeMedicines || medicines,
    reminders,
    userProfile,
    activePatient: resolvedPatient,
    currentPage: location.pathname,
  }).slice(0, 3);

  return (
    <>
      {/* Floating Toggle Button - Claude Inspired */}
      <motion.button
        key="dawagpt-floating-trigger"
        initial={{ scale: 0.9, opacity: 0 }}
        animate={{ scale: 1, opacity: 1 }}
        exit={{ scale: 0.9, opacity: 0 }}
        transition={{ duration: 0.2, ease: [0.23, 1, 0.32, 1] }}
        whileTap={{ scale: 0.94 }}
        onPointerDown={() => void NativeService.haptics.tap()}
        onClick={() => {
          setIsOpen(true);
        }}
        className="fixed bottom-16 right-4 z-40 p-0 rounded-full shadow-lg flex items-center justify-center md:hidden overflow-hidden w-14 h-14 group border border-border bg-card active:scale-95 transition-transform duration-150 ease-out focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
        style={{ bottom: 'calc(env(safe-area-inset-bottom, 0px) * 0.35 + 4.5rem)' }}
        aria-label="Open DawaGPT"
      >
        <div className="w-full h-full flex items-center justify-center overflow-hidden">
          <img src="/dawa-gpt.png" alt="" className="w-9 h-9 object-contain transition-transform duration-150 group-hover:scale-105" />
        </div>
      </motion.button>

      <AnimatePresence>
        {isOpen && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.18, ease: "easeOut" }}
            onClick={(e) => {
              if (e.target === e.currentTarget) {
                void NativeService.haptics.tap();
                setIsOpen(false);
              }
            }}
            className="fixed inset-0 z-[60] flex items-end md:items-center justify-center p-0 md:p-6 bg-black/45 backdrop-blur-sm"
          >
            <motion.div
              role="dialog"
              aria-modal="true"
              aria-label="DawaGPT AI Assistant"
              initial={{ y: "100%", opacity: 0.92 }}
              animate={{ y: 0, opacity: 1 }}
              exit={{ y: "100%", opacity: 0.92 }}
              transition={{ duration: 0.28, ease: [0.32, 0.72, 0, 1] }}
              drag="y"
              dragControls={dragControls}
              dragListener={false}
              dragConstraints={{ top: 0, bottom: 0 }}
              dragElastic={{ top: 0.04, bottom: 0.28 }}
              onDragEnd={(_e, info) => {
                if (info.offset.y > 60 || info.velocity.y > 420) {
                  void NativeService.haptics.gesture("end");
                  setIsOpen(false);
                }
              }}
              className="bg-[#f5f5f7] dark:bg-[#161617] w-full md:max-w-3xl h-[88dvh] md:h-[90dvh] max-h-[100dvh] rounded-t-[28px] md:rounded-[24px] shadow-2xl border border-border flex flex-col pointer-events-auto overflow-hidden safe-bottom"
            >
              {/* Top Drag Header Zone */}
              <div
                className="select-none touch-none cursor-grab active:cursor-grabbing shrink-0"
                onPointerDown={(e) => dragControls.start(e)}
                {...panelSwipe}
              >
                {/* Drag handle */}
                <div className="md:hidden flex justify-center pt-3 pb-1">
                  <div className="w-10 h-1 rounded-full bg-muted-foreground/30 hover:bg-muted-foreground/40 transition-colors" />
                </div>
                {/* Header */}
                <div className="px-6 py-4 border-b border-border bg-background/80 backdrop-blur-md flex items-center justify-between">
                  <div className="flex items-center gap-3">
                    <div className="w-9 h-9 rounded-[10px] overflow-hidden border border-border bg-[#f5f5f7] dark:bg-[#272729] flex items-center justify-center shrink-0">
                      <img src="/dawa-gpt.png" alt="Dawa GPT" className="w-7 h-7 object-contain" />
                    </div>
                    <div>
                      <h3 className="font-bold text-base tracking-[-0.022em] text-foreground flex items-center gap-2">
                        DawaGPT
                        {!isOnline && (
                          <span className="text-[10px] font-semibold text-amber-600 dark:text-amber-400 bg-amber-500/15 border border-amber-500/30 px-2 py-0.5 rounded-full">
                            Offline
                          </span>
                        )}
                      </h3>
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {messages.length > 1 && (
                      <button
                        type="button"
                        onClick={() => setConfirmClearOpen(true)}
                        onPointerDown={(e) => e.stopPropagation()}
                        title="Clear conversation"
                        aria-label="Clear conversation"
                        className="w-8 h-8 rounded-full border border-border hover:bg-destructive/10 flex items-center justify-center transition-all active:scale-95 cursor-pointer text-muted-foreground hover:text-destructive"
                      >
                        <Trash2 size={14} />
                      </button>
                    )}
                    <button
                      onClick={() => setIsOpen(false)}
                      onPointerDown={(e) => e.stopPropagation()}
                      className="w-8 h-8 rounded-full border border-border hover:bg-muted/60 flex items-center justify-center transition-all active:scale-95 cursor-pointer text-muted-foreground hover:text-foreground"
                    >
                      <X size={16} />
                    </button>
                  </div>
                </div>
              </div>

              {/* Chat Messages */}
              <div className="relative flex-1 min-h-0 flex flex-col">
                <div
                  ref={scrollRef}
                  onScroll={handleScroll}
                  className="flex-1 overflow-y-auto no-scrollbar p-4 md:p-8 space-y-8 scroll-smooth bg-transparent"
                >
                  <div className="max-w-2xl mx-auto w-full space-y-8">
                    {messages.map((m, index) => {
                      const isLatest = index === messages.length - 1;
                      return (
                        <motion.div
                          key={m.id}
                          ref={isLatest ? latestMessageRef : null}
                          initial={{ opacity: 0, y: 10 }}
                          animate={{ opacity: 1, y: 0 }}
                          className={`flex ${m.role === "user" ? "justify-end" : "justify-start"}`}
                        >
                          <div className={`flex gap-3 max-w-[90%] md:max-w-[85%] min-w-0 ${m.role === "user" ? "flex-row-reverse" : "flex-row"}`}>
                            {m.role === "assistant" && (
                              <div className="w-8 h-8 rounded-[10px] overflow-hidden border border-border bg-[#f5f5f7] dark:bg-[#272729] flex-shrink-0 flex items-center justify-center mt-1">
                                <img src="/dawa-gpt.png" alt="AI" className="w-6 h-6 object-contain" />
                              </div>
                            )}
                            <div className={`min-w-0 ${m.role === "user"
                                ? "bg-primary text-primary-foreground rounded-[18px] rounded-br-[4px] px-4 py-2.5"
                                : "text-foreground leading-relaxed px-1 py-1"
                              }`}>
                              {m.role === "assistant" ? (
                                <div className="prose prose-sm dark:prose-invert max-w-none min-w-0">
                                  <MessageRenderer
                                    text={m.text}
                                    onNavigate={() => setIsOpen(false)}
                                  />
                                  {/* Visible retry button when action object was missing */}
                                  {m.id === actionMissingBotId && !isTyping && (
                                    <motion.div
                                      initial={{ opacity: 0, y: 6 }}
                                      animate={{ opacity: 1, y: 0 }}
                                      className="mt-3 flex items-start"
                                    >
                                      <button
                                        onClick={handleRetryAction}
                                        disabled={isTyping}
                                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold bg-amber-50 dark:bg-amber-900/20 text-amber-700 dark:text-amber-400 border border-amber-200 dark:border-amber-800/50 hover:bg-amber-100 dark:hover:bg-amber-900/30 transition-colors cursor-pointer"
                                      >
                                        <RotateCcw className="w-3 h-3" />
                                        Retry action
                                      </button>
                                    </motion.div>
                                  )}
                                  {/* User confirmation card for destructive or high-impact actions */}
                                  {pendingConfirmAction && m.id === pendingConfirmAction.botId && !isTyping && (
                                    <motion.div
                                      initial={{ opacity: 0, y: 6 }}
                                      animate={{ opacity: 1, y: 0 }}
                                      className="mt-3 p-3 rounded-xl border border-destructive/30 bg-destructive/5 dark:bg-destructive/10 flex flex-col gap-2"
                                    >
                                      <div className="flex items-center gap-2 text-xs font-semibold text-destructive">
                                        <AlertTriangle className="w-4 h-4 shrink-0" />
                                        <span>Confirm Action: {pendingConfirmAction.action.confirmMessage || "Modify or delete clinical record"}</span>
                                      </div>
                                      <div className="flex items-center gap-2 mt-1">
                                        <button
                                          onClick={async () => {
                                            const act = pendingConfirmAction.action;
                                            setPendingConfirmAction(null);
                                            try {
                                              await dispatchAIAction(act);
                                            } catch (err) {
                                              console.error("Action execution error:", err);
                                            }
                                          }}
                                          className="px-3 py-1.5 rounded-lg text-xs font-bold bg-destructive text-destructive-foreground hover:bg-destructive/90 transition-colors cursor-pointer"
                                        >
                                          Approve & Execute
                                        </button>
                                        <button
                                          onClick={() => setPendingConfirmAction(null)}
                                          className="px-3 py-1.5 rounded-lg text-xs font-medium border border-border text-muted-foreground hover:bg-muted transition-colors cursor-pointer"
                                        >
                                          Cancel
                                        </button>
                                      </div>
                                    </motion.div>
                                  )}
                                </div>
                              ) : (
                                <p className="text-sm font-normal leading-relaxed whitespace-pre-wrap">{m.text}</p>
                              )}
                            </div>
                          </div>
                        </motion.div>
                      );
                    })}
                    {isTyping && (
                      <div className="flex justify-start gap-3">
                        <div className="w-8 h-8 rounded-[10px] overflow-hidden border border-border bg-[#f5f5f7] dark:bg-[#272729] flex-shrink-0 flex items-center justify-center mt-1">
                          <img src="/dawa-gpt.png" alt="AI" className="w-6 h-6 object-contain" />
                        </div>
                        <div className="flex items-center gap-1.5 py-3">
                          {[0, 0.15, 0.3].map((delay, i) => (
                            <motion.span
                              key={i}
                              animate={{ opacity: [0.3, 1, 0.3] }}
                              transition={{ duration: 1, repeat: Infinity, delay, ease: "easeInOut" }}
                              className="block w-1.5 h-1.5 rounded-full bg-primary"
                            />
                          ))}
                        </div>
                      </div>
                    )}
                  </div>
                </div>

                {/* Floating Scroll to Latest Message Button */}
                <AnimatePresence>
                  {showScrollBottom && (
                    <motion.button
                      initial={{ opacity: 0, scale: 0.8, y: 10 }}
                      animate={{ opacity: 1, scale: 1, y: 0 }}
                      exit={{ opacity: 0, scale: 0.8, y: 10 }}
                      transition={{ duration: 0.15 }}
                      onClick={scrollToLatestMessage}
                      aria-label="Scroll to latest message"
                      className="absolute bottom-4 right-6 md:right-10 z-20 flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-card/95 text-foreground border border-border shadow-md backdrop-blur-md hover:bg-accent text-xs font-semibold cursor-pointer transition-all active:scale-95"
                    >
                      <ChevronDown className="w-4 h-4 text-primary" />
                      <span>Latest message</span>
                    </motion.button>
                  )}
                </AnimatePresence>
              </div>

              {/* Footer / Input */}
              <div className="p-4 md:p-6 bg-transparent">
                <div className="max-w-2xl mx-auto w-full space-y-3">
                  {/* Prompt Suggestions */}
                  {(messages.length === 0 || lastMsg?.role === "assistant") && activeSuggestions.length > 0 && !isTyping && (
                    <div className="flex flex-nowrap items-center gap-2 overflow-x-auto no-scrollbar pb-1 -mx-1 px-1">
                      {activeSuggestions.map((suggestion, i) => (
                        <button
                          key={i}
                          onClick={() => handleSend(suggestion)}
                          className="whitespace-nowrap px-3.5 py-1.5 rounded-full bg-card border border-border text-xs font-medium text-foreground hover:bg-muted active:scale-95 transition-all shrink-0"
                        >
                          {suggestion}
                        </button>
                      ))}
                    </div>
                  )}

                  <div className="relative flex items-end gap-2 bg-card border border-border rounded-[24px] p-1.5 shadow-sm focus-within:border-primary transition-colors">
                    <textarea
                      ref={textareaRef}
                      value={inputValue}
                      onChange={(e) => setInputValue(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === "Enter" && !e.shiftKey) {
                          e.preventDefault();
                          handleSend(inputValue);
                        }
                      }}
                      placeholder={
                        !isOnline
                          ? "Offline clinical mode — ask about doses, schedules, or vault..."
                          : messages.length > 1
                          ? "Ask a follow-up or command..."
                          : (placeholder || "Send a message or action...")
                      }
                      onFocus={() => setIsFocused(true)}
                      onBlur={() => setIsFocused(false)}
                      enterKeyHint="send"
                      className="bg-transparent border-none text-base sm:text-sm resize-none outline-none px-3 py-2 min-h-[40px] max-h-[160px] overflow-y-auto no-scrollbar placeholder:text-muted-foreground text-foreground w-full font-normal"
                      rows={1}
                    />
                    {isTyping ? (
                      <Button
                        type="button"
                        onClick={handleStopStreaming}
                        size="icon"
                        variant="destructive"
                        title="Stop generating"
                        aria-label="Stop generating"
                        className="rounded-full h-10 w-10 shrink-0 active:scale-95 transition-transform"
                      >
                        <Square size={14} />
                      </Button>
                    ) : (
                      <Button
                        onClick={() => handleSend(inputValue)}
                        disabled={!inputValue.trim()}
                        size="icon"
                        className="rounded-full h-10 w-10 shrink-0 bg-primary hover:bg-primary/90 text-primary-foreground active:scale-95 transition-transform disabled:opacity-40 disabled:cursor-not-allowed"
                      >
                        <Send size={16} />
                      </Button>
                    )}
                  </div>
                  <p className="text-[10px] text-center text-muted-foreground px-4">
                    {!isOnline
                      ? "Offline Clinical Mode active — deterministic guidance, dose logging, reminders, and cabinet actions work offline."
                      : "DawaGPT can make mistakes. Please verify important medical information."}
                  </p>
                </div>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      {isPharmacyModalOpen && (
        <PharmacyFinderModal
          medicine={pharmacyModalMed}
          onClose={() => setIsPharmacyModalOpen(false)}
        />
      )}

      <ConfirmationDialog
        open={confirmClearOpen}
        onOpenChange={setConfirmClearOpen}
        variant="warning"
        eyebrow="01 / DAWAGPT"
        title="Clear Conversation?"
        description="This clears all messages in your current DawaGPT chat thread."
        confirmLabel="Clear Chat"
        onConfirm={handleClearChat}
      />

      {/* Location Permission Modal for Pharmacy Locator */}
      <PermissionRequest
        isOpen={showLocationPermission}
        onClose={() => {
          setShowLocationPermission(false);
          setPendingPharmacyMed(null);
        }}
        onConfirm={async () => {
          setShowLocationPermission(false);
          const target = pendingPharmacyMed;
          setPendingPharmacyMed(null);
          try {
            await requestLocation();
          } catch (err) {
            console.warn("Location request failed:", err);
          }
          setPharmacyModalMed(target);
          setIsPharmacyModalOpen(true);
        }}
        title="Enable Location Services"
        description="Allow Dawa Lens to access your device location to discover the nearest NDA-licensed pharmacies in Uganda and display real-time walking and driving routes."
        icon={Navigation}
        permissionName="Location"
      />
    </>
  );
}
