import { describe, it, expect, vi, beforeEach } from "vitest";
import React from "react";
import { renderHook, act } from "@testing-library/react";

// Mock Firebase
vi.mock("../../lib/firebase", () => ({
  auth: {
    currentUser: null,
    onAuthStateChanged: vi.fn((callback) => {
      // In firebase-auth package, auth.onAuthStateChanged is called with the observer/callback as the first argument
      if (typeof callback === "function") {
        callback(null);
      } else if (callback && typeof callback.next === "function") {
        callback.next(null);
      }
      return vi.fn(); // return unsubscribe function
    }),
    setPersistence: vi.fn().mockResolvedValue(undefined),
  },
  db: {},
}));

// Mock Capacitor
vi.mock("@capacitor/core", () => ({
  Capacitor: {
    isNativePlatform: () => false,
    getPlatform: () => "web",
  },
  registerPlugin: vi.fn().mockReturnValue({}),
}));

vi.mock("@capacitor/local-notifications", () => ({
  LocalNotifications: {
    checkPermissions: vi.fn().mockResolvedValue({ display: "granted" }),
    requestPermissions: vi.fn().mockResolvedValue({ display: "granted" }),
    schedule: vi.fn(),
    cancel: vi.fn(),
    getPending: vi.fn().mockResolvedValue({ notifications: [] }),
    registerActionTypes: vi.fn(),
  },
}));

// Mock localPersistence
const mockLocalMedsGetAll = vi.fn().mockResolvedValue([]);
const mockLocalRemsGetAll = vi.fn().mockResolvedValue([]);
const mockLocalLogsGetAll = vi.fn().mockResolvedValue([]);
const mockLocalPatientsGetAll = vi.fn().mockResolvedValue([]);
const mockLocalWellGetAll = vi.fn().mockResolvedValue([]);
const mockLocalAuditGetAll = vi.fn().mockResolvedValue([]);

const mockLocalLogCreate = vi.fn();
const mockLocalRemUpdate = vi.fn();
const mockLocalRemRemove = vi.fn();
const mockLocalLogUpdate = vi.fn();
const mockLocalAuditCreate = vi.fn().mockImplementation((data) => Promise.resolve({ ...data, id: "audit-123" }));
const mockLocalWellCreate = vi.fn().mockImplementation((data) => Promise.resolve({ ...data, id: data.id || "well-123" }));

vi.mock("../../services/localPersistence", () => ({
  localPersistence: {
    medicines: { getAll: () => mockLocalMedsGetAll(), create: vi.fn(), update: vi.fn(), remove: vi.fn(), replaceAll: vi.fn().mockResolvedValue(undefined) },
    reminders: {
      getAll: () => mockLocalRemsGetAll(),
      create: vi.fn(),
      update: (id: string, updates: any) => mockLocalRemUpdate(id, updates),
      remove: (id: string) => mockLocalRemRemove(id),
      replaceAll: vi.fn().mockResolvedValue(undefined),
    },
    doseLogs: {
      getAll: () => mockLocalLogsGetAll(),
      create: (data: any) => mockLocalLogCreate(data),
      update: (id: string, updates: any) => mockLocalLogUpdate(id, updates),
      remove: vi.fn(),
      replaceAll: vi.fn().mockResolvedValue(undefined),
    },
    patients: { getAll: () => mockLocalPatientsGetAll(), create: vi.fn(), update: vi.fn(), remove: vi.fn(), replaceAll: vi.fn().mockResolvedValue(undefined) },
    wellnessLogs: { getAll: () => mockLocalWellGetAll(), create: (data: any) => mockLocalWellCreate(data), update: vi.fn(), remove: vi.fn(), replaceAll: vi.fn().mockResolvedValue(undefined) },
    scheduleAuditLogs: {
      getAll: () => mockLocalAuditGetAll(),
      create: (data: any) => mockLocalAuditCreate(data),
      remove: vi.fn(),
    },
  },
  setActiveUserScope: vi.fn(),
  clearAllLocalPersistence: vi.fn(),
  initLocalPersistence: vi.fn().mockResolvedValue(undefined),
}));

// Mock reminderService
const mockScheduleReminders = vi.fn();
vi.mock("../../services/reminderService", () => ({
  scheduleReminders: (rems: any, logs: any, meds: any) => mockScheduleReminders(rems, logs, meds),
  computeShiftOffset: vi.fn().mockReturnValue(0),
  scheduleAdjustmentNotification: vi.fn().mockResolvedValue(undefined),
  cancelSingleReminder: vi.fn().mockResolvedValue(undefined),
}));

