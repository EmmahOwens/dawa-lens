import { describe, it, expect, vi, beforeEach } from "vitest";
import { renderHook } from "@testing-library/react";

// Mock idb-keyval with in-memory map for storage testing
const idbStore = new Map<string, any>();
vi.mock("idb-keyval", () => ({
  get: vi.fn(async (key: string) => idbStore.get(key)),
  set: vi.fn(async (key: string, val: any) => {
    idbStore.set(key, val);
  }),
  del: vi.fn(async (key: string) => {
    idbStore.delete(key);
  }),
  clear: vi.fn(async () => {
    idbStore.clear();
  }),
}));

// Now import modules under test
import { localPersistence } from "@/services/localPersistence";
import { NativeService } from "@/services/nativeService";
import { useNetworkStatus } from "@/hooks/useNetworkStatus";

describe("Offline & Online Resilience Tests", () => {
  beforeEach(() => {
    idbStore.clear();
    localStorage.clear();
    vi.clearAllMocks();
  });

  describe("localPersistence resilience", () => {
    it("handles medicines operations without throwing", async () => {
      const med = await localPersistence.medicines.create({
        name: "Amoxicillin",
        dosage: "500mg",
      });
      expect(med).toBeDefined();
      expect(med.name).toBe("Amoxicillin");

      const all = await localPersistence.medicines.getAll();
      expect(all.length).toBeGreaterThan(0);
      expect(all.find((m) => m.id === med.id)).toBeDefined();

      await localPersistence.medicines.update(med.id, { dosage: "1000mg" });
      const updated = await localPersistence.medicines.getAll();
      expect(updated.find((m) => m.id === med.id)?.dosage).toBe("1000mg");

      await localPersistence.medicines.remove(med.id);
      const afterDelete = await localPersistence.medicines.getAll();
      expect(afterDelete.find((m) => m.id === med.id)).toBeUndefined();
    });

    it("handles reminders operations safely", async () => {
      const rem = await localPersistence.reminders.create({
        medicineName: "Paracetamol",
        dose: "500mg",
        time: "08:00",
        repeatSchedule: "daily",
        enabled: true,
      });
      expect(rem.id).toBeDefined();

      const all = await localPersistence.reminders.getAll();
      expect(all.length).toBeGreaterThan(0);

      await localPersistence.reminders.update(rem.id, { time: "09:00" });
      const afterUpdate = await localPersistence.reminders.getAll();
      expect(afterUpdate.find((r) => r.id === rem.id)?.time).toBe("09:00");

      await localPersistence.reminders.remove(rem.id);
      const afterDelete = await localPersistence.reminders.getAll();
      expect(afterDelete.find((r) => r.id === rem.id)).toBeUndefined();
    });

    it("handles doseLogs operations safely", async () => {
      const log = await localPersistence.doseLogs.create({
        reminderId: "rem_1",
        medicineName: "Ibuprofen",
        dose: "400mg",
        scheduledTime: "12:00",
        action: "taken",
        isSnoozed: false,
      });
      expect(log.id).toBeDefined();

      const all = await localPersistence.doseLogs.getAll();
      expect(all.length).toBeGreaterThan(0);

      await localPersistence.doseLogs.update(log.id, { isSnoozed: true });
      const afterUpdate = await localPersistence.doseLogs.getAll();
      expect(afterUpdate.find((l) => l.id === log.id)?.isSnoozed).toBe(true);

      await localPersistence.doseLogs.remove(log.id);
      const afterDelete = await localPersistence.doseLogs.getAll();
      expect(afterDelete.find((l) => l.id === log.id)).toBeUndefined();
    });

    it("handles patients and wellnessLogs operations safely", async () => {
      const patient = await localPersistence.patients.create({
        name: "Jane Doe",
        age: 30,
        gender: "female",
      });
      expect(patient.id).toBeDefined();

      const patients = await localPersistence.patients.getAll();
      expect(patients.length).toBeGreaterThan(0);

      await localPersistence.patients.remove(patient.id);

      const wellness = await localPersistence.wellnessLogs.create({
        type: "symptom",
        data: { mood: "happy" },
      });
      expect(wellness.id).toBeDefined();

      const allWellness = await localPersistence.wellnessLogs.getAll();
      expect(allWellness.length).toBeGreaterThan(0);

      await localPersistence.wellnessLogs.remove(wellness.id);
    });
  });

  describe("NativeService web fallbacks", () => {
    it("safely runs haptics methods without throwing", async () => {
      await expect(NativeService.haptics.tap()).resolves.toBeUndefined();
      await expect(NativeService.haptics.impact()).resolves.toBeUndefined();
      await expect(NativeService.haptics.heavy()).resolves.toBeUndefined();
      await expect(NativeService.haptics.success()).resolves.toBeUndefined();
      await expect(NativeService.haptics.warn()).resolves.toBeUndefined();
      await expect(NativeService.haptics.error()).resolves.toBeUndefined();
      await expect(NativeService.haptics.selection()).resolves.toBeUndefined();
      await expect(NativeService.haptics.vibrate()).resolves.toBeUndefined();
    });

    it("stores and retrieves preferences via localStorage", async () => {
      await NativeService.preferences.set("test_key", { user: "alpha" });
      const val = await NativeService.preferences.get("test_key");
      expect(val).toEqual({ user: "alpha" });

      await NativeService.preferences.remove("test_key");
      const emptyVal = await NativeService.preferences.get("test_key");
      expect(emptyVal).toBeNull();
    });

    it("returns web defaults for device helpers", async () => {
      const info = await NativeService.device.getInfo();
      expect(info.platform).toBe("web");

      const battery = await NativeService.device.getBatteryInfo();
      expect(battery).toBeDefined();

      const lang = await NativeService.device.getLanguageCode();
      expect(lang.value).toBeTruthy();
    });
  });

  describe("useNetworkStatus Hook Cleanup & Error Resilience", () => {
    it("tracks online status and unmounts cleanly", async () => {
      const { unmount, result } = renderHook(() => useNetworkStatus());
      expect(typeof result.current.isOnline).toBe("boolean");
      unmount();
    });
  });
});
