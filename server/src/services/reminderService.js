import { db } from '../db.js';
import AppError from '../utils/AppError.js';
import { assertPatientOwnership } from '../utils/assertPatientOwnership.js';

const remindersCol = db.collection('reminders');

/**
 * Fetch reminders for a user.
 * - If patientId is provided: return only that patient's reminders.
 * - If patientId is absent: return ALL reminders for the user (owner + family).
 *   The client filters to the active profile via patientId on each record.
 */
export const getAllReminders = async (userId, patientId) => {
  let query = remindersCol.where('userId', '==', userId);

  if (patientId && patientId !== 'null') {
    query = query.where('patientId', '==', patientId);
  }
  // When no patientId provided, return all (owner + family) so AppContext
  // can load all data in a single fetch and filter client-side.

  const snapshot = await query.get();

  const reminders = [];
  snapshot.forEach(doc => {
    reminders.push({ id: doc.id, _id: doc.id, ...doc.data() });
  });

  reminders.sort((a, b) => {
    const msA = a.createdAt ? new Date(a.createdAt).getTime() || 0 : 0;
    const msB = b.createdAt ? new Date(b.createdAt).getTime() || 0 : 0;
    return msB - msA;
  });

  return reminders;
};

/**
 * Create a new reminder.
 */
export const createReminder = async (data) => {
  const { id, _id, ...rest } = data;
  await assertPatientOwnership(rest.userId, rest.patientId);
  rest.createdAt = rest.createdAt || new Date().toISOString();
  rest.updatedAt = rest.updatedAt || rest.createdAt;
  // Ensure reminders are enabled by default
  if (rest.enabled === undefined) {
    rest.enabled = true;
  }

  const docId = [id, _id].find((v) => typeof v === 'string' && v.trim() && !v.includes('/'));
  if (docId) {
    // If ID is provided, verify it does not belong to another user before upsert
    const existingSnap = await remindersCol.doc(docId).get();
    if (existingSnap.exists && existingSnap.data()?.userId && existingSnap.data().userId !== rest.userId) {
      throw new AppError('Permission denied: Target reminder document is owned by another user', 403);
    }
    const payload = { ...rest, id: docId };
    await remindersCol.doc(docId).set(payload, { merge: true });
    return { id: docId, _id: docId, ...payload };
  } else {
    const docRef = await remindersCol.add(rest);
    return { id: docRef.id, _id: docRef.id, ...rest };
  }
};

/**
 * Update an existing reminder — verifies ownership before update.
 */
export const updateReminder = async (id, data, requestingUserId) => {
  // Ownership check: ensure the reminder belongs to the requesting user
  if (requestingUserId) {
    const docSnap = await remindersCol.doc(id).get();
    if (!docSnap.exists) {
      throw new AppError('Reminder not found', 404);
    }
    if (docSnap.data().userId !== requestingUserId) {
      throw new AppError('You do not have permission to modify this reminder', 403);
    }
  }

  if (requestingUserId && data.patientId !== undefined) {
    await assertPatientOwnership(requestingUserId, data.patientId);
  }
  data.updatedAt = new Date().toISOString();
  await remindersCol.doc(id).update(data);

  const docRef = await remindersCol.doc(id).get();
  return { id: docRef.id, _id: docRef.id, ...docRef.data() };
};

/**
 * Delete a single reminder — verifies ownership before delete.
 */
export const deleteReminder = async (id, requestingUserId) => {
  if (requestingUserId) {
    const docSnap = await remindersCol.doc(id).get();
    if (!docSnap.exists) {
      throw new AppError('Reminder not found', 404);
    }
    if (docSnap.data().userId !== requestingUserId) {
      throw new AppError('You do not have permission to delete this reminder', 403);
    }
  }

  await remindersCol.doc(id).delete();
  return true;
};

/**
 * Delete all reminders belonging to a specific patient (used in cascade delete).
 * Uses batched deletes for atomicity.
 */
export const deleteRemindersByPatient = async (patientId, userId = null) => {
  let query = remindersCol.where('patientId', '==', patientId);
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
