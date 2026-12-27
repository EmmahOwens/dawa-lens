import { useState, useEffect } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { useApp } from "@/contexts/AppContext";
import { usePatientScope } from "@/hooks/usePatientScope";
import { 
  Plane, Globe, MapPin, Loader2, Sparkles, AlertCircle, 
  ShieldAlert, Pill, Phone, Activity, Search,
  ArrowRight, Info, Clock, CheckCircle2, Navigation
} from "@/lib/icons";
import { aiApi } from "@/services/api";
import { Button } from "@/components/ui/button";
import {
  Select,
  SelectContent,
  SelectGroup,
  SelectItem,
  SelectLabel,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { useTranslation } from "react-i18next";
import { TravelMap } from "@/components/travel/TravelMap";
import { TimezoneShiftCard } from "@/components/travel/TimezoneShiftCard";
import { lookupDRA } from "@/services/draDatabase";
import {
  generateOfflineTravelAdvice,
  resolveLocalEquivalent,
  cacheTravelEquivalents,
  cacheOfflineTravelAdvice,
} from "@/services/offlineTravelService";
import { ShieldCheck, Siren } from "@/lib/icons";
import { useGeolocation } from "@/hooks/useGeolocation";
import PermissionRequest from "@/components/PermissionRequest";
import { useToast } from "@/hooks/use-toast";
import MessageRenderer from "@/components/MessageRenderer";
import { ScreenHeroImage } from "@/components/ScreenHeroImage";
import { SCREEN_MEDIA } from "@/lib/screenMedia";
import { EditorialEyebrow } from "@/components/editorial/EditorialPrimitives";

const container = { hidden: {}, show: { transition: { staggerChildren: 0.1 } } };
const item = { hidden: { opacity: 0, y: 15 }, show: { opacity: 1, y: 0 } };

export default function TravelCompanionPage() {
  const { scopedMedicines: medicines, scopedReminders, resolvedPatient } = usePatientScope();
  const { userProfile, updateReminder } = useApp();
  const { t } = useTranslation();
  const { toast } = useToast();
  const { location: userLocation, status: geoStatus, requestLocation } = useGeolocation();
  const [destination, setDestination] = useState("");
  const [loading, setLoading] = useState(false);
  const [advice, setAdvice] = useState<any>(null);
  const [isAnimating, setIsAnimating] = useState(false);
  const [showLocationPermission, setShowLocationPermission] = useState(false);

  // Load cached advice if available
  useEffect(() => {
    if (medicines.length === 0) return;
    try {
      const cachedAdvice = sessionStorage.getItem("dawa_travel_advice");
      const cachedDest = sessionStorage.getItem("dawa_travel_destination");
      if (cachedAdvice && !advice) {
        setAdvice(JSON.parse(cachedAdvice));
        if (cachedDest && !destination) {
          setDestination(cachedDest);
        }
      }
    } catch (_) {}
  }, []);

  // Show permission dialog if location was denied
  useEffect(() => {
    if (geoStatus === 'denied') {
      setShowLocationPermission(true);
    }
  }, [geoStatus]);

  // Derive display values from geolocation
  const userCountry = userLocation?.country ?? null;
  const userCoords: [number, number] | null = userLocation
    ? [userLocation.longitude, userLocation.latitude]
    : null;
  const originLabel = userCountry?.toUpperCase() || (geoStatus === 'requesting' ? '...' : 'HOME');

  const handleAnalyze = async (targetDest?: string) => {
    const activeDestination = (typeof targetDest === "string" ? targetDest : destination).trim();
    if (!activeDestination) return;
    setLoading(true);
    setAdvice(null);
    setIsAnimating(true);

    const homeTimezone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    const isDeviceOffline = typeof navigator !== "undefined" && !navigator.onLine;

    const finalizeAdvice = (result: any, delayMs = 800) => {
      setTimeout(() => {
        setAdvice(result);
        try {
          sessionStorage.setItem("dawa_travel_advice", JSON.stringify(result));
          sessionStorage.setItem("dawa_travel_destination", activeDestination);
        } catch (_) {}
        setLoading(false);
        setIsAnimating(false);
      }, delayMs);
    };

    // If offline or user has no medications yet, immediately use deterministic on-device intelligence
    if (isDeviceOffline || medicines.length === 0) {
      const offlineRes = generateOfflineTravelAdvice({
        medicines,
        destination: activeDestination,
        currentCity: userCountry || "Home",
        homeTimezone,
      });
      finalizeAdvice(offlineRes, 600);
      return;
    }

    try {
      const res = await aiApi.getTravelAdvice({
        medicines,
        destination: activeDestination,
        currentCity: userCountry || "Home",
        homeTimezone,
      });

      // Normalize equivalents to ensure consistent { original, equivalent } shape and 100% coverage of user's medicines
      if (res) {
        const rawEquivalents = Array.isArray((res as any).equivalents) ? (res as any).equivalents : [];
        const parsedEquivalents = rawEquivalents.map((eq: any) => {
          if (typeof eq === 'string') return { original: eq, equivalent: eq };
          return {
            original: eq?.original || eq?.medicine || eq?.name || eq?.drug || 'Unknown',
            equivalent: eq?.equivalent || eq?.local_name || eq?.localEquivalent || eq?.brand || eq?.alternative || 'Ask local pharmacist',
          };
        });

        // Map every medication in user's medication list to an equivalent
        const allEquivalents = medicines.map((med) => {
          const medName = med.name.trim();
          const medGeneric = (med.genericName || '').trim();
          const medNameLower = medName.toLowerCase();
          const medGenericLower = medGeneric.toLowerCase();

          const match = parsedEquivalents.find((eq: any) => {
            const origLower = (eq.original || '').toLowerCase().trim();
            if (!origLower) return false;
            return (
              origLower === medNameLower ||
              origLower.includes(medNameLower) ||
              medNameLower.includes(origLower) ||
              (medGenericLower && (origLower === medGenericLower || origLower.includes(medGenericLower) || medGenericLower.includes(origLower)))
            );
          });

          if (match && !/^ask local pharmacist$/i.test(match.equivalent.trim())) {
            return {
              original: medName,
              equivalent: match.equivalent,
            };
          }

          return {
            original: medName,
            equivalent: resolveLocalEquivalent(med, activeDestination),
          };
        });

        const finalEquivalents = allEquivalents.length > 0 ? allEquivalents : parsedEquivalents;
        (res as any).equivalents = finalEquivalents;

        // Layer 4: Persist resolved equivalents & advice to localStorage for future offline use
        cacheTravelEquivalents(activeDestination, finalEquivalents, medicines);
        cacheOfflineTravelAdvice(activeDestination, res as any);
      }

      finalizeAdvice(res, 1000);
    } catch (err: any) {
      console.warn("Online travel advice failed, falling back to offline travel intelligence:", err);
      const offlineFallback = generateOfflineTravelAdvice({
        medicines,
        destination: activeDestination,
        currentCity: userCountry || "Home",
        homeTimezone,
      });
      finalizeAdvice(offlineFallback, 400);
    }
  };

  return (
    <div className="w-full min-w-0 max-w-5xl mx-auto pt-2 sm:pt-4 pb-10">
      <ScreenHeroImage
        asH1
        indexLabel="01"
        src={SCREEN_MEDIA.travelCompanion.src}
        lqip={SCREEN_MEDIA.travelCompanion.lqip}
        alt="Passport, travel medicine kit, and flight route illustration"
        eyebrow="Global Health Intelligence · Travel Companion"
        title="Cross-border medication readiness"
        accentWord="readiness"
        subtitle="Check local equivalents, customs rules, and time-zone dosing adjustments before you depart."
        metrics={[
          { label: "Origin", value: originLabel },
          { label: "Cabinet Meds", value: medicines.length },
        ]}
      />

      {/* Main Map & Input Card */}
      <div className="space-y-4 mb-8">
        <TravelMap
          isAnimating={isAnimating}
          destination={destination}
          userCoords={userCoords}
          userCountry={userCountry}
        />

        <div className="editorial-card p-6 sm:p-7 overflow-hidden">
          <div className="flex flex-col gap-4">
            <div className="w-full space-y-2.5">
              <EditorialEyebrow index="02" label="Destination Corridor" />
              <div className="relative group pt-1">
                <Globe
                  size={17}
                  className="absolute left-4 top-1/2 -translate-y-1/2 text-muted-foreground"
                />
                <input
                  value={destination}
                  onChange={(e) => {
                    setDestination(e.target.value);
                    if (!e.target.value) setIsAnimating(false);
                  }}
                  onKeyDown={(e) => e.key === "Enter" && handleAnalyze()}
                  placeholder="Enter country (e.g. Kenya, Rwanda, United Kingdom...)"
                  className="w-full h-12 pl-11 pr-4 rounded-2xl bg-secondary/50 focus:bg-card border border-border/80 outline-none focus:border-primary transition-colors text-[14.5px] font-normal"
                />
              </div>

              {/* Quick corridor preset selector */}
              <div className="pt-0.5">
                <Select
                  value={destination}
                  onValueChange={(val) => {
                    if (val) {
                      setDestination(val);
                      handleAnalyze(val);
                    }
                  }}
                >
                  <SelectTrigger className="w-full h-11 rounded-2xl text-[13px] bg-secondary/40 border-border/80 text-muted-foreground font-normal px-4">
                    <SelectValue placeholder="Or select common travel corridor..." />
                  </SelectTrigger>
                  <SelectContent className="rounded-2xl border-border bg-card">
                    <SelectGroup>
                      <SelectLabel className="editorial-mono text-[9.5px] text-primary">
                        East Africa Corridor
                      </SelectLabel>
                      {["Kenya", "Tanzania", "Rwanda", "South Sudan", "DR Congo", "Burundi"].map(
                        (c) => (
                          <SelectItem key={c} value={c} className="text-xs">
                            {c}
                          </SelectItem>
                        )
                      )}
                    </SelectGroup>
                    <SelectGroup>
                      <SelectLabel className="editorial-mono text-[9.5px] text-muted-foreground">
                        Popular Global Destinations
                      </SelectLabel>
                      {[
                        "United Kingdom",
                        "United Arab Emirates",
                        "United States",
                        "India",
                        "South Africa",
                        "Canada",
                      ].map((c) => (
                        <SelectItem key={c} value={c} className="text-xs">
                          {c}
                        </SelectItem>
                      ))}
                    </SelectGroup>
                  </SelectContent>
                </Select>
              </div>
            </div>

            <button
              type="button"
              onClick={() => handleAnalyze()}
              disabled={loading || !destination}
              className="btn-editorial-roll w-full h-12 pl-6 pr-2.5 bg-primary text-primary-foreground hover:bg-primary/90 shadow-sm shadow-primary/20 text-[14px] font-medium justify-between disabled:opacity-45"
            >
              <span className="inline-flex items-center gap-2">
                {loading ? <Loader2 size={16} className="animate-spin" /> : <Plane size={16} />}
                <span>Analyze Trip &amp; Dosing Drift</span>
              </span>
              <span className="roll-chip w-8 h-8 bg-white text-primary">
                <ArrowRight size={14} />
              </span>
            </button>
          </div>
        </div>
      </div>

      {/* Main Content Area */}
      <AnimatePresence mode="wait">
        {loading ? (
          <motion.div
            key="loading"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="flex flex-col items-center justify-center p-20"
          >
            <div className="relative w-20 h-20 flex items-center justify-center">
              <Globe size={32} className="text-primary/50 absolute" />
              <div className="absolute inset-0 border-2 border-primary/20 border-t-primary rounded-full animate-spin" />
            </div>
            <p className="mt-5 editorial-mono text-[10px] text-muted-foreground">
              Checking destination medication regulations...
            </p>
          </motion.div>
        ) : advice ? (
          <motion.div
            key="results"
            variants={container}
            initial="hidden"
            animate="show"
            className="space-y-7"
          >
            {/* Deep Aviation Indigo Clinical Boarding Pass */}
            <motion.div variants={item}>
              <div className="editorial-panel-indigo rounded-[26px] text-white">
                <div className="editorial-grain" aria-hidden="true" />
                <div className="relative z-10 p-6 sm:p-8">
                  <div className="flex justify-between items-start mb-7">
                    <div>
                      <p className="editorial-mono text-[9.5px] text-white/50 mb-1">Passenger</p>
                      <h4 className="text-[19px] font-medium tracking-[-0.02em] text-white">
                        {resolvedPatient?.name || userProfile?.name || "Member"}
                      </h4>
                    </div>
                    <span className="editorial-glass-dark px-3 py-1 rounded-full editorial-mono text-[9.5px] text-emerald-300">
                      Verified Itinerary
                    </span>
                  </div>

                  {/* Route Display */}
                  <div className="flex items-center gap-3 sm:gap-6">
                    <div className="flex-1 min-w-0">
                      <p className="editorial-mono text-[9.5px] text-white/45 mb-1">From</p>
                      <h3 className="editorial-display text-[26px] sm:text-[36px] font-light text-white truncate">
                        {originLabel}
                      </h3>
                    </div>
                    <div className="flex flex-col items-center gap-1.5 px-2 sm:px-6 shrink-0">
                      <div className="w-16 sm:w-28 h-px bg-white/25 relative">
                        <Plane
                          size={14}
                          className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 text-white"
                        />
                      </div>
                      <span className="editorial-mono text-[9px] text-white/50">Direct</span>
                    </div>
                    <div className="flex-1 text-right min-w-0">
                      <p className="editorial-mono text-[9.5px] text-white/45 mb-1">To</p>
                      <h3 className="editorial-display text-[26px] sm:text-[36px] font-light text-sky-300 uppercase truncate">
                        {destination}
                      </h3>
                    </div>
                  </div>
                </div>

                {/* Boarding Pass Stub */}
                <div className="relative z-10 border-t border-dashed border-white/15 bg-white/[0.03] px-6 sm:px-8 py-4 flex items-center justify-between gap-4">
                  <div>
                    <p className="editorial-mono text-[9px] text-white/45 mb-0.5">Issued</p>
                    <p className="text-[13px] font-medium text-white/90 editorial-tabular">
                      {new Date().toLocaleDateString(undefined, {
                        month: "short",
                        day: "2-digit",
                        year: "numeric",
                      })}
                    </p>
                  </div>
                  <span className="editorial-mono text-[9.5px] text-white/60">
                    Clinical Travel Dossier
                  </span>
                </div>
              </div>
            </motion.div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              {/* Equivalents */}
              {Array.isArray(advice.equivalents) && advice.equivalents.length > 0 && (
                <motion.div variants={item} className="md:col-span-2 space-y-4">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-muted-foreground px-1 flex items-center gap-2">
                    <Pill size={14} className="text-primary" /> Local Pharmacy Equivalents
                  </h3>
                  <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
                    {advice.equivalents.map((eq: any, idx: number) => (
                      <div key={idx} className="p-5 rounded-[18px] bg-card border border-border flex flex-col justify-between transition-colors">
                        <div className="mb-4">
                          <div className="flex items-center gap-1.5 mb-1.5">
                            <span className="text-[10px] font-semibold uppercase text-muted-foreground tracking-wider">Your Med:</span>
                            <span className="text-xs font-medium text-muted-foreground truncate">{eq.original}</span>
                          </div>
                          <p className="text-lg font-bold text-foreground tracking-tight">{eq.equivalent}</p>
                        </div>
                        <div className="flex items-center gap-2 mt-2">
                           <div className="w-7 h-7 rounded-full bg-primary/10 flex items-center justify-center text-primary shrink-0">
                             <CheckCircle2 size={14} />
                           </div>
                           <span className="text-[10px] font-medium uppercase tracking-wider text-muted-foreground">Ask in {destination}</span>
                        </div>
                      </div>
                    ))}
                  </div>
                </motion.div>
              )}

              {/* Timezone Advice */}
              {advice.timezoneAdvice && (
                <motion.div variants={item} className="p-6 rounded-[18px] bg-card border border-border relative overflow-hidden">
                   <div className="absolute top-0 right-0 p-6 opacity-5 dark:opacity-10 pointer-events-none">
                     <Clock size={80} />
                   </div>
                   <div className="relative z-10">
                     <div className="w-10 h-10 rounded-xl bg-primary/10 flex items-center justify-center text-primary mb-4">
                       <Globe size={20} />
                     </div>
                     <h3 className="text-xs font-semibold uppercase tracking-wider text-primary mb-3">
                       Timezone Dosing Strategy
                     </h3>
                     <MessageRenderer 
                       text={advice.timezoneAdvice} 
                       className="text-xs text-foreground/90 leading-relaxed font-normal [&_p]:font-normal [&_li]:font-normal [&_strong]:font-semibold [&_strong]:text-foreground" 
                     />
                   </div>
                </motion.div>
              )}

              {/* Customs Notes */}
              {advice.customsNotes && (
                <motion.div variants={item} className="p-6 rounded-[18px] bg-card border border-border relative overflow-hidden">
                   <div className="absolute top-0 right-0 p-6 opacity-5 dark:opacity-10 pointer-events-none">
                     <ShieldAlert size={80} />
                   </div>
                   <div className="relative z-10">
                     <div className="w-10 h-10 rounded-xl bg-amber-500/10 flex items-center justify-center text-amber-600 dark:text-amber-400 mb-4">
                       <ShieldAlert size={20} />
                     </div>
                     <h3 className="text-xs font-semibold uppercase tracking-wider text-amber-600 dark:text-amber-400 mb-3">
                       Customs & Legal Notes
                     </h3>
                     <MessageRenderer 
                       text={advice.customsNotes} 
                       className="text-xs text-foreground/90 leading-relaxed font-normal [&_p]:font-normal [&_li]:font-normal [&_strong]:font-semibold [&_strong]:text-amber-600 dark:[&_strong]:text-amber-400" 
                     />
                   </div>
                </motion.div>
              )}

              {/* Health Risks */}
              {advice.healthRisks && (
                <motion.div variants={item} className="md:col-span-2 p-6 rounded-[18px] bg-card border border-border">
                   <div className="flex items-center gap-3 mb-6">
                     <div className="w-10 h-10 rounded-xl bg-destructive/10 flex items-center justify-center text-destructive">
                       <Activity size={20} />
                     </div>
                     <div>
                       <h3 className="text-xs font-semibold uppercase tracking-wider text-destructive">
                         Destination Health Risks
                       </h3>
                       <p className="text-[11px] font-medium text-muted-foreground uppercase tracking-wider mt-0.5">Stay Vigilant</p>
                     </div>
                   </div>
                   <div>
                      {typeof advice.healthRisks === 'string' ? (
                        <MessageRenderer 
                          text={advice.healthRisks} 
                          className="text-xs text-foreground/90 leading-relaxed font-normal [&_p]:font-normal [&_li]:font-normal [&_strong]:font-semibold [&_strong]:text-destructive" 
                        />
                      ) : Array.isArray(advice.healthRisks) ? (
                        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
                          {advice.healthRisks.map((risk: string, i: number) => (
                            <div key={i} className="flex gap-3 p-4 rounded-[14px] bg-muted/30 border border-border">
                              <AlertCircle size={16} className="text-destructive shrink-0 mt-0.5" />
                              <div className="flex-1 min-w-0">
                                <MessageRenderer text={risk} className="text-xs font-medium leading-relaxed" />
                              </div>
                            </div>
                          ))}
                        </div>
                      ) : null}
                   </div>
                </motion.div>
              )}

              {/* Emergency Contacts */}
              {(advice.emergencyContacts?.length > 0 || destination) && (() => {
                // Drug authority & verified ambulance: static DB first (most accurate), fall back to AI
                const staticDRA = lookupDRA(destination);
                const aiAmbulance = advice.emergencyContacts?.find(
                  (c: any) => c.type === 'ambulance' || /ambulance|emergency|ems/i.test(c.service)
                );
                const ambulance = (staticDRA?.ambulance
                  ? { service: staticDRA.ambulanceService || 'Ambulance / EMS', number: staticDRA.ambulance }
                  : null) || aiAmbulance || advice.emergencyContacts?.[0];

                const aiDRA = advice.emergencyContacts?.find(
                  (c: any) => c.type === 'drug_authority'
                );
                const draEntry = staticDRA || (aiDRA ? { authority: aiDRA.service, number: aiDRA.number } : null);

                return (
                  <motion.div variants={item} className="md:col-span-2 rounded-[18px] overflow-hidden border border-border bg-card">
                    {/* Section header */}
                    <div className="px-6 py-4 border-b border-border flex items-center gap-3">
                      <div className="w-10 h-10 rounded-xl bg-primary/10 flex items-center justify-center">
                        <Phone size={18} className="text-primary" />
                      </div>
                      <div>
                        <h3 className="text-xs font-semibold uppercase tracking-wider text-foreground">Important Contacts</h3>
                        <p className="text-[10px] font-medium text-muted-foreground uppercase tracking-wider mt-0.5">Save before you travel</p>
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 divide-y sm:divide-y-0 sm:divide-x divide-border">
                      {/* Ambulance */}
                      {ambulance && (
                        <div className="p-6 flex flex-col gap-2 bg-destructive/[0.02]">
                          <div className="flex items-center gap-2">
                            <div className="w-7 h-7 rounded-lg bg-destructive/15 flex items-center justify-center">
                              <Siren size={14} className="text-destructive" />
                            </div>
                            <span className="text-[10px] font-semibold uppercase tracking-wider text-destructive">Ambulance / EMS</span>
                          </div>
                          <a
                            href={`tel:${String(ambulance.number).replace(/[^\d+]/g, "")}`}
                            className="inline-flex items-center gap-2 text-2xl font-bold text-foreground hover:text-destructive transition-colors tracking-tight w-fit"
                          >
                            {ambulance.number}
                            <span className="text-[10px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full bg-destructive/12 text-destructive">Call</span>
                          </a>
                          <p className="text-xs font-medium text-muted-foreground">{ambulance.service}</p>
                        </div>
                      )}

                      {/* Drug Regulatory Authority */}
                      {draEntry && (
                        <div className="p-6 flex flex-col gap-2 bg-primary/[0.02]">
                          <div className="flex items-center gap-2">
                            <div className="w-7 h-7 rounded-lg bg-primary/15 flex items-center justify-center">
                              <ShieldCheck size={14} className="text-primary" />
                            </div>
                            <span className="text-[10px] font-semibold uppercase tracking-wider text-primary">Drug Regulatory Authority</span>
                          </div>
                          <a
                            href={`tel:${String(draEntry.number).split(/[,/|]/)[0].replace(/[^\d+]/g, "")}`}
                            className="inline-flex items-center gap-2 text-xl font-bold text-foreground hover:text-primary transition-colors tracking-tight leading-tight break-words w-fit"
                          >
                            {draEntry.number}
                            <span className="text-[10px] font-semibold uppercase tracking-wider px-2 py-0.5 rounded-full bg-primary/12 text-primary shrink-0">Call</span>
                          </a>
                          <p className="text-xs font-medium text-muted-foreground leading-relaxed">{draEntry.authority}</p>
                          {'website' in draEntry && draEntry.website && (
                            <a
                              href={draEntry.website}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="text-xs font-semibold text-primary underline underline-offset-2 hover:opacity-70 transition-opacity truncate mt-1"
                            >
                              {draEntry.website.replace(/^https?:\/\/www\./, '')}
                            </a>
                          )}
                        </div>
                      )}
                    </div>
                  </motion.div>
                );
              })()}

              {/* DST-Aware Timezone Dose Shift Calculator + Customs Letter PDF */}
              <TimezoneShiftCard
                destination={destination}
                customsNotes={advice.customsNotes}
                reminders={scopedReminders}
                medicines={medicines}
                userProfile={userProfile}
                patientName={resolvedPatient.name || userProfile?.name || "Traveler"}
                onUpdateReminder={updateReminder}
              />
            </div>
          </motion.div>
        ) : (
           <motion.div 
            key="empty-state"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="flex flex-col items-center justify-center p-12"
          >
            <div className="w-16 h-16 rounded-full bg-muted flex items-center justify-center mb-6">
              {medicines.length === 0 ? (
                <Pill size={32} className="text-muted-foreground" />
              ) : (
                <Plane size={32} className="text-muted-foreground" />
              )}
            </div>
            {medicines.length === 0 ? (
              <div className="text-center max-w-sm space-y-1.5">
                <h3 className="text-sm font-bold text-foreground">No Medications Found</h3>
                <p className="text-xs font-medium text-muted-foreground leading-relaxed">
                  Please add medications to your profile for personalized pharmacy equivalents, or enter a destination above for travel health advisories.
                </p>
              </div>
            ) : (
              <p className="text-center text-muted-foreground font-semibold max-w-sm leading-relaxed uppercase tracking-wider text-[11px]">
                Ready for your next adventure?<br/>
                <span className="text-foreground/70">Enter a destination to generate your health pass.</span>
              </p>
            )}
          </motion.div>
        )}
      </AnimatePresence>
      {/* Location Permission Modal */}
      <PermissionRequest
        isOpen={showLocationPermission}
        onClose={() => setShowLocationPermission(false)}
        onConfirm={() => {
          setShowLocationPermission(false);
          requestLocation();
        }}
        title="Enable Location"
        description="Allow Dawa Lens to detect your current country for accurate travel health intelligence and flight-path visualization."
        icon={Navigation}
        permissionName="Location"
      />
    </div>
  );
}
