/**
 * offlineQueue — Persistent write-queue for Firestore reminder operations.
 *
 * When the device is offline, reminder CRUD operations are stored here instead
 * of being dropped. On reconnect, `flushQueue()` replays them in order against
 * Firestore so no data is ever lost.
 *
 * Storage: localStorage (survives app restarts; tiny payloads).
 * All operations are idempotent — replaying a queued op that already succeeded
 * on a previous flush attempt is safe (Firestore upsert / delete-if-exists).
 */

import {
  Firestore,
  doc,
  getDoc,
  addDoc,
  updateDoc,
  deleteDoc,
  collection,
  setDoc,
} from "firebase/firestore";
import {
  doseLogsApi,
  medicinesApi,
  remindersApi,
  patientsApi,
  wellnessApi,
  usersApi,
} from "./api";

// ─── Queue entry shape ───────────────────────────────────────────────────────

export type OfflineOpType =
  | "add-reminder"
  | "update-reminder"
  | "delete-reminder"
  | "add-dose-log"
  | "update-dose-log"
  | "delete-dose-log"
  | "add-medicine"
  | "update-medicine"
  | "delete-medicine"
  | "add-patient"
  | "update-patient"
  | "delete-patient"
  | "add-wellness-log"
  | "delete-wellness-log"
  | "add-schedule-audit"
  | "update-profile";

export interface OfflineOp {
  /** A stable client-side ID so we don't replay the same op twice. */
  opId: string;
  type: OfflineOpType;
  /** Firestore collection name */
  collection: string;
  /** Firestore document ID. For 'add-*' ops this is the locally generated ID. */
  docId: string;
  /** Full data payload for add/update ops. Undefined for delete ops. */
  data?: Record<string, unknown>;
  /** ISO timestamp when the op was enqueued. */
  enqueuedAt: string;
  /** userId — required to scope the Firestore write correctly. */
  userId: string;
}

const QUEUE_KEY = "dawa_offline_queue";

// ─── Helpers ─────────────────────────────────────────────────────────────────

function loadQueue(): OfflineOp[] {
  try {
    const raw = localStorage.getItem(QUEUE_KEY);
    return raw ? (JSON.parse(raw) as OfflineOp[]) : [];
  } catch {
    return [];
  }
}

function saveQueue(queue: OfflineOp[]): void {
  try {
    localStorage.setItem(QUEUE_KEY, JSON.stringify(queue));
  } catch (e) {
    console.warn("[offlineQueue] Failed to persist queue:", e);
  }
}

function generateOpId(): string {
  return `op-${Date.now()}-${Math.random().toString(36).substring(2, 9)}`;
}

// ─── Public API ───────────────────────────────────────────────────────────────

/**
 * Add an operation to the offline queue.
 * Called whenever a reminder write fails because the device is offline.
 */
export function enqueueOp(
  op: Omit<OfflineOp, "opId" | "enqueuedAt">
): OfflineOp {
  const queue = loadQueue();
  const newOp: OfflineOp = {
    ...op,
    opId: generateOpId(),
    enqueuedAt: new Date().toISOString(),
  };

  let filtered = queue;
  if (op.type.startsWith("delete-")) {
    // If we're deleting a doc, check if it was only added offline and never synced to cloud
    const hadAddOp = queue.some(
      (existing) => existing.docId === op.docId && existing.type.startsWith("add-")
    );
    // Remove all previous ops (add/update/delete) for this docId
    filtered = queue.filter(
      (existing) => !(existing.docId === op.docId && existing.collection === op.collection)
    );
    if (hadAddOp) {
      // It was created offline and deleted offline before ever syncing to cloud:
      // Nothing needs to be sent to Firestore!
      saveQueue(filtered);
      console.log(
        `[offlineQueue] Cancelled un-synced offline creation for ${op.collection}/${op.docId}. Queue depth: ${filtered.length}`
      );
      return newOp;
    }
  } else if (op.type.startsWith("update-")) {
    // Deep-merge partial updates for the same docId/collection/userId so earlier offline field edits aren't lost
    const existingIdx = filtered.findIndex(
      (existing) =>
        existing.docId === op.docId &&
        existing.collection === op.collection &&
        existing.type === op.type &&
        existing.userId === op.userId
    );
    if (existingIdx !== -1) {
      const prev = filtered[existingIdx];
      newOp.data = { ...(prev.data || {}), ...(op.data || {}) };
      filtered.splice(existingIdx, 1);
    }
  }

  filtered.push(newOp);
  saveQueue(filtered);
  console.log(
    `[offlineQueue] Enqueued ${op.type} for ${op.collection}/${op.docId}. Queue depth: ${filtered.length}`
  );
  return newOp;
}

