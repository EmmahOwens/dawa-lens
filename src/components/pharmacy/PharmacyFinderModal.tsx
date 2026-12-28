import React, { useState, useMemo, useEffect } from "react";
import { createPortal } from "react-dom";
import { motion, AnimatePresence } from "framer-motion";
import { useSwipeToDismiss } from "@/hooks/useSwipeToDismiss";
import { useNearbyPharmacies } from "@/hooks/useNearbyPharmacies";
import { usePatientScope } from "@/hooks/usePatientScope";
import { calculateRefillStatus } from "@/services/refillService";
import { useToast } from "@/hooks/use-toast";
import { PharmacyRouteMap } from "./PharmacyRouteMap";
import { PharmacyLocationSearch } from "./PharmacyLocationSearch";
import { PharmacyVerificationModal } from "./PharmacyVerificationModal";
import { getDirectionsUrl, formatDuration, NdaPharmacy, PharmacyTransportMode } from "@/services/pharmacyService";
import { getOfflineUgandaMapStatus, type OfflineMapPackStatus } from "@/services/mapTileService";
import { NativeService } from "@/services/nativeService";
import { useApp, Medicine } from "@/contexts/AppContext";
import {
  Navigation,
  CheckCircle,
  Car,
  Bike,
  Walk,
  Search,
  RefreshCw,
  Info,
  CloseSquare,
  Compass,
  Building,
  ShieldCheck,
  Phone,
  ArrowRight,
  Location,
  WifiOff,
  Pill,
  AlertTriangle,
  Maximize2,
  Minimize2,
  ChevronUp,
  ChevronDown,
} from "@/lib/icons";
import PermissionRequest from "@/components/PermissionRequest";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

// ─── Types ────────────────────────────────────────────────────────────────────
interface PharmacyFinderModalProps {
  medicine?: Medicine | null;
  onClose: () => void;
  onRefillLogged?: (medicine: Medicine, pharmacy?: NdaPharmacy) => void;
}

type OutletTab = "pharmacy" | "drug_shop";
type ViewTab = "top5" | "search";

// ─── Shared sub-components ────────────────────────────────────────────────────

/** Top-5 card row shared between both outlet tabs */
function Top5Card({
  outlet,
  index,
  isSelected,
  onSelect,
  accentClass,
  accentSolid,
  isPharmacyTab,
  route,
}: {
  outlet: NdaPharmacy;
  index: number;
  isSelected: boolean;
  onSelect: () => void;
  accentClass: string;
  accentSolid: string;
  isPharmacyTab: boolean;
  route: ReturnType<typeof useNearbyPharmacies>["route"];
}) {
  const rank = index + 1;
  const distanceKm = isSelected && route ? route.distanceKm : outlet.distanceKm;

  return (
    <button
      key={outlet.id}
      onClick={onSelect}
      className={`relative flex flex-col p-3 rounded-2xl border text-left transition-all active:scale-95 ${
        isSelected
          ? `${accentClass} shadow-md ring-2`
          : "bg-muted/20 border-border/40 hover:bg-muted/40"
      }`}
    >
      <div className="flex items-center justify-between gap-1 mb-1">
        <span
          className={`w-6 h-6 rounded-full flex items-center justify-center text-[10px] font-black shrink-0 transition-colors ${
            isSelected ? accentSolid : "bg-muted text-muted-foreground"
          }`}
        >
          #{rank}
        </span>
        {distanceKm !== undefined && (
          <span
            className={`inline-flex items-center px-1.5 py-0.5 rounded-md text-[10px] font-black border tracking-tight transition-colors ${
              isPharmacyTab
                ? isSelected
                  ? "bg-teal-500/20 border-teal-500/40 text-teal-800 dark:text-teal-200"
                  : "bg-teal-500/10 border-teal-500/20 text-teal-700 dark:text-teal-300"
                : isSelected
                  ? "bg-amber-500/20 border-amber-500/40 text-amber-800 dark:text-amber-200"
                  : "bg-amber-500/10 border-amber-500/20 text-amber-700 dark:text-amber-300"
            }`}
          >
            {distanceKm} km
          </span>
        )}
      </div>
      <p className="text-xs font-bold text-foreground line-clamp-1 leading-snug">
        {outlet.name}
      </p>
      <p className="text-[10px] text-muted-foreground line-clamp-1 mt-0.5">
        {outlet.street || outlet.district}
      </p>
    </button>
  );
}

