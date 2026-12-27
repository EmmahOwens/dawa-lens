import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  updateDoc,
  where,
} from "firebase/firestore";
import { db } from "@/lib/firebase";
import { caregiversApi } from "@/services/api";

export interface CaregiverInvite {
  code: string;
  patientUserId: string;
  patientName: string;
  status: "active" | "claimed" | "revoked";
  createdAt: string;
  expiresAt: string;
}

export interface CaregiverLinkSummary {
  activeRemindersCount: number;
  adherence7d: number | null;
  recentLogsCount: number;
  lastDoseAt: string | null;
  lastDoseAction: string | null;
  lastMedicineName: string | null;
}

export interface CaregiverLink {
  id: string;
  patientUserId: string;
  patientName: string;
  caregiverUserId: string;
  caregiverName: string;
  caregiverEmail?: string | null;
  relationship: string;
  inviteCode: string;
  status: "active" | "revoked";
  notifyMissedDoses: boolean;
  createdAt: string;
  updatedAt?: string;
  summary?: CaregiverLinkSummary | null;
}

export interface CaregiverLinksResponse {
  myCaregivers: CaregiverLink[];
  monitoring: CaregiverLink[];
}

const INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

export function normalizeInviteCode(raw: string): string {
  return String(raw || "")
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "")
    .slice(0, 8);
}

export function isValidInviteCode(raw: string): boolean {
  const code = normalizeInviteCode(raw);
  return code.length === 6 && /^[A-Z0-9]{6}$/.test(code);
}

function generateLocalCode(length = 6): string {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => INVITE_ALPHABET[b % INVITE_ALPHABET.length]).join("");
}

export async function createCaregiverInvite(
  userId: string,
  patientName: string
): Promise<CaregiverInvite> {
  try {
    return await caregiversApi.createInvite({ patientName });
  } catch {
    const code = generateLocalCode(6);
    const now = new Date();
    const invite: CaregiverInvite = {
      code,
      patientUserId: userId,
      patientName: patientName.trim() || "Dawa Lens User",
      status: "active",
      createdAt: now.toISOString(),
      expiresAt: new Date(now.getTime() + 48 * 60 * 60 * 1000).toISOString(),
    };
    await setDoc(doc(db, "caregiverInvites", code), invite);
    return invite;
  }
}

export async function claimCaregiverInvite(params: {
  caregiverUserId: string;
  caregiverName: string;
  caregiverEmail?: string | null;
  code: string;
  relationship: string;
}): Promise<CaregiverLink> {
  const cleanCode = normalizeInviteCode(params.code);
  if (!isValidInviteCode(cleanCode)) {
    throw new Error("Please enter a valid 6-character invite code.");
  }
  try {
    return await caregiversApi.claimInvite({
      code: cleanCode,
      caregiverName: params.caregiverName,
      caregiverEmail: params.caregiverEmail ?? null,
      relationship: params.relationship || "Caregiver",
    });
  } catch (apiErr: any) {
    // If server returned a clear domain error (400/404/409/410), surface it immediately.
    if (apiErr?.status && [400, 403, 404, 409, 410].includes(apiErr.status)) {
      throw new Error(apiErr.message || "Could not claim invite code.");
    }
    // Direct Firestore fallback
    const inviteRef = doc(db, "caregiverInvites", cleanCode);
    const inviteSnap = await getDoc(inviteRef);
    if (!inviteSnap.exists()) {
      throw new Error("Invite code not found. Please check the code and try again.");
    }
    const invite = inviteSnap.data() as CaregiverInvite;
    if (invite.status !== "active") {
      throw new Error("This invite code has already been used or revoked.");
    }
    if (invite.expiresAt && new Date(invite.expiresAt).getTime() < Date.now()) {
      throw new Error("This invite code has expired.");
    }
    if (invite.patientUserId === params.caregiverUserId) {
      throw new Error("You cannot link your own account as your caregiver.");
    }

    const linkId = `${invite.patientUserId}_${params.caregiverUserId}`;
    const nowIso = new Date().toISOString();
    const link: CaregiverLink = {
      id: linkId,
      patientUserId: invite.patientUserId,
      patientName: invite.patientName || "Patient",
      caregiverUserId: params.caregiverUserId,
      caregiverName: params.caregiverName || "Caregiver",
      caregiverEmail: params.caregiverEmail ?? null,
      relationship: params.relationship || "Caregiver",
      inviteCode: cleanCode,
      status: "active",
      notifyMissedDoses: true,
      createdAt: nowIso,
      updatedAt: nowIso,
    };

    await setDoc(doc(db, "caregiverLinks", linkId), link);
    await updateDoc(inviteRef, {
      status: "claimed",
      claimedBy: params.caregiverUserId,
      claimedAt: nowIso,
    });
    return link;
  }
}