/**
 * Returns the current number of pending operations.
 */
export function getPendingCount(): number {
  return loadQueue().length;
}

/**
 * Returns all pending operations (read-only snapshot).
 */
export function getPendingOps(): OfflineOp[] {
  return loadQueue();
}

/**
 * Replay all queued operations against Firestore in order.
 * Successful ops are removed from the queue individually so that a partial
 * failure doesn't lose already-flushed ops.
 *
 * Called automatically when the network comes back online.
 */
const COLLECTION_PRIORITY: Record<string, number> = {
  users: 0,
  patients: 1,
  medicines: 2,
  reminders: 3,
  doseLogs: 4,
  wellnessLogs: 5,
  scheduleAuditLogs: 6,
};

export async function flushQueue(db: Firestore): Promise<number> {
  const queue = loadQueue().sort((a, b) => {
    const pA = COLLECTION_PRIORITY[a.collection] ?? 99;
    const pB = COLLECTION_PRIORITY[b.collection] ?? 99;
    if (pA !== pB) return pA - pB;
    return new Date(a.enqueuedAt).getTime() - new Date(b.enqueuedAt).getTime();
  });
  if (queue.length === 0) return 0;

  console.log(`[offlineQueue] Flushing ${queue.length} pending ops…`);
  let flushed = 0;
  const failed: OfflineOp[] = [];

  for (const op of queue) {
    try {
      await replayOp(db, op);
      flushed++;
    } catch (err) {
      console.warn(
        `[offlineQueue] Failed to flush op ${op.opId} (${op.type}):`,
        err
      );
      failed.push(op);
    }
  }

  // Persist only the ops that failed — successful ones are done
  saveQueue(failed);

  console.log(
    `[offlineQueue] Flush complete. ${flushed} synced, ${failed.length} still pending.`
  );
  return flushed;
}

/**
 * Clear the entire queue (used on logout).
 */
export function clearQueue(): void {
  localStorage.removeItem(QUEUE_KEY);
}

// ─── Internal replay logic ────────────────────────────────────────────────────

async function tryBackendFallbackWrite(op: OfflineOp): Promise<boolean> {
  if (!op.data) return false;
  try {
    switch (op.collection) {
      case "medicines":
        if (op.type.startsWith("add-")) {
          await medicinesApi.create({ ...op.data, id: op.docId, userId: op.userId });
        } else {
          await medicinesApi.update(op.docId, op.data);
        }
        return true;
      case "reminders":
        if (op.type.startsWith("add-")) {
          await remindersApi.create({ ...op.data, id: op.docId, userId: op.userId });
        } else {
          await remindersApi.update(op.docId, op.data);
        }
        return true;
      case "patients":
        if (op.type.startsWith("add-")) {
          await patientsApi.create({ ...op.data, id: op.docId, managedBy: op.userId });
        } else {
          await patientsApi.update(op.docId, op.data);
        }
        return true;
      case "wellnessLogs":
        await wellnessApi.create({ ...op.data, id: op.docId, userId: op.userId });
        return true;
      case "users":
        await usersApi.upsert({ ...op.data, uid: op.userId });
        return true;
      default:
        return false;
    }
  } catch (apiErr) {
    console.warn(`[offlineQueue] Backend fallback failed for ${op.collection}/${op.docId}:`, apiErr);
    return false;
  }
}