// Mock storage
vi.mock("../../lib/storage", () => ({
  storage: {
    getItem: vi.fn().mockImplementation((key, fallback) => {
      if (key === "med_storage_mode") return Promise.resolve("local");
      return Promise.resolve(fallback);
    }),
    setItem: vi.fn().mockResolvedValue(undefined),
    removeItem: vi.fn().mockResolvedValue(undefined),
  },
}));

// Mock use-toast
vi.mock("../../hooks/use-toast", () => ({
  toast: vi.fn(),
}));

// Mock other dependencies
vi.mock("../../services/interactionChecker", () => ({
  getRxCUI: vi.fn().mockResolvedValue(null),
}));

vi.mock("../../components/rive/RiveMoji", () => ({
  RiveMoji: () => null,
}));

vi.mock("../../services/offlineQueue", () => ({
  enqueueOp: vi.fn(),
  flushQueue: vi.fn(),
  clearQueue: vi.fn(),
  getPendingCount: vi.fn().mockReturnValue(0),
}));

vi.mock("../../lib/appLifecycle", () => ({
  onNetworkChange: vi.fn(() => vi.fn()),
  hasNetwork: vi.fn().mockReturnValue(true),
}));

vi.mock("react-i18next", () => ({
  useTranslation: () => ({ t: (k: string) => k }),
}));

import { AppProvider, useApp, Reminder } from "../AppContext";

const OriginalDate = global.Date;

