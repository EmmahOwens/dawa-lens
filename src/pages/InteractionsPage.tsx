import { useEffect, useState } from "react";
import { motion, AnimatePresence } from "framer-motion";
import ReactMarkdown from "react-markdown";
import { useApp } from "@/contexts/AppContext";
import { usePatientScope } from "@/hooks/usePatientScope";
import { checkInteractions, getRxCUI, getSpellingSuggestions } from "@/services/interactionChecker";
import { HolisticInteraction, ParsedInteraction } from "@/types/interactions";
import { isSameDrugSubstance, deduplicateMedicationList } from "@/services/clinicalInteractionsData";
import {
  evaluateOfflineHolisticSafety,
  getAutomaticFoodInteractionsForMeds,
} from "@/services/foodDrugInteractionService";
import { 
  ShieldAlert, AlertTriangle, Info, CheckCircle2, 
  Search, Plus, Trash2, Share2, X, Coffee, Wine, 
  GlassWater, Beef, Salad, Sparkles, Loader2, Brain,
  Utensils
} from "@/lib/icons";
import { RiveMoji } from "@/components/rive/RiveMoji";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { useTranslation } from "react-i18next";
import PremiumLoader from "@/components/PremiumLoader";
import { aiApi } from "@/services/api";
import { toast } from "sonner";
import { NativeService } from "@/services/nativeService";
import { ImpactStyle } from "@/services/nativeService";
import { checkFdaMultiSafety, FdaMultiSafetyResult } from "@/services/openFdaClient";
import FdaBoxedWarningBadge from "@/components/fda/FdaBoxedWarningBadge";
import { MobileWatchdogResolveButton } from "@/components/intelligence/MobileWatchdogResolveButton";
import { buildSafetyConsultPrompt } from "@/lib/safetyPromptBuilder";
import { ScreenHeroImage } from "@/components/ScreenHeroImage";
import { SCREEN_MEDIA } from "@/lib/screenMedia";
import { EditorialEyebrow, EditorialSectionHeader } from "@/components/editorial/EditorialPrimitives";
import {
  Select,
  SelectContent,
  SelectGroup,
  SelectItem,
  SelectLabel,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";

const container = { hidden: {}, show: { transition: { staggerChildren: 0.05 } } };
const item = { hidden: { opacity: 0, y: 12 }, show: { opacity: 1, y: 0 } };

export default function InteractionsPage() {
  const { medicines, userProfile, patients, selectedPatientId, openDawaGPTWithPrompt } = useApp();
  const { scopedMedicines: activeMeds } = usePatientScope();
  const [activeTab, setActiveTab] = useState<"cabinet" | "sandbox">("cabinet");
  const { t } = useTranslation();

  // Deduplicate active medications so duplicates like Ibuprofen + Ibuprofen are neglected
  const { distinctMedications, neglectedDuplicatesCount } = deduplicateMedicationList(activeMeds);

  // Cabinet State
  const [interactions, setInteractions] = useState<ParsedInteraction[]>([]);
  const [loading, setLoading] = useState(activeMeds.length >= 2 && distinctMedications.length >= 2);
  const [animationComplete, setAnimationComplete] = useState(false);
  const [fdaSafety, setFdaSafety] = useState<FdaMultiSafetyResult | null>(null);
  const [neglectedCount, setNeglectedCount] = useState(neglectedDuplicatesCount);

  const hasFdaAlerts = Boolean(
    fdaSafety && (
      (fdaSafety.duplicateTherapies && fdaSafety.duplicateTherapies.length > 0) ||
      (fdaSafety.boxedWarnings && fdaSafety.boxedWarnings.length > 0) ||
      (fdaSafety.contraindicationAlerts && fdaSafety.contraindicationAlerts.length > 0) ||
      (fdaSafety.allergenAlerts && fdaSafety.allergenAlerts.length > 0)
    )
  );

  const handleConsultAllAlerts = () => {
    const prompt = buildSafetyConsultPrompt({
      medNames: distinctMedications.map(m => m.name),
      fdaSafety,
      interactions,
    });
    openDawaGPTWithPrompt(prompt);
  };

  const handleConsultSingleInteraction = (interaction: ParsedInteraction) => {
    const prompt = `I noticed a potential clinical medication interaction between **${interaction.drug1}** and **${interaction.drug2}** (Severity: ${interaction.severity.toUpperCase()}).
Description: "${interaction.description}"

Please provide concise, patient-friendly guidance:
1. What is the real pharmacological risk in simple terms?
2. Can I take these safely with proper spacing (e.g. 2-4 hours apart), or should one be avoided or substituted?
3. What warning symptoms should I watch for, and when should I contact my doctor?`;
    openDawaGPTWithPrompt(prompt);
  };

  // Sandbox State
  const [sandboxDrugs, setSandboxDrugs] = useState<{ name: string; rxcui: string }[]>([]);
  const [searchQuery, setSearchQuery] = useState("");
  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [sandboxInteractions, setSandboxInteractions] = useState<ParsedInteraction[]>([]);
  const [sandboxLoading, setSandboxLoading] = useState(false);
  const [searchingDrug, setSearchingDrug] = useState(false);

  // Holistic/Lifestyle State
  const [lifestyleFactors, setLifestyleFactors] = useState<string[]>([]);
  const [customFactor, setCustomFactor] = useState("");
  const [customFactors, setCustomFactors] = useState<string[]>([]);
  const [holisticLoading, setHolisticLoading] = useState(false);
  const [holisticReport, setHolisticReport] = useState<HolisticInteraction[]>([]);

  // AI Translate State
  const [explanations, setExplanations] = useState<Record<string, { loading: boolean; text: string }>>({});
  const [expandedExplanation, setExpandedExplanation] = useState<string | null>(null);

  const availableFactors = [
    { id: "Alcohol", icon: Wine },
    { id: "Caffeine", icon: Coffee },
    { id: "Dairy", icon: GlassWater },
    { id: "Grapefruit", icon: Salad },
    { id: "High-fat meals", icon: Beef },
  ];

  const popularSuggestions = [
    "Sukuma Wiki (Greens)",
    "Bananas (Potassium)",
    "Green Tea",
    "Mukene (Silverfish)",
    "Matooke",
    "Garlic",
    "Iron Supplements",
    "St. John's Wort",
    "Citrus / Orange Juice",
    "Ginger",
  ];

  const handleTabChange = (tab: "cabinet" | "sandbox") => {
    NativeService.haptics.impact(ImpactStyle.Light);
    setActiveTab(tab);
    setHolisticReport([]); // Clear reports on tab change to prevent mixups
  };

  const toggleFactor = (id: string) => {
    NativeService.haptics.impact(ImpactStyle.Light);
    setLifestyleFactors(prev => 
      prev.includes(id) ? prev.filter(f => f !== id) : [...prev, id]
    );
  };

  const toggleSuggestion = (name: string) => {
    NativeService.haptics.impact(ImpactStyle.Light);
    if (!customFactors.some(f => f.toLowerCase() === name.toLowerCase()) &&
        !availableFactors.some(f => f.id.toLowerCase() === name.toLowerCase())) {
      setCustomFactors(prev => [...prev, name]);
    }
    setLifestyleFactors(prev =>
      prev.includes(name) ? prev.filter(f => f !== name) : [...prev, name]
    );
  };

  const handleAddCustomFactor = (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    const clean = customFactor.trim();
    if (!clean) return;

    NativeService.haptics.impact(ImpactStyle.Medium);

    // If it matches an available factor
    const matchingAvailable = availableFactors.find(
      f => f.id.toLowerCase() === clean.toLowerCase()
    );

    if (matchingAvailable) {
      if (!lifestyleFactors.includes(matchingAvailable.id)) {
        setLifestyleFactors(prev => [...prev, matchingAvailable.id]);
        toast.success(`Selected "${matchingAvailable.id}"`);
      } else {
        toast.info(`"${matchingAvailable.id}" is already selected.`);
      }
      setCustomFactor("");
      return;
    }

    // If it matches an existing custom factor
    const matchingCustom = customFactors.find(
      f => f.toLowerCase() === clean.toLowerCase()
    );

    if (matchingCustom) {
      if (!lifestyleFactors.includes(matchingCustom)) {
        setLifestyleFactors(prev => [...prev, matchingCustom]);
        toast.success(`Selected "${matchingCustom}"`);
      } else {
        toast.info(`"${matchingCustom}" is already selected.`);
      }
      setCustomFactor("");
      return;
    }

    // Brand new custom food / factor
    setCustomFactors(prev => [...prev, clean]);
    setLifestyleFactors(prev => [...prev, clean]);
    setCustomFactor("");
    toast.success(`Added & selected "${clean}"`);
  };

  const removeCustomFactor = (factor: string) => {
    NativeService.haptics.impact(ImpactStyle.Light);
    setCustomFactors(prev => prev.filter(f => f !== factor));
    setLifestyleFactors(prev => prev.filter(f => f !== factor));
    setHolisticReport(prev => prev.filter(r => r.factor.toLowerCase() !== factor.toLowerCase()));
  };

  const clearSelectedFactors = () => {
    NativeService.haptics.impact(ImpactStyle.Medium);
    setLifestyleFactors([]);
    setHolisticReport([]);
    toast.info("Cleared selected factors");
  };

  const currentHolisticMeds = activeTab === "cabinet"
    ? activeMeds
    : sandboxDrugs.map(d => ({ name: d.name, genericName: "" }));

  const autoFoodInteractions = getAutomaticFoodInteractionsForMeds(currentHolisticMeds);
  const displayedHolisticReport =
    holisticReport.length > 0
      ? holisticReport
      : lifestyleFactors.length === 0
      ? autoFoodInteractions
      : [];

  const checkHolistic = async () => {
    const medsToEvaluate = activeTab === "cabinet" 
      ? activeMeds 
      : sandboxDrugs.map(d => ({ name: d.name, genericName: "" }));

    if (medsToEvaluate.length === 0 || lifestyleFactors.length === 0) {
      toast.error("Please add medications and select at least one food or lifestyle factor.");
      return;
    }
    
    NativeService.haptics.impact(ImpactStyle.Medium);
    setHolisticLoading(true);

    // Offline-first fallback: evaluate deterministically against local clinical CSV + rules
    if (typeof navigator !== "undefined" && !navigator.onLine) {
      const offlineResults = evaluateOfflineHolisticSafety(medsToEvaluate, lifestyleFactors);
      setHolisticReport(offlineResults);
      setHolisticLoading(false);
      toast.success(
        `Offline clinical food-drug safety analyzed for ${lifestyleFactors.length} item${lifestyleFactors.length > 1 ? "s" : ""}!`
      );
      return;
    }

    try {
      const res = await aiApi.checkHolisticSafety({
        medicines: medsToEvaluate as any[],
        lifestyleFactors
      }) as { interactions?: HolisticInteraction[] };

      // Strictly ensure only interactions for selected factors are stored
      const rawInteractions = res?.interactions || [];
      const scopedInteractions = rawInteractions.filter(item =>
        lifestyleFactors.some(lf => {
          const lfLower = lf.toLowerCase();
          const itemLower = (item.factor || '').toLowerCase();
          return lfLower === itemLower || itemLower.includes(lfLower) || lfLower.includes(itemLower);
        })
      );

      if (scopedInteractions.length > 0) {
        setHolisticReport(scopedInteractions);
      } else {
        setHolisticReport(evaluateOfflineHolisticSafety(medsToEvaluate, lifestyleFactors));
      }
      toast.success(`Holistic safety analyzed for ${lifestyleFactors.length} item${lifestyleFactors.length > 1 ? 's' : ''}!`);
    } catch (err) {
      console.warn("Holistic AI check failed, falling back to local clinical food-drug database:", err);
      const offlineResults = evaluateOfflineHolisticSafety(medsToEvaluate, lifestyleFactors);
      setHolisticReport(offlineResults);
      toast.success(`Holistic safety analyzed for ${lifestyleFactors.length} item${lifestyleFactors.length > 1 ? 's' : ''} (Offline Clinical Engine).`);
    } finally {
      setHolisticLoading(false);
    }
  };

  // Cabinet Safety Fetch
  useEffect(() => {
    let isMounted = true;
    const fetchInteractions = async () => {
      const currentActiveMeds = activeMeds;

      const { distinctMedications: distinctMeds, neglectedDuplicatesCount: negCount } = deduplicateMedicationList(currentActiveMeds);
      setNeglectedCount(negCount);

      const currentPatient = selectedPatientId ? patients.find(p => p.id === selectedPatientId) : null;
      const ownerAge = userProfile?.dateOfBirth
        ? Math.max(0, new Date().getFullYear() - new Date(userProfile.dateOfBirth).getFullYear())
        : undefined;
      const patientCtx = {
        age: currentPatient ? (currentPatient.age || undefined) : ownerAge,
        gender: currentPatient?.gender || userProfile?.gender || undefined,
        conditions: currentPatient ? (currentPatient.conditions || []) : (userProfile?.conditions || []),
        allergies: currentPatient ? (currentPatient.allergies || []) : (userProfile?.allergies || []),
      };

      if (currentActiveMeds.length < 2 || distinctMeds.length < 2) {
        if (isMounted) {
          setInteractions([]);
          setFdaSafety(null);
          setLoading(false);
        }
        return;
      }
      
      setLoading(true);
      try {
        const [fdaRes, rxNavRes] = await Promise.allSettled([
          checkFdaMultiSafety(distinctMeds, patientCtx),
          checkInteractions(distinctMeds)
        ]);

        if (isMounted) {
          if (fdaRes.status === "fulfilled") {
            setFdaSafety(fdaRes.value);
          } else {
            console.warn('FDA safety check failed:', fdaRes.reason);
            setFdaSafety(null);
          }

          if (rxNavRes.status === "fulfilled") {
            setInteractions(rxNavRes.value);
          } else {
            console.error("Failed to load interactions", rxNavRes.reason);
            setInteractions([]);
          }
        }
      } catch (error) {
        console.error("Failed to load safety data", error);
      } finally {
        if (isMounted) {
          setLoading(false);
        }
      }
    };
    
    if (activeTab === "cabinet") {
      fetchInteractions();
    }
    return () => {
      isMounted = false;
    };
  }, [medicines, activeTab, selectedPatientId, patients, userProfile]);

  // Sandbox Safety Fetch
  useEffect(() => {
    const fetchSandboxInteractions = async () => {
      const { distinctMedications: distinctSandbox } = deduplicateMedicationList(sandboxDrugs);

      const currentPatient = selectedPatientId ? patients.find(p => p.id === selectedPatientId) : null;
      const ownerAge = userProfile?.dateOfBirth
        ? Math.max(0, new Date().getFullYear() - new Date(userProfile.dateOfBirth).getFullYear())
        : undefined;
      const patientCtx = {
        age: currentPatient ? (currentPatient.age || undefined) : ownerAge,
        gender: currentPatient?.gender || userProfile?.gender || undefined,
        conditions: currentPatient ? (currentPatient.conditions || []) : (userProfile?.conditions || []),
        allergies: currentPatient ? (currentPatient.allergies || []) : (userProfile?.allergies || []),
      };

      if (distinctSandbox.length > 0) {
        checkFdaMultiSafety(distinctSandbox.map(d => ({ name: d.name })), patientCtx)
          .then(setFdaSafety)
          .catch(err => console.warn('Sandbox FDA safety check failed:', err));
      } else {
        setFdaSafety(null);
      }

      if (distinctSandbox.length < 2) {
        setSandboxInteractions([]);
        return;
      }
      
      setSandboxLoading(true);
      try {
        const results = await checkInteractions(distinctSandbox);
        setSandboxInteractions(results);
      } catch (error) {
        console.error("Failed to load sandbox interactions", error);
      } finally {
        setSandboxLoading(false);
      }
    };

    if (activeTab === "sandbox") {
      fetchSandboxInteractions();
    }
  }, [sandboxDrugs, activeTab, selectedPatientId, patients, userProfile]);

  // Autocomplete Suggestions Effect
  useEffect(() => {
    if (searchQuery.trim().length < 2) {
      setSuggestions([]);
      return;
    }
    const timer = setTimeout(async () => {
      const list = await getSpellingSuggestions(searchQuery);
      setSuggestions(list);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  // Add drug to sandbox
  const addSandboxDrug = async (drugName: string) => {
    const cleanName = drugName.trim();
    if (!cleanName) return;

    if (sandboxDrugs.some(d => isSameDrugSubstance(d.name, cleanName))) {
      toast.warning(`"${cleanName}" (or a duplicate) is already in the sandbox.`);
      return;
    }

    setSearchingDrug(true);
    try {
      const rxcui = await getRxCUI(cleanName);
      NativeService.haptics.impact(ImpactStyle.Medium);
      setSandboxDrugs(prev => [...prev, { name: cleanName, rxcui: rxcui || "" }]);
      setSearchQuery("");
      setSuggestions([]);
      toast.success(`Added ${cleanName} to sandbox.`);
    } catch (error) {
      console.error(error);
      toast.error("Search failed. Check your internet connection.");
    } finally {
      setSearchingDrug(false);
    }
  };

  const removeSandboxDrug = (target: string) => {
    NativeService.haptics.impact(ImpactStyle.Light);
    setSandboxDrugs(prev => prev.filter(d => d.name !== target && d.rxcui !== target));
  };

  const loadCabinetMeds = () => {
    const added: { name: string; rxcui: string }[] = [];
    distinctMedications.forEach(m => {
      if (!sandboxDrugs.some(d => isSameDrugSubstance(d.name, m.name))) {
        added.push({ name: m.name, rxcui: m.rxcui || "" });
      }
    });

    if (added.length === 0) {
      toast.info("No new unique cabinet medicines to load.");
      return;
    }

    NativeService.haptics.impact(ImpactStyle.Medium);
    setSandboxDrugs(prev => [...prev, ...added]);
    toast.success(`Loaded ${added.length} unique medicine${added.length > 1 ? 's' : ''} from cabinet.`);
  };

  const clearSandbox = () => {
    NativeService.haptics.impact(ImpactStyle.Heavy);
    setSandboxDrugs([]);
    setSandboxInteractions([]);
    toast.success("Sandbox cleared.");
  };

  const buildOfflinePlainEnglish = (
    drug1: string,
    drug2: string,
    technicalDesc: string,
    clinicalDetails?: ParsedInteraction["clinicalDetails"]
  ): string => {
    const riskText = clinicalDetails?.mechanism || technicalDesc;
    const actionText =
      clinicalDetails?.action ||
      (clinicalDetails?.spacingHours
        ? `Space doses of **${drug1}** and **${drug2}** by at least ${clinicalDetails.spacingHours} hours.`
        : `Avoid combining **${drug1}** and **${drug2}** without consulting your doctor or pharmacist.`);
    const monitorText =
      clinicalDetails?.monitoring ||
      `Contact a healthcare provider immediately if you experience unusual dizziness, bleeding, stomach pain, or unexpected symptoms.`;

    return `- **What happens:** ${riskText}\n- **What to do:** ${actionText}\n- **When to seek help:** ${monitorText}`;
  };

  // AI Translation helper
  const translateExplanation = async (
    interactionKey: string,
    drug1: string,
    drug2: string,
    technicalDesc: string,
    clinicalDetails?: ParsedInteraction["clinicalDetails"]
  ) => {
    if (expandedExplanation === interactionKey) {
      setExpandedExplanation(null);
      return;
    }
    
    setExpandedExplanation(interactionKey);

    if (explanations[interactionKey]?.text) return;

    NativeService.haptics.impact(ImpactStyle.Light);

    if (typeof navigator !== "undefined" && !navigator.onLine) {
      setExplanations(prev => ({
        ...prev,
        [interactionKey]: {
          loading: false,
          text: buildOfflinePlainEnglish(drug1, drug2, technicalDesc, clinicalDetails),
        }
      }));
      return;
    }

    setExplanations(prev => ({
      ...prev,
      [interactionKey]: { loading: true, text: "" }
    }));

    try {
      const response = await aiApi.chat({
        messages: [
          {
            role: "user",
            text: `Explain this clinical drug-drug interaction in simple, plain English for a patient.
Keep it extremely concise (maximum 3 bullet points, under 80 words total).
Detail:
- The specific risk in simple terms
- Clear instructions on what the patient should do (spacing, avoidance)
- Clear advice on when to call a doctor

Technical Description: "${technicalDesc}" between "${drug1}" and "${drug2}".`
          }
        ],
        medicines: [],
        userProfile: null,
        doseLogs: []
      });

      setExplanations(prev => ({
        ...prev,
        [interactionKey]: {
          loading: false,
          text:
            response?.text ||
            buildOfflinePlainEnglish(drug1, drug2, technicalDesc, clinicalDetails),
        }
      }));
    } catch (err) {
      console.warn("AI Translation unavailable, using offline clinical summary:", err);
      setExplanations(prev => ({
        ...prev,
        [interactionKey]: {
          loading: false,
          text: buildOfflinePlainEnglish(drug1, drug2, technicalDesc, clinicalDetails),
        }
      }));
    }
  };

  const handleShareReport = async () => {
    NativeService.haptics.impact(ImpactStyle.Medium);
    let reportText = `🛡️ Dawa Lens Safety & Interactions Report\n`;
    reportText += `Generated on: ${new Date().toLocaleDateString()}\n\n`;

    if (activeTab === "cabinet") {
      reportText += `=== CABINET MEDICATIONS ===\n`;
      if (medicines.length === 0) {
        reportText += `No medications currently in cabinet.\n`;
      } else {
        medicines.forEach(m => {
          reportText += `- ${m.name}${m.genericName ? ` (${m.genericName})` : ""}\n`;
        });
      }
      reportText += `\n`;

      if (interactions.length > 0) {
        reportText += `Detected Interactions (${interactions.length}):\n`;
        interactions.forEach(inter => {
          const sev = inter.severity === "high" ? "🚨 SEVERE" : "⚠️ WARNING";
          reportText += `[${sev}] ${inter.drug1} & ${inter.drug2}\n`;
          reportText += `${inter.description}\n\n`;
        });
      }
    } else {
      reportText += `=== SANDBOX MEDICATIONS ===\n`;
      if (sandboxDrugs.length === 0) {
        reportText += `No medications currently in sandbox.\n`;
      } else {
        sandboxDrugs.forEach(d => {
          reportText += `- ${d.name}\n`;
        });
      }
      reportText += `\n`;

      if (sandboxInteractions.length > 0) {
        reportText += `Sandbox Interactions (${sandboxInteractions.length}):\n`;
        sandboxInteractions.forEach(inter => {
          const sev = inter.severity === "high" ? "🚨 SEVERE" : "⚠️ WARNING";
          reportText += `[${sev}] ${inter.drug1} & ${inter.drug2}\n`;
          reportText += `${inter.description}\n\n`;
        });
      }
    }

    if (displayedHolisticReport.length > 0) {
      reportText += `=== HOLISTIC & LIFESTYLE SAFETY ===\n`;
      displayedHolisticReport.forEach(h => {
        reportText += `[${h.risk.toUpperCase()} RISK] ${h.factor}\n`;
        if (h.affectedMedicines && h.affectedMedicines.length > 0) {
          reportText += `Affects: ${h.affectedMedicines.join(", ")}\n`;
        }
        if (h.mechanism) {
          reportText += `Mechanism: ${h.mechanism}\n`;
        }
        reportText += `Explanation: ${h.explanation.replace(/[*#]/g, "")}\n`;
        reportText += `Advice: ${h.advice.replace(/[*#]/g, "")}\n\n`;
      });
    }

    reportText += `Disclaimer: This report is generated by Dawa Lens for informational purposes. Always consult a healthcare professional before changing your medication regimen.`;

    try {
      if (typeof navigator !== "undefined" && navigator.share) {
        await navigator.share({
          title: "Medication Safety Report",
          text: reportText,
        });
      } else {
        await navigator.clipboard.writeText(reportText);
        toast.success("Safety report copied to clipboard!");
      }
    } catch (err) {
      console.error("Share failed", err);
      try {
        await navigator.clipboard.writeText(reportText);
        toast.success("Safety report copied to clipboard!");
      } catch (clipErr) {
        toast.error("Failed to share or copy report.");
      }
    }
  };

  return (
    <div className="w-full pt-2 sm:pt-4 pb-10">
      {activeTab === "cabinet" && medicines.length >= 2 && loading && !animationComplete && (
        <PremiumLoader
          onComplete={() => setAnimationComplete(true)}
          durationPerStep={1000}
        />
      )}

      {/* Unified Editorial Split Hero (eliminates duplicate H1) */}
      <ScreenHeroImage
        asH1
        indexLabel="01"
        src={SCREEN_MEDIA.interactionsSafety.src}
        lqip={SCREEN_MEDIA.interactionsSafety.lqip}
        alt="Pharmacist consulting with a patient about medication safety"
        eyebrow="Clinical Safety · Interaction Guard"
        title={activeTab === "cabinet" ? t("safety.title") : "Safety Sandbox"}
        accentWord={activeTab === "cabinet" ? "Interactions" : "Sandbox"}
        subtitle={
          activeTab === "cabinet"
            ? t("safety.subtitle")
            : "Test pharmacological interactions between arbitrary medicines and local Ugandan diets."
        }
        metrics={[
          { label: "Active Meds", value: distinctMedications.length },
          {
            label: "Conflicts",
            value:
              activeTab === "cabinet" ? interactions.length : sandboxInteractions.length,
          },
        ]}
        actions={
          <button
            type="button"
            onClick={handleShareReport}
            className="inline-flex items-center gap-2 h-9 px-4 rounded-full border border-border bg-card hover:bg-secondary text-foreground text-[12.5px] font-medium transition-colors active:scale-95"
            title="Share Report"
          >
            <Share2 size={14} />
            <span>Share Report</span>
          </button>
        }
      />

      {/* Editorial Segmented Pill Switcher */}
      <div className="editorial-segment-rail w-full grid grid-cols-2 mb-6">
        <button
          type="button"
          onClick={() => handleTabChange("cabinet")}
          className={`py-2.5 rounded-full text-[13px] font-medium transition-all ${
            activeTab === "cabinet"
              ? "editorial-segment-active"
              : "text-muted-foreground hover:text-foreground"
          }`}
        >
          Cabinet Safety
        </button>
        <button
          type="button"
          onClick={() => handleTabChange("sandbox")}
          className={`py-2.5 rounded-full text-[13px] font-medium transition-all ${
            activeTab === "sandbox"
              ? "editorial-segment-active"
              : "text-muted-foreground hover:text-foreground"
          }`}
        >
          Safety Sandbox
        </button>
      </div>

      {/* Clinical Disclaimer */}
      <div className="mb-8 p-4 rounded-[20px] border border-border/75 bg-secondary/45">
        <div className="flex items-start gap-3 text-muted-foreground">
          <Info size={15} className="mt-0.5 shrink-0 text-amber-600 dark:text-amber-400" />
          <div className="text-[12px] leading-relaxed">
            <p className="editorial-mono text-[9.5px] text-foreground mb-1">
              {t("safety.disclaimer_title")}
            </p>
            <p>{t("safety.disclaimer_body")}</p>
          </div>
        </div>
      </div>

      {/* TAB 1: CABINET SAFETY */}
      {activeTab === "cabinet" && (
        <div className="space-y-6">
          {/* FDA Multi-Drug Clinical Safety Alerts (Duplicate Therapy, Boxed Warnings, Contraindications, Allergens) */}
          {!loading && hasFdaAlerts && fdaSafety && (
            <motion.div initial={{ opacity: 0, y: -10 }} animate={{ opacity: 1, y: 0 }} className="space-y-3">
              <div className="flex items-center gap-2 pb-1 border-b border-border/40">
                <ShieldAlert size={16} className="text-red-500" />
                <h3 className="text-xs font-black uppercase tracking-wider text-foreground">
                  FDA Clinical Safety Intelligence
                </h3>
              </div>

              {/* Mobile Watchdog Resolve Action */}
              <MobileWatchdogResolveButton
                onClick={handleConsultAllAlerts}
                conflictCount={
                  (fdaSafety.duplicateTherapies?.length || 0) +
                  (fdaSafety.boxedWarnings?.length || 0) +
                  (fdaSafety.contraindicationAlerts?.length || 0) +
                  (fdaSafety.allergenAlerts?.length || 0) +
                  interactions.length
                }
                isCritical={Boolean(
                  fdaSafety.hasCriticalAlert ||
                  (fdaSafety.boxedWarnings && fdaSafety.boxedWarnings.length > 0) ||
                  (fdaSafety.contraindicationAlerts && fdaSafety.contraindicationAlerts.length > 0)
                )}
                label={
                  Boolean(
                    fdaSafety.hasCriticalAlert ||
                    (fdaSafety.boxedWarnings && fdaSafety.boxedWarnings.length > 0) ||
                    (fdaSafety.contraindicationAlerts && fdaSafety.contraindicationAlerts.length > 0)
                  )
                    ? "Ask DawaGPT to Resolve"
                    : "Consult DawaGPT on Safety"
                }
              />

              {/* Duplicate Therapies */}
              {fdaSafety.duplicateTherapies?.map((dup, i) => (
                <div key={`dup-${i}`} className="rounded-2xl border-2 border-amber-500/40 bg-amber-500/10 p-4 shadow-sm">
                  <div className="flex items-start gap-3">
                    <AlertTriangle size={20} className="text-amber-500 shrink-0 mt-0.5" />
                    <div>
                      <div className="flex items-center gap-2 mb-1 flex-wrap">
                        <span className="text-[10px] font-black uppercase tracking-wider text-amber-500 bg-amber-500/20 px-2.5 py-0.5 rounded-full border border-amber-500/30">
                          Duplicate Therapy
                        </span>
                        <span className="text-xs font-bold text-foreground">
                          {dup.drug1} + {dup.drug2}
                        </span>
                      </div>
                      <p className="text-xs text-foreground/90 font-medium leading-relaxed mb-1">
                        {dup.warning}
                      </p>
                      <p className="text-[10px] text-muted-foreground font-semibold">
                        Shared Established Pharmacologic Class (EPC): {dup.sharedClass}
                      </p>
                    </div>
                  </div>
                </div>
              ))}

              {/* Boxed Warnings */}
              {fdaSafety.boxedWarnings?.map((bw, i) => (
                <FdaBoxedWarningBadge key={`bw-${i}`} warning={bw.warning} drugName={bw.drugName} />
              ))}

              {/* Contraindications */}
              {fdaSafety.contraindicationAlerts?.map((ca, i) =>
                ca.conflicts.map((c, j) => (
                  <div key={`contra-${i}-${j}`} className="rounded-2xl border border-red-500/30 bg-red-500/10 p-3.5 flex items-start gap-3">
                    <ShieldAlert size={18} className="text-red-500 shrink-0 mt-0.5" />
                    <div>
                      <span className="text-[10px] font-bold uppercase tracking-wider text-red-400 bg-red-500/20 px-2 py-0.5 rounded-full border border-red-500/30">
                        Comorbidity Conflict: {c.condition}
                      </span>
                      <p className="text-xs font-bold text-foreground mt-1">{ca.drugName}</p>
                      <p className="text-xs text-foreground/80 font-medium leading-relaxed">{c.detail}</p>
                    </div>
                  </div>
                ))
              )}

              {/* Allergens */}
              {fdaSafety.allergenAlerts?.map((aa, i) =>
                aa.conflicts.map((a, j) => (
                  <div key={`allergen-${i}-${j}`} className="rounded-2xl border border-amber-500/30 bg-amber-500/10 p-3.5 flex items-start gap-3">
                    <AlertTriangle size={18} className="text-amber-500 shrink-0 mt-0.5" />
                    <div>
                      <span className="text-[10px] font-bold uppercase tracking-wider text-amber-400 bg-amber-500/20 px-2 py-0.5 rounded-full border border-amber-500/30">
                        Inactive Ingredient Allergen: {a.allergy}
                      </span>
                      <p className="text-xs font-bold text-foreground mt-1">{aa.drugName}</p>
                      <p className="text-xs text-foreground/80 font-medium leading-relaxed">{a.detail}</p>
                    </div>
                  </div>
                ))
              )}
            </motion.div>
          )}

          {/* Smart Deduplication Notice */}
          {neglectedCount > 0 && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              className="rounded-2xl border border-primary/20 bg-primary/5 p-3.5 flex items-center justify-between gap-3 shadow-sm"
            >
              <div className="flex items-start gap-2.5">
                <Info size={16} className="text-primary mt-0.5 shrink-0" />
                <div className="text-xs text-foreground leading-relaxed">
                  <span className="font-bold text-primary mr-1">Smart Deduplication:</span>
                  Neglected {neglectedCount} duplicate medication {neglectedCount === 1 ? 'entry' : 'entries'} (e.g. same active drug substance). Evaluating interactions across your distinct medications.
                </div>
              </div>
              <Badge variant="outline" className="hidden sm:inline-flex text-[9px] font-bold uppercase tracking-wider text-primary border-primary/30 shrink-0">
                Duplicates Neglected
              </Badge>
            </motion.div>
          )}

          {activeMeds.length < 2 && (
            <motion.div 
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              className="premium-card p-12 text-center"
            >
              <div className="mx-auto w-14 h-14 rounded-full bg-muted/50 flex items-center justify-center mb-4 text-muted-foreground/40">
                <ShieldAlert size={24} />
              </div>
              <p className="text-sm text-muted-foreground font-semibold">
                {t("safety.no_medicines")}
              </p>
            </motion.div>
          )}

          {activeMeds.length >= 2 && distinctMedications.length < 2 && (
            <motion.div 
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              className="rounded-2xl border border-dashed border-amber-500/30 bg-amber-500/5 p-8 text-center"
            >
              <div className="mx-auto w-12 h-12 rounded-full bg-amber-500/10 flex items-center justify-center mb-3 text-amber-500">
                <Info size={22} />
              </div>
              <h4 className="font-bold text-sm text-foreground mb-1">
                Single Unique Medication Detected
              </h4>
              <p className="text-xs text-muted-foreground max-w-md mx-auto leading-relaxed">
                Your cabinet contains duplicate records of the same medication ({distinctMedications[0]?.name}). Duplicates were neglected. Add another different medication to evaluate drug-drug interactions.
              </p>
            </motion.div>
          )}

          {distinctMedications.length >= 2 && loading && (
            <div className="space-y-4">
              <Skeleton className="h-[100px] w-full rounded-2xl" />
              <Skeleton className="h-[100px] w-full rounded-2xl" />
            </div>
          )}

          {distinctMedications.length >= 2 && !loading && interactions.length === 0 && !hasFdaAlerts && (
            <motion.div 
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              className="rounded-2xl bg-emerald-500/5 border border-emerald-500/20 p-8 text-center"
            >
              <CheckCircle2 className="h-10 w-10 text-emerald-500/80 mx-auto mb-4" />
              <h3 className="font-bold text-emerald-600 dark:text-emerald-400 tracking-tight">{t("safety.no_interactions")}</h3>
            </motion.div>
          )}

          {distinctMedications.length >= 2 && !loading && interactions.length > 0 && (
            <motion.div 
              variants={container} 
              initial="hidden" 
              animate="show" 
              className="space-y-4"
            >
              <h3 className="section-title flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 text-warning" />
                {t("safety.detected")} ({interactions.length})
              </h3>
              {interactions.map((interaction, idx) => {
                const key = `cabinet-${idx}`;
                const isExpanded = expandedExplanation === key;
                return (
                  <motion.div
                    key={idx}
                    variants={item}
                    className="editorial-card p-5 sm:p-6 overflow-hidden relative"
                  >
                    <div
                      className={`absolute top-5 bottom-5 left-0 w-[3px] rounded-r-full ${
                        interaction.severity === "high" ? "bg-destructive" : "bg-amber-500"
                      }`}
                    />

                    <div className="flex justify-between items-start gap-3 mb-2.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-medium text-[16px] text-card-foreground capitalize tracking-[-0.02em]">
                          {interaction.drug1}
                        </span>
                        <span className="editorial-mono text-[9.5px] text-muted-foreground/60">
                          +
                        </span>
                        <span className="font-medium text-[16px] text-card-foreground capitalize tracking-[-0.02em]">
                          {interaction.drug2}
                        </span>
                      </div>
                      {interaction.severity === "high" ? (
                        <Badge
                          variant="destructive"
                          className="ml-2 px-2.5 py-0.5 editorial-mono text-[9px] rounded-full"
                        >
                          {t("safety.severe")}
                        </Badge>
                      ) : (
                        <Badge
                          variant="secondary"
                          className="bg-amber-500/15 text-amber-700 dark:text-amber-300 border border-amber-500/25 px-2.5 py-0.5 editorial-mono text-[9px] rounded-full"
                        >
                          {t("safety.warning")}
                        </Badge>
                      )}
                    </div>

                    {/* Clinical Details Badges */}
                    {interaction.clinicalDetails && (
                      <div className="flex flex-wrap items-center gap-2 mb-3">
                        {interaction.clinicalDetails.title && (
                          <span className="text-[13px] font-medium text-foreground mr-1">
                            {interaction.clinicalDetails.title}
                          </span>
                        )}
                        {interaction.clinicalDetails.spacingHours !== undefined ? (
                          <span className="editorial-mono text-[9.5px] text-amber-700 dark:text-amber-300 bg-amber-500/10 border border-amber-500/25 px-2.5 py-0.5 rounded-full">
                            Space by {interaction.clinicalDetails.spacingHours}+ hrs
                          </span>
                        ) : interaction.severity === "high" ? (
                          <span className="editorial-mono text-[9.5px] text-destructive bg-destructive/10 border border-destructive/25 px-2.5 py-0.5 rounded-full">
                            Avoid Combination
                          </span>
                        ) : null}
                        {interaction.clinicalDetails.organRisk && (
                          <span className="editorial-mono text-[9.5px] text-muted-foreground bg-secondary border border-border/70 px-2.5 py-0.5 rounded-full">
                            Target: {interaction.clinicalDetails.organRisk}
                          </span>
                        )}
                      </div>
                    )}

                    <p className="text-[13.5px] text-muted-foreground leading-[1.58] mb-4">
                      {interaction.description}
                    </p>

                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        onClick={() => translateExplanation(key, interaction.drug1, interaction.drug2, interaction.description, interaction.clinicalDetails)}
                        className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-primary/10 hover:bg-primary/15 text-primary text-[11px] font-semibold transition-all active:scale-95"
                      >
                        {explanations[key]?.loading ? (
                          <Loader2 size={12} className="animate-spin" />
                        ) : (
                          <Sparkles size={12} />
                        )}
                        {isExpanded ? "Close Breakdown" : "AI Plain English Translation"}
                      </button>

                      <button
                        onClick={() => handleConsultSingleInteraction(interaction)}
                        className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-secondary hover:bg-secondary/80 text-foreground text-[11px] font-semibold transition-all active:scale-95"
                      >
                        <Brain size={12} />
                        Consult DawaGPT
                      </button>
                    </div>

                    <AnimatePresence>
                      {isExpanded && (
                        <motion.div
                          initial={{ height: 0, opacity: 0 }}
                          animate={{ height: "auto", opacity: 1 }}
                          exit={{ height: 0, opacity: 0 }}
                          className="mt-4 pt-4 border-t border-border/40 overflow-hidden"
                        >
                          <div className="bg-muted/10 p-3.5 rounded-xl border border-border/30">
                            <h4 className="text-[9px] font-bold uppercase tracking-widest text-primary mb-2 flex items-center gap-1">
                              <Brain size={10} /> AI Breakdown Guidance
                            </h4>
                            {explanations[key]?.loading ? (
                              <div className="space-y-1.5">
                                <Skeleton className="h-3 w-full" />
                                <Skeleton className="h-3 w-5/6" />
                              </div>
                            ) : (
                              <div className="text-xs text-foreground leading-relaxed font-medium prose prose-sm dark:prose-invert max-w-none">
                                <ReactMarkdown
                                  components={{
                                    p: ({ children }) => <p className="mb-1 last:mb-0">{children}</p>,
                                    strong: ({ children }) => <strong className="font-bold text-foreground">{children}</strong>,
                                    b: ({ children }) => <b className="font-bold text-foreground">{children}</b>,
                                    ul: ({ children }) => <ul className="list-disc pl-4 space-y-1 my-1">{children}</ul>,
                                    li: ({ children }) => <li className="text-muted-foreground">{children}</li>,
                                  }}
                                >
                                  {explanations[key]?.text}
                                </ReactMarkdown>
                              </div>
                            )}
                          </div>
                        </motion.div>
                      )}
                    </AnimatePresence>
                  </motion.div>
                );
              })}
            </motion.div>
          )}
        </div>
      )}

      {/* TAB 2: SAFETY SANDBOX */}
      {activeTab === "sandbox" && (
        <div className="space-y-6">
          <div className="premium-card p-5">
            <h3 className="text-sm font-bold uppercase tracking-wider text-muted-foreground mb-4">Sandbox Drug Inventory</h3>
            
            {/* Search Input */}
            <div className="relative w-full mb-2">
              <input
                type="text"
                placeholder="Search and add a drug (e.g. Aspirin, Ibuprofen)"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="w-full pl-10 pr-4 py-3 rounded-xl bg-muted/40 border border-border/40 focus:outline-none focus:border-primary/50 text-sm text-foreground placeholder:text-muted-foreground/60"
              />
              <Search className="absolute left-3.5 top-3.5 text-muted-foreground/50" size={16} />
              {searchingDrug && <Loader2 className="absolute right-3.5 top-3.5 text-primary animate-spin" size={16} />}
            </div>

            {/* Spelling Suggestions */}
            <AnimatePresence>
              {suggestions.length > 0 && (
                <motion.div
                  initial={{ opacity: 0, y: -5 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -5 }}
                  className="bg-card border border-border/50 rounded-xl p-2.5 max-h-40 overflow-y-auto no-scrollbar mb-4 flex flex-wrap gap-2 shadow-inner"
                >
                  <p className="w-full text-[9px] font-bold uppercase tracking-wider text-muted-foreground/75 px-1 mb-1">Suggestions:</p>
                  {suggestions.map(s => (
                    <button
                      key={s}
                      onClick={() => addSandboxDrug(s)}
                      className="px-2.5 py-1 text-xs font-semibold rounded-lg bg-primary/5 border border-primary/10 text-primary hover:bg-primary hover:text-primary-foreground transition-all flex items-center gap-1 active:scale-95"
                    >
                      <Plus size={10} />
                      {s}
                    </button>
                  ))}
                </motion.div>
              )}
            </AnimatePresence>

            {/* Custom Input Add Button when suggestions are empty but typing is done */}
            {searchQuery.trim().length >= 2 && suggestions.length === 0 && !searchingDrug && (
              <button
                onClick={() => addSandboxDrug(searchQuery)}
                className="flex items-center gap-1.5 text-xs text-primary font-bold px-1 mb-4 active:scale-95"
              >
                <Plus size={14} /> Add "{searchQuery}" directly
              </button>
            )}

            {/* Controls */}
            <div className="flex flex-wrap gap-2 mt-4 pt-4 border-t border-border/40">
              <button
                onClick={loadCabinetMeds}
                className="flex-1 sm:flex-initial justify-center px-4 py-2.5 text-[10px] font-bold uppercase tracking-wider rounded-xl bg-primary/10 border border-primary/20 text-primary hover:bg-primary/20 transition-all flex items-center gap-1.5 min-h-[40px]"
              >
                <Plus size={12} /> Load Cabinet Meds
              </button>
              {sandboxDrugs.length > 0 && (
                <button
                  onClick={clearSandbox}
                  className="flex-1 sm:flex-initial justify-center px-4 py-2.5 text-[10px] font-bold uppercase tracking-wider rounded-xl bg-destructive/10 border border-destructive/20 text-destructive hover:bg-destructive/20 transition-all flex items-center gap-1.5 min-h-[40px]"
                >
                  <Trash2 size={12} /> Clear Sandbox
                </button>
              )}
            </div>
          </div>

          {/* Currently Added Sandbox Drugs */}
          <AnimatePresence>
            {sandboxDrugs.length > 0 && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                className="flex flex-wrap gap-2 mb-4 bg-card border border-border/40 p-4 rounded-xl shadow-sm"
              >
                <p className="w-full text-[10px] font-bold uppercase tracking-widest text-muted-foreground/60 mb-1">Sandbox Drugs ({sandboxDrugs.length})</p>
                {sandboxDrugs.map((d, index) => (
                  <motion.div
                    key={`${d.name}-${index}`}
                    initial={{ scale: 0.9, opacity: 0 }}
                    animate={{ scale: 1, opacity: 1 }}
                    exit={{ scale: 0.9, opacity: 0 }}
                    className="flex items-center gap-1.5 bg-muted/60 px-3 py-1.5 rounded-xl border border-border/50 text-foreground"
                  >
                    <span className="text-xs font-semibold lowercase capitalize">{d.name}</span>
                    <button
                      onClick={() => removeSandboxDrug(d.name)}
                      className="text-muted-foreground hover:text-destructive transition-colors ml-1"
                    >
                      <X size={12} />
                    </button>
                  </motion.div>
                ))}
              </motion.div>
            )}
          </AnimatePresence>

          {/* Interactions Results */}
          {sandboxDrugs.length < 2 ? (
            <div className="p-8 border border-dashed border-border/50 rounded-2xl text-center opacity-60 bg-muted/5">
              <ShieldAlert className="mx-auto text-muted-foreground mb-3" size={24} />
              <p className="text-xs font-semibold text-muted-foreground">Add at least two medications to sandbox to check for drug-drug interactions.</p>
            </div>
          ) : sandboxLoading ? (
            <div className="space-y-4">
              <Skeleton className="h-[100px] w-full rounded-2xl" />
              <Skeleton className="h-[100px] w-full rounded-2xl" />
            </div>
          ) : sandboxInteractions.length === 0 ? (
            <div className="rounded-2xl bg-emerald-500/5 border border-emerald-500/20 p-8 text-center">
              <CheckCircle2 className="h-10 w-10 text-emerald-500/80 mx-auto mb-4" />
              <h3 className="font-bold text-emerald-600 dark:text-emerald-400 tracking-tight">No drug-drug interactions detected between Sandbox medicines.</h3>
            </div>
          ) : (
            <div className="space-y-4">
              <h3 className="section-title flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 text-warning" />
                Sandbox Interactions Detected ({sandboxInteractions.length})
              </h3>
              {sandboxInteractions.map((interaction, idx) => {
                const key = `sandbox-${idx}`;
                const isExpanded = expandedExplanation === key;
                return (
                  <motion.div 
                    key={idx} 
                    className="rounded-xl border border-border/50 bg-card p-5 shadow-sm overflow-hidden relative transition-all hover:bg-accent/5"
                  >
                    <div className={`absolute top-0 left-0 w-1 h-full ${interaction.severity === 'high' ? 'bg-destructive' : 'bg-warning'}`} />
                    
                    <div className="flex justify-between items-start mb-2">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="font-bold text-sm text-card-foreground lowercase capitalize tracking-tight">{interaction.drug1}</span>
                        <span className="text-muted-foreground text-[10px] font-bold uppercase opacity-50">&</span>
                        <span className="font-bold text-sm text-card-foreground lowercase capitalize tracking-tight">{interaction.drug2}</span>
                      </div>
                      {interaction.severity === 'high' ? (
                        <Badge variant="destructive" className="ml-2 px-2 py-0 text-[9px] uppercase font-bold tracking-widest">{t("safety.severe")}</Badge>
                      ) : (
                        <Badge variant="secondary" className="bg-warning/10 text-amber-800 dark:text-amber-300 px-2 py-0 text-[9px] uppercase font-bold tracking-widest">{t("safety.warning")}</Badge>
                      )}
                    </div>

                    {/* Clinical Details Badges */}
                    {interaction.clinicalDetails && (
                      <div className="flex flex-wrap items-center gap-1.5 mb-2.5">
                        {interaction.clinicalDetails.title && (
                          <span className="text-xs font-bold text-foreground mr-1">
                            {interaction.clinicalDetails.title}
                          </span>
                        )}
                        {interaction.clinicalDetails.spacingHours !== undefined ? (
                          <span className="text-[10px] font-bold text-amber-600 dark:text-amber-400 bg-amber-500/10 border border-amber-500/20 px-2 py-0.5 rounded-md">
                            ⏰ Space by {interaction.clinicalDetails.spacingHours}+ hours
                          </span>
                        ) : interaction.severity === 'high' ? (
                          <span className="text-[10px] font-bold text-destructive bg-destructive/10 border border-destructive/20 px-2 py-0.5 rounded-md">
                            🚫 Avoid Combination
                          </span>
                        ) : null}
                        {interaction.clinicalDetails.organRisk && (
                          <span className="text-[10px] font-semibold text-muted-foreground bg-muted/40 border border-border/40 px-2 py-0.5 rounded-md">
                            Target: {interaction.clinicalDetails.organRisk}
                          </span>
                        )}
                      </div>
                    )}

                    <p className="text-xs text-muted-foreground leading-relaxed font-medium mb-3">
                      {interaction.description}
                    </p>

                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        onClick={() => translateExplanation(key, interaction.drug1, interaction.drug2, interaction.description, interaction.clinicalDetails)}
                        className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-primary/5 hover:bg-primary/10 text-primary text-[10px] font-bold uppercase tracking-wider transition-all"
                      >
                        {explanations[key]?.loading ? (
                          <Loader2 size={12} className="animate-spin" />
                        ) : (
                          <Sparkles size={12} />
                        )}
                        {isExpanded ? "Close Breakdown" : "AI Plain English Translation"}
                      </button>

                      <button
                        onClick={() => handleConsultSingleInteraction(interaction)}
                        className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-secondary/80 hover:bg-secondary text-secondary-foreground text-[10px] font-bold uppercase tracking-wider transition-all"
                      >
                        <Brain size={12} />
                        Consult DawaGPT
                      </button>
                    </div>

                    <AnimatePresence>
                      {isExpanded && (
                        <motion.div
                          initial={{ height: 0, opacity: 0 }}
                          animate={{ height: "auto", opacity: 1 }}
                          exit={{ height: 0, opacity: 0 }}
                          className="mt-4 pt-4 border-t border-border/40 overflow-hidden"
                        >
                          <div className="bg-muted/10 p-3.5 rounded-xl border border-border/30">
                            <h4 className="text-[9px] font-bold uppercase tracking-widest text-primary mb-2 flex items-center gap-1">
                              <Brain size={10} /> AI Breakdown Guidance
                            </h4>
                            {explanations[key]?.loading ? (
                              <div className="space-y-1.5">
                                <Skeleton className="h-3 w-full" />
                                <Skeleton className="h-3 w-5/6" />
                              </div>
                            ) : (
                              <div className="text-xs text-foreground leading-relaxed font-medium prose prose-sm dark:prose-invert max-w-none">
                                <ReactMarkdown
                                  components={{
                                    p: ({ children }) => <p className="mb-1 last:mb-0">{children}</p>,
                                    strong: ({ children }) => <strong className="font-bold text-foreground">{children}</strong>,
                                    b: ({ children }) => <b className="font-bold text-foreground">{children}</b>,
                                    ul: ({ children }) => <ul className="list-disc pl-4 space-y-1 my-1">{children}</ul>,
                                    li: ({ children }) => <li className="text-muted-foreground">{children}</li>,
                                  }}
                                >
                                  {explanations[key]?.text}
                                </ReactMarkdown>
                              </div>
                            )}
                          </div>
                        </motion.div>
                      )}
                    </AnimatePresence>
                  </motion.div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Holistic Safety Section (Used dynamically on active medication set) */}
      <motion.div
        initial={{ opacity: 0, y: 16 }}
        animate={{ opacity: 1, y: 0 }}
        className="mt-12 pt-10 border-t border-border/70"
      >
        <div className="flex flex-wrap items-end justify-between gap-4 mb-6">
          <div className="space-y-1.5">
            <EditorialEyebrow
              index="02"
              label="Local Diet & Lifestyle Matrix"
              dotColor="bg-primary"
            />
            <div className="flex items-center gap-2.5 flex-wrap">
              <h2 className="editorial-display text-[26px] sm:text-[30px] font-medium text-foreground leading-[1.06]">
                Holistic &amp; Food Safety
              </h2>
              {lifestyleFactors.length > 0 && (
                <Badge
                  variant="outline"
                  className="editorial-mono text-[9.5px] bg-primary/10 text-primary border-primary/25 rounded-full px-2.5 py-0.5"
                >
                  {lifestyleFactors.length} selected
                </Badge>
              )}
            </div>
            <p className="text-[13px] text-muted-foreground">
              Check specific foods, Ugandan staples, herbs, and drinks against your{" "}
              {activeTab === "cabinet" ? "cabinet" : "sandbox"} medications.
            </p>
          </div>
          <div className="flex items-center gap-2">
            {lifestyleFactors.length > 0 && (
              <button
                type="button"
                onClick={clearSelectedFactors}
                className="h-10 px-4 rounded-full border border-border text-muted-foreground hover:text-foreground text-[12px] font-medium transition-colors hover:bg-secondary"
              >
                Clear
              </button>
            )}
            <button
              type="button"
              onClick={checkHolistic}
              disabled={
                holisticLoading ||
                lifestyleFactors.length === 0 ||
                (activeTab === "cabinet" ? medicines.length === 0 : sandboxDrugs.length === 0)
              }
              className="h-10 px-5 rounded-full bg-primary text-primary-foreground hover:bg-primary/90 shadow-sm shadow-primary/20 text-[12.5px] font-medium disabled:opacity-45 transition-all active:scale-95 inline-flex items-center gap-2"
            >
              {holisticLoading ? (
                <Loader2 size={13} className="animate-spin" />
              ) : (
                <Sparkles size={13} />
              )}
              Analyze {lifestyleFactors.length > 0 ? `(${lifestyleFactors.length})` : ""}
            </button>
          </div>
        </div>

        {/* Custom Factor Form */}
        <form onSubmit={handleAddCustomFactor} className="flex gap-2 mb-6 w-full max-w-lg">
          <div className="relative flex-1">
            <input
              type="text"
              placeholder="Add any food, herb, or drink (e.g. Matooke, Mukene, Nakati, Avocado)..."
              value={customFactor}
              onChange={(e) => setCustomFactor(e.target.value)}
              className="w-full h-11 px-4 text-[13.5px] rounded-full bg-card border border-border/80 focus:outline-none focus:border-primary text-foreground placeholder:text-muted-foreground/70 transition-colors"
            />
          </div>
          <button
            type="submit"
            onClick={handleAddCustomFactor}
            disabled={!customFactor.trim()}
            className="h-11 px-5 rounded-full bg-secondary hover:bg-secondary/80 text-foreground border border-border text-[12.5px] font-medium transition-colors disabled:opacity-40"
          >
            Add
          </button>
        </form>

        {/* Custom Factors Tag Display */}
        {customFactors.length > 0 && (
          <div className="mb-6">
            <p className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground/70 mb-2">
              Your Custom Foods & Herbs
            </p>
            <div className="flex flex-wrap gap-2">
              {customFactors.map(factor => {
                const active = lifestyleFactors.includes(factor);
                return (
                  <div
                    key={factor}
                    onClick={() => toggleFactor(factor)}
                    className={`flex items-center gap-1.5 px-3 py-1.5 rounded-xl border transition-all cursor-pointer select-none ${
                      active 
                        ? "bg-primary text-primary-foreground border-primary shadow-sm ring-1 ring-primary/20" 
                        : "neu-pill text-muted-foreground hover:text-foreground"
                    }`}
                  >
                    <Utensils size={12} className={active ? "text-primary-foreground" : "text-muted-foreground/60"} />
                    <span className="text-[10px] font-bold uppercase tracking-wider">{factor}</span>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        removeCustomFactor(factor);
                      }}
                      className={`transition-colors ml-1 p-0.5 rounded ${
                        active ? "text-primary-foreground/80 hover:text-primary-foreground hover:bg-primary-foreground/20" : "text-muted-foreground hover:text-destructive"
                      }`}
                      aria-label={`Remove ${factor}`}
                    >
                      <X size={10} />
                    </button>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* Mobile Categorized Dropdown Selector for Lifestyle Factors & Ugandan Foods */}
        <div className="sm:hidden mb-6 space-y-3">
          <div className="flex items-center justify-between">
            <p className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground/70">
              Quick Add Lifestyle or Food
            </p>
            {lifestyleFactors.length > 0 && (
              <button
                type="button"
                onClick={() => setLifestyleFactors([])}
                className="text-[10px] font-bold text-destructive hover:underline"
              >
                Clear all ({lifestyleFactors.length})
              </button>
            )}
          </div>
          <Select
            value=""
            onValueChange={(val) => {
              if (val) toggleFactor(val);
            }}
          >
            <SelectTrigger className="w-full h-11 rounded-xl text-xs bg-muted/20 border-border/50">
              <SelectValue placeholder="+ Select factor or local food to check..." />
            </SelectTrigger>
            <SelectContent>
              <SelectGroup>
                <SelectLabel className="text-[10px] font-black uppercase tracking-wider text-primary">
                  Common Lifestyle Factors
                </SelectLabel>
                {availableFactors.map(({ id }) => (
                  <SelectItem key={id} value={id} className="text-xs">
                    {lifestyleFactors.includes(id) ? `✓ ${id} (Added)` : id}
                  </SelectItem>
                ))}
              </SelectGroup>
              <SelectGroup>
                <SelectLabel className="text-[10px] font-black uppercase tracking-wider text-teal-600 dark:text-teal-400">
                  Popular & Ugandan Foods
                </SelectLabel>
                {popularSuggestions.map((sug) => (
                  <SelectItem key={sug} value={sug} className="text-xs">
                    {lifestyleFactors.includes(sug) ? `✓ ${sug} (Added)` : sug}
                  </SelectItem>
                ))}
              </SelectGroup>
            </SelectContent>
          </Select>

          {/* Active mobile tags strip */}
          {lifestyleFactors.length > 0 && (
            <div className="flex flex-wrap gap-1.5 pt-1">
              {lifestyleFactors.map((factor) => (
                <span
                  key={factor}
                  onClick={() => toggleFactor(factor)}
                  className="inline-flex items-center gap-1 text-[10px] font-bold uppercase tracking-wider bg-primary text-primary-foreground px-2.5 py-1 rounded-lg cursor-pointer active:scale-95 shadow-xs"
                >
                  <span>Selected: {factor}</span>
                  <X size={11} className="hover:opacity-80" />
                </span>
              ))}
            </div>
          )}
        </div>

        {/* Desktop Quick Select Chips */}
        <div className="hidden sm:block">
          <div className="mb-4">
            <p className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground/70 mb-2">
              Common Lifestyle Factors
            </p>
            <div className="flex flex-wrap gap-2">
              {availableFactors.map(({ id, icon: Icon }) => (
                <button
                  key={id}
                  type="button"
                  onClick={() => toggleFactor(id)}
                  className={`flex items-center gap-2 px-4 py-2 rounded-xl border transition-all select-none ${
                    lifestyleFactors.includes(id) 
                      ? "bg-primary border-primary text-primary-foreground shadow-md ring-1 ring-primary/20 font-bold" 
                      : "neu-pill text-muted-foreground hover:text-foreground font-medium"
                  }`}
                >
                  <Icon size={14} />
                  <span className="text-[10px] uppercase tracking-wider">{id}</span>
                </button>
              ))}
            </div>
          </div>

          {/* Popular Suggestions Pills */}
          <div className="mb-10">
            <p className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground/70 mb-2">
              Popular & Ugandan Foods
            </p>
            <div className="flex flex-wrap gap-1.5">
              {popularSuggestions.map(sug => {
                const active = lifestyleFactors.includes(sug);
                return (
                  <button
                    key={sug}
                    type="button"
                    onClick={() => toggleSuggestion(sug)}
                    className={`text-[10px] font-semibold px-3 py-1.5 rounded-lg border transition-all select-none ${
                      active
                        ? "bg-secondary text-primary border-primary/40 font-bold"
                        : "bg-muted/20 hover:bg-muted/40 text-muted-foreground border-border/40 hover:text-foreground"
                    }`}
                  >
                    + {sug}
                  </button>
                );
              })}
            </div>
          </div>
        </div>

        {/* Results display */}
        {displayedHolisticReport.length > 0 && (
          <div className="space-y-4">
            <div className="flex items-center justify-between px-1">
              <span className="text-xs font-bold text-muted-foreground uppercase tracking-wider">
                {holisticReport.length > 0
                  ? `Safety Analysis for ${holisticReport.length} selected item${holisticReport.length > 1 ? "s" : ""}`
                  : `Detected Food & Dietary Interactions (${displayedHolisticReport.length})`}
              </span>
              <span className="text-[11px] text-muted-foreground/80 font-medium flex items-center gap-1">
                <Sparkles size={11} className="text-primary" />
                Grounded with clinical pharmacology
              </span>
            </div>

            {displayedHolisticReport.map((interaction, idx) => {
              const isHigh = interaction.risk === "High";
              const isMedium = interaction.risk === "Medium";
              const isLow = interaction.risk === "Low";
              const isSafe = interaction.risk === "Safe";

              const badgeColor = isHigh
                ? "bg-destructive/15 text-destructive border-destructive/30"
                : isMedium
                ? "bg-amber-500/15 text-amber-600 dark:text-amber-400 border-amber-500/30"
                : isLow
                ? "bg-blue-500/15 text-blue-600 dark:text-blue-400 border-blue-500/30"
                : "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border-emerald-500/30";

              const accentBorder = isHigh
                ? "bg-destructive"
                : isMedium
                ? "bg-amber-500"
                : isLow
                ? "bg-blue-500"
                : "bg-emerald-500";

              const IconComponent = isHigh
                ? ShieldAlert
                : isMedium
                ? AlertTriangle
                : isLow
                ? Info
                : CheckCircle2;

              return (
                <motion.div 
                  key={`${interaction.factor}-${idx}`}
                  initial={{ opacity: 0, scale: 0.98, y: 8 }}
                  animate={{ opacity: 1, scale: 1, y: 0 }}
                  className="premium-card relative overflow-hidden group border border-border/60 shadow-sm"
                >
                  <div className={`absolute top-0 left-0 w-1.5 h-full transition-all group-hover:w-2 ${accentBorder}`} />
                  
                  <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
                    <h4 className="font-bold text-base text-foreground tracking-tight flex items-center gap-2">
                      <Utensils size={16} className="text-primary opacity-80" />
                      {interaction.factor}
                    </h4>
                    <Badge className={`px-2.5 py-1 text-[10px] font-bold uppercase tracking-widest flex items-center gap-1.5 border ${badgeColor}`}>
                      <IconComponent size={12} />
                      {isSafe ? "Safe / Compatible" : `${interaction.risk} Risk`}
                    </Badge>
                  </div>

                  {/* Affected Medications Tags */}
                  {interaction.affectedMedicines && interaction.affectedMedicines.length > 0 ? (
                    <div className="flex flex-wrap items-center gap-1.5 mb-3">
                      <span className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground">Affects:</span>
                      {interaction.affectedMedicines.map((med, mIdx) => (
                        <span 
                          key={mIdx}
                          className="px-2 py-0.5 rounded-md bg-secondary/80 text-[10px] font-semibold text-foreground border border-border/40"
                        >
                          {med}
                        </span>
                      ))}
                    </div>
                  ) : (
                    <div className="flex items-center gap-1.5 mb-3 text-[10px] font-medium text-emerald-600 dark:text-emerald-400">
                      <CheckCircle2 size={12} />
                      <span>No known adverse interaction with your active medication regimen</span>
                    </div>
                  )}

                  {/* Mechanism Tag if available */}
                  {interaction.mechanism && (
                    <div className="mb-3 text-[11px] text-muted-foreground font-medium">
                      <span className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground/80">Mechanism: </span>
                      <span className="text-foreground/90 font-normal">{interaction.mechanism}</span>
                    </div>
                  )}

                  {/* Explanation */}
                  <div className="text-xs text-muted-foreground leading-relaxed mb-4 font-normal">
                    <ReactMarkdown
                      components={{
                        p: ({ children }) => <p className="mb-2 last:mb-0">{children}</p>,
                        strong: ({ children }) => <strong className="font-semibold text-foreground">{children}</strong>
                      }}
                    >
                      {interaction.explanation}
                    </ReactMarkdown>
                  </div>

                  {/* Safety Advice Box */}
                  <div className="bg-muted/30 p-3.5 rounded-xl border border-border/50">
                    <p className="text-[9px] font-bold uppercase tracking-widest text-primary mb-1 flex items-center gap-1.5">
                      <Sparkles size={11} />
                      Clinical Safety Advice
                    </p>
                    <div className="text-xs font-medium text-foreground leading-relaxed">
                      <ReactMarkdown
                        components={{
                          p: ({ children }) => <p className="mb-1.5 last:mb-0">{children}</p>,
                          strong: ({ children }) => <strong className="font-bold text-foreground">{children}</strong>
                        }}
                      >
                        {interaction.advice}
                      </ReactMarkdown>
                    </div>
                  </div>
                </motion.div>
              );
            })}
          </div>
        )}

        {displayedHolisticReport.length === 0 && !holisticLoading && (
          <div className="p-12 rounded-2xl border border-dashed border-border/50 flex flex-col items-center text-center opacity-70 bg-muted/5">
             <div className="w-12 h-12 rounded-full bg-muted flex items-center justify-center mb-4 text-muted-foreground/40">
               <Info size={24} />
             </div>
             <p className="text-xs font-bold uppercase tracking-widest text-foreground mb-1">
               Select or add any food to check safety
             </p>
             <p className="text-[11px] text-muted-foreground max-w-sm">
               Type any custom food/herb above or tap chips, then tap &quot;Analyze&quot; to see tailored pharmacological interactions.
             </p>
          </div>
        )}
      </motion.div>
    </div>
  );
}
