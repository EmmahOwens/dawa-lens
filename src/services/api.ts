import { auth } from "@/lib/firebase";
import type {
  Medicine,
  Reminder,
  UserProfile,
  DoseLog,
  WellnessLog,
  Patient,
  ScheduleAuditLog,
} from "../contexts/AppContext";
import type { AIAction } from "./aiAssistantService";

const getBaseUrl = () => {
  const envUrl = import.meta.env.VITE_API_URL;
  if (envUrl) {
    return envUrl.endsWith("/v1") ? envUrl : `${envUrl}/v1`;
  }

  return "https://dawa-lens.onrender.com/api/v1";
};

const BASE_URL = getBaseUrl();

/** Custom error that carries extra fields from the backend JSON response. */
class ApiError extends Error {
  [key: string]: unknown;
  code?: string;
  statusCode?: number;
  constructor(data: Record<string, unknown>, statusCode?: number) {
    super(
      (data.error as string) || (data.message as string) || "Request failed"
    );
    this.code = data.code as string;
    this.statusCode = statusCode;
    Object.assign(this, data);
  }
}

async function request<T>(path: string, options?: RequestInit & { timeoutMs?: number }): Promise<T> {
  const { timeoutMs = 20000, ...fetchOptions } = options || {};
  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), timeoutMs);

  const headers: Record<string, string> = {
    "Content-Type": "application/json",
  };

  const user = auth.currentUser;
  if (user) {
    try {
      const token = await user.getIdToken();
      headers["Authorization"] = `Bearer ${token}`;
    } catch (err) {
      console.warn("[api] Failed to retrieve auth ID token:", err);
    }
  }

  try {
    const res = await fetch(`${BASE_URL}${path}`, {
      ...fetchOptions,
      signal: fetchOptions.signal || controller.signal,
      headers: {
        ...headers,
        ...(fetchOptions?.headers as Record<string, string>),
      },
    });
    if (!res.ok) {
      const data = await res.json().catch(() => ({ error: `Request failed with status ${res.status}` }));
      throw new ApiError(data, res.status);
    }
    try {
      return (await res.json()) as T;
    } catch {
      return {} as T;
    }
  } catch (err: any) {
    if (err.name === "AbortError") {
      throw new ApiError({ error: `Request to ${path} timed out after ${timeoutMs / 1000}s` }, 408);
    }
    throw err;
  } finally {
    clearTimeout(timeoutId);
  }
}

async function streamRequest(
  path: string,
  options?: RequestInit
): Promise<ReadableStream> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
  };

  const user = auth.currentUser;
  if (user) {
    try {
      const token = await user.getIdToken();
      headers["Authorization"] = `Bearer ${token}`;
    } catch (err) {
      console.warn("[api] Failed to retrieve auth ID token for stream:", err);
    }
  }

  const res = await fetch(`${BASE_URL}${path}`, {
    ...options,
    headers: {
      ...headers,
      ...(options?.headers as Record<string, string>),
    },
  });

  if (!res.ok) {
    const data = await res.json().catch(() => ({ error: `Request failed with status ${res.status}` }));
    throw new ApiError(data, res.status);
  }

  if (!res.body) {
    throw new Error("Response body is empty");
  }

  return res.body;
}

// --- Vision AI ---
export const visionApi = {
  // Long timeout: the hosted API (Render free tier) can take ~60s to wake from
  // a cold start; aborting at 20s made every first scan after idle fail.
  identifyPill: (data: { image?: string; patientAge?: string; ocrText: string }) =>
    request<unknown>("/vision/pill-id", {
      method: "POST",
      timeoutMs: 60000,
      body: JSON.stringify(data),
    }),
};

/**
 * Fire-and-forget ping to the API health endpoint.
 * Wakes the hosted backend from a cold start at app launch so the first
 * real request (e.g. a pill scan) does not absorb the spin-up delay.
 * Never throws — failures are irrelevant to the caller.
 */
export async function warmUpApi(): Promise<void> {
  try {
    const healthUrl = `${BASE_URL.replace(/\/v1\/?$/, "")}/health`;
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 90000);
    await fetch(healthUrl, { signal: controller.signal });
    clearTimeout(timeoutId);
  } catch {
    // Non-fatal: the scan flow retries on transient failures anyway.
  }
}

// --- Generative AI (Coaching & Holistic Safety) ---
const sanitizeMedicines = (medicines?: Medicine[]): Medicine[] | undefined => {
  if (!medicines) return undefined;
  return medicines.map(({ imageUrl, ...rest }) => rest) as Medicine[];
};