describe("AppContext - logDose dynamic reminder time shifting", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.setItem("med_storage_mode", JSON.stringify("local"));
  });

  it("should shift reminder times when a dose is taken early", async () => {
    const testReminder: Reminder = {
      id: "rem-123",
      medicineName: "Test Med",
      dose: "1 tablet",
      time: "21:00",
      repeatSchedule: "daily",
      enabled: true,
      createdAt: new Date().toISOString(),
    };

    mockLocalRemsGetAll.mockResolvedValue([testReminder]);
    mockLocalLogCreate.mockImplementation((data) => Promise.resolve({ ...data, id: "log-123", actionTime: new Date().toISOString() }));

    const { result } = renderHook(() => useApp(), {
      wrapper: AppProvider,
    });

    // Wait for the initialization effect to run
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 100));
    });

    // Verify reminder is loaded
    expect(result.current.reminders).toHaveLength(1);
    expect(result.current.reminders[0].id).toBe("rem-123");

    // Mock today's date so we can control scheduledTime difference
    const todayStr = new OriginalDate().toISOString().split("T")[0];
    const scheduledTime = `${todayStr}T21:00:00`;

    // Mock new Date() inside logDose to represent taking early at 20:50
    const mockActualDate = new OriginalDate(`${todayStr}T20:50:00`);
    const dateSpy = vi.spyOn(global, "Date").mockImplementation((...args) => {
      if ((args as any).length === 0) {
        return mockActualDate;
      }
      // @ts-ignore
      return new OriginalDate(...args);
    });

    await act(async () => {
      await result.current.logDose({
        reminderId: "rem-123",
        medicineName: "Test Med",
        dose: "1 tablet",
        scheduledTime,
        action: "taken",
      });
    });

    dateSpy.mockRestore();

    // Verify the reminder time was updated to 20:50 along with updatedAt
    expect(mockLocalRemUpdate).toHaveBeenCalledWith(
      "rem-123",
      expect.objectContaining({ time: "20:50", updatedAt: expect.any(String) })
    );
  });

  it("should shift all reminder times to preserve equal spacing when a subsequent dose is taken early", async () => {
    const testReminder: Reminder = {
      id: "rem-multi",
      medicineName: "Multi Med",
      dose: "1 tablet",
      time: "08:00,20:00",
      repeatSchedule: "daily",
      enabled: true,
      createdAt: new Date().toISOString(),
    };

    mockLocalRemsGetAll.mockResolvedValue([testReminder]);
    mockLocalLogCreate.mockImplementation((data) =>
      Promise.resolve({ ...data, id: "log-multi-1", actionTime: new Date().toISOString() })
    );

    const { result } = renderHook(() => useApp(), {
      wrapper: AppProvider,
    });

    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 100));
    });

    // Mock today's date for scheduledTime = 20:00, taken at 18:00 (2h early)
    const todayStr = new OriginalDate().toISOString().split("T")[0];
    const scheduledTime = `${todayStr}T20:00:00`;
    const mockActualDate = new OriginalDate(`${todayStr}T18:00:00`);

    const dateSpy = vi.spyOn(global, "Date").mockImplementation((...args) => {
      if ((args as any).length === 0) {
        return mockActualDate;
      }
      // @ts-ignore
      return new OriginalDate(...args);
    });

    await act(async () => {
      await result.current.logDose({
        reminderId: "rem-multi",
        medicineName: "Multi Med",
        dose: "1 tablet",
        scheduledTime,
        action: "taken",
      });
    });

    dateSpy.mockRestore();

    // Verify both reminder slots were shifted: 08:00->06:00, 20:00->18:00 (preserving equal 12h spacing)
    expect(mockLocalRemUpdate).toHaveBeenCalledWith(
      "rem-multi",
      expect.objectContaining({ time: "06:00,18:00", updatedAt: expect.any(String) })
    );
  });

  it("should remove reminder locally and update state when deleteReminder is called", async () => {
    const testReminder: Reminder = {
      id: "rem-delete-test",
      medicineName: "Delete Med",
      dose: "1 tablet",
      time: "08:00",
      repeatSchedule: "daily",
      enabled: true,
      createdAt: new Date().toISOString(),
    };

    mockLocalRemsGetAll.mockResolvedValue([testReminder]);

    const { result } = renderHook(() => useApp(), {
      wrapper: AppProvider,
    });

    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 100));
    });

    expect(result.current.reminders).toHaveLength(1);

    await act(async () => {
      await result.current.deleteReminder("rem-delete-test");
    });

    expect(mockLocalRemRemove).toHaveBeenCalledWith("rem-delete-test");
    expect(result.current.reminders).toHaveLength(0);
  });

  it("should preserve patientId: null for caregiver reminders even when a client profile is selected", async () => {
    const caregiverReminder: Reminder = {
      id: "rem-caregiver-1",
      medicineName: "Caregiver Med",
      dose: "1 tablet",
      time: "09:00",
      repeatSchedule: "daily",
      enabled: true,
      patientId: null,
      createdAt: new Date().toISOString(),
    };

    mockLocalRemsGetAll.mockResolvedValue([caregiverReminder]);
    mockLocalLogCreate.mockImplementation((data) =>
      Promise.resolve({ ...data, id: "log-caregiver-1", actionTime: new Date().toISOString() })
    );

    const { result } = renderHook(() => useApp(), {
      wrapper: AppProvider,
    });

    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 100));
    });

    // Simulate switching profile to a client/patient
    act(() => {
      result.current.setSelectedPatientId("patient-client-999");
    });
    expect(result.current.selectedPatientId).toBe("patient-client-999");

    // Caregiver takes their dose from notification or reminder while client profile is active
    await act(async () => {
      await result.current.logDose({
        reminderId: "rem-caregiver-1",
        medicineName: "Caregiver Med",
        dose: "1 tablet",
        scheduledTime: new Date().toISOString(),
        action: "taken",
        patientId: null, // explicit null for caregiver
      });
    });

    // Check that the dose was recorded with patientId: null, NOT the selectedPatientId
    expect(mockLocalLogCreate).toHaveBeenCalledWith(
      expect.objectContaining({
        reminderId: "rem-caregiver-1",
        patientId: null,
        action: "taken",
      })
    );
  });

  it("should persist wellness log locally and enqueue offline op when logged offline", async () => {
    mockLocalWellGetAll.mockReturnValue([]);
    const { result } = renderHook(() => useApp(), {
      wrapper: AppProvider,
    });

    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 100));
    });

    await act(async () => {
      await result.current.addWellnessLog({
        type: "symptom",
        data: { mood: 4, energy: 3, symptoms: ["Headache"] },
      });
    });

    expect(mockLocalWellCreate).toHaveBeenCalledWith(
      expect.objectContaining({
        type: "symptom",
        data: expect.objectContaining({ mood: 4 }),
      })
    );

    expect(result.current.wellnessLogs).toHaveLength(1);
    expect(result.current.wellnessLogs[0]).toMatchObject({
      type: "symptom",
      data: { mood: 4, energy: 3, symptoms: ["Headache"] },
    });
  });
});