/** Selected outlet details card */
function SelectedCard({
  outlet,
  route,
  transportMode,
  medicine,
  onRefillLogged,
  onClose,
  onNavigate,
  onOpenVerification,
  onShare,
  onOpenQuickRefill,
  isDrugShop,
}: {
  outlet: NdaPharmacy;
  route: ReturnType<typeof useNearbyPharmacies>["route"];
  transportMode: PharmacyTransportMode;
  medicine?: Medicine | null;
  onRefillLogged?: (m: Medicine, p: NdaPharmacy) => void;
  onClose: () => void;
  onNavigate: () => void;
  onOpenVerification: () => void;
  onShare: () => void;
  onOpenQuickRefill?: () => void;
  isDrugShop: boolean;
}) {
  const [stepsExpanded, setStepsExpanded] = useState(false);
  const accentBorder = isDrugShop ? "border-amber-500/30" : "border-teal-500/30";
  const accentBg = isDrugShop ? "bg-amber-500/10" : "bg-teal-500/10";
  const accentBorder2 = isDrugShop ? "border-amber-500/20" : "border-teal-500/20";
  const accentText = isDrugShop ? "text-amber-600 dark:text-amber-400" : "text-teal-600 dark:text-teal-400";
  const btnClass = isDrugShop
    ? "bg-amber-600 hover:bg-amber-700 shadow-amber-500/20"
    : "bg-teal-600 hover:bg-teal-700 shadow-teal-500/20";

  return (
    <motion.div
      layout
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      className={`p-5 rounded-3xl bg-gradient-to-br from-card via-card to-muted/30 border ${accentBorder} shadow-lg space-y-4`}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <div className="flex items-center gap-1.5">
            <span className={`text-[9px] font-black uppercase tracking-widest px-2 py-0.5 rounded-md ${accentBg} ${accentText} border ${accentBorder2}`}>
              {outlet.premiseType || (isDrugShop ? "Drug Shop" : "Retail Pharmacy")}
            </span>
            <span className="text-[9px] font-bold text-muted-foreground">{outlet.category}</span>
          </div>
          <h3 className="text-lg font-black text-foreground tracking-tight mt-1 leading-snug">
            {outlet.name}
          </h3>
          <p className="text-xs text-muted-foreground mt-0.5">
            {outlet.address || outlet.street},{" "}
            <span className="font-semibold text-foreground">{outlet.district}</span>
          </p>
          {outlet.region && (
            <p className="text-[10px] text-muted-foreground mt-0.5 italic">{outlet.region}</p>
          )}
        </div>

        {/* Distance & ETA badge */}
        <div className={`flex flex-col items-end flex-shrink-0 ${accentBg} border ${accentBorder2} p-2.5 rounded-2xl text-right`}>
          <span className={`text-base font-black ${accentText} leading-none`}>
            {route ? `${route.distanceKm} km` : `${outlet.distanceKm ?? "—"} km`}
          </span>
          <span className="text-[10px] font-bold text-muted-foreground mt-1">
            {route
              ? `${formatDuration(route.durationMinutes)} (${transportMode === "boda_boda" ? "Boda" : transportMode === "driving" ? "Car" : "Walk"})`
              : "Distance"}
          </span>
        </div>
      </div>

      {/* Metadata grid */}
      <div className="grid grid-cols-2 gap-2 pt-2 border-t border-border/40 text-xs">
        <div className="p-2.5 rounded-xl bg-background/60 border border-border/30">
          <p className="text-[9px] font-black uppercase tracking-wider text-muted-foreground">
            {isDrugShop ? "Owner / Proprietor" : "Supervising Pharmacist"}
          </p>
          <p className="font-bold text-foreground mt-0.5 truncate">
            {outlet.pharmacist || (isDrugShop ? "Licensed Drug Shop" : "Registered Pharmacist")}
          </p>
          {outlet.psuNo && (
            <p className="text-[10px] text-muted-foreground">PSU Reg: {outlet.psuNo}</p>
          )}
        </div>
        <div className="p-2.5 rounded-xl bg-background/60 border border-border/30">
          <p className="text-[9px] font-black uppercase tracking-wider text-muted-foreground">
            NDA License Number
          </p>
          <p className={`font-bold ${accentText} mt-0.5 truncate`}>{outlet.premiseNo}</p>
          <p className="text-[10px] text-muted-foreground">
            Expires: {outlet.expiryDate?.split(" ")[0] || "Active"}
          </p>
        </div>
      </div>

      {/* Actions */}
      <div className="flex flex-wrap items-center gap-2 pt-1">
        <Button
          onClick={onNavigate}
          className={`flex-1 min-w-[130px] h-12 rounded-2xl font-black ${btnClass} text-white shadow-lg flex items-center justify-center gap-2 text-xs uppercase tracking-wider`}
        >
          <Navigation className="size-4" />
          <span>Navigation</span>
        </Button>

        {outlet.phone && (
          <a
            href={`tel:${outlet.phone}`}
            className="h-12 px-3 rounded-2xl font-bold border border-teal-500/30 bg-teal-500/10 hover:bg-teal-500/20 text-teal-700 dark:text-teal-300 text-xs flex items-center gap-1.5 transition-colors shrink-0"
            title={`Call ${outlet.name}`}
          >
            <Phone className="size-4 text-teal-600 dark:text-teal-400" />
            <span>Call</span>
          </a>
        )}

        <Button
          variant="outline"
          onClick={onShare}
          title="Share pharmacy location & directions"
          className="h-12 px-3 rounded-2xl font-bold border-border/60 hover:bg-muted/40 text-xs flex items-center gap-1.5 shrink-0"
        >
          <Compass className="size-4 text-muted-foreground" />
          <span className="hidden sm:inline">Share</span>
        </Button>

        <Button
          variant="outline"
          onClick={onOpenVerification}
          title="Verify or update pharmacy location"
          className="h-12 px-3 rounded-2xl font-bold border-border/60 hover:bg-muted/40 text-xs flex items-center gap-1.5 shrink-0"
        >
          <ShieldCheck className="size-4 text-teal-600 dark:text-teal-400" />
          <span className="hidden sm:inline">Verify</span>
        </Button>

        {medicine && onRefillLogged ? (
          <Button
            variant="outline"
            onClick={() => { onRefillLogged(medicine, outlet); onClose(); }}
            className="h-12 px-4 rounded-2xl font-black border-teal-500/40 text-teal-700 dark:text-teal-300 bg-teal-500/10 hover:bg-teal-500/20 text-xs flex items-center gap-1.5 shrink-0"
          >
            <RefreshCw className="size-3.5 mr-1" /> Refill {medicine.name.split(" ")[0]}
          </Button>
        ) : onOpenQuickRefill ? (
          <Button
            variant="outline"
            onClick={onOpenQuickRefill}
            className="h-12 px-4 rounded-2xl font-bold border-teal-500/40 text-teal-700 dark:text-teal-300 bg-teal-500/10 hover:bg-teal-500/20 text-xs flex items-center gap-1.5 shrink-0"
          >
            <RefreshCw className="size-3.5" /> Log Refill Here
          </Button>
        ) : null}
      </div>

      {/* Collapsible Turn-by-Turn Directions */}
      {route?.steps && route.steps.length > 0 && (
        <div className="pt-2 border-t border-border/40">
          <button
            type="button"
            onClick={() => setStepsExpanded((prev) => !prev)}
            className="w-full flex items-center justify-between text-[11px] font-bold text-foreground py-1"
          >
            <span>Turn-by-Turn Steps ({route.steps.length})</span>
            {stepsExpanded ? <ChevronUp className="size-3.5" /> : <ChevronDown className="size-3.5" />}
          </button>
          {stepsExpanded && (
            <ol className="mt-1.5 space-y-1 max-h-36 overflow-y-auto no-scrollbar pr-1 text-[11px] text-muted-foreground">
              {route.steps.map((s, idx) => (
                <li key={idx} className="flex items-start justify-between gap-2 py-0.5 border-b border-border/30 last:border-b-0">
                  <span>{idx + 1}. {s.instruction}</span>
                  <span className="shrink-0 font-semibold text-foreground/80">
                    {s.distanceMeters >= 1000 ? `${(s.distanceMeters / 1000).toFixed(1)} km` : `${s.distanceMeters} m`}
                  </span>
                </li>
              ))}
            </ol>
          )}
        </div>
      )}
    </motion.div>
  );
}