async function computeFirestorePatientSummary(patientUserId: string): Promise<CaregiverLinkSummary> {
  const cutoffMs = Date.now() - 7 * 24 * 60 * 60 * 1000;
  const [remSnap, logSnap] = await Promise.all([
    getDocs(query(collection(db, "reminders"), where("userId", "==", patientUserId))),
    getDocs(query(collection(db, "doseLogs"), where("userId", "==", patientUserId))),
  ]);

  const activeRemindersCount = remSnap.docs.filter((d) => d.data()?.enabled !== false).length;
  const logs = logSnap.docs.map((d) => d.data());
  const recent = logs.filter((l) => {
    const ts = l.actionTime || l.scheduledTime;
    return ts ? new Date(ts).getTime() >= cutoffMs : false;
  });
  const taken = recent.filter((l) => l.action === "taken").length;
  const scored = recent.filter(
    (l) => l.action === "taken" || l.action === "missed" || l.action === "skipped"
  ).length;

  let lastDoseAt: string | null = null;
  let lastDoseAction: string | null = null;
  let lastMedicineName: string | null = null;
  for (const l of logs) {
    const ts = l.actionTime || l.scheduledTime;
    if (!ts) continue;
    if (!lastDoseAt || new Date(ts).getTime() > new Date(lastDoseAt).getTime()) {
      lastDoseAt = ts;
      lastDoseAction = l.action || null;
      lastMedicineName = l.medicineName || null;
    }
  }

  return {
    activeRemindersCount,
    adherence7d: scored > 0 ? Math.round((taken / scored) * 100) : null,
    recentLogsCount: recent.length,
    lastDoseAt,
    lastDoseAction,
    lastMedicineName,
  };
}

export async function fetchCaregiverLinks(uid: string): Promise<CaregiverLinksResponse> {
  try {
    return await caregiversApi.getLinks();
  } catch {
    const [asPatientSnap, asCaregiverSnap] = await Promise.all([
      getDocs(query(collection(db, "caregiverLinks"), where("patientUserId", "==", uid))),
      getDocs(query(collection(db, "caregiverLinks"), where("caregiverUserId", "==", uid))),
    ]);

    const myCaregivers = asPatientSnap.docs
      .map((d) => ({ id: d.id, ...(d.data() as Omit<CaregiverLink, "id">) }))
      .filter((l) => l.status === "active");

    const rawMonitoring = asCaregiverSnap.docs
      .map((d) => ({ id: d.id, ...(d.data() as Omit<CaregiverLink, "id">) }))
      .filter((l) => l.status === "active");

    const monitoring = await Promise.all(
      rawMonitoring.map(async (link) => {
        try {
          const summary = await computeFirestorePatientSummary(link.patientUserId);
          return { ...link, summary };
        } catch {
          return { ...link, summary: null };
        }
      })
    );

    return { myCaregivers, monitoring };
  }
}

export async function revokeCaregiverLink(linkId: string): Promise<void> {
  try {
    await caregiversApi.revokeLink(linkId);
  } catch {
    await deleteDoc(doc(db, "caregiverLinks", linkId));
  }
}
