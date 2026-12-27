import { db } from '../db.js';
import AppError from '../utils/AppError.js';
import { sendPushNotification } from './notificationService.js';
import * as autonomousService from './autonomousService.js';
import { notifyLinkedCaregiversOnMissedDose } from './caregiverService.js';
import { assertPatientOwnership } from '../utils/assertPatientOwnership.js';
import {
  parseReminderTimes,
  findSlotIndexForTime,
  calculateDynamicSchedule,
} from '../utils/dynamicSchedule.js';

const doseLogsCol = db.collection('doseLogs');

/**
 * Fetch dose logs for a user, optionally scoped to a specific patient.
 * When patientId is explicitly 'null' (string) or absent, return owner logs only.
 * When patientId is a non-empty string, return that patient's logs.
 * Limit is configurable; defaults to 300 to cover 90-day history for stats.
 */
export const getDoseLogs = async (userId, patientId, limit = 300) => {
  let query = doseLogsCol.where('userId', '==', userId);

  if (patientId && patientId !== 'null') {
    // Family member / client scope
    query = query.where('patientId', '==', patientId);
  } else {
    // Owner scope — patientId is null or missing
    // Firestore doesn't allow querying for null with ==, so we use two queries
    // and merge client-side. However, we keep it simple: if no patientId is
    // requested, return ALL logs for the user (client filters by reminder).
    // This allows AppContext to load all data once.
  }

  const snapshot = await query.get();

  const logs = [];
  snapshot.forEach(doc => {
    logs.push({ id: doc.id, _id: doc.id, ...doc.data() });
  });

  logs.sort((a, b) => {
    const msA = (a.actionTime || a.createdAt) ? new Date(a.actionTime || a.createdAt).getTime() || 0 : 0;
    const msB = (b.actionTime || b.createdAt) ? new Date(b.actionTime || b.createdAt).getTime() || 0 : 0;
    return msB - msA;
  });

  return logs.slice(0, limit);
};

/**
 * Create a new dose log entry with ACID transaction for atomic inventory decrements and dynamic schedules.
 */