// ─── Main Modal ───────────────────────────────────────────────────────────────
export const PharmacyFinderModal: React.FC<PharmacyFinderModalProps> = ({
  medicine,
  onClose,
  onRefillLogged,
}) => {
  const { toast } = useToast();
  const { scopedMedicines, scopedReminders } = usePatientScope();

  // Medicines with tracked inventory that user can refill
  const trackedMedicines = useMemo(() => {
    return scopedMedicines.filter((m) => m.currentQuantity !== undefined);
  }, [scopedMedicines]);

  // Current selected medicine for refill (initialized from prop or first tracked low medicine)
  const [selectedMed, setSelectedMed] = useState<Medicine | null>(medicine ?? null);

  useEffect(() => {
    if (medicine) {
      setSelectedMed(medicine);
    } else if (!selectedMed && trackedMedicines.length > 0) {
      // Prioritize lowest stock / critical medicine
      const sorted = [...trackedMedicines].sort((a, b) => (a.currentQuantity ?? 0) - (b.currentQuantity ?? 0));
      setSelectedMed(sorted[0]);
    }
  }, [medicine, trackedMedicines]);

  // Real-time stock status of selected medicine
  const activeMedStatus = useMemo(() => {
    if (!selectedMed) return null;
    return calculateRefillStatus(selectedMed, scopedReminders);
  }, [selectedMed, scopedReminders]);

  const {
    userCoords,
    deviceCoords,
    customLocation,
    setCustomLocation,
    resetToLiveLocation,
    activeLocationLabel,
    isCustomLocation,
    isUsingPreviousLocation,
    isNetworkIssue,
    isGpsIssue,
    geoStatus,
    requestLocation,
    // Pharmacies
    top5Pharmacies,
    filteredPharmacies,
    searchQuery,
    setSearchQuery,
    selectedDistrict,
    setSelectedDistrict,
    allDistricts,
    // Drug shops
    top5DrugShops,
    filteredDrugShops,
    dsSearchQuery,
    setDsSearchQuery,
    dsSelectedDistrict,
    setDsSelectedDistrict,
    allDrugShopDistricts,
    // Shared
    selectedPharmacy,
    setSelectedPharmacy,
    route,
    isRouteLoading,
    transportMode,
    setTransportMode,
  } = useNearbyPharmacies();

  const [outletTab, setOutletTab] = useState<OutletTab>("pharmacy");
  const [viewTab, setViewTab] = useState<ViewTab>("top5");
  const [showLocationDialog, setShowLocationDialog] = useState(false);
  const [isVerificationOpen, setIsVerificationOpen] = useState(false);
  const [isMapFullscreen, setIsMapFullscreen] = useState(false);
  const [isQuickRefillOpen, setIsQuickRefillOpen] = useState(false);
  const [quickRefillMedId, setQuickRefillMedId] = useState("");
  const [quickRefillQty, setQuickRefillQty] = useState("30");
  const [offlineMapStatus, setOfflineMapStatus] = useState<OfflineMapPackStatus | null>(null);
  const { medicines: allMedicines, updateMedicine } = useApp();
  const refillCandidates = useMemo(() => {
    return [...allMedicines].sort((a, b) => (a.currentQuantity ?? 999) - (b.currentQuantity ?? 999));
  }, [allMedicines]);

  useEffect(() => {
    void getOfflineUgandaMapStatus().then(setOfflineMapStatus).catch(() => {});
  }, []);
  const swipe = useSwipeToDismiss(onClose);

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        if (isMapFullscreen) {
          e.stopPropagation();
          setIsMapFullscreen(false);
        } else {
          onClose();
        }
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [isMapFullscreen, onClose]);

  const isPharmacyTab = outletTab === "pharmacy";
  const isDrugShopTab = outletTab === "drug_shop";

  // Which set of data to show in the map + list
  const activeTop5 = isPharmacyTab ? top5Pharmacies : top5DrugShops;
  const activeFiltered = isPharmacyTab ? filteredPharmacies : filteredDrugShops;
  const activeSearch = isPharmacyTab ? searchQuery : dsSearchQuery;
  const setActiveSearch = isPharmacyTab ? setSearchQuery : setDsSearchQuery;
  const activeDistrict = isPharmacyTab ? selectedDistrict : dsSelectedDistrict;
  const setActiveDistrict = isPharmacyTab ? setSelectedDistrict : setDsSelectedDistrict;
  const activeDistricts = isPharmacyTab ? allDistricts : allDrugShopDistricts;

  const mapOutlets = viewTab === "top5" ? activeTop5 : activeFiltered.slice(0, 5);

  // Colour tokens
  const accentClass = isPharmacyTab
    ? "bg-teal-500/10 border-teal-500 ring-teal-500/30"
    : "bg-amber-500/10 border-amber-500 ring-amber-500/30";
  const accentText = isPharmacyTab
    ? "text-teal-600 dark:text-teal-400"
    : "text-amber-600 dark:text-amber-400";
  const accentSolid = isPharmacyTab
    ? "bg-teal-600 text-white"
    : "bg-amber-600 text-white";
  const accentBadge = isPharmacyTab
    ? "bg-teal-500/10 border-teal-500/20 text-teal-600 dark:text-teal-400"
    : "bg-amber-500/10 border-amber-500/20 text-amber-600 dark:text-amber-400";
  const activeTabClass = isPharmacyTab
    ? "bg-teal-600 text-white shadow-sm"
    : "bg-amber-600 text-white shadow-sm";

  const handleOpenExternalMaps = async (outlet: NdaPharmacy) => {
    void NativeService.haptics.tap();
    const url = getDirectionsUrl(outlet.latitude, outlet.longitude, outlet.name, {
      userCoords,
      mode: transportMode,
    });
    const openedNatively = await NativeService.system.openNativeMaps({
      lat: outlet.latitude,
      lng: outlet.longitude,
      label: outlet.name,
      mode: transportMode,
      fallbackUrl: url,
    });
    if (!openedNatively) {
      window.open(url, "_blank", "noopener,noreferrer");
    }
  };

  const handleShareOutlet = (outlet: NdaPharmacy) => {
    const url = getDirectionsUrl(outlet.latitude, outlet.longitude, outlet.name, {
      userCoords,
      mode: transportMode,
    });
    const shareText = `🏥 ${outlet.name}\n📍 ${outlet.address || outlet.street}, ${outlet.district}\n📋 NDA License: ${outlet.premiseNo}${outlet.phone ? `\n📞 Phone: ${outlet.phone}` : ""}\n🗺️ Directions: ${url}`;
    
    if (typeof navigator !== "undefined" && navigator.share) {
      navigator.share({
        title: outlet.name,
        text: shareText,
        url,
      }).catch(() => {});
    } else if (typeof navigator !== "undefined" && navigator.clipboard) {
      navigator.clipboard.writeText(shareText);
      toast({
        title: "Copied to clipboard 📋",
        description: `${outlet.name} details & navigation link copied.`,
      });
    }
  };

  // When switching outlet tab, auto-select the top nearest from new set
  const handleOutletTabChange = (tab: OutletTab) => {
    setOutletTab(tab);
    const top = tab === "pharmacy" ? top5Pharmacies : top5DrugShops;
    if (top.length > 0) setSelectedPharmacy(top[0]);
    setViewTab("top5");
  };

  return createPortal(
    <>
      <motion.div
        role="dialog"
        aria-modal="true"
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={{ opacity: 0 }}
        className="fixed inset-0 z-50 flex items-end justify-center bg-black/50 backdrop-blur-sm"
        onClick={(e) => e.target === e.currentTarget && onClose()}
      >
        <motion.div
          initial={{ y: "100%" }}
          animate={{ y: 0 }}
          exit={{ y: "100%" }}
          transition={{ type: "spring", damping: 30, stiffness: 300 }}
          className={`w-full flex flex-col overflow-hidden transition-all duration-300 ${
            isMapFullscreen
              ? "fixed inset-0 max-w-none max-h-none h-[100dvh] rounded-none z-50 border-0 bg-background"
              : "max-w-2xl bg-card rounded-t-[2.5rem] shadow-2xl border border-border/50 max-h-[92dvh]"
          }`}
        >
          {/* Grab handle (normal view only) */}
          {!isMapFullscreen && (
            <motion.div
              drag="y"
              dragConstraints={{ top: 0, bottom: 0 }}
              dragElastic={{ top: 0.05, bottom: 0.3 }}
              onDragEnd={(_e, info) => { if (info.offset.y > 80) onClose(); }}
              className="flex-shrink-0 pt-4 pb-2 px-6 cursor-grab active:cursor-grabbing touch-pan-x select-none"
              {...swipe}
            >
              <div className="w-12 h-1.5 rounded-full bg-muted/80 hover:bg-muted mx-auto transition-colors" />
            </motion.div>
          )}

          {/* ── Modal Header (normal view only) ──────────────────────── */}
          {!isMapFullscreen && (
          <div className="px-6 pb-4 border-b border-border/40 shrink-0">
            <div className="flex items-start justify-between gap-4">
              <div className="flex-1 min-w-0 pr-2">
                <div className="flex items-center gap-2 mb-1 flex-wrap">
                  <span className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[10px] font-black uppercase tracking-wider ${accentBadge}`}>
                    <CheckCircle className="size-3" /> NDA Uganda
                  </span>
                  {selectedMed && (
                    <span className="inline-flex items-center rounded-full bg-amber-500/10 border border-amber-500/20 px-2.5 py-0.5 text-[10px] font-extrabold text-amber-600 dark:text-amber-400">
                      Refill: {selectedMed.name}
                    </span>
                  )}
                  {activeMedStatus?.isLow ? (
                    <span className="inline-flex items-center gap-1 rounded-full bg-red-500/15 border border-red-500/30 px-2 py-0.5 text-[10px] font-black text-red-600 dark:text-red-400 animate-pulse">
                      Critical (~{activeMedStatus.daysRemaining ?? 0}d left)
                    </span>
                  ) : activeMedStatus?.isWarning ? (
                    <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 border border-amber-500/30 px-2 py-0.5 text-[10px] font-black text-amber-600 dark:text-amber-400">
                      Low (~{activeMedStatus.daysRemaining ?? 0}d left)
                    </span>
                  ) : null}
                </div>
                <h2 className="text-2xl font-black tracking-tight text-foreground leading-tight truncate">
                  {selectedMed ? `Refill ${selectedMed.name}` : "Find Nearest Licensed Outlet"}
                </h2>
                <p className="text-xs text-muted-foreground mt-0.5">
                  {isPharmacyTab
                    ? "NDA-licensed pharmacies (drug outlets) with live road routes."
                    : "NDA-licensed drug shops across all Uganda regions."}
                </p>

                {/* Medicine Picker Chips (when multiple tracked meds exist in Med Vault) */}
                {trackedMedicines.length > 0 && (
                  <div className="mt-2.5 pt-2 border-t border-border/30">
                    <div className="flex items-center justify-between mb-1.5">
                      <span className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground flex items-center gap-1">
                        <Pill className="size-3 text-teal-600 dark:text-teal-400" />
                        Select Medicine to Refill
                      </span>
                      <span className="text-[9px] text-muted-foreground">
                        {trackedMedicines.length} in Med Vault
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar pb-0.5">
                      {trackedMedicines.map((med) => {
                        const isCurrent = selectedMed?.id === med.id;
                        const isLow = (med.currentQuantity ?? 0) <= 5;
                        return (
                          <button
                            key={med.id}
                            type="button"
                            onClick={() => setSelectedMed(med)}
                            className={`flex items-center gap-1.5 px-2.5 py-1 rounded-xl text-xs font-bold shrink-0 transition-all border ${
                              isCurrent
                                ? "bg-teal-600 text-white border-teal-600 shadow-sm"
                                : isLow
                                ? "bg-red-500/10 border-red-500/30 text-red-700 dark:text-red-300 hover:bg-red-500/20"
                                : "bg-muted/30 border-border/40 text-muted-foreground hover:bg-muted/50"
                            }`}
                          >
                            <span className="truncate max-w-[120px]">{med.name}</span>
                            <span className={`text-[10px] px-1.5 py-0.2 rounded-md ${
                              isCurrent ? "bg-white/20 text-white" : "bg-muted/60 text-muted-foreground"
                            }`}>
                              {med.currentQuantity} {med.unit || "units"}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}
              </div>
              <button
                onClick={onClose}
                className="p-2 rounded-2xl bg-muted/40 hover:bg-muted text-muted-foreground hover:text-foreground transition-colors shrink-0"
              >
                <CloseSquare size={20} />
              </button>
            </div>

            {/* ── Address & Location Search (Photon / Pelias typeahead) ── */}
            <PharmacyLocationSearch
              currentCoords={userCoords}
              activeLocationLabel={activeLocationLabel}
              isCustomLocation={isCustomLocation}
              onSelectPlace={(place) => {
                setCustomLocation(place.coordinates, place.displayName, place);
              }}
              onResetToGps={() => {
                resetToLiveLocation();
                if (geoStatus !== "granted") {
                  requestLocation();
                }
              }}
              className="mt-3.5"
            />

            {/* ── Outlet Type Switcher (Pharmacies / Drug Shops) ─── */}
            <div className="mt-4 flex rounded-2xl bg-muted/40 p-1 border border-border/40 gap-1">
              <button
                onClick={() => handleOutletTabChange("pharmacy")}
                className={`flex-1 flex items-center justify-center gap-1.5 px-3 py-2.5 rounded-xl text-xs font-black transition-all ${
                  isPharmacyTab
                    ? "bg-teal-600 text-white shadow-sm"
                    : "text-muted-foreground hover:text-foreground"
                }`}
              >
                <Building className="size-3.5" />
                Pharmacies
                <span className={`ml-1 px-1.5 py-0.5 rounded-md text-[9px] font-black ${isPharmacyTab ? "bg-white/20" : "bg-muted/60"}`}>
                  {top5Pharmacies.length > 0 ? "Outlets" : "—"}
                </span>
              </button>
              <button
                onClick={() => handleOutletTabChange("drug_shop")}
                className={`flex-1 flex items-center justify-center gap-1.5 px-3 py-2.5 rounded-xl text-xs font-black transition-all ${
                  isDrugShopTab
                    ? "bg-amber-600 text-white shadow-sm"
                    : "text-muted-foreground hover:text-foreground"
                }`}
              >
                <Pill className="size-3.5" />
                Drug Shops
                <span className={`ml-1 px-1.5 py-0.5 rounded-md text-[9px] font-black ${isDrugShopTab ? "bg-white/20" : "bg-muted/60"}`}>
                  NDA Licensed
                </span>
              </button>
            </div>

            {/* ── NDA Regulatory Notice for Drug Shops ─── */}
            {isDrugShopTab && (
              <div className="mt-3 p-3 rounded-2xl bg-amber-500/10 border border-amber-500/25 flex items-start gap-2.5 text-xs text-amber-900 dark:text-amber-200">
                <AlertTriangle className="size-4 text-amber-600 dark:text-amber-400 flex-shrink-0 mt-0.5" />
                <div className="leading-relaxed">
                  <span className="font-bold">NDA Regulatory Notice:</span> Class C Drug Shops are legally restricted to OTC and essential items. Prescription drugs must be refilled at a licensed Pharmacy.
                </div>
              </div>
            )}

            {/* ── Sub-row: Top 5 / Search + Travel Mode ─────────── */}
            <div className="mt-3 flex items-center justify-between gap-2 flex-wrap">
              <div className="flex rounded-xl bg-muted/40 p-1 border border-border/40">
                <button
                  onClick={() => setViewTab("top5")}
                  className={`px-3 py-1.5 rounded-lg text-xs font-black transition-all ${
                    viewTab === "top5"
                      ? "bg-card text-foreground shadow-sm"
                      : "text-muted-foreground hover:text-foreground"
                  }`}
                >
                  Top 5 Nearest
                </button>
                <button
                  onClick={() => setViewTab("search")}
                  className={`px-3 py-1.5 rounded-lg text-xs font-black transition-all ${
                    viewTab === "search"
                      ? "bg-card text-foreground shadow-sm"
                      : "text-muted-foreground hover:text-foreground"
                  }`}
                >
                  Search & Filter
                </button>
              </div>

              <div className="flex rounded-xl bg-muted/40 p-1 border border-border/40">
                <button
                  onClick={() => setTransportMode("boda_boda")}
                  className={`flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-bold transition-all ${
                    transportMode === "boda_boda"
                      ? `${isDrugShopTab ? "bg-amber-600" : "bg-teal-600"} text-white shadow-sm`
                      : "text-muted-foreground hover:text-foreground"
                  }`}
                >
                  <Bike className="size-3.5" /> Boda
                </button>
                <button
                  onClick={() => setTransportMode("driving")}
                  className={`flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-bold transition-all ${
                    transportMode === "driving"
                      ? `${isDrugShopTab ? "bg-amber-600" : "bg-teal-600"} text-white shadow-sm`
                      : "text-muted-foreground hover:text-foreground"
                  }`}
                >
                  <Car className="size-3.5" /> Drive
                </button>
                <button
                  onClick={() => setTransportMode("walking")}
                  className={`flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-bold transition-all ${
                    transportMode === "walking"
                      ? `${isDrugShopTab ? "bg-amber-600" : "bg-teal-600"} text-white shadow-sm`
                      : "text-muted-foreground hover:text-foreground"
                  }`}
                >
                  <Walk className="size-3.5" /> Walk
                </button>
              </div>
            </div>
          </div>
          )}

          {/* ── Modal Body / Fullscreen Map View ────────────────────── */}
          <div className={
            isMapFullscreen
              ? "relative flex-1 h-full w-full overflow-hidden p-0 m-0"
              : "p-6 space-y-5 flex-1 overflow-y-auto no-scrollbar touch-auto overscroll-contain"
          }>
            {!isMapFullscreen && (
              <>
                {/* Location / Network warning */}
                {isNetworkIssue ? (
                  <div className="flex items-center justify-between p-3 rounded-2xl bg-amber-500/10 border border-amber-500/20 text-amber-800 dark:text-amber-300 text-xs">
                    <div className="flex items-center gap-2 min-w-0">
                      <WifiOff className="size-4 shrink-0 text-amber-600 dark:text-amber-400" />
                      <span className="truncate">
                        {isUsingPreviousLocation
                          ? "Network issue detected. Using your previously stored location (offline mode)."
                          : "Network issue detected. Defaulting to Kampala area."}
                      </span>
                    </div>
                    <Button size="sm" variant="outline" onClick={() => requestLocation()}
                      className="h-7 text-[10px] font-bold rounded-xl border-amber-500/30 bg-amber-500/15 hover:bg-amber-500/25 shrink-0 ml-2">
                      Retry GPS
                    </Button>
                  </div>
                ) : (geoStatus === "denied" || geoStatus === "error" || isGpsIssue) && (
                  <div className="flex items-center justify-between p-3 rounded-2xl bg-amber-500/10 border border-amber-500/20 text-amber-800 dark:text-amber-300 text-xs">
                    <div className="flex items-center gap-2 min-w-0">
                      <Location className="size-4 shrink-0 text-amber-600 dark:text-amber-400" />
                      <span className="truncate">
                        {isUsingPreviousLocation
                          ? "GPS issue detected. Using your previously stored location."
                          : "Location disabled. Showing default Kampala area."}
                      </span>
                    </div>
                    <Button size="sm" variant="outline" onClick={() => setShowLocationDialog(true)}
                      className="h-7 text-[10px] font-bold rounded-xl border-amber-500/30 bg-amber-500/15 hover:bg-amber-500/25 shrink-0 ml-2">
                      Enable Location
                    </Button>
                  </div>
                )}

                {/* ── Drug Shop regional info banner ───────────────────── */}
                <AnimatePresence mode="wait">
                  {isDrugShopTab && (
                    <motion.div
                      key="ds-banner"
                      initial={{ opacity: 0, height: 0 }}
                      animate={{ opacity: 1, height: "auto" }}
                      exit={{ opacity: 0, height: 0 }}
                      className="overflow-hidden"
                    >
                      <div className="flex items-center gap-3 p-3 rounded-2xl bg-amber-500/10 border border-amber-500/20">
                        <div className="w-8 h-8 rounded-xl bg-amber-500/20 border border-amber-500/30 flex items-center justify-center shrink-0">
                          <Pill className="size-4 text-amber-600 dark:text-amber-400" />
                        </div>
                        <div>
                          <p className="text-xs font-black text-amber-700 dark:text-amber-300">
                            NDA-Licensed Drug Shops — All 9 Regions
                          </p>
                          <p className="text-[10px] text-amber-600/70 dark:text-amber-400/70 mt-0.5">
                            Western · South Western · Central · Eastern · West Nile · Northern · South Eastern · Kampala Extra · North Eastern
                          </p>
                        </div>
                      </div>
                    </motion.div>
                  )}
                </AnimatePresence>

                {/* ── Top 5 Carousel ───────────────────────────────────── */}
                {viewTab === "top5" && (
                  <div>
                    <div className="flex items-center justify-between mb-2.5">
                      <span className={`text-[11px] font-black uppercase tracking-wider flex items-center gap-1.5 ${
                        isPharmacyTab ? "text-teal-600 dark:text-teal-400" : "text-amber-600 dark:text-amber-400"
                      }`}>
                        <Compass className="size-3.5" />
                        {isPharmacyTab ? "Top 5 Nearest Pharmacies" : "Top 5 Nearest Drug Shops"}
                      </span>
                      <span className="text-[10px] text-muted-foreground font-semibold">Tap to view route</span>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-5 gap-2">
                      {activeTop5.map((outlet, idx) => (
                        <Top5Card
                          key={outlet.id}
                          outlet={outlet}
                          index={idx}
                          isSelected={selectedPharmacy?.id === outlet.id}
                          onSelect={() => setSelectedPharmacy(outlet)}
                          accentClass={accentClass}
                          accentSolid={accentSolid}
                          isPharmacyTab={isPharmacyTab}
                          route={route}
                        />
                      ))}
                    </div>
                  </div>
                )}

                {/* ── Search & Filter ──────────────────────────────────── */}
                {viewTab === "search" && (
                  <div className="space-y-2.5">
                    <div className="flex flex-col sm:flex-row gap-2">
                      <div className="relative flex-1">
                        <Search className="absolute left-3 top-1/2 -translate-y-1/2 size-4 text-muted-foreground" />
                        <Input
                          placeholder={isPharmacyTab
                            ? "Search pharmacy name, pharmacist, district…"
                            : "Search drug shop name, district, region…"}
                          value={activeSearch}
                          onChange={(e) => setActiveSearch(e.target.value)}
                          className="pl-9 h-11 rounded-2xl font-medium"
                        />
                      </div>
                      <select
                        value={activeDistrict}
                        onChange={(e) => setActiveDistrict(e.target.value)}
                        className="h-11 px-3 rounded-2xl border border-input bg-background text-xs font-bold text-foreground focus:ring-2 focus:ring-ring sm:max-w-[200px]"
                      >
                        <option value="ALL">All Districts ({activeDistricts.length})</option>
                        {activeDistricts.map((d) => (
                          <option key={d} value={d}>{d}</option>
                        ))}
                      </select>
                    </div>

                    {/* Quick Regional Hub Chips */}
                    <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar py-0.5 text-[10px]">
                      {["ALL", "Kampala", "Wakiso", "Jinja", "Mbarara", "Gulu"].map((hub) => (
                        <button
                          key={hub}
                          type="button"
                          onClick={() => setActiveDistrict(hub)}
                          className={`px-2.5 py-1 rounded-lg border font-bold shrink-0 transition-all ${
                            activeDistrict === hub
                              ? `${isPharmacyTab ? "bg-teal-600 border-teal-600" : "bg-amber-600 border-amber-600"} text-white shadow-sm`
                              : "bg-muted/30 border-border/40 text-muted-foreground hover:bg-muted/60"
                          }`}
                        >
                          {hub === "ALL" ? "All Districts" : hub}
                        </button>
                      ))}
                    </div>

                    {/* Filtered list */}
                    <div className="max-h-40 overflow-y-auto no-scrollbar space-y-1.5 p-1 rounded-2xl bg-muted/20 border border-border/40">
                      {activeFiltered.length === 0 ? (
                        <p className="text-xs text-muted-foreground text-center py-4 font-semibold">
                          No matching {isPharmacyTab ? "pharmacies" : "drug shops"} found.
                        </p>
                      ) : (
                        activeFiltered.map((p) => {
                          const isSelected = selectedPharmacy?.id === p.id;
                          return (
                            <div
                              key={p.id}
                              onClick={() => setSelectedPharmacy(p)}
                              className={`p-2.5 rounded-xl cursor-pointer flex items-center justify-between transition-all ${
                                isSelected
                                  ? `${isPharmacyTab ? "bg-teal-500/15 border border-teal-500/40" : "bg-amber-500/15 border border-amber-500/40"} text-foreground`
                                  : "hover:bg-muted/40 text-muted-foreground"
                              }`}
                            >
                              <div className="min-w-0 pr-2">
                                <p className="text-xs font-bold text-foreground truncate">{p.name}</p>
                                <p className="text-[10px] truncate">{p.district}{p.region ? ` · ${p.region}` : ""}</p>
                              </div>
                              <span className={`text-[11px] font-black flex-shrink-0 ${
                                isPharmacyTab ? "text-teal-600 dark:text-teal-400" : "text-amber-600 dark:text-amber-400"
                              }`}>
                                {(isSelected && route ? route.distanceKm : p.distanceKm) !== undefined
                                  ? `${isSelected && route ? route.distanceKm : p.distanceKm} km`
                                  : ""}
                              </span>
                            </div>
                          );
                        })
                      )}
                    </div>
                  </div>
                )}

                {/* ── Map Header with Fullscreen button ── */}
                <div className="flex items-center justify-between pt-1">
                  <span className={`text-[11px] font-black uppercase tracking-wider flex items-center gap-1.5 ${accentText}`}>
                    <Compass className="size-3.5" />
                    {isPharmacyTab ? "Live Pharmacy Route Map" : "Live Drug Shop Route Map"}
                  </span>
                  <button
                    type="button"
                    onClick={() => setIsMapFullscreen(true)}
                    className="flex items-center gap-1.5 px-2.5 py-1 rounded-xl text-[11px] font-extrabold text-teal-700 dark:text-teal-300 bg-teal-500/10 hover:bg-teal-500/20 border border-teal-500/30 transition-all active:scale-95 shadow-sm"
                    title="Resize map to full screen view"
                  >
                    <Maximize2 className="size-3.5" />
                    <span>Full Screen</span>
                  </button>
                </div>
              </>
            )}

            {/* ── Map (Continuously mounted!) ─────────────────────────── */}
            <div className={isMapFullscreen ? "absolute inset-0 h-full w-full" : "w-full"}>
              <PharmacyRouteMap
                userCoords={userCoords}
                topPharmacies={mapOutlets}
                selectedPharmacy={selectedPharmacy}
                route={route}
                isRouteLoading={isRouteLoading}
                onSelectPharmacy={(p) => setSelectedPharmacy(p)}
                className={isMapFullscreen ? "h-full w-full" : "h-[260px] w-full"}
                isFullscreen={isMapFullscreen}
                onToggleFullscreen={() => setIsMapFullscreen((prev) => !prev)}
                transportMode={transportMode}
                onTransportModeChange={(mode) => setTransportMode(mode)}
                outletTab={outletTab}
                onOutletTabChange={(tab) => handleOutletTabChange(tab)}
                onNavigate={(p) => handleOpenExternalMaps(p)}
                onCall={(p) => p.phone && window.open(`tel:${p.phone}`)}
                onShare={(p) => handleShareOutlet(p)}
                onOpenVerification={() => setIsVerificationOpen(true)}
                medicine={selectedMed}
                onRefillLogged={(m, p) => onRefillLogged?.(m, p)}
                onClose={onClose}
              />
            </div>

            {/* ── Selected outlet detail card (Normal view only) ──────── */}
            {!isMapFullscreen && selectedPharmacy && (
              <SelectedCard
                outlet={selectedPharmacy}
                route={route}
                transportMode={transportMode}
                medicine={selectedMed}
                onRefillLogged={(m, p) => onRefillLogged?.(m, p)}
                onClose={onClose}
                onNavigate={() => handleOpenExternalMaps(selectedPharmacy)}
                onOpenVerification={() => setIsVerificationOpen(true)}
                onOpenQuickRefill={refillCandidates.length > 0 ? () => {
                  const first = refillCandidates[0];
                  setQuickRefillMedId(first.id);
                  setQuickRefillQty(String(first.totalQuantity || 30));
                  setIsQuickRefillOpen(true);
                } : undefined}
                onShare={() => handleShareOutlet(selectedPharmacy)}
                isDrugShop={selectedPharmacy.outletType === "drug_shop"}
              />
            )}

            {/* ── NDA Source Footer (Normal view only) ────────────────── */}
            {!isMapFullscreen && (
              <div className="p-3.5 rounded-2xl bg-muted/40 border border-border/40 flex items-center justify-between gap-3 text-xs text-muted-foreground mt-4">
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className={`p-1.5 rounded-lg border shrink-0 ${
                    isPharmacyTab
                      ? "bg-teal-500/10 border-teal-500/20 text-teal-600 dark:text-teal-400"
                      : "bg-amber-500/10 border-amber-500/20 text-amber-600 dark:text-amber-400"
                  }`}>
                    <ShieldCheck className="size-4" />
                  </div>
                  <div className="min-w-0">
                    <p className="font-bold text-foreground text-[11px] leading-tight truncate">
                      Source: National Drug Authority (NDA) Uganda
                    </p>
                    <p className="text-[10px] text-muted-foreground leading-tight mt-0.5 truncate">
                      {isPharmacyTab
                        ? "Official Register of Licensed Drug Outlets & Pharmacies"
                        : "Licensed Drug Shops — All 9 Regional Zones"}
                      {offlineMapStatus?.cached
                        ? ` · Offline Vector Pack (${(offlineMapStatus.sizeBytes / 1048576).toFixed(1)} MB)`
                        : " · Bundled Uganda Boundary Ready"}
                    </p>
                  </div>
                </div>
                <a
                  href="https://www.nda.or.ug"
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`inline-flex items-center gap-1 text-[10px] font-black uppercase tracking-wider hover:underline shrink-0 px-2.5 py-1 rounded-lg border ${
                    isPharmacyTab
                      ? "text-teal-600 dark:text-teal-400 bg-teal-500/10 border-teal-500/20"
                      : "text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/20"
                  }`}
                >
                  nda.or.ug
                </a>
              </div>
            )}
          </div>
        </motion.div>
      </motion.div>

      {/* Location Permission Dialog */}
      <PermissionRequest
        isOpen={showLocationDialog}
        onClose={() => setShowLocationDialog(false)}
        onConfirm={async () => {
          setShowLocationDialog(false);
          try { await requestLocation(); } catch (err) {
            console.warn("Location request failed:", err);
          }
        }}
        title="Enable Location Services"
        description="Allow Dawa Lens to access your device location to discover the nearest NDA-licensed pharmacies and drug shops in Uganda with real-time walking and driving routes."
        icon={Navigation}
        permissionName="Location"
      />

      {/* Community Verification Modal */}
      {selectedPharmacy && (
        <PharmacyVerificationModal
          pharmacy={selectedPharmacy}
          userCoords={userCoords}
          isOpen={isVerificationOpen}
          onClose={() => setIsVerificationOpen(false)}
        />
      )}

      {/* Quick "Log Refill Here" Modal -> MedVault */}
      {isQuickRefillOpen && selectedPharmacy && (
        <div className="fixed inset-0 z-[60] flex items-center justify-center p-4 bg-background/80 backdrop-blur-sm">
          <div className="w-full max-w-sm rounded-[22px] bg-card border border-border shadow-2xl p-5 space-y-4">
            <div>
              <h3 className="text-base font-bold text-foreground">Log Refill at {selectedPharmacy.name}</h3>
              <p className="text-xs text-muted-foreground mt-0.5">Update stock directly in your MedVault.</p>
            </div>
            <div className="space-y-3">
              <div className="space-y-1">
                <label className="text-[11px] font-semibold text-muted-foreground">Medicine</label>
                <select
                  value={quickRefillMedId}
                  onChange={(e) => {
                    setQuickRefillMedId(e.target.value);
                    const found = refillCandidates.find((m) => m.id === e.target.value);
                    if (found?.totalQuantity) setQuickRefillQty(String(found.totalQuantity));
                  }}
                  className="w-full h-10 px-3 rounded-xl border border-input bg-background text-xs font-medium"
                >
                  {refillCandidates.map((m) => (
                    <option key={m.id} value={m.id}>
                      {m.name} ({m.currentQuantity ?? "—"} left)
                    </option>
                  ))}
                </select>
              </div>
              <div className="space-y-1">
                <label className="text-[11px] font-semibold text-muted-foreground">New Quantity</label>
                <Input
                  type="number"
                  min={1}
                  value={quickRefillQty}
                  onChange={(e) => setQuickRefillQty(e.target.value)}
                  className="h-10 rounded-xl text-xs"
                />
              </div>
            </div>
            <div className="flex items-center gap-2 pt-2">
              <Button variant="ghost" onClick={() => setIsQuickRefillOpen(false)} className="flex-1 rounded-full h-10 text-xs">
                Cancel
              </Button>
              <Button
                className="flex-1 rounded-full h-10 text-xs font-semibold"
                onClick={async () => {
                  const target = refillCandidates.find((m) => m.id === quickRefillMedId);
                  const qty = Math.max(1, Number(quickRefillQty) || 0);
                  if (!target) return;
                  await updateMedicine(target.id, {
                    currentQuantity: qty,
                    totalQuantity: Math.max(qty, target.totalQuantity ?? qty),
                    notes: [target.notes, `Refilled at ${selectedPharmacy.name} (${new Date().toISOString().slice(0, 10)})`]
                      .filter(Boolean)
                      .join(" · "),
                  });
                  toast({
                    title: "Refill Logged to MedVault",
                    description: `${target.name} updated to ${qty} ${target.unit || "units"}.`,
                  });
                  setIsQuickRefillOpen(false);
                }}
              >
                Save Refill
              </Button>
            </div>
          </div>
        </div>
      )}
    </>,
    document.body
  );
};
