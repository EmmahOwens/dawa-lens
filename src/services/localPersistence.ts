import { storage } from "../lib/storage";
import type { Medicine, Reminder, DoseLog, Patient, WellnessLog, ScheduleAuditLog } from "../contexts/AppContext";

const LOCAL_MEDS_KEY = "dawa_local_medicines";
const LOCAL_REMS_KEY = "dawa_local_reminders";
const LOCAL_LOGS_KEY = "dawa_local_doselogs";
const LOCAL_PATIENTS_KEY = "dawa_local_patients";
const LOCAL_WELLNESS_KEY = "dawa_local_wellness";
const LOCAL_AUDIT_KEY = "dawa_local_schedule_audit";

let activeUserId: string | null = null;

export function setActiveUserScope(userId: string | null): void {
  activeUserId = userId;
}

function getPartitionKey(baseKey: string): string {
  return activeUserId ? `${baseKey}_${activeUserId}` : baseKey;
}

export async function initLocalPersistence(): Promise<void> {
  // Web persistence uses IndexedDB / localStorage directly via `@/lib/storage`.
}

export const localPersistence = {
  medicines: {
    getAll: async (): Promise<Medicine[]> => {
      const partKey = getPartitionKey(LOCAL_MEDS_KEY);
      const partitioned = await storage.getItem<Medicine[]>(partKey, []);
      if (partitioned && partitioned.length > 0) return partitioned;
      if (partKey !== LOCAL_MEDS_KEY) {
        return storage.getItem<Medicine[]>(LOCAL_MEDS_KEY, []);
      }
      return [];
    },
    create: async (
      data: Omit<Medicine, "id" | "addedAt"> & { id?: string; addedAt?: string }
    ): Promise<Medicine> => {
      const id =
        data.id ||
        `local-${Date.now()}-${Math.random().toString(36).substring(2, 11)}`;
      const addedAt = data.addedAt || new Date().toISOString();
      const key = getPartitionKey(LOCAL_MEDS_KEY);
      const all = await storage.getItem<Medicine[]>(key, []);
      const newItem: Medicine = { ...data, id, addedAt };
      all.push(newItem);
      await storage.setItem(key, all);
      return newItem;
    },
    update: async (id: string, updates: Partial<Medicine>): Promise<void> => {
      const key = getPartitionKey(LOCAL_MEDS_KEY);
      let all = await storage.getItem<Medicine[]>(key, []);
      let idx = all.findIndex((m) => m.id === id);
      if (idx === -1 && key !== LOCAL_MEDS_KEY) {
        // One-time read-through migration from legacy unpartitioned key
        const legacy = await storage.getItem<Medicine[]>(LOCAL_MEDS_KEY, []);
        const legacyIdx = legacy.findIndex((m) => m.id === id);
        if (legacyIdx !== -1) {
          all = legacy;
          idx = legacyIdx;
        }
      }
      if (idx !== -1) {
        all[idx] = { ...all[idx], ...updates, updatedAt: new Date().toISOString() };
        await storage.setItem(key, all);
      }
    },
    remove: async (id: string): Promise<void> => {
      const partKey = getPartitionKey(LOCAL_MEDS_KEY);
      const allPart = await storage.getItem<Medicine[]>(partKey, []);
      await storage.setItem(partKey, allPart.filter((m) => m.id !== id));
      if (partKey !== LOCAL_MEDS_KEY) {
        const allUnpart = await storage.getItem<Medicine[]>(LOCAL_MEDS_KEY, []);
        await storage.setItem(LOCAL_MEDS_KEY, allUnpart.filter((m) => m.id !== id));
      }
    },
    replaceAll: async (items: Medicine[]): Promise<void> => {
      await storage.setItem(getPartitionKey(LOCAL_MEDS_KEY), items);
    },
  },

  reminders: {
    getAll: async (): Promise<Reminder[]> => {
      const partKey = getPartitionKey(LOCAL_REMS_KEY);
      const partitioned = await storage.getItem<Reminder[]>(partKey, []);
      if (partitioned && partitioned.length > 0) return partitioned;
      if (partKey !== LOCAL_REMS_KEY) {
        return storage.getItem<Reminder[]>(LOCAL_REMS_KEY, []);
      }
      return [];
    },
    create: async (
      data: Omit<Reminder, "id" | "createdAt"> & { id?: string; createdAt?: string }
    ): Promise<Reminder> => {
      const id = data.id || `lrem-${Date.now()}`;
      const createdAt = data.createdAt || new Date().toISOString();
      const key = getPartitionKey(LOCAL_REMS_KEY);
      const all = await storage.getItem<Reminder[]>(key, []);
      const newItem: Reminder = { ...data, id, createdAt };
      all.push(newItem);
      await storage.setItem(key, all);
      return newItem;
    },
    update: async (id: string, updates: Partial<Reminder>): Promise<void> => {
      const key = getPartitionKey(LOCAL_REMS_KEY);
      let all = await storage.getItem<Reminder[]>(key, []);
      let idx = all.findIndex((r) => r.id === id);
      if (idx === -1 && key !== LOCAL_REMS_KEY) {
        const legacy = await storage.getItem<Reminder[]>(LOCAL_REMS_KEY, []);
        const legacyIdx = legacy.findIndex((r) => r.id === id);
        if (legacyIdx !== -1) {
          all = legacy;
          idx = legacyIdx;
        }
      }
      if (idx !== -1) {
        all[idx] = { ...all[idx], ...updates };
        await storage.setItem(key, all);
      }
    },
    remove: async (id: string): Promise<void> => {
      const partKey = getPartitionKey(LOCAL_REMS_KEY);
      const allPart = await storage.getItem<Reminder[]>(partKey, []);
      await storage.setItem(partKey, allPart.filter((r) => r.id !== id));
      if (partKey !== LOCAL_REMS_KEY) {
        const allUnpart = await storage.getItem<Reminder[]>(LOCAL_REMS_KEY, []);
        await storage.setItem(LOCAL_REMS_KEY, allUnpart.filter((r) => r.id !== id));
      }
    },
    replaceAll: async (items: Reminder[]): Promise<void> => {
      await storage.setItem(getPartitionKey(LOCAL_REMS_KEY), items);
    },
  },

  doseLogs: {
    getAll: async (): Promise<DoseLog[]> => {
      const partitioned = await storage.getItem<DoseLog[]>(getPartitionKey(LOCAL_LOGS_KEY), []);
      if (partitioned && partitioned.length > 0) return partitioned;
      return storage.getItem<DoseLog[]>(LOCAL_LOGS_KEY, []);
    },
    create: async (
      data: Omit<DoseLog, "id" | "actionTime"> & { id?: string; actionTime?: string }
    ): Promise<DoseLog> => {
      const id = data.id || `llog-${Date.now()}`;
      const actionTime = data.actionTime || new Date().toISOString();
      const key = getPartitionKey(LOCAL_LOGS_KEY);
      const all = await storage.getItem<DoseLog[]>(key, []);
      const newItem: DoseLog = { ...data, id, actionTime };
      all.push(newItem);
      await storage.setItem(key, all);
      return newItem;
    },
    update: async (id: string, updates: Partial<DoseLog>): Promise<void> => {
      const key = getPartitionKey(LOCAL_LOGS_KEY);
      const all = await storage.getItem<DoseLog[]>(key, []);
      const idx = all.findIndex((l) => l.id === id);
      if (idx !== -1) {
        all[idx] = { ...all[idx], ...updates };
        await storage.setItem(key, all);
      }
    },
    remove: async (id: string): Promise<void> => {
      const key = getPartitionKey(LOCAL_LOGS_KEY);
      const all = await storage.getItem<DoseLog[]>(key, []);
      await storage.setItem(key, all.filter((l) => l.id !== id));
      const legacy = await storage.getItem<DoseLog[]>(LOCAL_LOGS_KEY, []);
      if (legacy && legacy.length > 0) {
        await storage.setItem(LOCAL_LOGS_KEY, legacy.filter((l) => l.id !== id));
      }
    },
    replaceAll: async (items: DoseLog[]): Promise<void> => {
      await storage.setItem(getPartitionKey(LOCAL_LOGS_KEY), items);
    },
  },

  patients: {
    getAll: async (): Promise<Patient[]> => {
      const partitioned = await storage.getItem<Patient[]>(getPartitionKey(LOCAL_PATIENTS_KEY), []);
      if (partitioned && partitioned.length > 0) return partitioned;
      return storage.getItem<Patient[]>(LOCAL_PATIENTS_KEY, []);
    },
    create: async (
      data: Omit<Patient, "id" | "createdAt"> & { id?: string; createdAt?: string }
    ): Promise<Patient> => {
      const id = data.id || `lpat-${Date.now()}`;
      const createdAt = data.createdAt || new Date().toISOString();
      const key = getPartitionKey(LOCAL_PATIENTS_KEY);
      const all = await storage.getItem<Patient[]>(key, []);
      const newItem: Patient = { ...data, id, createdAt };
      all.push(newItem);
      await storage.setItem(key, all);
      return newItem;
    },
    update: async (id: string, updates: Partial<Patient>): Promise<void> => {
      const key = getPartitionKey(LOCAL_PATIENTS_KEY);
      const all = await storage.getItem<Patient[]>(key, []);
      const idx = all.findIndex((p) => p.id === id);
      if (idx !== -1) {
        all[idx] = { ...all[idx], ...updates };
        await storage.setItem(key, all);
      }
    },
    remove: async (id: string): Promise<void> => {
      const key = getPartitionKey(LOCAL_PATIENTS_KEY);
      const all = await storage.getItem<Patient[]>(key, []);
      await storage.setItem(key, all.filter((p) => p.id !== id));
    },
    replaceAll: async (items: Patient[]): Promise<void> => {
      await storage.setItem(getPartitionKey(LOCAL_PATIENTS_KEY), items);
    },
  },

  wellnessLogs: {
    getAll: async (): Promise<WellnessLog[]> => {
      const partitioned = await storage.getItem<WellnessLog[]>(getPartitionKey(LOCAL_WELLNESS_KEY), []);
      if (partitioned && partitioned.length > 0) return partitioned;
      return storage.getItem<WellnessLog[]>(LOCAL_WELLNESS_KEY, []);
    },
    create: async (data: Omit<WellnessLog, "id"> & { id?: string }): Promise<WellnessLog> => {
      const id = data.id || `lwell-${Date.now()}`;
      const key = getPartitionKey(LOCAL_WELLNESS_KEY);
      const all = await storage.getItem<WellnessLog[]>(key, []);
      const newItem: WellnessLog = { ...data, id };
      const filtered = all.filter((w) => w.id !== id);
      filtered.push(newItem);
      await storage.setItem(key, filtered);
      return newItem;
    },
    remove: async (id: string): Promise<void> => {
      const key = getPartitionKey(LOCAL_WELLNESS_KEY);
      const all = await storage.getItem<WellnessLog[]>(key, []);
      await storage.setItem(key, all.filter((w) => w.id !== id));
    },
    replaceAll: async (items: WellnessLog[]): Promise<void> => {
      await storage.setItem(getPartitionKey(LOCAL_WELLNESS_KEY), items);
    },
  },

  scheduleAuditLogs: {
    getAll: async (): Promise<ScheduleAuditLog[]> => {
      const partitioned = await storage.getItem<ScheduleAuditLog[]>(getPartitionKey(LOCAL_AUDIT_KEY), []);
      if (partitioned && partitioned.length > 0) return partitioned;
      return storage.getItem<ScheduleAuditLog[]>(LOCAL_AUDIT_KEY, []);
    },
    create: async (data: Omit<ScheduleAuditLog, "id"> & { id?: string }): Promise<ScheduleAuditLog> => {
      const id = data.id || `laudit-${Date.now()}`;
      const key = getPartitionKey(LOCAL_AUDIT_KEY);
      const all = await storage.getItem<ScheduleAuditLog[]>(key, []);
      const newItem: ScheduleAuditLog = { ...data, id };
      all.unshift(newItem);
      await storage.setItem(key, all.slice(0, 100));
      return newItem;
    },
    replaceAll: async (items: ScheduleAuditLog[]): Promise<void> => {
      await storage.setItem(getPartitionKey(LOCAL_AUDIT_KEY), items.slice(0, 100));
    },
  },
};

/**
 * Completely purges per-user or all cached data from local storage.
 * Executed on logout, account switch, or manual privacy wipe.
 */
export async function clearAllLocalPersistence(userId?: string): Promise<void> {
  const targetUser = userId || activeUserId;
  const keys = [
    LOCAL_MEDS_KEY,
    LOCAL_REMS_KEY,
    LOCAL_LOGS_KEY,
    LOCAL_PATIENTS_KEY,
    LOCAL_WELLNESS_KEY,
    LOCAL_AUDIT_KEY,
    "dawa_cloud_cache_reminders",
    "dawa_cloud_cache_doselogs",
    "dawa_cloud_cache_medicines",
    "dawa_cloud_cache_patients",
    "dawa_cloud_cache_wellness",
    "dawa_cloud_cache_schedule_audit",
    "dawa_cloud_cache_profile",
  ];
  for (const k of keys) {
    await storage.removeItem(k);
    if (targetUser) {
      await storage.removeItem(`${k}_${targetUser}`);
    }
  }
}