export const createDoseLog = async (data) => {
  const cleanData = { ...data };
  if (!cleanData.actionTime) {
    cleanData.actionTime = new Date().toISOString();
  }

  // Normalize patientId
  if (
    cleanData.patientId === '' ||
    cleanData.patientId === 'null' ||
    cleanData.patientId === 'undefined' ||
    cleanData.patientId === 'host'
  ) {
    cleanData.patientId = null;
  }
  await assertPatientOwnership(cleanData.userId, cleanData.patientId);

  // Check idempotency to prevent double logging or duplicate stock decrements
  if (cleanData.idempotencyKey) {
    const existingSnap = await doseLogsCol
      .where('userId', '==', cleanData.userId)
      .where('idempotencyKey', '==', cleanData.idempotencyKey)
      .limit(1)
      .get();
    if (!existingSnap.empty) {
      const existingDoc = existingSnap.docs[0];
      return { id: existingDoc.id, _id: existingDoc.id, ...existingDoc.data(), isDuplicate: true };
    }
  }

  const clientId = [cleanData.id, cleanData.idempotencyKey].find(
    (v) => typeof v === 'string' && v.trim() && !v.includes('/')
  );
  const logRef = clientId ? doseLogsCol.doc(clientId) : doseLogsCol.doc();
  const logId = logRef.id;

  if (clientId) {
    const existingById = await logRef.get();
    if (existingById.exists) {
      const existingData = existingById.data();
      if (existingData?.userId && existingData.userId !== cleanData.userId) {
        throw new AppError('Permission denied: Target dose log is owned by another user', 403);
      }
      return { id: existingById.id, _id: existingById.id, ...existingData, isDuplicate: true };
    }
  }

  let lowStockNotification = null;
  let adjustedScheduleData = null;
  let updatedMedicineQuantity = null;
  let shiftedScheduledTime = cleanData.scheduledTime;

  const log = { id: logId, _id: logId, ...cleanData };

  // Execute critical state mutations inside an atomic transaction
  await db.runTransaction(async (t) => {
    // Firestore requires all reads before writes inside a transaction.
    let medRef = null;
    let medDoc = null;
    if (cleanData.action === 'taken' && cleanData.medicineId) {
      medRef = db.collection('medicines').doc(cleanData.medicineId);
      medDoc = await t.get(medRef);
    }

    let remRef = null;
    let remDoc = null;
    if (cleanData.action === 'taken' && cleanData.reminderId) {
      remRef = db.collection('reminders').doc(cleanData.reminderId);
      remDoc = await t.get(remRef);
    }

    // 1. Atomic Inventory Decrement (do NOT overwrite totalQuantity!)
    if (medRef && medDoc?.exists) {
      const medData = medDoc.data();
      if (medData?.userId && medData.userId !== cleanData.userId) {
        throw new AppError('Permission denied: Referenced medicine is owned by another user', 403);
      }
      const currentStock = medData?.currentQuantity !== undefined
        ? medData.currentQuantity
        : (medData?.totalQuantity !== undefined ? medData.totalQuantity : null);

      if (currentStock !== null) {
        const dosagePerDose = medData.dosagePerDose || 1;
        const newQuantity = Math.max(0, currentStock - dosagePerDose);
        const updatedAt = new Date().toISOString();

        t.update(medRef, {
          currentQuantity: newQuantity,
          updatedAt,
        });

        updatedMedicineQuantity = newQuantity;

        const threshold = (medData.frequencyPerDay || 1) * 7 || 5;
        if (newQuantity <= threshold) {
          lowStockNotification = {
            userId: cleanData.userId,
            medicineName: medData.name,
            medicineId: cleanData.medicineId,
            newQuantity,
          };
        }
      }
    }

    // 2. Atomic Dynamic Schedule Adjustment
    if (remRef && remDoc?.exists) {
      const reminder = remDoc.data();
      if (reminder?.userId && reminder.userId !== cleanData.userId) {
        throw new AppError('Permission denied: Referenced reminder is owned by another user', 403);
      }
      if (reminder && reminder.repeatSchedule !== 'once' && reminder.time) {
        const scheduledDate = cleanData.scheduledTime ? new Date(cleanData.scheduledTime) : new Date(cleanData.actionTime);
        const actualDate = new Date(cleanData.actionTime);
        const diffMinutes = Math.round((actualDate.getTime() - scheduledDate.getTime()) / (1000 * 60));

        if (Math.abs(diffMinutes) >= 1) {
          const times = parseReminderTimes(reminder.time);
          // Convert JS getTimezoneOffset() (negative east of UTC) or explicit utcOffsetMinutes (positive east of UTC)
          const utcOffsetMinutes = typeof cleanData.utcOffsetMinutes === 'number'
            ? cleanData.utcOffsetMinutes
            : (typeof cleanData.timezoneOffsetMinutes === 'number' ? -cleanData.timezoneOffsetMinutes : 180);
          const slotIndex = findSlotIndexForTime(times, scheduledDate, utcOffsetMinutes);

          if (slotIndex !== -1 && times.length > 0) {
            const { newTimeStr, hasChanges } = calculateDynamicSchedule(
              times,
              slotIndex,
              actualDate,
              utcOffsetMinutes,
              cleanData.localTime || null
            );

            if (hasChanges) {
              const originalTime = reminder.time;
              const updatedAt = new Date().toISOString();

              t.update(remRef, {
                time: newTimeStr,
                updatedAt,
              });

              const shiftedDate = new Date(actualDate);
              shiftedDate.setSeconds(0, 0);
              shiftedScheduledTime = shiftedDate.toISOString();

              // Write schedule audit log inside the same transaction
              const auditRef = db.collection('scheduleAuditLogs').doc();
              t.set(auditRef, {
                id: auditRef.id,
                reminderId: cleanData.reminderId,
                medicineName: reminder.medicineName || cleanData.medicineName || 'Unknown',
                originalTime,
                adjustedTime: newTimeStr,
                actionTime: cleanData.actionTime,
                triggerEvent: diffMinutes < 0 ? 'early-dose' : 'late-dose',
                timeOffsetMinutes: diffMinutes,
                userId: cleanData.userId,
                patientId: cleanData.patientId || reminder.patientId || null,
                createdAt: updatedAt,
              });

              adjustedScheduleData = {
                reminderId: cleanData.reminderId,
                originalTime,
                adjustedTime: newTimeStr,
                timeOffsetMinutes: diffMinutes,
              };
            }
          }
        }
      }
    }

    // 3. Write the dose log (with shifted scheduledTime if adjusted)
    const logPayload = {
      ...cleanData,
      id: logId,
      _id: logId,
      ...(shiftedScheduledTime ? { scheduledTime: shiftedScheduledTime } : {}),
    };
    t.set(logRef, logPayload);
  });

  if (shiftedScheduledTime) {
    log.scheduledTime = shiftedScheduledTime;
  }

  if (adjustedScheduleData) {
    log.adjustedSchedule = adjustedScheduleData;
  }

  if (updatedMedicineQuantity !== null) {
    log.newQuantity = updatedMedicineQuantity;
  }

  // Post-transaction asynchronous side effects (Notifications & Interventions)
  if (lowStockNotification) {
    sendPushNotification(lowStockNotification.userId, {
      title: 'Low Medication Stock',
      body: `You only have ${lowStockNotification.newQuantity} left of ${lowStockNotification.medicineName}. Remember to get a refill soon!`,
      data: { type: 'inventory', medicineId: lowStockNotification.medicineId }
    }).catch(err => console.warn('Low stock notification error:', err.message));
  }

  if (cleanData.action === 'skipped' || cleanData.action === 'missed') {
    autonomousService.interceptCriticalAdherence(cleanData.userId, cleanData.patientId, cleanData.medicineId, cleanData.action);
    notifyLinkedCaregiversOnMissedDose(
      cleanData.userId,
      cleanData.patientId,
      cleanData.medicineName,
      cleanData.dose,
      cleanData.action
    ).catch((err) => console.warn('Caregiver missed-dose notify error:', err.message));
  }

  return log;
};


/**
 * Delete a single dose log by ID.
 */
export const deleteDoseLog = async (id, requestingUserId) => {
  if (requestingUserId) {
    const docSnap = await doseLogsCol.doc(id).get();
    if (!docSnap.exists) {
      throw new AppError('Dose log not found', 404);
    }
    if (docSnap.data().userId !== requestingUserId) {
      throw new AppError('You do not have permission to delete this dose log', 403);
    }
  }

  await doseLogsCol.doc(id).delete();
  return true;
};

/**
 * Delete all dose logs belonging to a specific patient (used in cascade delete).
 * Uses batched deletes for atomicity (Firestore batch limit = 500).
 */
export const deleteDoseLogsByPatient = async (patientId, userId = null) => {
  let query = doseLogsCol.where('patientId', '==', patientId);
  if (userId) {
    query = query.where('userId', '==', userId);
  }
  const snapshot = await query.get();
  if (snapshot.empty) return;

  const batchSize = 400;
  let batch = db.batch();
  let count = 0;

  for (const doc of snapshot.docs) {
    batch.delete(doc.ref);
    count++;
    if (count % batchSize === 0) {
      await batch.commit();
      batch = db.batch();
    }
  }

  if (count % batchSize !== 0) {
    await batch.commit();
  }
};
