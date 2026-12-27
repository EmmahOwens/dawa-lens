import { describe, it, expect, beforeEach, vi } from "vitest";

const memoryStore = new Map<string, unknown>();

vi.mock("@/lib/storage", () => ({
  storage: {
    getItem: vi.fn(async <T,>(key: string, fallback: T): Promise<T> => {
      return memoryStore.has(key) ? (memoryStore.get(key) as T) : fallback;
    }),
    setItem: vi.fn(async (key: string, value: unknown): Promise<void> => {
      memoryStore.set(key, structuredClone(value));
    }),
    removeItem: vi.fn(async (key: string): Promise<void> => {
      memoryStore.delete(key);
    }),
  },
}));

import { localPersistence, setActiveUserScope } from "../localPersistence";
import { enqueueOp, getPendingOps } from "../offlineQueue";

describe("Phase 1 Web persistence & offline queue fixes", () => {
  beforeEach(() => {
    memoryStore.clear();
    localStorage.clear();
    setActiveUserScope("user-123");
  });

  it("persists medicines.update and reminders.update under active user partition", async () => {
    const med = await localPersistence.medicines.create({
      name: "Amoxicillin",
      dose: "500mg",
      currentQuantity: 10,
      totalQuantity: 10,
    } as never);

    await localPersistence.medicines.update(med.id, { currentQuantity: 7 });
    const allMeds = await localPersistence.medicines.getAll();
    expect(allMeds).toHaveLength(1);
    expect(allMeds[0].currentQuantity).toBe(7);

    const rem = await localPersistence.reminders.create({
      medicineName: "Amoxicillin",
      dose: "500mg",
      time: "08:00",
      repeat: "daily",
      enabled: true,
    } as never);

    await localPersistence.reminders.update(rem.id, { time: "09:30", enabled: false });
    const allRems = await localPersistence.reminders.getAll();
    expect(allRems).toHaveLength(1);
    expect(allRems[0].time).toBe("09:30");
    expect(allRems[0].enabled).toBe(false);
  });

  it("deep-merges consecutive partial update ops in offlineQueue", () => {
    enqueueOp({
      type: "update-reminder",
      collection: "reminders",
      docId: "rem-1",
      userId: "user-123",
      data: { time: "08:30" },
    });
    enqueueOp({
      type: "update-reminder",
      collection: "reminders",
      docId: "rem-1",
      userId: "user-123",
      data: { notes: "Take after food" },
    });

    const ops = getPendingOps();
    expect(ops).toHaveLength(1);
    expect(ops[0].data).toEqual({
      time: "08:30",
      notes: "Take after food",
    });
  });
});
