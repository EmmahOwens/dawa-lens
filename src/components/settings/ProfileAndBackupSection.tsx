import { useState, useRef } from "react";
import { User, ShieldCheck, Lock, Download, Upload, Trash2, Loader2, X, Plus } from "@/lib/icons";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription, DialogFooter } from "@/components/ui/dialog";
import { toast } from "sonner";
import type { UserProfile, Medicine, Reminder, DoseLog, WellnessLog, Patient } from "@/contexts/AppContext";
import {
  decryptBackupPayload,
  downloadEncryptedBackupFile,
  encryptBackupPayload,
} from "@/lib/encryptedBackup";
import { usersApi } from "@/services/api";
import { auth } from "@/lib/firebase";
import { deleteUser } from "firebase/auth";

interface ProfileAndBackupSectionProps {
  userProfile: UserProfile | null;
  medicines: Medicine[];
  reminders: Reminder[];
  doseLogs: DoseLog[];
  wellnessLogs: WellnessLog[];
  patients: Patient[];
  onUpdateProfile: (updates: Partial<UserProfile>) => Promise<void>;
  onClearLocalData: () => Promise<void>;
}

export function ProfileAndBackupSection({
  userProfile,
  medicines,
  reminders,
  doseLogs,
  wellnessLogs,
  patients,
  onUpdateProfile,
  onClearLocalData,
}: ProfileAndBackupSectionProps) {
  // Edit Profile Dialog State
  const [profileOpen, setProfileOpen] = useState(false);
  const [name, setName] = useState("");
  const [dob, setDob] = useState("");
  const [gender, setGender] = useState("");
  const [conditions, setConditions] = useState<string[]>([]);
  const [conditionInput, setConditionInput] = useState("");
  const [allergies, setAllergies] = useState<string[]>([]);
  const [allergyInput, setAllergyInput] = useState("");
  const [savingProfile, setSavingProfile] = useState(false);

  // Encrypted Backup State
  const [passphrase, setPassphrase] = useState("");
  const [exporting, setExporting] = useState(false);
  const [verifyPassphrase, setVerifyPassphrase] = useState("");
  const [verifiedSummary, setVerifiedSummary] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Delete Account Dialog State
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleteConfirmText, setDeleteConfirmText] = useState("");
  const [deletingAccount, setDeletingAccount] = useState(false);

  const openEditProfile = () => {
    setName(userProfile?.name || "");
    setDob(userProfile?.dateOfBirth || "");
    setGender(userProfile?.gender || "");
    setConditions(Array.isArray(userProfile?.conditions) ? [...userProfile!.conditions] : []);
    setAllergies(Array.isArray(userProfile?.allergies) ? [...userProfile!.allergies] : []);
    setConditionInput("");
    setAllergyInput("");
    setProfileOpen(true);
  };

  const addChip = (raw: string, list: string[], setList: (v: string[]) => void, clear: () => void) => {
    const parts = raw
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean);
    if (parts.length === 0) return;
    const next = [...list];
    for (const clean of parts) {
      if (!next.some((x) => x.toLowerCase() === clean.toLowerCase())) {
        next.push(clean);
      }
    }
    setList(next);
    clear();
  };

  const commitPendingList = (list: string[], pendingRaw: string): string[] => {
    const next = [...list];
    for (const part of pendingRaw.split(",")) {
      const clean = part.trim();
      if (clean && !next.some((x) => x.toLowerCase() === clean.toLowerCase())) {
        next.push(clean);
      }
    }
    return next;
  };

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    const finalConditions = commitPendingList(conditions, conditionInput);
    const finalAllergies = commitPendingList(allergies, allergyInput);
    setConditions(finalConditions);
    setAllergies(finalAllergies);
    setConditionInput("");
    setAllergyInput("");
    setSavingProfile(true);
    try {
      await onUpdateProfile({
        name: name.trim() || userProfile?.name || "User",
        dateOfBirth: dob.trim() || undefined,
        gender: gender ? (gender as "male" | "female") : undefined,
        conditions: finalConditions,
        allergies: finalAllergies,
      });
      toast.success("Clinical profile saved.");
      setProfileOpen(false);
    } catch {
      toast.error("Failed to update health profile.");
    } finally {
      setSavingProfile(false);
    }
  };

  const handleExportBackup = async () => {
    if (passphrase.length < 6) {
      toast.error("Enter a passphrase of at least 6 characters.");
      return;
    }
    setExporting(true);
    try {
      const payload = {
        exportedAt: new Date().toISOString(),
        app: "Dawa Lens",
        userProfile,
        medicines,
        reminders,
        doseLogs,
        wellnessLogs,
        patients,
      };
      const encrypted = await encryptBackupPayload(payload, passphrase);
      downloadEncryptedBackupFile(encrypted);
      setPassphrase("");
      toast.success("Encrypted AES-256-GCM backup downloaded.");
    } catch (err: any) {
      toast.error(err?.message || "Failed to encrypt backup.");
    } finally {
      setExporting(false);
    }
  };

  const handleVerifyFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      if (!verifyPassphrase) {
        toast.error("Enter your backup passphrase first to decrypt & verify.");
        return;
      }
      const data = await decryptBackupPayload<{
        medicines?: unknown[];
        reminders?: unknown[];
        doseLogs?: unknown[];
        wellnessLogs?: unknown[];
        patients?: unknown[];
        exportedAt?: string;
      }>(text, verifyPassphrase);
      setVerifiedSummary(
        `Verified backup (${data.exportedAt?.slice(0, 10) || "unknown date"}): ${data.medicines?.length || 0} meds, ${data.reminders?.length || 0} reminders, ${data.doseLogs?.length || 0} dose logs, ${data.wellnessLogs?.length || 0} wellness logs.`
      );
      toast.success("Backup decrypted & integrity verified!");
    } catch (err: any) {
      setVerifiedSummary(null);
      toast.error(err?.message || "Could not decrypt backup.");
    } finally {
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  };

  const handlePermanentDelete = async () => {
    if (deleteConfirmText.trim().toUpperCase() !== "DELETE") return;
    setDeletingAccount(true);
    try {
      const uid = userProfile?.id || auth.currentUser?.uid;
      if (uid) {
        try {
          await usersApi.deleteAccount(uid);
        } catch {
          if (auth.currentUser) {
            await deleteUser(auth.currentUser);
          }
        }
      }
      await onClearLocalData();
      toast.success("Account and health data permanently deleted.");
      setDeleteOpen(false);
    } catch (err: any) {
      toast.error(
        err?.message || "Could not delete account. Please sign in again and retry."
      );
    } finally {
      setDeletingAccount(false);
    }
  };

  return (
    <>
      <div className="space-y-5 my-6">
        {/* Editable Health Profile Card */}
        <div className="editorial-card p-6 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div className="space-y-1">
              <div className="flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.16em] text-primary">
                <User size={13} />
                Clinical Profile
              </div>
              <h3 className="text-base font-bold text-foreground">
                Conditions & Drug Allergies
              </h3>
              <p className="text-xs text-muted-foreground">
                {(userProfile?.conditions?.length || 0)} condition(s) · {(userProfile?.allergies?.length || 0)} allergy(ies) recorded
              </p>
            </div>
            <Button
              type="button"
              variant="outline"
              onClick={openEditProfile}
              className="rounded-full h-10 px-5 text-xs font-semibold"
            >
              Edit Health Profile
            </Button>
          </div>
          {((userProfile?.conditions?.length || 0) > 0 || (userProfile?.allergies?.length || 0) > 0) && (
            <div className="flex flex-wrap gap-1.5 pt-1">
              {(userProfile?.conditions || []).map((c) => (
                <span
                  key={`saved-cond-${c}`}
                  className="inline-flex items-center text-[11px] font-medium px-2.5 py-1 rounded-full bg-primary/10 border border-primary/20 text-primary"
                >
                  {c}
                </span>
              ))}
              {(userProfile?.allergies || []).map((a) => (
                <span
                  key={`saved-alg-${a}`}
                  className="inline-flex items-center text-[11px] font-medium px-2.5 py-1 rounded-full bg-rose-500/10 border border-rose-500/20 text-rose-600 dark:text-rose-300"
                >
                  Allergy: {a}
                </span>
              ))}
            </div>
          )}
        </div>

        {/* Encrypted AES-256-GCM Backup Card */}
        <div className="editorial-card p-6 space-y-4">
          <div className="space-y-1">
            <div className="flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.16em] text-emerald-600 dark:text-emerald-400">
              <Lock size={13} />
              AES-256-GCM Encrypted Backup
            </div>
            <h3 className="text-base font-bold text-foreground">
              Export & Verify Backup
            </h3>
            <p className="text-xs text-muted-foreground">
              Protects your records with PBKDF2-SHA256 (210k rounds) and AES-256-GCM. Format is interoperable between Web and Android.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className="flex gap-2">
              <input
                type="password"
                value={passphrase}
                onChange={(e) => setPassphrase(e.target.value)}
                placeholder="Passphrase (min 6 chars)"
                className="flex-1 h-10 px-3.5 rounded-full border border-border bg-secondary/40 text-xs text-foreground outline-none focus:border-primary"
              />
              <Button
                type="button"
                onClick={handleExportBackup}
                disabled={exporting || passphrase.length < 6}
                className="rounded-full h-10 px-4 text-xs font-semibold gap-1.5 shrink-0"
              >
                {exporting ? <Loader2 size={13} className="animate-spin" /> : <Download size={13} />}
                Export
              </Button>
            </div>

            <div className="flex gap-2">
              <input
                type="password"
                value={verifyPassphrase}
                onChange={(e) => setVerifyPassphrase(e.target.value)}
                placeholder="Passphrase to verify file"
                className="flex-1 h-10 px-3.5 rounded-full border border-border bg-secondary/40 text-xs text-foreground outline-none focus:border-primary"
              />
              <input
                ref={fileInputRef}
                type="file"
                accept=".json,.dawabackup.json"
                onChange={handleVerifyFile}
                className="hidden"
              />
              <Button
                type="button"
                variant="outline"
                onClick={() => fileInputRef.current?.click()}
                className="rounded-full h-10 px-4 text-xs font-semibold gap-1.5 shrink-0"
              >
                <Upload size={13} />
                Verify
              </Button>
            </div>
          </div>

          {verifiedSummary && (
            <div className="flex items-center gap-2 p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/25 text-xs text-emerald-700 dark:text-emerald-300">
              <ShieldCheck size={15} className="shrink-0" />
              <span>{verifiedSummary}</span>
            </div>
          )}
        </div>

        {/* Delete Account Permanently */}
        <div className="p-5 rounded-2xl border border-destructive/25 bg-destructive/[0.04] flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-sm font-semibold text-destructive">Delete Account Permanently</p>
            <p className="text-xs text-muted-foreground">
              Removes your Firebase Auth account and all cloud/local health records permanently.
            </p>
          </div>
          <Button
            type="button"
            variant="destructive"
            onClick={() => {
              setDeleteConfirmText("");
              setDeleteOpen(true);
            }}
            className="rounded-full h-10 px-5 text-xs font-semibold gap-1.5"
          >
            <Trash2 size={13} />
            Delete Account
          </Button>
        </div>
      </div>

      {/* Edit Health Profile Dialog */}
      <Dialog open={profileOpen} onOpenChange={setProfileOpen}>
        <DialogContent className="sm:max-w-lg p-0 border-0 overflow-hidden ms-dialog-shell ms-dialog-shell--approval [&>button]:text-white/75 [&>button:hover]:bg-white/15 [&>button:hover]:text-white [&>button]:top-4 [&>button]:right-4 [&>button]:z-[4]">
          <div className="relative z-[2] ms-dialog-band--approval px-6 pt-6 pb-5 pr-14">
            <div className="inline-flex items-center gap-2 mb-3">
              <div className="h-1.5 w-1.5 rounded-full bg-sky-400 shrink-0" aria-hidden="true" />
              <span className="editorial-mono text-[10px] text-white/65 tracking-[0.16em]">
                01 / CLINICAL PROFILE
              </span>
            </div>
            <DialogHeader className="text-left space-y-1">
              <DialogTitle className="text-[20px] font-semibold tracking-[-0.025em] text-white">
                Edit Health Profile
              </DialogTitle>
              <DialogDescription className="text-[12.5px] text-white/75">
                Keep your conditions and drug allergies up to date for DawaGPT and safer clinical checks.
              </DialogDescription>
            </DialogHeader>
          </div>
          <form onSubmit={handleSaveProfile} className="relative z-[2] space-y-4 px-6 pt-5 pb-6 max-h-[68vh] overflow-y-auto no-scrollbar">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="space-y-1">
                <label className="text-[11px] font-semibold text-muted-foreground">Full Name</label>
                <input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="w-full h-10 px-3.5 rounded-xl border border-border bg-secondary/40 text-sm text-foreground"
                />
              </div>
              <div className="space-y-1">
                <label className="text-[11px] font-semibold text-muted-foreground">Date of Birth</label>
                <input
                  type="date"
                  value={dob}
                  onChange={(e) => setDob(e.target.value)}
                  className="w-full h-10 px-3.5 rounded-xl border border-border bg-secondary/40 text-sm text-foreground"
                />
              </div>
            </div>

            <div className="space-y-1">
              <label className="text-[11px] font-semibold text-muted-foreground">Gender</label>
              <select
                value={gender}
                onChange={(e) => setGender(e.target.value)}
                className="w-full h-10 px-3.5 rounded-xl border border-border bg-secondary/40 text-sm text-foreground"
              >
                <option value="">Not specified</option>
                <option value="female">Female (Nyabo)</option>
                <option value="male">Male (Ssebo)</option>
              </select>
            </div>

            {/* Conditions Chips */}
            <div className="space-y-2">
              <label className="text-[11px] font-semibold text-muted-foreground">Medical Conditions</label>
              <div className="flex gap-2">
                <input
                  value={conditionInput}
                  onChange={(e) => setConditionInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter") {
                      e.preventDefault();
                      addChip(conditionInput, conditions, setConditions, () => setConditionInput(""));
                    }
                  }}
                  placeholder="e.g. Hypertension, Type 2 Diabetes"
                  className="flex-1 h-9 px-3 rounded-xl border border-border bg-secondary/40 text-xs"
                />
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => addChip(conditionInput, conditions, setConditions, () => setConditionInput(""))}
                  className="rounded-xl h-9"
                >
                  <Plus size={14} />
                </Button>
              </div>
              <div className="flex flex-wrap gap-1.5">
                {conditions.map((c) => (
                  <span key={c} className="inline-flex items-center gap-1 text-xs px-2.5 py-1 rounded-full bg-primary/10 text-primary">
                    {c}
                    <button type="button" onClick={() => setConditions(conditions.filter((x) => x !== c))}>
                      <X size={11} />
                    </button>
                  </span>
                ))}
              </div>
            </div>

            {/* Allergies Chips */}
            <div className="space-y-2">
              <label className="text-[11px] font-semibold text-muted-foreground">Drug Allergies</label>
              <div className="flex gap-2">
                <input
                  value={allergyInput}
                  onChange={(e) => setAllergyInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter") {
                      e.preventDefault();
                      addChip(allergyInput, allergies, setAllergies, () => setAllergyInput(""));
                    }
                  }}
                  placeholder="e.g. Penicillin, Sulfa drugs"
                  className="flex-1 h-9 px-3 rounded-xl border border-border bg-secondary/40 text-xs"
                />
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => addChip(allergyInput, allergies, setAllergies, () => setAllergyInput(""))}
                  className="rounded-xl h-9"
                >
                  <Plus size={14} />
                </Button>
              </div>
              <div className="flex flex-wrap gap-1.5">
                {allergies.map((a) => (
                  <span key={a} className="inline-flex items-center gap-1 text-xs px-2.5 py-1 rounded-full bg-rose-500/12 text-rose-600 dark:text-rose-300">
                    {a}
                    <button type="button" onClick={() => setAllergies(allergies.filter((x) => x !== a))}>
                      <X size={11} />
                    </button>
                  </span>
                ))}
              </div>
            </div>

            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setProfileOpen(false)} className="rounded-full">
                Cancel
              </Button>
              <Button type="submit" disabled={savingProfile} className="rounded-full">
                {savingProfile && <Loader2 size={14} className="animate-spin mr-1.5" />}
                Save Profile
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Permanent Account Deletion Dialog */}
      <Dialog open={deleteOpen} onOpenChange={setDeleteOpen}>
        <DialogContent className="sm:max-w-md p-0 border-0 overflow-hidden ms-dialog-shell ms-dialog-shell--error [&>button]:text-white/75 [&>button:hover]:bg-white/15 [&>button:hover]:text-white [&>button]:top-4 [&>button]:right-4 [&>button]:z-[4]">
          <div className="relative z-[2] ms-dialog-band--error px-6 pt-6 pb-5 pr-14">
            <div className="inline-flex items-center gap-2 mb-3">
              <div className="h-1.5 w-1.5 rounded-full bg-rose-400 shrink-0" aria-hidden="true" />
              <span className="editorial-mono text-[10px] text-white/65 tracking-[0.16em]">
                SYS // IRREVERSIBLE
              </span>
            </div>
            <DialogHeader className="text-left space-y-1">
              <DialogTitle className="text-[20px] font-semibold tracking-[-0.025em] text-white">
                Delete Account Permanently?
              </DialogTitle>
              <DialogDescription className="text-[12.5px] text-white/75">
                This cannot be undone. Type <strong className="text-white">DELETE</strong> below to confirm permanent removal of your account, medications, reminders, logs, and caregiver links.
              </DialogDescription>
            </DialogHeader>
          </div>
          <div className="relative z-[2] px-6 pt-5 pb-6 space-y-4">
          <input
            value={deleteConfirmText}
            onChange={(e) => setDeleteConfirmText(e.target.value)}
            placeholder="Type DELETE to confirm"
            className="w-full h-10 px-3.5 rounded-xl border border-destructive/40 bg-secondary/40 text-sm font-mono uppercase"
          />
          <DialogFooter className="gap-2">
            <Button type="button" variant="outline" onClick={() => setDeleteOpen(false)} className="rounded-full">
              Cancel
            </Button>
            <Button
              type="button"
              variant="destructive"
              disabled={deletingAccount || deleteConfirmText.trim().toUpperCase() !== "DELETE"}
              onClick={handlePermanentDelete}
              className="rounded-full"
            >
              {deletingAccount && <Loader2 size={14} className="animate-spin mr-1.5" />}
              Delete Forever
            </Button>
          </DialogFooter>
          </div>
        </DialogContent>
      </Dialog>
    </>
  );
}
