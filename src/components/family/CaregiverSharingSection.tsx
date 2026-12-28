import { useState, useEffect, useCallback } from "react";
import { Users, Copy, Check, Link2, Trash2, Loader2, ShieldCheck, RefreshCw, KeyRound } from "@/lib/icons";
import ConfirmationDialog from "@/components/ConfirmationDialog";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import {
  createCaregiverInvite,
  claimCaregiverInvite,
  fetchCaregiverLinks,
  revokeCaregiverLink,
  type CaregiverInvite,
  type CaregiverLink,
} from "@/services/caregiverService";
import { formatDistanceToNow } from "date-fns";

interface CaregiverSharingSectionProps {
  userId: string | null;
  userName: string;
  userEmail?: string | null;
}

export function CaregiverSharingSection({
  userId,
  userName,
  userEmail,
}: CaregiverSharingSectionProps) {
  const [myCaregivers, setMyCaregivers] = useState<CaregiverLink[]>([]);
  const [monitoring, setMonitoring] = useState<CaregiverLink[]>([]);
  const [loading, setLoading] = useState(false);
  const [activeInvite, setActiveInvite] = useState<CaregiverInvite | null>(null);
  const [creatingInvite, setCreatingInvite] = useState(false);
  const [copied, setCopied] = useState(false);

  const [joinCode, setJoinCode] = useState("");
  const [joinRelation, setJoinRelation] = useState("Family Caregiver");
  const [claiming, setClaiming] = useState(false);

  const loadLinks = useCallback(async () => {
    if (!userId) return;
    setLoading(true);
    try {
      const data = await fetchCaregiverLinks(userId);
      setMyCaregivers(data.myCaregivers || []);
      setMonitoring(data.monitoring || []);
    } catch {
      // Non-fatal offline state
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadLinks();
  }, [loadLinks]);

  const handleGenerateInvite = async () => {
    if (!userId) {
      toast.error("Sign in to generate a caregiver invite code.");
      return;
    }
    setCreatingInvite(true);
    try {
      const invite = await createCaregiverInvite(userId, userName || "Dawa Lens User");
      setActiveInvite(invite);
      toast.success("6-character caregiver invite code created (valid 48h).");
    } catch (err: any) {
      toast.error(err?.message || "Could not generate invite code.");
    } finally {
      setCreatingInvite(false);
    }
  };

  const handleCopyCode = async () => {
    if (!activeInvite) return;
    try {
      await navigator.clipboard.writeText(activeInvite.code);
      setCopied(true);
      toast.success("Invite code copied!");
      setTimeout(() => setCopied(false), 1800);
    } catch {
      toast.info(`Code: ${activeInvite.code}`);
    }
  };

  const handleClaim = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!userId) {
      toast.error("Sign in to link a caregiver account.");
      return;
    }
    setClaiming(true);
    try {
      await claimCaregiverInvite({
        caregiverUserId: userId,
        caregiverName: userName || "Caregiver",
        caregiverEmail: userEmail ?? null,
        code: joinCode,
        relationship: joinRelation.trim() || "Caregiver",
      });
      setJoinCode("");
      toast.success("Caregiver link activated! You can now monitor adherence.");
      await loadLinks();
    } catch (err: any) {
      toast.error(err?.message || "Could not link invite code.");
    } finally {
      setClaiming(false);
    }
  };

  const handleRevoke = async (link: CaregiverLink) => {
    try {
      await revokeCaregiverLink(link.id);
      toast.success("Caregiver link removed.");
      await loadLinks();
    } catch (err: any) {
      toast.error(err?.message || "Failed to remove caregiver link.");
    }
  };

  const [revokeTarget, setRevokeTarget] = useState<{
    link: CaregiverLink;
    mode: "revoke" | "leave";
  } | null>(null);

  if (!userId) return null;

  return (
    <section className="editorial-card p-6 sm:p-7 space-y-6 mt-8">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <div className="flex items-center gap-2 text-[10px] font-bold uppercase tracking-[0.16em] text-primary">
            <Users size={13} />
            Cross-Account Caregiver Sharing
          </div>
          <h2 className="text-xl font-bold tracking-[-0.02em] text-foreground">
            Invite-Code Circle
          </h2>
          <p className="text-xs text-muted-foreground max-w-xl">
            Share read-only adherence updates and missed-dose alerts across separate Firebase accounts using a one-time 6-character code.
          </p>
        </div>
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={loadLinks}
          disabled={loading}
          className="rounded-full h-9 text-xs gap-1.5"
        >
          <RefreshCw size={13} className={loading ? "animate-spin" : ""} />
          Refresh
        </Button>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
        {/* Generate Invite Code */}
        <div className="p-5 rounded-2xl bg-secondary/35 border border-border space-y-3">
          <div className="flex items-center gap-2 text-xs font-semibold text-foreground">
            <KeyRound size={15} className="text-primary" />
            Invite a Caregiver
          </div>
          <p className="text-[11px] text-muted-foreground leading-relaxed">
            Generate a temporary 48-hour code for a loved one to monitor your medication adherence and receive missed-dose push alerts.
          </p>
          {activeInvite ? (
            <div className="flex items-center justify-between gap-3 p-3 rounded-xl bg-card border border-primary/30">
              <div>
                <p className="text-[10px] uppercase tracking-wider text-muted-foreground font-semibold">
                  Share this code (48h)
                </p>
                <p className="font-mono text-2xl font-bold tracking-[0.24em] text-primary">
                  {activeInvite.code}
                </p>
              </div>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleCopyCode}
                className="rounded-full h-9 text-xs gap-1.5 shrink-0"
              >
                {copied ? <Check size={14} className="text-emerald-500" /> : <Copy size={14} />}
                {copied ? "Copied" : "Copy"}
              </Button>
            </div>
          ) : null}
          <Button
            type="button"
            onClick={handleGenerateInvite}
            disabled={creatingInvite}
            className="w-full rounded-full h-10 text-xs font-semibold bg-[#0066cc] dark:bg-[#0071e3] text-white"
          >
            {creatingInvite ? (
              <Loader2 size={14} className="animate-spin mr-2" />
            ) : (
              <KeyRound size={14} className="mr-2" />
            )}
            {activeInvite ? "Generate New Code" : "Generate Invite Code"}
          </Button>
        </div>

        {/* Join via Invite Code */}
        <form onSubmit={handleClaim} className="p-5 rounded-2xl bg-secondary/35 border border-border space-y-3">
          <div className="flex items-center gap-2 text-xs font-semibold text-foreground">
            <Link2 size={15} className="text-emerald-600 dark:text-emerald-400" />
            Join Using Invite Code
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
            <input
              type="text"
              maxLength={8}
              value={joinCode}
              onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
              placeholder="e.g. K7M9P2"
              className="h-10 px-3.5 rounded-full border border-border bg-card text-foreground font-mono text-sm uppercase tracking-widest outline-none focus:border-primary"
            />
            <input
              type="text"
              maxLength={64}
              value={joinRelation}
              onChange={(e) => setJoinRelation(e.target.value)}
              placeholder="Relationship (e.g. Daughter)"
              className="h-10 px-3.5 rounded-full border border-border bg-card text-foreground text-xs outline-none focus:border-primary"
            />
          </div>
          <Button
            type="submit"
            disabled={claiming || joinCode.trim().length < 6}
            className="w-full rounded-full h-10 text-xs font-semibold bg-emerald-600 hover:bg-emerald-700 text-white"
          >
            {claiming ? <Loader2 size={14} className="animate-spin mr-2" /> : <Link2 size={14} className="mr-2" />}
            Link Caregiver Account
          </Button>
        </form>
      </div>

      {/* Linked Caregivers List */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-5 pt-2">
        <div className="space-y-2.5">
          <h3 className="text-[11px] font-bold uppercase tracking-wider text-muted-foreground">
            My Caregivers ({myCaregivers.length})
          </h3>
          {myCaregivers.length === 0 ? (
            <p className="text-xs text-muted-foreground p-4 rounded-xl border border-dashed border-border">
              No external caregivers linked yet. Share an invite code above to allow a trusted caregiver to monitor your adherence.
            </p>
          ) : (
            myCaregivers.map((link) => (
              <div
                key={link.id}
                className="flex items-center justify-between gap-3 p-3.5 rounded-xl bg-card border border-border"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <ShieldCheck size={14} className="text-emerald-500 shrink-0" />
                    <p className="text-sm font-semibold text-foreground truncate">
                      {link.caregiverName}
                    </p>
                  </div>
                  <p className="text-[11px] text-muted-foreground truncate">
                    {link.relationship} · Missed-dose alerts {link.notifyMissedDoses ? "ON" : "OFF"}
                  </p>
                </div>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={() => setRevokeTarget({ link, mode: "revoke" })}
                  className="text-destructive hover:text-destructive hover:bg-destructive/10 rounded-full h-8 px-2.5 text-xs shrink-0"
                >
                  <Trash2 size={13} className="mr-1" />
                  Revoke
                </Button>
              </div>
            ))
          )}
        </div>

        <div className="space-y-2.5">
          <h3 className="text-[11px] font-bold uppercase tracking-wider text-muted-foreground">
            Monitored People ({monitoring.length})
          </h3>
          {monitoring.length === 0 ? (
            <p className="text-xs text-muted-foreground p-4 rounded-xl border border-dashed border-border">
              Enter someone&apos;s invite code above to view their 7-day adherence and missed-dose status.
            </p>
          ) : (
            monitoring.map((link) => {
              const adh = link.summary?.adherence7d;
              return (
                <div
                  key={link.id}
                  className="p-4 rounded-xl bg-card border border-border space-y-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-foreground truncate">
                        {link.patientName}
                      </p>
                      <p className="text-[11px] text-muted-foreground">{link.relationship}</p>
                    </div>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => setRevokeTarget({ link, mode: "leave" })}
                      className="text-muted-foreground hover:text-destructive rounded-full h-8 px-2.5 text-xs"
                    >
                      Leave
                    </Button>
                  </div>
                  <div className="flex flex-wrap items-center gap-2 text-[11px]">
                    <span className="px-2.5 py-0.5 rounded-full bg-primary/10 text-primary font-semibold">
                      7d Adherence: {adh != null ? `${adh}%` : "No logs"}
                    </span>
                    <span className="px-2.5 py-0.5 rounded-full bg-secondary text-foreground font-medium">
                      {link.summary?.activeRemindersCount ?? 0} active reminders
                    </span>
                    {link.summary?.lastDoseAt && (
                      <span className="text-muted-foreground">
                        Last: {link.summary.lastMedicineName || "Dose"} ({link.summary.lastDoseAction}) ·{" "}
                        {formatDistanceToNow(new Date(link.summary.lastDoseAt), { addSuffix: true })}
                      </span>
                    )}
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>

      <ConfirmationDialog
        open={!!revokeTarget}
        onOpenChange={(open) => {
          if (!open) setRevokeTarget(null);
        }}
        eyebrow="01 / CAREGIVER CIRCLE"
        title={
          revokeTarget?.mode === "leave"
            ? "Stop Monitoring Profile?"
            : "Revoke Caregiver Access?"
        }
        description={
          revokeTarget?.mode === "leave"
            ? `You will no longer see adherence updates for ${revokeTarget?.link.patientName || "this profile"}.`
            : `${revokeTarget?.link.caregiverName || "This caregiver"} will immediately lose read-only access to your adherence updates.`
        }
        confirmLabel={revokeTarget?.mode === "leave" ? "Leave Circle" : "Revoke Access"}
        onConfirm={async () => {
          if (revokeTarget) await handleRevoke(revokeTarget.link);
        }}
      />
    </section>
  );
}