async function tryBackendFallbackDelete(op: OfflineOp): Promise<boolean> {
  try {
    switch (op.collection) {
      case "medicines":
        await medicinesApi.delete(op.docId);
        return true;
      case "reminders":
        await remindersApi.delete(op.docId);
        return true;
      case "patients":
        await patientsApi.delete(op.docId);
        return true;
      case "wellnessLogs":
        await wellnessApi.delete(op.docId);
        return true;
      case "doseLogs":
        await doseLogsApi.delete(op.docId);
        return true;
      default:
        return false;
    }
  } catch (apiErr) {
    console.warn(`[offlineQueue] Backend delete fallback failed for ${op.collection}/${op.docId}:`, apiErr);
    return false;
  }
}

async function replayOp(db: Firestore, op: OfflineOp): Promise<void> {
  const docRef = doc(db, op.collection, op.docId);

  switch (op.type) {
    case "add-dose-log": {
      if (!op.data) throw new Error("Missing data for add op");
      try {
        await doseLogsApi.create({
          id: op.docId,
          userId: op.userId,
          medicineName: (op.data.medicineName as string) || "Unknown",
          action: (op.data.action as any) || "taken",
          actionTime: op.data.actionTime as string,
          dose: op.data.dose as string,
          medicineId: op.data.medicineId as string,
          reminderId: op.data.reminderId as string,
          scheduledTime: op.data.scheduledTime as string,
          patientId: op.data.patientId as string,
          idempotencyKey: op.docId,
        });
      } catch (apiErr) {
        console.warn("[offlineQueue] doseLogsApi.create failed during replay, using fallback setDoc:", apiErr);
        await setDoc(docRef, op.data);
      }
      break;
    }

    case "add-reminder":
    case "add-medicine":
    case "add-patient":
    case "add-wellness-log":
    case "add-schedule-audit": {
      // Use setDoc with the locally generated ID so the entity stays stable
      // across offline → online transitions. addDoc would create a new ID.
      if (!op.data) throw new Error("Missing data for add op");
      try {
        await setDoc(docRef, op.data);
      } catch (err: any) {
        if (err?.code === "permission-denied" && (await tryBackendFallbackWrite(op))) {
          return;
        }
        throw err;
      }
      break;
    }

    case "update-reminder":
    case "update-dose-log":
    case "update-medicine":
    case "update-patient":
    case "update-profile": {
      if (!op.data) throw new Error("Missing data for update op");

      // Timestamp-aware conflict resolution: prevent stale offline update from clobbering newer cloud data
      try {
        const cloudSnap = await getDoc(docRef);
        if (cloudSnap.exists()) {
          const cloudData = cloudSnap.data();
          const cloudUpdatedAt = cloudData?.updatedAt ? new Date(cloudData.updatedAt).getTime() : 0;
          const offlineUpdatedAt = op.data?.updatedAt ? new Date(op.data.updatedAt as string).getTime() : new Date(op.enqueuedAt).getTime();

          if (cloudUpdatedAt > offlineUpdatedAt) {
            console.warn(
              `[offlineQueue] Conflict detected on ${op.collection}/${op.docId}. Cloud version is newer (${cloudData.updatedAt} > ${op.data.updatedAt || op.enqueuedAt}). Skipping stale offline overwrite.`
            );
            return; // Skip stale overwrite
          }
        }
      } catch (err) {
        console.warn(`[offlineQueue] Could not verify cloud timestamp for ${op.docId}, proceeding with merge:`, err);
      }

      try {
        await setDoc(docRef, op.data, { merge: true });
      } catch (err: any) {
        if (err?.code === "permission-denied" && (await tryBackendFallbackWrite(op))) {
          return;
        }
        throw err;
      }
      break;
    }

    case "delete-reminder":
    case "delete-medicine":
    case "delete-dose-log":
    case "delete-patient":
    case "delete-wellness-log": {
      try {
        if (op.type === "delete-dose-log") {
          try {
            await doseLogsApi.delete(op.docId);
          } catch {
            await deleteDoc(docRef);
          }
        } else {
          await deleteDoc(docRef);
        }
      } catch (e: any) {
        // NOT_FOUND is fine — doc may have been deleted on another device
        if (e?.code === "not-found") return;
        if (e?.code === "permission-denied" && (await tryBackendFallbackDelete(op))) {
          return;
        }
        throw e;
      }
      break;
    }

    default:
      console.warn("[offlineQueue] Unknown op type:", (op as any).type);
  }
}