export const aiApi = {
  getCoachAdvice: (data: {
    logs: DoseLog[];
    medicines: Medicine[];
    userName?: string;
  }) =>
    request<{ advice: string; patterns: string[]; adherenceScore: number }>(
      "/ai/coach",
      {
        method: "POST",
        body: JSON.stringify({
          ...data,
          medicines: sanitizeMedicines(data.medicines),
        }),
      }
    ),

  getHealthDiscoveries: () =>
    request<{ healthTip: string; didYouKnow: string }>("/ai/health-discoveries", {
      method: "POST",
    }),

  checkHolisticSafety: (data: {
    medicines: Medicine[];
    lifestyleFactors: string[];
  }) =>
    request<unknown>("/ai/holistic-safety", {
      method: "POST",
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),

  getTravelAdvice: (data: {
    medicines: Medicine[];
    destination: string;
    currentCity?: string;
    homeTimezone?: string;
    targetTimezone?: string;
  }) =>
    request<unknown>("/ai/travel", {
      method: "POST",
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),

  getWellnessInsight: (data: {
    doseLogs: DoseLog[];
    wellnessLogs: WellnessLog[];
    medicines: Medicine[];
    /** Optional patient context forwarded to the AI for personalised summaries */
    patientContext?: {
      name?: string;
      age?: number;
      gender?: string | null;
      /** "self" | "family" | "client" — drives tone and report template */
      type?: string;
      conditions?: string[];
      allergies?: string[];
    };
  }) =>
    request<unknown>("/ai/wellness-insight", {
      method: "POST",
      timeoutMs: 18000,
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),

  checkMealSafety: (data: { medicines: Medicine[]; mealDescription: string }) =>
    request<unknown>("/ai/meal-check", {
      method: "POST",
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),

  getNutritionalGuidance: (data: { medicines: Medicine[] }) =>
    request<{
      warnings?: { explanation: string }[];
      recommendations?: { food: string; benefit: string }[];
    }>("/ai/nutritional-guidance", {
      method: "POST",
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),

  getEmotionReflection: (data: {
    mood: number;
    energy: number;
    symptoms: string[];
    medicines: Medicine[];
  }) =>
    request<{ reflection: string; affirmation: string; tip: string }>(
      "/ai/emotion-reflection",
      {
        method: "POST",
        body: JSON.stringify({
          ...data,
          medicines: sanitizeMedicines(data.medicines),
        }),
      }
    ),

  chat: (data: {
    messages: unknown[];
    medicines: Medicine[];
    userProfile: UserProfile | null;
    doseLogs: DoseLog[];
    reminders?: Reminder[];
    wellnessLogs?: WellnessLog[];
    vitalitySummary?: any[];
    patients?: Patient[];
    selectedPatientId?: string | null;
    currentPage?: string | null;
  }) =>
    request<{
      text: string;
      source: string;
      suggestions: string[];
      action?: AIAction;
    }>("/ai/chat", {
      method: "POST",
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),

  chatStream: (
    data: {
      messages: unknown[];
      medicines: Medicine[];
      userProfile: UserProfile | null;
      doseLogs: DoseLog[];
      reminders?: Reminder[];
      wellnessLogs?: WellnessLog[];
      vitalitySummary?: any[];
      patients?: Patient[];
      selectedPatientId?: string | null;
      currentPage?: string | null;
    },
    signal?: AbortSignal
  ) =>
    streamRequest("/ai/chat/stream", {
      method: "POST",
      signal,
      body: JSON.stringify({
        ...data,
        medicines: sanitizeMedicines(data.medicines),
      }),
    }),
};

export const doseLogsApi = {
  create: (data: {
    id?: string;
    userId: string;
    medicineName: string;
    action: "taken" | "skipped" | "missed" | "snoozed";
    actionTime?: string;
    dose?: string;
    medicineId?: string;
    reminderId?: string;
    scheduledTime?: string;
    patientId?: string | null;
    idempotencyKey?: string;
    isSnoozed?: boolean;
    snoozeUntil?: string;
  }) =>
    request<{
      id: string;
      newQuantity?: number;
      scheduledTime?: string;
      adjustedSchedule?: {
        reminderId: string;
        originalTime: string;
        adjustedTime: string;
        timeOffsetMinutes: number;
      };
      [key: string]: unknown;
    }>("/doselogs", {
      method: "POST",
      body: JSON.stringify(data),
    }),

  getAll: (userId: string, patientId?: string) =>
    request<DoseLog[]>(
      `/doselogs?userId=${encodeURIComponent(userId)}${
        patientId ? `&patientId=${encodeURIComponent(patientId)}` : ""
      }`
    ),

  delete: (id: string) =>
    request<void>(`/doselogs/${encodeURIComponent(id)}`, {
      method: "DELETE",
    }),
};

export interface SyncSnapshotResponse {
  userProfile: UserProfile | null;
  patients: Patient[];
  medicines: Medicine[];
  reminders: Reminder[];
  doseLogs: DoseLog[];
  wellnessLogs: WellnessLog[];
  scheduleAuditLogs: ScheduleAuditLog[];
  serverTime: string;
}

export const syncApi = {
  getSnapshot: () => request<SyncSnapshotResponse>("/sync/snapshot", { timeoutMs: 30000 }),
};

export const medicinesApi = {
  create: (data: Record<string, unknown>) =>
    request<Medicine>("/medicines", { method: "POST", body: JSON.stringify(data) }),
  update: (id: string, data: Record<string, unknown>) =>
    request<Medicine>(`/medicines/${encodeURIComponent(id)}`, { method: "PATCH", body: JSON.stringify(data) }),
  delete: (id: string) =>
    request<void>(`/medicines/${encodeURIComponent(id)}`, { method: "DELETE" }),
};

export const remindersApi = {
  create: (data: Record<string, unknown>) =>
    request<Reminder>("/reminders", { method: "POST", body: JSON.stringify(data) }),
  update: (id: string, data: Record<string, unknown>) =>
    request<Reminder>(`/reminders/${encodeURIComponent(id)}`, { method: "PATCH", body: JSON.stringify(data) }),
  delete: (id: string) =>
    request<void>(`/reminders/${encodeURIComponent(id)}`, { method: "DELETE" }),
};

export const patientsApi = {
  create: (data: Record<string, unknown>) =>
    request<Patient>("/patients", { method: "POST", body: JSON.stringify(data) }),
  update: (id: string, data: Record<string, unknown>) =>
    request<Patient>(`/patients/${encodeURIComponent(id)}`, { method: "PATCH", body: JSON.stringify(data) }),
  delete: (id: string) =>
    request<void>(`/patients/${encodeURIComponent(id)}`, { method: "DELETE" }),
};

export const wellnessApi = {
  create: (data: Record<string, unknown>) =>
    request<WellnessLog>("/wellness", { method: "POST", body: JSON.stringify(data) }),
  delete: (id: string) =>
    request<void>(`/wellness/${encodeURIComponent(id)}`, { method: "DELETE" }),
};

export const usersApi = {
  upsert: (data: Record<string, unknown>) =>
    request<UserProfile>("/users", { method: "POST", body: JSON.stringify(data) }),
  deleteAccount: (uid: string) =>
    request<{ deleted: boolean; uid: string }>(`/users/${encodeURIComponent(uid)}`, {
      method: "DELETE",
    }),
};

export const caregiversApi = {
  createInvite: (data: { patientName?: string }) =>
    request<any>("/caregivers/invites", {
      method: "POST",
      body: JSON.stringify(data),
    }),
  claimInvite: (data: {
    code: string;
    caregiverName?: string;
    caregiverEmail?: string | null;
    relationship?: string;
  }) =>
    request<any>("/caregivers/claim", {
      method: "POST",
      body: JSON.stringify(data),
    }),
  getLinks: () => request<{ myCaregivers: any[]; monitoring: any[] }>("/caregivers/links"),
  revokeLink: (linkId: string) =>
    request<{ deleted: boolean; id: string }>(
      `/caregivers/links/${encodeURIComponent(linkId)}`,
      { method: "DELETE" }
    ),
};

export interface DdiCheckResponse {
  interactions: Array<{
    drug1: string;
    drug2: string;
    severity: "high" | "moderate" | "minor" | "warning";
    description: string;
    source?: string;
    clinicalDetails?: {
      title?: string;
      actionAdvice?: string;
      spacingHours?: number | null;
    };
  }>;
  duplicateTherapies: unknown[];
  totalHigh: number;
  totalModerate: number;
  source: string;
}

export const fdaApi = {
  checkDdi: (medications: Array<{ name: string; genericName?: string }>) =>
    request<DdiCheckResponse>("/fda/ddi-check", {
      method: "POST",
      body: JSON.stringify({ medications }),
      timeoutMs: 12000,
    }),
};

